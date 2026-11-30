# Publishing to Google Play and the App Store

This page is the sampler's own release process, how this repository builds `examples/example-sampler` for Google Play and the App Store and uploads it from GitHub. An app of your own goes through the same store setup with its own ids, and [An app of your own](#an-app-of-your-own) at the end says what it copies and changes.

The sampler is built for the stores by two scripts and uploaded by two reusable GitHub workflows. `scripts/ci/android-release.sh` builds the Android image with Maven and the release bundle with Gradle and checks it for 16 KB pages. `scripts/ci/ios-release.sh` builds the iOS framework with Maven, archives the app with Xcode and hands it to App Store Connect.

`.github/workflows/publish-android.yml` and `publish-ios.yml` run them on GitHub's runners and upload the results, and `publish-sampler.yml` calls both for `examples/example-sampler` when it is run by hand. The pipeline has not shipped a build yet, and the `v*` tag trigger returns after a first green manual run. The same scripts run on a workstation, so a release build looks the same wherever it was made.

Some of the setup happens once by hand in Play Console and App Store Connect, since neither store lets a new app be created from CI. This guide walks through it in order: the ids, Google Play, App Store Connect, GitHub, and cutting a release.

## What a build needs

The Android build runs on Linux x86_64 with Oracle GraalVM of `graalvm.version` in the root pom (25.6), the Android NDK r29 in `ANDROID_NDK_HOME` and an Android SDK in `ANDROID_HOME`, as [Building](building.md#android) describes. The iOS build runs on an Apple Silicon Mac with Xcode 26 or later, which App Store Connect requires for uploads, and the same GraalVM for macOS.

The JDK and JavaFX parts of the images, `jdk-mobile-libs`, `jfx-mobile-libs` and `jfx-static-feature`, come from Maven Central. Both scripts stop when `JAVA_HOME` is a different GraalVM than the pom names, since jdk-mobile-libs only fits the one it was built for.

The workflows use the HebiRobotics organization's larger runners: `ubuntu-22.04-8core` for Android and `macos-15-xlarge` for iOS, with Xcode 26.3 selected, because the image's default is still Xcode 16. GraalVM comes from `graalvm/setup-graalvm` and the NDK from the runner's `sdkmanager`. A fork outside the organization changes `runs-on` to runners it has.

Locally the scripts take the same environment variables as in CI:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
scripts/ci/android-release.sh examples/example-sampler

APPLE_TEAM_ID=ABCDE12345 IOS_UPLOAD_TOOL=none scripts/ci/ios-release.sh examples/example-sampler
```

Without an upload key the Android bundle is signed with the debug key, which Play rejects but which is enough to check a build. `IOS_UPLOAD_TOOL=none` exports an `.ipa` into `examples/example-sampler/ios/build/export` instead of uploading it. `MAVEN_ARGS=-Dnative.optimization=b` makes a quicker image for such checks.

## Picking the ids

An app is known to Play by its application id and to Apple by its bundle id. Both are permanent once the first build is uploaded, so pick them before anything else. The sampler uses `us.hebi.mobilefx.sampler` for both. The id lives in the app's build files, `applicationId` in `android/app/build.gradle.kts` and `PRODUCT_BUNDLE_IDENTIFIER` in the Xcode project, and the workflows take the same id from the repository variables `ANDROID_APPLICATION_ID` and `IOS_BUNDLE_ID`. The Android upload names the Play app by it, and the iOS build stops when the archive's bundle id differs.

## Google Play

A Play developer account comes in two kinds. An organization account, such as HebiRobotics', needs a D-U-N-S number for the organization, which can take weeks to get, and can publish to production right away. A personal account created after November 13, 2023 has to run a closed test with at least 12 testers who stay opted in for 14 days in a row before Google grants it access to production. The internal track works for both from the start.

Create the upload key once and keep it, with its passwords, somewhere safe. Google signs the published app with its own app signing key, and this key only proves that an upload comes from you. A lost upload key can be reset through Play Console support.

```
keytool -genkeypair -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then, in Play Console:

1. Create the app under All apps, Create app, with its name, default language, app or game, and free or paid.
2. Build a signed bundle locally with the upload key and upload it by hand to a new internal testing release. Play only knows the application id after this first upload, and the API that the workflow uses cannot create an app.
3. Accept Play App Signing when the first release asks for it. Google then keeps the app signing key, and the upload key becomes the one registered for uploads.
4. Add testers to the internal track, up to 100 email addresses or a Google group, and share the opt-in link.

```
export ANDROID_KEYSTORE_PATH=$PWD/upload.jks ANDROID_KEY_ALIAS=upload
export ANDROID_KEYSTORE_PASSWORD=... ANDROID_KEY_PASSWORD=...
scripts/ci/android-release.sh examples/example-sampler
# upload examples/example-sampler/android/app/build/outputs/bundle/release/app-release.aab
```

The workflow uploads with a Google Cloud service account. Create a Cloud project, or use an existing one, enable the Google Play Android Developer API in it and create a service account without any roles. In Play Console, under Users and permissions, invite the service account's email address and grant it the app with the permissions to release to testing tracks, and to release to production for the production track. A new permission can take a while to reach the API.

The service account signs in from GitHub in one of two ways. Workload identity federation needs no stored key: GitHub's token for the run is exchanged for a short-lived Google credential, which Google recommends. In the Cloud project, with the IAM Service Account Credentials API enabled:

```
gcloud iam workload-identity-pools create github --location=global
gcloud iam workload-identity-pools providers create-oidc mobilefx --location=global --workload-identity-pool=github \
  --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping=google.subject=assertion.sub,attribute.repository=assertion.repository \
  --attribute-condition="assertion.repository=='HebiRobotics/mobilefx'"
gcloud iam service-accounts add-iam-policy-binding play-publisher@PROJECT.iam.gserviceaccount.com \
  --role=roles/iam.workloadIdentityUser \
  --member=principalSet://iam.googleapis.com/projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/HebiRobotics/mobilefx
```

The provider's full name, `projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github/providers/mobilefx`, goes into the variable `GCP_WORKLOAD_IDENTITY_PROVIDER` and the service account's email into `GCP_SERVICE_ACCOUNT`. The simpler way is a JSON key of the service account, created under its Keys tab, whose content goes into the secret `PLAY_SERVICE_ACCOUNT_JSON`. The workflow uses workload identity when `GCP_WORKLOAD_IDENTITY_PROVIDER` is set and the JSON key otherwise.

Play has the tracks internal, alpha (closed testing), beta (open testing) and production. A manual run of `publish-sampler.yml` uploads to the track it is given, internal by default. As long as the app has never been published, Play only accepts releases as drafts, so set the variable `ANDROID_RELEASE_STATUS` to `draft` until then and roll the drafts out by hand. When the production upload fails with "Precondition check failed", the app still lacks a release on an earlier track or a part of its store listing.

## App Store Connect

Publishing for iOS needs a membership in the Apple Developer Program, and the account holder has to accept the current agreements in App Store Connect. The team id is on the Membership page of the developer account.

1. Register the bundle id under Certificates, Identifiers & Profiles, Identifiers, as an explicit App ID with the capabilities the app uses (the sampler uses none).
2. Create the app record in App Store Connect under Apps, New App, with that bundle id, a name, the primary language and a SKU of your choice.
3. Create an API key under Users and Access, Integrations, App Store Connect API, as a team key with the Admin role. Download the `.p8` file, which is offered only once, and note the key id and the issuer id shown above the list.

The workflow signs with Xcode's automatic signing and the API key, so no certificate or provisioning profile is kept in GitHub. Xcode creates the profiles it needs, and the export signs the app with a cloud-managed distribution certificate that Apple keeps, which takes a key with access to it, as an Admin key has. `IOS_UPLOAD_TOOL` set to `altool` exports an `.ipa` and uploads it with `xcrun altool` instead of uploading in the export, for the case that the export's upload fails on a runner.

An uploaded build appears in TestFlight once App Store Connect has processed it. Internal testers are users of the App Store Connect team, up to 100, and get builds without a review. External testers, up to 10,000, are invited by email or a public link, and the first build of each version goes through Beta App Review before they get it. A public link belongs to an external group and works once a build of the group passed that review. A group with automatic distribution gets each new build without a click.

App Store Connect asks for the export compliance of every build until the app's `Info.plist` answers it with `ITSAppUsesNonExemptEncryption`. The image holds the JDK's own TLS and cryptography, so the answer is the app owner's to make. The sampler answers `false`, as it opens no connection and encrypts nothing itself.

Testing runs send the sampler to TestFlight testers. A production run also submits its build to App Store Connect for an App Store release, which App Review may hold to the minimum functionality guideline (4.2), since the sampler is a reference app for developers.

## GitHub

The workflows keep the store credentials in four environments, which a repository admin creates under Settings, Environments:

- `android-internal`, for uploads to the internal, alpha and beta tracks.
- `android-production`, for uploads to production, with required reviewers.
- `testflight`, for the iOS uploads of testing runs.
- `app-store`, for the iOS uploads of production runs, with required reviewers.

Required reviewers are set per environment under Deployment protection rules. A run that reaches one of the two production environments waits until a reviewer approves it, and only then are the environment's secrets handed to the job. Limit all four environments to the default branch and the tags `v*` under Deployment branches and tags, so that other branches cannot reach the credentials.

The secrets of each environment:

- `android-internal` and `android-production`: `ANDROID_KEYSTORE_BASE64` (the upload key, base64), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, and `PLAY_SERVICE_ACCOUNT_JSON` when workload identity is not used.
- `testflight` and `app-store`: `ASC_KEY_ID`, `ASC_ISSUER_ID` and `ASC_PRIVATE_KEY`, the content of the `.p8` file.

The variables, under Settings, Secrets and variables, Actions, Variables, at the repository or per environment:

- `ANDROID_APPLICATION_ID` and `IOS_BUNDLE_ID`, the app's ids, `us.hebi.mobilefx.sampler` when unset.
- `APPLE_TEAM_ID`, the team that signs.
- `GCP_WORKLOAD_IDENTITY_PROVIDER` and `GCP_SERVICE_ACCOUNT` for workload identity.
- `ANDROID_RELEASE_STATUS`, `draft` until the Play app is published, `completed` when unset.
- `IOS_UPLOAD_TOOL`, `altool` for the fallback upload, `xcodebuild` when unset.
- `VERSION_CODE_OFFSET`, added to the run number, 0 when unset.

With the GitHub CLI, for example:

```
gh api -X PUT repos/HebiRobotics/mobilefx/environments/android-internal
base64 -w0 upload.jks | gh secret set ANDROID_KEYSTORE_BASE64 --env android-internal
gh secret set ANDROID_KEYSTORE_PASSWORD --env android-internal
gh secret set ASC_PRIVATE_KEY --env testflight < AuthKey_ABC123DEF4.p8
gh variable set APPLE_TEAM_ID --body ABCDE12345
```

The organization has to allow the repository to use its larger runners, under the organization's Actions settings, Runner groups.

## Cutting a release

A release starts from a tag on a commit whose root pom carries the release version, and the tag is `v` followed by exactly that version. The version name is the tag without its `v`, and the iOS marketing version is its numbers before any `-` suffix, so a tag has one to three numbers, such as `v0.1.0` or `v0.1.0-rc1`. A tag that is not the root pom's version fails the run. A run without a tag takes the root pom's version as it is, `0.1.0-SNAPSHOT` today, which `scripts/ci/version.sh` reduces to `0.1.0` for iOS.

The version code on Android and the build number on iOS are the workflow's run number plus `VERSION_CODE_OFFSET`. Both stores refuse a number they have seen, so raise the offset past the highest uploaded one when the workflow is recreated or the numbers collide otherwise.

```
git tag v0.1.0
git push origin v0.1.0
```

A manual run of `publish-sampler.yml` from the Actions tab or the command line uploads to Play's internal track and to TestFlight by default, or to another track, and to one platform when asked:

```
gh workflow run publish-sampler.yml --ref v0.1.0 -f track=production
gh workflow run publish-sampler.yml --ref v0.1.0 -f track=beta -f platforms=android
```

A production run waits for the reviewers of `android-production` and `app-store`. On Android the release goes out with the status `ANDROID_RELEASE_STATUS`, on iOS the build lands in App Store Connect, where it is submitted for review by hand. Each run keeps the bundle and the `.ipa` for 30 days and the R8 mapping and the dSYMs for 90 days as artifacts.

## An app of your own

An app copies `scripts/ci` and the two reusable workflows and writes a caller like `publish-sampler.yml` with its own directory. Its Gradle build reads the upload key and the version as the sampler's does, from the Gradle properties `uploadKeystore`, `uploadKeystorePassword`, `uploadKeyAlias`, `uploadKeyPassword`, `versionCode` and `versionName`, or from the environment variables of `android-release.sh`:

```
fun setting(property: String, variable: String): String? =
    providers.gradleProperty(property).orElse(providers.environmentVariable(variable)).orNull

android {
    defaultConfig {
        versionCode = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("versionName").getOrElse("0.0.0-dev")
    }
    signingConfigs {
        val keystore = setting("uploadKeystore", "ANDROID_KEYSTORE_PATH")
        if (keystore != null) {
            create("upload") {
                storeFile = file(keystore)
                storePassword = setting("uploadKeystorePassword", "ANDROID_KEYSTORE_PASSWORD")
                keyAlias = setting("uploadKeyAlias", "ANDROID_KEY_ALIAS")
                keyPassword = setting("uploadKeyPassword", "ANDROID_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
    }
}
```

The image links with 16 KB pages through `-H:NativeLinkerOption=-Wl,-z,max-page-size=16384` in the pom's android profile, which Google Play requires of apps for Android 15 and later. `check-16kb.sh` checks every library of a bundle, APK or AAR for it.

The Xcode project needs an `ios/ExportOptions.plist` like the sampler's, where `ios-release.sh` fills in the team, and a `PrivacyInfo.xcprivacy` in the app target's resources. Apple rejects uploads that use an API from its list of required-reason APIs without declaring a reason for it. These are the ones the modules and the image bring:

- The JDK's file natives in every image call `stat` and `statfs`: `NSPrivacyAccessedAPICategoryFileTimestamp` with reason `C617.1` and `NSPrivacyAccessedAPICategoryDiskSpace` with reason `E174.1`.
- `mobilefx-platform` and the GraalVM runtime read `mach_absolute_time`, and `MobileLocation` the system uptime: `NSPrivacyAccessedAPICategorySystemBootTime` with reason `35F9.1`.
- `MobileSettings` in `mobilefx-platform` keeps its values in `NSUserDefaults`, and the base's natives are linked whole, so every app declares `NSPrivacyAccessedAPICategoryUserDefaults` with reason `CA92.1`.

An app's own code may add more. `ios-release.sh` lists the required-reason C functions and classes it finds in the archived app and its frameworks, which shows the file and disk space APIs, `mach_absolute_time` and `NSUserDefaults`. Methods such as the system uptime do not appear there.

# Publishing to Google Play and the App Store

The scripts and workflows of this repository build `examples/example-sampler` for Google Play and the App Store and upload it from GitHub. Other apps need the same store setup with different ids. [An app of your own](#an-app-of-your-own) at the end lists what such an app copies and changes.

Neither store lets you create a new app from CI, so some of the setup happens once by hand in Play Console and App Store Connect. The sections below are in the order of the setup: the ids, Google Play, App Store Connect, GitHub, and cutting a release.

## Scripts and workflows

Two scripts build the sampler for the stores. They also run on a workstation, so a release build is the same wherever it was made:

- `scripts/ci/android-release.sh` builds the native image for Android (the app compiled ahead of time) with Maven and the release bundle with Gradle. It then checks the bundle for 16 KB pages.
- `scripts/ci/ios-release.sh` builds the iOS framework with Maven, archives the app with Xcode, and uploads it to App Store Connect.

Three GitHub workflows run these scripts on the runners of GitHub:

- `.github/workflows/publish-android.yml` and `publish-ios.yml` are reusable workflows that build an app and upload the result.
- `publish-sampler.yml` calls both of them for `examples/example-sampler` when it is run by hand.

The pipeline has not shipped a build yet. A trigger on `v*` tags will be added after the first successful manual run.

## What a build needs

- The Android build runs on Linux x86_64 with Oracle GraalVM 25.6, the Android NDK r29 in `ANDROID_NDK_HOME`, and an Android SDK in `ANDROID_HOME`, as [Building](building.md#android) describes.
- The iOS build runs on an Apple Silicon Mac with the same GraalVM for macOS and with Xcode 26 or later, because App Store Connect requires it for uploads.

`JAVA_HOME` has to point to exactly the GraalVM of `graalvm.version` in the root pom. The JDK libraries in `jdk-mobile-libs` only fit the GraalVM they were built for, so the image build stops with a different one. `jdk-mobile-libs`, `jfx-mobile-libs`, and `jfx-static-feature` come from Maven Central.

The workflows use the larger runners of the HebiRobotics organization, which are `ubuntu-22.04-8core` for Android and `macos-15-xlarge` for iOS. A fork outside the organization has to change `runs-on` to runners it has. GraalVM comes from `graalvm/setup-graalvm`, and the NDK comes from the `sdkmanager` of the runner. On the Mac runner, the workflow selects Xcode 26.3, because the default there is still Xcode 16.

On a workstation, the scripts take the same environment variables as in CI:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
scripts/ci/android-release.sh examples/example-sampler

APPLE_TEAM_ID=ABCDE12345 IOS_UPLOAD_TOOL=none scripts/ci/ios-release.sh examples/example-sampler
```

These options are useful for checking a build:

- Without an upload key, the Android bundle is signed with the debug key. Play rejects such a bundle.
- `IOS_UPLOAD_TOOL=none` exports an `.ipa` into `examples/example-sampler/ios/build/export` instead of uploading it.
- `MAVEN_ARGS=-Dnative.optimization=b` builds the image faster.

## Picking the ids

Play identifies an app by the application id, and Apple identifies it by the bundle id. Both are permanent once the first build is uploaded, so pick them before anything else. The sampler uses `us.hebi.mobilefx.sampler` for both.

The ids are set in the app and in GitHub:

| | In the app | Repository variable | Used by the workflow |
|---|---|---|---|
| Android | `applicationId` in `android/gradle.properties` | `ANDROID_APPLICATION_ID` | to select the app on Play |
| iOS | `PRODUCT_BUNDLE_IDENTIFIER` in the Xcode project | `IOS_BUNDLE_ID` | to stop the build if the archive has a different bundle id |

## Google Play

There are two kinds of Play developer accounts:

- An organization account, such as the one of HebiRobotics, needs a D-U-N-S number for the organization, which can take weeks to get. It can publish to production right away.
- A personal account created after November 13, 2023 has to run a closed test before Google grants it access to production. The test needs at least 12 testers who stay opted in for 14 days in a row.

The internal track works for both kinds from the start.

### Upload key

The upload key proves to Google that an upload comes from you. Google signs the published app with a different key, the app signing key. Create the upload key once, and keep it somewhere safe together with the passwords. If you lose it, Play Console support can reset it.

```
keytool -genkeypair -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

### Creating the app

These steps in Play Console create the app and the first release:

1. Create the app under All apps, Create app. Enter the name and the default language, and select whether it is an app or a game, and whether it is free or paid.
2. Build a signed bundle locally with the upload key as shown below, and upload it by hand to a new internal testing release. Play only knows the application id after this first upload, and the API used by the workflow cannot create an app.
3. Accept Play App Signing when the first release asks for it. Google then keeps the app signing key, and the upload key becomes the one registered for uploads.
4. Add testers to the internal track, either up to 100 email addresses or a Google group, and share the opt-in link.

These commands build the signed bundle for step 2:

```
export ANDROID_KEYSTORE_PATH=$PWD/upload.jks ANDROID_KEY_ALIAS=upload
export ANDROID_KEYSTORE_PASSWORD=... ANDROID_KEY_PASSWORD=...
scripts/ci/android-release.sh examples/example-sampler
# upload examples/example-sampler/android/app/build/outputs/bundle/release/app-release.aab
```

### Service account for the workflow

The workflow uploads with a Google Cloud service account:

1. Create a Google Cloud project, or use an existing one, and enable the Google Play Android Developer API in it.
2. Create a service account without any roles.
3. In Play Console, under Users and permissions, invite the email address of the service account and grant it access to the app. It needs the permission to release to testing tracks. For the production track it also needs the permission to release to production. A new permission can take a while to reach the API.

The service account can sign in from GitHub in one of two ways. Google recommends workload identity federation, which needs no stored key. GitHub creates a token for each run, and Google exchanges it for a short-lived credential. The setup in the Cloud project requires the IAM Service Account Credentials API:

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

Two repository variables tell the workflow about it. `GCP_WORKLOAD_IDENTITY_PROVIDER` is the full name of the provider, `projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github/providers/mobilefx`. `GCP_SERVICE_ACCOUNT` is the email address of the service account.

The simpler way is a JSON key, which can be created under the Keys tab of the service account. The content of the key goes into the secret `PLAY_SERVICE_ACCOUNT_JSON`. The workflow uses the JSON key only if `GCP_WORKLOAD_IDENTITY_PROVIDER` is not set.

### Tracks and drafts

Play has the tracks internal, alpha (closed testing), beta (open testing), and production. A manual run of `publish-sampler.yml` uploads to the selected track, which is internal by default.

Play only accepts releases as drafts until the app has been published for the first time. Until then, set the variable `ANDROID_RELEASE_STATUS` to `draft`, and roll the drafts out by hand.

When the production upload fails with "Precondition check failed", the app still needs a release on an earlier track or a part of the store listing.

## App Store Connect

Publishing for iOS requires a membership in the Apple Developer Program, and the account holder has to accept the current agreements in App Store Connect. The team id is on the Membership page of the developer account.

These steps create the app and the key for the uploads:

1. Register the bundle id under Certificates, Identifiers & Profiles, Identifiers. Register it as an explicit App ID with the capabilities the app uses (the sampler uses none).
2. Create the app record in App Store Connect under Apps, New App, with that bundle id, a name, the primary language, and a SKU of your choice.
3. Create an API key under Users and Access, Integrations, App Store Connect API, as a team key with the Admin role. Download the `.p8` file, which is offered only once, and note the key id and the issuer id shown above the list.

### Signing

The workflow uses the automatic signing of Xcode with the API key, so GitHub does not store any certificate or provisioning profile. Xcode creates the profiles it needs. The exported app is signed with a distribution certificate that Apple keeps in the cloud. The key needs access to this certificate. An Admin key has it.

If the upload in the export step fails on a runner, set the variable `IOS_UPLOAD_TOOL` to `altool`. This exports an `.ipa` and uploads it with `xcrun altool` instead.

### TestFlight

An uploaded build appears in TestFlight once App Store Connect has processed it. There are two kinds of testers:

- Internal testers are users of the App Store Connect team. There can be up to 100, and they get builds without a review.
- External testers are invited by email or with a public link. There can be up to 10,000. The first build of each version has to pass Beta App Review before they get it.

A public link belongs to an external group and works once a build of the group has passed the review. A group with automatic distribution gets every new build without any further steps.

### Export compliance

App Store Connect asks for the export compliance of every build until the `Info.plist` of the app contains `ITSAppUsesNonExemptEncryption`. The image contains the TLS and cryptography code of the JDK, so the owner of the app has to decide on the answer. The sampler sets the key to `false`, since it opens no connection and encrypts nothing itself.

### App Store release

A production run uploads the iOS build in the same way as a testing run, but in the environment `app-store`. You then submit the build for review by hand in App Store Connect. App Review may reject the sampler under the minimum functionality guideline (4.2), because it is a reference app for developers.

## GitHub

The store credentials are in four GitHub environments. A repository admin creates them under Settings, Environments:

- `android-internal`, for uploads to the internal, alpha, and beta tracks.
- `android-production`, for uploads to production, with required reviewers.
- `testflight`, for the iOS uploads of testing runs.
- `app-store`, for the iOS uploads of production runs, with required reviewers.

Required reviewers are set for each environment under Deployment protection rules. A run that needs one of the two production environments waits until a reviewer approves it. Only then does the job get the secrets of the environment.

Under Deployment branches and tags, limit all four environments to the default branch and the tags `v*`, so that other branches cannot reach the credentials.

### Secrets

The secrets of each environment are:

- `android-internal` and `android-production`: `ANDROID_KEYSTORE_BASE64` (the upload key, base64), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. `PLAY_SERVICE_ACCOUNT_JSON` is only needed without workload identity. `GMAPS_API_KEY` is the Google Maps key of the sampler, and without it the map page shows a flat placeholder.
- `testflight` and `app-store`: `ASC_KEY_ID`, `ASC_ISSUER_ID`, and `ASC_PRIVATE_KEY`, which is the content of the `.p8` file.

### Variables

The variables are set under Settings, Secrets and variables, Actions, Variables. The two ids and `ANDROID_RELEASE_STATUS` have to be set for the repository, because `publish-sampler.yml` reads them outside of an environment. The other ones can also be set for each environment:

- `ANDROID_APPLICATION_ID` and `IOS_BUNDLE_ID` are the ids of the app. The default is `us.hebi.mobilefx.sampler`.
- `APPLE_TEAM_ID` is the team that signs the app.
- `GCP_WORKLOAD_IDENTITY_PROVIDER` and `GCP_SERVICE_ACCOUNT` are for workload identity.
- `ANDROID_RELEASE_STATUS` is `draft` until the Play app is published. The default is `completed`.
- `IOS_UPLOAD_TOOL` is `altool` for the fallback upload. The default is `xcodebuild`.
- `VERSION_CODE_OFFSET` is added to the run number. The default is 0.

The GitHub CLI can set all of them, for example:

```
gh api -X PUT repos/HebiRobotics/mobilefx/environments/android-internal
base64 -w0 upload.jks | gh secret set ANDROID_KEYSTORE_BASE64 --env android-internal
gh secret set ANDROID_KEYSTORE_PASSWORD --env android-internal
gh secret set ASC_PRIVATE_KEY --env testflight < AuthKey_ABC123DEF4.p8
gh variable set APPLE_TEAM_ID --body ABCDE12345
```

### Runners

The organization has to allow the repository to use the larger runners. This is set in the Actions settings of the organization, under Runner groups.

## Cutting a release

A release starts from a tag on a commit whose root pom has the release version. The tag is `v` followed by exactly that version, and the run fails if they don't match:

```
git tag v0.1.0
git push origin v0.1.0
```

The version name on Android is the tag without the `v`. The marketing version on iOS is the part before a `-` suffix, and it can only have one to three numbers. Valid tags are for example `v0.1.0` and `v0.1.0-rc1`. A run without a tag takes the version of the root pom, currently `0.1.0-SNAPSHOT`. For iOS, `scripts/ci/version.sh` reduces it to `0.1.0`.

The version code on Android and the build number on iOS are the run number of the workflow plus `VERSION_CODE_OFFSET`. Both stores refuse a number they have seen before. When the workflow is created again, or the numbers collide for another reason, raise the offset past the highest uploaded number.

Pushing the tag does not upload anything yet. The upload is a manual run of `publish-sampler.yml`, which goes to the internal track of Play and to TestFlight by default. It can be started from the Actions tab or from the command line, also with a different track or for only one platform:

```
gh workflow run publish-sampler.yml --ref v0.1.0 -f track=production
gh workflow run publish-sampler.yml --ref v0.1.0 -f track=beta -f platforms=android
```

A production run waits for the reviewers of `android-production` and `app-store`. On Android, the release gets the status in `ANDROID_RELEASE_STATUS`. On iOS, you submit the build for review by hand in App Store Connect.

Each run keeps the Android bundle for 30 days as an artifact, and the R8 mapping and the dSYMs for 90 days. The `.ipa` is also kept for 30 days if the upload uses `altool`.

## An app of your own

An app copies `scripts/ci` and the two reusable workflows, and it needs a workflow like `publish-sampler.yml` that calls them with the directory of the app.

### The Gradle build

The Gradle build reads the upload key and the version like the one of the sampler. The values come from the Gradle properties `uploadKeystore`, `uploadKeystorePassword`, `uploadKeyAlias`, `uploadKeyPassword`, `versionCode`, and `versionName`. For the upload key, the environment variables of `android-release.sh` work as well:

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

### 16 KB pages

Google Play requires 16 KB pages of apps for Android 15 and later. The `android` profile in the pom sets them with `-H:NativeLinkerOption=-Wl,-z,max-page-size=16384`. `check-16kb.sh` checks every library of a bundle, APK, or AAR.

### The Xcode project

The Xcode project needs an `ios/ExportOptions.plist` like the one of the sampler. `ios-release.sh` fills in the team.

It also needs a `PrivacyInfo.xcprivacy` in the resources of the app target. Apple rejects uploads that use certain APIs without declaring a reason (required-reason APIs). The modules and the image use the following ones:

- The native file code of the JDK is in every image and calls `stat` and `statfs`. They need `NSPrivacyAccessedAPICategoryFileTimestamp` with reason `C617.1` and `NSPrivacyAccessedAPICategoryDiskSpace` with reason `E174.1`.
- `mobilefx-platform` and the GraalVM runtime read `mach_absolute_time`, and _MobileLocation_ reads the system uptime. Both need `NSPrivacyAccessedAPICategorySystemBootTime` with reason `35F9.1`.
- _MobileSettings_ in `mobilefx-platform` stores the values in `NSUserDefaults`. This code is linked into every image, even if the app does not use the settings. Every app therefore declares `NSPrivacyAccessedAPICategoryUserDefaults` with reason `CA92.1`.

The code of the app may need more entries. `ios-release.sh` helps to find them. It lists the C functions and classes with a required reason in the archived app and the frameworks. The list covers the file and disk space APIs, `mach_absolute_time`, and `NSUserDefaults`. It does not show method calls, such as the one for the system uptime.

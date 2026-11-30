# Building for Android and iOS

How the examples of this repository are built and run on a phone. [Your own project](your-own-project.md) has the complete pom of an app outside this repository, [The JavaFX host](host.md) what the hosts do once the app runs.

## Android

The library builds on a Linux x86_64 host with Oracle GraalVM 25.6 and the Android NDK r29. `ANDROID_HOME` is an Android SDK with at least one platform, and the modules' Android classes compile against the `android.jar` of its newest one when the image is built. Run Maven from the repository root:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn package -Pandroid -pl examples/example-hello -am
```

On Windows or a Mac, `docker/android` is a Linux x86_64 container with this toolchain, emulated on a Mac with Apple Silicon, and [Getting started](getting-started.md#3-run-it-on-an-android-phone) shows how to run Maven in it.

The result is the image `examples/example-hello/target/Hello.so`, named by `app.name` in the app's pom. Next to it is `examples/example-hello/target/android`, a Gradle library module that contains:

- the image as `jniLibs/arm64-v8a/libhello.so`
- the Java sources of the Android classes of all modules on the class path
- a manifest with their permissions, the name of the library and, for a JavaFX app, the launcher activity
- a `consumer-rules.pro` that keeps those classes in a build with R8, since native code finds them by name
- a `build.gradle.kts` that declares the Android libraries the modules list

The app's Gradle build compiles those sources itself. An app includes that one module and nothing else from this repository, in `settings.gradle.kts`:

```
include(":mobile")
project(":mobile").projectDir = file("../target/android")
```

and in `app/build.gradle.kts`:

```
dependencies {
    implementation(project(":mobile"))
}
```

The module's script applies `com.android.library` without a version, which comes from the app's own Android Gradle Plugin, 9.4.1 in the examples or newer. After `mvn clean` the directory is gone and the Gradle project fails at sync until the Android image is built again.

The app project is `android/` in the directory that the image build gets as `-Dmobile.bundle.dir`, `${project.basedir}` in the examples, so `android/` next to the `pom.xml`. The first Android build writes it when it is missing, like `flutter create`:

- `settings.gradle.kts`, which includes the generated module as `:mobile`
- `build.gradle.kts`
- `app/` with its build script and manifest
- the Gradle wrapper
- `gradle.properties`

From then on the project is yours to commit and change, and a build writes only the files that are missing, so deleting one brings back today's default. Upgrades of the libraries arrive through `:mobile`, which every image build writes again. When the project's Gradle wrapper or Android Gradle Plugin is older than the one the build would write, it says so in one line, such as `android/gradle/wrapper/gradle-wrapper.properties uses Gradle 9.1.0, the generator writes 9.8.1; delete the file to get the current default`.

`gradle.properties` has the five properties that `app/build.gradle.kts` and the manifest read:

| Property | Value |
|---|---|
| `applicationId` | `-Dmobile.app.id`, or else the package of the image's main class |
| `label` | the name under the launcher icon, `-Dmobile.app.label` or else `app.name` |
| `minSdk` | the image's `android.api` |
| `compileSdk` | the newest platform in the SDK |
| `targetSdk` | the newest platform in the SDK |

A `-P` option overrides one without another image build, `./gradlew installDebug -PapplicationId=com.example.test` for example. The launcher icon is Android's default until the app's manifest names one, as `examples/example-services/android` does. The hello example has no JavaFX, so its own activity under `app/src` is the launcher, which calls `MobileHost.start(this)` and so finds the library name in the manifest of the library.

A module's manifest can take an image build property too: `-Dmobile.browser.callbackScheme` gives mobile-browser's redirect activity the intent filter for a sign-in's lower-case callback scheme, and without it the build leaves the filter out, see [MobileBrowser](services.md#mobilebrowser).

Open `examples/example-hello/android` in Android Studio, or build it from the command line. Each example's `android/` is what the build writes, with the example's own id, label, activities, icons and build types:

```
cd examples/example-hello/android
./gradlew installDebug
```

Maven can run the Gradle build as its last step. The `android` profiles of `examples/pom.xml` and `examples/example-hello/pom.xml` run the tasks in `android.gradle` with `android/gradlew` in `mobile.bundle.dir` after the image, which the image build has written by then, and skip the step when the property is empty. Tasks and options are separated by spaces:

```
mvn package -Pandroid -pl examples/example-hello -am "-Dandroid.gradle=assembleDebug"
```

The generated module carries only its namespace, `compileSdk`, `minSdk`, Java 8 and the dependency list, with `compileSdk` from the `compileSdk` property in the app's `gradle.properties` when it has one and else the newest platform installed in the SDK, and the app's project owns `targetSdk`, the version, signing and the build types. A release is `mvn package -Pandroid` and then `./gradlew bundleRelease` in `android/`, as `scripts/ci/android-release.sh` does.

## A JavaFX app

A JavaFX app depends on `mobilefx-host` and writes a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`, with no entry points and no registration. A plain `Application` is not supported: it starts, but only the launcher connects the theme to the phone's dark mode, text size, keyboard, back and safe area. The Android host is the launcher activity `FxActivity`, which the manifest of the generated library module declares with the image's main class in a meta-data entry: it starts the library and runs that `main` on a thread of its own, so the app's own manifest has no activity.

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

## iOS

The library builds on an Apple Silicon Mac with Xcode and Oracle GraalVM 25.6. The `ios` profile builds it for iPhones and `ios-simulator` for the arm64 simulator, each into a framework of its SDK, for iOS 15.0 and later, `ios.min.version` of the root pom, which the Xcode projects repeat as their deployment target:

```
export JAVA_HOME=/path/to/graalvm-25.6/Contents/Home
mvn -Pios package -pl examples/example-hello -am
mvn -Pios-simulator package -pl examples/example-hello -am
```

That leaves `examples/example-hello/target/iphoneos/Hello.framework` and `target/iphonesimulator/Hello.framework`, named like the image by `app.name` in the app's pom. Then open `examples/example-hello/ios/Hello.xcodeproj`, select your team under Signing & Capabilities and run it. The project embeds `../target/$(PLATFORM_NAME)/Hello.framework`, with the same directory in its framework search paths, so it takes the build of the SDK it builds for. A `clean` removes both.

A JavaFX app's project is `ios/` in the directory that the image build gets as `-Dmobile.bundle.dir`, next to the `pom.xml` in the examples. The first iOS build writes it when it is missing, as the Android build writes `android/`:

- `ios/App.xcodeproj` with the target and scheme `App`, the product named after `app.name`, the bundle id `-Dmobile.app.id` or else the package of the main class, the display name `-Dmobile.app.label` or else `app.name` and the image's iOS minimum as the deployment target
- `ios/App/main.swift` with the main class
- `ios/Info.plist`
- `ios/.gitignore`

The project embeds `../target/$(PLATFORM_NAME)/<app.name>.framework` the same way as the hello example's. From then on it is yours to commit and change, and a build writes only the files that are missing, so deleting one brings back today's default. An `ios/` with an `.xcodeproj` of the app's own is left alone, as are the sampler's `ios/Sampler.xcodeproj` and the services example's `ios/Services.xcodeproj`. `examples/example-hellofx/ios` is what the build writes.

The Xcode project, its `Info.plist` and the signing stay yours. A module can ask for entries in the app's `Info.plist`, a usage description for example, with a `META-INF/mobile/ios/Partial-Info.plist` in its jar. Each build collects what all modules on the class path ask for in `target/mobile/ios/Info.plist.sample`.

The `ios/Info.plist` that the build writes for a JavaFX app starts as that sample, and a project of its own copies it once as the target's `Info.plist`. Either is edited from there, the wording of usage descriptions included, and when a module that the app adds later asks for more, the sample shows the entries to copy over. Xcode merges it with the keys that the build settings generate, where the build settings win.

App Store Connect asks at every upload whether the app uses encryption, unless the `Info.plist` answers with `ITSAppUsesNonExemptEncryption`. No module sets it, since the answer is the app's. Of the examples only the sampler does, with `false`, as it opens no connection. An https connection of the image goes through the TLS of the JDK that built it, not through the system's.

A JavaFX app's Xcode project has one source file, `main.swift`, with two lines, as in `examples/example-hellofx/ios/App/main.swift`:

```
import MobileFxHost
MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` is the Swift package of the host. The `mobilefx-host` jar carries it, and every iOS build writes it to `target/mobile/ios/MobileFxHost`, from where the written project takes it as a local package, so it always matches the libraries of the build. The sampler's and the services example's projects take it from `mobilefx-host/ios` by its relative path.

The scene manifest in `Info.plist.sample` names the host's scene delegate, `MobileFxHost.SceneDelegate`, for the app's one scene. Keep it in the app's `Info.plist` and leave Xcode's generated scene manifest (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) off, since the generated one would replace it: iOS 27 creates a restored scene from this entry alone and stops an app whose scene comes without a delegate.

The lowest iOS version is set in one place, `ios.min.version` in the pom, from which the build takes it for the natives, the framework and the simulator's target triple. Xcode cannot read it from there, so the project's deployment target (`IPHONEOS_DEPLOYMENT_TARGET`) repeats it, and the `MobileFxHost` package asks for iOS 15 in its `Package.swift`. A higher version in the pom needs the same in the project.

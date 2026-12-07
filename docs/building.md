# Building for Android and iOS

This page explains how the examples of this repository are built and run on a phone. [Your own project](your-own-project.md) describes the pom and the projects of an app outside this repository, and [The JavaFX host](host.md) describes what the hosts do once the app runs.

## Android

The library builds on a Linux x86_64 host with Oracle GraalVM 25.6 and the Android NDK r29. `ANDROID_HOME` points to an Android SDK with at least one platform. During the image build, the modules' Android classes compile against the `android.jar` of the newest platform in that SDK. Run Maven from the repository root:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn package -Pandroid -pl examples/example-hello -am
```

On Windows or a Mac, use `docker/android`, a Linux x86_64 container with this toolchain. A Mac with Apple Silicon runs it through Rosetta. Without Rosetta, Docker emulates it with QEMU, which is extremely slow. [Getting started](getting-started.md#3-run-it-on-an-android-phone) shows how to turn Rosetta on and run Maven in the container.

The result is the image `examples/example-hello/target/Hello.so`, named after `app.name` in the app's pom. Next to it is `examples/example-hello/target/android`, a Gradle library module that contains:

- the image as `jniLibs/arm64-v8a/libhello.so`
- the Java sources of the Android classes of all modules on the class path
- a manifest with their permissions, the name of the library, and, for a JavaFX app, the launcher activity
- a `consumer-rules.pro` that keeps those classes in a build with R8, because native code finds them by name
- a `build.gradle.kts` that declares the Android libraries the modules list

The app's Gradle build compiles those sources itself. An app includes this one module and nothing else from this repository, in `settings.gradle.kts`:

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

The module's script applies `com.android.library` without a version. The version comes from the app's own Android Gradle Plugin, which is 9.5.3 in the examples, or newer. `mvn clean` deletes the directory, and the Gradle project then fails to sync until the Android image is built again.

The app project is the `android/` directory inside the directory passed to the image build as `-Dmobile.bundle.dir`. In the examples, that is `${project.basedir}`, so `android/` sits next to the `pom.xml`. The first Android build writes the project when it is missing, similar to `flutter create`:

- `settings.gradle.kts`, which includes the generated module as `:mobile`
- `build.gradle.kts`
- `app/` with its build script and manifest
- the Gradle wrapper
- `gradle.properties`

From then on, the project is yours to commit and change. A build writes only the missing files and never overwrites the app's, so deleting a file brings back the generated version. Upgrades of the libraries arrive through `:mobile`. Every image build writes it again. When the project's Gradle wrapper or Android Gradle Plugin is older than the one the build would write, the build says so in one line, such as `android/gradle/wrapper/gradle-wrapper.properties uses Gradle 9.1.0, the generator writes 9.9.3; delete the file to get the current default`.

`gradle.properties` has the five properties read by `app/build.gradle.kts` and the manifest:

| Property | Value |
|---|---|
| `applicationId` | `-Dmobile.app.id`, or else the package of the image's main class |
| `label` | the name under the launcher icon, from `-Dmobile.app.label` or else `app.name` |
| `minSdk` | the image's `android.api` |
| `compileSdk` | the newest platform in the SDK |
| `targetSdk` | the newest platform in the SDK |

A `-P` option overrides one of them without another image build, for example `./gradlew installDebug -PapplicationId=com.example.test`. The launcher icon is Android's default until the app's manifest sets one, as `examples/example-services/android` does. The hello example has no JavaFX, so its own activity under `app/src` is the launcher. That activity calls `MobileHost.start(this)`, which reads the library name from the generated module's manifest.

A module's manifest can also use an image build property. For example, `-Dmobile.browser.callbackScheme` adds an intent filter for a sign-in's lower-case callback scheme to _MobileBrowser_'s redirect activity. Without the property, the build adds no filter. See [MobileBrowser](services.md#mobilebrowser) for details.

Open `examples/example-hello/android` in Android Studio, or build it from the command line. Each example's `android/` is what the build writes, with the example's own id, label, activities, icons, and build types:

```
cd examples/example-hello/android
./gradlew installDebug
```

Maven can also run the Gradle build as its last step. The `android` profiles of `examples/pom.xml` and `examples/example-hello/pom.xml` run the tasks listed in `android.gradle` after the image is built. They run `android/gradlew` in `mobile.bundle.dir`, where the image build has already written it, and skip the step when the property is empty. Tasks and options are separated by spaces:

```
mvn package -Pandroid -pl examples/example-hello -am "-Dandroid.gradle=assembleDebug"
```

The generated module carries only its namespace, `compileSdk`, `minSdk`, Java 8, and the dependency list. The app module compiles at Java 8 too, since Gradle running on GraalVM cannot build the JDK image for a higher level. Its `compileSdk` comes from the `compileSdk` property in the app's `gradle.properties` when there is one, and otherwise from the newest platform installed in the SDK. The app's project owns `targetSdk`, the version, signing, and the build types. A release is `mvn package -Pandroid` followed by `./gradlew bundleRelease` in `android/`, which is what `scripts/ci/android-release.sh` does.

## A JavaFX app

A JavaFX app depends on `mobilefx-host` and implements a _MobileApplication_, as [The JavaFX host](host.md) describes. Its launcher activity comes with the generated module, so the app's own manifest has no activity:

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

## iOS

The library builds on an Apple Silicon Mac with Xcode and Oracle GraalVM 25.6. The `ios` profile builds it for iPhones, and `ios-simulator` builds it for the arm64 simulator. Each puts it into a framework for its SDK, for iOS 15.0 and later:

```
export JAVA_HOME=/path/to/graalvm-25.6/Contents/Home
mvn -Pios package -pl examples/example-hello -am
mvn -Pios-simulator package -pl examples/example-hello -am
```

That leaves `examples/example-hello/target/iphoneos/Hello.framework` and `target/iphonesimulator/Hello.framework`, named after `app.name` like the image. Then open `examples/example-hello/ios/Hello.xcodeproj`, select your team under Signing & Capabilities, and run it. The project embeds `../target/$(PLATFORM_NAME)/Hello.framework` and has the same directory in its framework search paths, so it picks the framework for the SDK it builds for. A `clean` removes both frameworks.

A JavaFX app's project is the `ios/` directory inside the directory passed to the image build as `-Dmobile.bundle.dir`. In the examples, it sits next to the `pom.xml`. The first iOS build writes it when it is missing, like the Android build writes `android/`:

- `ios/App.xcodeproj` with the target and scheme `App`. The product is named after `app.name`, the bundle id is `-Dmobile.app.id` or else the package of the main class, the display name is `-Dmobile.app.label` or else `app.name`, and the deployment target is the image's iOS minimum.
- `ios/App/main.swift` with the main class
- `ios/Info.plist`
- `ios/.gitignore`

The project embeds `../target/$(PLATFORM_NAME)/<app.name>.framework` the same way as the hello example's project. From then on, the project is yours to commit and change, the same way as [`android/`](#android). The build leaves an `ios/` directory alone when it has the app's own `.xcodeproj`, as with the sampler's `ios/Sampler.xcodeproj` and the services example's `ios/Services.xcodeproj`. `examples/example-hellofx/ios` is what the build writes.

The Xcode project, its `Info.plist`, and the signing stay yours. A module can ask for entries in the app's `Info.plist`, such as a usage description, by putting a `META-INF/mobile/ios/Partial-Info.plist` in its jar. Each build collects the entries of all modules on the class path in `target/mobile/ios/Info.plist.sample`.

For a JavaFX app, the `ios/Info.plist` written by the build starts as that sample. An app with its own Xcode project copies the sample once as the target's `Info.plist`. From there you edit the file, including the wording of the usage descriptions. When a module added later by the app needs more entries, the sample shows the ones to copy over. Xcode merges the file with the keys generated by the build settings, and the build settings win.

App Store Connect asks at every upload whether the app uses encryption, unless the `Info.plist` answers with `ITSAppUsesNonExemptEncryption`. No module sets it, because only the app can answer it. Of the examples, only the sampler sets it, to `false`, since it opens no connection. An https connection from the image goes through the TLS of the JDK that built it, not through the system's TLS.

A JavaFX app's Xcode project has one source file, `main.swift`, with two lines, as in `examples/example-hellofx/ios/App/main.swift`:

```
import MobileFxHost
MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` is the Swift package of the host. The `mobilefx-host` jar carries it, and every iOS build writes it to `target/mobile/ios/MobileFxHost`. The generated project uses it from there as a local package, so it always matches the libraries of the build. The projects of the sampler and the services example take it from `mobilefx-host/ios` by its relative path.

The scene manifest in `Info.plist.sample` sets the host's scene delegate, `MobileFxHost.SceneDelegate`, for the app's one scene. Keep this scene manifest in the app's `Info.plist`, and leave Xcode's generated scene manifest (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) off, because the generated one would replace it. iOS 27 creates a restored scene from this entry alone, and terminates an app whose scene has no delegate.

The lowest iOS version is set in one place, `ios.min.version` in the root pom. The build uses it for the native code, the framework, and the simulator's target triple. Xcode cannot read it from the pom, so the project's deployment target (`IPHONEOS_DEPLOYMENT_TARGET`) repeats it, and the `MobileFxHost` package asks for iOS 15 in its `Package.swift`. A higher version in the pom needs the same version in the project.

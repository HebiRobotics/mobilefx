# Building for Android and iOS

Maven compiles an app ahead of time into a native library, the native image, and generates the files that the Android or Xcode project needs. Gradle or Xcode then builds the app for the phone. The commands below use the examples of this repository. [Your own project](your-own-project.md) covers the pom and the projects of an app outside this repository, and [The JavaFX host](host.md) describes what the hosts do once the app runs.

## Android

An Android image builds on Linux x86_64 with Oracle GraalVM 25.6, the Android NDK r29, and an Android SDK with at least one platform. The following commands build `example-hello` from the root of the repository:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn package -Pandroid -pl examples/example-hello -am
```

On Windows or a Mac, use `docker/android`, a Linux x86_64 container with this toolchain. A Mac with Apple Silicon runs it through Rosetta. Without Rosetta, Docker emulates it with QEMU, which is extremely slow. [Getting started](getting-started.md#3-run-it-on-an-android-phone) shows how to turn Rosetta on and run Maven in the container.

### The generated library module

The build creates the image `examples/example-hello/target/Hello.so`, named after `app.name` in the pom. Next to it is `examples/example-hello/target/android`, a Gradle library module that contains:

- the image as `jniLibs/arm64-v8a/libhello.so`
- the Java sources of the Android classes that the modules on the class path bring
- a manifest with their permissions, the name of the library, and, for a JavaFX app, the launcher activity
- a `consumer-rules.pro` that keeps those classes in a build with R8, because native code finds them by name
- a `build.gradle.kts` that declares the Android libraries the modules list

An app includes this one module and nothing else from this repository. This goes into `settings.gradle.kts`:

```
include(":mobile")
project(":mobile").projectDir = file("../target/android")
```

and this into `app/build.gradle.kts`:

```
dependencies {
    implementation(project(":mobile"))
}
```

The Gradle build of the app compiles the Java sources of the module. The module sets only the namespace, `compileSdk`, `minSdk`, Java 8, and the dependency list. The `compileSdk` comes from the `compileSdk` property in the `gradle.properties` of the app if there is one, and otherwise from the newest platform in the SDK at the time of the image build.

The module applies `com.android.library` without a version, so it uses the Android Gradle Plugin of the app. The examples use version 9.5.3. An app can also use a newer one.

`mvn clean` deletes the module. The Gradle project then fails to sync until the Android image is built again.

### The app project

The first Android build also writes a Gradle project for the app, similar to `flutter create`. It goes to `android/` in the directory that the pom passes to the image build as `-Dmobile.bundle.dir`. In the examples that is `${project.basedir}`, so `android/` is next to the `pom.xml`. The project contains:

- `settings.gradle.kts`, which includes the generated module as `:mobile`
- `build.gradle.kts`
- `app/` with a build script and a manifest
- the Gradle wrapper
- `gradle.properties`

From then on, the project is yours to commit and change. Later builds only write files that are missing, so deleting a file brings back the generated version. Upgrades of the libraries arrive through `:mobile`, which every image build writes again.

The build also checks the versions of the Gradle wrapper and the Android Gradle Plugin in the project. If one of them is older than the generated version, the build prints a line such as `android/gradle/wrapper/gradle-wrapper.properties uses Gradle 9.1.0, the generator writes 9.9.3; delete the file to get the current default`.

`gradle.properties` has five properties that `app/build.gradle.kts` and the manifest read:

| Property | Initial value |
|---|---|
| `applicationId` | `-Dmobile.app.id`, or else the package of the main class |
| `label` | the name under the launcher icon, from `-Dmobile.app.label` or else `app.name` |
| `minSdk` | `android.api` in the pom |
| `compileSdk` | the newest platform in the SDK |
| `targetSdk` | the newest platform in the SDK |

`-Dmobile.app.id` and `-Dmobile.app.label` are arguments of the image build. Each one is a separate `<buildArg>` of the `native-maven-plugin` in the pom, like `-Dmobile.app.id` in `examples/example-hello/pom.xml`. The properties in `gradle.properties` can be changed later without another image build. A `-P` option overrides one for a single build, for example `./gradlew installDebug "-PapplicationId=com.example.test"`.

The launcher icon is the default of Android until the manifest of the app sets one, as in `examples/example-services/android`. The version, signing, and the build types are also up to the project. The app compiles at Java 8 like the module, because Gradle running on GraalVM can't build the JDK image for a higher level.

`example-hello` has no JavaFX, so the launcher is a separate activity under `app/src`. This activity calls `MobileHost.start(this)`, which reads the name of the library from the manifest of the generated module.

### Building the app

Open `examples/example-hello/android` in Android Studio, or build it from the command line:

```
cd examples/example-hello/android
./gradlew installDebug
```

Maven can also run the Gradle build as the last step. The `android` profiles of the examples run the tasks in the `android.gradle` property after the image is built, and skip this step when the property is empty. Tasks and options are separated by spaces:

```
mvn package -Pandroid -pl examples/example-hello -am "-Dandroid.gradle=assembleDebug"
```

A release is `mvn package -Pandroid` followed by `./gradlew bundleRelease` in `android/`. The script `scripts/ci/android-release.sh` does both.

### Build properties in a manifest

The manifest of a module can use properties of the image build. For example, `-Dmobile.browser.callbackScheme` sets the lower-case callback scheme for signing in with _MobileBrowser_. The build adds an intent filter for this scheme to the redirect activity. Without the property, there is no filter. See [MobileBrowser](services.md#mobilebrowser) for details.

## A JavaFX app

A JavaFX app depends on `mobilefx-host` and implements a _MobileApplication_, as [The JavaFX host](host.md) describes. The launcher activity is part of the generated module, so the manifest of the app has no activity:

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

## iOS

An iOS image builds on an Apple Silicon Mac with Xcode and Oracle GraalVM 25.6. The `ios` profile builds for iPhones, and `ios-simulator` builds for the arm64 simulator. Both support iOS 15.0 and later:

```
export JAVA_HOME=/path/to/graalvm-25.6/Contents/Home
mvn -Pios package -pl examples/example-hello -am
mvn -Pios-simulator package -pl examples/example-hello -am
```

The results are the frameworks `examples/example-hello/target/iphoneos/Hello.framework` and `target/iphonesimulator/Hello.framework`, named after `app.name` like the image.

To run the app, open `examples/example-hello/ios/Hello.xcodeproj`, select your team under Signing & Capabilities, and start it on a phone or a simulator. The project embeds `../target/$(PLATFORM_NAME)/Hello.framework` and has the same directory in the framework search paths, so it always uses the framework for the selected SDK. `mvn clean` removes both frameworks.

### The Xcode project

For a JavaFX app, the first iOS build writes an Xcode project to `ios/` in the directory passed as `-Dmobile.bundle.dir`, like the Android build writes `android/`. In the examples it is next to the `pom.xml`. The project contains:

- `ios/App.xcodeproj` with the target and scheme `App`
- `ios/App/main.swift` with the main class
- `ios/Info.plist`
- `ios/.gitignore`

The settings of the project come from the pom, including the arguments of the image build:

| Setting | Initial value |
|---|---|
| Product name | `app.name` |
| Bundle id | `-Dmobile.app.id`, or else the package of the main class |
| Display name | `-Dmobile.app.label`, or else `app.name` |
| Deployment target | `ios.min.version` |

The project embeds `../target/$(PLATFORM_NAME)/<app.name>.framework` in the same way as the project of `example-hello`. After the first build, the project is yours to commit and change, including the signing. As with [`android/`](#android), later builds only write files that are missing.

`examples/example-hellofx/ios` is an unchanged example of a generated project. The build does not write a project if `ios/` already has a different `.xcodeproj`, such as `ios/Sampler.xcodeproj` in the sampler and `ios/Services.xcodeproj` in the services example.

### main.swift and MobileFxHost

The only source file in the Xcode project of a JavaFX app is `main.swift`. It has two lines, as in `examples/example-hellofx/ios/App/main.swift`:

```
import MobileFxHost
MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` is the Swift package of the host. It is part of the `mobilefx-host` jar, and every iOS build writes it to `target/mobile/ios/MobileFxHost`. The generated project uses it from there as a local package, so it always matches the libraries of the build. The projects of the sampler and the services example use `mobilefx-host/ios` in this repository instead.

### Info.plist

Modules can ask for entries in the `Info.plist` of the app, such as a usage description. Every build collects the entries of all modules in `target/mobile/ios/Info.plist.sample`.

The generated `ios/Info.plist` starts as a copy of this sample. An app with a different Xcode project copies the sample once as the `Info.plist` of the target. From then on you edit the file, including the wording of the usage descriptions. When the app adds a module later, the sample shows the entries to copy over. Xcode merges the file with the keys generated by the build settings, and the build settings win.

The sample contains a scene manifest that sets `MobileFxHost.SceneDelegate` as the delegate for the only scene of the app. Keep this scene manifest in the `Info.plist`, and leave the one generated by Xcode (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) turned off, because it would replace the entry. iOS 27 creates a restored scene only from this entry, and it terminates an app whose scene has no delegate.

App Store Connect asks at every upload whether the app uses encryption, unless the `Info.plist` contains `ITSAppUsesNonExemptEncryption`. No module sets this key, because only the app can answer the question. Note that https connections in the image use the TLS of the JDK that built it, and not the TLS of the system. The sampler sets the key to `false`, since it opens no connection.

### Minimum iOS version

The lowest iOS version is the property `ios.min.version` in the pom. The build uses it for the native code, the framework, and the target triple of the simulator.

Xcode can't read the version from the pom, so the deployment target of the Xcode project (`IPHONEOS_DEPLOYMENT_TARGET`) has to be changed together with it. The `MobileFxHost` package asks for iOS 15 in `Package.swift`.

# Building for Android and iOS

How the examples of this repository are built and run on a phone. [Your own project](your-own-project.md) has the complete pom of an app outside this repository, [The JavaFX host](host.md) what the hosts do once the app runs.

## Android

The library builds on a Linux x86_64 host with Oracle GraalVM 25.5 and the Android NDK r29. `ANDROID_HOME` is an Android SDK with at least one platform, and the modules' Android classes compile against the `android.jar` of its newest one when the image is built. Run Maven from the repository root:

```
export JAVA_HOME=/path/to/graalvm-25.5
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn package -Pandroid -pl examples/example-hello -am
```

The result is the image `examples/example-hello/target/Hello.so`, named by `app.name` in the app's pom, and next to it `examples/example-hello/target/hello.aar`, an ordinary Android library that contains the image as `libhello.so`, the Android classes of all modules on the class path, a manifest with their permissions and the name of the library, and a `proguard.txt` that keeps those classes in a build with R8, since native code finds them by name. An app depends on that one file and on nothing else from this repository:

```
dependencies {
    implementation(files("../../target/hello.aar"))
}
```

The app project, its manifest and its signing stay yours. `examples/example-hello/target/AndroidManifest.xml.sample` is a manifest with the launcher activity that fits the image, to copy once and edit from there. The activity calls `MobileHost.start(this)`, which finds the library name in the manifest of the library.

Open `examples/example-hello/android` in Android Studio, or build it from the command line. The Gradle projects are Android Studio's template with the `.aar` as their dependency and `minSdk` at `android.api` of the root pom:

```
cd examples/example-hello/android
./gradlew installDebug
```

## A JavaFX app

A JavaFX app depends on `mobilefx-host` and writes a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`, with no entry points and no registration. A plain `Application` is not supported: it starts, but only the launcher connects the theme to the phone's dark mode, text size, keyboard, back and safe area. The Android host is a manifest entry: `FxActivity` reads the name of the app's main class from a meta-data entry, starts the library and runs its `main` on a thread of its own. `examples/example-hellofx/android/app/src/main/AndroidManifest.xml` shows them.

```
mvn package -Pandroid -pl examples/example-hellofx -am
cd examples/example-hellofx/android
./gradlew installDebug
```

## iOS

The library builds on an Apple Silicon Mac with Xcode and Oracle GraalVM 25.5. The `ios` profile builds it for iPhones and `ios-simulator` for the arm64 simulator, each into a framework of its SDK, for iOS 15.0 and later, `ios.min.version` of the root pom, which the Xcode projects repeat as their deployment target:

```
export JAVA_HOME=/path/to/graalvm-25.5/Contents/Home
mvn -Pios package -pl examples/example-hello -am
mvn -Pios-simulator package -pl examples/example-hello -am
```

That leaves `examples/example-hello/target/iphoneos/Hello.framework` and `target/iphonesimulator/Hello.framework`, named like the image by `app.name` in the app's pom. Then open `examples/example-hello/ios/Hello.xcodeproj`, select your team under Signing & Capabilities and run it. The project embeds `../target/$(PLATFORM_NAME)/Hello.framework`, with the same directory in its framework search paths, so it takes the build of the SDK it builds for. A `clean` removes both.

The Xcode project, its `Info.plist` and the signing stay yours. A module can ask for entries in the app's `Info.plist`, a usage description for example, with a `META-INF/mobile/ios/Partial-Info.plist` in its jar. Each build collects what all modules on the class path ask for in `target/mobile/ios/Info.plist.sample`, which you copy into your project once as the target's `Info.plist` and edit from there, the wording of usage descriptions included. Xcode merges it with the keys that the build settings generate, where the build settings win.

App Store Connect asks at every upload whether the app uses encryption, unless the `Info.plist` answers with `ITSAppUsesNonExemptEncryption`. No module sets it, since the answer is the app's. Of the examples only the sampler does, with `false`, as it opens no connection. An https connection of the image goes through the TLS of the JDK that built it, not through the system's.

A JavaFX app's Xcode project has one source file, `main.swift`, with two lines, as in `examples/example-hellofx/ios/HelloFx/main.swift`:

```
import MobileFxHost
MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` is the Swift package in `mobilefx-host/ios`, which the example projects reference by its relative path as a local package. It is not published, so a project outside this repository adds the folder of a checkout as a local package (File, Add Package Dependencies, Add Local) or copies it into its own tree.

The scene manifest in `Info.plist.sample` names the host's scene delegate, `MobileFxHost.SceneDelegate`, for the app's one scene. Keep it in the app's `Info.plist` and leave Xcode's generated scene manifest (`INFOPLIST_KEY_UIApplicationSceneManifest_Generation`) off, since the generated one would replace it: iOS 27 creates a restored scene from this entry alone and stops an app whose scene comes without a delegate.

The lowest iOS version is set in one place, `ios.min.version` in the pom, from which the build takes it for the natives, the framework and the simulator's target triple. Xcode cannot read it from there, so the project's deployment target (`IPHONEOS_DEPLOYMENT_TARGET`) repeats it, and the `MobileFxHost` package asks for iOS 15 in its `Package.swift`. A higher version in the pom needs the same in the project.

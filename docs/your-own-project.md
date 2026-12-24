# Your own project

An app outside of this repository consists of a pom, the Java code, and the Android and Xcode projects that the first builds create. This page describes these parts and the commands that build them. [Getting started](getting-started.md) goes through the same steps one by one.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. The Android container reads its own volume and does not see them, so they go into it as well, from the checkout: docker run --rm -v "${PWD}:/src:ro" -v mobilefx-m2:/root/.m2 mobilefx-android sh -c "cp -r /src /tmp/src && cd /tmp/src && mvn install -DskipTests" -->

## The pom

A new app starts with a copy of [`examples/example-hellofx/pom.xml`](../examples/example-hellofx/pom.xml). It is the complete pom of a JavaFX app without a parent, so it states every version and flag. For an app `MyApp` with the main class `com.example.myapp.MyApp`, change the coordinates, `name`, `description`, `app.name`, and `app.mainClass`. The main class is a _MobileApplication_, like `us.hebi.mobilefx.example.hello.HelloFx` in the example.

The other examples are not a good start for the pom of an app. `example-services` and `example-sampler` inherit their build from `examples/pom.xml`, which is only meant for this repository. `example-hello` has no JavaFX and takes its versions from the root pom.

The services are part of `mobilefx-host`, so they need no other dependency. [Services](services.md) describes them.

### Versions

The versions that belong together are properties at the top of the pom:

- `mobile.version`
- `graalvm.version`
- `openjfx.version`
- `jfx.static.version`
- `jfx.static.feature.version`

They change together with each release of MobileFX, so an upgrade copies all of them from the `example-hellofx` pom of that release. For example, `jfx-static-feature` 1.2 and later contain the JavaFX fixes that MobileFX needs on the phones and in desktop images. An older version still builds the app, but without these fixes.

The jars of the libraries are built for Java 25, so the app has to compile with release 25 as well.

### Name and settings folder

On the desktop, the settings of an app are stored in the system folder for app data, in a folder named after the system property `mobile.app.name`. The pom sets this property to `app.name` for the JVM preview and the desktop image (the app compiled ahead of time into an executable). Without it, the settings are stored in the working directory.

## Building

The Android and Xcode projects are in `android/` and `ios/` next to the pom, as in the examples. These are the builds, and [Building](building.md) lists the host that each of them needs:

```
mvn compile exec:java          # the JVM preview, no native build
mvn -Pandroid package          # target/android, and android/ if it is missing
mvn -Pios package              # target/iphoneos/MyApp.framework, and ios/ if it is missing
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, and ios/ if it is missing
mvn -Pdesktop package          # target/MyApp, an executable for the build host
```

The Android build stops at the library module. `./gradlew installDebug` or `./gradlew bundleRelease` in `android/` then builds the app from it. `scripts/ci/android-release.sh` does the same for a release.

Maven can also run Gradle as the last step of the Android build. The `gradle` execution in the `android` profile and the `android-gradle` profile are there for this. They run the tasks in the `android.gradle` property, for example `mvn -Pandroid package "-Dandroid.gradle=installDebug"`.

### The JVM preview

The JVM preview runs `main` inside the JVM of Maven, with the desktop version of JavaFX from Maven Central. A _MobileApplication_ gets the theme and a window with the size of `getDesktopSize()`, which is a phone by default. The Escape key acts as the back button of Android.

At launch JavaFX logs the harmless warning "Unsupported JavaFX configuration" (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

### Tests

`mvn test` runs the tests of the app on the desktop JVM without a display. Every build that runs past the test phase does this as well. The pom has JUnit Jupiter in the test scope and a surefire property that [Testing an app](testing.md) explains.

### Projects with several modules

`mvn -pl myapp -am compile exec:java` runs the goal in the parent and in every module that the app depends on, also in those without a main class. To avoid an error there, the parent pom of such a project declares the exec plugin with `<skip>true</skip>` and any `<mainClass>`. The module of the app then sets `<skip>false</skip>` and the real main class.

## The Android project

The first Android build writes a Gradle project to `android/`. Later builds only write files that are missing, so the project belongs to the app and should be committed. The location comes from the property `mobile.bundle.dir` in the pom, which is set to `${project.basedir}`. All three phone profiles pass it to the image build as `-Dmobile.bundle.dir`.

The only link between the project and the image is the generated library module `target/android`. `android/settings.gradle.kts` includes it as `:mobile` with `project(":mobile").projectDir = file("../target/android")`, and `android/app/build.gradle.kts` has `implementation(project(":mobile"))`. A new module, permission, main class, or library version arrives through `:mobile`, so the project does not need to change for it.

The manifest of `:mobile` has the permissions of the modules. For a JavaFX app, it also has `FxActivity` as the launcher activity and the name of the main class. The app manifest therefore only has the label and the icon, plus anything that the app adds, such as the intent filters of `example-services`.

`android/gradle.properties` sets the `applicationId`, `label`, `minSdk`, `compileSdk`, and `targetSdk` of the app. The scripts of the project read these properties, and `-P` overrides them. The Android Gradle Plugin itself does not read them. The version, signing, and the build types are in `android/app/build.gradle.kts`. [Building](building.md#android) describes the properties and the generated module.

### Adding the module to an existing app

An Android app that already has a Gradle project needs three things:

- the two `:mobile` lines in `settings.gradle.kts`
- the dependency on `:mobile`
- a `compileSdk=` line in `gradle.properties` with the same value as in the app, so that `:mobile` compiles against the same platform. Without this line, `:mobile` uses the newest platform that was installed in the SDK when the image was built.

### Line endings

A project that is checked out on Windows and built on Linux, for example in a container, has to keep LF line endings in `gradlew` and in shell scripts. Otherwise, Linux can't run them. These two lines in `.gitattributes` take care of it, and `example-hellofx` already has them:

```
*.sh text eol=lf
gradlew text eol=lf
```

## The Xcode project

The first iOS build writes an Xcode project to `ios/` in the same way. It is `ios/App.xcodeproj` with the target and scheme `App`, and [Building](building.md#ios) describes it. The project is set up as follows:

- It embeds `../target/$(PLATFORM_NAME)/MyApp.framework` with Embed & Sign, and it has `$(SRCROOT)/../target/$(PLATFORM_NAME)` in the framework search paths.
- It uses `MobileFxHost` as a local package from `../target/mobile/ios/MobileFxHost`. Every iOS build writes this package.
- `ios/App/main.swift` runs the main class of the app.
- `ios/Info.plist` has the entries that the modules needed at the first build. When the app adds a module later, `target/mobile/ios/Info.plist.sample` shows the new entries.

## C functions and reflection

An app can call C functions through `@CFunction`, like `MobileSensors` does. This needs the dependency `org.graalvm.sdk:nativeimage` at `${graalvm.version}`. [Writing a module with native code](native-modules.md) describes where the C sources go.

An app can also declare reflection metadata with `@Reachable`. This needs `us.hebi.graalvm:reachability-annotations` in the provided scope, and `reachability-processor` of the same version as an annotation processor of the compiler plugin. The root `pom.xml` and `mobilefx-controls/pom.xml` show the setup.

## An app without JavaFX

An app without JavaFX is a library with `@CEntryPoint` functions that a native app calls, like `example-hello`. It uses the pom of `example-hellofx` with these changes:

- It depends on `mobilefx-platform` and `org.graalvm.sdk:nativeimage` instead of `mobilefx-host` and `javafx-controls`.
- It has no `app.mainClass`, no exec plugin, and no `desktop` profile.
- The phone profiles only contain `jdk-mobile-libs`, as in `examples/example-hello/pom.xml`.
- The `android` profile passes `-Dmobile.app.id` as a `<buildArg>`, because there is no main class to take the application id from.

The native app starts the library:

- Android: the activity calls `MobileHost.start(this)`, as in `examples/example-hello/android/app/src/main/java/us/hebi/mobile/example/hello/MainActivity.java`.
- iOS: the app calls `mobile_platform_start()`, as in `examples/example-hello/ios/Hello/HelloApp.swift`.

The iOS build does not write an Xcode project for such an app, because the project files come with `mobilefx-host`.

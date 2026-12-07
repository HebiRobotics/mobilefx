# Your own project

The JavaFX apps `example-services` and `example-sampler` inherit their build from `examples/pom.xml`. That pom serves only the examples here and is not meant to be inherited by other apps. The pom of `example-hello` is complete on its own, apart from the versions it takes from the root pom. Your own app has its own parent, so its pom states every version and flag itself, as the pom of `example-hellofx` does.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. The Android container reads its own volume and does not see them, so they go into it as well, from the checkout: docker run --rm -v "${PWD}:/src:ro" -v mobilefx-m2:/root/.m2 mobilefx-android sh -c "cp -r /src /tmp/src && cd /tmp/src && mvn install -DskipTests" -->

On the desktop, an app's settings are stored in the system's folder for app data. The folder is named after the system property `mobile.app.name`. The examples' poms set it to `app.name` for the JVM preview and the desktop image. Without that property, the settings are stored in the working directory.

The versions pinned by an app change together with each mobile release. They are the properties at the top of `examples/example-hellofx/pom.xml`: `mobile.version`, `graalvm.version`, `openjfx.version`, `jfx.static.version`, and `jfx.static.feature.version`. An app that is behind, for example on an older GraalVM or `jfx-static-feature`, updates all of them from the pom of the release. The JavaFX fixes needed by MobileFX on the phones and in its desktop images are part of `jfx-static-feature` 1.2 and later, so an older version builds the app without them. The libraries' jars are built for Java 25, so an app compiles with release 25 as well.

[`examples/example-hellofx/pom.xml`](../examples/example-hellofx/pom.xml) is the whole pom of a JavaFX app. Its main class is `us.hebi.mobilefx.example.hello.HelloFx`, a _MobileApplication_. An app `MyApp` with the main class `com.example.myapp.MyApp` copies that pom and changes the coordinates, `app.name`, and `app.mainClass`. The services come with `mobilefx-host`, as [Services](services.md) describes. The commands and file names below are those of `MyApp`.

With the host projects next to the pom in `android/` and `ios/`, as in the examples, these are the builds. Each one runs on the host listed for it in [Building](building.md):

```
mvn compile exec:java          # the JVM preview, no native build
mvn -Pandroid package          # target/android, and android/ where it is missing
mvn -Pios package              # target/iphoneos/MyApp.framework, and ios/ where it is missing
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, and ios/ where it is missing
mvn -Pdesktop package          # target/MyApp, an executable for the build host
```

The Android build stops at the library module. `./gradlew installDebug` or `./gradlew bundleRelease` in `android/` then builds the app from it. `scripts/ci/android-release.sh` does the same for a release.

The generated module sets only its namespace, `compileSdk`, `minSdk`, Java 8, and the dependency list. `targetSdk`, the version, signing, and the build types stay in the app's project, as [Building](building.md#android) describes.

The `gradle` execution in the `android` profile and the `android-gradle` profile add an optional last step. It runs the Gradle tasks in `android.gradle` from Maven, for example `mvn -Pandroid package "-Dandroid.gradle=installDebug"`.

The JVM preview runs the app's `main` inside Maven's JVM, with JavaFX from Maven Central for the desktop it runs on. There, a _MobileApplication_ gets the theme and a window of `desktopSize()`, which is phone-sized by default, and Escape acts as Android's back button. Since the main class is not an _Application_, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch. This is expected and harmless.

`mvn test`, like every build that runs past the test phase, runs the app's tests headless on the desktop JVM. It uses JUnit Jupiter in the test scope and the surefire property explained in [Testing an app](testing.md).

In a project of several modules, `mvn -pl myapp -am compile exec:java` runs the goal in each module of the reactor. The parent therefore declares the plugin with `<skip>true</skip>` and a placeholder `<mainClass>`, and the app's module turns it back on.

The Android project depends on the generated library module alone. `android/settings.gradle.kts` includes it as `:mobile` with `project(":mobile").projectDir = file("../target/android")`, and `android/app/build.gradle.kts` has `implementation(project(":mobile"))`. The library's manifest has the permissions of the modules. For a JavaFX app, it also has `FxActivity` as the launcher activity and the main class in the application meta-data. The app's manifest therefore has only its label and icon, plus what the app adds itself, such as the intent filters of `example-services`.

The Android build writes such a project to `android/` in `-Dmobile.bundle.dir`. That is the pom's property `mobile.bundle.dir`, set to `${project.basedir}`. All three phone profiles pass it. The build writes only the missing files, as [Building](building.md#android) describes, so the project belongs to the app, to commit and change. A new module, permission, main class, or library version needs no change to the project.

The project's `gradle.properties` holds the app's `applicationId`, `label`, `compileSdk`, and `targetSdk`, as the table in [Building](building.md#android) lists. The project's scripts read these properties, and `-P` overrides them. The Android Gradle Plugin itself does not read them.

An existing Android app that does not start from the generated project adds three things: the two `:mobile` lines in its `settings.gradle.kts`, the dependency, and a `compileSdk=` line in its `gradle.properties` matching the app's own, so that `:mobile` compiles against the same platform. Without that line, `:mobile` takes the newest platform installed in the SDK.

A project checked out on Windows and built on Linux, for example in a container, has to keep `gradlew` and its shell scripts at LF line endings. Otherwise, the Linux side fails to run them. These are the two lines for them in this repository's `.gitattributes`:

```
*.sh text eol=lf
gradlew text eol=lf
```

The iOS builds write the Xcode project to `ios/` in the same directory and in the same way. It is `ios/App.xcodeproj` with the target and scheme `App`, as [Building](building.md#ios) describes. The project embeds `../target/$(PLATFORM_NAME)/MyApp.framework` with Embed & Sign and has `$(SRCROOT)/../target/$(PLATFORM_NAME)` in its framework search paths. It adds `MobileFxHost` as a local package from `../target/mobile/ios/MobileFxHost`, written by every iOS build, and it runs the app's main class from `ios/App/main.swift`. Its `ios/Info.plist` has the entries needed by the modules, and `target/mobile/ios/Info.plist.sample` shows the entries of a module added later.

An app that calls C functions of its own through `@CFunction`, like those of `MobileNatives`, adds `org.graalvm.sdk:nativeimage` at `${graalvm.version}`. Its C sources go where [Writing a module with native code](native-modules.md) says.

An app that declares its reflection metadata with `@Reachable` adds `us.hebi.graalvm:reachability-annotations` in the provided scope. It also adds `reachability-processor` of the same version as an annotation processor of the compiler plugin. The root `pom.xml` and `mobilefx-controls/pom.xml` set them up this way.

An app without JavaFX is a library with entry points of its own, like `example-hello`. It uses the same pom without `mobilefx-host` and `javafx-controls`, and without `app.mainClass`, the exec plugin, and the `desktop` profile. Its target profiles contain only `jdk-mobile-libs`, as in `examples/example-hello/pom.xml`. It depends on `mobilefx-platform`, and on `org.graalvm.sdk:nativeimage` for its `@CEntryPoint` functions.

Its hosts start the library themselves. The Android activity calls `MobileHost.start(this)`, as `examples/example-hello/android/app/src/main/java/us/hebi/mobile/example/hello/MainActivity.java` does, and an iOS host calls `mobile_platform_start()`, as `examples/example-hello/ios/Hello/HelloApp.swift` does.

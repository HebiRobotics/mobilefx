# Getting started

A MobileFX app runs on the desktop, an Android phone, and an iPhone from the same code. This page takes you from a checkout of this repository to a separate app that runs on all three. The desktop part takes a few minutes. Each phone part needs a toolchain that has to be set up once.

What you can build depends on the operating system of your machine:

- Windows runs the app on the desktop and builds for Android in a container.
- Linux x86_64 runs the app on the desktop and builds for Android without a container.
- A Mac with Apple Silicon runs the app on the desktop and builds for iOS. It also builds for Android in the container, which runs x86_64 code through Rosetta.

The steps start with a copy of the smallest app in this repository, which you then rename. The first Android and iOS builds create the Android and Xcode projects for you. [Your own project](your-own-project.md) explains the pom, and [Building](building.md) explains the toolchains.

## What you need

| To | You need | On |
|---|---|---|
| run on the desktop | a JDK 25 or later without JavaFX as `JAVA_HOME`, and Maven | Windows, macOS, or Linux |
| build for Android | Oracle GraalVM 25.6 as `JAVA_HOME`, the Android NDK r29 as `ANDROID_NDK_HOME`, and an Android SDK with a platform as `ANDROID_HOME` | Linux x86_64, also in WSL |
| build for Android in a container | Docker | Windows or macOS |
| install on an Android phone | Android Studio or the Gradle wrapper, `adb`, and a phone with arm64 and Android 9 or later | any |
| build for iOS | Oracle GraalVM 25.6 as `JAVA_HOME`, and Xcode 26 or later | a Mac with Apple Silicon |
| install on an iPhone | an Apple developer team in Xcode, and iOS 15 or later on the phone | the same Mac |

**The JDK must not contain JavaFX**, so use one such as Temurin or a regular Zulu instead of Zulu FX or Liberica Full ([Troubleshooting](troubleshooting.md#on-the-desktop) has the errors that show up otherwise).

**Oracle GraalVM 25.6** is the release `25.6.5.1`, and the archives are named `graalvm-jdk-25i6-25.0.5.1`. The native images for the phones (the app compiled ahead of time into a library) need exactly this release, because the linked JDK parts were built for it. The archives are available under the GraalVM Free Terms and Conditions:

- [Linux x86_64](https://gds.oracle.com/download/graal/25i6/archive/graalvm-jdk-25i6-25.0.5.1_linux-x64_bin.tar.gz)
- [macOS on Apple Silicon](https://gds.oracle.com/download/graal/25i6/archive/graalvm-jdk-25i6-25.0.5.1_macos-aarch64_bin.tar.gz)

Windows does not need GraalVM, because the Android build runs in a container that downloads a separate copy.

**The Android NDK** can be installed with the SDK manager: `sdkmanager "ndk;29.0.14206865"`.

All versions that belong together are listed as properties at the top of `examples/example-hellofx/pom.xml`, as described in [Your own project](your-own-project.md).

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. The Android container reads its own volume and does not see them, so they go into it as well, from the checkout: docker run --rm -v "${PWD}:/src:ro" -v mobilefx-m2:/root/.m2 mobilefx-android sh -c "cp -r /src /tmp/src && cd /tmp/src && mvn install -DskipTests" -->

## 1. Create the project

Clone this repository, copy `examples/example-hellofx` to a `myapp/` directory outside of the checkout, and rename it:

- Delete `android/`, `ios/`, `target/`, and `README.md`. The first Android and iOS builds create `android/` and `ios/` again with the names of the new app.
- In `pom.xml`, change the `groupId` and `artifactId` of the project at the top, for example to `com.example` and `myapp`. Do not change the ones of the dependencies, such as `mobilefx-host`. Also change `name` and `description`, set `app.name` to `MyApp`, and set `app.mainClass` to `com.example.myapp.MyApp`.
- Move `HelloFx.java` to `src/main/java/com/example/myapp/MyApp.java` and `HelloFxTest.java` to `src/test/java/com/example/myapp/MyAppTest.java`. Then change the packages, and replace `HelloFx` with `MyApp` in both files.

Most of the pom consists of profiles for the phone and desktop images. You can ignore them until step 3.

The directory should then contain the following files:

```
myapp/
    pom.xml
    src/main/java/com/example/myapp/MyApp.java
    src/test/java/com/example/myapp/MyAppTest.java
    .gitattributes
    .gitignore
    .github/workflows/build.yml
```

[Your own project](your-own-project.md) explains the pom and the builds. On GitHub, `build.yml` compiles the app and builds an Android debug apk and an iOS simulator app with the commands from the next steps. This works once `android/` and `ios/` are committed.

`MyApp.java` shows a counter on a page inside a _Shell_. The menu of the app bar has an item to reset the counter:

```java
package com.example.myapp;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFxLauncher;

public class MyApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new MyApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var count = new Label("0");
        var add = new Button("Add one");
        add.setOnAction(event -> count.setText(String.valueOf(Integer.parseInt(count.getText()) + 1)));
        var reset = new MenuItem("Reset");
        reset.setOnAction(event -> count.setText("0"));

        var content = new VBox(16, count, add);
        content.setAlignment(Pos.CENTER);
        var page = new Page("Counter", content);
        page.getTopAppBar().getOverflowItems().add(reset);
        var shell = new Shell();
        shell.addTab("Home", Icons.HOME, page);
        root.setContent(shell);
    }

}
```

A _Page_ adds no padding around the content. This example centers the content. Otherwise a plain _Button_ would start at the left edge of the screen, so a layout typically needs a padding (see [Padding and scrolling](../mobilefx-controls/docs/controls/navigation.md#padding-and-scrolling)). Rows in a _ListGroup_ already have the right insets.

`MyAppTest.java` taps the button and the reset item on the desktop JVM, as described in [Testing an app](testing.md). It also writes a snapshot of the app with the open menu to `target/snapshots`. You can run it with `mvn test`.

The tests print the harmless warning "A restricted method in java.lang.System has been called" (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

## 2. Run it on the desktop

The following command starts the app on the desktop:

```
mvn compile exec:java
```

A phone-sized window opens with the Android look. Add `"-Dmobilefx.style=ios"` to the command to see the iOS look instead. The Escape key acts like the back button on Android. JavaFX logs the harmless warning "Unsupported JavaFX configuration" at launch (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

Most of the development can be done this way. You can also run the main class from the IDE and use the debugger.

<img src="images/getting-started-android.png" width="200" alt="The app with the Android theme after two taps, its menu open">

*The app with the Android theme after two taps, with the menu open. `MyAppTest` writes this picture with a preview of the system bars of a Pixel with Android 16 (`SystemBarsPreview`).*

## 3. Run it on an Android phone

The Android image of the app can only be built on Linux x86_64. Windows and Macs build it in a container with the same toolchain.

### On Linux x86_64, also in WSL

Connect a phone with USB debugging enabled, and run the following commands in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn -Pandroid package
cd android
./gradlew installDebug
```

The following command does both steps at once:

```
mvn -Pandroid package "-Dandroid.gradle=installDebug"
```

### On Windows or a Mac, in a container

The Docker image only needs to be built once. Run the following command in the checkout of this repository:

```
docker build -t mobilefx-android docker/android
```

Then connect a phone with USB debugging enabled, build the app in the container, and install it. Run the commands in `myapp/`. They work in PowerShell and in the shell of a Mac:

```
docker run --rm -v "${PWD}:/app" -v mobilefx-m2:/root/.m2 -v mobilefx-gradle:/root/.gradle -v mobilefx-android-home:/root/.android mobilefx-android mvn -Pandroid package "-Dandroid.gradle=assembleDebug"
adb install android/app/build/outputs/apk/debug/app-debug.apk
```

The container only builds the apk, because it can't access a phone. `adb` on the host then installs the apk.

The Docker image is about 6 GB. Building it downloads Oracle GraalVM under the GraalVM Free Terms and Conditions and accepts the licenses of the Android SDK. Building the Docker image and the first build of the app may each take several minutes.

The volumes keep files between runs:

- `mobilefx-m2` and `mobilefx-gradle` contain the downloads of Maven and Gradle.
- `mobilefx-android-home` contains the debug key that signs the apk. Without it, every run signs with a new key. `adb install` then refuses to replace the installed app, and a Google Maps key registered for the old certificate stops working.

On Windows, Git Bash rewrites the path `/app` unless `MSYS_NO_PATHCONV=1` is set.

The container can only access folders that Docker shares with the virtual machine. Docker Desktop shares `/Users` on a Mac and every drive on Windows. Colima only shares the home directory unless others are added to the `mounts` list. Any other folder shows up empty in the container.

#### Rosetta on a Mac

The Docker image is x86_64, so a Mac runs it through Rosetta, and Docker warns that the platform does not match the host. Rosetta has to be installed with `softwareupdate --install-rosetta` and enabled in Docker:

- Docker Desktop: enable "Use Rosetta for x86_64/amd64 emulation" in the settings
- Colima: `colima start --vm-type vz --vz-rosetta`

Without Rosetta, Docker silently falls back to QEMU, which is much slower. On an M1 with 8 cores and 12 GB for the virtual machine, building the Android image of the sampler took 7 minutes with Rosetta and more than two hours with QEMU.

### What the build writes

The build creates two directories, with or without the container:

- `target/android` is a Gradle library module that every build writes again. It contains the app as the native library `libmy_app.so` (the `app.name` in snake_case), the Android classes and permissions of the modules, and the launcher activity that starts `com.example.myapp.MyApp`.
- `android/` is the Gradle project of the app, which includes the library module as `:mobile`. The first build creates it, and later builds only add missing files, as described in [Building](building.md#android).

The project belongs to the app, so commit `android/` and change it as needed. `android/gradle.properties` contains two values that you may want to change:

- `applicationId` starts as the package of the main class, `com.example.myapp`.
- `label` is the name below the launcher icon, which starts as `MyApp`.

To start with other values, set `-Dmobile.app.id` and `-Dmobile.app.label` in the pom before the first build. Each one is a separate `<buildArg>` of the `native-maven-plugin`, for example `<buildArg>-Dmobile.app.id=com.example.counter</buildArg>`.

After a change to the Java code, run the Maven build and the install again. The Android project does not need to change, even if the app gets other modules, other permissions, or a newer version of the libraries, because they are all part of `:mobile`.

The Gradle step runs on any system. For example, you can build the image on Linux and open the project in Android Studio on another machine. This only requires copying `target/android` along with `android/`.

## 4. Run it on an iPhone

Run the following commands on the Mac in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.6/Contents/Home
mvn -Pios package              # target/iphoneos/MyApp.framework, for a phone
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, for the simulator
```

Each build also writes the Swift package `MobileFxHost` to `target/mobile/ios`. The first build additionally creates the Xcode project of the app in `ios/`:

- `ios/App.xcodeproj` has the target and scheme `App`, which builds `MyApp.app`. The project embeds the framework from `target/` and uses `MobileFxHost` from `target/mobile/ios/MobileFxHost`.
- `ios/App/main.swift` starts `com.example.myapp.MyApp`.
- `ios/Info.plist` has the scene manifest with `MobileFxHost.SceneDelegate`.

The bundle id starts as the package of the main class, `com.example.myapp`, and the name below the icon starts as `MyApp`. To start with other values, set `-Dmobile.app.id` and `-Dmobile.app.label` in the pom before the first build, in the same way as for Android.

The project belongs to the app, so commit `ios/` and change it as needed. As with `android/`, later builds only add missing files.

To run the app, open `ios/App.xcodeproj`, select your team under Signing & Capabilities, and start it on a phone or a simulator.

If you later add a module that needs a usage description, the build writes the new entries to `target/mobile/ios/Info.plist.sample`. Copy them into `ios/Info.plist`.

### From the command line

The app can also be built, installed, and started in a simulator without opening Xcode. This requires a running simulator:

- `xcrun simctl list devices available` lists the simulators with their ids.
- `xcrun simctl boot <udid>` starts the simulator with this id.
- `open -a Simulator` shows it.

Then run `mvn -Pios-simulator package` and the following commands:

```
xcodebuild -project ios/App.xcodeproj -scheme App -destination 'generic/platform=iOS Simulator' -derivedDataPath ios/build build
xcrun simctl install booted ios/build/Build/Products/Debug-iphonesimulator/MyApp.app
xcrun simctl launch booted com.example.myapp
```

## Where to go from here

- [Components](components.md) and the [controls reference](../mobilefx-controls/README.md#controls) list what screens can be built from. The sampler (`examples/example-sampler`) shows each control in motion.
- [Theming](theming.md) covers the brand color and custom styles.
- [Testing](testing.md) covers tests that tap and type on the desktop JVM.
- [Services](services.md) covers sensors, the camera, location, files, and settings.
- [Coming from desktop JavaFX](from-desktop-javafx.md) lists what is different on a phone.
- [Troubleshooting](troubleshooting.md) helps when something does not start.
- [Store publishing](store-publishing.md) covers Google Play and TestFlight.

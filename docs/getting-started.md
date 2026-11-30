# Getting started

From a checkout of this repository to an app of your own that runs on the desktop, on an Android phone and on an iPhone. The desktop part takes a few minutes. The phone parts each need their toolchain once.

What a machine can do depends on its system. On Windows the app runs on the desktop and builds for Android in a container, and there is no iOS build. Linux x86_64 does the same without the container. An Apple Silicon Mac does all three, Android in a container as on Windows. An Intel Mac builds for Android in the container and has no iOS build.

The steps start from a copy of the smallest app of this repository under your own names, and let the first Android and iOS builds write the Android and Xcode projects. [Your own project](your-own-project.md) explains every line of the pom, and [Building](building.md) the toolchains.

## What you need

| To | You need | On |
|---|---|---|
| run on the desktop | a JDK 25 or later as `JAVA_HOME` and Maven | Windows, macOS or Linux |
| build for Android | Oracle GraalVM 25.6 as `JAVA_HOME`, the Android NDK r29 as `ANDROID_NDK_HOME`, an Android SDK with a platform as `ANDROID_HOME` | Linux x86_64, also in WSL |
| build for Android in a container | Docker | Windows or macOS |
| install on an Android phone | Android Studio or the Gradle wrapper, `adb`, a phone with arm64 and Android 9 or later | any |
| build for iOS | Oracle GraalVM 25.6 as `JAVA_HOME`, Xcode 26 or later | a Mac with Apple Silicon |
| install on an iPhone | an Apple developer team in Xcode, iOS 15 or later | the same Mac |

Oracle GraalVM 25.6 is the release `25.6.5.1`, whose archives are named `graalvm-jdk-25i6-25.0.5.1`. The phone images need exactly this release, since the JDK parts they link were built for it. The archives are [Linux x86_64](https://gds.oracle.com/download/graal/25i6/archive/graalvm-jdk-25i6-25.0.5.1_linux-x64_bin.tar.gz) and [macOS on Apple Silicon](https://gds.oracle.com/download/graal/25i6/archive/graalvm-jdk-25i6-25.0.5.1_macos-aarch64_bin.tar.gz), under the GraalVM Free Terms and Conditions. Windows needs none, since its Android build runs in the container, which downloads its own. The NDK comes from the SDK manager with `sdkmanager "ndk;29.0.14206865"`.

A JDK that bundles JavaFX, such as Zulu FX or Liberica Full, puts its own JavaFX ahead of the app's, and the app then logs CSS errors and its tests fail.

The exact versions that belong together are in the table of [Your own project](your-own-project.md).

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. The Android container reads its own volume and does not see them, so they go into it as well, from the checkout: docker run --rm -v "${PWD}:/src:ro" -v mobilefx-m2:/root/.m2 mobilefx-android sh -c "cp -r /src /tmp/src && cd /tmp/src && mvn install -DskipTests" -->

## 1. Create the project

Clone this repository, copy its `examples/example-hellofx` to a `myapp/` outside of the checkout and make it yours:

- Delete `android/`, `ios/`, `target/` and `README.md`. The first Android and iOS builds write `android/` and `ios/` again under the app's names.
- In `pom.xml`, change the project's own `groupId` and `artifactId` at the top, for example to `com.example` and `myapp`, and leave those of the dependencies such as `mobilefx-host` as they are. Change `name` and `description` too, `app.name` to `MyApp` and `app.mainClass` to `com.example.myapp.MyApp`.
- Move `HelloFx.java` to `src/main/java/com/example/myapp/MyApp.java` and `HelloFxTest.java` to `src/test/java/com/example/myapp/MyAppTest.java`, and change their packages and `HelloFx` to `MyApp` in both.

That leaves:

```
myapp/
    pom.xml
    src/main/java/com/example/myapp/MyApp.java
    src/test/java/com/example/myapp/MyAppTest.java
    .gitattributes
    .gitignore
    .github/workflows/build.yml
```

[Your own project](your-own-project.md) explains every line of the pom. An app that uses the network adds `mobile-network`, as that page says. `build.yml` compiles the app and builds an Android debug apk and an iOS simulator app on GitHub with the commands of the next steps, once `android/` and `ios/` are committed.

`MyApp.java` is a counter on a page of a `Shell`, with a reset in the menu of the page's app bar:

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

`MyAppTest.java` taps the button and the reset on the desktop JVM, as [Testing an app](testing.md) describes, and writes the app with its menu open to `target/snapshots`. `mvn test` runs it.

## 2. Run it on the desktop

```
mvn compile exec:java
```

A window of a phone's size opens with the Android look. `mvn compile exec:java -Dmobilefx.controls.platform=ios` shows the iOS look, and Escape is Android's back. JavaFX logs "Unsupported JavaFX configuration" at launch, which is expected.

This is where an app is developed. Run the main class from the IDE the same way, with its debugger.

<img src="images/getting-started-android.png" width="200" alt="The app with the Android theme after two taps, its menu open">

*The app with the Android theme after two taps, its menu open, as `MyAppTest` writes it with a preview of Android's system bars, a Pixel's on Android 16 (`SystemBarsPreview`).*

## 3. Run it on an Android phone

The app's image builds on Linux x86_64. Windows and Macs build it in a container that has the same toolchain.

### On Linux x86_64, also in WSL

In `myapp/`, with a phone connected and USB debugging on:

```
export JAVA_HOME=/path/to/graalvm-25.6
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn -Pandroid package
cd android
./gradlew installDebug
```

`mvn -Pandroid package "-Dandroid.gradle=installDebug"` does both in one command.

### On Windows or a Mac, in a container

Build the container of `docker/android` once, in the checkout of this repository:

```
docker build -t mobilefx-android docker/android
```

Then build the app in it, from `myapp/`, and install it with a phone connected and USB debugging on. The lines are for PowerShell, and work in a Mac's shell as they are:

```
docker run --rm -v "${PWD}:/app" -v mobilefx-m2:/root/.m2 -v mobilefx-gradle:/root/.gradle mobilefx-android mvn -Pandroid package "-Dandroid.gradle=assembleDebug"
adb install android/app/build/outputs/apk/debug/app-debug.apk
```

The image is about 6 GB, and building it downloads Oracle GraalVM under the GraalVM Free Terms and Conditions and accepts the Android SDK's licenses. The volumes `mobilefx-m2` and `mobilefx-gradle` keep the downloads between runs. Building the image and the app's first build may each take several minutes.

A container sees no phone, so it builds the apk and `adb` on the host installs it. The image is x86_64 on every host, which an Intel Mac runs natively and a Mac with Apple silicon emulates, which is slower, with a warning from Docker that the platform does not match the host. Git Bash on Windows rewrites the path `/app` unless `MSYS_NO_PATHCONV=1` is set. The container sees only folders that Docker shares with its virtual machine: Docker Desktop shares `/Users` on a Mac and every drive on Windows, Colima only the home directory unless its `mounts` list names others. A folder outside them is empty in the container.

### What the build writes

Either way the build writes two directories:

- `target/android` is a Gradle library module that every build writes again. It has the app as the native library `libmy_app.so`, which is `app.name` in snake_case, the Android classes of the modules, their permissions and the launcher activity that starts `com.example.myapp.MyApp`.
- `android/` is the app's Gradle project, which includes that module as `:mobile`. Only the first build writes it.

`android/gradle.properties` has `applicationId`, which starts as the package of the main class, `com.example.myapp`, and `label`, the name under the launcher icon, which starts as `MyApp`. `-Dmobile.app.id` and `-Dmobile.app.label` on the first build give others, and the file is yours to change after it.

Commit `android/`. Later builds write only the files that are missing, so deleting one brings back the current default.

The Gradle step runs on any system, so the image can be built on Linux and the project opened in Android Studio elsewhere, as long as `target/android` comes along next to `android/`.

After a change to the Java code, the Maven build and the install run again. The Android project stays as it is, also when the app gets other modules or permissions or a newer version of the libraries, which arrive through `:mobile`.

## 4. Run it on an iPhone

On the Mac, in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.6/Contents/Home
mvn -Pios package              # target/iphoneos/MyApp.framework, for a phone
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, for the simulator
```

Each build also writes the Swift package `MobileFxHost` to `target/mobile/ios`, and the first one writes `ios/`, the app's Xcode project, as the Android build writes `android/`:

- `ios/App.xcodeproj` has the target and scheme `App`, which builds `MyApp.app` with the bundle id `com.example.myapp`, the package of the main class, and the name `MyApp` under the icon. `-Dmobile.app.id` and `-Dmobile.app.label` on the first build give others. It embeds the framework from `target/` and takes `MobileFxHost` from `target/mobile/ios/MobileFxHost`.
- `ios/App/main.swift` starts `com.example.myapp.MyApp`.
- `ios/Info.plist` has the scene manifest with `MobileFxHost.SceneDelegate`.

Commit `ios/`. Later builds write only the files that are missing, so deleting one brings back the current default.

Open `ios/App.xcodeproj`, select your team under Signing & Capabilities and run it on the phone or a simulator. When the app later adds a module that needs a usage description, the build writes the new entries to `target/mobile/ios/Info.plist.sample` to copy into `ios/Info.plist`.

### From the command line

`xcrun simctl list devices available` lists the simulators with their ids, `xcrun simctl boot <udid>` boots one of them and `open -a Simulator` shows it. With a simulator booted and after `mvn -Pios-simulator package`, Xcode's command line tools build, install and start the app without opening Xcode:

```
xcodebuild -project ios/App.xcodeproj -scheme App -destination 'generic/platform=iOS Simulator' -derivedDataPath ios/build build
xcrun simctl install booted ios/build/Build/Products/Debug-iphonesimulator/MyApp.app
xcrun simctl launch booted com.example.myapp
```

## Where to go from here

- [Components](components.md) and the [controls reference](../mobilefx-controls/README.md#controls) for what to build screens from, and the sampler (`examples/example-sampler`) to see each control move.
- [Theming](theming.md) for the brand color and the app's own styles.
- [Testing](testing.md) for tests that tap and type on the desktop JVM.
- [Services](services.md) for sensors, the camera, location, files and settings.
- [Coming from desktop JavaFX](from-desktop-javafx.md) for what differs on a phone.
- [Troubleshooting](troubleshooting.md) when something does not start.
- [Store publishing](store-publishing.md) for Google Play and TestFlight.

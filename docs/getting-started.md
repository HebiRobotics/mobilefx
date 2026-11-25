# Getting started

From an empty directory to an app that runs on the desktop, on an Android phone and on an iPhone. The desktop part takes a few minutes and needs only a JDK. The phone parts each need their toolchain once.

The steps start from a copy of the smallest app of this repository under your own names, and let the first Android and iOS builds write the Android and Xcode projects. [Your own project](your-own-project.md) explains every line of the pom, and [Building](building.md) the toolchains.

## What you need

| To | You need | On |
|---|---|---|
| run on the desktop | a JDK 25 and Maven | Windows, macOS or Linux |
| build for Android | Oracle GraalVM 25.5 as `JAVA_HOME`, the Android NDK r29 as `ANDROID_NDK_HOME`, an Android SDK with a platform as `ANDROID_HOME` | Linux x86_64, also in a container or WSL |
| install on an Android phone | Android Studio or the Gradle wrapper, `adb`, a phone with arm64 and Android 9 or later | any |
| build for iOS | Oracle GraalVM 25.5 as `JAVA_HOME`, Xcode | a Mac with Apple Silicon |
| install on an iPhone | an Apple developer team in Xcode, iOS 15 or later | the same Mac |

The exact versions that belong together are in the table of [Your own project](your-own-project.md).

## 1. Install the libraries

They are not on Maven Central yet. In a checkout of this repository:

```
mvn install -DskipTests
```

## 2. Create the project

Copy `examples/example-hellofx` of this repository to `myapp/` and make it yours:

- Delete `android/`, `ios/`, `target/` and `README.md`. The first Android and iOS builds write `android/` and `ios/` again under the app's names.
- In `pom.xml`, change `groupId`, `artifactId`, `name` and `description`, `app.name` to `MyApp` and `app.mainClass` to `com.example.myapp.MyApp`.
- Move `HelloFx.java` to `src/main/java/com/example/myapp/MyApp.java` and change its package and class name.

That leaves:

```
myapp/
    pom.xml
    src/main/java/com/example/myapp/MyApp.java
    .gitattributes
    .gitignore
    .github/workflows/build.yml
```

[Your own project](your-own-project.md) explains every line of the pom. An app that uses the network adds `mobile-network`, as that page says. `build.yml` compiles the app and builds an Android debug apk and an iOS simulator app on GitHub with the commands of the next steps, once `android/` and `ios/` are committed and the libraries are on Maven Central; until then it cannot resolve them.

`MyApp.java` has a label and a button that counts its taps:

```java
package com.example.myapp;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.MobileFxLauncher;

public class MyApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new MyApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        Label label = new Label("Hello from JavaFX on " + System.getProperty("os.name"));
        Button button = new Button("Taps: 0");
        button.setOnAction(event -> button.setText("Taps: " + ++taps));
        VBox content = new VBox(24, label, button);
        content.setAlignment(Pos.CENTER);
        content.paddingProperty().bind(MobileFx.safeAreaProperty());
        root.setContent(content);
    }

    private int taps;

}
```

## 3. Run it on the desktop

```
mvn compile exec:java
```

A window of a phone's size opens with the Android look. `mvn compile exec:java -Dmobilefx.controls.platform=ios` shows the iOS look, and Escape is Android's back. JavaFX logs "Unsupported JavaFX configuration" at launch, which is expected.

This is where an app is developed. Run the main class from the IDE the same way, with its debugger.

## 4. Run it on an Android phone

On the Linux host, in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.5
export ANDROID_NDK_HOME=/path/to/android-ndk-r29
export ANDROID_HOME=/path/to/android-sdk
mvn -Pandroid package
```

On Windows or a Mac, the container of `docker/android` in this repository has that toolchain. Build it once in the checkout of step 1 and install the libraries into its Maven repository, then build the app in it:

```
docker build -t mobilefx-android docker/android
docker run --rm -v "${PWD}:/repo" -v m2:/root/.m2 -w /repo mobilefx-android mvn install -DskipTests
cd myapp
docker run --rm -v "${PWD}:/app" -v m2:/root/.m2 -v gradle:/root/.gradle mobilefx-android mvn -Pandroid package "-Dandroid.gradle=assembleDebug"
adb install android/app/build/outputs/apk/debug/app-debug.apk
```

The volumes `m2` and `gradle` keep the downloads between runs. A container sees no phone, so it builds the apk and `adb` on the host installs it. On a Mac with Apple silicon Docker runs the x86_64 image emulated, which is slower.

That writes `target/android`, a Gradle library module with the app as the native library `libmy_app.so`, `app.name` in snake_case, the Android classes of the modules, their permissions and the launcher activity that starts `com.example.myapp.MyApp`. The first build also writes `android/`, the app's Gradle project, which includes it as `:mobile`. Its `gradle.properties` has `applicationId`, the package of the main class, `com.example.myapp`, and `label`, the name under the launcher icon, `MyApp`; `-Dmobile.app.id` and `-Dmobile.app.label` on the first build give others, and the file is yours to change after it. Commit `android/`: later builds write only the files that are missing, so deleting one brings back the current default.

Then, with a phone connected and USB debugging on:

```
cd android
./gradlew installDebug
```

`mvn -Pandroid package "-Dandroid.gradle=installDebug"` does both in one command. The Gradle step runs on any system, so the image can be built on Linux and the project opened in Android Studio elsewhere, as long as `target/android` comes along next to `android/`. After a change to the Java code, both commands run again, and the Android project stays as it is, also when the app gets other modules or permissions or a newer version of the libraries, which arrive through `:mobile`.

## 5. Run it on an iPhone

On the Mac, in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.5/Contents/Home
mvn -Pios package              # target/iphoneos/MyApp.framework, for a phone
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, for the simulator
```

Each build also writes the Swift package `MobileFxHost` to `target/mobile/ios`, and the first one writes `ios/`, the app's Xcode project, as the Android build writes `android/`. `ios/App.xcodeproj` has the target and scheme `App`, which builds `MyApp.app` with the bundle id `com.example.myapp`, the package of the main class, and the name `MyApp` under the icon; `-Dmobile.app.id` and `-Dmobile.app.label` on the first build give others. It embeds the framework from `target/` and takes `MobileFxHost` from `target/mobile/ios/MobileFxHost`. `ios/App/main.swift` starts `com.example.myapp.MyApp`, and `ios/Info.plist` has the scene manifest with `MobileFxHost.SceneDelegate`. Commit `ios/`: later builds write only the files that are missing, so deleting one brings back the current default.

Open `ios/App.xcodeproj`, select your team under Signing & Capabilities and run it on the phone or a simulator. When the app later adds a module that needs a usage description, the build writes the new entries to `target/mobile/ios/Info.plist.sample` to copy into `ios/Info.plist`.

### From the command line

With a simulator booted and after `mvn -Pios-simulator package`, Xcode's command line tools build, install and start the app without opening Xcode:

```
xcodebuild -project ios/App.xcodeproj -scheme App -destination 'generic/platform=iOS Simulator' -derivedDataPath ios/build build
xcrun simctl install booted ios/build/Build/Products/Debug-iphonesimulator/MyApp.app
xcrun simctl launch booted com.example.myapp
```

## Where to go from here

- [Components](components.md) and the [controls README](../mobilefx-controls/README.md) for what to build screens from, and the sampler (`examples/example-sampler`) to see each control move.
- [Theming](theming.md) for the brand color and the app's own styles.
- [Testing](testing.md) for tests that tap and type on the desktop JVM.
- [Services](services.md) for sensors, the camera, location, files and settings.
- [Coming from desktop JavaFX](from-desktop-javafx.md) for what differs on a phone.
- [Troubleshooting](troubleshooting.md) when something does not start.
- [Store publishing](store-publishing.md) for Google Play and TestFlight.

# Getting started

From an empty directory to an app that runs on the desktop, on an Android phone and on an iPhone. The desktop part takes a few minutes and needs only a JDK. The phone parts each need their toolchain once.

The steps start from `examples/example-hellofx`, the smallest app of this repository, and copy its two host projects. [Your own project](your-own-project.md) explains every line of the pom, and [Building](building.md) the toolchains.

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

```
myapp/
    pom.xml
    src/main/java/com/example/myapp/MyApp.java
    android/        a copy of examples/example-hellofx/android
    ios/            a copy of examples/example-hellofx/ios
```

Copy the pom from [Your own project](your-own-project.md), the one of `example-hellofx`, and change its coordinates, `app.name` to `MyApp` and `app.mainClass` to `com.example.myapp.MyApp`. An app that uses the network adds `mobile-network`, as that page says.

`MyApp.java`:

```java
package com.example.myapp;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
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
        var count = new Label("No taps yet");
        var tap = new Button("Tap");
        tap.setOnAction(event -> count.setText("Taps: " + ++taps));

        var shell = new Shell();
        shell.addTab("Hello", Icons.HOME, new Page("Hello", new VBox(16, count, tap)));
        shell.addTab("About", Icons.SETTINGS, new Page("About", new Label("My first MobileFX app")));
        root.setContent(shell);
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

That writes `target/my_app.aar`: the app as a native library, the Android classes of the modules and their permissions. The name is `app.name` in snake_case.

Three places in the copied `android/` project name the hello example and change:

| File | Change |
|---|---|
| `settings.gradle.kts` | `rootProject.name` |
| `app/build.gradle.kts` | `namespace` and `applicationId` to the app's id, e.g. `com.example.myapp`, and the dependency to `files("../../target/my_app.aar")` |
| `app/src/main/AndroidManifest.xml` | `android:label`, and the meta-data value to `com.example.myapp.MyApp` |

Then, with a phone connected and USB debugging on:

```
cd android
./gradlew installDebug
```

The Gradle step runs on any system, so the `.aar` can be built on Linux and the project opened in Android Studio elsewhere. After a change to the Java code, both commands run again.

## 5. Run it on an iPhone

On the Mac, in `myapp/`:

```
export JAVA_HOME=/path/to/graalvm-25.5/Contents/Home
mvn -Pios package              # target/iphoneos/MyApp.framework, for a phone
mvn -Pios-simulator package    # target/iphonesimulator/MyApp.framework, for the simulator
```

The copied `ios/` project names the hello example in more places than the Android one:

1. Rename the folder `HelloFx` to `MyApp` and `HelloFx.xcodeproj` to `MyApp.xcodeproj`, and replace `HelloFx` by `MyApp` throughout `MyApp.xcodeproj/project.pbxproj`. The framework the project embeds is then `../target/$(PLATFORM_NAME)/MyApp.framework`.
2. In the same file set `PRODUCT_BUNDLE_IDENTIFIER` to the app's id.
3. The project refers to the Swift package `MobileFxHost` by the path `../../../mobilefx-host/ios`, which only fits inside this repository. Copy the folder `mobilefx-host/ios` of the checkout into the project, e.g. as `ios/MobileFxHost`, and change `relativePath` in `project.pbxproj` to `MobileFxHost`. Xcode's File, Add Package Dependencies, Add Local does the same.
4. In `MyApp/main.swift` name the app's class: `MobileFxHost.run(application: "com.example.myapp.MyApp")`.

Open `ios/MyApp.xcodeproj`, select your team under Signing & Capabilities and run it on the phone or a simulator. `MyApp/Info.plist` keeps the scene manifest with `MobileFxHost.SceneDelegate`. When the app later adds a module that needs a usage description, the build writes the new entries to `target/mobile/ios/Info.plist.sample` to copy from.

## Where to go from here

- [Components](components.md) and the [controls README](../mobilefx-controls/README.md) for what to build screens from, and the sampler (`examples/example-sampler`) to see each control move.
- [Theming](theming.md) for the brand color and the app's own styles.
- [Testing](testing.md) for tests that tap and type on the desktop JVM.
- [Services](services.md) for sensors, the camera, location, files and settings.
- [Coming from desktop JavaFX](from-desktop-javafx.md) for what differs on a phone.
- [Troubleshooting](troubleshooting.md) when something does not start.
- [Store publishing](store-publishing.md) for Google Play and TestFlight.

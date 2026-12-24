# mobilefx-host

This module adds what a JavaFX app needs on a phone on top of `mobilefx-platform`. It launches the app's main class inside the image, provides the surface JavaFX renders into, and handles touches, the software keyboard, the safe area, and the screen reader. We keep the platform free of JavaFX, so a library without a user interface does not need this module. On the desktop JVM the same app runs in a window with the theme, so it can be tried without a phone.

An app depends on this module. It also brings in `mobilefx-platform` with its services and `mobilefx-controls`.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

The app implements _MobileApplication_, and its `main` calls `MobileFxLauncher.launch`, as `examples/example-hellofx/src/main/java/us/hebi/mobilefx/example/hello/HelloFx.java` does. The app fills a _MobileRoot_ in `start`. The host connects the theme to the phone's dark mode and reduced motion, and handles the keyboard, the back action, and the app state. On the desktop the app only gets the theme, in a window of `desktopSize()`. The app class is the image's main class. It is set as `mainClass` next to `imageName` in the app's pom, and the hosts launch it by name.

```java
public class MyApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new MyApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var content = new VBox(new Label("Hello"));
        content.paddingProperty().bind(MobileFx.safeAreaProperty());
        root.setContent(content);
    }

}
```

On Android the host is the activity `FxActivity`, declared by the jar's manifest as the launcher activity of the generated library. The library's manifest also sets the main class (the native plugin's `mainClass`) in the application meta-data `us.hebi.mobile.main`, and `FxActivity` launches that class. The app's own manifest needs neither.

On the phones the host connects the theme to the dark mode and the reduced motion setting of the system, and it handles the keyboard, the back action, and the app state. On the desktop the app only gets the theme and a window with the size of `getDesktopSize()`.

## Android

The host is the activity `FxActivity`. The generated library declares it as the launcher activity in its manifest, together with the name of the main class (`us.hebi.mobile.main` in the application meta-data). The app does not need to add either of them to its manifest.

## iOS

The host is the Swift package `MobileFxHost` in the `ios/` directory of this module. It is included in the jar, and every iOS build copies it to `target/mobile/ios/MobileFxHost`. The generated Xcode project uses it from there as a local package. The Xcode projects of `example-sampler` and `example-services` use the relative path `../../../mobilefx-host/ios` instead.

The `main.swift` of the Xcode project has two lines:

```swift
import MobileFxHost
MobileFxHost.run(application: "com.example.myapp.MyApp")
```

The host also needs a scene manifest that sets its scene delegate, `MobileFxHost.SceneDelegate`. The build writes it to `target/mobile/ios/Info.plist.sample`, to be copied into the app's `Info.plist`.

_MobileFx_ has read-only properties for the app state, the dark appearance, the orientation, the safe area, and the software keyboard, updated on the FX thread. On the phones the system decides whether a password field shows the last typed character. On the desktop and in kiosk mode it is off by default, and `setShowPasswords(true)` turns it on. Two developer switches are read as system properties. `-Dmobilefx.frameCounter=true` turns on the frame counter before its first use, and `-Dmobilefx.screenReader=true` keeps the accessibility tree active when no screen reader is running. [The JavaFX host](../docs/host.md) and [Building](../docs/building.md) describe the hosts in more detail. [Modules](../docs/modules.md) describes the camera preview, web view, video player, and map that this module provides as nodes, and [Your own project](../docs/your-own-project.md) describes an app's pom.

## License

This module is under the [Apache License 2.0](../LICENSE), like the other modules of this repository. The one exception is `internal/bugfixes/AndroidColorGlyphScale.java`, which is derived from JavaFX and stays under JavaFX's GPL 2 with the Classpath Exception ([LICENSE-GPL](LICENSE-GPL)). The JavaFX fixes this module relies on, and the render hooks behind its counters, ship with `jfx-static-feature` under JavaFX's license.

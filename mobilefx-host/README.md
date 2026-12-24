# mobilefx-host

`mobilefx-host` runs a JavaFX app inside a native Android or iOS app. It launches the main class of the app, provides the surface that JavaFX renders into, and handles touches, the software keyboard, the safe area, and the screen reader. On the desktop JVM the same app runs in a window with the theme, so it can be tried without a phone.

This module also brings in `mobilefx-controls` and `mobilefx-platform` with its services. We keep the platform free of JavaFX, so a library without a user interface only needs `mobilefx-platform`.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

## Usage

The app implements _MobileApplication_, fills a _MobileRoot_ in `start`, and calls `MobileFxLauncher.launch` in `main`:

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

The class with the `main` method is set as `mainClass` next to `imageName` in the pom of the app, and the hosts launch it by name. A complete example is `examples/example-hellofx`.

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

The host also needs a scene manifest with the scene delegate `MobileFxHost.SceneDelegate`. The build writes it to `target/mobile/ios/Info.plist.sample`. Copy it from there into the `Info.plist` of the app.

## MobileFx

_MobileFx_ has read-only properties for the state of the phone, such as the app state, the dark appearance, the orientation, the safe area, and the software keyboard. They change on the FX thread.

Password fields can show the last typed character. On the phones the system decides this. On the desktop and in kiosk mode it is off by default, and `MobileFx.setShowPasswords(true)` turns it on.

There are two system properties for developers:

- `-Dmobilefx.frameCounter=true` shows the frame counter from the start.
- `-Dmobilefx.screenReader=true` keeps the accessibility tree active even if no screen reader is running.

## More

- [The JavaFX host](../docs/host.md) describes what the host does at runtime.
- [Building](../docs/building.md) has the build commands for each platform.
- [Modules](../docs/modules.md) describes the nodes for the camera preview, web view, video player, and map.
- [Your own project](../docs/your-own-project.md) describes the pom of an app.

## License

This module is under the [Apache License 2.0](../LICENSE), like the other modules of this repository. The one exception is `internal/bugfixes/AndroidColorGlyphScale.java`. It is derived from JavaFX and stays under the GPL 2 with the Classpath Exception ([LICENSE-GPL](LICENSE-GPL)).

The JavaFX fixes that this module relies on and the render hooks behind the counters are part of `jfx-static-feature`, which is under the license of JavaFX.

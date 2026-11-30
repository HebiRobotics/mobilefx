# mobilefx-host

What a JavaFX app needs on a phone on top of `mobilefx-platform`: the launch of the app's main class inside the image, the surface JavaFX renders into, touches, the software keyboard, the safe area and the bridge to the screen reader. The platform stays free of JavaFX, so a library without a user interface does not need this one. On the desktop JVM the same app runs in a window with the theme, so it can be tried without a phone.

An app depends on it, which brings `mobilefx-platform` with its services and `mobilefx-controls` along.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

The app is a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`, as `examples/example-hellofx/src/main/java/us/hebi/mobilefx/example/hello/HelloFx.java` does. It fills a `MobileRoot` in `start` and gets the theme wired to the phone's dark mode, reduced motion, keyboard, back and app state. On the desktop it gets the theme only, in a window of `desktopSize()`. The main class is the image's, `mainClass` next to `imageName` in the app's pom, and the hosts launch it by name.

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

On Android the host is the activity `FxActivity`, which the jar's manifest declares as the launcher activity of the generated library. That library's manifest also carries the main class, `mainClass` of the native plugin, as the application meta-data `us.hebi.mobile.main`, which `FxActivity` launches, so the app's manifest needs neither the activity nor the class.

On iOS the host is the Swift package `MobileFxHost` in `ios/` of this module, which the jar carries and every iOS build writes to `target/mobile/ios/MobileFxHost`. The Xcode project that the build writes adds it from there as a local package, the sampler's and the services example's by the relative path `../../../mobilefx-host/ios`, and its `main.swift` has two lines:

```swift
import MobileFxHost
MobileFxHost.run(application: "com.example.myapp.MyApp")
```

The jar also asks for the scene manifest with the host's scene delegate, `MobileFxHost.SceneDelegate`, which the build writes into `target/mobile/ios/Info.plist.sample` for the app's `Info.plist`.

`MobileFx` has what an app binds to as read-only properties on the FX thread: the app state, the dark appearance, the orientation, the safe area and the software keyboard. `setShowPasswords(true)` lets a password field show the last typed character on the desktop and in kiosk mode, where it is off by default, as the system decides it on the phones. Two developer switches are read as system properties: `-Dmobilefx.frameCounter=true` turns on the frame counter before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree going without a reader. [The JavaFX host](../docs/host.md) and [Building](../docs/building.md) describe the hosts in more detail, [Modules](../docs/modules.md) the camera preview, web view, video player and map it has as nodes, and [Your own project](../docs/your-own-project.md) has a complete pom.

## License

This module is under the [Apache License 2.0](../LICENSE), as the other modules of this repository, except `internal/bugfixes/AndroidColorGlyphScale.java`, which is derived from JavaFX and stays under its GPL 2 with the Classpath Exception ([LICENSE-GPL](LICENSE-GPL)). The fixes of JavaFX's own code that it builds on, and the render hooks that feed its counters, come with `jfx-static-feature` under JavaFX's license.

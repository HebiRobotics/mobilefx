# mobilefx-host

What a JavaFX app needs on a phone on top of `mobile-platform`: the launch of the app's main class inside the image, the surface JavaFX renders into, touches, the software keyboard, the safe area and the bridge to the screen reader. The base modules stay free of JavaFX, so a library without a user interface does not need this one. On the desktop JVM the same app runs in a window with the theme, so it can be tried without a phone.

An app depends on it, which brings `mobile-platform` and `mobilefx-controls` along. The libraries are not published yet, so `mvn install -DskipTests` in a checkout of this repository puts them into the local Maven repository first.

```xml
<dependency>
    <groupId>us.hebi.mobilefx</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0-SNAPSHOT</version>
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

`MobileFx` has what an app binds to as read-only properties on the FX thread: the app state, the dark appearance, the orientation, the safe area and the software keyboard. `setShowPasswords(true)` lets a password field show the last typed character on the desktop and in kiosk mode, where it is off by default, as the system decides it on the phones. Two developer switches are read as system properties: `-Dmobilefx.frameCounter=true` turns on the frame counter before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree going without a reader. [The JavaFX host](../docs/host.md) and [Building](../docs/building.md) describe the hosts in more detail, and [Your own project](../docs/your-own-project.md) has a complete pom.

## License

This module is under the GNU General Public License, version 2, with the Classpath Exception, the license of JavaFX itself (`LICENSE` here), because its `bugfixes` package and the render counters carry code copied from JavaFX's own sources. Apps link it under any license, as they link JavaFX. The other modules of this repository are under the Apache License 2.0.

# mobilefx-host

This module adds what a JavaFX app needs on a phone on top of `mobilefx-platform`. That covers the launch of the app's main class inside the image, the surface JavaFX renders into, touches, the software keyboard, the safe area, and the bridge to the screen reader. We keep the platform free of JavaFX, so a library without a user interface does not need this module. On the desktop JVM the same app runs in a window with the theme, so it can be tried without a phone.

An app depends on this module, which also brings in `mobilefx-platform` with its services and `mobilefx-controls`.

<!-- Not on Maven Central until the 0.1 release: before it these artifacts resolve only after mvn install in a checkout of this repository. -->

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-host</artifactId>
    <version>0.1.0</version>
</dependency>
```

The app implements _MobileApplication_, and its `main` calls `MobileFxLauncher.launch`, as `examples/example-hellofx/src/main/java/us/hebi/mobilefx/example/hello/HelloFx.java` does. The app fills a _MobileRoot_ in `start`. In return it gets the theme wired to the phone's dark mode, reduced motion, keyboard, back action, and app state. On the desktop it gets only the theme, in a window of `desktopSize()`. This class is the main class of the image, set as `mainClass` next to `imageName` in the app's pom, and the hosts launch it by name.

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

On Android the host is the activity `FxActivity`. The manifest in the jar declares it as the launcher activity of the generated library. The manifest of that library also carries the main class (the `mainClass` of the native plugin) as the application meta-data `us.hebi.mobile.main`, and `FxActivity` launches that class. So the app's own manifest needs neither the activity nor the class.

On iOS the host is the Swift package `MobileFxHost` in the `ios/` directory of this module. The jar carries it, and every iOS build writes it to `target/mobile/ios/MobileFxHost`. The Xcode project that the build writes adds the package from there as a local package. The projects of the sampler and the services example add it by the relative path `../../../mobilefx-host/ios` instead. The project's `main.swift` has two lines:

```swift
import MobileFxHost
MobileFxHost.run(application: "com.example.myapp.MyApp")
```

The jar also asks for the scene manifest with the host's scene delegate, `MobileFxHost.SceneDelegate`. The build writes it into `target/mobile/ios/Info.plist.sample`, from where it goes into the app's `Info.plist`.

_MobileFx_ has what an app binds to, as read-only properties on the FX thread. They cover the app state, the dark appearance, the orientation, the safe area, and the software keyboard. On the phones the system decides whether a password field shows the last typed character. On the desktop and in kiosk mode it is off by default, and `setShowPasswords(true)` turns it on. Two developer switches are read as system properties. `-Dmobilefx.frameCounter=true` turns on the frame counter before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree going without a reader. [The JavaFX host](../docs/host.md) and [Building](../docs/building.md) describe the hosts in more detail. [Modules](../docs/modules.md) describes the camera preview, web view, video player, and map that this module provides as nodes, and [Your own project](../docs/your-own-project.md) has a complete pom.

## License

This module is under the [Apache License 2.0](../LICENSE), like the other modules of this repository. The one exception is `internal/bugfixes/AndroidColorGlyphScale.java`, which is derived from JavaFX and stays under JavaFX's GPL 2 with the Classpath Exception ([LICENSE-GPL](LICENSE-GPL)). The fixes to JavaFX's own code that this module builds on, and the render hooks that feed its counters, come with `jfx-static-feature` under JavaFX's license.

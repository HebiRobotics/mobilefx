# Modules

What each module of this repository is for. [Architecture](architecture.md) says how they work together, [Building](building.md) how an app is built with them.

The repository publishes three artifacts of the group `us.hebi.mobile`. `mobilefx-platform` is the base without JavaFX, with the operating system services. `mobilefx-controls` has the controls and their themes. `mobilefx-host` runs a JavaFX app on the phones and has the platform's views as nodes, and an app depends on it, which brings the other two along. `mobilefx-styles` is only used by the build.

Below the JavaFX modules sits an OS integration layer for Java code that GraalVM native-image builds into a shared library for Android and iOS. The library itself comes from jdk-mobile-libs, which supplies the JDK parts for both targets. This repository adds what an app needs next: a host that starts the library and tells it where it may write, and a way for optional modules to bring native code that talks to the operating system.

`mobilefx-platform` is the base every app needs. Its Java part holds the directories the host hands over, the app state, and the device with its screen, orientation and dark appearance. It also contains MobileLinkFeature, which compiles the native sources under `META-INF/mobile/native/` of every jar on the class path into the image, and MobilePackageFeature, which reads what a jar carries under `META-INF/mobile` and writes the Android library an app depends on. Its Android part is the class `MobileHost`, whose `start` loads the library, creates the isolate and passes the app's directories. An iOS host calls `mobile_platform_start()`, which does the same from inside the library.

`examples/example-hello` is a hello app on `mobilefx-platform` alone. Its own JNI glue in `examples/example-hello/src/main/resources/META-INF/mobile/native/android` goes into the image the same way as a module's natives.

`mobilefx-host` adds what a JavaFX app needs and a library without a user interface does not. Its Java part sets up glass for the phone and runs the `main` of the app's main class, the image's (`mainClass` next to `imageName` in its pom), which MobileLinkFeature keeps in the image for the host to launch by name. `MobileApplication` is the app on top of it, with the theme wired to the phone and `MobileFxLauncher.launch` as its main. Its Android part is the class `FxActivity`, which owns the surface JavaFX renders into and forwards touches. `mobilefx-platform` stays free of JavaFX.

Two developer switches are read as system properties: `-Dmobilefx.frameCounter=true` turns on the frame counter of `MobileFx` before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree going without a reader, for an element check.

`examples/example-hellofx` is the smallest MobileFX app: one `MobileApplication` with a counter on a page of a `Shell` and a reset in the menu of its app bar, in the theme of the phone it runs on, and the Android and iOS projects that host it.

`mobilefx-platform` also has the OS services, one package each: network, sensors, camera, location, files, pictures and browser. `us.hebi.mobile.network` gives an app the network on the phones: `http` and `https` URLs, multicast and broadcast packets that some Android phones drop otherwise, and UDP receive buffers above the 64 KB that the JDK caps them at on iOS.

`MobileNetwork` takes and releases Android's WiFi multicast lock and sets a UDP socket's receive buffer. For that buffer the iOS image reads the socket's descriptor from the JDK's own classes through a substitution. Where it finds none the JDK's buffer stays.

`MobileNetwork.enableUrlProtocols()` enables the two URL protocols: it registers their handlers `sun.net.www.protocol.http.Handler` and `sun.net.www.protocol.https.Handler` for reflection, which brings the JDK's TLS code into the image. Without the call `HttpURLConnection` and JavaFX `Image(url)` fail on https with "URL protocol https is supported but not enabled", while `java.net.http.HttpClient` works anyway. The image holds the trust store of the JDK that built it, and the system's certificate store, with user-installed CAs, device management profiles and updates, is never consulted.

Its C and Objective-C sources are in the jar under `META-INF/mobile/native/`, and the app's library ends up containing them, compiled when the app builds its image. Everything else it needs is in the jar under `META-INF/mobile/<os>/`, described in [Writing a module with native code](native-modules.md): the class with the Android API calls, the `CHANGE_WIFI_MULTICAST_STATE` permission and the local network usage description for the `Info.plist`.

`us.hebi.mobile.sensors` has the motion sensors: accelerometer, linear acceleration, gyroscope, magnetometer, orientation and pressure, each started with its own rate. The image pulls the samples from the OS in batches, so a sample allocates nothing and does not pass through Dalvik.

An app that consumes them at a high rate starts the sensors with `MobileSensors.start(sensor, rateHz)` and reads the batches on its own thread with `MobileSensors.read(samples, timeoutNanos)` into a `SensorSamples` it keeps, which waits for the next ones the way the natives do. Otherwise `MobileSensors.start(sensor, rateHz, listener)` has a thread of `MobileSensors` call the listener with the values and the OS's timestamp. The natives have one queue, so the sensors run in one of the two ways at a time.

On Android the natives read the NDK's sensor queue. On iOS CoreMotion's handlers write into a buffer that the thread reads, and one device motion update serves the accelerometer, linear acceleration, gyroscope and orientation, so those four share a rate. The pressure needs the Motion and Fitness permission there, which `requestPermission` asks for.

`examples/example-services` is a JavaFX app with a page per service, built and hosted like `example-hellofx`. Its first page, Host, has a check for each call of `mobilefx-host` and of the base that needs a phone: touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics and the files other apps open with it. Its Android app has no code of its own.

`mobilefx-controls` is a JavaFX library with the look and motion of both platforms, which also runs on the desktop JVM. `MobileTheme.install()` makes the iOS or Android stylesheet the user-agent stylesheet of the whole application, so plain JavaFX controls follow it without app code, and its appearance (system, light or dark) becomes each scene's color scheme, its animations (system, full, reduced, cross-fade or off) the scene's reduced motion.

On the phones `MobileFxLauncher` of `mobilefx-host` passes `MobileFx.systemDarkProperty()` to `MobileTheme.Host.setSystemDark` and `MobileFx.reducedMotionProperty()` to `MobileTheme.Host.setSystemReducedMotion` for the app, since glass reports no preferences there.

It has its own controls (shell with tabs, pages and sheets, top bar, rows, switch, pull to refresh, ...) and a motion engine. Classes whose names end in `Skin` are public only because the stylesheets name them in `-fx-skin`: they are not API and may change in any release, as may the `internal` packages. Its [README](../mobilefx-controls/README.md) lists every control with what differs between the two platforms and a few lines of its use.

`mobilefx-styles` holds the SCSS of the two stylesheets on top of AtlantaFX, and `examples/example-sampler` shows every control in both themes, the same app on the phones and in a phone-sized window on the desktop.

There it runs as `us.hebi.mobilefx.sampler.Sampler` from the IDE or with `java -cp` and the module's class path, since a main class that is not an `Application` starts with JavaFX on the class path. That makes JavaFX log "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch, which is expected and harmless.

`mvn -Pdesktop package -pl examples/example-sampler -am` builds it into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`.

These three modules build against JavaFX 27 from Maven Central unless a target profile is active. The iOS theme uses the system font, which is SF on an iPhone. For the same look on a desktop without SF, point `-Dmobilefx.sampler.fonts` or `MOBILEFX_SAMPLER_FONTS` at a directory with `SF-Pro-Text-Regular.otf` and `SF-Pro-Text-Semibold.otf` from Apple's fonts (developer.apple.com/fonts, not redistributable), and the sampler and its snapshots use them. The Android theme uses Roboto, the system font on Android, and mobilefx-controls carries a copy (SIL Open Font License) that `MobileTheme` loads on an iPhone or a desktop.

The tests run on the desktop JVM, where JavaFX has no touch input and its stock skins take other branches than on a phone, for example for when a scroll bar shows. The touch profile runs the tests of mobilefx-controls a second time with the touch properties that `mobilefx-host` sets on the phones. It is off by default because it takes about as long again:

```
mvn verify -Ptouch -pl mobilefx-styles,examples/example-sampler -am
```

`mobilefx-host` puts four views of the platform into the scene as a `NativeView` of `mobilefx-controls`, which keeps the view at its place in the layout and shows it through a hole in the scene. `us.hebi.mobilefx.camera` has `CameraView`, the live preview of `MobileCamera`, described in [Services](services.md#mobilecamera). `us.hebi.mobilefx.web` has a `WebView` over WKWebView and Android's WebView, `us.hebi.mobilefx.media` a `MediaPlayer` over AVPlayer and Media3's ExoPlayer with a `MediaView` of its video, and `us.hebi.mobilefx.maps` a `MapView` over MKMapView and Google's MapView. These three are experimental in 0.1. Cleartext http is up to the app, through `android:usesCleartextTraffic` or a network security config on Android and `NSAppTransportSecurity` in the `Info.plist` on iOS. An Android app brings its own Google Maps key as `com.google.android.geo.API_KEY` in its manifest, and without one, or on a phone without Play services, the map is a plain surface, as `MapView.isAvailable()` tells.

## Public API

The API an app builds on is the public classes of these packages:

- `us.hebi.mobilefx.controls`: the controls, `MobileRoot`, `Shell`, `MobileTheme`, `MobileOs`, the overlays, and the building blocks such as `Gestures`, `Drag`, `Scrolling`, `Motion`, `Icons`, `Styles`, `TextRole` and `InputTraits`. Not the classes whose names end in `Skin`.
- `us.hebi.mobilefx.controls.motion`: `Spring`, `SpringTransition` and `Fling`.
- `us.hebi.mobilefx.host`: `MobileApplication`, `MobileFxLauncher`, `MobileFx` and `EditableText`, and `RenderCounters` in `us.hebi.mobilefx.host.diagnostics` for measurements.
- `us.hebi.mobile.platform`: `MobilePlatform`, `MobilePermission` and `PermissionStatus`, and `MobileNatives` for a module with natives of its own.
- `us.hebi.mobile.settings` and `us.hebi.mobile.securestorage` in `mobilefx-platform`, and the one class of each service package: `MobileBrowser`, `MobileCamera`, `MobileFiles`, `MobileLocation`, `MobileNetwork`, `MobilePictures`, and `MobileSensors` with `SensorSamples`.
- `us.hebi.mobilefx.camera`: `CameraView`.

Experimental, and free to change in any release: `us.hebi.mobilefx.web`, `us.hebi.mobilefx.media` and `us.hebi.mobilefx.maps`, the test support in `us.hebi.mobilefx.testing` (`FxTester`, `FxTest`, `Touch`, `Find`, `FakeHost`, `SlowPaths`) and `SnapshotWriter`.

Not API: the `Skin` classes, which are public only because the stylesheets name them in `-fx-skin`, and the `internal` packages, `us.hebi.mobile.platform.internal` and `us.hebi.mobilefx.host.internal` with the fixes of JavaFX, which the build and the hosts use.

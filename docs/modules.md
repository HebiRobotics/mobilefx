# Modules

This page describes what each module of this repository is for. [Architecture](architecture.md) explains how they work together, and [Building](building.md) explains how an app is built with them.

The repository publishes four artifacts in the group `us.hebi.mobile`. `mobilefx-platform` is the base without JavaFX and provides the operating system services. `mobilefx-controls` has the controls and their themes. `mobilefx-host` runs a JavaFX app on the phones and provides the platform's views as nodes. An app depends on `mobilefx-host`, which brings the platform and the controls along. `mobilefx-incubator` adds experimental services on top of `mobilefx-platform`, and an app adds it only when it uses one of them. `mobilefx-styles` is only used by the build.

Below the JavaFX modules sits an OS integration layer for Java code, which GraalVM native-image builds into a shared library for Android and iOS. The library itself comes from jdk-mobile-libs, which supplies the JDK parts for both targets. This repository adds what an app needs on top of that. It provides a host that starts the library and tells it where it may write, and a way for optional modules to bring native code that talks to the operating system.

`mobilefx-platform` is the base that every app needs. Its Java part holds the directories that the host hands over, the app state, and the device with its screen, orientation, and dark appearance. It also contains _MobileLinkFeature_ and _MobilePackageFeature_. _MobileLinkFeature_ compiles the native sources under `META-INF/mobile/native/` of every jar on the class path into the image. _MobilePackageFeature_ reads what a jar carries under `META-INF/mobile` and writes the Android library that an app depends on. The Android part of `mobilefx-platform` is the class `MobileHost`, whose `start` loads the library, creates the isolate, and passes the app's directories. An iOS host calls `mobile_platform_start()`, which does the same from inside the library.

`examples/example-hello` is a hello app that uses only `mobilefx-platform`. Its own JNI glue in `examples/example-hello/src/main/resources/META-INF/mobile/native/android` goes into the image the same way as a module's natives.

`mobilefx-host` adds what a JavaFX app needs and a library without a user interface does not. Its Java part sets up glass for the phone and runs the `main` of the image's main class, which the app's pom sets as `mainClass` next to `imageName`. _MobileLinkFeature_ keeps that class in the image so that the host can launch it by name. _MobileApplication_ is the app class on top of this, with the theme wired to the phone and `MobileFxLauncher.launch` as its main. The Android part of `mobilefx-host` is the class `FxActivity`, which owns the surface that JavaFX renders into and forwards touches. This keeps `mobilefx-platform` free of JavaFX.

Two developer switches are read as system properties. `-Dmobilefx.frameCounter=true` turns on the frame counter of _MobileFx_ before its first use, and `-Dmobilefx.screenReader=true` keeps the screen reader tree running without a reader so that the elements can be checked.

`examples/example-hellofx` is the smallest MobileFX app. It has one _MobileApplication_ with a counter on a page of a _Shell_ and a reset action in the menu of its app bar, shown in the theme of the phone it runs on. It also contains the Android and iOS projects that host it.

`mobilefx-platform` also has the OS services, each in its own package: network, sensors, camera, location, files, pictures, and browser. `us.hebi.mobile.network` gives an app network access on the phones. It covers `http` and `https` URLs, multicast and broadcast packets that some Android phones would otherwise drop, and UDP receive buffers larger than the 64 KB that the JDK caps them at on iOS.

`MobileNetwork` takes and releases Android's WiFi multicast lock and sets a UDP socket's receive buffer. To set that buffer, the iOS image reads the socket's descriptor from the JDK's own classes through a substitution. Where it finds no descriptor, the JDK's buffer stays as it is.

`MobileNetwork.enableUrlProtocols()` enables the two URL protocols. It registers their handlers, `sun.net.www.protocol.http.Handler` and `sun.net.www.protocol.https.Handler`, for reflection, which brings the JDK's TLS code into the image. Without the call, `HttpURLConnection` and JavaFX's `Image(url)` fail on https with "URL protocol https is supported but not enabled", while `java.net.http.HttpClient` works anyway. The image holds the trust store of the JDK that built it. The system's certificate store, with its user-installed CAs, device management profiles, and updates, is never consulted.

The network service's C and Objective-C sources are in the jar under `META-INF/mobile/native/`. They are compiled when the app builds its image, and the app's library ends up containing them. Everything else the package needs is in the jar under `META-INF/mobile/<os>/`, as described in [Writing a module with native code](native-modules.md). That includes the class with the Android API calls, the `CHANGE_WIFI_MULTICAST_STATE` permission, and the local network usage description for the `Info.plist`.

`us.hebi.mobile.sensors` has the motion sensors: accelerometer, linear acceleration, gyroscope, magnetometer, orientation, and pressure, each started with its own rate. The image pulls the samples from the OS in batches, so a sample allocates nothing and does not pass through Dalvik.

An app that consumes samples at a high rate starts the sensors with `MobileSensors.start(sensor, rateHz)`. It then reads the batches on its own thread with `MobileSensors.read(samples, timeoutNanos)` into a _SensorSamples_ object that it keeps, and that call waits for the next samples the way the natives do. Otherwise, with `MobileSensors.start(sensor, rateHz, listener)`, a thread of _MobileSensors_ calls the listener with the values and the OS's timestamp. The natives have only one queue, so the sensors can run in only one of the two ways at a time.

On Android the natives read the NDK's sensor queue. On iOS, CoreMotion's handlers write into a buffer that the thread reads. There, one device motion update serves the accelerometer, linear acceleration, gyroscope, and orientation, so those four share a rate. The pressure sensor needs the Motion and Fitness permission on iOS, which `requestPermission` asks for.

`examples/example-services` is a JavaFX app with one page per service, built and hosted like `example-hellofx`. Its first page, Host, has a check for each call of `mobilefx-host` and of the base that needs a phone. These cover touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics, and the files that other apps open with it. Its Android app has no code of its own.

`mobilefx-controls` is a JavaFX library with the look and motion of both platforms, and it also runs on the desktop JVM. `MobileTheme.install()` makes the iOS or Android stylesheet the user-agent stylesheet of the whole application, so plain JavaFX controls follow it without any app code. The theme's appearance (system, light, or dark) becomes each scene's color scheme, and its animation level (system, full, reduced, cross-fade, or off) becomes each scene's reduced motion setting.

On the phones, glass reports no preferences, so `MobileFxLauncher` in `mobilefx-host` passes them on for the app. It passes `MobileFx.systemDarkProperty()` to `MobileTheme.Host.setSystemDark` and `MobileFx.reducedMotionProperty()` to `MobileTheme.Host.setSystemReducedMotion`.

`mobilefx-controls` has its own controls (a shell with tabs, pages and sheets, a top bar, rows, a switch, pull to refresh, and more) and a motion engine. Classes whose names end in `Skin` are public only because the stylesheets name them in `-fx-skin`. They are not API and may change in any release, and the same goes for the `internal` packages. Its [README](../mobilefx-controls/README.md) lists every control, with what differs between the two platforms and a few lines showing its use.

`mobilefx-styles` holds the SCSS of the two stylesheets on top of AtlantaFX. `examples/example-sampler` shows every control in both themes, as the same app on the phones and in a phone-sized window on the desktop.

On the desktop the sampler runs as `us.hebi.mobilefx.sampler.Sampler`, either from the IDE or with `java -cp` and the module's class path. This works because a main class that is not an _Application_ can start with JavaFX on the class path. As a side effect, JavaFX logs "Unsupported JavaFX configuration: classes were loaded from 'unnamed module'" at launch, which is expected and harmless.

`mvn -Pdesktop package -pl examples/example-sampler -am` builds the sampler into an executable for the build host, `target/Sampler`, with JavaFX linked in by `jfx-static-feature`.

The iOS theme uses the system font, which is SF on an iPhone. To get the same look on a desktop without SF, point `-Dmobilefx.sampler.fonts` or `MOBILEFX_SAMPLER_FONTS` at a directory that contains `SF-Pro-Text-Regular.otf` and `SF-Pro-Text-Semibold.otf` from Apple's fonts (developer.apple.com/fonts, not redistributable). The sampler and its snapshots then use them. The Android theme uses Roboto, the system font on Android. mobilefx-controls carries a copy of it (SIL Open Font License), which _MobileTheme_ loads on an iPhone or a desktop.

The tests run on the desktop JVM. There JavaFX has no touch input, so its stock skins take different branches than on a phone, for example when deciding whether a scroll bar shows. The touch profile runs the tests of mobilefx-controls a second time with the touch properties that `mobilefx-host` sets on the phones. It is off by default because it takes about as long again:

```
mvn verify -Ptouch -pl mobilefx-styles,examples/example-sampler -am
```

`mobilefx-host` puts four of the platform's views into the scene as a _NativeView_ of `mobilefx-controls`. A _NativeView_ keeps the native view at its place in the layout and shows it through a hole in the scene. `us.hebi.mobilefx.camera` has `CameraView`, the live preview of `MobileCamera`, which is described in [Services](services.md#mobilecamera). `us.hebi.mobilefx.web` has a `WebView` over WKWebView and Android's WebView. `us.hebi.mobilefx.media` has a `MediaPlayer` over AVPlayer and Media3's ExoPlayer, with a `MediaView` for its video. `us.hebi.mobilefx.maps` has a `MapView` over MKMapView and Google's MapView. These last three are experimental in 0.1. Cleartext http is up to the app. On Android it goes through `android:usesCleartextTraffic` or a network security config, and on iOS through `NSAppTransportSecurity` in the `Info.plist`. An Android app brings its own Google Maps key as `com.google.android.geo.API_KEY` in its manifest. Without a key, or on a phone without Play services, the map is a plain surface, and `MapView.isAvailable()` reports this.

## Public API

The API that an app builds on consists of the public classes of these packages:

- `us.hebi.mobilefx.controls`: the controls, `MobileRoot`, `Shell`, `MobileTheme`, `MobileOs`, the overlays, and building blocks such as `Gestures`, `Drag`, `Scrolling`, `Motion`, `Icons`, `Styles`, `TextRole`, and `InputTraits`. The classes whose names end in `Skin` are not included.
- `us.hebi.mobilefx.controls.motion`: `Spring`, `SpringTransition`, and `Fling`.
- `us.hebi.mobilefx.host`: `MobileApplication`, `MobileFxLauncher`, `MobileFx`, and `EditableText`, plus `RenderCounters` in `us.hebi.mobilefx.host.diagnostics` for measurements.
- `us.hebi.mobile.platform`: `MobilePlatform`, `MobilePermission`, `PermissionStatus`, and `MobileServiceException`, plus `MobileNatives` for a module with natives of its own.
- `us.hebi.mobile.settings` and `us.hebi.mobile.securestorage` in `mobilefx-platform`, and the entry classes of each service package: `MobileBrowser`, `MobileCamera`, `MobileFiles`, `MobileLocation`, `MobileNetwork`, `MobileConnectivity`, `MobilePictures`, and `MobileSensors` with `SensorSamples`.
- `us.hebi.mobilefx.camera`: `CameraView`.

The following are experimental and may change in any release: `us.hebi.mobilefx.web`, `us.hebi.mobilefx.media`, and `us.hebi.mobilefx.maps`, the services of `mobilefx-incubator` in `us.hebi.mobile.incubator.store`, `us.hebi.mobile.incubator.bluetooth`, `us.hebi.mobile.incubator.notifications`, and `us.hebi.mobile.incubator.audio`, the test support in `us.hebi.mobilefx.testing` (`FxTester`, `FxTest`, `Touch`, `Find`, `FakeHost`, `SlowPaths`), and `SnapshotWriter`.

Not API are the `Skin` classes, which are public only because the stylesheets name them in `-fx-skin`, and the `internal` packages. These are `us.hebi.mobile.platform.internal` and `us.hebi.mobilefx.host.internal` with the fixes of JavaFX, which the build and the hosts use.

# Modules

MobileFX is split into modules, so an app or a library only includes the parts it needs. The packages that are public API are listed [at the end](#public-api). [Architecture](architecture.md) explains how the modules work together, and [Building](building.md) explains how an app is built with them.

The repository publishes four artifacts in the group `us.hebi.mobile`:

| Module | Purpose |
|---|---|
| `mobilefx-platform` | the base without JavaFX, with the services of the operating system |
| `mobilefx-controls` | the controls and the iOS and Android themes |
| `mobilefx-host` | runs a JavaFX app on the phones and provides native views as nodes |
| `mobilefx-incubator` | experimental services on top of `mobilefx-platform` |

An app depends on `mobilefx-host`, which includes the platform and the controls. `mobilefx-incubator` is only needed by apps that use one of the experimental services. `mobilefx-styles` is only used by the build.

The modules build on two projects that connect Java code to the operating system. GraalVM native-image compiles the app into a shared library for Android or iOS (the native image), and `jdk-mobile-libs` provides the parts of the JDK for both targets. This repository adds a host that starts the library and tells it where it may write files, and a way for modules to include native code.

## mobilefx-platform

Every app needs `mobilefx-platform`. The Java part has the directories passed in by the host, the state of the app, and information about the device such as the screen, the orientation, and the dark appearance.

It also contains two features for the image build:

- _MobileLinkFeature_ compiles the native sources in `META-INF/mobile/native/` of every jar on the class path into the image.
- _MobilePackageFeature_ reads the files in `META-INF/mobile` of every jar and writes the Android library module or the iOS framework that an app includes.

The host app has to start the library. On Android, `MobileHost.start` loads the library, creates the isolate, and passes the directories of the app. On iOS, the host calls `mobile_platform_start()`, which does the same from inside the library.

### Services

Each service has a separate package: settings, secure storage, network, sensors, camera, location, files, pictures, and browser. [Services](services.md) describes how to use them.

#### Network

`us.hebi.mobile.network` covers `http` and `https` URLs, multicast and broadcast packets, and the receive buffer of UDP sockets:

- _MobileNetwork_ can hold the WiFi multicast lock on Android, because some phones drop multicast and broadcast packets otherwise.
- The receive buffer of a UDP socket can be larger than the 64 KB limit of the JDK on iOS. The iOS image reads the descriptor of the socket from internal classes of the JDK through a substitution. If there is no descriptor, the buffer of the JDK stays as it is.
- `MobileNetwork.enableUrlProtocols()` registers the handlers `sun.net.www.protocol.http.Handler` and `sun.net.www.protocol.https.Handler` for reflection, which adds the TLS code of the JDK to the image. Without this call, `HttpURLConnection` and the JavaFX `Image(url)` fail on https with "URL protocol https is supported but not enabled". `java.net.http.HttpClient` works without it.

The image contains the trust store of the JDK that built it. It does not use the certificate store of the system, including CAs installed by the user, device management profiles, and updates.

The jar contains the C and Objective-C sources in `META-INF/mobile/native/`, and the build of the app compiles them into the library. Everything else is in `META-INF/mobile/<os>/`, as described in [Writing a module with native code](native-modules.md). This includes the class with the Android API calls, the `CHANGE_WIFI_MULTICAST_STATE` permission, and the local network usage description for the `Info.plist`.

#### Sensors

`us.hebi.mobile.sensors` has the motion sensors: accelerometer, linear acceleration, gyroscope, magnetometer, orientation, and pressure. The image reads the samples from the OS in batches, so a sample allocates nothing and does not go through the Java runtime of Android.

There are two ways to get the samples:

- `MobileSensors.start(sensor, rateHz)` is for high rates. A thread of the app then calls `MobileSensors.read(samples, timeout, unit)`, which waits up to the timeout and reads a batch into a reusable _SensorSamples_ object.
- `MobileSensors.start(sensor, rateHz, listener)` calls the listener with the values and the timestamp of the OS on a thread of _MobileSensors_.

The native code has only one queue, so the sensors can run in only one of the two ways at a time.

On Android the native code reads the sensor queue of the NDK. On iOS the handlers of CoreMotion write into a buffer that the reading thread reads. The accelerometer, linear acceleration, gyroscope, and orientation come from the same device motion update on iOS, so they share a rate. On iOS the pressure sensor needs the Motion and Fitness permission. `requestPermission` asks for it.

## mobilefx-host

`mobilefx-host` adds what a JavaFX app needs on top of `mobilefx-platform`, which itself stays free of JavaFX. [The JavaFX host](host.md) describes how to use it.

The Java part sets up the window layer of JavaFX (glass) for the phone and runs the `main` of the main class. The pom of the app sets this class as `mainClass` next to `imageName`, and _MobileLinkFeature_ keeps it in the image, so the host can launch it by name. The main class is typically a _MobileApplication_ whose `main` calls `MobileFxLauncher.launch`, which connects the theme to the phone.

The Android part is the activity `FxActivity`. It owns the surface that JavaFX renders into and forwards the touches. The iOS part is the Swift package `MobileFxHost`.

Two system properties help with development:

- `-Dmobilefx.frameCounter=true` turns on the frame counter of _MobileFx_. It has to be set before the first use of _MobileFx_.
- `-Dmobilefx.screenReader=true` keeps the screen reader tree running without a screen reader, so the elements can be checked.

### Native views

`mobilefx-host` can show four native views in the scene. Each one is a _NativeView_ of `mobilefx-controls`, which keeps the native view at the right place in the layout and shows it through a hole in the scene:

| Node | Package | Native view |
|---|---|---|
| `CameraView` | `us.hebi.mobilefx.camera` | the live preview of `MobileCamera`, see [Services](services.md#mobilecamera) |
| `WebView` | `us.hebi.mobilefx.web` | WKWebView on iOS and `android.webkit.WebView` on Android |
| `MediaView` | `us.hebi.mobilefx.media` | the video of a `MediaPlayer`, which uses AVPlayer on iOS and ExoPlayer from Media3 on Android |
| `MapView` | `us.hebi.mobilefx.maps` | MKMapView on iOS and the MapView of Google on Android |

The web, media, and maps packages are experimental in 0.1.

Unencrypted http has to be allowed by the app. On Android this is done with `android:usesCleartextTraffic` or a network security config, and on iOS with `NSAppTransportSecurity` in the `Info.plist`.

An Android app needs a Google Maps key as `com.google.android.geo.API_KEY` in the manifest. Without a key, or on a phone without Play services, the map is a blank surface, and `MapView.isAvailable()` returns false.

The snippet below moves the camera of a map and adds a marker that users can drag:

```java
var map = new MapView();
map.moveCamera(new MapCamera(new LatLng(40.4565, -79.9653), 14, 0, 0)); // zoom, bearing, tilt

var marker = new MapMarker(new LatLng(40.4565, -79.9653));
marker.setTitle("Office");
marker.setDraggable(true);
map.getMarkers().add(marker);
map.setOnMarkerDragEnded(event -> save(event.getMarker().getCoordinate()));
```

The page that shows the map has to close it in `onRemoved`.

## mobilefx-controls

`mobilefx-controls` is a JavaFX library with the look and motion of both platforms. It also runs on the desktop JVM. The [README](../mobilefx-controls/README.md) lists every control with examples and the differences between the platforms.

`MobileTheme.install()` sets the iOS or Android stylesheet as the user-agent stylesheet of the whole application, so plain JavaFX controls follow the theme without any code. The appearance (system, light, or dark) sets the color scheme of each scene. The animation level (system, full, reduced, cross-fade, or off) sets the reduced motion preference.

On the phones, JavaFX does not know these preferences of the system. `MobileFxLauncher` therefore passes `MobileFx.systemDarkProperty()` to `SystemServices.setSystemDark` and `MobileFx.reducedMotionProperty()` to `SystemServices.setSystemReducedMotion`.

### Fonts

The iOS theme uses the system font, which is SF on an iPhone and a Mac. On Windows, Linux, and Android it uses Roboto instead, so the text has the same size on all of them. The Android theme always uses Roboto. `mobilefx-controls` contains a copy of the font (SIL Open Font License), and _MobileTheme_ loads it wherever a theme needs it.

### Tests

The tests run on the desktop JVM. JavaFX has no touch input there, so the stock skins behave differently than on a phone in some cases, for example when they decide whether to show a scroll bar. The `touch` profile runs the tests of `mobilefx-controls` a second time with the touch properties that `mobilefx-host` sets on the phones. It is off by default because it takes about as long again:

```
mvn verify -Ptouch -pl mobilefx-styles,examples/example-sampler -am
```

## mobilefx-styles

`mobilefx-styles` contains the SCSS of the two stylesheets, which build on AtlantaFX.

## Examples

- `examples/example-hello` is a library that only uses `mobilefx-platform`. The JNI code in `examples/example-hello/src/main/resources/META-INF/mobile/native/android` becomes part of the image in the same way as the native code of a module.
- `examples/example-hellofx` is the smallest MobileFX app. It has one _MobileApplication_ with a counter on a page of a _Shell_ and a reset action in the menu of the app bar. It also contains the Android and iOS projects.
- `examples/example-services` is a JavaFX app with one page per service. The first page, Host, has checks for the calls of `mobilefx-host` and `mobilefx-platform` that need a phone: touches, a permission, the keyboard, the safe area, the dark bars, the landscape lock, keeping the screen on, the battery, haptics, and files handed over by other apps.
- `examples/example-sampler` shows every control in both themes, on the phones and in a phone-sized window on the desktop.

### The sampler on the desktop

The sampler runs as `us.hebi.mobilefx.sampler.Sampler`, either from the IDE or with `java -cp` and the class path of the module. JavaFX logs the harmless warning "Unsupported JavaFX configuration" at launch (see [Troubleshooting](troubleshooting.md#on-the-desktop)).

The following command builds the sampler into an executable for the build host, `target/Sampler`. JavaFX is linked in by `jfx-static-feature`:

```
mvn -Pdesktop package -pl examples/example-sampler -am
```

To get the look of an iPhone on Windows or Linux, start the sampler in dev mode (`"-Dmobilefx.sampler.mode=dev"`) and set `"-Dmobilefx.sampler.fonts=..."` or `MOBILEFX_SAMPLER_FONTS` to a directory with `SF-Pro-Text-Regular.otf` and `SF-Pro-Text-Semibold.otf`. The fonts are available from Apple (developer.apple.com/fonts), but they are not redistributable. The snapshots of the sampler use the fonts as well.

## Public API

The public API consists of the public classes in the following packages:

- `us.hebi.mobilefx.controls`: the controls, `MobileRoot`, `Shell`, `MobileTheme`, `MobileOs`, the overlays, and building blocks such as `Gestures`, `Drag`, `FingerScroller`, `Scrolling`, `Motion`, `Icons`, `Styles`, `TextRole`, and `InputTraits`. Classes with a name that ends in `Skin` are not included.
- `us.hebi.mobilefx.controls.motion`: `Spring`, `SpringTransition`, and `Fling`.
- `us.hebi.mobilefx.host`: `MobileApplication`, `MobileFxLauncher`, `MobileFx`, and `EditableText`. `us.hebi.mobilefx.host.diagnostics` has `RenderCounters` for measurements.
- `us.hebi.mobile.platform`: `MobilePlatform`, `MobilePermission`, `PermissionStatus`, and `MobileServiceException`, plus `MobileNatives` and `NativeViewHandle` for modules with native code.
- `us.hebi.mobile.settings` and `us.hebi.mobile.securestorage` in `mobilefx-platform`, and the main class of each service package: `MobileBrowser`, `MobileCamera`, `MobileFiles`, `MobileLocation`, `MobileNetwork`, `MobileConnectivity`, `MobilePictures`, and `MobileSensors` with `SensorSamples`.
- `us.hebi.mobilefx.camera`: `CameraView`.

The following are experimental and may change in any release:

- `us.hebi.mobilefx.web`, `us.hebi.mobilefx.media`, and `us.hebi.mobilefx.maps`
- the services of `mobilefx-incubator` in `us.hebi.mobile.incubator.store`, `us.hebi.mobile.incubator.bluetooth`, `us.hebi.mobile.incubator.notifications`, and `us.hebi.mobile.incubator.audio`
- the test support in `us.hebi.mobilefx.testing` (`FxTestToolkit`, `FxTest`, `FakeTouch`, `Find`, `FakeHost`, `SlowPaths`, and `SlowPathOutlines`), and `SnapshotWriter`

The following are not API and may change in any release:

- The `Skin` classes. They are only public because the stylesheets refer to them in `-fx-skin`.
- The `internal` packages. `us.hebi.mobile.platform.internal` and `us.hebi.mobilefx.host.internal` are only used by the build and the hosts. The second one also contains the fixes of JavaFX for text on Android.

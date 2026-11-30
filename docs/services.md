# Services

What an app can ask of the phone beyond its user interface: the base that every app has, and one package per service. None of them uses JavaFX, so a library without a user interface can use them too. `examples/example-services` has a page for each, and the javadoc of each entry class is the full reference.

| Need | Entry class |
|---|---|
| directories, app state, device, battery, haptics, links, files opened by other apps | `us.hebi.mobile.platform.MobilePlatform` |
| small settings that stay | `us.hebi.mobile.settings.MobileSettings` |
| tokens and other secrets | `us.hebi.mobile.securestorage.MobileSecureStorage` |
| accelerometer, gyroscope, magnetometer, orientation, pressure | `us.hebi.mobile.sensors.MobileSensors` |
| camera preview and video recording | `us.hebi.mobile.camera.MobileCamera` |
| one picture from the system's camera | `us.hebi.mobile.pictures.MobilePictures` |
| location | `us.hebi.mobile.location.MobileLocation` |
| share sheet, document and photo pickers | `us.hebi.mobile.files.MobileFiles` |
| web pages over the app | `us.hebi.mobile.browser.MobileBrowser` |
| UDP on the local network, http and https for `URL.openConnection` | `us.hebi.mobile.network.MobileNetwork` |

All of them are in `mobilefx-platform`, which comes with `mobilefx-host`. Its jar brings the native code, the Android permissions and the `Info.plist` entries of each service, which the app's build compiles and collects for the services the app uses, see [What a build declares](#what-a-build-declares). A library without JavaFX depends on it alone:

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-platform</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

## What all of them share

**Threads.** Every listener takes the executor that runs it, `Platform::runLater` for the FX thread or `Runnable::run` for the platform's thread, which is the main thread of the system and not JavaFX's. Futures complete on the platform's thread, and an FX app passes `Platform::runLater` to their async methods:

```java
MobilePlatform.addPowerListener(this::showBattery, Platform::runLater);
MobileLocation.requestPermission().thenAcceptAsync(this::showStatus, Platform::runLater);
```

Listeners that come at a high rate are the exception and say so in their javadoc: sensor samples arrive on a thread of `MobileSensors`, camera frames on the system's camera thread. Neither may block.

**Permissions.** A check answers a `PermissionStatus`: `GRANTED`, `DENIED` (a request will ask the user) or `BLOCKED` (the system asks no more, only the app's page of the system's settings changes it, which `MobilePlatform.openAppSettings()` opens). On iOS a denied permission is blocked at once, since iOS asks only once. A request returns a future with the status after the question. Ask when the user uses the feature, not at launch.

**The desktop.** Every call exists on the desktop JVM, so an app runs there unchanged, but most services have nothing behind them. `isAvailable()` is false, checks answer `DENIED` and starts return false. The futures complete at once, the pickers of `MobileFiles` with an empty list, `MobilePictures.takePicture` and `MobileBrowser.authenticate` with null, and `MobileCamera.takeStill` with an `IllegalStateException`. Settings and secure storage work for real, on files. Guard a feature with `isAvailable()` and the desktop needs no special case. The table per service below says what each does.

**Cancel.** A system screen that the user closes without a result completes its future normally, by one rule: a list result comes back empty and a single result null, as from the pickers of `MobileFiles`, `MobilePictures.takePicture` and `MobileBrowser.authenticate`. Failures are exceptions. `MobileCamera.takeStill` shows no screen and has nothing to cancel, it only fails.

**Time.** Sensor samples, locations and camera frames carry the time of the system's monotonic clock, `MobilePlatform.clockNanos()`, so they can be related to each other. It is not `System.nanoTime()` on a phone.

## What a build declares

The build adds a service's Android permissions, its `Info.plist` usage descriptions, its native code and the Android libraries it needs only when the app uses the service, which it decides from what the image reaches after analysis. An app that never calls `MobileLocation` asks for no location permission and needs no `NSLocationWhenInUseUsageDescription`. Any call into the entry class counts, so an app that only calls `MobileCamera.isAvailable()` declares the camera. The microphone is declared only for `MobileCamera.startRecording` and `requestMicrophonePermission`. `INTERNET` is declared for every app. The http and https URL handlers come only with `MobileNetwork.enableUrlProtocols()`.

Every build writes `target/mobile/mobile-metadata-report.json` with each entry of the jars, its condition, whether it held and what it added. An iOS build warns when the app's `ios/Info.plist` lacks a usage description that a used service needs, and `target/mobile/ios/Info.plist.sample` has the texts of the jars. There are no build switches for this: a permission or key that the build missed goes into the app's own manifest or `Info.plist`. [Writing a module with native code](native-modules.md#parts-that-only-a-used-module-adds) describes the file behind it.

## MobilePlatform

The base: what the host tells the app.

- **Directories**: `getSupportDirectory()` for files that stay, `getCacheDirectory()` for what the system may clear, `getTempDirectory()`, and `getDocumentsDirectory()` for the user's files, which on iOS can show in the Files app and on Android is the support directory.
- **App state**: `getAppState()` and `addAppStateListener`, with `ACTIVE`, `INACTIVE` and `BACKGROUND`. A `MobileApplication` gets the same as its `foreground`, `active`, `inactive` and `background` methods.
- **Device and app**: `getDeviceKind()` (phone or tablet), `getDeviceModel()`, `getOsName()`, `getOsVersion()`, `getAppVersion()`, `getAppBuild()`.
- **Display**: `getScreenWidth()`, `getScreenHeight()`, `getScreenDensity()`, `getFontScale()`, `isLandscape()`, `getDisplayRotation()`, `isDark()`, `isReducedMotion()`, `isCrossFade()` (iOS's Prefer Cross-Fade Transitions), `isShowPasswords()` (Android's Show passwords, always on iOS), with `addDisplayListener`. An FX app binds to the properties of `MobileFx` instead.
- **Power**: `getBatteryLevel()`, `getBatteryState()`, `getThermalState()`, with `addPowerListener`.
- **Control**: `setOrientationLock`, `setKeepScreenOn`, `setAppearance`, `haptic` (tap, selection, success, error and more, following the system's touch feedback setting).
- **Links and files**: `openUrl` opens a URL in the browser or the app the system has for it. `addUrlOpenListener` gets the URLs that open this app, `addFileOpenListener` the files that another app hands over, as copies in the temp directory. Declaring the schemes and file types stays the app's, in its manifest and `Info.plist`, see [The JavaFX host](host.md).
- **Formats**: `is24HourFormat()`, and `getDateTimePattern` for iOS's own date patterns.

On the desktop: the support directory is the system's folder for app data under `mobile.app.name` (the working directory without that property), documents is the user's home, the device getters, `getOsName()` and `getOsVersion()` are empty, the screen is 0 by 0, the battery level is NaN, the controls do nothing, and `openUrl` opens the desktop's browser.

## MobileSettings and MobileSecureStorage

`MobileSettings` keeps small typed values that outlive the process: NSUserDefaults on iOS, SharedPreferences on Android, a properties file in the support directory on the desktop. A put shows in the next get at once, and `flush()` writes to disk before it returns.

```java
MobileSettings.putString("name", "services");
MobileSettings.putBoolean("dark", true);
String name = MobileSettings.getString("name", "<none>");
```

A get of a key that holds another type answers the default. Ints and longs are one integer type. Android has no double and keeps one as its decimal text.

`MobileSecureStorage` keeps tokens and other small secrets: the Keychain on iOS, a value encrypted under an Android Keystore key on Android.

```java
MobileSecureStorage.putString("token", token);
String token = MobileSecureStorage.getString("token");   // null if there is none
```

On iOS a value may outlive an uninstall of the app and is never synced to another device. On Android the key is not part of a backup, so a value restored onto another phone cannot be read and is dropped. **On the desktop the values are in a plain file** that anyone who can read the user's files can read, and the first use logs a warning. Without `mobile.app.name` that file is in the working directory, so keep it out of version control.

## MobileSensors

The motion sensors: `ACCELEROMETER` and `LINEAR_ACCELERATION` in m/s², `GYROSCOPE` in rad/s, `MAGNETOMETER` in µT, `ORIENTATION` as a quaternion, `PRESSURE` in kPa. Axes are the phone's: x to the right, y up along the screen, z out of the screen.

There are two ways to get samples, and the sensors run in one of them at a time.

A listener, for a display or a slow consumer. It is called on the module's thread:

```java
MobileSensors.start(Sensor.GYROSCOPE, 50, (nanos, x, y, z, unused) -> latest = new double[]{x, y, z});
...
MobileSensors.stop(Sensor.GYROSCOPE);
```

Batches that the app's own thread pulls, for a high rate. A sample then allocates nothing:

```java
var samples = new SensorSamples(256);
MobileSensors.start(Sensor.ACCELEROMETER, 200);
while (running) {
    int count = MobileSensors.read(samples, 100_000_000L);   // waits up to 100 ms
    for (int i = 0; i < count; i++) {
        consume(samples.sensor(i), samples.nanos(i), samples.value(i, 0), samples.value(i, 1), samples.value(i, 2));
    }
}
```

Only the pressure needs a permission, Motion and Fitness on iOS: `checkPermission()` and `requestPermission()`.

Good to know: the system picks the nearest rate it has. Android gives at most 200 Hz unless the app's manifest has the `HIGH_SAMPLING_RATE_SENSORS` permission, which `mobilefx-platform` does not bring. On iOS the accelerometer, linear acceleration, gyroscope and orientation come from one update and share the highest rate asked of the four, and the pressure comes about once a second whatever the rate.

On the desktop `isAvailable(sensor)` is false for every sensor, a start does nothing and `read` returns 0 at once.

## MobileCamera

The back camera with a live preview and recordings into H.264 mp4 files (1920 by 1080), with sound from the microphone when asked for. For a single picture use `MobilePictures`.

The preview is a view of the platform below the app's scene, not a JavaFX node. `CameraView` of `mobilefx-host` is the node for it, a `NativeView` that keeps the preview at its place in the layout and shows it through a hole in the scene, so the app's sheets, dialogs and menus draw over it. Taps go to the nodes over it:

```java
MobileCamera.requestPermission().thenAcceptAsync(status -> {
    if (status == PermissionStatus.GRANTED && MobileCamera.startPreview()) {
        content.getChildren().add(new CameraView());
    }
}, Platform::runLater);
```

The preview shows the whole frame letterboxed, `setPreviewFill(true)` covers the view edge to edge instead. The platform's preview is one view for the app's life, so one `CameraView` shows at a time: close it once the preview is no longer shown, and the next `CameraView` gets a new one. Without JavaFX the app places the handle of `getPreview()` itself with `setFrame` in scene px and `setShown`, and closes it.

`startRecording(file, fps, audio, listener)` records the running camera until `stopRecording()`, which returns once the file is complete. The listener hears every frame that is in the file with its capture time, on the system's camera thread, so it may not block. `addFailureListener` hears when the camera stops delivering: another app took it, the permission was taken away, or the app went to the background.

`takeStill(file)` writes a JPEG of the running camera, upright for the display's rotation at the call, and completes with the file once it is complete, on the system's camera thread. It fails with an `IllegalStateException` while the preview is not running and with an `IOException` when the capture failed.

It brings Android's `CAMERA` permission and the camera's usage description of iOS, and `RECORD_AUDIO` with the microphone's usage description when the app records or asks for the microphone. The app sets their wording in its `Info.plist`. The microphone has its own `checkMicrophonePermission()` and `requestMicrophonePermission()`.

On the desktop `isAvailable()` is false, the permission is `DENIED`, `startPreview()` returns false, `startRecording` throws an `IllegalStateException` and `takeStill` fails with one.

## MobilePictures

The system's own camera screen for one picture, stored as a JPEG in a directory of the app:

```java
MobilePictures.requestPermission().thenCompose(status -> MobilePictures.takePicture(directory)).thenAcceptAsync(file -> {
    if (file != null) {
        show(file);
    }
}, Platform::runLater);
```

The future completes with null when the user took none. On iOS the app's `Info.plist` needs an `NSCameraUsageDescription`. `requestPermission()` asks for the camera where it is needed: on iOS, and on Android when the app's manifest has the camera permission, as when it also uses `MobileCamera`. Without that permission Android needs none and it answers GRANTED. On the desktop `isAvailable()` is false and the future completes with null at once.

## MobileLocation

The location while the app is in use, about one fix a second at the best accuracy the phone has. On Android the fixes come from the system's `LocationManager`, so Play services are not needed.

```java
MobileLocation.requestPermission().thenAcceptAsync(status -> {
    MobileLocation.addListener(fix -> show(fix.getLatitude(), fix.getLongitude(), fix.getHorizontalAccuracy()), Platform::runLater);
    if (!MobileLocation.start()) {
        say("no location: enabled " + MobileLocation.isEnabled() + ", permission " + MobileLocation.checkPermission());
    }
}, Platform::runLater);
```

`start()` returns false when the location is switched off in the system's settings (`isEnabled()`) or not permitted, and a start is needed again after either changed. A fix has latitude, longitude, altitude, accuracy, speed and course, and NaN for what the system does not know.

Good to know: on Android the user may allow only the approximate location, which counts as granted and gives far fewer and coarser fixes. `getAltitude()` is above mean sea level on both, NaN on Android before 14 or when a fix has none. `getEllipsoidalAltitude()` is above the WGS84 ellipsoid, which differs from it by up to about 100 m. There is no location in the background.

On the desktop `isAvailable()` and `isEnabled()` are false, the permission is `DENIED` and `start()` returns false.

## MobileFiles

The system's share sheet and its document and photo pickers. None needs a permission, not even to the photo library.

```java
MobileFiles.shareFiles(List.of(report), "This week's report");
MobileFiles.shareText("https://example.com/item/42", "A link");

MobileFiles.pickFiles(directory, List.of("pdf", "csv")).thenAcceptAsync(copies -> copies.forEach(this::open), Platform::runLater);
MobileFiles.pickPhotos(directory, 10).thenAcceptAsync(photos -> photos.forEach(this::show), Platform::runLater);
```

`pickFiles` and `pickPhotos` copy what the user picks into a directory of the app and complete with the copies, empty on a cancel. The app never works on the original, so there is no access to keep or give back. A share returns at once and does not tell whether the user sent the files anywhere.

Good to know: on Android only files in the app's own directories can be shared, which the directories of `MobilePlatform` are. An empty list of extensions takes any file.

`pickPhotos` shows PHPicker on iOS and Android's photo picker from Android 13, and on 11 and 12 with the system update that brings it. Elsewhere the document picker for images picks instead, which may hand over more than the count, and only the first ones are copied. The photo picker's own limit, `MediaStore.getPickImagesMaxLimit()`, caps the count. The module compiles against an app's `compileSdk` of 33 or later.

iOS hands over a HEIC photo as JPEG. Android keeps the camera's format, which may be HEIF, and JavaFX cannot read HEIF.

On the desktop `isAvailable()` is false, a share does nothing and both pickers complete empty at once. A desktop build of the app uses JavaFX's `FileChooser` there.

## MobileBrowser

The in-app browser: Safari's view controller on iOS, a Chrome Custom Tab on Android. It shows a web page over the app, with the system's Done or close button to return, and needs no permission. The app cannot read or change the page, and `MobilePlatform.openUrl` hands a URL to another app instead.

```java
MobileBrowser.setOnClosed(this::refresh, Platform::runLater);
MobileBrowser.open(URI.create("https://example.com/help"), MobileBrowser.Options.DEFAULT.withToolbarColor(0xFFE96E38));
```

Only http and https URIs open. The options set the toolbar's color and whether the bars collapse on scrolling, on Android whether the page's title and a share button show, and on iOS the buttons' color, the dismiss button's label and whether the page starts in reader mode.

Good to know: on Android without a browser that offers Custom Tabs the default browser opens the page and `isAvailable()` is false. `close()` dismisses the browser on both systems, on Android by bringing the app's activity back over the Custom Tab, which does nothing for the default browser.

For a sign-in, `authenticate(uri, callbackScheme)` shows the page on the system's own sheet, ASWebAuthenticationSession on iOS and Chrome's Auth Tab on Android, and completes with the address the page redirects to on the app's scheme, or with null when the user closed it. One sign-in shows at a time. On Android with a browser that has no Auth Tab a plain Custom Tab shows the page, and the app names its scheme, in lower case, as `-Dmobile.browser.callbackScheme` in the image build arguments so the redirect comes back to it. Without it the build leaves the intent filter out. On the desktop it completes with null at once.

On the desktop `isAvailable()` is false and `open` does nothing. A desktop build of the app uses `MobilePlatform.openUrl` there.

## MobileNetwork

What UDP on the local network needs from the system, and the http and https URL handlers.

- `setMulticastEnabled(true)` lets multicast and broadcast packets through Android's WiFi filter, which some phones drop otherwise. It costs battery while on.
- `setReceiveBufferSize(socket, bytes)` sets a UDP socket's receive buffer, which the JDK caps at 64 KB on iOS.
- `enableUrlProtocols()` puts the `http` and `https` URL handlers into the image. A native image needs it before `URL.openConnection`, `openStream` or JavaFX's `new Image(url)` open an http or https address, and it adds the TLS code, about 8 MB. `java.net.http.HttpClient` works without it, and on the desktop it does nothing.

Its two calls bring Android's `CHANGE_WIFI_MULTICAST_STATE` permission and the local network usage description of iOS, and every app has `INTERNET`. An app that talks to the local network only through the JDK's sockets adds `NSLocalNetworkUsageDescription` to its own `Info.plist`. On the desktop the two calls go through the JDK.

## Not there

Bluetooth, notifications, background execution, in-app purchases, biometrics, contacts and the connectivity status have no module. An app that needs one writes a module of its own, with its natives as sources in its jar: [Writing a module with native code](native-modules.md).

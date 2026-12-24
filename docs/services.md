# Services

This page covers what an app can ask of the phone beyond its user interface. Every app has a base, and each service has its own package. None of them uses JavaFX, so a library without a user interface can use them too. `examples/example-services` has a page for each service, and the javadoc of each entry class is the full reference.

| Need | Entry class |
|---|---|
| directories, app state, device, battery, haptics, links, files opened by other apps | `us.hebi.mobile.platform.MobilePlatform` |
| small settings that stay | `us.hebi.mobile.settings.MobileSettings` |
| tokens and other secrets | `us.hebi.mobile.securestorage.MobileSecureStorage` |
| accelerometer, gyroscope, magnetometer, orientation, pressure | `us.hebi.mobile.sensors.MobileSensors` |
| camera preview and video recording | `us.hebi.mobile.camera.MobileCamera` |
| one picture from the system's camera | `us.hebi.mobile.pictures.MobilePictures` |
| location | `us.hebi.mobile.location.MobileLocation` |
| microphone as 16-bit PCM, recorded to WAV or AAC | `us.hebi.mobile.incubator.audio.MobileAudio` |
| short sound effects with overlapping voices | `us.hebi.mobile.incubator.audio.SoundClip` |
| share sheet, document and photo pickers | `us.hebi.mobile.files.MobileFiles` |
| web pages over the app | `us.hebi.mobile.browser.MobileBrowser` |
| the store's review prompt and the app's store page | `us.hebi.mobile.incubator.store.MobileStore` |
| UDP on the local network, http and https for `URL.openConnection` | `us.hebi.mobile.network.MobileNetwork` |
| whether the phone is online, on WiFi or cellular, and whether data costs | `us.hebi.mobile.network.MobileConnectivity` |
| Bluetooth LE devices nearby and connections to them | `us.hebi.mobile.incubator.bluetooth.MobileBluetooth` |
| notifications at a time, also while the app is not running | `us.hebi.mobile.incubator.notifications.MobileNotifications` |
| push messages from the app's server | `us.hebi.mobile.incubator.notifications.MobilePush` |

The services in `us.hebi.mobile.incubator` come with `mobilefx-incubator`, as described under [Incubator](#incubator). All others are in `mobilefx-platform`, which comes with `mobilefx-host`. Each of the two jars brings the native code, the Android permissions, and the `Info.plist` entries of each service. The app's build compiles and collects them only for the services used by the app, as described in [What a build declares](#what-a-build-declares). A library without JavaFX depends on `mobilefx-platform` alone:

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-platform</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

## What all of them share

**Threads.** Every listener takes the executor that runs it. Pass `Platform::runLater` for the FX thread, or `Runnable::run` for the platform's thread. The platform's thread is the system's main thread, which is not the FX thread. Futures usually complete on the system's main thread. Camera stills, Bluetooth, and notifications can complete on another thread, as their javadoc says. A future that has nothing to wait for completes on the calling thread. So an FX app passes `Platform::runLater` to their async methods:

```java
MobilePlatform.addPowerListener(this::showBattery, Platform::runLater);
MobileLocation.requestPermission().thenAcceptAsync(this::showStatus, Platform::runLater);
```

To remove a listener, pass the same object that was added. A method reference such as `this::showBattery` usually creates a new object each time it is evaluated, so keep it in a field:

```java
private final Runnable onPower = this::showBattery;

MobilePlatform.addPowerListener(onPower, Platform::runLater);
MobilePlatform.removePowerListener(onPower);
```

Listeners called at a high rate are the exception, and their javadoc says so. Sensor samples arrive on a thread of `MobileSensors`, and camera frames arrive on the system's camera thread. Neither listener may block.

**Permissions.** A check returns a `PermissionStatus`, which is `GRANTED`, `DENIED` (a request will ask the user), or `BLOCKED`. A blocked permission means that the system no longer asks, and only the app's page in the system settings can change it. `MobilePlatform.openAppSettings()` opens that page. On iOS a denied permission is blocked right away, since iOS asks only once. A request returns a future with the status after the user answered. Ask when the user starts using the feature, not at launch.

**The desktop.** Every call exists on the desktop JVM, so an app runs there unchanged, but most services have nothing behind them. There, `isAvailable()` is false, checks return `DENIED`, and starts return false. The futures complete right away. The pickers of `MobileFiles` complete with an empty list, `MobilePictures.takePicture` and `MobileBrowser.authenticate` with null, and `MobileCamera.takeStill` with an `IllegalStateException`. Settings and secure storage really work on the desktop, backed by files. If an app guards a feature with `isAvailable()`, the desktop needs no special case. The section of each service below says what the service does on the desktop.

**Cancel.** When the user closes a system screen without a result, its future completes normally. The rule is that a list result comes back empty and a single result comes back null. This applies to the pickers of `MobileFiles`, `MobilePictures.takePicture`, and `MobileBrowser.authenticate`. Failures are exceptions. `MobileCamera.takeStill` shows no screen, so there is nothing to cancel and it can only fail.

**Failures.** Things the app can check before a call are reported as values: a missing permission and a feature the phone does not have. The value is a `PermissionStatus`, `isAvailable()`, a `start()` that returns false, or a null or empty result. When the user denies a permission request, its future completes with `DENIED` or `BLOCKED` and never fails. A user who closes a sheet gets a null or empty result.

When the system could not carry out a call, the call fails with a `MobileServiceException`. `MobileSecureStorage.putString` and `putBytes` throw it, and the other calls complete their future with it, possibly wrapped in a `CompletionException`. `getReason()` tells why:

- `NOT_PERMITTED`: the permission is not granted. `checkPermission()` then says whether a request still asks.
- `DISABLED`: the user switched the feature off in the system settings.
- `UNAVAILABLE`: the phone, its OS version, or the desktop does not have the feature. The incubator services (store, push, notifications, and Bluetooth LE) fail with it wherever `isAvailable()` returns false.
- `FAILED`: the system tried and did not succeed. The message is the system's, for a log.

- `isAvailable()` returns false, permission checks return `DENIED`, and start methods return false.
- Futures complete right away. The pickers of `MobileFiles` return an empty list, and `MobilePictures.takePicture` and `MobileBrowser.authenticate` return null. `MobileCamera.takePicture` fails with an `IllegalStateException`.

**Time.** Sensor samples and locations carry the time of the system's monotonic clock, `MobilePlatform.clockNanos()`, so they can be related to each other. On a phone this clock is not the same as `System.nanoTime()`. A camera frame carries the system's timestamp and its time source. The source is either the same clock or unknown. Timestamps from an unknown source are only comparable with frames within the same recording.

### Canceled screens

When the user closes a screen of the system without a result, the future completes normally with an empty list or with null. This applies to the pickers of `MobileFiles`, `MobilePictures.takePicture`, and `MobileBrowser.authenticate`. `MobileCamera.takePicture` shows no screen, so it can't be canceled by the user and only completes with a file or an exception.

### Failures

Problems that an app can check before a call are reported as return values, such as a missing permission or a feature that the phone does not have. Depending on the method this is a `PermissionStatus`, `isAvailable()`, a `start()` that returns false, or a result that is null or empty. A permission request never fails. If the user denies it, the future completes with `DENIED` or `BLOCKED`.

A call that the system could not carry out fails with a `MobileServiceException`. `MobileSecureStorage.putString` and `putBytes` throw it directly. The other calls complete their future with it, possibly wrapped in a `CompletionException`. `getReason()` returns one of the following:

- `NOT_PERMITTED`: the permission is not granted. `checkPermission()` tells whether a request would still ask the user.
- `DISABLED`: the user turned the feature off in the system settings.
- `UNAVAILABLE`: the feature does not exist on this phone, on this OS version, or on the desktop. Push, notifications, and Bluetooth LE fail with this reason whenever `isAvailable()` returns false, and the store does so on the desktop.
- `FAILED`: the system tried and did not succeed. The message comes from the system and is meant for a log.

Mistakes of the caller throw or complete with an `IllegalArgumentException` or `IllegalStateException`. Examples are a wrong argument, or a second sign-in while another one is showing.

### Time

Sensor samples and locations have timestamps of the monotonic clock of the system, so they can be compared with each other. `MobilePlatform.clockNanos()` returns the current time of this clock. On a phone it is not the same clock as `System.nanoTime()`.

A camera frame has a timestamp and the source of the timestamp. The source is either the same clock or unknown. Timestamps from an unknown source can only be compared within the same recording.

The JavaFX classes take a `javafx.util.Duration`. The services work without JavaFX, so they take a timeout as a `long` and a `TimeUnit`, like `java.util.concurrent`. Sample times are `long` nanoseconds, and rates are in Hz or frames per second.

## What a build declares

The build adds a service's Android permissions, its `Info.plist` usage descriptions, its native code, and the Android libraries it needs only when the app uses the service. It decides this from the code found reachable by the native image analysis. For example, an app that never calls `MobileLocation` asks for no location permission and needs no `NSLocationWhenInUseUsageDescription`. Any call into the entry class counts, so an app that only calls `MobileCamera.isAvailable()` still declares the camera. The microphone is declared for `MobileAudio`, and for `MobileCamera` only when the app calls `startRecording` or `requestMicrophonePermission`. `INTERNET` is declared for every app. The http and https URL handlers come only with `MobileNetwork.enableUrlProtocols()`.

Every build writes `target/mobile/mobile-metadata-report.json`, which lists each entry of the jars with its condition, whether the condition held, and what the entry added. An iOS build warns when the app's `ios/Info.plist` lacks a usage description needed by a used service, and `target/mobile/ios/Info.plist.sample` has the texts from the jars. There are no build switches for this. A permission or key that the build missed goes into the app's own manifest or `Info.plist`. [Writing a module with native code](native-modules.md#parts-that-only-a-used-module-adds) describes the metadata file that drives this.

## MobilePlatform

_MobilePlatform_ is the base. It covers what the system reports about the app and the phone.

- **Directories**: `getSupportDirectory()` for files that should stay, `getCacheDirectory()` for files the system may clear, `getTempDirectory()`, and `getDocumentsDirectory()` for the user's files. On iOS the documents can show in the Files app, and on Android the documents directory is the support directory.
- **App state**: `getAppState()` and `addAppStateListener`, with the states `ACTIVE`, `INACTIVE`, and `BACKGROUND`. A _MobileApplication_ gets the changes through its `onForeground`, `onActive`, `onInactive`, and `onBackground` methods. These start only after the app was active once, so an app sent to the background before that gets no `onBackground` call.
- **Device and app**: `getDeviceKind()` (phone or tablet), `getDeviceModel()`, `getOsName()`, `getOsVersion()`, `getAppVersion()`, and `getAppBuild()`.
- **Display**: `getScreenWidth()`, `getScreenHeight()`, `getScreenDensity()`, `getFontScale()`, `isLandscape()`, `getDisplayRotation()`, `isSystemDark()`, and `isReducedMotion()`. `isCrossFade()` is the "Prefer Cross-Fade Transitions" setting of iOS. `isShowPasswords()` is the "Show passwords" setting of Android and always true on iOS. `addDisplayListener` reports changes. FX apps bind to the properties of `MobileFx` instead.
- **Power**: `getBatteryLevel()`, `getBatteryState()`, and `getThermalState()`. `addPowerListener` reports changes.
- **Control**: `setOrientationLock`, `setKeepScreenOn`, `setAppearance`, and `playHaptic`. There are haptics for a tap, a selection, success, an error, and more. On Android they follow the touch feedback setting of the system.
- **Links and files**: `openUrl` opens a URL in the browser or in the app that is registered for it. `addUrlOpenListener` receives the URLs that open this app. `addFileOpenListener` receives files from other apps as copies in the temp directory, and files that were shared together arrive in a single call. The app has to declare the schemes and file types in its manifest and `Info.plist`, as described in [The JavaFX host](host.md#files-and-links).
- **Formats**: `is24HourFormat()`, and `getDateTimePattern` for the date and time patterns of iOS.

On the desktop, the support directory is the system's folder for app data under `mobile.app.name`, or the working directory when that property is not set. The documents directory is the user's home. The device getters, `getOsName()`, and `getOsVersion()` are empty, the screen is 0 by 0, and the battery level is NaN. The control calls do nothing, and `openUrl` opens the desktop's browser.

## MobileSettings and MobileSecureStorage

`MobileSettings` keeps small typed values that outlive the process. It uses NSUserDefaults on iOS, SharedPreferences on Android, and a properties file in the support directory on the desktop. A put is visible to the next get right away, and `flush()` writes to disk before it returns.

```java
MobileSettings.putString("name", "services");
MobileSettings.putBoolean("dark", true);
String name = MobileSettings.getString("name", "<none>");
```

Getting a key that holds another type returns the default. Ints and longs are one integer type. Android has no double type, so a double is kept as its decimal text.

`MobileSecureStorage` keeps tokens and other small secrets. It uses the Keychain on iOS, and on Android it keeps each value encrypted under an Android Keystore key.

```java
MobileSecureStorage.putString("token", token);
String token = MobileSecureStorage.getString("token");   // null if there is none
```

On iOS a value may outlive an uninstall of the app, and it is never synced to another device. On Android the key is not part of a backup, so a value restored onto another phone cannot be read and is dropped. **On the desktop the values are in a plain file** readable by anyone who can read the user's files, and the first use logs a warning. Without `mobile.app.name` that file is in the working directory, so keep it out of version control.

## MobileSensors

_MobileSensors_ covers the motion sensors: `ACCELEROMETER` and `LINEAR_ACCELERATION` in m/s², `GYROSCOPE` in rad/s, `MAGNETOMETER` in µT, `ORIENTATION` as a quaternion, and `PRESSURE` in kPa. The axes are the phone's, with x to the right, y up along the screen, and z out of the screen.

There are two ways to get samples, and the sensors run in only one of them at a time.

A listener suits a display or a slow consumer. It is called on the module's thread:

```java
MobileSensors.start(Sensor.GYROSCOPE, 50, (nanos, x, y, z, unused) -> latest = new double[]{x, y, z});
...
MobileSensors.stop(Sensor.GYROSCOPE);
```

For a high rate, the app's own thread reads batches instead, which allocates nothing per sample:

```java
var samples = new SensorSamples(256);
MobileSensors.start(Sensor.ACCELEROMETER, 200);
while (running) {
    int count = MobileSensors.read(samples, 100, TimeUnit.MILLISECONDS);
    for (int i = 0; i < count; i++) {
        consume(samples.getSensor(i), samples.getTimestampNanos(i), samples.getValue(i, 0), samples.getValue(i, 1), samples.getValue(i, 2));
    }
}
```

Only the pressure sensor needs a permission, which is Motion and Fitness on iOS. It is checked with `checkPermission()` and requested with `requestPermission()`.

The system picks the nearest supported rate. Android gives at most 200 Hz unless the app's manifest has the `HIGH_SAMPLING_RATE_SENSORS` permission. `mobilefx-platform` does not add it. On iOS the accelerometer, linear acceleration, gyroscope, and orientation come from one update and share the highest rate requested of the four. Pressure arrives about once a second at any rate.

On the desktop, `isAvailable(sensor)` is false for every sensor, a start does nothing, and `read` returns 0 right away.

## MobileCamera

_MobileCamera_ gives access to the back camera with a live preview. It records into H.264 mp4 files (1920 by 1080), with sound from the microphone when asked for. For a single picture, use `MobilePictures` instead.

The preview is a platform view below the app's scene. `CameraView` from `mobilefx-host` is the JavaFX node for it. It is a _NativeView_: it moves the preview to its position in the layout and shows it through a hole in the scene, so the app's sheets, dialogs, and menus draw over it. Taps go to the nodes above it:

```java
MobileCamera.requestPermission().thenAcceptAsync(status -> {
    if (status.isGranted() && MobileCamera.startPreview()) {
        content.getChildren().add(new CameraView());
    }
}, Platform::runLater);
```

The preview shows the whole frame letterboxed, and `setPreviewFill(true)` makes it cover the view edge to edge instead. The platform has a single preview view for the app's whole life, so only one `CameraView` shows at a time. Close the `CameraView` once the preview is no longer shown, and the next `CameraView` gets a new preview view. Without JavaFX, the app positions the handle from `getPreview()` itself with `setFrame` (in scene px) and `setShown`, and closes it when done. On iOS 15, the preview stays upside down after the phone turns from one landscape directly to the other.

`startRecording(file, fps, audio, listener)` records the running camera until `stopRecording()`, which returns once the file is complete. The listener receives every frame that goes into the file, together with its capture time. It is called on the system's camera thread, so it may not block. `addFailureListener` reports when the camera stops delivering frames, for example because another app took it, the permission was taken away, or the app went to the background.

`takeStill(file)` writes a JPEG from the running camera, rotated upright in its pixels for the display rotation at the time of the call, with no EXIF rotation. The other metadata, such as the capture time, camera settings and location, is kept. Its future completes with the file once the file is written, on the system's camera thread. It fails with an `IllegalStateException` while the preview is not running, and with a `MobileServiceException` of reason `FAILED` when the capture failed.

The module brings Android's `CAMERA` permission and iOS's camera usage description. It also brings `RECORD_AUDIO` and the microphone's usage description when the app records or asks for the microphone. The app sets their wording in its `Info.plist`. The microphone has its own `checkMicrophonePermission()` and `requestMicrophonePermission()`.

`startRecording(file, fps, audio, listener)` records the running camera. `stopRecording()` ends the recording and returns once the file is complete. The listener receives the capture time of every frame in the file. It gets called on the camera thread of the system, so it must not block.

`addFailureListener` reports when a recording could not start or when the camera stops delivering frames. For example, another app may have taken the camera, the permission may have been revoked, or the app went to the background.

### Still pictures

`takePicture(file)` writes a JPEG from the running camera. The pixels are rotated to be upright for the display rotation at the time of the call, so the file has no EXIF rotation. Other metadata such as the capture time, the camera settings, and the location is kept.

The future completes on the camera thread of the system once the file is written. It fails with an `IllegalStateException` if the preview is not running, and with a `MobileServiceException` of reason `FAILED` if the capture failed.

### Permissions

The build adds the `CAMERA` permission on Android and the camera usage description on iOS. If the app records or asks for the microphone, it also adds `RECORD_AUDIO` and the usage description of the microphone. The texts that the user sees can be changed in the `Info.plist` of the app. The microphone has separate methods, `checkMicrophonePermission()` and `requestMicrophonePermission()`.

On the desktop, `isAvailable()` is false, the permission is `DENIED`, and `startPreview()` returns false. `startRecording` reports `INTERNAL` to the failure listeners, and `takePicture` fails with an `IllegalStateException`.

## MobilePictures

_MobilePictures_ shows the system's own camera screen for one picture and stores the picture as a JPEG in a directory of the app:

```java
MobilePictures.requestPermission().thenCompose(status -> MobilePictures.takePicture(directory)).thenAcceptAsync(file -> {
    if (file != null) {
        show(file);
    }
}, Platform::runLater);
```

The future completes with null when the user took no picture. On iOS the app's `Info.plist` needs an `NSCameraUsageDescription`. `requestPermission()` asks for the camera permission only where it is needed: always on iOS, and on Android only when the app's manifest has the camera permission, for example because the app also uses `MobileCamera`. Otherwise Android needs no permission and the request returns `GRANTED`. On the desktop, `isAvailable()` is false and the future completes with null right away.

## MobileLocation

_MobileLocation_ reports the location while the app is in use, at about one fix per second and with the phone's best accuracy. On Android the fixes come from the system's `LocationManager`, so Play services are not needed.

```java
MobileLocation.requestPermission().thenAcceptAsync(status -> {
    MobileLocation.addLocationListener(fix -> show(fix.getLatitude(), fix.getLongitude(), fix.getHorizontalAccuracy()), Platform::runLater);
    if (!MobileLocation.start()) {
        say("no location: enabled " + MobileLocation.isEnabled() + ", permission " + MobileLocation.checkPermission());
    }
}, Platform::runLater);
```

`start()` returns false when the location is switched off in the system settings (`isEnabled()`) or not permitted. After either changes, the app has to call `start()` again. A fix has latitude, longitude, altitude, accuracy, speed, and course, with NaN for whatever the system does not know.

On Android the user may allow only the approximate location. That counts as granted, but it gives far fewer and coarser fixes. `getAltitude()` is above mean sea level on both platforms, and it is NaN on Android before 14 or when a fix has no altitude. `getEllipsoidalAltitude()` is above the WGS84 ellipsoid, which differs from mean sea level by up to about 100 m. There is no location in the background.

On the desktop, `isAvailable()` and `isEnabled()` are false, the permission is `DENIED`, and `start()` returns false.

## MobileFiles

_MobileFiles_ opens the system's share sheet and its document and photo pickers. None of them needs a permission, not even for the photo library.

```java
MobileFiles.shareFiles(List.of(report), "This week's report");
MobileFiles.shareText("https://example.com/item/42", "A link");

MobileFiles.pickFiles(directory, List.of("pdf", "csv")).thenAcceptAsync(copies -> copies.forEach(this::open), Platform::runLater);
MobileFiles.pickPhotos(directory, 10).thenAcceptAsync(photos -> photos.forEach(this::show), Platform::runLater);
```

`pickFiles` and `pickPhotos` copy what the user picks into a directory of the app and complete with the copies, or with an empty list on a cancel. The app only gets copies, so there is no access to the originals to keep or release. A share returns right away and does not tell whether the user sent the files anywhere.

On Android only files in the app's own directories can be shared, which includes the directories of `MobilePlatform`. An empty list of extensions accepts any file.

`pickPhotos` shows PHPicker on iOS. On Android it shows the system's photo picker from Android 13 on, and on Android 11 and 12 with the system update that brings it. Elsewhere it falls back to the document picker for images. That picker may return more files than the count, and only the first ones are copied. The count is capped at the photo picker's own limit, `MediaStore.getPickImagesMaxLimit()`. The module needs the app's `compileSdk` to be 33 or later.

iOS hands over a HEIC photo as JPEG. Android keeps the camera's format, which may be HEIF, and JavaFX cannot read HEIF.

On the desktop, `isAvailable()` is false, a share does nothing, and both pickers complete empty right away. A desktop build of the app uses JavaFX's `FileChooser` instead.

## MobileBrowser

_MobileBrowser_ is the in-app browser, which is Safari's view controller on iOS and a Chrome Custom Tab on Android. It shows a web page over the app, with the system's Done or close button to return, and it needs no permission. The app cannot read or change the page. To hand a URL to another app instead, use `MobilePlatform.openUrl`.

```java
MobileBrowser.setOnClosed(this::refresh, Platform::runLater);
MobileBrowser.open("https://example.com/help", MobileBrowser.Options.DEFAULT.withToolbarColor(0xFFE96E38));
```

Only http and https URLs open. The options set the toolbar's color and whether the bars collapse while scrolling. On Android they also set whether the page's title and a share button show. On iOS they also set the buttons' color, the label of the dismiss button, and whether the page starts in reader mode.

On Android without a browser that supports Custom Tabs, the default browser opens the page and `isAvailable()` is false. `close()` dismisses the browser on both systems. On Android it brings the app's activity back over the Custom Tab, which does not close a page in the default browser.

For a sign-in, `authenticate(url, callbackScheme)` shows the page on the system's own sheet, which is ASWebAuthenticationSession on iOS and Chrome's Auth Tab on Android. It completes with the URL that the page redirects to on the app's scheme, or with null when the user closed the sheet. Only one sign-in shows at a time. On Android with a browser that has no Auth Tab, a plain Custom Tab shows the page. For that case the app sets its scheme, in lower case, as `-Dmobile.browser.callbackScheme` in the image build arguments, so that the redirect comes back to the app. Without it, the build adds no intent filter for the redirect. On the desktop, `authenticate` completes with null right away.

On the desktop, `isAvailable()` is false and `open` does nothing. A desktop build of the app uses `MobilePlatform.openUrl` instead.

## MobileNetwork

_MobileNetwork_ covers the system settings needed by UDP on the local network, and the http and https URL handlers.

- `setMulticastEnabled(true)` lets multicast and broadcast packets through Android's WiFi filter, because some phones drop them otherwise. It costs battery while it is on.
- `setReceiveBufferSize(socket, bytes)` sets a UDP socket's receive buffer. The JDK caps it at 64 KB on iOS.
- `enableUrlProtocols()` puts the `http` and `https` URL handlers into the image. A native image needs this before `URL.openConnection`, `openStream`, or JavaFX's `new Image(url)` can open an http or https address. It adds the TLS code, which is about 8 MB. `java.net.http.HttpClient` works without it, and on the desktop the call does nothing.

An app that calls `setMulticastEnabled` or `setReceiveBufferSize` gets Android's `CHANGE_WIFI_MULTICAST_STATE` permission and iOS's local network usage description. Every app has `INTERNET`. An app that talks to the local network only through the JDK's sockets adds `NSLocalNetworkUsageDescription` to its own `Info.plist`. On the desktop, `setMulticastEnabled` does nothing, and `setReceiveBufferSize` goes through the JDK.

## MobileConnectivity

_MobileConnectivity_ reports the state of the phone's default network: whether the app may use it, whether it is metered or constrained, and which kinds of interface it uses. The state comes from NWPathMonitor on iOS and from the default network callback of Android's `ConnectivityManager`.

```java
MobileConnectivity.addStateListener(state -> showOffline(state.getStatus() != Status.CONNECTED), Platform::runLater);
if (MobileConnectivity.getState().isMetered()) {
    say("large downloads wait for WiFi");
}
```

The status is one of:

- `CONNECTED`: there is a default network that the app may use. This does not mean that the internet is reachable. A captive portal or a WiFi without uplink, such as a robot's access point, counts as connected, and requests can still fail.
- `BLOCKED`: there is a default network, but the system keeps the app off it. On iOS this means that the user switched off cellular data or WiFi for the app in Settings. On Android 10 and later it covers an always-on VPN in lockdown while the VPN is down, data restricted for the app, and Data Saver and battery restrictions while the app is in the background. Android 9 never reports it.
- `DISCONNECTED`: anything else.

Metered means cellular or a hotspot. Constrained means that the user wants to save data: Low Data Mode on iOS, Data Saver on a metered network on Android, and from Android 15 also a bandwidth constrained network. WiFi says nothing about iOS's local network permission. The transports are `WIFI`, `CELLULAR`, `ETHERNET`, `VPN`, and `OTHER`. They are reported for the default network also while it is blocked.

The system watches the network from the first listener until the last one is removed. A new listener gets the current state once, then each change. Listeners run on the system's thread unless their executor moves them. That thread is a private queue on iOS and the main thread on Android. Once the system has reported a state to the listeners, `getState()` returns that state. Otherwise it asks the system, which on iOS waits up to a second for the first result of a new monitor.

iOS has no VPN type and reports a VPN as `OTHER`, like other interfaces. Android's `ACCESS_NETWORK_STATE` is a normal permission. The build declares it, and the user is never asked for it. Without a listener, `getState()` on Android reports a blocked network with no transports and as neither metered nor constrained.

On the desktop `isAvailable()` is false, the state is connected with `OTHER` when any interface other than loopback is up, never metered or constrained, and listeners are never called.

## Incubator

These services come with `mobilefx-incubator`. An app adds it next to `mobilefx-host`. Their API may change in any release.

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-incubator</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

### MobileStore

_MobileStore_ shows the system's review prompt, which is SKStoreReviewController on iOS and Play In-App Review on Android, and opens the app's page in the store:

```java
MobileStore.requestReview().whenCompleteAsync((done, error) -> continueWork(), Platform::runLater);
```

The system decides whether the prompt shows: iOS at most three times a year, Play by its own quota. Neither tells the app whether the prompt showed or the user wrote a review, so the future completes the same either way. It fails with a `MobileServiceException` of reason `UNAVAILABLE` right away on the desktop. It fails with reason `FAILED` when the app has no activity (Android) or scene (iOS) in front to show the prompt over, or when Play's review service fails. On the desktop `isAvailable()` is false. On Android `isAvailable()` is true when the Play Store is installed, and only an app that calls `requestReview` gets Play's review library.

On Android the prompt shows only in a build installed from Play, through a testing track or internal app sharing. A debug or sideloaded build completes normally and shows nothing. On iOS a build run from Xcode shows the prompt on every call, and a TestFlight build never shows it. Both stores ask apps to request a review at a natural pause, such as after a finished task, and not from a button, since the prompt may not show.

`openStoreListing()` opens the app's Play Store page on Android, or its web page when the phone has no Play Store, and the App Store's review page on iOS. iOS needs the app's App Store id, the number in its App Store URL, as `-Dmobile.app.appStoreId` in the image build arguments, and throws an `IllegalStateException` without it. On the desktop `openStoreListing()` opens the App Store page in the browser when the id is set. A page that does not open is logged.

### MobileAudio

_MobileAudio_ records the microphone as 16-bit PCM, mono or stereo, at the rate the system gives. The system's audio thread writes into a native ring buffer, and the app's own thread reads from it into a buffer it owns, as with the batches of `MobileSensors`:

```java
MobileAudio.requestPermission().thenAccept(status -> {
    AudioFormat format = MobileAudio.start(new AudioFormat(48_000, 1));
    if (format == null) {
        return;   // no microphone, no permission or another app has it
    }
    Thread.ofPlatform().start(() -> {
        var samples = ShortBuffer.allocate(4800);
        while (running) {
            samples.clear();
            int frames = MobileAudio.read(samples, 100, TimeUnit.MILLISECONDS);
            if (frames < 0) {
                break;   // no capture runs any more
            }
            consume(samples.flip(), MobileAudio.getReadNanos());
        }
        MobileAudio.stop();
    });
});
```

`start` never asks for the permission and returns null without it. The reading loop runs on its own thread, since the future may complete on the FX thread or the system's main thread.

`start` returns the format given by the system. Its rate may differ from the one requested. The format's processing option selects what the system does to the sound: `RAW` by default, for measurements, or `VOICE` with echo cancellation and noise suppression, for calls. `getReadNanos()` is the capture time of the first frame of the last read, on the `MobilePlatform.clockNanos()` clock. `getDroppedFrames()` counts the frames that did not fit into the ring buffer because the app read too rarely.

When the system ends the capture, for example because a headset was plugged in or out or the audio route changed, the next read restarts it in the same format. A listener from `addFormatListener` is called with the new format when the rate changed, or with null when the restart failed. `read` then returns -1, as it does whenever no capture runs. On iOS an interruption such as a phone call usually ends the capture this way, because the call still holds the microphone when the next read tries to restart it. The app starts the capture again later.

`record(file, encoding)` writes the running capture into a file while the app keeps reading. It uses the capture's format and does not start a capture of its own. Only one recording runs at a time:

```java
AudioRecording recording = MobileAudio.record(dir.resolve("take.m4a"), AudioRecording.Encoding.AAC);
// ... reads go on, recording.pause() and resume() leave a part out
recording.close();   // returns with the file complete
```

`WAV` is lossless 16-bit PCM on every platform. `AAC` is AAC-LC in an MPEG-4 file (.m4a) from the system's encoder, at 64 kbit/s per channel, or two bits per sample below 32 kHz. AAC is only available on the phones. On the desktop, or at a rate not supported by AAC, `record` fails with reason `UNAVAILABLE`. It fails with `FAILED` when the file or the encoder does not open.

A recording has its own thread. It takes the frames from a second ring buffer about every 20 ms, so the encoder never runs on the audio thread. The recording's `getDroppedFrames()` counts the frames that did not fit into that buffer. `pause()` and `resume()` take effect within about 20 ms, the next time that thread takes frames.

When the system restarts the capture at the same rate, the recording continues in the same file without the gap. A different rate, a failed restart, `stop()` or `start()` end the recording. Its file is then complete up to that point, and `isRecording()` is false. On the desktop `stop()` loses the last frames that are still in the line, up to about 20 ms, while calling `close()` before `stop()` keeps them.

The app always calls `close()` itself. It throws with reason `FAILED` when writing failed, for example on a full disk. Until then a new `record` throws, also after the system ended the recording. A recording without frames has a `getDurationNanos()` of 0, its WAV file has no samples, and its AAC file on Android has 0 bytes. A WAV file gets its size fields rewritten every second. An .m4a file is not playable if the app was killed while recording, since its index is written at the end.

The module brings Android's `RECORD_AUDIO` permission and iOS's microphone usage description. On iOS the app's audio session uses the recording category, mode, and rate only while a capture runs, and after `stop()` other apps' audio resumes.

Capture works in the foreground only. Android gives silence in the background and while the user's microphone switch is off, without an error.

On the desktop a `javax.sound` `TargetDataLine` captures the sound, `RAW` and `VOICE` are the same, the permission is `GRANTED`, and no frames are counted as dropped.

### SoundClip

_SoundClip_ plays short sound effects, like JavaFX's `AudioClip`. Each `play` starts a new voice, so a sound can overlap itself:

```java
SoundClip click = SoundClip.load(App.class.getResource("click.wav"));   // or loadAsync(url)
click.play();
click.play(0.5);   // half the volume for this voice
click.close();     // frees the sound
```

`load` returns when the sound is ready to play. It throws an `IOException` if the source cannot be opened or decoded. `loadAsync` does the same on another thread. In an image, a sound on the class path needs resource metadata, for example `@Reachable(resources = "click.wav")`. WAV and MP3 work on every platform.

The settings and their ranges are the same as in `AudioClip`: volume, balance, pan, rate, priority, and cycle count. A higher rate plays faster and at a higher pitch. A cycle count of `INDEFINITE` loops until `stop()`. Changed settings apply to later plays. `play(volume, balance, rate, pan, priority)` sets them for a single voice. `stop()` stops all voices of the clip. All methods can be called from any thread.

A clip is kept in memory as a whole. It has no pause, position, or end callback. Use `MediaPlayer` in `us.hebi.mobilefx.media` for longer audio such as music.

On both phones all clips share 16 voices. When all voices are in use, a new play stops the voice with the lowest priority. If several have that priority, it stops the oldest one. All voices stop when the app goes to the background. The platforms differ as follows:

- Android: the voices come from one SoundPool, and the rate is limited to 0.5 to 2. SoundPool keeps at most 1 MB of decoded audio per sound, about 5.6 s at 44.1 kHz stereo, and drops the rest. Pan works like balance. SoundPool does not report the end of a voice, so `isPlaying()` is estimated from the duration of the sound.
- iOS: the voices play through one AVAudioEngine, and the rate is limited to 0.25 to 4. Balance works like pan. The sounds are silenced by the silent switch and mix with audio from other apps. This does not apply if the audio session already has another category, for example while a `MediaPlayer` is playing.
- Desktop: the sounds play through JavaFX's `AudioClip`. `mobilefx-incubator` declares `javafx-media` as an optional dependency, so the app has to add it itself. Without it `load` fails with reason `UNAVAILABLE`.

### MobileBluetooth

_MobileBluetooth_ uses Bluetooth LE as a central. It reports the adapter's state, scans for the advertisements of nearby devices, and connects to them. It uses CoreBluetooth on iOS, and `BluetoothLeScanner` and `BluetoothGatt` on Android.

```java
MobileBluetooth.requestPermission().thenAcceptAsync(status -> {
    scan = MobileBluetooth.scan(ScanFilter.ALL.withServices(HEART_RATE), new ScanListener() {
        public void onScanResult(ScanResult result) {
            show(result.getDeviceId(), result.getName(), result.getRssi());
        }
        public void onScanFailed(MobileServiceException failure) {
            say("no scan: " + failure.getReason());
        }
    }, Platform::runLater);
}, Platform::runLater);
```

`scan` returns a session. The app closes it when it no longer needs the results, for example when its page leaves the scene.

`getAdapterState()` is `ON`, `OFF`, or `UNSUPPORTED` without Bluetooth LE. On iOS it is also `UNAUTHORIZED` until the permission is granted, and `UNKNOWN` while iOS has not reported a state yet. iOS knows the state only while a listener watches or a scan runs, and returns `UNKNOWN` otherwise. `addAdapterStateListener` watches the state from the first listener until the last one is removed. A new listener gets the current state once, then each change.

A scan reports each advertisement that passes its filter. The filter takes a list of services and a name prefix. The advertisement has to contain one of the services. Each result has the device's id, name, signal strength, services, manufacturer data by company id, and the time on `MobilePlatform.clockNanos()`. The system runs one scan for all open sessions, and closing the last session stops it. A device is reported at most about ten times a second. On iOS a result combines what the advertisement and the scan response carry.

A scan that cannot start, or that stops on its own, calls `onScanFailed` once and reports nothing more. The `MobileServiceException` says why:

- `NOT_PERMITTED`: the permission is not granted.
- `DISABLED`: Bluetooth is switched off. Before Android 12 also when the location is switched off, which shows as `getAdapterState()` being `ON` while `MobileLocation.isEnabled()` is false.
- `UNAVAILABLE`: the phone has no Bluetooth LE.
- `FAILED`: the system refused the scan.

The listener runs on the system's thread unless its executor moves it. That thread is the central's queue on iOS and the Bluetooth thread on Android. Neither a check nor a scan asks for the permission. Only `requestPermission()` does.

The device id is opaque. On iOS it is a UUID made up by iOS per phone and app, and on Android it is the Bluetooth address, so the same device has a different id on another phone.

On Android 12 and later the permission is "nearby devices": `BLUETOOTH_SCAN`, declared as never used for location, and `BLUETOOTH_CONNECT`. Declaring it that way hides the advertisements of some beacons. Before Android 12 the permission is precise location, together with the legacy `BLUETOOTH` and `BLUETOOTH_ADMIN`. All three are declared with a `maxSdkVersion` of Android 11. Gradle's manifest merger applies that `maxSdkVersion` to the app's own `ACCESS_FINE_LOCATION` too, or to one from a library such as a maps SDK. An app that needs precise location on Android 12 and later therefore adds `tools:remove="android:maxSdkVersion"` to its own declaration.

iOS asks for Bluetooth when the app creates its central. `requestPermission()` creates it. The app's `Info.plist` needs an `NSBluetoothAlwaysUsageDescription`. Without it iOS would terminate the app, so the request logs that it is missing and returns `DENIED`.

Android allows five scan starts in 30 seconds and then silently returns no results. Keep a scan open while it is needed instead of starting it again and again. Opening a session that adds services to the filter also restarts the system's scan. Scans work in the foreground only, nothing keeps one running in the background.

`connect(deviceId)` connects to a device reported by a scan and completes with a `BleConnection`. The connection discovers the device's services, reads and writes their characteristics, and subscribes to their notifications:

```java
MobileBluetooth.connect(result.getDeviceId())
        .thenCompose(opened -> (connection = opened).discoverServices())
        .thenCompose(services -> connection.subscribe(SERVICE, DATA, IMU))
        .thenAcceptAsync(none -> say("subscribed"), Platform::runLater);

// later, from a reading thread or a timer, into ByteBuffer.allocateDirect(16 * 1024).order(ByteOrder.LITTLE_ENDIAN)
int count = connection.readNotifications(packets.clear(), 0, TimeUnit.MILLISECONDS);
packets.flip();
for (int i = 0; i < count; i++) {
    long nanos = packets.getLong();
    int id = packets.getShort() & 0xFFFF;
    byte[] value = new byte[packets.getShort() & 0xFFFF];
    packets.get(value);
}
```

A connect fails with `NOT_PERMITTED`, `DISABLED`, or `UNAVAILABLE` like a scan. It fails with `FAILED` when iOS does not know the device, or when Android gives up early, for example when the device is out of range. It fails with a `TimeoutException` if the device does not connect within about 10 seconds, or within the timeout passed to `connect(deviceId, timeout, unit)`. In both cases, scan again and connect to the result. A malformed device id throws an `IllegalArgumentException`. `cancel()` on the future ends the attempt. iOS knows only devices found by a scan or already connected to the system.

Each request returns a future that completes on the system's thread. It fails with `FAILED` when the device refused or the connection ended.

- `discoverServices()` lists the services with their characteristics and what each one supports.
- `read` returns a value.
- `write` sends a value with or without response, as its `WriteType` says.
- `getMaxWriteLength(type)` returns how many bytes one write can carry.

Android runs one operation at a time, so requests wait for the ones before them. It also requests the largest MTU when it connects. A write without response completes when the system accepted it, so a sender that waits for each future does not overrun the system's buffer. No request times out on its own. A device that does not answer blocks the requests behind it until the system ends the connection after about 30 seconds. For a shorter limit, use `orTimeout` and `close()`.

Notifications are polled, since a device may send hundreds a second. `subscribe` turns on a characteristic's notifications, or its indications when it has no notifications, and tags its packets with an id from 0 to 65535 picked by the app. The packets wait in a 64 KiB native ring buffer per connection, without a call into Java for each one. `readNotifications` copies as many whole packets as fit into the app's buffer, which must be direct or array-backed and in little endian order. Each packet is written as a long with the receive time on `MobilePlatform.clockNanos()`, an unsigned short id, an unsigned short value length, and then the value. On iOS a read of a subscribed characteristic is answered by its next notification, which also goes into the packets. A packet that finds the ring buffer full is dropped and counted in `getDroppedNotifications()`.

`addDisconnectListener` is called once when the device or the system ends the connection. `close()` disconnects and releases what the system holds. On Android that is the GATT client. A phone has only a few of them. Pairing and bonding are not supported yet, and connections work in the foreground only, like scans.

On the desktop `isAvailable()` is false, the adapter is `UNSUPPORTED`, the permission is `DENIED`, and a scan and a connect fail right away with `UNAVAILABLE`.

### MobileNotifications

_MobileNotifications_ schedules local notifications shown by the system at a given time, also while the app is not running. It uses AlarmManager and NotificationManager on Android and UNUserNotificationCenter on iOS. A tap opens the app and hands it the notification's payload.

```java
MobileNotifications.requestPermission().thenAccept(status -> { ... });
MobileNotifications.schedule(LocalNotification.builder().setId("tea").setTitle("Tea").setBody("It is ready")
        .setTime(Instant.now().plus(Duration.ofMinutes(4))).setPayload("tea").build());
MobileNotifications.addTapListener((id, payload) -> open(payload), Platform::runLater);
```

The id identifies a notification for `cancel(id)` and `getPending()`, and scheduling a pending id replaces that notification. A time in the past shows the notification right away. `schedule` never asks for the permission. Without the permission its future fails with `NOT_PERMITTED`, and while `isEnabled()` is false it fails with `DISABLED`. Android 13 and later ask for `POST_NOTIFICATIONS`. Below 13 there is nothing to ask, and `isEnabled()`, the user's switch for the app, is the only sign that notifications show. iOS asks for alerts and sounds, without badges.

The tap that started the app is the launch tap. `takeLaunchTap()` in `main` returns it once, with the notification's id and payload, and null after that. Later taps go to the tap listeners. Taps that arrive before the first listener is added wait for it, like the URLs of `addUrlOpenListener`. Each tap reaches the app once, through one of the two.

On Android the notification opens the app's launch activity directly, and `MobileHost.deliverIntent` passes the tap on, as it does for a URL. The activity is opened with `CLEAR_TOP` and `SINGLE_TOP`, so a running activity gets the tap in `onNewIntent` instead of starting again. Whatever the app shows on top of it closes, so an open picker or permission request ends as cancelled or denied.

On iOS the platform becomes the notification center's delegate when the image starts. To get the launch tap it must do so before the launch ends, so a host with its own `main.swift` starts the image in `didFinishLaunching`, as `MobileFxHost` does. iOS also shows a notification as a banner while the app is in front.

Android shows a notification within a few minutes of its time, also in Doze. A notification built with `exact(true)` shows on time if `canScheduleExact()` is true when it is scheduled. That requires the `SCHEDULE_EXACT_ALARM` permission, which the user grants on the page opened by `openExactAlarmSettings()`. Android 14 denies it to a new install, Android 12 and 13 grant it at install, and revoking it drops the app's exact alarms. Only an app that calls `exact`, `canScheduleExact`, or `openExactAlarmSettings` declares the permission. The build never declares `USE_EXACT_ALARM`, which Play reserves for alarm clocks and calendars. iOS always shows notifications on time, and keeps only an app's 64 soonest ones, so a schedule fails with `FAILED` while 64 others are pending.

On Android a notification goes to a channel, and the user switches notifications on and off per channel. `createChannel(id, name, importance)` creates one, and Android fixes its importance at creation. `LocalNotification.Builder.channel(id)` selects it. Without a channel a notification goes to one named "Notifications", created by the first schedule. Its name is in English, since the platform has no translations of its own. The small icon is the app's monochrome drawable `mobile_notification_icon` in `res/drawable`, a white shape on a transparent background. Without it Android draws the app's icon as a white square, and the app logs that once. A release build that shrinks resources keeps the drawable only when the app's `res/raw/keep.xml` lists it with `tools:keep="@drawable/mobile_notification_icon"`, since nothing refers to it except by name.

Android keeps the pending notifications in the app's preferences and schedules them again after a reboot, an app update, and a change of the clock or the time zone. This uses a receiver declared by the build together with `RECEIVE_BOOT_COMPLETED`. Neither the rescheduling nor showing a notification starts the image. A force stop drops the alarms, and they come back with the next start of the app or the phone. Repeats, actions, badges, images, and grouping are not supported yet.

`getAndClearLaunchTap()` returns the id and the payload of the tap that opened the app. It returns the tap only once, and null if there is none. An app typically calls it in `main`.

Later taps go to the tap listeners. Taps that arrive before the first listener was added are kept for it, like the URLs of `addUrlOpenListener`. If several taps are waiting, `getAndClearLaunchTap()` returns the latest one and drops the others.

On Android the tap opens the launch activity, and `MobileHost.deliverIntent` passes the tap on, like it does for a URL. A running activity stays, but everything on top of it is closed. For example, an open picker or permission request ends as canceled or denied.

On iOS the platform becomes the delegate of the notification center when the image starts. A host with a custom `main.swift` has to start the image in `didFinishLaunching`, as `MobileFxHost` does. Otherwise the launch tap gets lost.

#### Exact times on Android

By default Android shows a notification within a few minutes of the given time, also in Doze. A notification with `setExact(true)` is shown on time if `canScheduleExact()` is true when it gets scheduled. iOS always shows notifications on time.

On Android 12 and later, exact times need the `SCHEDULE_EXACT_ALARM` permission. Android 12 and 13 grant it when the app is installed, and Android 14 denies it for new installs. The user can grant it on the page that `openExactAlarmSettings()` opens. Revoking it drops the exact alarms of the app.

The build only declares the permission for apps that call `setExact`, `canScheduleExact`, or `openExactAlarmSettings`. It never declares `USE_EXACT_ALARM`, which Play reserves for alarm clocks and calendars.

#### Channels on Android

Every notification on Android belongs to a channel, and users can turn each channel on or off. `createChannel(id, name, importance)` creates one, and `LocalNotification.Builder.setChannel(id)` selects it. The importance can't be changed later.

Notifications without a channel go to a default channel that the first schedule creates. It has the English name "Notifications", because the platform has no translations.

#### Icon on Android

The small icon is the drawable `mobile_notification_icon` in `res/drawable` of the app. It has to be a white shape on a transparent background. Without it Android shows the app icon as a white square, and the app logs this once.

The drawable is only looked up by name, so a release build that shrinks resources would remove it. To keep it, list it in `res/raw/keep.xml` with `tools:keep="@drawable/mobile_notification_icon"`.

On the desktop, `isAvailable()` is false, `schedule` fails with `UNAVAILABLE`, `getPending()` is empty, and `cancel` does nothing.

### MobilePush

_MobilePush_ receives push messages from the app's server. It uses Firebase Cloud Messaging on Android and the Apple Push Notification service directly on iOS, so the server talks to both. Neither the token nor a data message needs a permission. A notification shown by the system for a message needs the `MobileNotifications` permission. The app asks for it if it wants such notifications.

```java
MobilePush.register().thenAccept(token -> sendToServer(token.getProvider(), token.getToken()));
MobilePush.addMessageListener(message -> show(message.getData()), Platform::runLater);
```

`register()` returns a `PushToken` with the provider, `fcm` or `apns`, and the token the server sends to. Call it at every start, since the token can change while the app is not running. A new token that arrives later goes to the token listeners. `register()` fails with `UNAVAILABLE` on the desktop and on an Android phone without Google Play services, and with `FAILED` when the system could not register. `unregister()` deletes the token. On iOS the future does not complete while the phone cannot reach APNs, nor in a host whose app delegate does not pass on the registration calls.

Data messages reach the app on Android also in the background. A message that arrives while the image is not running, because the app was killed but not force stopped, is kept and goes to the first message listener at the next start. On iOS a data message is a background push: `content-available` 1 with the `apns-push-type` background. It reaches the app while it runs, in the background only with `remote-notification` in the app's `UIBackgroundModes`, and iOS throttles them.

The system shows a message with a notification while the app is not in front. Such a message reaches the app only when the user taps the notification, as a `PushMessage` with `isTapped()`. While the app is in front, such a message goes to the listeners and nothing is shown. The tapped message that started the app is the launch message. `takeLaunchMessage()` returns it once, like `takeLaunchTap()`.

On Android the tap opens the launch activity and `MobileHost.deliverIntent` passes it on. A link in the notification goes on to the URL open listeners. On iOS the notification center's delegate, shared with `MobileNotifications`, passes the tap on. Firebase opens the launch activity with `FLAG_ACTIVITY_CLEAR_TOP`. The library cannot change that. An app with push therefore needs `android:launchMode="singleTask"` or `singleTop` on its launch activity, as the services example has. Otherwise a tap while the app runs creates the activity again and restarts JavaFX in it. A tapped message has a title and a body only on iOS. On Android Firebase hands over only the data.

#### Data messages

- Android: data messages also reach the app in the background. If a message arrives while the image is not running, it is kept for the first message listener at the next start. This does not work after a force stop.
- iOS: a data message is a background push with `content-available` 1 and the `apns-push-type` background. It only reaches a running app. In the background this also requires `remote-notification` in the `UIBackgroundModes` of the app, and iOS throttles these messages.

#### Messages with a notification

If the app is in front, the message goes to the listeners and nothing is shown. Otherwise the system shows the notification, and the message only reaches the app if the user taps on it. `isTapped()` is true for such a `PushMessage`.

`getAndClearLaunchMessage()` returns the tapped message that opened the app. It returns the message only once, like `getAndClearLaunchTap()`. On Android a tapped message only contains the data, because Firebase does not provide the title and the body. A link in the notification goes to the URL open listeners.

#### Setup for Android

An app with push needs `android:launchMode="singleTask"` or `singleTop` on its launch activity, as in `example-services`. Otherwise a tap while the app is running creates the activity again and restarts JavaFX. The reason is that Firebase opens the launch activity with `FLAG_ACTIVITY_CLEAR_TOP`, which the library can't change.

The app also needs a Firebase project, but not the google-services plugin or the JSON file. Four values from the `google-services.json` of the project go into the image build arguments:

- `mobilesdk_app_id` as `-Dmobile.push.firebase.applicationId`
- `current_key` as `-Dmobile.push.firebase.apiKey`
- `project_id` as `-Dmobile.push.firebase.projectId`
- `project_number` as `-Dmobile.push.firebase.senderId`

Without them `register` fails with `FAILED`. Firebase starts with these values at the first `register`, which also turns on token refresh. Only an app that calls `register` gets `firebase-messaging` and its service.

iOS needs the `aps-environment` entitlement, which is the Push Notifications capability of the app's Xcode project. The build does not write it, and without it `register` fails with `FAILED`. `MobileFxHost` passes the app delegate's remote notification calls to the platform. Its delegate has these three methods only in an image with `MobilePush`, so other apps do not get UIKit's launch warning about a missing `remote-notification` background mode. A host with its own app delegate calls the three `mobile_platform_did_*` functions of `mobile_platform.h` from the delegate methods of the same names.

Topics, iOS notification service extensions, and running Java for a message while the app is not running are not supported yet. On the desktop `isAvailable()` is false and `register` fails with `UNAVAILABLE`.

## Not there

Background execution, in-app purchases, biometrics, and contacts have no module. An app that needs one of them writes a module of its own, with its native sources in its jar, as described in [Writing a module with native code](native-modules.md).

# Services

This page covers what an app can ask of the phone beyond its user interface. There is a base that every app has, and one package per service. None of them uses JavaFX, so a library without a user interface can use them too. `examples/example-services` has a page for each service, and the javadoc of each entry class is the full reference.

| Need | Entry class |
|---|---|
| directories, app state, device, battery, haptics, links, files opened by other apps | `us.hebi.mobile.platform.MobilePlatform` |
| small settings that stay | `us.hebi.mobile.settings.MobileSettings` |
| tokens and other secrets | `us.hebi.mobile.securestorage.MobileSecureStorage` |
| accelerometer, gyroscope, magnetometer, orientation, pressure | `us.hebi.mobile.sensors.MobileSensors` |
| camera preview and video recording | `us.hebi.mobile.camera.MobileCamera` |
| one picture from the system's camera | `us.hebi.mobile.pictures.MobilePictures` |
| location | `us.hebi.mobile.location.MobileLocation` |
| microphone as 16-bit PCM | `us.hebi.mobile.audio.MobileAudio` |
| share sheet, document and photo pickers | `us.hebi.mobile.files.MobileFiles` |
| web pages over the app | `us.hebi.mobile.browser.MobileBrowser` |
| the store's review prompt and the app's store page | `us.hebi.mobile.store.MobileStore` |
| UDP on the local network, http and https for `URL.openConnection` | `us.hebi.mobile.network.MobileNetwork` |
| whether the phone is online, on WiFi or cellular, and whether data costs | `us.hebi.mobile.network.MobileConnectivity` |

All of them are in `mobilefx-platform`, which comes with `mobilefx-host`. Its jar brings the native code, the Android permissions, and the `Info.plist` entries of each service. The app's build compiles and collects them only for the services that the app uses, as described in [What a build declares](#what-a-build-declares). A library without JavaFX depends on `mobilefx-platform` alone:

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-platform</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

## What all of them share

**Threads.** Every listener takes the executor that runs it. Pass `Platform::runLater` for the FX thread, or `Runnable::run` for the platform's thread, which is the system's main thread and not JavaFX's. Futures complete on the platform's thread, so an FX app passes `Platform::runLater` to their async methods:

```java
MobilePlatform.addPowerListener(this::showBattery, Platform::runLater);
MobileLocation.requestPermission().thenAcceptAsync(this::showStatus, Platform::runLater);
```

Listeners that are called at a high rate are the exception, and their javadoc says so. Sensor samples arrive on a thread of `MobileSensors`, and camera frames arrive on the system's camera thread. Neither listener may block.

**Permissions.** A check returns a `PermissionStatus`, which is `GRANTED`, `DENIED` (a request will ask the user), or `BLOCKED`. A blocked permission means that the system no longer asks, and only the app's page in the system settings can change it. `MobilePlatform.openAppSettings()` opens that page. On iOS a denied permission is blocked right away, since iOS asks only once. A request returns a future with the status after the user answered. Ask when the user starts using the feature, not at launch.

**The desktop.** Every call exists on the desktop JVM, so an app runs there unchanged, but most services have nothing behind them. There, `isAvailable()` is false, checks return `DENIED`, and starts return false. The futures complete right away. The pickers of `MobileFiles` complete with an empty list, `MobilePictures.takePicture` and `MobileBrowser.authenticate` with null, and `MobileCamera.takeStill` with an `IllegalStateException`. Settings and secure storage really work on the desktop, backed by files. If an app guards a feature with `isAvailable()`, the desktop needs no special case. The section of each service below says what it does there.

**Cancel.** When the user closes a system screen without a result, its future completes normally. The rule is that a list result comes back empty and a single result comes back null. This applies to the pickers of `MobileFiles`, `MobilePictures.takePicture`, and `MobileBrowser.authenticate`. Failures are exceptions. `MobileCamera.takeStill` shows no screen, so there is nothing to cancel and it can only fail.

**Time.** Sensor samples, locations, and camera frames carry the time of the system's monotonic clock, `MobilePlatform.clockNanos()`, so they can be related to each other. On a phone this clock is not the same as `System.nanoTime()`.

## What a build declares

The build adds a service's Android permissions, its `Info.plist` usage descriptions, its native code, and the Android libraries it needs only when the app uses the service. It decides this from what the image reaches after the analysis. For example, an app that never calls `MobileLocation` asks for no location permission and needs no `NSLocationWhenInUseUsageDescription`. Any call into the entry class counts, so an app that only calls `MobileCamera.isAvailable()` still declares the camera. The microphone is declared only for `MobileCamera.startRecording` and `requestMicrophonePermission`. `INTERNET` is declared for every app. The http and https URL handlers come only with `MobileNetwork.enableUrlProtocols()`.

Every build writes `target/mobile/mobile-metadata-report.json`, which lists each entry of the jars with its condition, whether the condition held, and what the entry added. An iOS build warns when the app's `ios/Info.plist` lacks a usage description that a used service needs, and `target/mobile/ios/Info.plist.sample` has the texts from the jars. There are no build switches for this. A permission or key that the build missed goes into the app's own manifest or `Info.plist`. [Writing a module with native code](native-modules.md#parts-that-only-a-used-module-adds) describes the file behind it.

## MobilePlatform

_MobilePlatform_ is the base, and it covers what the host tells the app.

- **Directories**: `getSupportDirectory()` for files that should stay, `getCacheDirectory()` for files that the system may clear, `getTempDirectory()`, and `getDocumentsDirectory()` for the user's files. On iOS the documents can show in the Files app, and on Android the documents directory is the support directory.
- **App state**: `getAppState()` and `addAppStateListener`, with the states `ACTIVE`, `INACTIVE`, and `BACKGROUND`. A _MobileApplication_ gets the same changes through its `foreground`, `active`, `inactive`, and `background` methods.
- **Device and app**: `getDeviceKind()` (phone or tablet), `getDeviceModel()`, `getOsName()`, `getOsVersion()`, `getAppVersion()`, and `getAppBuild()`.
- **Display**: `getScreenWidth()`, `getScreenHeight()`, `getScreenDensity()`, `getFontScale()`, `isLandscape()`, `getDisplayRotation()`, `isDark()`, `isReducedMotion()`, `isCrossFade()` for iOS's Prefer Cross-Fade Transitions, and `isShowPasswords()` for Android's Show passwords setting, which is always on for iOS. Changes come through `addDisplayListener`. An FX app binds to the properties of `MobileFx` instead.
- **Power**: `getBatteryLevel()`, `getBatteryState()`, and `getThermalState()`, with `addPowerListener`.
- **Control**: `setOrientationLock`, `setKeepScreenOn`, `setAppearance`, and `haptic`. The haptics include tap, selection, success, error, and more, and they follow the system's touch feedback setting.
- **Links and files**: `openUrl` opens a URL in the browser or in the app that the system has for it. `addUrlOpenListener` receives the URLs that open this app, and `addFileOpenListener` receives the files that another app hands over, as copies in the temp directory. The app still declares the schemes and file types itself, in its manifest and `Info.plist`, as described in [The JavaFX host](host.md).
- **Formats**: `is24HourFormat()`, and `getDateTimePattern` for iOS's own date patterns.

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

On iOS a value may outlive an uninstall of the app, and it is never synced to another device. On Android the key is not part of a backup, so a value restored onto another phone cannot be read and is dropped. **On the desktop the values are in a plain file** that anyone who can read the user's files can read, and the first use logs a warning. Without `mobile.app.name` that file is in the working directory, so keep it out of version control.

## MobileSensors

_MobileSensors_ covers the motion sensors: `ACCELEROMETER` and `LINEAR_ACCELERATION` in m/s², `GYROSCOPE` in rad/s, `MAGNETOMETER` in µT, `ORIENTATION` as a quaternion, and `PRESSURE` in kPa. The axes are the phone's, with x to the right, y up along the screen, and z out of the screen.

There are two ways to get samples, and the sensors run in only one of them at a time.

A listener suits a display or a slow consumer. It is called on the module's thread:

```java
MobileSensors.start(Sensor.GYROSCOPE, 50, (nanos, x, y, z, unused) -> latest = new double[]{x, y, z});
...
MobileSensors.stop(Sensor.GYROSCOPE);
```

For a high rate, the app's own thread pulls batches instead. A sample then allocates nothing:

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

Only the pressure sensor needs a permission, which is Motion and Fitness on iOS. It is checked with `checkPermission()` and requested with `requestPermission()`.

Good to know: the system picks the nearest rate that it supports. Android gives at most 200 Hz unless the app's manifest has the `HIGH_SAMPLING_RATE_SENSORS` permission, which `mobilefx-platform` does not add. On iOS the accelerometer, linear acceleration, gyroscope, and orientation come from one update and share the highest rate requested of the four. The pressure comes about once a second, whatever the rate.

On the desktop, `isAvailable(sensor)` is false for every sensor, a start does nothing, and `read` returns 0 right away.

## MobileCamera

_MobileCamera_ gives access to the back camera with a live preview. It records into H.264 mp4 files (1920 by 1080), with sound from the microphone when asked for. For a single picture, use `MobilePictures` instead.

The preview is a platform view below the app's scene, not a JavaFX node. `CameraView` from `mobilefx-host` is the node for it. It is a _NativeView_ that keeps the preview at its place in the layout and shows it through a hole in the scene, so the app's sheets, dialogs, and menus draw over it. Taps go to the nodes above it:

```java
MobileCamera.requestPermission().thenAcceptAsync(status -> {
    if (status == PermissionStatus.GRANTED && MobileCamera.startPreview()) {
        content.getChildren().add(new CameraView());
    }
}, Platform::runLater);
```

The preview shows the whole frame letterboxed, and `setPreviewFill(true)` makes it cover the view edge to edge instead. The platform's preview is a single view for the app's whole life, so only one `CameraView` shows at a time. Close it once the preview is no longer shown, and the next `CameraView` gets a new one. Without JavaFX, the app places the handle of `getPreview()` itself with `setFrame` in scene px and `setShown`, and closes it when done.

`startRecording(file, fps, audio, listener)` records the running camera until `stopRecording()`, which returns once the file is complete. The listener receives every frame that goes into the file, together with its capture time. It is called on the system's camera thread, so it may not block. `addFailureListener` reports when the camera stops delivering, for example because another app took it, the permission was taken away, or the app went to the background.

`takeStill(file)` writes a JPEG of the running camera, upright for the display's rotation at the time of the call. It completes with the file once the file is complete, on the system's camera thread. It fails with an `IllegalStateException` while the preview is not running, and with an `IOException` when the capture failed.

The module brings Android's `CAMERA` permission and iOS's camera usage description. It also brings `RECORD_AUDIO` and the microphone's usage description when the app records or asks for the microphone. The app sets their wording in its `Info.plist`. The microphone has its own `checkMicrophonePermission()` and `requestMicrophonePermission()`.

On the desktop, `isAvailable()` is false, the permission is `DENIED`, `startPreview()` returns false, `startRecording` throws an `IllegalStateException`, and `takeStill` fails with one.

## MobilePictures

_MobilePictures_ shows the system's own camera screen for one picture and stores the picture as a JPEG in a directory of the app:

```java
MobilePictures.requestPermission().thenCompose(status -> MobilePictures.takePicture(directory)).thenAcceptAsync(file -> {
    if (file != null) {
        show(file);
    }
}, Platform::runLater);
```

The future completes with null when the user took no picture. On iOS the app's `Info.plist` needs an `NSCameraUsageDescription`. `requestPermission()` asks for the camera only where that is needed. This is always the case on iOS, and on Android only when the app's manifest has the camera permission, for example because the app also uses `MobileCamera`. Without that permission in the manifest, Android needs no permission and the request answers GRANTED. On the desktop, `isAvailable()` is false and the future completes with null right away.

## MobileLocation

_MobileLocation_ reports the location while the app is in use, at about one fix per second and with the best accuracy that the phone has. On Android the fixes come from the system's `LocationManager`, so Play services are not needed.

```java
MobileLocation.requestPermission().thenAcceptAsync(status -> {
    MobileLocation.addListener(fix -> show(fix.getLatitude(), fix.getLongitude(), fix.getHorizontalAccuracy()), Platform::runLater);
    if (!MobileLocation.start()) {
        say("no location: enabled " + MobileLocation.isEnabled() + ", permission " + MobileLocation.checkPermission());
    }
}, Platform::runLater);
```

`start()` returns false when the location is switched off in the system settings (`isEnabled()`) or not permitted. After either of them changes, the app has to start again. A fix has latitude, longitude, altitude, accuracy, speed, and course, with NaN for whatever the system does not know.

Good to know: on Android the user may allow only the approximate location. That counts as granted, but it gives far fewer and coarser fixes. `getAltitude()` is above mean sea level on both platforms, and it is NaN on Android before 14 or when a fix has no altitude. `getEllipsoidalAltitude()` is above the WGS84 ellipsoid, which differs from mean sea level by up to about 100 m. There is no location in the background.

On the desktop, `isAvailable()` and `isEnabled()` are false, the permission is `DENIED`, and `start()` returns false.

## MobileAudio

The microphone as 16-bit PCM, mono or stereo, at the rate the system gives. The system's audio thread writes into a native ring, and the app's own thread drains it into a buffer it owns, as with the batches of `MobileSensors`:

```java
MobileAudio.requestPermission().thenAccept(status -> {
    AudioFormat format = MobileAudio.start(new AudioFormat(48_000, 1));
    if (format == null) {
        return;   // no microphone, no permission or another app has it
    }
    Thread.ofPlatform().start(() -> {
        var samples = ShortBuffer.allocate(4800);
        while (running && MobileAudio.getFormat() != null) {   // null once the system ended it
            samples.clear();
            int frames = MobileAudio.read(samples, 100_000_000L);   // waits up to 100 ms
            consume(samples.flip(), MobileAudio.getReadNanos());
        }
        MobileAudio.stop();
    });
});
```

`start` never asks for the permission, it returns null without it. The reading loop runs on a thread of its own, since the future may complete on the FX thread or the system's main thread.

`start` returns the format the system gave, whose rate may differ from the one asked. *Processing* picks what the system does to the sound first: `RAW` by default, for measuring, or `VOICE` with echo cancellation and noise suppression for a call. `getReadNanos()` is the capture time of the first frame of the last read on `MobilePlatform.clockNanos()`, and `getDroppedFrames()` counts the frames the ring had no room for because reads came too seldom.

When the system ends the capture, as with a headset plugged in or out or another audio route, the next read starts it again in the same format. A listener from `addListener` hears when the rate changed, or null when it could not start again. An interruption such as a call on iOS usually ends the capture, since the call still holds the microphone at that read, and the app starts it again later.

It brings Android's `RECORD_AUDIO` permission and the microphone's usage description of iOS. On iOS the app's audio session has the microphone's category, mode and rate only while a capture runs, and the stop lets other apps' audio resume.

Good to know: capture is for the foreground only. Android gives silence in the background and while the user's microphone switch is off, without an error.

On the desktop a `TargetDataLine` of `javax.sound` captures, `RAW` and `VOICE` are the same there, the permission is `GRANTED` and no frames are counted as dropped.

## MobileFiles

_MobileFiles_ opens the system's share sheet and its document and photo pickers. None of them needs a permission, not even for the photo library.

```java
MobileFiles.shareFiles(List.of(report), "This week's report");
MobileFiles.shareText("https://example.com/item/42", "A link");

MobileFiles.pickFiles(directory, List.of("pdf", "csv")).thenAcceptAsync(copies -> copies.forEach(this::open), Platform::runLater);
MobileFiles.pickPhotos(directory, 10).thenAcceptAsync(photos -> photos.forEach(this::show), Platform::runLater);
```

`pickFiles` and `pickPhotos` copy what the user picks into a directory of the app and complete with the copies, or with an empty list on a cancel. The app never works on the original, so there is no access to keep or give back. A share returns right away and does not tell whether the user sent the files anywhere.

Good to know: on Android only files in the app's own directories can be shared, and the directories of `MobilePlatform` are such directories. An empty list of extensions accepts any file.

`pickPhotos` shows PHPicker on iOS. On Android it shows the system's photo picker from Android 13 on, and on Android 11 and 12 with the system update that brings it. Elsewhere it falls back to the document picker for images. That picker may hand over more files than the count, and only the first ones are copied. The photo picker's own limit, `MediaStore.getPickImagesMaxLimit()`, caps the count. The module compiles against an app's `compileSdk` of 33 or later.

iOS hands over a HEIC photo as JPEG. Android keeps the camera's format, which may be HEIF, and JavaFX cannot read HEIF.

On the desktop, `isAvailable()` is false, a share does nothing, and both pickers complete empty right away. A desktop build of the app uses JavaFX's `FileChooser` there.

## MobileBrowser

_MobileBrowser_ is the in-app browser, which is Safari's view controller on iOS and a Chrome Custom Tab on Android. It shows a web page over the app, with the system's Done or close button to return, and it needs no permission. The app cannot read or change the page. To hand a URL to another app instead, use `MobilePlatform.openUrl`.

```java
MobileBrowser.setOnClosed(this::refresh, Platform::runLater);
MobileBrowser.open(URI.create("https://example.com/help"), MobileBrowser.Options.DEFAULT.withToolbarColor(0xFFE96E38));
```

Only http and https URIs open. The options set the toolbar's color and whether the bars collapse while scrolling. On Android they also set whether the page's title and a share button show. On iOS they also set the buttons' color, the label of the dismiss button, and whether the page starts in reader mode.

Good to know: on Android without a browser that offers Custom Tabs, the default browser opens the page and `isAvailable()` is false. `close()` dismisses the browser on both systems. On Android it does that by bringing the app's activity back over the Custom Tab, which does nothing for the default browser.

For a sign-in, `authenticate(uri, callbackScheme)` shows the page on the system's own sheet, which is ASWebAuthenticationSession on iOS and Chrome's Auth Tab on Android. It completes with the address that the page redirects to on the app's scheme, or with null when the user closed the sheet. Only one sign-in shows at a time. On Android with a browser that has no Auth Tab, a plain Custom Tab shows the page. For that case the app names its scheme, in lower case, as `-Dmobile.browser.callbackScheme` in the image build arguments, so that the redirect comes back to the app. Without it, the build leaves the intent filter out. On the desktop, `authenticate` completes with null right away.

On the desktop, `isAvailable()` is false and `open` does nothing. A desktop build of the app uses `MobilePlatform.openUrl` there.

## MobileStore

The system's review prompt, SKStoreReviewController on iOS and Play In-App Review on Android, and the app's page in the store:

```java
MobileStore.requestReview().whenCompleteAsync((done, error) -> continueWork(), Platform::runLater);
```

The system decides whether the prompt shows, iOS at most three times a year and Play by its own quota, and neither tells the app whether it did or the user wrote a review, so the future completes the same either way. It fails with a `MobileServiceException` of reason `UNAVAILABLE` at once on the desktop, and of reason `FAILED` when the app has nothing in front to show it over or Play's review service fails. On the desktop `isAvailable()` is false. On Android `isAvailable()` is true with the Play Store installed, and only an app that calls `requestReview` gets Play's review library.

On Android the prompt shows only in a build installed from Play, through a testing track or internal app sharing, so a debug or sideloaded build completes normally and shows nothing. On iOS a build run from Xcode shows it on every call and a TestFlight build never. Both stores ask apps to call it at a natural pause, such as after a finished task, and not from a button, since the prompt may not show.

`openStoreListing()` opens the Play Store's page of the app on Android, its web page when the phone has no Play Store, and the App Store's review page on iOS. iOS needs the app's App Store id, the number in its App Store URL, as `-Dmobile.app.appStoreId` in the image build arguments, and throws an `IllegalStateException` without it. On the desktop it opens the App Store's page in the browser when the id is set. A page that does not open is logged.

## MobileNetwork

_MobileNetwork_ covers what UDP on the local network needs from the system, as well as the http and https URL handlers.

- `setMulticastEnabled(true)` lets multicast and broadcast packets through Android's WiFi filter, because some phones drop them otherwise. It costs battery while it is on.
- `setReceiveBufferSize(socket, bytes)` sets a UDP socket's receive buffer, which the JDK caps at 64 KB on iOS.
- `enableUrlProtocols()` puts the `http` and `https` URL handlers into the image. A native image needs this before `URL.openConnection`, `openStream`, or JavaFX's `new Image(url)` can open an http or https address. It adds the TLS code, which is about 8 MB. `java.net.http.HttpClient` works without it, and on the desktop the call does nothing.

An app that calls `setMulticastEnabled` or `setReceiveBufferSize` gets Android's `CHANGE_WIFI_MULTICAST_STATE` permission and iOS's local network usage description. Every app has `INTERNET`. An app that talks to the local network only through the JDK's sockets adds `NSLocalNetworkUsageDescription` to its own `Info.plist`. On the desktop, `setMulticastEnabled` does nothing, and `setReceiveBufferSize` goes through the JDK.

## MobileConnectivity

The state of the phone's default network: whether it is connected, metered or constrained, and which kinds of interface it uses. It comes from NWPathMonitor on iOS and from the default network callback of Android's `ConnectivityManager`.

```java
MobileConnectivity.addListener(state -> showOffline(!state.isConnected()), Platform::runLater);
if (MobileConnectivity.getState().isMetered()) {
    say("large downloads wait for WiFi");
}
```

Connected means that the system has a usable path to the internet, on Android a network that the system validated. It does not mean that a given server answers, so a request can still fail and the app handles that as before. Metered is cellular or a hotspot, and constrained is the user's wish to save data: Low Data Mode on iOS, Data Saver on a metered network on Android, and from Android 15 also a bandwidth constrained network. WiFi says nothing about iOS's local network permission. The transports are `WIFI`, `CELLULAR`, `ETHERNET`, `VPN` and `OTHER`, those of the default network also while it is not connected, so a WiFi without internet reads as not connected on `WIFI`.

The system watches the network from the first listener until the last one is removed. A listener is told the current state once after it was added, then each state that differs from the one before, on the system's thread unless its executor moves it: a queue of its own on iOS, the main thread on Android. `getState()` returns the listeners' latest state once the system reported to them, and otherwise asks the system. On iOS that waits for the first path of a monitor of its own, at most a second.

Good to know: iOS has no VPN type and reports a VPN as `OTHER`, as it does other interfaces. Android's `ACCESS_NETWORK_STATE` is a normal permission, which the build declares and nobody is asked for. The state is the foreground's: while Android blocks the app's traffic in the background, listeners still get the network as connected.

On the desktop `isAvailable()` is false, the state is connected with `OTHER` when any interface other than loopback is up, never metered or constrained, and listeners are never called.

## Not there

Bluetooth, notifications, background execution, in-app purchases, biometrics, contacts, and the connectivity status have no module. An app that needs one of them writes a module of its own, with its natives as sources in its jar, as described in [Writing a module with native code](native-modules.md).

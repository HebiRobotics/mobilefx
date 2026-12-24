# Services

The services give an app access to the features of the phone, such as sensors, files, or notifications. _MobilePlatform_ is the base of every app, and each service has a separate package. None of them uses JavaFX, so a library without a user interface can use them as well. `examples/example-services` has a page for each service, and the Javadoc of the entry classes is the full reference.

| Need | Entry class |
|---|---|
| directories, app state, device, battery, haptics, links, files opened by other apps | `us.hebi.mobile.platform.MobilePlatform` |
| small settings that stay | `us.hebi.mobile.settings.MobileSettings` |
| tokens and other secrets | `us.hebi.mobile.securestorage.MobileSecureStorage` |
| accelerometer, gyroscope, magnetometer, orientation, pressure | `us.hebi.mobile.sensors.MobileSensors` |
| camera preview and video recording | `us.hebi.mobile.camera.MobileCamera` |
| a single picture from the camera screen of the system | `us.hebi.mobile.pictures.MobilePictures` |
| location | `us.hebi.mobile.location.MobileLocation` |
| microphone as 16-bit PCM, recordings as WAV or AAC | `us.hebi.mobile.incubator.audio.MobileAudio` |
| short sound effects with overlapping voices | `us.hebi.mobile.incubator.audio.SoundClip` |
| share sheet, document picker, and photo picker | `us.hebi.mobile.files.MobileFiles` |
| web pages on top of the app, sign-in | `us.hebi.mobile.browser.MobileBrowser` |
| review prompt and store page of the app | `us.hebi.mobile.incubator.store.MobileStore` |
| UDP on the local network, http and https for `URL.openConnection` | `us.hebi.mobile.network.MobileNetwork` |
| whether the phone is online, on WiFi or cellular, and whether data costs money | `us.hebi.mobile.network.MobileConnectivity` |
| Bluetooth LE devices nearby and connections to them | `us.hebi.mobile.incubator.bluetooth.MobileBluetooth` |
| notifications at a given time, also while the app is not running | `us.hebi.mobile.incubator.notifications.MobileNotifications` |
| push messages from a server | `us.hebi.mobile.incubator.notifications.MobilePush` |

The services in `us.hebi.mobile.incubator` are part of `mobilefx-incubator` (see [Incubator](#incubator)). All other services are part of `mobilefx-platform`, which comes with `mobilefx-host`. A library without JavaFX only needs `mobilefx-platform`:

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-platform</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

Both jars contain the native code, the Android permissions, and the `Info.plist` entries of their services. The build of an app only includes the parts of the services that the app uses (see [What a build declares](#what-a-build-declares)).

## What all of them share

### Threads

Every listener is added together with an executor that runs it. Pass `Platform::runLater` for the FX thread, or `Runnable::run` for the platform thread. The platform thread is the main thread of the system, which is not the FX thread.

Futures typically complete on the main thread of the system. Camera stills, Bluetooth, notifications, and push can complete on another thread, as described in their Javadoc. A future that has nothing to wait for completes on the calling thread. An FX app therefore passes `Platform::runLater` to the async methods of the future:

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

A few listeners get called at a high rate and do not take an executor. Sensor samples arrive on a thread of `MobileSensors`, and camera frames arrive on the camera thread of the system. These listeners must not block.

### Permissions

A check returns a `PermissionStatus`:

- `GRANTED`: the app has the permission.
- `DENIED`: the app does not have the permission yet. A request asks the user.
- `BLOCKED`: the system no longer asks the user. The permission can only be changed on the page of the app in the system settings. `MobilePlatform.openAppSettings()` opens this page.

iOS asks only once, so a denied permission is blocked right away. A request returns a future that completes with the status after the user has answered. Ask when the user starts using the feature, not when the app launches.

### Desktop

Every call also exists on the desktop JVM, so an app runs there without changes. Settings and secure storage really work and store their values in files. However, most of the other services have no implementation on the desktop:

- `isAvailable()` returns false, permission checks return `DENIED`, and start methods return false.
- Futures complete right away. The pickers of `MobileFiles` return an empty list, and `MobilePictures.takePicture` and `MobileBrowser.authenticate` return null. `MobileCamera.takePicture` fails with an `IllegalStateException`.

An app that checks `isAvailable()` before it offers a feature needs no special case for the desktop. The sections below describe what each service does there.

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

The build only adds a service if the app uses it. This includes the Android permissions, the usage descriptions in the `Info.plist`, the native code, and the Android libraries that the service needs. For example, an app that never calls `MobileLocation` does not declare a location permission and needs no `NSLocationWhenInUseUsageDescription`.

Whether a service is used comes from the code that the native image analysis finds reachable. In most cases any call into the entry class counts, so an app that only calls `MobileCamera.isAvailable()` still declares the camera. Some parts depend on single methods:

- The microphone is declared for `MobileAudio`. `MobileCamera` only adds it if the app calls `startRecording` or `requestMicrophonePermission`.
- `MobileNetwork` adds the declarations for the local network with `setMulticastEnabled` and `setReceiveBufferSize`, and the http and https URL handlers with `enableUrlProtocols`.

`INTERNET` is declared for every app.

Every build writes the report `target/mobile/mobile-metadata-report.json`. It lists each entry of the jars with the condition, whether the condition was met, and what the entry added. An iOS build also prints a warning if `ios/Info.plist` lacks a usage description that a service needs. `target/mobile/ios/Info.plist.sample` contains the default texts.

There are no build switches for this. If the build misses a permission or key, add it to the manifest or `Info.plist` of the app. The metadata file behind this is described in [Writing a module with native code](native-modules.md#parts-that-only-a-used-module-adds).

## MobilePlatform

_MobilePlatform_ is the base of every app. It provides information about the app and the phone, and a few settings that apply to the whole app.

- **Directories**: `getSupportDirectory()` is for files that should stay, `getCacheDirectory()` is for files that the system may delete, `getTempDirectory()` is for temporary files, and `getDocumentsDirectory()` is for files of the user. On iOS the documents can be shown in the Files app. On Android the documents directory is the same as the support directory.
- **App state**: `getAppState()` and `addAppStateListener` report `ACTIVE`, `INACTIVE`, or `BACKGROUND`.
- **Device and app**: `getDeviceKind()` (phone or tablet), `getDeviceModel()`, `getOsName()`, `getOsVersion()`, `getAppVersion()`, and `getAppBuild()`.
- **Display**: `getScreenWidth()`, `getScreenHeight()`, `getScreenDensity()`, `getFontScale()`, `isLandscape()`, `getDisplayRotation()`, `isSystemDark()`, and `isReducedMotion()`. `isCrossFade()` is the "Prefer Cross-Fade Transitions" setting of iOS. `isShowPasswords()` is the "Show passwords" setting of Android and always true on iOS. `addDisplayListener` reports changes. FX apps bind to the properties of `MobileFx` instead.
- **Power**: `getBatteryLevel()`, `getBatteryState()`, and `getThermalState()`. `addPowerListener` reports changes.
- **Control**: `setOrientationLock`, `setKeepScreenOn`, `setAppearance`, and `playHaptic`. There are haptics for a tap, a selection, success, an error, and more. On Android they follow the touch feedback setting of the system.
- **Links and files**: `openUrl` opens a URL in the browser or in the app that is registered for it. `addUrlOpenListener` receives the URLs that open this app. `addFileOpenListener` receives files from other apps as copies in the temp directory, and files that were shared together arrive in a single call. The app has to declare the schemes and file types in its manifest and `Info.plist`, as described in [The JavaFX host](host.md#files-and-links).
- **Formats**: `is24HourFormat()`, and `getDateTimePattern` for the date and time patterns of iOS.

A _MobileApplication_ gets the app state through its methods `onForeground`, `onActive`, `onInactive`, and `onBackground`. They are only called after the app has been active once. An app that goes to the background before that does not get an `onBackground` call.

On a phone the build property `mobile.app.languages` sets the default locale, also in an app without JavaFX. The default locale is the first language of the phone that the app declares there. If none of them match, it is the first declared language, and an app that declares no languages is in English. The format locale is always the one of the phone, as [The JavaFX host](host.md#time-zone-and-languages) describes.

On the desktop, the support directory is a folder with the name `mobile.app.name` in the folder of the system for app data. Without that property it is the working directory. The documents directory is the home directory of the user. The device getters, `getOsName()`, and `getOsVersion()` are empty, the screen is 0 by 0, and the battery level is NaN. The control calls do nothing, and `openUrl` opens the browser of the desktop.

## MobileSettings and MobileSecureStorage

### Settings

`MobileSettings` stores small typed values that are still there after a restart. It uses NSUserDefaults on iOS, SharedPreferences on Android, and a properties file in the support directory on the desktop:

```java
MobileSettings.putString("name", "services");
MobileSettings.putBoolean("dark", true);
String name = MobileSettings.getString("name", "<none>");
```

A new value is visible to the next get right away. The system writes it to disk a bit later, and `flush()` writes it before returning.

If a key contains a value of another type, the get returns the default. Ints and longs count as the same type. Android has no type for doubles, so they are stored as decimal text there.

### Secure storage

`MobileSecureStorage` stores tokens and other small secrets. It uses the Keychain on iOS. On Android each value is encrypted with a key of the Android Keystore:

```java
MobileSecureStorage.putString("token", token);
String token = MobileSecureStorage.getString("token");   // null if there is no token
```

On iOS a value may still be there after the app was uninstalled, and it never gets synced to another device. On Android the key is not part of a backup. Values that are restored on another phone can't be decrypted, so they are dropped.

**On the desktop the values are in a plain file** that anyone with access to the files of the user can read. The first use logs a warning. Without `mobile.app.name` the file is in the working directory, so keep it out of version control.

## MobileSensors

_MobileSensors_ provides the samples of the following sensors:

| Sensor | Values |
|---|---|
| `ACCELEROMETER` | acceleration with gravity in m/s² |
| `LINEAR_ACCELERATION` | acceleration without gravity in m/s² |
| `GYROSCOPE` | rotation rate in rad/s |
| `MAGNETOMETER` | magnetic field in µT |
| `ORIENTATION` | rotation of the phone as a quaternion |
| `PRESSURE` | air pressure in kPa |

The x-axis points to the right of the phone, y points up along the screen, and z points out of the screen.

### Reading samples

There are two ways to get samples, and only one of them can be used at a time. The simplest way is a listener, which works well for a display or for low rates. The listener gets called on a thread of `MobileSensors`:

```java
MobileSensors.start(Sensor.GYROSCOPE, 50, (nanos, x, y, z, unused) -> latest = new double[]{x, y, z});
...
MobileSensors.stop(Sensor.GYROSCOPE);
```

For high rates, a thread of the app can read the samples in batches. This does not allocate anything per sample:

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

### Rates

The system picks the supported rate that is closest to the requested one:

- Android 12 and later: at most 200 Hz, unless the manifest of the app has the `HIGH_SAMPLING_RATE_SENSORS` permission. `mobilefx-platform` does not add this permission.
- iOS: the accelerometer, linear acceleration, gyroscope, and orientation come from a single update, so all of them use the highest rate that was requested for any of the four. Pressure arrives about once a second at any rate.

### Permission

Only the pressure sensor needs a permission, which is Motion and Fitness on iOS. `checkPermission()` and `requestPermission()` refer to this permission.

On the desktop, `isAvailable(sensor)` is false for every sensor, starting a sensor does nothing, and `read` returns 0 right away.

## MobileCamera

_MobileCamera_ shows a live preview of the back camera, records videos, and takes still pictures. Videos are H.264 mp4 files with 1920 by 1080 pixels and optional sound from the microphone. An app that only needs a single picture can use `MobilePictures` instead.

### Preview

The preview is a native view below the scene of the app, and `CameraView` in `mobilefx-host` is the JavaFX node for it. A `CameraView` is a _NativeView_, so it keeps the native view at the position of the node and shows it through a hole in the scene. Sheets, dialogs, and menus are drawn on top of the preview, and touches go to the JavaFX nodes above it:

```java
MobileCamera.requestPermission().thenAcceptAsync(status -> {
    if (status.isGranted() && MobileCamera.startPreview()) {
        content.getChildren().add(new CameraView());
    }
}, Platform::runLater);
```

By default the preview shows the whole frame, with empty bars where the shape of the view differs. `setPreviewFill(true)` fills the view instead and cuts off the edges of the frame.

There is only one preview view, so only one `CameraView` can be shown at a time. Close the `CameraView` when the preview is no longer needed. The next `CameraView` then gets a new preview view.

Apps without JavaFX use the handle from `getPreview()`. They position it with `setFrame` (in scene px), show it with `setShown`, and close it when done. On iOS 15 the preview stays upside down if the phone turns from one landscape side directly to the other.

### Recording

`startRecording(file, fps, audio, listener)` records the running camera. `stopRecording()` ends the recording and returns once the file is complete. The listener receives the capture time of every frame in the file. It gets called on the camera thread of the system, so it must not block.

`addFailureListener` reports when a recording could not start or when the camera stops delivering frames. For example, another app may have taken the camera, the permission may have been revoked, or the app went to the background.

### Still pictures

`takePicture(file)` writes a JPEG from the running camera. The pixels are rotated to be upright for the display rotation at the time of the call, so the file has no EXIF rotation. Other metadata such as the capture time, the camera settings, and the location is kept.

The future completes on the camera thread of the system once the file is written. It fails with an `IllegalStateException` if the preview is not running, and with a `MobileServiceException` of reason `FAILED` if the capture failed.

### Permissions

The build adds the `CAMERA` permission on Android and the camera usage description on iOS. If the app records or asks for the microphone, it also adds `RECORD_AUDIO` and the usage description of the microphone. The texts that the user sees can be changed in the `Info.plist` of the app. The microphone has separate methods, `checkMicrophonePermission()` and `requestMicrophonePermission()`.

On the desktop, `isAvailable()` is false, the permission is `DENIED`, and `startPreview()` returns false. `startRecording` reports `INTERNAL` to the failure listeners, and `takePicture` fails with an `IllegalStateException`.

## MobilePictures

_MobilePictures_ opens the camera screen of the system for a single picture. The picture is stored as a JPEG in a directory of the app:

```java
MobilePictures.requestPermission().thenCompose(status -> MobilePictures.takePicture(directory)).thenAcceptAsync(file -> {
    if (file != null) {
        show(file);
    }
}, Platform::runLater);
```

The future completes with null if the user did not take a picture.

On iOS the `Info.plist` needs an `NSCameraUsageDescription`, and `requestPermission()` asks for the camera permission. Android only needs the permission if the manifest of the app declares it, for example because the app also uses `MobileCamera`. Otherwise the request returns `GRANTED` without asking.

On the desktop, `isAvailable()` is false and the future completes with null right away.

## MobileLocation

_MobileLocation_ reports the location while the app is in use. It provides about one fix per second with the best accuracy of the phone. On Android the fixes come from the `LocationManager` of the system, so Play services are not needed:

```java
MobileLocation.requestPermission().thenAcceptAsync(status -> {
    MobileLocation.addLocationListener(fix -> show(fix.getLatitude(), fix.getLongitude(), fix.getHorizontalAccuracy()), Platform::runLater);
    if (!MobileLocation.start()) {
        say("no location: enabled " + MobileLocation.isEnabled() + ", permission " + MobileLocation.checkPermission());
    }
}, Platform::runLater);
```

`start()` returns false if the location is turned off in the system settings (`isEnabled()`) or if the permission is missing. The app has to call `start()` again after either of them changes. Fixes in the background are not supported.

A fix has the latitude, longitude, altitude, accuracy, speed, and course. Values that the system does not know are NaN. There are two altitudes:

- `getAltitude()` is the height above mean sea level. It is NaN if a fix has no altitude, and always on Android 13 and older.
- `getEllipsoidalAltitude()` is the height above the WGS84 ellipsoid, which differs from mean sea level by up to about 100 m.

On Android the user may allow only the approximate location. This counts as granted, but the fixes are much less frequent and less accurate.

On the desktop, `isAvailable()` and `isEnabled()` are false, the permission is `DENIED`, and `start()` returns false.

## MobileFiles

_MobileFiles_ opens the share sheet, the document picker, and the photo picker of the system. None of them needs a permission, not even for the photo library:

```java
MobileFiles.shareFiles(List.of(report), "This week's report");
MobileFiles.shareText("https://example.com/item/42", "A link");

MobileFiles.pickFiles(directory, List.of("pdf", "csv")).thenAcceptAsync(copies -> copies.forEach(this::open), Platform::runLater);
MobileFiles.pickPhotos(directory, 10).thenAcceptAsync(photos -> photos.forEach(this::show), Platform::runLater);
```

### Sharing

A share returns right away, and the app does not find out whether the user sent the files. On Android only files in the directories of the app can be shared, which includes all directories of `MobilePlatform`.

### Picking files and photos

`pickFiles` and `pickPhotos` copy the selected files into a directory of the app. The future completes with the copies, or with an empty list if the user canceled. The app never gets access to the original files. An empty list of extensions accepts any file.

The photo picker depends on the system:

- iOS: PHPicker. HEIC photos are converted to JPEG.
- Android 13 and later: the photo picker of the system. The number of photos is limited to `MediaStore.getPickImagesMaxLimit()`.
- Android 11 and 12: the same photo picker if the phone has the system update that adds it.
- Other Android versions: the document picker for images. The user may select more files than requested, and only the first ones are copied.

On Android the photos keep the format of the camera, which may be HEIF. JavaFX can't read HEIF. The `compileSdk` of the app has to be 33 or later.

On the desktop, `isAvailable()` is false, a share does nothing, and both pickers return an empty list right away. A desktop app can use the JavaFX `FileChooser` instead.

## MobileBrowser

_MobileBrowser_ shows a web page on top of the app, with a button of the system to return. It uses SFSafariViewController on iOS and a Chrome Custom Tab on Android. It needs no permission, and the app can't read or change the page:

```java
MobileBrowser.setOnClosed(this::refresh, Platform::runLater);
MobileBrowser.open("https://example.com/help", MobileBrowser.Options.DEFAULT.withToolbarColor(0xFFE96E38));
```

Only http and https URLs are supported. `MobilePlatform.openUrl` opens a URL in another app instead.

### Options

- Both platforms: the color of the toolbar, and whether the bars collapse while scrolling
- Android: whether to show the title of the page and a share button
- iOS: the color of the buttons, the label of the dismiss button, and whether the page starts in reader mode

iOS 27 ignores the colors of the toolbar and the buttons.

`close()` dismisses the browser. If no browser on an Android phone supports Custom Tabs, `isAvailable()` is false and the page opens in the default browser. `close()` can't close a page in the default browser.

### Sign-in

`authenticate(url, callbackScheme)` shows a sign-in page in a sheet of the system, which is ASWebAuthenticationSession on iOS and the Auth Tab of Chrome on Android. The future completes with the URL that the page redirects to with the scheme of the app, or with null if the user closed the sheet. Only one sign-in can be shown at a time.

On Android some browsers have no Auth Tab, so a regular Custom Tab shows the page instead. This only works if the app sets its scheme in lower case with `-Dmobile.browser.callbackScheme` in the image build arguments. The build then adds an intent filter that brings the redirect back to the app. Without the scheme, the sign-in fails in these browsers.

On the desktop, `isAvailable()` is false, `open` does nothing, and `authenticate` completes with null right away. A desktop app can use `MobilePlatform.openUrl` instead.

## MobileNetwork

_MobileNetwork_ has the system settings that UDP on the local network needs, and turns on the http and https URL handlers.

- `setMulticastEnabled(true)` lets multicast and broadcast packets through the WiFi filter of Android. Some phones drop these packets otherwise. The setting costs battery while it is on.
- `setReceiveBufferSize(socket, bytes)` sets the size of the receive buffer of a UDP socket. On iOS the JDK limits it to 64 KB, which is only about 40 full packets and can cause bursts like video key frames to be dropped. This method can set larger sizes.
- `enableUrlProtocols()` adds the `http` and `https` URL handlers to a native image. This is needed for `URL.openConnection`, `openStream`, and the JavaFX `new Image(url)` to open http or https addresses. It adds the TLS code to the image, which is about 8 MB. `java.net.http.HttpClient` works without it.

Apps that call `setMulticastEnabled` or `setReceiveBufferSize` get the `CHANGE_WIFI_MULTICAST_STATE` permission on Android and the usage description for the local network on iOS. An app that only uses sockets of the JDK on the local network has to add `NSLocalNetworkUsageDescription` to its `Info.plist`.

On the desktop, `setMulticastEnabled` and `enableUrlProtocols` do nothing, and `setReceiveBufferSize` sets the size through the JDK.

## MobileConnectivity

_MobileConnectivity_ reports the state of the default network of the phone. This includes whether the app may use the network, whether it is metered or constrained, and which kinds of interface it uses. The state comes from NWPathMonitor on iOS and from the `ConnectivityManager` on Android:

```java
MobileConnectivity.addStateListener(state -> showOffline(state.getStatus() != Status.CONNECTED), Platform::runLater);
if (MobileConnectivity.getState().isMetered()) {
    say("large downloads wait for WiFi");
}
```

### Network state

`getStatus()` returns one of the following:

- `CONNECTED`: there is a default network that the app may use. This does not mean that the internet is reachable. For example, a captive portal or the access point of a robot without internet counts as connected, and requests can still fail.
- `BLOCKED`: there is a default network, but the system does not let the app use it.
  - iOS: the user turned off cellular data or WiFi for the app in Settings.
  - Android 10 and later: an always-on VPN in lockdown is down, data is restricted for the app, or Data Saver or battery restrictions apply while the app is in the background. Android 9 never reports this status.
- `DISCONNECTED`: anything else.

`isMetered()` is true for cellular and hotspots. `isConstrained()` is true if the user wants to save data. This is Low Data Mode on iOS, and Data Saver on a metered network on Android. Android 15 and later also report it for bandwidth constrained networks.

`getTransports()` contains `WIFI`, `CELLULAR`, `ETHERNET`, `VPN`, or `OTHER`, also while the network is blocked. iOS has no type for a VPN and reports it as `OTHER`. On iOS, WiFi does not mean that the app has the permission for the local network.

### Listeners

The system watches the network as long as there is at least one listener. A new listener gets the current state once, and then every change. With `Runnable::run` as the executor, listeners run on a private queue on iOS and on the main thread on Android.

`getState()` returns the last state that was reported to the listeners. Without a listener it asks the system, which can take up to a second on iOS. On Android a blocked network then has no transports and is neither metered nor constrained.

The build adds the `ACCESS_NETWORK_STATE` permission on Android. The user does not get asked for it.

On the desktop, `isAvailable()` is false and listeners are never called. The state is connected with the transport `OTHER` if any interface other than loopback is up, and it is never metered or constrained.

## Incubator

The following services are part of `mobilefx-incubator`, and their API may change in any release. An app adds the dependency next to `mobilefx-host`:

```xml
<dependency>
    <groupId>us.hebi.mobile</groupId>
    <artifactId>mobilefx-incubator</artifactId>
    <version>${mobile.version}</version>
</dependency>
```

### MobileStore

_MobileStore_ shows the review prompt of the system and opens the page of the app in the store. The prompt is SKStoreReviewController on iOS and Play In-App Review on Android:

```java
MobileStore.requestReview().whenCompleteAsync((done, error) -> continueWork(), Platform::runLater);
```

#### Review prompt

The system decides whether to show the prompt. iOS shows it at most three times a year, and Play has a separate quota. The app does not find out whether the prompt was shown or whether the user wrote a review, so the future completes the same way in all cases. Both stores recommend asking at a natural pause, such as after a finished task. A button is a bad place, because the prompt may not show.

The prompt also depends on how the app was installed:

- Android: the prompt only shows in a build that was installed from Play, for example through a testing track or internal app sharing. In other builds the future completes normally and nothing is shown.
- iOS: a build that was started from Xcode shows the prompt on every call. A TestFlight build never shows it.

The future fails with reason `FAILED` if the app has no activity (Android) or scene (iOS) in front, or if the review service of Play fails. On Android `isAvailable()` tells whether the Play Store is installed. The review library of Play is only added to apps that call `requestReview`.

#### Store page

`openStoreListing()` opens the Play Store page of the app on Android, or the web page if the phone has no Play Store. On iOS it opens the review page in the App Store. The method only logs if the page could not be opened.

iOS needs the App Store id of the app, which is the number in the App Store URL. It is set with `-Dmobile.app.appStoreId` in the image build arguments. Without it the call throws an `IllegalStateException` on iOS.

On the desktop, `isAvailable()` is false and `requestReview` fails with reason `UNAVAILABLE` right away. `openStoreListing()` opens the App Store page in the browser if the id is set.

### MobileAudio

_MobileAudio_ captures the microphone as 16-bit PCM in mono or stereo. The audio thread of the system writes into a native ring buffer, and a thread of the app reads the samples in batches, like in `MobileSensors`:

```java
MobileAudio.requestPermission().thenAccept(status -> {
    AudioFormat format = MobileAudio.start(new AudioFormat(48_000, 1));
    if (format == null) {
        return;   // no microphone, no permission, or another app uses it
    }
    Thread.ofPlatform().start(() -> {
        var samples = ShortBuffer.allocate(4800);
        while (running) {
            samples.clear();
            int frames = MobileAudio.read(samples, 100, TimeUnit.MILLISECONDS);
            if (frames < 0) {
                break;   // the capture has ended
            }
            consume(samples.flip(), MobileAudio.getReadNanos());
        }
        MobileAudio.stop();
    });
});
```

The example reads on a separate thread because the future may complete on the FX thread or on the main thread of the system.

#### Format

`start` returns the format that the system provides, and the rate may differ from the requested one. It returns null if there is no permission, and it never asks for it.

The processing option of the format selects what the system does to the sound. `RAW` is the default and meant for measurements. `VOICE` turns on echo cancellation and noise suppression for calls.

`getReadNanos()` returns the capture time of the first frame of the last read, on the clock of `MobilePlatform.clockNanos()`. `getDroppedFrames()` counts the frames that were lost because the ring buffer was full.

#### Interruptions

The system sometimes ends a capture, for example when a headset is plugged in or out. The next read then restarts the capture in the same format. A listener from `addFormatListener` gets the new format if the rate changed, or null if the restart failed. After a failed restart `read` returns -1, as it always does when no capture is running.

On iOS a phone call usually ends the capture for good, because the call still uses the microphone when the next read tries to restart it. The app has to call `start` again later.

#### Recording to a file

`record(file, encoding)` writes the running capture to a file while the app keeps reading. It uses the format of the capture and does not start one. Only one recording can run at a time:

```java
AudioRecording recording = MobileAudio.record(dir.resolve("take.m4a"), AudioRecording.Encoding.AAC);
// keep reading here, and use recording.pause() and resume() to skip a part
recording.close();   // the file is complete after this call
```

`pause()` and `resume()` take effect within about 20 ms. There are two encodings:

- `WAV`: lossless 16-bit PCM, on every platform.
- `AAC`: AAC-LC in an MPEG-4 file (.m4a), only on the phones. The encoder of the system uses 64 kbit/s per channel, or two bits per sample below 32 kHz.

`record` fails with reason `UNAVAILABLE` for AAC on the desktop or at a rate that AAC does not support. It fails with `FAILED` if the file or the encoder can't be opened.

A recording runs on a separate thread that takes the frames from a second ring buffer about every 20 ms, so the encoder never runs on the audio thread. `getDroppedFrames()` of the recording counts the frames that did not fit into this buffer.

If the system restarts the capture at the same rate, the recording continues in the same file without the gap. A different rate, a failed restart, `stop()`, or `start()` end the recording. The file is then complete up to that point, and `isRecording()` is false.

#### Closing a recording

The app always has to call `close()`, also if the system already ended the recording. Until then, `record` throws an `IllegalStateException`. `close()` throws with reason `FAILED` if writing failed, for example because the disk is full.

A recording without frames has a `getDurationNanos()` of 0. The WAV file has no samples in this case, and an AAC file on Android has 0 bytes.

If the app gets killed while recording, a WAV file keeps all but about the last second, because the sizes in the file are updated every second. An .m4a file is not playable, because the index is written at the end.

#### Platforms

The build adds the `RECORD_AUDIO` permission on Android and the microphone usage description on iOS. A capture only works in the foreground. Android delivers silence without an error while the app is in the background or while the user has turned off the microphone switch.

On iOS the audio session of the app uses the category, mode, and rate for recording only while a capture runs. After `stop()`, the audio of other apps can resume.

On the desktop, the sound comes from a `TargetDataLine` of `javax.sound`. `RAW` and `VOICE` are the same, the permission is `GRANTED`, and `getDroppedFrames()` is always 0. `stop()` loses up to about 20 ms at the end of a recording, and calling `close()` before `stop()` avoids this.

### SoundClip

_SoundClip_ plays short sound effects, similar to `AudioClip` in JavaFX. Each `play` starts a new voice, so a sound can overlap itself:

```java
SoundClip click = SoundClip.load(App.class.getResource("click.wav"));   // or loadAsync(url)
click.play();
click.play(0.5);   // plays this voice at half the volume
click.close();     // frees the sound
```

`load` returns when the sound is ready to play. It throws an `IOException` if the source can't be opened or decoded. `loadAsync` does the same on another thread. WAV and MP3 work on every platform. In a native image, a sound on the class path needs resource metadata, for example `@Reachable(resources = "click.wav")`.

The settings and their ranges are the same as in `AudioClip`: volume, balance, pan, rate, priority, and cycle count. A higher rate plays faster and at a higher pitch. A cycle count of `INDEFINITE` loops until `stop()`. Changed settings apply to later plays, and `play(volume, balance, rate, pan, priority)` sets them for a single voice.

`stop()` stops all voices of the clip. All methods can be called from any thread. A clip is kept in memory as a whole, and it has no pause, position, or end callback. Use `MediaPlayer` in `us.hebi.mobilefx.media` for longer audio such as music.

On both phones all clips share 16 voices. When all voices are in use, a new play stops the voice with the lowest priority. If several have that priority, it stops the oldest one. All voices stop when the app goes to the background.

The platforms differ as follows:

- Android: the voices come from a single SoundPool, and the rate is limited to 0.5 to 2. SoundPool keeps at most 1 MB of decoded audio per sound, about 5.6 s at 44.1 kHz stereo, and drops the rest. Pan works like balance. SoundPool does not report the end of a voice, so `isPlaying()` is estimated from the duration of the sound.
- iOS: the voices play through a single AVAudioEngine, and the rate is limited to 0.25 to 4. Balance works like pan. The sounds are silenced by the silent switch and mix with audio from other apps. This does not apply if the audio session already has another category, for example while a `MediaPlayer` is playing.
- Desktop: the sounds play through the JavaFX `AudioClip`. `mobilefx-incubator` declares `javafx-media` as an optional dependency, so the app has to add it. Without it `load` fails with reason `UNAVAILABLE`.

### MobileBluetooth

_MobileBluetooth_ finds nearby Bluetooth LE devices and connects to them, so the phone always has the role of the central. It uses CoreBluetooth on iOS, and `BluetoothLeScanner` and `BluetoothGatt` on Android. Scans and connections only work in the foreground.

#### Scanning

The snippet below asks for the permission and scans for devices with a service:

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

`scan` returns a session. The app closes it when it no longer needs the results, for example when a page leaves the scene.

The filter takes a list of services and a name prefix. An advertisement passes if it contains one of the services and the name starts with the prefix. Each result has the id, name, signal strength, services, and manufacturer data (by company id) of the device, and the time on the clock of `MobilePlatform.clockNanos()`. A device is reported at most about ten times a second. On iOS a result combines the advertisement and the scan response.

The device id is an opaque text, and the same device has a different id on another phone. iOS creates a UUID for each phone and app. Android uses the Bluetooth address.

All open sessions share one scan of the system, which stops when the last session is closed. Android allows five scan starts in 30 seconds and then silently returns no results. Keep a scan open while it is needed instead of starting it again and again. Opening a session that adds services to the filter also restarts the scan.

With `Runnable::run` as the executor, the listener runs on the queue of the central on iOS and on the Bluetooth thread on Android.

#### Failed scans

If a scan can't start or stops unexpectedly, `onScanFailed` gets called once and the session ends. The `MobileServiceException` has one of the following reasons:

- `NOT_PERMITTED`: the permission is not granted.
- `DISABLED`: Bluetooth is turned off. Before Android 12 this also happens if the location is turned off. In that case `getAdapterState()` is `ON` and `MobileLocation.isEnabled()` is false.
- `UNAVAILABLE`: the phone has no Bluetooth LE.
- `FAILED`: the system refused the scan.

#### Adapter state

`getAdapterState()` returns `ON`, `OFF`, or `UNSUPPORTED` (no Bluetooth LE). On iOS it can also be `UNAUTHORIZED` if the permission is not granted, or `UNKNOWN`. iOS only knows the state while there is a listener, a running scan, or a connection, and returns `UNKNOWN` otherwise. A listener from `addAdapterStateListener` gets the current state once, and then every change.

#### Permissions

Only `requestPermission()` asks the user. Checks, scans, and connections never do.

- Android 12 and later: the "nearby devices" permission, which consists of `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. The build declares that the scan is never used for the location, so Android hides the advertisements of some beacons.
- Android 11 and older: the precise location, together with the legacy permissions `BLUETOOTH` and `BLUETOOTH_ADMIN`. All three are declared with a `maxSdkVersion` of Android 11.
- iOS: the Bluetooth permission. The `Info.plist` needs an `NSBluetoothAlwaysUsageDescription`. iOS would terminate an app without it, so the request logs that it is missing and returns `DENIED`.

The manifest merger of Gradle also applies the `maxSdkVersion` to an `ACCESS_FINE_LOCATION` that is declared by the app or by a library such as a maps SDK. An app that needs the precise location on Android 12 and later has to add `tools:remove="android:maxSdkVersion"` to its declaration.

#### Connections

`connect(deviceId)` connects to a device that was reported by a scan and completes with a `BleConnection`. The connection discovers the services of the device, reads and writes their characteristics, and subscribes to notifications:

```java
MobileBluetooth.connect(result.getDeviceId())
        .thenCompose(opened -> (connection = opened).discoverServices())
        .thenCompose(services -> connection.subscribe(SERVICE, DATA, IMU))
        .thenAcceptAsync(none -> say("subscribed"), Platform::runLater);

// Called later from a reading thread or a timer. The buffer is
// ByteBuffer.allocateDirect(16 * 1024).order(ByteOrder.LITTLE_ENDIAN)
int count = connection.readNotifications(packets.clear(), 0, TimeUnit.MILLISECONDS);
packets.flip();
for (int i = 0; i < count; i++) {
    long nanos = packets.getLong();
    int id = packets.getShort() & 0xFFFF;
    byte[] value = new byte[packets.getShort() & 0xFFFF];
    packets.get(value);
}
```

A connect can fail with `NOT_PERMITTED`, `DISABLED`, or `UNAVAILABLE` for the same reasons as a scan. There are two more cases, and in both of them the app should scan again and connect to the result:

- `FAILED`: iOS does not know the device, or Android gave up early, for example because the device is out of range. iOS only knows devices that were found by a scan or that are already connected to the system.
- `TimeoutException`: the device did not connect within about 10 seconds, or within the timeout passed to `connect(deviceId, timeout, unit)`.

A malformed device id throws an `IllegalArgumentException`. Canceling the future ends the attempt.

`addDisconnectListener` adds a listener that gets called once when the device or the system ends the connection. `close()` disconnects and releases the resources of the system. This matters on Android, because a phone only has a few GATT clients. Pairing and bonding are not supported yet.

#### Requests

Each request returns a future that completes on a thread of the system. It fails with `FAILED` if the device refused the request or the connection ended. If the connection ended because Bluetooth was turned off, the reason is `DISABLED`, and on iOS it is `NOT_PERMITTED` if the permission was revoked.

- `discoverServices()` lists the services with their characteristics and what each one supports.
- `read` returns a value.
- `write` sends a value with or without response, depending on the `WriteType`.
- `getMaxWriteLength(type)` returns how many bytes a single write can send. This is a plain value without a future.

Android runs one operation at a time, so requests wait for the ones before them. It also requests the largest MTU when it connects. A write without response completes when the system has accepted it, so a sender that waits for each future does not overrun the buffer of the system.

If a device does not answer, the requests behind it are blocked until the connection ends. This happens after 10 seconds on Android and after about 30 seconds on iOS. On Android the first requests also wait for the answer about the MTU, which can take up to 30 seconds. For a shorter limit, use `orTimeout` and `close()`.

#### Notifications

A device may send hundreds of notifications per second, so the app polls them instead of getting a call for each one. `subscribe` turns on the notifications of a characteristic, or the indications if it has no notifications. The app picks an id from 0 to 65535 that marks the packets of this characteristic.

The packets wait in a native ring buffer of 64 KiB per connection. `readNotifications` copies as many whole packets as fit into the buffer of the app, which has to be direct or array-backed and in little endian order. Each packet consists of:

1. the receive time on the clock of `MobilePlatform.clockNanos()` as a long
2. the id as an unsigned short
3. the length of the value as an unsigned short
4. the value

If the ring buffer is full, new packets are dropped and counted in `getDroppedNotifications()`. On iOS a read of a subscribed characteristic is answered by the next notification, which also goes into the packets.

On the desktop, `isAvailable()` is false, the adapter is `UNSUPPORTED`, and the permission is `DENIED`. Scans and connects fail right away with `UNAVAILABLE`.

### MobileNotifications

_MobileNotifications_ schedules local notifications. The system shows them at the given time, also while the app is not running. A tap opens the app and passes the payload of the notification to it. It uses AlarmManager and NotificationManager on Android, and UNUserNotificationCenter on iOS:

```java
MobileNotifications.requestPermission().thenAccept(status -> { ... });
MobileNotifications.schedule(LocalNotification.builder().setId("tea").setTitle("Tea").setBody("It is ready")
        .setTime(Instant.now().plus(Duration.ofMinutes(4))).setPayload("tea").build());
MobileNotifications.addTapListener((id, payload) -> open(payload), Platform::runLater);
```

#### Scheduling

The id identifies a notification for `cancel(id)` and `getPending()`. Scheduling an id that is still pending replaces the notification. A time in the past shows the notification right away.

`schedule` never asks for the permission. The future fails with `NOT_PERMITTED` if the permission is missing, and on Android with `DISABLED` if the user turned off the notifications of the app. Repeats, actions, badges, images, and grouping are not supported yet.

- Android: the pending notifications are stored in the preferences of the app. They are scheduled again after a reboot, an app update, or a change of the clock or the time zone. The build declares a receiver and `RECEIVE_BOOT_COMPLETED` for this. The app does not get started for this or for showing a notification. A force stop drops the alarms until the next start of the app or the phone.
- iOS: only the 64 soonest notifications of an app are kept, so `schedule` fails with `FAILED` while 64 others are pending. Notifications also show as a banner while the app is in front.

#### Permission

Android 13 and later ask the user for `POST_NOTIFICATIONS`. Older versions don't ask, so `isEnabled()` is the only way to tell whether notifications are shown. It returns whether the user allows notifications of the app in the system settings. iOS asks for alerts and sounds, but not for badges.

#### Taps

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

_MobilePush_ receives push messages from a server. It uses Firebase Cloud Messaging on Android and the Apple Push Notification service (APNs) on iOS, so the server has to talk to both:

```java
MobilePush.register().thenAccept(token -> sendToServer(token.getProvider(), token.getToken()));
MobilePush.addMessageListener(message -> show(message.getData()), Platform::runLater);
```

#### Registration

`register()` completes with a `PushToken`, which contains the token for the server and the provider, `fcm` or `apns`. Call it at every start, because the token can change while the app is not running. If the token changes later, the token listeners get the new one.

The future fails with `UNAVAILABLE` on Android phones without Google Play services, and with `FAILED` if the system could not register. On iOS it does not complete while the phone can't reach APNs. `unregister()` deletes the token on Android and unregisters from APNs on iOS.

The token and data messages need no permission. If the system should show notifications for messages, the app has to ask for the permission of `MobileNotifications`.

#### Data messages

- Android: data messages also reach the app in the background. If a message arrives while the image is not running, it is kept for the first message listener at the next start. This does not work after a force stop.
- iOS: a data message is a background push with `content-available` 1 and the `apns-push-type` background. It only reaches a running app. In the background this also requires `remote-notification` in the `UIBackgroundModes` of the app, and iOS throttles these messages.

#### Messages with a notification

If the app is in front, the message goes to the listeners and nothing is shown. Otherwise the system shows the notification, and the message only reaches the app if the user taps on it. `isTapped()` is true for such a `PushMessage`.

`getAndClearLaunchMessage()` returns the tapped message that opened the app. It returns the message only once, like `getAndClearLaunchTap()`. On Android a tapped message only contains the data, because Firebase does not provide the title and the body. A link in the notification goes to the URL open listeners.

#### Setup for Android

An app with push needs `android:launchMode="singleTask"` or `singleTop` on its launch activity, as in `example-services`. Otherwise a tap while the app is running creates the activity again and restarts JavaFX. The reason is that Firebase opens the launch activity with `FLAG_ACTIVITY_CLEAR_TOP`. The library can't change this.

The app also needs a Firebase project, but not the google-services plugin or the JSON file. Four values from the `google-services.json` of the project go into the image build arguments:

- `mobilesdk_app_id` as `-Dmobile.push.firebase.applicationId`
- `current_key` as `-Dmobile.push.firebase.apiKey`
- `project_id` as `-Dmobile.push.firebase.projectId`
- `project_number` as `-Dmobile.push.firebase.senderId`

Without them `register` fails with `FAILED`. Firebase only starts at the first `register`, which also turns on the token refresh. `firebase-messaging` and its service are only added to apps that call `register`.

#### Setup for iOS

The app needs the `aps-environment` entitlement, which is the Push Notifications capability in Xcode. The build does not add it, and without it `register` fails with `FAILED`.

`MobileFxHost` already passes the remote notification calls of the app delegate to the platform. A host with a custom app delegate has to call the three `mobile_platform_did_*` functions of `mobile_platform.h` from the delegate methods with the same names. Otherwise the future of `register` never completes. UIKit logs a warning at launch if an app delegate has these methods without the `remote-notification` background mode, so `MobileFxHost` only has them in images with `MobilePush`.

#### Not supported yet

Topics, notification service extensions on iOS, and running Java for a message while the app is not running are not supported yet.

On the desktop, `isAvailable()` is false and `register` fails with `UNAVAILABLE`.

## Not there

There are no modules for background execution, in-app purchases, biometrics, or contacts. An app can add such a feature with a custom module that includes the native sources in its jar, as described in [Writing a module with native code](native-modules.md).

# The JavaFX host

`mobilefx-host` is the module that runs a JavaFX app inside a native Android or iOS app and connects the app to the phone. This page describes what the host does at runtime: the launch, the system bars, the back action, files and links, and the software keyboard. The build commands are in [Building](building.md), and [Architecture](architecture.md) explains how the pieces fit together.

## Launch

An app implements _MobileApplication_ and calls `MobileFxLauncher.launch` from `main`. This is the only entry point on Android, iOS, and the desktop, so there is nothing else to register:

```java
public class HelloFx implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new HelloFx(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var content = new StackPane(new Label("0"));
        var shell = new Shell();
        shell.addTab("Home", Icons.HOME, new Page("Counter", content));
        root.setContent(shell);
    }

}
```

A plain JavaFX _Application_ is not supported. It does start, but only the launcher connects the theme to the dark mode, text size, keyboard, back action, and safe area of the phone.

On Android the app runs in the launcher activity `FxActivity`. The generated library module already declares `FxActivity` in its manifest together with the name of the main class, so the app manifest does not need an activity. `FxActivity` starts the library and then runs `main` on a separate thread.

On iOS the app runs in the `MobileFxHost` Swift package, and the `main.swift` of the Xcode project passes the name of the main class:

```swift
import MobileFxHost

MobileFxHost.run(application: "us.hebi.mobilefx.example.hello.HelloFx")
```

`MobileFxHost` starts the library when the app launches. However, iOS does not allow drawing in the background, so JavaFX and `main` only start once the app comes to the foreground. If iOS launches the app in the background, the library runs without JavaFX until the user opens the app. Note that on iOS `MobilePlatform.getAppState()` starts at `BACKGROUND`, also in a normal launch.

### Custom hosts

A host other than `FxActivity` and `MobileFxHost` calls `mobilefx_host_launch` with the name of the main class once the library has started. The call blocks for the lifetime of the application, so it has to run on a separate thread. A nonzero return value means that the application could not be launched. `FxActivity` and `MobileFxHost` turn this into a crash that names the class.

## JavaFX libraries

JavaFX comes from Maven Central, the same as on the desktop. However, OpenJFX does not publish jars for Android or iOS, so native images (the app compiled ahead of time into a library) also need two artifacts from [StaticFX](https://github.com/HebiRobotics/staticfx):

- `jfx-mobile-libs` contains the static JavaFX archives and the `javafx.graphics` classes that only exist in the mobile builds.
- `jfx-static-feature` adds the archives to the image at build time.

The Android classes complete the Linux jars of OpenJFX, and the iOS classes complete the macOS jars. This is why Android images have to be built on Linux and iOS images on a Mac.

## MobileFx properties

_MobileFx_ provides the state of the phone as JavaFX properties that an app can bind to. The properties below are read-only and change on the FX thread:

| Property | Value |
|---|---|
| `appStateProperty()` | `ACTIVE`, `INACTIVE` (visible, but not taking input), or `BACKGROUND` |
| `systemDarkProperty()` | whether the system is set to the dark appearance |
| `landscapeProperty()` | whether the interface of the app is turned sideways |
| `fontScaleProperty()` | the text size setting of the system relative to the default size |
| `reducedMotionProperty()` | whether the system asks apps to leave out animations |
| `safeAreaProperty()` | the insets covered by the system bars, a display cutout, and the home indicator, in scene pixels |
| `keyboardOverlapProperty()` | how far the software keyboard covers the scene from the bottom edge, together with the duration and curve of the keyboard animation |

_MobileFx_ is meant to be used on the FX thread, and a first use from any other thread throws an `IllegalStateException`. Apps without JavaFX can get the app state, the dark appearance, the orientation, and the text size from the getters and listeners of _MobilePlatform_ instead.

_MobileRoot_ already follows the keyboard animation, so most apps do not need to read the keyboard property themselves. On the desktop the app is always `ACTIVE`, and by default there is no safe area and no software keyboard.

## System bars

The scene always covers the whole screen, including the area behind the system bars and any display cutout. This is the default on Android 15 and later, and `FxActivity` does the same on older versions.

_Shell_ keeps the content clear of the bars, so most apps don't need to do anything. Apps without a shell can bind the padding to the safe area:

```java
content.paddingProperty().bind(MobileFx.safeAreaProperty());
```

On Android the bars are transparent. The icons are dark in light mode and light in dark mode. With three-button navigation, Android adds a translucent background (scrim) behind the buttons.

## Back action

`MobileFx.setBackHandler` sets a handler for the back action on Android. The handler runs on the FX thread and returns true if it handled the action. Otherwise, the app goes to the background. _MobileApplication_ already installs `back(root)` as the handler, so most apps only need to override this method. On the desktop, the Escape key calls `back(root)` as well, unless the focused control consumes the key press.

Apps without JavaFX can use `MobilePlatform.setBackHandler`, which calls the handler on the platform thread.

## Other settings

_MobilePlatform_ has a few more settings that work on both systems:

- `setOrientationLock` limits the app to portrait, to one or both landscape sides, or allows every orientation.
- `setKeepScreenOn` keeps the screen from turning off.
- `setAppearance` is meant for apps with a separate light or dark setting.

Password fields can show the last typed character. Android has a system setting for this ("Show passwords"), and iOS always does it. The desktop and kiosk mode have no such setting, so it is off by default and can be enabled with `MobileFx.setShowPasswords(true)`.

## Launch screen on Android

`FxActivity` fills the window with the background of its theme until JavaFX has rendered the first frame, so users don't see a black screen.

The launch screen follows the light or dark mode of the system. This happens before any settings are loaded, so it can't follow a setting inside the app. Android 9 and older always show a light launch screen.

On Android 10 and later, apps can replace the launch screen by setting a different theme. This requires repeating `FxActivity` in the app manifest with `android:theme` and `tools:replace="android:theme"`. The theme also needs a night variant. Setting the theme on `<application>` has no effect, because the theme of an activity takes precedence.

## Files and links

Other apps can open the app with a file or a link. This also works if the app is not running yet:

- `MobilePlatform.addFileOpenListener` receives files, for example from Share or Open with. Files that were shared together arrive in a single call. The files are copies, so the listener can move or delete them.
- `MobilePlatform.addUrlOpenListener` receives links with a custom scheme like `hebiservices://`, as well as universal links (iOS) and App Links (Android).

The app has to declare what it can open in the Android manifest and in the `Info.plist`:

| | Android | iOS |
|---|---|---|
| Custom scheme | an intent filter on `FxActivity` with the action `VIEW`, the categories `DEFAULT` and `BROWSABLE`, and the scheme | `CFBundleURLTypes` in the `Info.plist` |
| Web domain | an intent filter with `autoVerify`, and an `assetlinks.json` file on the website | the associated domains entitlement |
| File types | intent filters with the actions `VIEW`, `SEND`, and `SEND_MULTIPLE` (several files), and `android:launchMode="singleTask"` | the document types in the `Info.plist` |

Without `singleTask`, Android would start a second `FxActivity` inside the other app. A working setup for a custom scheme can be found in `example-services`.

`MobilePlatform.openUrl` works in the other direction. It opens a URL in the browser or in the app that is registered for the scheme.

## Clipboard

Android 13 and later show a confirmation whenever an app copies something to the clipboard. Older Android versions and iOS don't, so apps should show a "Copied" message there.

## Software keyboard

On Android and iOS, text fields use the keyboard of the system, so predictions, autocorrect, composed text, and non-Latin languages work like in native apps. The host shares the text and the selection of the focused node with the keyboard, and every change arrives in JavaFX as a regular input method event.

The desktop and [kiosk mode](kiosk.md) can show a keyboard drawn by JavaFX instead. It matches the look and the key layouts of the phone keyboards, but it has no predictions or autocorrect.

### Opening the keyboard

Focus alone does not open the keyboard, so calling `requestFocus` is not enough. As in native apps, the keyboard only opens in the following cases:

- The user taps on a text field.
- The user presses the Next key to move to the next field.
- The app calls `InputTraits.showKeyboard(node)`.

### Keyboard types

`InputTraits.setKeyboardType` selects the type of keyboard, such as digits, email, or phone:

```java
InputTraits.setKeyboardType(field, KeyboardType.NUMBER);
```

Password fields use the password keyboard automatically. `KeyboardType.NONE` turns the software keyboard off, which is meant for apps that draw the keys themselves. _InputTraits_ also has settings for the return key, autocorrect, capitalization, and autofill.

### Custom text nodes

All JavaFX text controls work out of the box, including editable combo boxes, date pickers, and spinners. Custom nodes that handle JavaFX input method requests receive the typed text, but the keyboard does not see the surrounding text. Full support requires an `EditableText` in the properties of the node:

```java
node.getProperties().put(EditableText.class, editableText);
```

The `EditableText` reports the text and the selection, applies the changes of the keyboard, and tells the keyboard about any other changes. For nodes that contain a JavaFX text control, it can be created with `EditableText.of(textControl)`.

## Touch and drawing

JavaFX mouse events have no timestamps, so they are not enough to compute how fast a finger moves. The host therefore also records the touch samples of the system. The controls use them to match the scrolling and flings of native apps. [Architecture](architecture.md#touch-and-scrolling) has the details.

A scrolling page gets redrawn on every frame, so slow drawing operations should be avoided. Typical examples are corners with different radii, shapes and clips, effects, and opacity. [Performance](performance.md) lists what to use instead, and `SlowPathsTest` in the sampler shows how to find them with a test.

## Calling the library

Apps with a native user interface can call the functions of the library directly. `example-hello` is a complete example for both systems.

### Threads

The library runs in one isolate (an instance of the GraalVM runtime), which is created at the start. Every entry point takes the handle of the calling thread as the first argument. `mobile_platform_thread()` returns this handle on any thread:

```
let text = hello_string(mobile_platform_thread())
```

The first call on a thread attaches the thread to the isolate, and the thread detaches when it exits. A handle is only valid on the thread it belongs to, so ask for it at each call instead of storing it. This matters most in Swift, where a function may continue on another thread after an `await`.

Swift gets the functions from the module of the framework, whose headers include `mobile_platform.h`. An Android app calls them through JNI, as `examples/example-hello/src/main/resources/META-INF/mobile/native/android/hello_host.c` does. Both apps of that example also call the library from four more threads and show how many threads the library counted.

### Starting the library

On iOS the library starts with the first call of `mobile_platform_start()` or `mobile_platform_thread()`. A start from a background thread does not wait for the main thread, so the information about the device and the display is only available once the main thread is free.

On Android the host has to call `MobileHost.start` first, because the directories of the app come from the `Context`.

### Passing start parameters

A host can pass parameters in the form of the Java command line before the start, one per call. This includes system properties, `-Xmx`, and `-XX:` options. The start fails if the image does not know an option.

The functions are `MobileHost.addStartParam` on Android and `mobile_platform_add_start_param` on iOS:

```
mobile_platform_add_start_param("-Xmx256m")
mobile_platform_add_start_param("-Dhello.host=HelloApp")
```

### Time zone and languages

The host also passes the time zone and the languages of the phone as system properties:

| Property | Value |
|---|---|
| `user.timezone` | the time zone |
| `user.language`, `user.country`, `user.script` | the preferred language |
| `mobile.user.languages` | all languages of the phone in order |
| `user.extensions.format` | the 12-hour or 24-hour clock |

A parameter that the app adds for one of these properties replaces the value of the host. `user.extensions` also replaces `user.extensions.format`.

The clock setting is only part of the format locale, for example `en-US-u-hc-h23` on a phone set to the 24-hour clock, and `Locale.getDefault()` stays the plain language. The formats of the JDK ignore this setting, but the _TimePicker_ of `mobilefx-controls` follows it.

At the start, the default locale is set to the first language of the phone that the app declares in `mobile.app.languages`. Without a match it is the first declared language, and without any declared languages it is English. The format locale stays as it is, see the [`mobilefx-controls` README](../mobilefx-controls/README.md). This also applies to apps without JavaFX, such as `example-hello`. On the desktop, `MobileFxLauncher` sets the locale.

The app keeps this language while it runs. If the user changes the language of the phone, the change takes effect at the next start. Android does not recreate the activity for it.

### Locales in the image

The build decides which locales the image contains, both for formats and for resource bundles. The default is only English (US). `-H:IncludeLocales` adds more, as in `examples/example-sampler/pom.xml`.

The list should include the languages of the app as well as the locales it formats for. A missing locale uses the formats of its language if the language is included. Otherwise it uses plain patterns such as 2026-10-14.

## Start parameters

MobileFX reads the following system properties. On the desktop they go on the command line, and on a phone [the host passes them](#passing-start-parameters) before the start:

| Property | Where | What it does |
|---|---|---|
| `mobilefx.style=ios` | desktop | uses the iOS look instead of the default Android look. A phone always uses the look of its system |
| `mobilefx.kiosk=true` | desktop | the window takes the whole screen and the cursor is hidden, see [Kiosk mode](kiosk.md) |
| `mobilefx.keyboard=true` | desktop | shows a software keyboard drawn by JavaFX for a tap on a text field. It is on in kiosk mode unless set to `false` |
| `mobilefx.keyboard.locale=de-CH,en` | desktop | sets the language of the keys of that keyboard. With several languages, the globe key switches between them |
| `mobilefx.safeArea=iphone` | desktop | pads the content like the bars of a phone: `iphone`, `android-tall`, or `top,right,bottom,left` in scene pixels |
| `mobilefx.frameCounter=true` | phone | shows the frames per second, as `MobileFx.frameCounterVisibleProperty()` does |
| `mobilefx.screenReader=true` | phone | keeps the screen reader tree running without a reader, so the elements can be checked with XCUITest, Accessibility Inspector, or uiautomator |
| `mobilefx.snapshotWriter.timing=true` | any | prints the times of each `SnapshotWriter` write |
| `mobile.app.name=MyApp` | desktop | sets the name of the folder for settings and other files of the app. Without it they are stored in the working directory |
| `mobile.app.languages=en,de` | desktop | declares the languages of the app with the fallback first. On a phone this is a property of the image build |

[Testing](testing.md) lists the properties for tests.

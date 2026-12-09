# The JavaFX host

This page describes what `mobilefx-host` does for a JavaFX app on a phone. It covers the launch, the system bars and the back action, links and files, and the software keyboard. [Building](building.md) has the build commands, and [Architecture](architecture.md) explains how the pieces fit together.

A JavaFX app depends on `mobilefx-host` and implements a _MobileApplication_ whose `main` calls `MobileFxLauncher.launch`. There are no other entry points and nothing to register. A plain JavaFX _Application_ is not supported. It does start, but only the launcher connects the theme to the phone's dark mode, text size, keyboard, back action, and safe area.

On Android the host is the launcher activity `FxActivity`. The manifest of the generated library module declares it, with the image's main class in a meta-data entry. The activity starts the library and runs that `main` on its own thread, so the app's own manifest has no activity.

Other hosts call `mobilefx_host_launch` with the class name after the start, also on a separate thread. The call blocks for the lifetime of the application. It returns nonzero when the application could not be launched, and `FxActivity` and `MobileFxHost` turn that into a crash that mentions the class.

`MobileFxHost` starts the library as the app launches. It calls `mobilefx_host_launch` once its scene comes to the foreground, since iOS allows no drawing in the background. When the system launches the app in the background, the library runs without JavaFX, and when the user later opens the app, JavaFX starts in the same process. `MobilePlatform.getAppState()` starts at `BACKGROUND`, also in a normal launch.

JavaFX comes from Maven Central, as it does on the desktop. The images also add `jfx-mobile-libs` and `jfx-static-feature` from the jfx-static-feature repository. These contain the static JavaFX archives and the `javafx.graphics` classes that only the mobile builds have. They complete the Linux jars of OpenJFX for Android and the macOS jars for iOS. That is why Android images are built on Linux and iOS images on a Mac.

_MobileFx_ has the properties a JavaFX app binds to. They are read-only and change on the FX thread. They cover the app state, the dark appearance, and the orientation, which also exist in _MobilePlatform_, as well as the safe area insets and the software keyboard. The keyboard properties include the duration and curve of the keyboard animation.

A password field shows the last typed character when Android's Show passwords setting is on, and always on iOS. The desktop and kiosk mode have no such setting, so there it is off unless the app calls `setShowPasswords(true)`.

On every Android version `FxActivity` draws below the system bars and any display cutout. Android 15 and later do that by default. So the scene has the whole screen on both systems, and the insets say where the bars are. For example, _ServicesApp_ in `examples/example-services` adds the safe area to the padding of its page. The bars are transparent, and their icons are dark unless the system is set to its dark appearance.

`setBackHandler` receives Android's system back on the FX thread. It is built on the base's `MobilePlatform.setBackHandler`, which receives it on the platform's thread. The handler returns whether it handled the back action. If it did not, the app goes to the background. _MobileApplication_ installs its `back(root)` as the handler. On the desktop, Escape calls it unless a focused control consumed the key press.

The base also has `MobilePlatform.setOrientationLock`, `setKeepScreenOn`, and `setAppearance`, which work on both systems. The orientation lock can keep the app in portrait, on one landscape side, on both landscape sides, or allow every orientation. `setAppearance` is meant for an app that has its own light or dark setting.

The host also keeps the system's touch samples behind each mouse event: when the finger went down and when it lifted, and every sample of the last tenth of a second with its own time and its position in scene pixels. _MobileApplication_ passes them to `MobileTheme.Host.setSystemTouch` in `mobilefx-controls`. The controls compute the release speed of a drag from them. [Architecture](architecture.md#touch-and-scrolling) explains why JavaFX's own events are not enough for that.

On Android, `FxActivity` covers the window with its theme's window background until JavaFX has rendered its first frame, so the launch does not show a black screen.

`FxActivity` has a DayNight theme of its own, so the launch screen and that cover follow the system's light or dark mode. Before Android 10 they are always light. An app's own light or dark setting only reaches them once the app runs, so a cold start shows the system's mode.

An activity's theme takes precedence over the application's theme, so a brand theme on the app's `<application>` does not reach the launch screen. To bring the brand theme to the launch screen on Android 10 and later, the app repeats `FxActivity` in its own manifest with `android:theme` and `tools:replace="android:theme"` (and `xmlns:tools` on the manifest). That theme has to bring its own night variant. Before Android 10 the activity sets the light theme itself, so the cover is light regardless of the manifest.

Both hosts pass on whatever opens the app. `MobilePlatform.addFileOpenListener` receives the files handed over by another app, with the files of one share in one call. `MobilePlatform.addUrlOpenListener` receives the URLs of the app's custom schemes and of its universal links or App Links, including the one the app was started with.

The app still declares these itself. A scheme goes into `CFBundleURLTypes` of the `Info.plist`, or into an intent filter of `FxActivity` in the manifest. That filter has the action VIEW, the categories DEFAULT and BROWSABLE, and a data element with the scheme. A web domain needs the associated domains entitlement on iOS. On Android it needs an intent filter with `autoVerify` plus the site's `assetlinks.json`. `example-services` declares the scheme `hebiservices` both ways, with the iOS one in a `Partial-Info.plist`.

In the other direction, `MobilePlatform.openUrl` opens a URL in the browser or in whichever app the system has registered for it.

Android 13 and later confirm a copy to the clipboard themselves, for example with a "Copied to clipboard." toast on a Samsung S20. iOS shows nothing. So an app should show its own "Copied" message only on older Android versions and on iOS.

The software keyboard works on the focused text node the same way it works on a native text field. The host gives the keyboard an editor with the node's text, selection, and composed text. On Android that editor is `FxActivity`'s input connection, and on iOS it is a `UITextInput` view in the image's native code. Every change the keyboard makes to the editor reaches the node as JavaFX input method events, as with a desktop input method. That is what makes predictions, corrections of earlier words, composed text, and non-Latin keyboards work. Composed text is underlined, and when the user moves the caret in JavaFX, the keyboard sees the new position.

JavaFX's text controls take part on their own, including when they act as the editor of an editable combo box, date picker, or spinner. A node with its own text model takes part by putting an `EditableText` into its properties under the key `EditableText.class`. That object reports the node's text and selection, applies the keyboard's edits, and says when something else changed them. `EditableText.of` creates one from a text control shown by the node. Any other node with input method requests receives what is typed, but the keyboard does not see the surrounding text.

A password field gets the keyboard's password mode. `InputTraits.setKeyboard` in `mobilefx-controls` gives a node one of the system's other keyboards. For example, the spinner on the Host page of `example-services` gets the digits keyboard. `InputTraits.setKeyboard` can also turn the keyboard off for a node whose keys the app draws itself.

As in native apps on both platforms, the keyboard comes up only for a tap on the node, a tap that moved the focus to it, the Next return key moving to the next field, and `InputTraits.showKeyboard`. Focus alone does not show it. That includes the app's `requestFocus`, and JavaFX moving the focus to the first control after the focus owner left the scene. _MobileApplication_ passes the host's keyboard show and hide events, with the node the keyboard is up for, to _MobileTheme_.

This replaces the key-by-key input of JavaFX's own mobile ports, which limits the keyboard to ASCII on iOS. On iOS, glass would make its own window the first responder for a text control. The host prevents that, and its editor becomes the first responder instead. The JavaFX window keeps its focus when the keyboard goes down, so a menu opened by a tap while the keyboard was up stays open.

A phone redraws a scrolling page every frame, and a few things in CSS and controls leave JavaFX's fast drawing path, among them corners with different radii, shapes and clips, effects, and opacity. [performance.md](performance.md) lists them together with what to use instead, and the sampler's `SlowPathsTest` fails when a page starts drawing one of them.

## Calling the library

The library has one isolate, created by the start. Every entry point takes the calling thread's handle as its first argument, and `mobile_platform_thread()` returns that handle on any thread. The first call on a thread attaches it, and the thread detaches when it exits. A handle belongs to its thread, so callers should ask for it at each call instead of keeping it. This matters most in Swift, where a function may continue on another thread after an `await`.

```
let text = hello_string(mobile_platform_thread())
```

Swift gets the function from the framework's module, whose headers include `mobile_platform.h`. An Android app calls it from its JNI glue, as `examples/example-hello/src/main/resources/META-INF/mobile/native/android/hello_host.c` does. The iOS app and the Android app of that example each call the library from four more threads and show how many threads the library counted.

On iOS the first `mobile_platform_thread()` starts the isolate if `mobile_platform_start()` has not run yet. A start from another thread does not wait for the main thread, so the device and display information is filled in once the main thread is free. Android has no such start, because the directories come from the Context passed to `MobileHost.start`.

Before the start, a host can pass start parameters in Java command line form, one per call. It uses `mobile_platform_add_start_param`, or `MobileHost.addStartParam` on Android. System properties, `-Xmx`, and `-XX:` options are accepted, and the start fails on an option the image does not know.

```
mobile_platform_add_start_param("-Xmx256m")
mobile_platform_add_start_param("-Dhello.host=HelloApp")
```

The host passes the phone's time zone and language the same way, as `user.timezone`, `user.language`, `user.country`, and `user.script`. It passes all of the phone's languages in order as `mobile.user.languages`, and the phone's regional preferences as `user.extensions.format`. That way `Locale.getDefault()` stays the plain language, and the format locale carries the preferences, for example `en-US-u-hc-h23` on a phone set to the 24-hour clock. A parameter that the app adds for one of these properties replaces the host's value, and `user.extensions` also replaces the format one. The JDK's own formats do not follow the hour cycle, but the _TimePicker_ of `mobilefx-controls` does.

The platform's init then sets the default locale to the first of the phone's languages declared by the app in `mobile.app.languages`, or to English when it declares none. It keeps the format locale, as the [`mobilefx-controls` README](../mobilefx-controls/README.md) describes. This happens for every app on a phone, so an app without JavaFX, such as `example-hello`, also uses the app's language and not the phone's. On the desktop, `MobileFxLauncher` sets the locale. The app keeps the language it started with. A language change on the phone takes effect at the next start, and on Android the activity is not recreated.

The app chooses at build time which locales the image contains, both for formats and for resource bundles. The image has English (US) unless the build adds more with `-H:IncludeLocales`, as `examples/example-sampler/pom.xml` does. A locale outside that list formats as its language if the language is included, and with plain patterns such as 2026-10-14 if not. So the list should include the app's languages in addition to the locales it formats for.

## Start parameters

MobileFX reads the following system properties. On the desktop they go on the command line, and on a phone the host adds them as described above.

| Property | Where | What it does |
|---|---|---|
| `mobilefx.style=ios` | desktop | uses the iOS look instead of the default Android one. A phone always uses its own |
| `mobilefx.kiosk=true` | desktop | the window takes the whole screen and the cursor is hidden, see [Kiosk mode](kiosk.md) |
| `mobilefx.keyboard=true` | desktop | shows the theme's software keyboard for a tap on a text field. It is on in kiosk mode unless set to `false` |
| `mobilefx.keyboard.locale=de-CH,en` | desktop | sets the language of the software keyboard's keys. With several, the globe key switches between them |
| `mobilefx.safeArea=iphone` | desktop | pads the content like a phone's bars: `iphone`, `android-tall`, or `top,right,bottom,left` in scene pixels |
| `mobilefx.frameCounter=true` | phone | shows the frames per second, as `MobileFx.frameCounterProperty()` does |
| `mobilefx.screenReader=true` | phone | keeps the screen reader tree running without a reader, so the elements can be checked with XCUITest, Accessibility Inspector, or uiautomator |
| `mobilefx.snapshotWriter.timing=true` | any | prints the times of each `SnapshotWriter` write |

The tests have their own switches, listed in [Testing](testing.md).

## Hooks into glass

The host changes JavaFX's glass in a few places that are not public API, so each JavaFX update needs a check on both phones. All of these changes are in the native code of `mobilefx-host`, under `src/main/resources/META-INF/mobile/native/`.

- Android, `android/mobilefx_host.c`: the host has its own `eglSwapBuffers`. Glass's `EGL.c` links it before the one in libEGL. The host's `eglSwapBuffers` counts the presented frames for the frame counter and removes `FxActivity`'s cover from the window at the first one. It also asks glass for one more redraw when a frame went out at a size other than the window's, since Android's EGL resizes a surface's buffers only after the next swap.
- iOS, `ios/mobilefx_host.m`, presenting through Metal: Prism still draws with OpenGL ES, but into an IOSurface instead of the renderbuffer. The host replaces `presentRenderbuffer:` and `GlassViewGL`'s `layoutSubviews` and `didMoveToSuperview` so that it can blit the surface into a `CAMetalLayer`. Setting `MOBILEFX_EAGL=1` in the environment keeps glass's own present for comparison.
- iOS, the same file: `GlassViewGL`'s `begin` moves back onto the renderer's thread, which avoids a deadlock with a popup's resize since JDK-8377706. On `GlassViewController` the host handles the safe area change, the stages' bounds after an iPad window resize, and `prefersStatusBarHidden`. It also replaces `UIScreen`'s `applicationFrame`, whose height is NaN in an app with a scene.

After a JavaFX update, check the following on an Android phone and on an iPhone:

- The app starts and its cover goes away with the first frame, without a black or stuck frame.
- With the frame counter on, a scrolling list shows the screen's refresh rate (120 on an iPhone 14 Pro), and a still page shows 0.
- A JavaFX popup window, such as a _ChoiceBox_ outside a _MobileRoot_, opens below its control and clear of the status bar, and closes again.
- Rotating the phone moves the content clear of the cutout and the home indicator.
- After a rotation a still page fills the screen.
- The _PhotoViewer_ hides the iOS status bar along with its own bars.
- On an iPad, the app follows a window resized in Stage Manager.

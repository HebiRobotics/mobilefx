# The JavaFX host

What `mobilefx-host` does for a JavaFX app on a phone: the launch, the system's bars and back, links and files, the software keyboard. [Building](building.md) has the build commands, [Architecture](architecture.md) how the pieces fit.

A JavaFX app depends on `mobilefx-host` and writes a `MobileApplication` whose `main` calls `MobileFxLauncher.launch`, with no entry points and no registration. A plain `Application` is not supported: it starts, but only the launcher connects the theme to the phone's dark mode, text size, keyboard, back and safe area. The Android host is the launcher activity `FxActivity`, which the manifest of the generated library module declares with the image's main class in a meta-data entry: it starts the library and runs that `main` on a thread of its own, so the app's own manifest has no activity.

Other hosts call `mobilefx_host_launch` with the class name after the start, on a thread of their own. The call blocks for the lifetime of the application and returns nonzero when the application could not be launched, which `FxActivity` and `MobileFxHost` turn into a crash naming the class.

JavaFX comes from Maven Central as on the desktop, and the images add `jfx-mobile-libs` and `jfx-static-feature` from the jfx-static-feature repository: the static JavaFX archives and the `javafx.graphics` classes that only the mobile builds contain. They complete the Linux jars of OpenJFX for Android and the macOS jars for iOS, so Android images are built on Linux and iOS images on a Mac.

`MobileFx` has what a JavaFX app binds to, as read-only properties that change on the FX thread: the app state, the dark appearance and the orientation from the base, the safe area insets and the software keyboard with the duration and curve the system moves it with. Whether a password field shows the last typed character is Android's Show passwords and always on iOS. On the desktop and in kiosk mode, which have no such setting, it is off unless the app turns it on with `setShowPasswords(true)`.

`ServicesApp` pads its page with the safe area. `FxActivity` draws below the system bars and a display cutout on every Android version, as Android does by itself since 15, so the scene has the whole screen on both systems and the insets say where the bars are. The bars are transparent and their icons are dark unless the system is set to its dark appearance.

`setBackHandler` takes Android's system back on the FX thread, over `MobilePlatform.setBackHandler` of the base, which takes it on the platform's thread. The handler says whether the app went back itself, and otherwise the app goes to the background. `MobileApplication` sets its `back(root)` as the handler, and on the desktop Escape calls it unless a focused control took the key's press.

The base's `MobilePlatform.setOrientationLock`, `setKeepScreenOn` and `setAppearance` do what they say on both systems. The orientation lock keeps the app to portrait, a landscape side, both sides or every orientation, and `setAppearance` is for an app with its own light or dark setting.

The host also keeps the finger behind each mouse event as the system sampled it: when it went down and when it lifted, and every sample of its last tenth of a second with its own time and its place in scene px. JavaFX's events have no time, whole px on Android and one place where the system took several. So the speed of a release comes from these samples, which `MobileApplication` hands to `MobileTheme.Host.setSystemTouch` of `mobilefx-controls`.

On Android `FxActivity` covers the window with the window background of its theme until JavaFX rendered its first frame, so the launch does not pass through the black of an empty surface.

`FxActivity` has a DayNight theme of its own, so the launch screen and that cover follow the system's light or dark, and are light before Android 10. An app's own light or dark setting reaches them only once the app runs: a cold start shows the system's.

An activity's theme wins over the application's, so a brand theme on the app's `<application>` does not reach the launch screen. To bring it there from Android 10 on, the app repeats `FxActivity` in its own manifest with `android:theme` and `tools:replace="android:theme"` (with `xmlns:tools` on the manifest), and that theme brings its own night variant. Before Android 10 the activity sets the light theme itself, so the cover is light whatever the manifest says.

Both hosts pass on what opens the app. `MobilePlatform.addFileOpenListener` gets the files that another app hands over, and `MobilePlatform.addUrlOpenListener` the URLs of the app's custom schemes and its universal links or App Links, also the one the app was started with.

Declaring them stays the app's. A scheme goes into `CFBundleURLTypes` of the `Info.plist`, or into an intent filter of `FxActivity` in the manifest with the action VIEW, the categories DEFAULT and BROWSABLE and a data element with the scheme. A web domain needs the associated domains entitlement on iOS and an intent filter with `autoVerify` plus the site's `assetlinks.json` on Android. `example-services` declares the scheme `hebiservices` both ways, the iOS one in a `Partial-Info.plist`.

The other way round, `MobilePlatform.openUrl` opens a URL in the browser or in whichever app the system has for it.

Android 13 and later confirms a copy to the clipboard itself, a toast "Copied to clipboard." on a Samsung S20, and iOS shows nothing, so an app shows its own "Copied" message only on older Android versions and on iOS.

The software keyboard works on the node that takes text and has the focus the way it works on a native text field. The host gives it an editor with the node's text, selection and composed text (`FxActivity`'s input connection on Android, a `UITextInput` view in the image's natives on iOS), and every state the keyboard brings the editor to is applied to the node as input method events, as a desktop input method's are. So predictions, corrections of words that were there before and compositions work, composed text is underlined, and a caret that the user moves in JavaFX moves for the keyboard.

JavaFX's text controls take part by themselves, also as the editor of an editable combo box, date picker or spinner. A node with its own text model takes part with an `EditableText` in its properties under `EditableText.class`, which tells the node's text and selection, applies the keyboard's edits and says when something else changed them. `EditableText.of` makes one from a text control that the node shows. Any other node with input method requests gets what is typed, without the keyboard knowing the text around it.

A password field gets the keyboard's password mode. `InputTraits.setKeyboard` of `mobilefx-controls` gives a node another of the system's keyboards, as the digits for the spinner of the Host page of `example-services`, or none for a node that the app has its own keys for.

The keyboard comes up only for a tap on the node or a tap that moved the focus to it, for the Next return key's move to the next field and for `InputTraits.showKeyboard`, as on both platforms. A focus alone, the app's `requestFocus` or JavaFX's move to the first control once the focus owner left the scene leaves it down. `MobileApplication` passes the host's show and hide of the keyboard and the node it is up for to `MobileTheme`.

This replaces the key by key input of JavaFX's own mobile ports, which on iOS limits the keyboard to ASCII. On iOS the editor takes the place of glass's window, which never becomes the first responder. The JavaFX window keeps its focus when the keyboard goes down, so a menu that a tap opened while the keyboard was up stays open.

A phone redraws a scrolled page every frame, and a few things in CSS and controls leave JavaFX's fast drawing path: corners with different radii, shapes and clips, effects and opacity among them. [performance.md](performance.md) lists them with what to use instead, and the sampler's `SlowPathsTest` fails when a page starts drawing one of them.

## Calling the library

The library has one isolate, which the start creates, and every entry point takes the calling thread's handle as its first argument. `mobile_platform_thread()` returns that handle on any thread. The first call on a thread attaches it, and it detaches when the thread exits. A handle belongs to its thread, so callers ask for it at each call instead of keeping it, which matters most in Swift, where a function may continue on another thread after an `await`.

```
let text = hello_string(mobile_platform_thread())
```

Swift gets the function from the framework's module, whose headers include `mobile_platform.h`. An Android app calls it from its JNI glue, as `examples/example-hello/src/main/resources/META-INF/mobile/native/android/hello_host.c` does. Both example apps call the library from four more threads and show how many it counted.

On iOS the first `mobile_platform_thread()` starts the isolate if `mobile_platform_start()` has not run. A start from another thread than the main one does not wait for it, so the device and the display arrive once the main thread is free. Android has no such start, because the directories come from the Context that `MobileHost.start` takes.

A host passes start parameters in Java command line form before the start, one per call, with `mobile_platform_add_start_param` or `MobileHost.addStartParam` on Android. System properties, `-Xmx` and `-XX:` options are taken, and the start fails on an option the image does not know.

```
mobile_platform_add_start_param("-Xmx256m")
mobile_platform_add_start_param("-Dhello.host=HelloApp")
```

The host passes the phone's time zone and language the same way, as `user.timezone`, `user.language`, `user.country` and `user.script`, all of the phone's languages in order as `mobile.user.languages`, and the phone's regional preferences as `user.extensions.format`, so `Locale.getDefault()` stays the plain language and the format locale carries them, as `en-US-u-hc-h23` on a phone set to the 24 hour clock. A parameter the app adds for one of them takes its place, `user.extensions` for the format one too. The JDK's own formats do not follow the hour cycle, the `TimePicker` of `mobilefx-controls` does.

`MobileFxLauncher` then sets the default locale to the first of the phone's languages that the app declares in `mobile.app.languages`, English when it declares none, and keeps the format locale, as the [`mobilefx-controls` README](../mobilefx-controls/README.md) describes. The app keeps the language it started with: a language change on the phone reaches it at the next start, and on Android the activity stays.

Which locales the image has is the app's choice at build time, for formats and for the words of resource bundles alike. It has English (US) unless the build names more with `-H:IncludeLocales`, as `examples/example-sampler/pom.xml` does. A locale outside of them formats as its language if that is in, with plain patterns such as 2026-10-14 if not. So the list names the app's languages besides the locales it formats for.

## Start parameters

MobileFX reads these system properties. On the desktop they go on the command line, on a phone the host adds them as above.

| Property | Where | What it does |
|---|---|---|
| `mobilefx.style=ios` | desktop | the iOS look instead of the default Android one; a phone always takes its own |
| `mobilefx.kiosk=true` | desktop | the window takes the whole screen and the cursor hides, see [Kiosk mode](kiosk.md) |
| `mobilefx.keyboard=true` | desktop | the theme's software keyboard for a tap on a text field; on in kiosk mode unless `false` |
| `mobilefx.keyboard.locale=de-CH,en` | desktop | the language of the software keyboard's keys, several switched by its globe key |
| `mobilefx.safeArea=iphone` | desktop | pads the content like a phone's bars: `iphone`, `android-tall`, or `top,right,bottom,left` in scene pixels |
| `mobilefx.frameCounter=true` | phone | shows the frames per second, as `MobileFx.frameCounterProperty()` does |
| `mobilefx.screenReader=true` | phone | keeps the screen reader tree going without a reader, to check the elements with XCUITest, Accessibility Inspector or uiautomator |
| `mobilefx.snapshotWriter.timing=true` | any | prints the times of each `SnapshotWriter` write |

The tests' own switches are in [Testing](testing.md).

## Hooks into glass

The host changes JavaFX's glass in a few places that are not public API, so each JavaFX update needs a check on both phones. All of them are in the natives of `mobilefx-host`, under `src/main/resources/META-INF/mobile/native/`.

- Android, `android/mobilefx_host.c`: an `eglSwapBuffers` of its own, which glass's `EGL.c` links before libEGL's. It counts the presents for the frame counter and takes `FxActivity`'s cover off the window at the first one.
- iOS, `ios/mobilefx_host.m`, the present through Metal: Prism still draws with OpenGL ES, into an IOSurface in place of the renderbuffer, and the host replaces `presentRenderbuffer:` and `GlassViewGL`'s `layoutSubviews` and `didMoveToSuperview` to blit it into a `CAMetalLayer`. `MOBILEFX_EAGL=1` in the environment, set in the Xcode scheme, keeps glass's own present for a comparison.
- iOS, the same file: `GlassViewGL`'s `begin` back on the renderer's thread, which avoids a deadlock with a popup's resize since JDK-8377706, and on `GlassViewController` the safe area change, the stages' bounds after an iPad window resize and `prefersStatusBarHidden`, and `UIScreen`'s `applicationFrame`, whose height is NaN in an app with a scene.

After a JavaFX update, on an Android phone and an iPhone:

- The app starts and its cover goes with the first frame, without a black or a stuck frame.
- With the frame counter on, a scrolling list shows the screen's rate, 120 on an iPhone 14 Pro, and a still page 0.
- A popup window of JavaFX, a `ChoiceBox` outside a `MobileRoot`, opens below its control and out of the status bar, and closes again.
- Turning the phone moves the content clear of the cutout and the home indicator.
- The `PhotoViewer` hides the iOS status bar with its own bars.
- On an iPad, a window resized in Stage Manager takes the app with it.

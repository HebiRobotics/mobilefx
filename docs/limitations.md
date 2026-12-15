# Limitations

Some things an app may expect are not part of this library, and a few things behave differently than in a native app.

There is no image loader. With background loading, JavaFX's `Image` already loads a URL on a thread of its own. A requested width and height decode a large photo at the size it is shown at, which keeps the memory down. On devices the supported image formats are those of the built-in JavaFX loaders (PNG, JPEG, GIF, and BMP), and the ImageIO and AWT fallback of the desktop is not available. A cache, in memory or in `MobilePlatform.getCacheDirectory()`, is up to the app.

Forms have no validation framework. `FormField` shows a problem below its field with `setProblem`. The app checks the text in a listener on the field's text or when the form is sent. In either place it sets or clears the problem.

We have not looked at right-to-left languages yet. JavaFX mirrors a scene when its node orientation is right to left, but the controls of `mobilefx-controls` have not been checked that way.

The bridge to the screen reader is not complete. VoiceOver and TalkBack read the controls of the scene and act on them (see [the screen reader deviations](#screen-reader-deviations-from-native) below). However, they cannot scroll a list or a scroll pane to rows that are off the screen, and a row does not announce its position in the list.

The app runs only while it is on the screen. There is no background service or background fetch. iOS suspends the app soon after the user leaves it, and Android may stop it.

JavaFX's web module is not built for the phones. Instead, `mobilefx-host` has a `WebView` built on the platform's own web view, WKWebView on iOS and Android's WebView on Android, and `MobilePlatform.openUrl` opens a page in the browser. A web page's alert, confirm, and prompt dialogs show as an alert titled with the page's host, on Android as "<host> says" in English. The app can answer them itself through `WebView.setOnDialog`. On Android the question that is asked before leaving a page stays WebView's own dialog, which follows the system's light or dark mode rather than the app's.

Text with a `TextRole` follows the system's text size, which is Dynamic Type on iOS and the font scale on Android. We checked the layouts up to iOS's xxxLarge and Android's largest setting. At these sizes they make room for the text in the same way as Compose layouts. The title of the top app bar takes up to two lines, the navigation rail gets wider, and the buttons of a dialog stack. At iOS's larger accessibility sizes the text grows, but not every layout follows yet.

On Android, emoji and the characters missing from the app's font, such as Chinese or Japanese, come from Android's own fonts. An emoji made of several emoji, such as a family, a skin tone, a flag, or a keycap, shows as one emoji from Android 12 on. On Android 9 to 11 it shows its parts side by side. Scripts that join or reorder their letters, such as Arabic, Hebrew, Thai, or Devanagari, are laid out by Android's own shaper from Android 12 on. On Android 9 to 11 they are drawn one character at a time. The order is right, but the letters are not joined and marks may be misplaced.

`TableView` and `TreeView` are styled but keep JavaFX's own skins, and `TreeTableView` is not styled. On a phone they move with the stock pan of a touch screen, without the fling, the bounce, and the stretch of lists and scroll panes.

## 3D on phones

JavaFX 3D runs on the phones, but two of its settings have no effect there.

- Textures get no mipmaps. `MobileFxLauncher` marks the platform as embedded, and JavaFX then turns mipmaps off for the diffuse and self-illumination maps of a `PhongMaterial`. A detailed texture on a distant surface can shimmer, and a smaller texture helps.
- A `SubScene` with `SceneAntialiasing.BALANCED` has no antialiasing. JavaFX turns it on only when the GPU reports `GL_ARB_multisample`, and the phone GPUs do not report it. The scene falls back to no antialiasing and logs a warning.

## On the desktop

The desktop JVM and the desktop images run the controls and the app's own code in full, but the modules that need the operating system's services have nothing behind them on the desktop. Every call exists, so an app runs unchanged, and `isAvailable()` tells which services work. [Services](services.md) has the details for each service.

- The base of `mobilefx-platform` works. Settings and secure storage are kept in files, the directories are the system's, `openUrl` opens the desktop's browser, and the device and screen getters are empty or zero.
- `MobileSensors`, `MobileLocation`, `MobileCamera`, `MobileFiles`, `MobilePictures`, and `MobileBrowser` are not available. Their `isAvailable()` is false, and their permissions, where they have one, are `DENIED`. A start returns false, or a future completes right away, empty or with null. `MobileCamera.takeStill` fails with an `IllegalStateException`.
- `MobileNetwork` goes through the JDK. The multicast switch does nothing, and the receive buffer is set on the socket.
- `MobileBluetooth`, in `mobilefx-incubator`, is not available. The adapter is `UNSUPPORTED`, and the permission is `DENIED`. A scan and a connect fail right away with `UNAVAILABLE`.
- `MobileConnectivity` reads the network interfaces. Its `isAvailable()` is false, and the status is `CONNECTED` when any interface other than loopback is up, otherwise `DISCONNECTED`. Listeners are never called.
- `MobileNotifications`, in `mobilefx-incubator`, shows nothing. Its `isAvailable()` is false, a schedule fails with `UNAVAILABLE`, and nothing is pending.
- `CameraView`, `WebView`, `MediaView`, and `MapView` show a transparent placeholder. A `WebView` fails every load with `LOAD_FAILED`, and its scripts and web data calls complete exceptionally. A `MediaPlayer` fails with `OPERATION_UNSUPPORTED` right after it is created.

On the desktop, an app guards a feature with `isAvailable()`, or it uses JavaFX's own `FileChooser` or `MobilePlatform.openUrl`. Fallbacks for some of these may come in later releases.

## Screen reader deviations from native

The screen reader bridge of `mobilefx-host` (`AccessibleTree` and `ScreenReader`) reads the controls of the scene as UIKit does on iOS and as Compose Material 3 does on Android. It reads them differently where one behavior for both platforms was simpler, or where the older Android Views behave in a simpler way:

- On Android a settings row that is not tappable and holds one switch or checkbox is a single element, "Wi-Fi, switch, on". Compose reads a `ListItem` with a bare `Switch` as two elements. A settings cell on iOS is one element. So are Compose's toggleable `ListItem` and the Views `SwitchPreference`.
- On both platforms, a tappable row that also holds a switch does not expose the switch.
- On iOS a `Spinner` is one adjustable element with its value, and a swipe up or down steps it. `UIStepper` instead has two buttons, Increment and Decrement, without a value. Android has no stepper.
- On Android a `Pagination` is one adjustable element, "Page, 2 of 5", just like `UIPageControl` on iOS. Compose has no page dots. The bridge reads it through JavaFX's stock `PaginationSkin`, so a `Pagination` with another skin is not read.
- On Android the title of a `TopAppBar` is a heading, like the title of a `UINavigationBar` on iOS. Compose does not mark it as a heading.
- On Android a wheel is a `NumberPicker`, "Hour, 9", as in the pickers of the older Android Views. Compose's wheel is a `SeekBar`, "Select hour, 9 o'clock".
- Tabs, segments, and the rows of a list do not announce their position, such as "Tab 2 of 3", on either platform yet. UIKit has no public way to announce it for a flat element. Android needs the list or group as a node of its own, which the bridge does not have yet.
- On Android a slider has the scroll steps, and its value is the state description. It does not have Compose's `ACTION_SET_PROGRESS` and range info.
- A snackbar announces its message, as a polite live region on Android and as an announcement on iOS. It does not have Compose's dismiss action and pane title "Alert". It goes away by itself, and its action button can be reached.
- On Android the drag handle of a sheet is a button. It reads "Expand sheet" below the largest detent and "Close sheet" at the largest detent. Compose's handle has expand, collapse, and dismiss actions instead. On iOS the handle is UIKit's "Sheet grabber" with the detent as its value, "Half screen" or "Full screen", and a double tap does the same.
- On iOS a sheet has no full-screen "dismiss popup" elements, while UIKit puts two of them around it. VoiceOver's two-finger scrub closes the sheet, and a dismiss element before the sheet would be the first element reached by a swipe.
- On iOS the weekday headers of a calendar are seven elements, as in Compose. `UICalendarView` has none and says the weekday only in the label of each day.
- On both platforms the problem of a text field is read as the text after the field. Compose puts it into the field's error, "Invalid input". UIKit has no equivalent.
- On iOS a new sheet, dialog, menu, or page does not announce a title, as in UIKit, and VoiceOver goes to its first element. On Android TalkBack announces its title. Without a title, it announces Compose's pane title "Dialog", "Bottom Sheet", "Navigation menu", or "Pop-Up Window". A side sheet without a title shares its pane title with the navigation drawer.
- An open menu or popover has a "Dismiss popup" element that is read last. This is also the case on Android, where Compose has no such element. On iOS VoiceOver's two-finger scrub closes it too.
- On both platforms, static text has no action, and progress is read as a percentage in the locale's format.

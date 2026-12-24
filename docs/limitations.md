# Limitations

MobileFX does not support everything that a native app can do, and some things behave differently than in a native app. The known limitations are listed below.

## Controls and text

**Images.** There is no separate image loader. The `Image` class of JavaFX can load a URL on a background thread. Setting a requested width and height decodes a large photo at the size it is shown at, which saves memory. Caching images, in memory or in `MobilePlatform.getCacheDirectory()`, is up to the app.

On devices the supported formats are PNG, JPEG, GIF, and BMP, which are the built-in loaders of JavaFX. The ImageIO and AWT fallback of the desktop is not available.

**Forms.** There is no validation framework. The app checks the text in a listener or when the form is sent, and calls `FormField.setProblem` to show a problem below the field or to clear it.

**Right-to-left languages.** These have not been tested yet. JavaFX mirrors a scene with a right-to-left node orientation, but the controls of `mobilefx-controls` have not been checked that way.

**Tables.** `TableView` and `TreeView` are styled but keep the skins of JavaFX, and `TreeTableView` is not styled. On a phone they scroll with the stock pan of JavaFX, without the fling, bounce, and stretch of lists and scroll panes.

**Text size.** Text with a `TextRole` follows the text size of the system, which is Dynamic Type on iOS and the font scale on Android. The layouts were checked up to xxxLarge on iOS and the largest setting on Android. At these sizes they make room for the text like the layouts in Compose. For example, the title of the top app bar takes up to two lines, the navigation rail gets wider, and the buttons of a dialog stack. At the larger accessibility sizes of iOS the text grows, but not every layout follows yet.

**Emoji and other scripts on Android.** Emoji and characters that are missing in the font of the app, such as Chinese or Japanese, come from the fonts of Android. How some of them are shown depends on the Android version:

| | Android 12 and later | Android 9 to 11 |
|---|---|---|
| Emoji made of several emoji, such as a family, a skin tone, a flag, or a keycap | shown as one emoji | the parts are shown side by side |
| Scripts that join or reorder letters, such as Arabic, Hebrew, Thai, or Devanagari | laid out by the text shaper of Android | drawn one character at a time. The order is right, but the letters are not joined, and marks may be misplaced |

## System

**Background.** The app only runs while it is on the screen. There is no background service or background fetch. iOS suspends the app soon after the user leaves it, and Android may stop it.

**Screen readers.** The support is not complete. VoiceOver and TalkBack can read and use the controls of the scene. However, they can't scroll a list or a scroll pane to rows that are off the screen, and a row does not announce its position in the list. [Screen reader deviations](#screen-reader-deviations-from-native) lists the other differences.

**Web pages.** The web module of JavaFX is not built for the phones. `mobilefx-host` has a `WebView` that shows the web view of the platform instead, which is WKWebView on iOS and `android.webkit.WebView` on Android. `MobilePlatform.openUrl` opens a page in the browser.

The alert, confirm, and prompt dialogs of a web page show as an alert with the host of the page as the title. On Android the title is `<host> says` in English. The app can answer these dialogs with `WebView.setOnDialog`. On Android the question before leaving a page is always the built-in dialog of the web view, which follows the light or dark mode of the system rather than the one of the app.

## 3D on phones

JavaFX 3D works on the phones, but two settings have no effect:

- **Mipmaps.** Textures have no mipmaps, so a detailed texture on a distant surface can shimmer. A smaller texture helps. `MobileFxLauncher` marks the platform as embedded, and JavaFX then turns mipmaps off for the diffuse and self-illumination maps of a `PhongMaterial`.
- **Antialiasing.** A `SubScene` with `SceneAntialiasing.BALANCED` is drawn without antialiasing and logs a warning. JavaFX only turns it on if the GPU reports `GL_ARB_multisample`. The GPUs of phones do not report it.

## On the desktop

The controls and the code of the app fully work on the desktop JVM and in desktop images (the app compiled ahead of time into an executable). However, most services of the operating system are not available there. All of the calls still exist, so the app runs unchanged, and `isAvailable()` tells which services work. [Services](services.md) has the details for each service.

- The base of `mobilefx-platform` works. Settings and secure storage are kept in files, the directories are the ones of the system, and `openUrl` opens the browser. The getters for the device and the screen return empty or zero.
- `MobileSensors`, `MobileLocation`, `MobileCamera`, `MobileFiles`, `MobilePictures`, and `MobileBrowser` are not available. `isAvailable()` is false, and permissions are `DENIED`. A start returns false, and a future completes right away with an empty result or null. `MobileCamera.takePicture` fails with an `IllegalStateException`.
- `MobileNetwork` uses the JDK. The multicast switch does nothing, and the receive buffer is set on the socket.
- `MobileConnectivity` reads the network interfaces. `isAvailable()` is false, and the status is `CONNECTED` if any interface other than loopback is up, otherwise `DISCONNECTED`. Listeners are never called.
- `MobileBluetooth` in `mobilefx-incubator` is not available. The adapter is `UNSUPPORTED`, and the permission is `DENIED`. A scan and a connect fail right away with `UNAVAILABLE`.
- `MobileNotifications` in `mobilefx-incubator` shows nothing. `isAvailable()` is false, scheduling a notification fails with `UNAVAILABLE`, and nothing is pending.
- `CameraView`, `WebView`, `MediaView`, and `MapView` show a transparent placeholder. A `WebView` fails every load with `LOAD_FAILED`, and the calls for scripts and web data complete exceptionally. A `MediaPlayer` fails with `OPERATION_UNSUPPORTED` right after it is created.

Apps that also run on the desktop can check `isAvailable()` before they offer a feature, or use alternatives such as the JavaFX `FileChooser` or `MobilePlatform.openUrl`. Later releases may add fallbacks for some of these services.

## Screen reader deviations from native

The screen reader support of `mobilefx-host` reads the controls like UIKit on iOS and like Compose Material 3 on Android. The differences below exist where one behavior for both platforms was simpler, or where the older Android Views have a simpler behavior.

**Rows and values**

- On Android a settings row that is not tappable and has one switch or checkbox is a single element, "Wi-Fi, switch, on". Compose reads a `ListItem` with a bare `Switch` as two elements. However, a settings cell on iOS, a toggleable `ListItem` in Compose, and a `SwitchPreference` in Android Views are also one element.
- On both platforms, a tappable row that also has a switch does not expose the switch.
- On iOS a `Spinner` is one adjustable element with a value, and a swipe up or down changes the value. `UIStepper` has two buttons without a value, Increment and Decrement. Android has no stepper.
- On Android a `Pagination` is one adjustable element, "Page, 2 of 5", similar to `UIPageControl` on iOS. Compose has no page dots. This only works with the stock `PaginationSkin` of JavaFX, so a `Pagination` with another skin is not read.
- On Android a wheel is a `NumberPicker`, "Hour, 9", as in the pickers of the older Android Views. The wheel in Compose is a `SeekBar`, "Select hour, 9 o'clock".
- On Android a slider has the scroll steps, and the value is the state description. The `ACTION_SET_PROGRESS` and range info from Compose are missing.
- On both platforms, static text has no action, and progress is read as a percentage in the format of the locale.
- On both platforms, the problem of a text field is read as the text after the field. Compose reports it as the error of the field, "Invalid input". UIKit has no equivalent.

**Headings and positions**

- On Android the title of a `TopAppBar` is a heading, like the title of a `UINavigationBar` on iOS. Compose does not mark the title as a heading.
- Tabs, segments, and the rows of a list do not announce a position such as "Tab 2 of 3" on either platform yet. UIKit has no public way to announce the position of a flat element. Android needs a separate node for the list or group. This node does not exist yet.
- On iOS the weekday headers of a calendar are seven elements, as in Compose. `UICalendarView` has none and only says the weekday in the label of each day.

**Sheets, dialogs, menus, and snackbars**

- On iOS a new sheet, dialog, menu, or page does not announce a title, and VoiceOver goes to the first element, as in UIKit. On Android TalkBack announces the title. Without a title, TalkBack announces the pane title from Compose: "Dialog", "Bottom Sheet", "Navigation menu", or "Pop-Up Window". A side sheet without a title uses the pane title of the navigation drawer.
- On Android the drag handle of a sheet is a button. It reads "Expand sheet" below the largest detent and "Close sheet" at the largest detent. The handle in Compose has expand, collapse, and dismiss actions instead.
- On iOS the drag handle of a sheet is the "Sheet grabber" from UIKit with the detent as the value, "Half screen" or "Full screen". A double tap works the same as on Android.
- On iOS a sheet has no full-screen "dismiss popup" elements, while UIKit puts two of them around the sheet. A dismiss element before the sheet would be the first element reached by a swipe. The two-finger scrub of VoiceOver closes the sheet.
- An open menu or popover has a "Dismiss popup" element that is read last. This is also the case on Android, where Compose has no such element. On iOS the two-finger scrub also closes the menu or popover.
- A snackbar announces the message, as a polite live region on Android and as an announcement on iOS. The dismiss action and the pane title "Alert" from Compose are missing. The snackbar goes away automatically, and screen readers can reach the action button.

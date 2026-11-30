# Limitations

Some of what an app may expect is not part of this library, and a few things behave differently from a native app.

There is no image loader. JavaFX's `Image` loads a URL on a thread of its own with background loading, and a requested width and height decode a large photo at the size it is shown at, which keeps the memory down. On devices the supported image formats are the built-in JavaFX loaders (PNG, JPEG, GIF and BMP), and the ImageIO and AWT fallback of the desktop is not available. A cache, in memory or in `MobilePlatform.getCacheDirectory()`, is the app's.

Forms have no validation framework. `FormField` shows a problem below its field with `setProblem`, and the app checks the text in a listener of the field's text or when the form is sent, and sets or clears the problem from there.

Right-to-left languages have not been looked at. JavaFX mirrors a scene with the node orientation right to left, but the controls of `mobilefx-controls` have not been checked that way.

The bridge to the screen reader is not complete. VoiceOver and TalkBack read the controls of the scene and act on them (see [the screen reader deviations](#screen-reader-deviations-from-native) below), but they cannot scroll a list or a scroll pane on to rows beyond the screen, and a list's row does not say its place in the list.

The app runs while it is on the screen. There is no background service or background fetch. iOS suspends the app soon after the user left it, and Android may stop it.

JavaFX's web module is not built for the phones. `mobilefx-web` has a `WebView` on the platform's own, WKWebView on iOS and Android's WebView, and `MobilePlatform.openUrl` opens a page in the browser. A web page's alert, confirm and prompt show an alert titled with its host, on Android as "<host> says" in English, unless the app answers them through `WebView.setOnDialog`. On Android the question before a page is left stays WebView's own, which follows the system's light or dark, not the app's.

The text follows the system's text size, Dynamic Type on iOS and the font scale on Android, as far as it takes a `TextRole`. The layouts are checked up to iOS's xxxLarge and Android's largest setting, where they make room for the text as Compose's do: the top app bar's title takes up to two lines, the navigation rail widens and a dialog's buttons stack; at iOS's larger accessibility sizes the text grows, but not every layout follows yet.

On Android, emoji and the characters that the app's font lacks, such as Chinese or Japanese, come from Android's own fonts. An emoji made of several, such as a family, a skin tone, a flag or a keycap, is one emoji from Android 12 on and shows its parts side by side on Android 9 to 11. Scripts that join or reorder their letters, such as Arabic, Hebrew, Thai or Devanagari, are laid out by Android's own shaper from Android 12 on. On Android 9 to 11 they are drawn a character at a time, in the right order but with their letters unjoined and marks that may sit off.

`TableView` and `TreeView` are styled but keep JavaFX's own skins, and `TreeTableView` is not styled. On a phone they move with the stock pan of a touch screen, without the fling, the bounce and the stretch that lists and scroll panes have.

## On the desktop

The desktop JVM and the desktop images run the controls and the app's own code in full, but the modules that reach for the operating system have nothing behind them there. Every call exists, so an app runs unchanged, and `isAvailable()` tells which services work. [Services](services.md) has the detail per service.

- `mobile-platform` works: settings and secure storage are files, the directories are the system's, `openUrl` opens the desktop's browser, and the device and screen getters are empty or zero.
- `mobile-sensors`, `mobile-location`, `mobile-camera`, `mobile-files`, `mobile-pictures` and `mobile-browser` are not available: `isAvailable()` is false, a permission where there is one is `DENIED`, and a start returns false or a future completes at once, empty or with null. `MobileCamera.takeStill` fails with an `IllegalStateException`.
- `mobile-network` goes through the JDK: the multicast switch does nothing and the receive buffer is set on the socket.
- `mobilefx-camera`, `mobilefx-web`, `mobilefx-media` and `mobilefx-maps` show a transparent placeholder. A `WebView` fails every load with `LOAD_FAILED` and its scripts and web data complete exceptionally, and a `MediaPlayer` fails with `OPERATION_UNSUPPORTED` right after it is created.

An app guards a feature with `isAvailable()` or uses JavaFX's own `FileChooser` or `MobilePlatform.openUrl` on the desktop. Fallbacks for some of these may come in later releases.

## Screen reader deviations from native

The screen reader bridge of `mobilefx-host` (`AccessibleTree` and `ScreenReader`) reads the controls of the scene as UIKit does on iOS and as Compose Material 3 does on Android. Where one behavior for both platforms was simpler, or the Views-era Android one was, it reads them differently:

- On Android a settings row that is not tappable and holds one switch or checkbox is one element, "Wi-Fi, switch, on", where Compose reads a `ListItem` with a bare `Switch` as two. A settings cell on iOS is one element, and so are Compose's toggleable `ListItem` and the Views `SwitchPreference`.
- A tappable row that also holds a switch does not expose the switch, on either platform.
- On iOS a `Spinner` is one adjustable element with its value, stepped by a swipe up or down, where `UIStepper` is two buttons, Increment and Decrement, without a value. Android has no stepper.
- On Android a `Pagination` is one adjustable element, "Page, 2 of 5", as `UIPageControl` is on iOS. Compose has no page dots. It is read through JavaFX's stock `PaginationSkin`, so a `Pagination` with another skin is not read.
- On Android the title of a `TopAppBar` is a heading, as the title of a `UINavigationBar` is on iOS. Compose marks no heading.
- On Android a wheel is a `NumberPicker`, "Hour, 9", as in the Views-era pickers, where Compose's wheel is a `SeekBar`, "Select hour, 9 o'clock".
- Tabs, segments and the rows of a list do not say their place, "Tab 2 of 3", on either platform yet. UIKit has no public way to say it for a flat element, and Android needs the list or group as a node of its own, which the bridge does not have yet.
- On Android a slider has the scroll steps and its value as the state description, without Compose's `ACTION_SET_PROGRESS` and range info.
- A snackbar announces its message, as a polite live region on Android and an announcement on iOS, without Compose's dismiss action and pane title "Alert". It goes away by itself and its action button can be reached.
- On Android the drag handle of a sheet is a button, "Expand sheet" below the largest detent and "Close sheet" there, where Compose's has expand, collapse and dismiss actions. On iOS it is UIKit's "Sheet grabber" with the detent as its value, "Half screen" or "Full screen", and a double tap does the same.
- A sheet on iOS has no full-screen "dismiss popup" elements, of which UIKit puts two around it. VoiceOver's two-finger scrub closes it, and a dismiss element before the sheet would be the first one a swipe reaches.
- On iOS the weekday headers of a calendar are seven elements, as in Compose, where `UICalendarView` has none and says the weekday only in the label of each day.
- The problem of a text field is read as the text after the field on both, where Compose puts it into the field's error, "Invalid input", and UIKit has none.
- A new sheet, dialog, menu or page says no title on iOS, as in UIKit, and VoiceOver goes to its first element. On Android TalkBack says its title, else Compose's pane title "Dialog", "Bottom Sheet", "Navigation menu" or "Pop-Up Window", which a side sheet without a title shares with the navigation drawer.
- An open menu or popover has a "Dismiss popup" element, read last, also on Android, where Compose has none. On iOS VoiceOver's two-finger scrub closes it too.
- Static text has no action and progress reads in the locale's percent on both.

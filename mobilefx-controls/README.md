# mobilefx-controls

This module has JavaFX controls that look and move like the controls of iOS and Android, both on the phones and on the desktop JVM. An app calls `MobileTheme.install()` once at the start. That call makes the iOS or the Android stylesheet the user-agent stylesheet of the whole application. The stock JavaFX controls, dialogs, and popups then get the platform's look without any app code, many of them through skins from this library. Where JavaFX has no control, the library brings its own, for example a shell with tabs and a page stack, sheets, pickers, rows, and a few more. The stylesheets are compiled from `mobilefx-styles`, whose README describes the color tokens and how to brand them.

The platform comes from `MobileOs.family()`. On a phone it is the phone's system. On the desktop it is Android unless `-Dmobilefx.style=ios` is set. `MobileTheme.setPlatform` switches the stylesheet live, also on a phone, for example to preview the other platform. Two things always follow the phone and are read once at the start. These are the shell's swipe back from the left edge, which only an iPhone has, and the keyboard's motion (UIKit's spring or Android's curve).

`MobileTheme.appearanceProperty()` (system, light, or dark) becomes the color scheme of each scene. `MobileTheme.animationsProperty()` (system, full, reduced, cross-fade, or off) becomes its reduced motion, and every animation of the library follows it:

- Reduced is iOS's Reduce Motion as measured on iOS 27. Pages, sheets, and the rest still slide, and only what stretches, zooms, or overshoots stops doing so. The knob of a switch slides without its stretch, the indicator of a segmented control fades in at the new segment, and an alert fades in without its zoom.
- Cross-fade adds iOS's Prefer Cross-Fade Transitions. Pages and sheets fade instead of sliding, but a finger can still drag them.
- Off is Android's Remove animations, so everything changes at once.

With the system setting, both properties follow the OS. The system's reduced motion then means reduced or cross-fade on iOS and off on Android. The stylesheets follow `:motion-reduced` (also set with cross-fade), `:motion-cross-fade`, and `:motion-off`. The theme sets them on the root of each scene. On the phones, JavaFX's Glass reports neither the appearance nor reduced motion. So the app passes the properties of _MobileFx_ from `mobilefx-host` to the `SystemServices.setSystem...` methods before `install()` and before the first scene. _MobileApplication_ in `mobilefx-host` does that, along with the keyboard, the back action, and the app state. On the desktop it only installs the theme:

```java
public class HelloApp implements MobileApplication {

    public static void main(String[] args) {
        MobileFxLauncher.launch(new HelloApp(), args);
    }

    @Override
    public void start(MobileRoot root) {
        var count = new Label("No taps yet");
        var tap = new Button("Tap");
        tap.setOnAction(event -> count.setText("Taps: " + ++taps));
        var reset = new Button("Reset");
        reset.setOnAction(event -> SceneDialog.confirm(reset, "Reset?", "The count starts over.", () -> {
            taps = 0;
            count.setText("No taps yet");
        }));
        var shell = new Shell();
        shell.addTab("Hello", Icons.CHECK, new Page("Hello", new VBox(16, count, tap, reset)));
        shell.addTab("About", Icons.SEARCH, new Page("About", new Label("A shell with two tabs")));
        root.setContent(shell);
    }

    private int taps;

}
```

`setSystemAppearance` passes the app's appearance on to the system. That way the icons of Android's status and navigation bars stay dark on a light app, even when the system is dark. The status bar on iOS follows the app by itself, and there the call also switches the keyboard and the system's sheets. _MobileApplication_ in `mobilefx-host` wires it to `MobilePlatform.setAppearance` on both systems. The safe area given to `setSystemSafeArea` keeps a _Shell_ without its own safe area, and the menus on a _MobileRoot_, clear of the status bar, a cutout, and the home indicator or navigation bar.

`setSystemTouchSamples` passes the system's touch samples to the controls, with the time and the unrounded position of each sample. JavaFX's mouse events do not have these. A _WheelPicker_, a scrolling page or list, a _Carousel_, the swipe between tabs, a drawer or side sheet, a _SwipeRow_, and the swipe back use these samples to compute the speed of a release the way the platform does. Without them they fall back to the time their handlers run, which comes in bunches while the FX thread is busy.

An editable _Spinner_ and a _DatePicker_ choose the keyboard type for their text. They set an `InputTraits.KeyboardType` through `InputTraits.setKeyboard`, and the host in `mobilefx-host` reads it when the node gets the focus. A spinner of integers gets digits, a spinner of doubles adds the decimal separator, and a negative minimum adds a sign. A date gets its digits and separators. An app sets the keys the same way for its own fields, and it sets the rest of a field's keyboard through `InputTraits` as well:

- `setKeyboardAccessory` adds or removes iOS's bar with Done over the keyboard.
- `setReturnKey` sets the return key. The key always fires the field's action, and with `NEXT` it also moves the focus to the next field with the keyboard up.
- `setAutocorrect` and `setCapitalization` set the corrections and the capitalization.
- `setContentType` sets what the system fills in from the user's passwords, contact card, and messages.

On Android the fields with a content type on one page, sheet, or dialog make up a single form for the autofill service. The service fills in a saved username and password together. It offers to save them after the return key of the last field, or when the form goes away. iOS offers saved passwords only to an app that has the associated domains entitlement of its website, and the app has to set that up itself.

On Android a date gets the text keyboard, because the date keypad on Samsung's phones has only digits and no separator. iOS has no date pad, so there a date gets the numbers page of the full keyboard. The keyboard type only limits which keys are offered. The editor of a spinner of integers or doubles also rejects other characters from a hardware keyboard or a paste, with or without a host. A date picker's field accepts any text.

The keyboard comes up for a tap on a field, for the Next key, and for `InputTraits.showKeyboard`, but never for focus alone. On iOS a drag that starts to scroll a _ScrollPane_ or a _ListView_ puts the keyboard down. The field gives its focus to the root of the scene and keeps its text. That is SwiftUI's default since iOS 16. UIKit's default keeps the keyboard up. On Android the keyboard stays up, as with Compose's scrolling. `InputTraits.setKeyboardDismissMode` sets this per container, modeled on UIKit's keyboardDismissMode, with `NONE`, `ON_DRAG`, or `INTERACTIVE`. With `INTERACTIVE`:

- On iOS the keyboard follows a finger that drags into it, and on release it goes down or back up, as in a messenger. This goes through `SystemServices.setSystemKeyboardHandover`.
- On Android a drag down closes the keyboard before the content scrolls, and a drag up at the end of the content opens it again, as with Compose's imeNestedScroll. This goes through `SystemServices.setSystemKeyboardScroll`. Before Android 11 the keyboard goes down as with `ON_DRAG`.

A sheet, a side sheet, and a dialog hand the focus back when they close. In the Android theme the keyboard stays down, and a tap on the field brings it up again, which is how Android leaves it after a dismissed sheet. In the iOS theme the field gets back the keyboard it had before. Both go through `SystemServices.setOnShowKeyboard` and `setSystemKeyboardOwner`.

`setSystemDateTimePatterns` passes UIKit's date and time patterns to the controls. They differ from the JDK's CLDR in places. For example, the medium date of English in Austria is "14.10.2026" on the iPhone and "14 Oct 2026" in the JDK. An iOS _DatePicker_ shows its date in that pattern, and a _WheelDatePicker_ and a _TimePicker_ order their wheels by it. `MobilePlatform.getDateTimePattern` in `mobilefx-platform` reads the pattern from NSDateFormatter. On Android it returns null, and the controls use CLDR like the JDK.

The root of each scene carries `:ios` or `:android` for the app's own rules. It also carries `:dark` while the theme draws dark, and `MobileTheme.darkProperty()` tells the app's code the same. With the system setting, that value comes from the source given to `setSystemDark` or from the desktop's platform preferences. An app that sets a theme's stylesheet itself, without `install()`, calls `MobileTheme.loadFonts()` before its first scene. This loads Roboto for the Android theme, because JavaFX on Android only finds the regular weight.

The icons in the snippets come from the `Icons` enum. These are line icons. `create()` returns a node in the theme's colors and size, which is 24x24 unless a rule for `.icon` sets another. Every control takes an _Icon_, the interface implemented by the enum. An app passes its own icons the same way, usually from its own enum with a screen reader text and a `create()` that draws in the same 24x24 box. `Icon.ofPath(name, text, svgPath)` creates an icon from a path in the 24x24 box and draws it as the enum does, with the style classes `icon` and `icon-<name>`. `example-sampler` shows every control below in both themes, and its `Samples` has more examples.

The controls size their text by the role it plays, using a `TextRole` such as `BODY`, `SUBHEADLINE`, `TITLE_LARGE`, or `LARGE_TITLE`. Each role gets the platform's size for it, scaled with the system's text size. mobilefx-host passes that text size on. An app's own text takes a role the same way. The app's own px sizes and `setFont` calls do not follow the system's text size. The role sets only the size. The color and weight of a secondary text or a title come from the app's own rules.

```java
TextRole.SUBHEADLINE.apply(subtitle);
```

`MobileTheme.setAccent(color)` restyles the accent from one seed color, and `null` restores the stock colors. On Android the seed becomes a Material 3 scheme, and on iOS it becomes the tint. [mobilefx-styles](../mobilefx-styles/README.md#theming) describes how the seed is applied and lists the color roles.

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

The [CSS reference](docs/css-reference.md) lists the library's CSS properties (`-mobile-...`) and the color tokens of the themes (`-color-...`). A test regenerates it.

## Contents

- [Which one do I use](#which-one-do-i-use)
- [Navigation](docs/controls/navigation.md): [MobileRoot](docs/controls/navigation.md#mobileroot), [Shell](docs/controls/navigation.md#shell), [Page](docs/controls/navigation.md#page), [OrientationLock](docs/controls/navigation.md#orientationlock), [ListDetailPage](docs/controls/navigation.md#listdetailpage), [LicensesPage](docs/controls/navigation.md#licensespage), [TopAppBar](docs/controls/navigation.md#topappbar), [Tabs in a page](docs/controls/navigation.md#tabs-in-a-page), [NavigationDrawer](docs/controls/navigation.md#navigationdrawer), [SideSheet](docs/controls/navigation.md#sidesheet), [BottomAppBar](docs/controls/navigation.md#bottomappbar), [FloatingToolbar](docs/controls/navigation.md#floatingtoolbar), [FloatingActionButton](docs/controls/navigation.md#floatingactionbutton)
- [Buttons and cards](docs/controls/buttons-and-cards.md): [Button and ToggleButton](docs/controls/buttons-and-cards.md#button-and-togglebutton), [IconButton](docs/controls/buttons-and-cards.md#iconbutton), [Cards](docs/controls/buttons-and-cards.md#cards)
- [Overlays](docs/controls/overlays.md): [BottomSheet](docs/controls/overlays.md#bottomsheet), [ActionSheet](docs/controls/overlays.md#actionsheet), [SceneDialog](docs/controls/overlays.md#scenedialog), [Popover](docs/controls/overlays.md#popover), [Snackbar](docs/controls/overlays.md#snackbar), [PhotoViewer](docs/controls/overlays.md#photoviewer)
- [Inputs](docs/controls/inputs.md): [Text fields](docs/controls/inputs.md#text-fields), [OnScreenKeyboard](docs/controls/inputs.md#onscreenkeyboard), [FormField](docs/controls/inputs.md#formfield), [OneTimeCodeField](docs/controls/inputs.md#onetimecodefield), [Input masks](docs/controls/inputs.md#input-masks), [SearchBar](docs/controls/inputs.md#searchbar), [Switch](docs/controls/inputs.md#switch), [Slider](docs/controls/inputs.md#slider), [RangeSlider](docs/controls/inputs.md#rangeslider), [Joystick](docs/controls/inputs.md#joystick), [Spinner](docs/controls/inputs.md#spinner), [SegmentedControl](docs/controls/inputs.md#segmentedcontrol), [Chips](docs/controls/inputs.md#chips)
- [Pickers](docs/controls/pickers.md): [WheelPicker](docs/controls/pickers.md#wheelpicker), [TimePicker](docs/controls/pickers.md#timepicker), [WheelDatePicker](docs/controls/pickers.md#wheeldatepicker), [CalendarView](docs/controls/pickers.md#calendarview), [DatePicker](docs/controls/pickers.md#datepicker), [ColorGridPicker](docs/controls/pickers.md#colorgridpicker)
- [Lists](docs/controls/lists.md): [ListItem](docs/controls/lists.md#listitem), [ListGroup](docs/controls/lists.md#listgroup), [ListSection](docs/controls/lists.md#listsection), [SectionIndex](docs/controls/lists.md#sectionindex), [SwipeRow](docs/controls/lists.md#swiperow), [PullToRefresh](docs/controls/lists.md#pulltorefresh), [ScrollPane and ListView](docs/controls/lists.md#scrollpane-and-listview), [Carousel](docs/controls/lists.md#carousel), [Pager](docs/controls/lists.md#pager), [ImageRegion](docs/controls/lists.md#imageregion), [Avatar](docs/controls/lists.md#avatar)
- [Feedback](docs/controls/feedback.md): [Progress](docs/controls/feedback.md#progress), [Skeleton](docs/controls/feedback.md#skeleton), [Tag](docs/controls/feedback.md#tag), [EmptyState](docs/controls/feedback.md#emptystate), [Tooltips](docs/controls/feedback.md#tooltips), [Ripple](docs/controls/feedback.md#ripple)
- [Menus and popups](docs/controls/menus-and-popups.md)
- [Gestures](docs/controls/gestures.md): [Target or area](docs/controls/gestures.md#target-or-area), [Tap and double tap](docs/controls/gestures.md#tap-and-double-tap), [Long press](docs/controls/gestures.md#long-press), [Swipe](docs/controls/gestures.md#swipe), [Pan](docs/controls/gestures.md#pan), [Pinch](docs/controls/gestures.md#pinch), [Drag](docs/controls/gestures.md#drag), [Constants](docs/controls/gestures.md#constants)
- [Languages](#languages), [FXML](#fxml), [Known differences](#known-differences), [Building blocks](#building-blocks), [Third-party code](#third-party-code)

## Which one do I use

A date or a time:

- `DatePicker` for a date in a field. A tap opens a `CalendarView` in a menu on iOS and Material 3's `DatePickerDialog` on Android.
- `CalendarView` for a month on the page itself, and `WheelDatePicker` for UIDatePicker's wheels in their iOS form.
- `TimePicker` for a time. It shows UIDatePicker's wheels on iOS, and on Android a field that opens `TimePickerDialog` with the clock dial.
- `DatePickerDialog` and `TimePickerDialog` also show on their own, for a date or a time without a field.

Something over the page:

- `SceneDialog` for a question that needs an answer before the app goes on. It has `alert`, `confirm`, `prompt`, and `choose`, or it shows an app's own `Dialog` or `Alert` through `show`.
- `ActionSheet` for a few actions on what the user just did. It is a popover from its button on iOS and a bottom sheet on Android.
- `BottomSheet` for more actions, choices with a check, or scrolling content. With detents it can also stop at part of its height.
- `Popover` for content that points at its control. At the compact width it becomes a bottom sheet.
- `SideSheet` for a panel at the end edge, and `NavigationDrawer` for the app's destinations at the start edge.
- A `MenuButton`, `ChoiceBox`, `ComboBox`, or `ContextMenu` for a short list from a control. These are drawn in the scene, and `Menus` does the same for an app's own menus.
- `Snackbar` for a short message about what just happened, with at most one action and nothing to answer.

The dialogs, sheets, popovers, and snackbars show with `show(from)` and go away with `hide()`, like JavaFX's popup windows. `showingProperty()` is false from the moment an overlay starts to leave. `onHidden` is called once the overlay is gone, after its exit motion, for example to drop what the sheet edited. A dialog closes with `close(ButtonType)` and reports the button to the callback of `show(from, onResult)`.

Switching what shows:

- `Shell` tabs for the app's top-level destinations, each with its own stack of pages.
- `TabPane` for sections within one page. It shows Material 3's tabs on Android. iOS has no tabs inside a page, so there it looks like a segmented control.
- `SegmentedControl` for one of a few values that changes what a page shows, for example a day, week, or month.
- `Pager` for full-width pages of the same kind that a finger swipes through, for example one plot per page, with a `PageIndicator`.

## Controls

Each picture shows iOS and Android, in light and dark, as the sampler draws them on an iPhone: iOS in SF, Android in the bundled Roboto.

### [Navigation](docs/controls/navigation.md)

![](docs/images/controls/selection--tabs.png)

MobileRoot, Shell, Page, OrientationLock, ListDetailPage, LicensesPage, TopAppBar, tabs in a page, NavigationDrawer, SideSheet, BottomAppBar, FloatingToolbar, and FloatingActionButton.

### [Buttons and cards](docs/controls/buttons-and-cards.md)

![](docs/images/controls/buttons--button-styles.png)

Button and ToggleButton, IconButton, Card and CardGrid.

### [Overlays](docs/controls/overlays.md)

![](docs/images/controls/dialogs-and-snackbars--sheets.png)

BottomSheet, ActionSheet, SceneDialog, Popover, Snackbar and PhotoViewer.

### [Inputs](docs/controls/inputs.md)

![](docs/images/controls/text-fields--fields.png)

Text fields, OnScreenKeyboard, FormField, OneTimeCodeField, input masks, SearchBar, Switch, Slider, RangeSlider, Joystick, Spinner, SegmentedControl and chips.

### [Pickers](docs/controls/pickers.md)

![](docs/images/controls/pickers--wheel-pickers.png)

WheelPicker, TimePicker, WheelDatePicker, CalendarView, DatePicker and ColorGridPicker.

### [Lists](docs/controls/lists.md)

![](docs/images/controls/lists--disclosure-and-switch.png)

ListItem, ListGroup, ListSection, SectionIndex, SwipeRow, PullToRefresh, ScrollPane and ListView, Carousel, Pager, ImageRegion and Avatar.

### [Feedback](docs/controls/feedback.md)

![](docs/images/controls/progress-and-empty-states--progress-indicators.png)

ProgressBar and ProgressIndicator, Skeleton, Tag, EmptyState, tooltips and the ripple.

### [Menus and popups](docs/controls/menus-and-popups.md)

![](docs/images/controls/dialogs-and-snackbars--menus.png)

The menus of ChoiceBox, ComboBox, MenuButton, SplitMenuButton, and ContextMenu.

## Themes and appearance

`MobileTheme.install()` sets the iOS or the Android stylesheet as the user-agent stylesheet of the whole application. On a phone the theme matches the system. The desktop uses the Android theme unless `-Dmobilefx.style=ios` is set.

`MobileTheme.setPlatform` switches the theme at any time, also on a phone, for example to preview the other platform. Two things always follow the actual system and do not change: the swipe back from the left edge, which only exists on iOS, and the animation of the software keyboard.

The root of each scene has the pseudo-class `:ios` or `:android`, and `:dark` while the theme is dark, so custom stylesheets can have separate rules. In code, `MobileTheme.darkProperty()` tells whether the theme is dark.

An app that sets the stylesheet of a theme without `install()` has to call `MobileTheme.loadFonts()` before the first scene. This loads Roboto for the Android theme, because JavaFX on Android only finds the regular weight.

### Light, dark, and animations

`MobileTheme.appearanceProperty()` selects the light or dark appearance and is `SYSTEM` by default. `MobileTheme.animationsProperty()` selects the level of the animations for the whole library:

| Level | Effect |
|---|---|
| `SYSTEM` | Follows the setting of the phone. Reduced motion then means `REDUCED` or `CROSS_FADE` on iOS and `OFF` on Android. |
| `FULL` | Everything moves. |
| `REDUCED` | Matches Reduce Motion as measured on iOS 27. Pages and sheets still slide, but nothing stretches, zooms, or overshoots. For example, an alert fades in without the zoom. |
| `CROSS_FADE` | Matches Prefer Cross-Fade Transitions on iOS. Pages and sheets also fade instead of sliding, but a finger can still drag them. |
| `OFF` | Matches Remove animations on Android. Everything changes immediately, and only the progress indicators keep running. |

Stylesheets can use the pseudo-classes `:motion-reduced`, which is also set for `CROSS_FADE`, `:motion-cross-fade`, and `:motion-off` on the root of each scene.

### Accent color

`MobileTheme.setAccent(color)` changes the accent color of the app, and `null` restores the default colors. On Android the color becomes the seed of a Material 3 scheme, and on iOS it becomes the tint:

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

[mobilefx-styles](../mobilefx-styles/README.md#theming) describes the details and lists the color roles. The [CSS reference](docs/css-reference.md) lists the CSS properties of the library (`-mobile-...`) and the color tokens of the themes (`-color-...`). It is generated by a test.

## System settings of the phone

JavaFX does not report everything that the controls need to know about a phone, such as dark mode or reduced motion. _MobileApplication_ in `mobilefx-host` passes these values to _SystemServices_, so apps don't need to do anything. A custom host has to call the methods of _SystemServices_ before `install()` and before the first scene:

- `setSystemDark`, `setSystemReducedMotion`, and `setSystemCrossFade` (iOS) provide the settings that are used for `SYSTEM`. `setSystemFontScale` provides the text size, and `setSystemShowPasswords` whether password fields show the last typed character.
- `setOnAppearanceChanged` passes the appearance of the app on to the system. On Android this keeps the icons of the status and navigation bars dark on a light app, even if the system is dark. On iOS it also changes the status bar, the keyboard, and the sheets of the system.
- `setSystemSafeArea` keeps a _Shell_ and the menus on a _MobileRoot_ clear of the status bar, the display cutout, and the home indicator or navigation bar. A _Shell_ with a separate safe area does not use it.
- `setSystemTouchSamples` provides the time and the unrounded position of each touch sample, which are missing in the mouse events of JavaFX. The controls need them to compute the speed of a finger like the platform does. Without the samples they use the time when the event handler runs, which is less accurate while the FX thread is busy.
- `setOnShowKeyboard`, `setSystemKeyboardOwner`, `setSystemKeyboardHandover` (iOS), and `setSystemKeyboardScroll` (Android 11 and later) let the controls open and move the keyboard of the system, as described in [Software keyboard](#software-keyboard).
- `setSystemDateTimePatterns` provides the date and time patterns of UIKit, which differ from the JDK in a few places. For example, the medium date for English in Austria is "14.10.2026" on the iPhone and "14 Oct 2026" in the JDK. On iOS the _DatePicker_ uses the pattern for the date, and _WheelDatePicker_ and _TimePicker_ use it for the order of the wheels. The patterns come from `MobilePlatform.getDateTimePattern`, which returns null on Android. The controls then use the patterns of the JDK.
- `setOnPlayHaptic`, `setOnOrientationLockChanged`, `setOnKeepScreenOnChanged`, and `setOnStatusBarHiddenChanged` pass requests of the controls on to the phone.

## Software keyboard

This section is about the keyboard of the system on Android and iOS. The [OnScreenKeyboard](docs/controls/inputs.md#onscreenkeyboard) for the desktop and kiosk mode is drawn by JavaFX.

### Settings of a field

_InputTraits_ has the keyboard settings of a node. The host reads them when the node gets the focus:

- `setKeyboard` selects the type of keyboard, such as digits, email, or phone.
- `setKeyboardDoneBar` adds or removes the bar with Done above the keyboard on iOS.
- `setReturnKey` sets the return key. The key fires the action of the field, and `NEXT` also moves the focus to the next field while the keyboard stays open. In a text area the key adds a new line, unless a return key such as `SEND` is set.
- `setAutocorrect` and `setCapitalization` control the corrections and the capitalization.
- `setContentType` tells the system what it can fill in from the passwords, the contact card, and the messages of the user.

Some controls select a keyboard automatically. An editable _Spinner_ uses digits for integers, adds the decimal separator for doubles, and adds a sign if the minimum is negative. A _DatePicker_ uses digits and the separators of a date. The date keyboard is different on each platform:

- iOS: the numbers page of the full keyboard, because there is no keypad for dates
- Android: the text keyboard, because the date keypad on Samsung phones has no separator

The keyboard type only changes the keys and does not validate the text. A _Spinner_ of integers or doubles also rejects other characters from a hardware keyboard or a paste, while the field of a _DatePicker_ accepts any text.

### Passwords and autofill

On Android, all fields with a content type on the same page, sheet, or dialog are a single form for the autofill service. This way the service fills in the username and the password together. It offers to save them after the return key of the last field, or when the form is closed.

iOS only offers saved passwords to apps with the associated domains entitlement for their website. The app has to set this up.

### Opening and closing

The keyboard opens when the user taps on a field or presses the Next key, and when the app calls `InputTraits.showKeyboard`. It does not open for focus alone.

`InputTraits.setKeyboardDismissMode` sets what happens to the keyboard when the user scrolls a _ScrollPane_ or a _ListView_. It is modeled on keyboardDismissMode in UIKit:

- `NONE`: the keyboard stays open. This is the default on Android, as in Compose.
- `ON_DRAG`: the keyboard closes when a drag starts to scroll. The focus moves to the root of the scene, and the field keeps the text. This is the default on iOS, as in SwiftUI since iOS 16, while UIKit keeps the keyboard open.
- `INTERACTIVE` on iOS: the keyboard follows a finger that drags into it. On release it either closes or opens again, as in a messenger.
- `INTERACTIVE` on Android: a drag down closes the keyboard before the content scrolls, and a drag up at the end of the content opens it again, like imeNestedScroll in Compose. Before Android 11 it works like `ON_DRAG`.

When a sheet, a side sheet, or a dialog closes, the focus returns to the previous field. On iOS the keyboard opens again if it was open before. On Android it stays closed until the user taps on the field, as in native apps.

## Icons and text sizes

_Icons_ is an enum with the built-in line icons. `create()` returns a node with the colors and the size of the theme, which is 24x24 unless a CSS rule for `.icon` changes it.

All controls accept an _Icon_, which is the interface implemented by _Icons_. Apps can add icons the same way, typically with an enum that provides a text for screen readers and draws in the same 24x24 box. `Icon.ofPath(name, text, svgPath)` creates an icon from an SVG path and adds the style classes `icon` and `icon-<name>`.

_TextRole_ sets the size of a text by the role, such as `BODY`, `SUBHEADLINE`, `TITLE_LARGE`, or `LARGE_TITLE`. Each role has a size for each platform and follows the text size setting of the phone. All controls use these roles, and apps can use them as well:

```java
TextRole.SUBHEADLINE.apply(subtitle);
```

Sizes set in px or with `setFont` do not follow the text size of the phone. The role also sets the weight if it is not regular. Colors and other weights are up to the app.

## Languages

Some controls have built-in texts, such as the cancel button of an action sheet, the edit menu of a text field, and what a screen reader says for an icon button or a sheet's grabber. These come from the resource bundle `us/hebi/mobilefx/controls/Messages.properties` in the language of the default locale, which is the app's language. On a phone the platform's start sets that locale, and on the desktop `MobileFxLauncher` does. The library has English and 30 more languages, translated to match the wording of UIKit and Compose Material 3 on each platform. For any other language it falls back to English. Right-to-left languages are not among them yet.

An app can change a single text where the control has a setter for it, for example with `ActionSheet.setCancelText`, `SearchBar.setPromptText`, or `setAccessibleText`. To add a language, the app puts its own `Messages_<language>.properties` in the package `us/hebi/mobilefx/controls` on the class path, with every key of the English file.

An app declares its languages in the system property `mobile.app.languages`. It is a comma-separated list with the fallback first, such as `en,de`, and it is passed as a `-D` to the image build and to the JVM preview, as `examples/pom.xml` does. On a phone the platform's start picks the first of the phone's languages declared by the app, combined with the phone's region. If there is none, it uses the fallback. On the desktop `MobileFxLauncher` does the same. An app that declares nothing is in English, so an English-only app shows English words throughout. This also holds for apps without JavaFX. On a phone they get the app's language, or English when it declares none, not the phone's. Dates, times, and numbers follow the format locale instead, which stays the phone's. A native image only includes the locales in `-H:IncludeLocales`, so that list must contain the declared languages as well as the locales the app formats for.

## FXML

Every control has a no-argument constructor and plain bean properties, so FXML and SceneBuilder build them like the stock controls. The exception is `PullToRefresh`, which wraps the scroller passed to its constructor. The child elements of a container go to its default property. These are the actions of a `TopAppBar`, a `BottomAppBar`, or a `SearchBar`, the trailing node of a `ListItem`, the items of a `Carousel` or a `WheelPicker`, the pages of a `Pager`, the segments of a `SegmentedControl`, the avatars of an `AvatarGroup`, the content of a `MobileRoot`, a `SideSheet`, a `Popover`, or a `Skeleton`, the row of a `SwipeRow`, and the pane of a `SceneDialog`.

A button's action is `onAction` on the controller, and so is a snackbar's action together with its `actionText`. The close of an input chip is `onClose`, and the completion of a code field is `onComplete`. An icon is an `fx:constant` of `Icons` or of an app's own icon enum, as in `<icon><Icons fx:constant="REFRESH"/></icon>`.

The keyboard of a field is set on the field the same way as GridPane's constraints, as in `<TextField InputTraits.keyboard="NUMBER"/>`. The same goes for a list's reordering (`<ListView ListReorder.reorderable="true"/>`) and a control's menu preview (`Menus.preview`). These are static `setX(target, value)` methods, and `MobileFxml` covers them in a native image.

We write pages as code and page bodies as FXML. A _Page_ loads its file once and sets what `FXMLLoader` built as its content, and the shell's tabs stay `addTab` calls. The overlays are declared in the file like any other node, and the controller shows them with their `show` methods. They never show up where the file puts them.

In a native image, an app that loads the controls from FXML calls `MobileFxml.enableReflection()` once, for example in `main` or `start`. That call registers the public constructors and methods of the controls for reflection, so they need no metadata of their own. Without the call, none of this metadata is included. The library itself does not depend on `javafx-fxml`, so the app brings it.

`MobileFxml` registers only the library's own types. Everything else in a file is up to the app. That is the controller with its `@FXML` fields and handler methods, and the stock JavaFX types set by the file as values, such as an `Insets` for a padding, a `Pos` for an alignment, a `Color`, a `Duration`, or a `Font`. The reachability annotations cover this with an `@ReachableFxResources("*.fxml")` on the app class. It parses the files in the class's package at compile time (`**/*.fxml` also includes the subpackages) and registers what they build and their controllers. A reachable controller brings its `@FXML` members along, and the class of an `fx:constant` is registered as well, such as the app's icon enum in `<Icons fx:constant="REFRESH"/>`. Without the annotations, all of these go into a `reachability-metadata.json` under the app's `META-INF/native-image`.

```xml
<VBox xmlns:fx="http://javafx.com/fxml">
    <Button text="Add robot" onAction="#addRobot"/>
    <fx:define>
        <BottomSheet fx:id="addSheet" title="Add robot">
            <Label text="Scanning the network"/>
        </BottomSheet>
    </fx:define>
</VBox>
```

```java
class DevicesPage extends Page {

    DevicesPage(Shell shell) throws IOException {
        super("Devices");
        this.shell = shell;
        var loader = new FXMLLoader(DevicesPage.class.getResource("devices.fxml"));
        loader.setController(this);
        setContent(loader.load());
    }

    @FXML
    private void addRobot() {
        addSheet.show(shell);
    }

    @FXML
    private BottomSheet addSheet;
    private final Shell shell;

}
```

### Child elements, handlers, and icons

Overlays can be declared in the file like any other node. The controller opens them with `show`, and they never appear where they are declared.

The child elements of a control go to the default property:

| Control | Default property |
|---|---|
| `TopAppBar`, `BottomAppBar`, `SearchBar` | the actions |
| `ListItem` | the trailing node |
| `ListGroup` | the rows |
| `PhotoViewer` | the images |
| `Carousel`, `WheelPicker` | the items |
| `Pager` | the pages |
| `SegmentedControl` | the segments |
| `AvatarGroup` | the avatars |
| `MobileRoot`, `SideSheet`, `Popover`, `Skeleton` | the content |
| `SwipeRow` | the row |
| `SceneDialog` | the pane |

The handler of a button is `onAction`, and the same goes for a snackbar, together with `actionText`. An input chip has `onClose`, and a code field has `onComplete`. An icon is an `fx:constant` of `Icons` or of an icon enum in the app, as in `<icon><Icons fx:constant="REFRESH"/></icon>`.

Settings with a static `setX(target, value)` method are attributes of the target, like the constraints of a GridPane. Examples are `<TextField InputTraits.keyboardType="NUMBER"/>`, `<ListView ListReorder.reorderable="true"/>`, and `Menus.preview`.

### Native images

An app that uses the controls in FXML has to call `MobileFxml.enableReflection()` once, for example in `main` or `start`. This registers the public constructors and methods of the controls for reflection. Without the call, none of this metadata is included. The library does not depend on `javafx-fxml`, so the app has to add this dependency.

The call only covers the types of this library. The app has to register everything else in a file:

- the controller with the `@FXML` fields and handler methods
- the stock JavaFX types that are used as values, such as `Insets`, `Pos`, `Color`, `Duration`, and `Font`
- the class of an `fx:constant`, such as an icon enum of the app

The simplest way is the annotation `@ReachableFxResources("*.fxml")` on the app class. It parses the files in the package of the class at compile time and registers everything they use, including the controllers. `**/*.fxml` also includes the subpackages. Without the annotation, these types have to be listed in a `reachability-metadata.json` under `META-INF/native-image`.

## Known differences

What shows on a _MobileRoot_ is not a JavaFX window. An app that relied on the stock popups may notice that:

- A menu, list, calendar or tooltip stays inside its root. It cannot leave the window on the desktop.
- `isShowing()` of a `ContextMenu` or a `Tooltip` that shows in the scene stays false, and `menu.hide()` does not close it. The four window handlers run, but the `Menu.ON_SHOWING` family of events does not.
- A menu or list in the scene takes no focus, so it has no arrow keys and no Enter, and a menu taller than its room has no scroll arrows. Escape closes it.
- A submenu replaces the rows of its menu in place and opens no second popup.
- A tooltip in the scene takes the theme's font, not one set on the `Tooltip` by code.

Against the platforms:

- On iOS a menu closes with its open motion played backward, and a submenu replaces the rows without motion. On Android the tooltip appears without Material's fade.
- The long-press tooltip on iOS comes from the library. UIKit has none on an iPhone, and `-mobile-tooltips: false` on the root switches it off.
- On Android a triple tap selects the paragraph, which the EditText of Android 16 does not do.
- On iOS the calendar of a `DatePicker` opens and closes like a menu. UIKit's compact date picker shows it in a popover.
- On Android the section title of a menu comes from the library, as a caption like a list's section header. Material 3's menu has none.
- `Icons.MORE` is Material's three vertically stacked dots on both platforms. On iOS the dots of "more" lie side by side.

## Building blocks

The controls are built from public pieces that an app's own controls can use as well. `Gestures` gives a node tap, long press, and swipe with the `:active` state, a double tap with its point, a pan with one finger, and a pinch with two fingers or a trackpad. `Drag` follows one finger by its touch point, and `FingerScroller` is the finger scrolling used by the skins above.

- _Gestures_ adds a tap, double tap, long press, swipe, pan, or pinch to a node (see [Gestures](docs/controls/gestures.md)). It also sets the `:active` state.
- _Drag_ follows a single finger by the touch point.
- _FingerScroller_ is the finger scrolling used by the skins of this library.
- _Motion_ tells which animations a node should show. `isAnimated(node)` is whether there are animations at all, `isReduced(node)` whether stretches and zooms are left out, and `isCrossFade(node)` whether pages and sheets fade instead of sliding. The durations, curves, and springs of the skins are not public.
- _Spring_ and _SpringTransition_ move a value with a damped spring. The target can change during the animation without causing a jump.
- _PngWriter_ writes a JavaFX image as a PNG file, for example to share a snapshot. It does not need AWT, so it also works on the phones.

## Third-party code

The package-private classes `Hct`, `Cam16`, `HctSolver`, `ViewingConditions`, `TonalPalette`, `ColorUtils`, and `MathUtils` come from Google's [material-color-utilities](https://github.com/material-foundation/material-color-utilities/tree/dd62982dfdefdfc9232ce8d76e122fb1c6d188ae/java) (Apache License 2.0) at commit dd62982dfdefdfc9232ce8d76e122fb1c6d188ae. Each file keeps its license header. We changed the packages and imports and left out an Error Prone suppression.

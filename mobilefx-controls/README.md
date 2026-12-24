# mobilefx-controls

`mobilefx-controls` is a library of JavaFX controls that look and move like the native controls of iOS and Android. They work on the phones as well as on the desktop JVM.

The stock JavaFX controls, dialogs, and popups get the look of the platform without any changes to the app, in many cases with skins from this library. The library also adds controls that JavaFX does not have, such as a shell with tabs and a page stack, sheets, pickers, and rows. The stylesheets are compiled from [mobilefx-styles](../mobilefx-styles/README.md), which also describes the color tokens.

The snippet below shows an app with two tabs. _MobileApplication_ is part of `mobilefx-host`, which installs the theme and connects the controls to the phone:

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

Apps without `mobilefx-host` call `MobileTheme.install()` once at the start. `example-sampler` shows all controls in both themes, and the class _Samples_ in it has more code examples.

The snippets leave out the imports. The controls are in the package `us.hebi.mobilefx.controls`. Each service has a separate package, such as `us.hebi.mobile.settings` for _MobileSettings_ (see [Services](../docs/services.md)).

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
- [Themes and appearance](#themes-and-appearance), [System settings of the phone](#system-settings-of-the-phone), [Software keyboard](#software-keyboard), [Icons and text sizes](#icons-and-text-sizes), [Languages](#languages), [FXML](#fxml), [Known differences](#known-differences), [Building blocks](#building-blocks), [Third-party code](#third-party-code)

## Which one do I use

A date or a time:

- _DatePicker_ for a date in a field. On iOS a tap on the field opens a _CalendarView_ in a menu. On Android the calendar icon opens the _DatePickerDialog_ of Material 3.
- _CalendarView_ for a month directly on the page, and _WheelDatePicker_ for the wheels of UIDatePicker.
- _TimePicker_ for a time. It shows the wheels of UIDatePicker on iOS, and on Android a field that opens a _TimePickerDialog_ with a clock dial.
- _DatePickerDialog_ and _TimePickerDialog_ for a date or a time without a field.

Something over the page:

- _SceneDialog_ for a question that needs an answer before the app goes on. It has `alert`, `confirm`, `prompt`, and `choose`, and `show` also accepts an existing _Dialog_ or _Alert_.
- _ActionSheet_ for a few actions that follow from what the user just did. It is a popover at the button on iOS and a bottom sheet on Android.
- _BottomSheet_ for more actions, choices with a check mark, or scrolling content. With detents it can also rest at a part of the height.
- _Popover_ for content that points at a control. At the compact width it becomes a bottom sheet.
- _SideSheet_ for a panel at the end edge, and _NavigationDrawer_ for the destinations of the app at the start edge.
- _MenuButton_, _ChoiceBox_, _ComboBox_, or _ContextMenu_ for a short list at a control. The lists are drawn in the scene, and _Menus_ does the same for custom menus.
- _Snackbar_ for a short message about what just happened, with at most one action and nothing to answer.

The dialogs, sheets, popovers, and snackbars open with `show(from)` and close with `hide()`, like the popup windows in JavaFX. [Overlays](docs/controls/overlays.md) describes the node passed to `show` and the callbacks.

Switching what shows:

- _Shell_ tabs for the top-level destinations of the app. Each tab has a separate stack of pages.
- _TabPane_ for sections within one page. It shows the tabs of Material 3 on Android. iOS has no tabs inside a page, so there it looks like a segmented control.
- _SegmentedControl_ for one of a few values that changes what a page shows, for example a day, week, or month.
- _Pager_ for full-width pages of the same kind that users swipe through, for example one plot per page, with a _PageIndicator_.

## Controls

Each picture shows iOS and Android, in light and dark. The pictures were exported from the sampler on a PC, so the iOS theme does not show the SF font of an iPhone. The Android theme uses the bundled Roboto.

### [Navigation](docs/controls/navigation.md)

![](docs/images/controls/selection--tabs.png)

MobileRoot, Shell, Page, OrientationLock, ListDetailPage, LicensesPage, TopAppBar, tabs in a page, NavigationDrawer, SideSheet, BottomAppBar, FloatingToolbar, and FloatingActionButton.

### [Buttons and cards](docs/controls/buttons-and-cards.md)

![](docs/images/controls/buttons--button-styles.png)

Button and ToggleButton, IconButton, Card, and CardGrid.

### [Overlays](docs/controls/overlays.md)

![](docs/images/controls/dialogs-and-snackbars--sheets.png)

BottomSheet, ActionSheet, SceneDialog, Popover, Snackbar, and PhotoViewer.

### [Inputs](docs/controls/inputs.md)

![](docs/images/controls/text-fields--fields.png)

Text fields, OnScreenKeyboard, FormField, OneTimeCodeField, input masks, SearchBar, Switch, Slider, RangeSlider, Joystick, Spinner, SegmentedControl, and chips.

### [Pickers](docs/controls/pickers.md)

![](docs/images/controls/pickers--wheel-pickers.png)

WheelPicker, TimePicker, WheelDatePicker, CalendarView, DatePicker, and ColorGridPicker.

### [Lists](docs/controls/lists.md)

![](docs/images/controls/lists--disclosure-and-switch.png)

ListItem, ListGroup, ListSection, SectionIndex, SwipeRow, PullToRefresh, ScrollPane and ListView, Carousel, Pager, ImageRegion, and Avatar.

### [Feedback](docs/controls/feedback.md)

![](docs/images/controls/progress-and-empty-states--progress-indicators.png)

ProgressBar and ProgressIndicator, Skeleton, Tag, EmptyState, tooltips, and the ripple.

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

Some controls have built-in texts, such as the cancel button of an action sheet, the edit menu of a text field, and the descriptions for screen readers. The library includes English and 30 other languages, which match the wording of UIKit and Compose Material 3 on each platform. All other languages fall back to English. Right-to-left languages are not included yet.

A single text can be changed where the control has a setter for it, for example `ActionSheet.setCancelText`, `SearchBar.setPromptText`, or `setAccessibleText`. To add a language, put a file `Messages_<language>.properties` into the package `us/hebi/mobilefx/controls` on the class path. It needs every key of `Messages.properties`, which is the English file.

### Declaring the languages of an app

An app declares the languages in the system property `mobile.app.languages`. This is a comma-separated list with the fallback first, such as `en,de`. It is passed with `-D` to the build of the native image (the app compiled ahead of time) and to the JVM preview, as in `examples/pom.xml`. An app that does not declare any languages is in English.

The first language of the phone that the app has declared becomes the default locale, together with the region of the phone. If there is no match, the app uses the fallback. On the phones this happens when the platform starts, so it also works for apps without JavaFX. On the desktop it is done by `MobileFxLauncher`.

Dates, times, and numbers use the format locale, which always stays the one of the phone. Note that native images only include the locales in `-H:IncludeLocales`, so this list needs the declared languages as well as all locales that the app formats for.

## FXML

The controls can be used in FXML and SceneBuilder like the stock controls. They have a constructor without arguments and regular bean properties. The exceptions are _PullToRefresh_, which wraps the scrolling node passed to the constructor, and _Page_, _ListDetailPage_, and _LicensesPage_, which are not nodes and need a title or other pages in the constructor.

We write pages as code and the content of pages as FXML. The _Page_ loads the file once and sets the result as the content, and the tabs of the shell stay `addTab` calls:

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

The page loads the file and shows the sheet when the button is tapped:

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

Anything that shows on a _MobileRoot_ is not a JavaFX window. Apps that relied on the stock popups may notice the following differences:

- A menu, list, calendar, or tooltip stays inside the root, so it can't leave the window on the desktop.
- `isShowing()` of a _ContextMenu_ or a _Tooltip_ stays false, and `menu.hide()` does not close the menu. The four window handlers run, but the `Menu.ON_SHOWING` family of events does not.
- A menu or list does not take the focus, so the arrow keys and Enter do not work. Escape closes it. A menu that is too tall has no scroll arrows.
- A submenu replaces the rows of the menu instead of opening a second popup.
- A tooltip uses the font of the theme and ignores a font that was set on the _Tooltip_ in code.

Compared to the native platforms:

- On iOS a submenu replaces the rows without an animation. On Android the tooltip appears without the fade of Material.
- UIKit has no tooltips on an iPhone, but the library shows them on a long press. `-mobile-tooltips: false` on the root turns them off.
- On Android a triple tap selects the paragraph. EditText in Android 16 does not do this.
- On iOS the calendar of a _DatePicker_ opens and closes like a menu, while the compact date picker in UIKit shows a popover.
- On Android a menu can have section titles, which look like the header of a list section. The menu in Material 3 has none.
- `Icons.MORE` has three vertical dots on both platforms. The horizontal dots that are common on iOS are `Icons.MORE_HORIZ`.

## Building blocks

The controls are built from public classes that can also be used for custom controls:

- _Gestures_ adds a tap, double tap, long press, swipe, pan, or pinch to a node (see [Gestures](docs/controls/gestures.md)). It also sets the `:active` state.
- _Drag_ follows a single finger by the touch point.
- _FingerScroller_ is the finger scrolling used by the skins of this library.
- _Motion_ tells which animations a node should show. `isAnimated(node)` is whether there are animations at all, `isReduced(node)` whether stretches and zooms are left out, and `isCrossFade(node)` whether pages and sheets fade instead of sliding. The durations, curves, and springs of the skins are not public.
- _Spring_ and _SpringTransition_ move a value with a damped spring. The target can change during the animation without causing a jump.
- _PngWriter_ writes a JavaFX image as a PNG file, for example to share a snapshot. It does not need AWT, so it also works on the phones.

## Third-party code

The package-private classes `Hct`, `Cam16`, `HctSolver`, `ViewingConditions`, `TonalPalette`, `ColorUtils`, and `MathUtils` come from Google's [material-color-utilities](https://github.com/material-foundation/material-color-utilities/tree/dd62982dfdefdfc9232ce8d76e122fb1c6d188ae/java) (Apache License 2.0) at commit dd62982dfdefdfc9232ce8d76e122fb1c6d188ae. Each file keeps its license header. We changed the packages and imports and left out an Error Prone suppression.

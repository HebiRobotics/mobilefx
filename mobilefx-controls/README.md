# mobilefx-controls

JavaFX controls that look and move like those of iOS and Android, on the phones and on the desktop JVM. An app calls `MobileTheme.install()` once at the start. It makes the iOS or the Android stylesheet the user-agent stylesheet of the whole application, so the stock JavaFX controls, dialogs and popups get the platform's look without app code, many of them through skins of this library that the stylesheets name. For what JavaFX has no control for, the library has its own: a shell with tabs and a page stack, sheets, pickers, rows and a few more. The stylesheets are compiled from `mobilefx-styles`, whose README describes the color tokens and how to brand them.

The platform is `MobileOs.family()`: the system on a phone, and on the desktop Android unless `-Dmobilefx.style=ios`. `MobileTheme.setPlatform` switches the stylesheet live, also on a phone, e.g. for a preview of the other platform. What follows the phone and not the switch is read once at the start: the shell's swipe back from the left edge, which only an iPhone has, and the keyboard's motion, UIKit's spring or Android's curve.

`MobileTheme.appearanceProperty()` (system, light or dark) becomes each scene's color scheme, and `MobileTheme.animationsProperty()` (system, full, reduced, cross-fade or off) its reduced motion, which every animation of the library follows:

- Reduced is iOS's Reduce Motion as measured on iOS 27: pages, sheets and the rest still slide, only what stretches, zooms or overshoots does not. The knob of a switch slides without its stretch, the indicator of a segmented control fades in at the new segment and an alert fades in without its zoom.
- Cross-fade adds iOS's Prefer Cross-Fade Transitions: pages and sheets fade in place of their slide, a finger still drags them.
- Off is Android's Remove animations, everything changes at once.

With the system setting both follow the OS, the system's reduced motion means reduced or cross-fade on iOS and off on Android. The stylesheets follow `:motion-reduced` (also set with cross-fade), `:motion-cross-fade` and `:motion-off`, which the theme sets on the root of each scene. On the phones glass reports neither the appearance nor the reduced motion, so the properties of `MobileFx` from `mobilefx-host` go to the `MobileTheme.Host.setSystem...` methods before `install()` and before the first scene. `MobileApplication` of `mobilefx-host` does that, along with the keyboard, back and the app state, and on the desktop installs the theme only:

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

`setSystemAppearance` hands the app's appearance on to the system, so the icons of Android's status and navigation bar stay dark on a light app under a dark system. On iOS, whose status bar follows the app by itself, it also turns the keyboard and the system's sheets. `MobileApplication` of `mobilefx-host` wires it to `MobilePlatform.setAppearance` on both. The safe area given to `setSystemSafeArea` keeps a `Shell` without one of its own and the menus on a `MobileRoot` clear of the status bar, a cutout and the home indicator or navigation bar.

`setSystemTouch` gives the controls the finger as the system sampled it, with the time and the unrounded place of every sample, which JavaFX's mouse events do not have. A `WheelPicker`, a scrolling page or list, a `Carousel`, the swipe between tabs, a drawer or side sheet, a `SwipeRow` and the swipe back take the speed of a release from them the way the platform does, and without them from the times their handlers run at, which come in bunches while the FX thread is busy.

An editable `Spinner` and a `DatePicker` set the keys their text is typed with, an `InputTraits.Keys`, through `InputTraits.setKeyboard`, which the host of `mobilefx-host` reads when the node gets the focus: digits for a spinner of integers, with the decimal separator for one of doubles and with a sign for a negative minimum, and the digits and separators of a date. An app sets them the same way for its own fields, and sets the rest of a field's keyboard through `InputTraits` as well:

- `setKeyboardAccessory` adds or takes away iOS's bar with Done over the keyboard.
- `setReturnKey` sets the return key, which always fires the field's action and with `NEXT` moves the focus on to the next field with the keyboard up.
- `setAutocorrect` and `setCapitalization` set the corrections and the upper case.
- `setContentType` sets what the system fills in from the user's passwords, contact card and messages.

On Android the fields with a content type on one page, sheet or dialog are one form for the autofill service, which fills a saved username and password in together and offers to save them after the return key of the last field or when the form goes. iOS offers saved passwords only to an app with the associated domains entitlement of its website, which is the app's to set up.

A date gets the text keyboard on Android, whose date keypad on Samsung's phones has digits only, without the separator, and on iOS, which has no date pad, the numbers page of the full keyboard. A keyboard only offers its keys. The editor of a spinner of integers or doubles takes no other characters either, from a hardware keyboard or a paste, with or without a host. A date picker's field takes any text as before.

The keyboard comes up for a tap on a field, the Next key and `InputTraits.showKeyboard`, never for a focus alone. On iOS a drag that starts to scroll a `ScrollPane` or a `ListView` puts it down, the field giving its focus to the scene's root and keeping its text, as SwiftUI's default since iOS 16 where UIKit's keeps it. On Android it stays, as Compose's scrolling leaves it. `InputTraits.setKeyboardDismissMode` sets it per container, after UIKit's keyboardDismissMode: `NONE`, `ON_DRAG` or `INTERACTIVE`. With `INTERACTIVE`:

- On iOS the keyboard follows a finger that drags into it and goes down or back up on release, as in a messenger, through `MobileTheme.Host.setSystemKeyboardFollowsFinger`.
- On Android a drag down closes it before the content scrolls and a drag up at the content's end opens it again, as Compose's imeNestedScroll, through `MobileTheme.Host.setSystemKeyboardScroll`. Before Android 11 it goes down as with `ON_DRAG`.

A sheet, a side sheet and a dialog hand the focus back when they close, in the Android theme with the keyboard left down, which a tap on the field brings up again, as Android leaves it after a dismissed sheet, in the iOS theme with the keyboard the field had before, through `MobileTheme.Host.setSystemShowKeyboard` and `setSystemKeyboardOwner`.

`setSystemDateTimePatterns` gives the controls the patterns UIKit writes dates and times with. iOS has a table of the styles of its own that differs from the JDK's CLDR in places, the medium date of English in Austria is "14.10.2026" on the iPhone and "14 Oct 2026" in the JDK. An iOS `DatePicker` shows its date in it, and a `WheelDatePicker` and a `TimePicker` order their wheels by it. `MobilePlatform.getDateTimePattern` of `mobilefx-platform` reads it from NSDateFormatter and has none on Android, whose controls format with CLDR as the JDK does.

The root of each scene carries `:ios` or `:android` for the app's own rules, and `:dark` while the theme draws dark, which `MobileTheme.darkProperty()` tells the app's code, for the system setting from the source given to `setSystemDark` or the desktop's platform preferences. An app that sets a theme's stylesheet itself without `install()` calls `MobileTheme.loadFonts()` before its first scene for the Android theme's Roboto, which JavaFX on Android finds as regular only.

The icons in the snippets are the `Icons` enum, line icons whose `create()` gives a node in the theme's colors and of the theme's size, 24x24 unless a rule for `.icon` sets another. Every control takes an `Icon`, the interface the enum implements, so an app passes its own icons the same way, usually from an enum of its own with a text for the screen reader and a `create()` that draws in the same box. `Icon.ofPath(name, text, svgPath)` makes one from a path in the 24x24 box and draws it as the enum does, with the style classes `icon` and `icon-<name>`. `example-sampler` shows every control below in both themes, and its `SamplerPages` has more examples.

The controls size their text by the role it plays, a `TextRole` such as `BODY`, `SUBHEADLINE`, `TITLE_LARGE` or `LARGE_TITLE`, at the size each platform gives that role and scaled with the system's text size, which mobilefx-host passes on. An app's own text takes a role the same way. Its own px sizes and `setFont` do not follow the system's text size. The role sets the size only, the color and weight of a secondary or a title text come from the app's own rules.

```java
TextRole.SUBHEADLINE.apply(subtitle);
```

`MobileTheme.setAccent(color)` restyles the accent from one seed color and `null` brings the stock colors back. On Android the seed becomes a Material 3 scheme, the primary and its containers at the seed's own chroma as Material's fidelity scheme keeps a brand color, the neutrals that Material tints as Android's dynamic color derives them. On iOS it is the tint as it is, for text and fills alike, with white labels on its fills, and the system's grays stay. `setAccent(light, dark)` takes another seed for the dark scheme. An app's own stylesheet still wins over it, see the color roles in [mobilefx-styles](../mobilefx-styles/README.md).

```java
MobileTheme.setAccent(Color.web("#E96E38"));
```

The library's CSS properties (`-mobile-...`) and the themes' color tokens (`-color-...`) are listed in the [CSS reference](docs/css-reference.md), which a test regenerates.

## Contents

- [Which one do I use](#which-one-do-i-use)
- [Navigation](docs/controls/navigation.md): [MobileRoot](docs/controls/navigation.md#mobileroot), [Shell](docs/controls/navigation.md#shell), [Page](docs/controls/navigation.md#page), [ScreenOrientation](docs/controls/navigation.md#screenorientation), [ListDetailPage](docs/controls/navigation.md#listdetailpage), [LicensesPage](docs/controls/navigation.md#licensespage), [TopAppBar](docs/controls/navigation.md#topappbar), [Tabs in a page](docs/controls/navigation.md#tabs-in-a-page), [NavigationDrawer](docs/controls/navigation.md#navigationdrawer), [SideSheet](docs/controls/navigation.md#sidesheet), [BottomAppBar](docs/controls/navigation.md#bottomappbar), [FloatingToolbar](docs/controls/navigation.md#floatingtoolbar), [FloatingActionButton](docs/controls/navigation.md#floatingactionbutton)
- [Buttons and cards](docs/controls/buttons-and-cards.md): [Button and ToggleButton](docs/controls/buttons-and-cards.md#button-and-togglebutton), [IconButton](docs/controls/buttons-and-cards.md#iconbutton), [Cards](docs/controls/buttons-and-cards.md#cards)
- [Overlays](docs/controls/overlays.md): [BottomSheet](docs/controls/overlays.md#bottomsheet), [ActionSheet](docs/controls/overlays.md#actionsheet), [SceneDialog](docs/controls/overlays.md#scenedialog), [Popover](docs/controls/overlays.md#popover), [Snackbar](docs/controls/overlays.md#snackbar), [PhotoViewer](docs/controls/overlays.md#photoviewer)
- [Inputs](docs/controls/inputs.md): [Text fields](docs/controls/inputs.md#text-fields), [OnScreenKeyboard](docs/controls/inputs.md#onscreenkeyboard), [FormField](docs/controls/inputs.md#formfield), [OneTimeCodeField](docs/controls/inputs.md#onetimecodefield), [Input masks](docs/controls/inputs.md#input-masks), [SearchBar](docs/controls/inputs.md#searchbar), [Switch](docs/controls/inputs.md#switch), [Slider](docs/controls/inputs.md#slider), [RangeSlider](docs/controls/inputs.md#rangeslider), [Joystick](docs/controls/inputs.md#joystick), [Spinner](docs/controls/inputs.md#spinner), [SegmentedControl](docs/controls/inputs.md#segmentedcontrol), [Chips](docs/controls/inputs.md#chips)
- [Pickers](docs/controls/pickers.md): [WheelPicker](docs/controls/pickers.md#wheelpicker), [TimePicker](docs/controls/pickers.md#timepicker), [WheelDatePicker](docs/controls/pickers.md#wheeldatepicker), [CalendarView](docs/controls/pickers.md#calendarview), [DatePicker](docs/controls/pickers.md#datepicker), [ColorGrid](docs/controls/pickers.md#colorgrid)
- [Lists](docs/controls/lists.md): [ListItem](docs/controls/lists.md#listitem), [ListGroup](docs/controls/lists.md#listgroup), [ListSection](docs/controls/lists.md#listsection), [SectionIndex](docs/controls/lists.md#sectionindex), [SwipeRow](docs/controls/lists.md#swiperow), [PullToRefresh](docs/controls/lists.md#pulltorefresh), [ScrollPane and ListView](docs/controls/lists.md#scrollpane-and-listview), [Carousel](docs/controls/lists.md#carousel), [Pager](docs/controls/lists.md#pager), [ImageRegion](docs/controls/lists.md#imageregion), [Avatar](docs/controls/lists.md#avatar)
- [Feedback](docs/controls/feedback.md): [Progress](docs/controls/feedback.md#progress), [Skeleton](docs/controls/feedback.md#skeleton), [Tag](docs/controls/feedback.md#tag), [EmptyState](docs/controls/feedback.md#emptystate), [Tooltips](docs/controls/feedback.md#tooltips), [Ripple](docs/controls/feedback.md#ripple)
- [Menus and popups](docs/controls/menus-and-popups.md)
- [Languages](#languages), [FXML](#fxml), [Known differences](#known-differences), [Building blocks](#building-blocks), [Third-party code](#third-party-code)

## Which one do I use

A date or a time:

- `DatePicker` for a date in a field. A tap opens a `CalendarView` in a menu on iOS and Material 3's `DatePickerDialog` on Android.
- `CalendarView` for a month on the page itself, `WheelDatePicker` for UIDatePicker's wheels, the iOS form.
- `TimePicker` for a time, UIDatePicker's wheels on iOS and a field that opens `TimePickerDialog` with the clock dial on Android.
- `DatePickerDialog` and `TimePickerDialog` show by themselves too, for a date or a time without a field.

Something over the page:

- `SceneDialog` for a question that needs an answer before the app goes on: `alert`, `confirm`, `prompt` and `choose`, or an app's own `Dialog` or `Alert` through `show`.
- `ActionSheet` for a few actions on what the user just did, a popover from its button on iOS and a bottom sheet on Android.
- `BottomSheet` for more actions, choices with a check, or content that scrolls, also at part of its height with detents.
- `Popover` for content that points at its control, a bottom sheet at the compact width.
- `SideSheet` for a panel at the end edge, `NavigationDrawer` for the app's destinations at the start edge.
- A `MenuButton`, `ChoiceBox`, `ComboBox` or `ContextMenu` for a short list from a control, drawn in the scene, with `Menus` for an app's own.
- `Snackbar` for a short message about what just happened, with at most one action and nothing to answer.

The dialogs, sheets, popovers and snackbars show with `show(from)` and go with `hide()`, like JavaFX's popup windows, and `showingProperty()` is false from the moment it starts to leave. `onHidden` is called once it has gone, after its exit motion, e.g. to drop what the sheet edited. A dialog closes with `close(ButtonType)` and reports the button to the callback of `show(from, onResult)`.

Switching what shows:

- `Shell` tabs for the app's top-level destinations, each with its own stack of pages.
- `TabPane` for sections within one page, Material 3's tabs on Android and the look of a segmented control on iOS, which has no tabs inside a page.
- `SegmentedControl` for one of a few values that changes what a page shows, e.g. a day, week or month.
- `Pager` for full-width pages of the same kind that a finger swipes through, e.g. a plot per page, with a `PageIndicator`.

## Controls

Each picture shows iOS and Android, light and dark. They are renders of the sampler on the desktop JVM, where the iOS theme falls back to a desktop font instead of SF.

### [Navigation](docs/controls/navigation.md)

![](docs/images/controls/selection--tabs.png)

MobileRoot, Shell, Page, ScreenOrientation, ListDetailPage, LicensesPage, TopAppBar, tabs in a page, NavigationDrawer, SideSheet, BottomAppBar, FloatingToolbar and FloatingActionButton.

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

WheelPicker, TimePicker, WheelDatePicker, CalendarView, DatePicker and ColorGrid.

### [Lists](docs/controls/lists.md)

![](docs/images/controls/lists--disclosure-and-switch.png)

ListItem, ListGroup, ListSection, SectionIndex, SwipeRow, PullToRefresh, ScrollPane and ListView, Carousel, Pager, ImageRegion and Avatar.

### [Feedback](docs/controls/feedback.md)

![](docs/images/controls/progress-and-empty-states--progress-indicators.png)

ProgressBar and ProgressIndicator, Skeleton, Tag, EmptyState, tooltips and the ripple.

### [Menus and popups](docs/controls/menus-and-popups.md)

![](docs/images/controls/dialogs-and-snackbars--menus.png)

The menus of ChoiceBox, ComboBox, MenuButton, SplitMenuButton and ContextMenu.

## Languages

The words the controls bring along, such as the cancel button of an action sheet, the edit menu of a text field and what a screen reader says for an icon button or a sheet's grabber, come from the resource bundle `us/hebi/mobilefx/controls/Strings.properties` in the language of the default locale, which the launcher sets to the app's language. The library has English and 30 more languages, worded as UIKit and Compose Material 3 word them on each platform, and falls back to English for any other. Right-to-left languages are not among them yet.

An app changes a single word where the control takes one, as `ActionSheet.setCancelText`, `SearchBar.setPromptText` or `setAccessibleText`. It adds a language with its own `Strings_<language>.properties` in the package `us/hebi/mobilefx/controls` on the class path, with every key of the English file.

An app declares its languages in the system property `mobile.app.languages`, a comma separated list with the fallback first such as `en,de`, as a `-D` of the image build and of the JVM preview, as `examples/pom.xml` passes it. `MobileFxLauncher` takes the first of the phone's languages that the app declares, with the phone's region, and the fallback when there is none. An app that declares nothing is in English, so an English-only app shows English words throughout. Dates, times and numbers follow the format locale instead, which stays the phone's. A native image has words only for the locales in `-H:IncludeLocales`, so that list names the declared languages besides the locales the app formats for.

## FXML

Every control has a no-argument constructor and plain bean properties, so FXML and SceneBuilder build them like the stock controls. The child elements of a container go to its natural list or slot: the actions of a `TopAppBar` or a `BottomAppBar`, the items of a `Carousel` or a `WheelPicker`, the pages of a `Pager`, the segments of a `SegmentedControl`, the avatars of an `AvatarGroup`, the content of a `MobileRoot`, a `SideSheet`, a `Popover` or a `Skeleton`, the row of a `SwipeRow` and the pane of a `SceneDialog`.

A button's action is `onAction` on the controller, as is a snackbar's with its `actionText`, an input chip's close `onClose`, a code field's `onComplete`, and an icon is an `fx:constant` of `Icons` or of an app's own icon enum, `<icon><Icons fx:constant="REFRESH"/></icon>`.

The keyboard of a field is set on the field as GridPane's constraints are, `<TextField InputTraits.keyboard="NUMBER"/>`, and so are a list's reordering (`<ListView ListReorder.reorderable="true"/>`) and a control's menu preview (`Menus.preview`): `FXMLLoader` finds a static `setX(target, value)` on the JVM, and these classes carry the `MobileFxml` metadata it needs in a native image.

Pages are code and page bodies are FXML: a `Page` loads its file once and sets what `FXMLLoader` built as its content, and the shell's tabs stay `addTab` calls. The overlays are declared in the file like any node and shown from the controller with their `show` methods, they never show where the file puts them.

In a native image an app that loads the controls from FXML calls `MobileFxml.enableReflection()` once, e.g. in `main` or `start`. That registers the controls' public constructors and methods for reflection, so they need no metadata of their own, and an app that never calls it carries none of it. The library itself does not depend on `javafx-fxml`, the app brings it.

`MobileFxml` registers only the library's own types. The rest of a file is the app's: its controller with the `@FXML` fields and handler methods, and the stock JavaFX types it sets as values, such as an `Insets` for a padding, a `Pos` for an alignment, a `Color`, a `Duration` or a `Font`. An `@ReachableFxResources("*.fxml")` of the reachability annotations on the app class parses the files in its package at compile time (`**/*.fxml` also takes the subpackages) and registers what they build and their controllers, whose `@FXML` members come along once the controller is reachable. That includes the class of an `fx:constant`, such as the app's icon enum in `<Icons fx:constant="REFRESH"/>`. Without the annotations all of them go into a `reachability-metadata.json` under the app's `META-INF/native-image`.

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

## Known differences

What shows on a `MobileRoot` is not a JavaFX window, which an app that relied on the stock popups can notice:

- A menu, list, calendar or tooltip stays inside its root. It cannot leave the window on the desktop.
- `isShowing()` of a `ContextMenu` or a `Tooltip` that shows in the scene stays false, and `menu.hide()` does not close it. The four window handlers run, the `Menu.ON_SHOWING` family of events does not.
- A menu or list in the scene takes no focus, so it has no arrow keys and no Enter, and a menu taller than its room has no scroll arrows. Escape closes it.
- A submenu replaces the rows of its menu in place and opens no second popup.
- A tooltip in the scene takes the theme's font, not one set on the `Tooltip` by code.

Against the platforms:

- On iOS a menu closes with its open motion backward, a submenu replaces the rows without motion, and Android's tooltip appears without Material's fade.
- The long-press tooltip on iOS is the library's. UIKit has none on an iPhone, and `-mobile-tooltips: false` on the root switches it off.
- On Android a triple tap selects the paragraph, which the EditText of Android 16 does not do.
- A `DatePicker`'s calendar opens and closes like a menu on both. Material's date picker is a dialog and UIKit's compact one a popover.
- A menu's section title on Android is the library's, a caption like a list's section header. Material 3's menu has none.
- `Icons.MORE` is Material's three dots one above the other on both. On iOS the dots of "more" lie side by side.

## Building blocks

The controls are built from public pieces that an app's own controls can use as well. `Gestures` gives a node tap, long press and swipe with the `:active` state, a double tap with its point and a pinch of two fingers or a trackpad, `Drag` follows one finger by its touch point, and `Scrolling` is the finger scrolling of the skins above.

`Motion.isOn(node)` says whether the node's scene allows motion, `Motion.isReduced(node)` whether it leaves out stretches and zooms and `Motion.isCrossFade(node)` whether pages and sheets fade in place of their slide, the durations, curves and springs of the skins stay inside the library. `Spring` and `SpringTransition` move a value with a damped spring that a new target redirects without a jump.

## Third-party code

The package-private classes `Hct`, `Cam16`, `HctSolver`, `ViewingConditions`, `TonalPalette`, `ColorUtils` and `MathUtils` are those of Google's [material-color-utilities](https://github.com/material-foundation/material-color-utilities/tree/dd62982dfdefdfc9232ce8d76e122fb1c6d188ae/java) (Apache License 2.0) at commit dd62982dfdefdfc9232ce8d76e122fb1c6d188ae, with its license header in each file, the packages and imports changed and an Error Prone suppression left out.

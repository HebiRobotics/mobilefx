# mobilefx-controls

JavaFX controls that look and move like those of iOS and Android, on the phones and on the desktop JVM. An app calls `MobileTheme.install()` once at the start. It makes the iOS or the Android stylesheet the user-agent stylesheet of the whole application, so the stock JavaFX controls, dialogs and popups get the platform's look without app code, many of them through skins of this library that the stylesheets name. For what JavaFX has no control for, the library has its own: a shell with tabs and a page stack, sheets, pickers, rows and a few more. The stylesheets are compiled from `mobilefx-styles`, whose README describes the color tokens and how to brand them.

The platform is `MobileOs.family()`: the system on a phone, and on the desktop Android unless `-Dmobilefx.controls.platform=ios`. `MobileTheme.setPlatform` switches the stylesheet live, also on a phone, e.g. for a preview of the other platform. What follows the phone and not the switch is read once at the start: the shell's swipe back from the left edge, which only an iPhone has, and the keyboard's motion, UIKit's spring or Android's curve.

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

`setSystemDateTimePatterns` gives the controls the patterns UIKit writes dates and times with. iOS has a table of the styles of its own that differs from the JDK's CLDR in places, the medium date of English in Austria is "14.10.2026" on the iPhone and "14 Oct 2026" in the JDK. An iOS `DatePicker` shows its date in it, and a `WheelDatePicker` and a `TimePicker` order their wheels by it. `MobilePlatform.getDateTimePattern` of `mobile-platform` reads it from NSDateFormatter and has none on Android, whose controls format with CLDR as the JDK does.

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
- [Navigation](#navigation): [MobileRoot](#mobileroot), [Shell](#shell), [Page](#page), [ScreenOrientation](#screenorientation), [ListDetailPage](#listdetailpage), [LicensesPage](#licensespage), [TopAppBar](#topappbar), [Tabs in a page](#tabs-in-a-page), [NavigationDrawer](#navigationdrawer), [SideSheet](#sidesheet), [BottomAppBar](#bottomappbar), [FloatingToolbar](#floatingtoolbar), [FloatingActionButton](#floatingactionbutton)
- [Buttons and cards](#buttons-and-cards): [Button and ToggleButton](#button-and-togglebutton), [IconButton](#iconbutton), [Cards](#cards)
- [Overlays](#overlays): [BottomSheet](#bottomsheet), [ActionSheet](#actionsheet), [SceneDialog](#scenedialog), [Popover](#popover), [Snackbar](#snackbar), [PhotoViewer](#photoviewer)
- [Inputs](#inputs): [Text fields](#text-fields), [OnScreenKeyboard](#onscreenkeyboard), [FormField](#formfield), [OneTimeCodeField](#onetimecodefield), [Input masks](#input-masks), [SearchBar](#searchbar), [Switch](#switch), [Slider](#slider), [RangeSlider](#rangeslider), [Joystick](#joystick), [Spinner](#spinner), [SegmentedControl](#segmentedcontrol), [Chips](#chips)
- [Pickers](#pickers): [WheelPicker](#wheelpicker), [TimePicker](#timepicker), [WheelDatePicker](#wheeldatepicker), [CalendarView](#calendarview), [DatePicker](#datepicker), [ColorGrid](#colorgrid)
- [Lists](#lists): [ListItem](#listitem), [ListGroup](#listgroup), [ListSection](#listsection), [SectionIndex](#sectionindex), [SwipeRow](#swiperow), [PullToRefresh](#pulltorefresh), [ScrollPane and ListView](#scrollpane-and-listview), [Carousel](#carousel), [Pager](#pager), [ImageRegion](#imageregion), [Avatar](#avatar)
- [Feedback](#feedback): [Progress](#progress), [Skeleton](#skeleton), [Tag](#tag), [EmptyState](#emptystate), [Tooltips](#tooltips), [Ripple](#ripple)
- [Menus and popups](#menus-and-popups), [Languages](#languages), [FXML](#fxml), [Known differences](#known-differences), [Building blocks](#building-blocks), [Third-party code](#third-party-code)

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

## Navigation

### MobileRoot

The root of a scene. Its content is the app, usually a `Shell`, which fills it and gives it its size. Above the content it keeps one layer each for sheets, dialogs, popovers, snackbars, menus and tooltips, in that order from the bottom, so what shows over the app is drawn inside the scene and a menu is always above a sheet.

Each layer is laid out on its own: an overlay that shows, moves or resizes does not lay out or restyle the app, and the app does not lay out an overlay. An empty layer draws nothing and takes no touch. The library's sheets, dialogs, popovers and snackbars show on these layers: each takes a node of the scene in its `show`, e.g. the shell, and finds the root above it.

The menus of a `MenuButton`, a `SplitMenuButton` and a `ChoiceBox`, the list of a `ComboBox`, the calendar of a `DatePicker` and the `ContextMenu` of a control below a root show on its menu layer as well, and the tooltip that a long press shows on Android on its tooltip layer, which takes no touch. Without a root a long press shows no tooltip. The desktop's hover tooltip is JavaFX's. Without a root above them they open the stock popup window of JavaFX, as in a plain desktop app with the stylesheet: the theme styles it and the library does nothing else to it. A sheet, dialog, popover or snackbar has no such window to fall back on: its `show` from a node without a root above it throws an `IllegalStateException`.

`showOverlay` puts an app's own overlay on the popover layer, above sheets and dialogs and below menus and tooltips, and `hideOverlay` takes it away. The overlay gets the root's size and places what it shows in its `layoutChildren`. A region takes every touch within its bounds unless its `pickOnBounds` is false. Then a touch goes through to the app where the overlay draws nothing, and an overlay that closes on a tap outside brings its own scrim, a region with a background, which may be transparent.

`showSystemOverlay` and `hideSystemOverlay` do the same for what draws as the system does above the app, e.g. the bars of a screenshot, on a layer above all others. It takes a touch only where the overlay picks one, e.g. the keys of 3-button navigation in a `SystemBarsPreview`, so the overlay needs `pickOnBounds` false, and back, the keyboard and `overlayShowingProperty()` leave it alone.

`applyKeyboard` is the one entry for the software keyboard. It takes the keyboard's overlap of the scene as `MobileFx` reports it and, in step with the system's animation, lifts a sheet above it, shortens a side sheet's body, pushes a popover up and lays an app's overlays out again. `keyboardOverlapProperty()` is how far the keyboard covers the root, also as the root moves: an overlap in scene pixels, not the keyboard's height, so the iPad's floating keyboard is 0 and the home indicator or navigation bar counts.

`back()` closes the menu, popover, side sheet, sheet or search view that was shown last, or cancels the dialog when that was the last, and returns false when none showed, e.g. for the back handler of an app without a `Shell`. Escape does the same. A sheet, a side sheet and a dialog take the focus when they show, so a text field under the scrim gives up the keyboard, and give it back to the node that had it when they close. A dialog does so on iOS, and on Android for a dialog with a field: Material's alert without one leaves the focus with the text field that has it and the keyboard up, and typing goes on after it.

`overlayShowingProperty()` is true while a sheet, dialog, popover, menu or an app's own overlay is on the root, until it has left after its exit animation, but not for a snackbar or a tooltip: an app hides or pauses a native view drawn above the scene, e.g. a camera preview, while it is true, as the library never touches one.

`MobileRoot.of(node)` is the nearest root above a node, null without one. On a phone that is the scene's root. A phone-sized frame inside a larger scene has its own, as each page of `example-sampler` on the desktop.

The controls change their nodes before a pulse styles them and place or draw what depends on final positions after its layout, through hooks that the root runs in every pulse of its scene. Where each control does its work within a pulse is in [docs/architecture.md](docs/architecture.md).

```java
stage.setScene(new Scene(new MobileRoot(shell)));

var card = new Label("Copied");
var overlay = new Region() {
    {
        getChildren().add(card);
        setPickOnBounds(false);
    }

    @Override
    protected void layoutChildren() {
        double keyboard = MobileRoot.of(this).getKeyboardOverlap();
        card.autosize();
        card.relocate((getWidth() - card.getWidth()) / 2, getHeight() - keyboard - card.getHeight() - 16);
    }
};
MobileRoot.of(button).showOverlay(overlay);
```

### Shell

The pages of an app, as the content of a `MobileRoot`: a stack of pages per tab and the tab bar at the bottom. Its sheets and the drawer show on the root's layers.

`push` shows a page, `replace` swaps the top page for a sibling, and `back()` cancels the window of a stock `Dialog`, closes a popup window of JavaFX, then what the root's `back()` closes, before it pops a page or returns to the first tab. A tap on the tab that is already showing pops it to its root. `addTab` returns the tab, which `select` shows and whose `setBadge` puts a dot or a count at its icon, and `selectedTabProperty()` is the one that shows.

Given a function in place of the page, `addTab` creates the tab's root page on its first select, as SwiftUI's TabView and a Compose NavHost do, so the page may take the handles of its own tab and of the tabs added after it. The first tab shows at once and creates its page in `addTab`.

| | iOS | Android |
|---|---|---|
| A pushed page | slides in from the right with UIKit's spring over the darkening page below | moves with Material's shared axis transition |
| Back | a swipe from the left edge drags the page back | the system back comes from the app's back handler |
| Another tab | its content switches at once, as UITabBarController does | fades through |
| From the medium width on (`widthClassProperty()`) | keeps its tab bar | shows the tabs on Material's navigation rail at the left |

The shell pads its bars for `safeAreaProperty()`, except on iOS the tab bar of a phone in portrait and a page's toolbar, which float over the home indicator as on iOS 27, the tab bar as a capsule with the selected tab in a capsule of its own. In portrait they also float over the end of the page: a `ScrollPane` or `ListView` as the page's content runs on under them to the shell's bottom and scrolls its last row clear of them (`Page.getContentInset()`), other content ends above them.

The root's `applyKeyboard` lifts the bottom of the shell's pages above the software keyboard along with the sheets, also for a shell that ends above the scene's bottom edge. A page that cannot scroll keeps its size: on Android the shell moves it up with its bars by just enough that the focused field's bottom sits on the keyboard, as Android pans a window without a scroll container, and on iOS the keyboard covers its end, as UIKit moves nothing.

```java
@Override
public void start(MobileRoot root) {
    var shell = new Shell();
    shell.addTab("Devices", Icons.SEARCH, new DevicesPage());
    // created on its first select, by when the field holds the settings tab it moves to
    logs = shell.addTab("Logs", Icons.REFRESH, tab -> new LogsPage(shell, settings));
    settings = shell.addTab("Settings", Icons.CHECK, new SettingsPage());
    root.setContent(shell);
}
```

A `MobileApplication` of `mobilefx-host` passes the keyboard to its root and sends the system back to the root's shell, so the app only fills the root. A page that is not in a shell gets the same from the root itself: it pads the bottom of the `ScrollPane` around the focused text field up to the keyboard and scrolls the field into view, or the caret of a text area taller than the room. A test, or an app that builds its own scene, calls `root.applyKeyboard(overlap, duration, curve)` itself, e.g. from `MobileFx.keyboardOverlapProperty()`.

### Page

One screen of the shell: a `TopAppBar` and the content below it, the one given to `new Page(title, content)` or set with `setContent`, also while the page shows. A page is built once and shown many times. `onShow` and `onHide` say when, `onRemoved` runs once when it left for good, and one that throws is logged while the navigation goes on.

`setFab` gives it a main action, `setBottomBar` a bar of actions in place of the tab bar and `setBottomSheet` a standard bottom sheet docked at its bottom (see BottomSheet), also while the page shows. `onBack` returns true when the page handled back itself, e.g. to leave a selection. `setTabBarVisible(false)` hides the tab bar, and `setChromeVisible(false)` also its app bar and FAB, e.g. for a full screen plot. A subclass's `column(content)` centers single column content at a readable width on tablets, `columnWidth` wide, and goes into the page's `ScrollPane`, which `Page.scrollPane(content)` makes.

A large title and the inset at the bottom need the page's scroller, by default its content. A page that wraps its `ScrollPane`, `ListView` or `PullToRefresh` area, under an empty state for example, sets it with `setScroller`, as UIKit's `contentScrollView`. Pages look the same on both platforms, their bars do not.

```java
class DevicesPage extends Page {

    DevicesPage() {
        super("Devices");
        getTopAppBar().getActions().setAll(new IconButton(Icons.REFRESH, this::refresh));
        setFab(new FloatingActionButton(Icons.ADD, this::addDevice));
        setContent(Page.scrollPane(column(rows)));
    }

    private final VBox rows = new VBox();

}
```

### ScreenOrientation

The orientations a page keeps the phone to while it shows, as a view controller's supportedInterfaceOrientations: `ANY` as the phone is held within the orientations the app declares, `PORTRAIT`, `LANDSCAPE` left or right, `LANDSCAPE_LEFT`, and `ALL`, upside down too. `Page.setOrientationLock` sets a page's, and null keeps to the shell's `setOrientationLock`, `ANY` by default. The shell sets the next page's as a navigation starts, so landscape to landscape does not turn through portrait, and `mobilefx-host` maps it to the phone's lock.

```java
shell.setOrientationLock(ScreenOrientation.PORTRAIT);
var teleop = new TeleopPage();
teleop.setOrientationLock(ScreenOrientation.LANDSCAPE);
shell.push(teleop);
```

### ListDetailPage

A list beside the detail of its selection, as Compose's `ListDetailPaneScaffold` and UIKit's `UISplitViewController`. The app gives it the list page and a placeholder page, usually an empty one with its own bar, and the shell shows it like any other page. At the expanded width the list takes a pane of 360 px at the left and `showDetail` puts the detail page into the pane beside it, each pane with its own app bar, FAB and content, and the placeholder while there is none. Narrower, on both platforms, the list shows alone and `showDetail` pushes the detail onto the tab's stack.

`setTiledFrom(MEDIUM)` tiles from the medium width as well, e.g. a phone in landscape, as Compose's pane scaffold directive, and `setTiledFrom(null)` never tiles, e.g. a large phone in landscape that is EXPANDED. A back or a swipe that pops it clears `detailProperty()`. `showDetail(sibling, next)` pages to a sibling of the detail, e.g. the next module: in place in the pane, otherwise as the shell's `replace`, which slides it in from that side and also keeps a replaced detail the page's detail.

When the width or `tiledFrom` changes across the width the page tiles from, the detail moves between the stack and the pane without motion. Back goes to the detail page first, then to the list page, then clears a detail beside the list, and only then to the shell. The list's bar takes the shell's back or drawer button, and the shell's bottom slot shows the detail's bottom bar while a detail shows, else the list's.

```java
var devices = new DevicesPage();
var empty = new Page("", new StackPane());
var split = new ListDetailPage(devices, empty);
devices.setOnOpen(device -> split.showDetail(new DevicePage(device)));
shell.addTab("Devices", Icons.SEARCH, split);
```

### LicensesPage

The app's open source licenses, as Flutter's LicensePage, Android's oss-licenses screen and the Acknowledgements of iOS apps: the app's name, version and legalese above a row per license, which opens its full text. It is a `ListDetailPage` that starts with the library's own licenses, and the app adds its own to `getLicenses()`. The version and the legalese may be null.

```java
var licenses = new LicensesPage("Robots", "1.2.0", null);
licenses.getLicenses().add(LicensesPage.License.fromResource("chart-fx", "Apache License 2.0", null, RobotsApp.class, "chart-fx.txt"));
shell.push(licenses);
```

### TopAppBar

The app bar of a page, with a navigation button, the title and action buttons. On iOS the title is centered and semibold like UINavigationBar's, on Android it sits at the start like Material's top app bar. The shell sets the back button of a pushed page, a chevron on iOS and Material's arrow on Android, and the menu button of the drawer. `setTitleSize(MEDIUM)` or `LARGE` puts a large title above the page's content that collapses into the bar's title while it scrolls: UINavigationBar's large title on iOS, which has one size, and Material 3's medium and large top app bars on Android. It needs a page whose scroller is a `ScrollPane` (`Page.getScroller`).

`setScrollBehavior(ENTER_ALWAYS)` is Material 3's enter always scroll behavior for such a page: the bar hides with the finger as the page scrolls down and shows again on any scroll up, and at rest it shows or hides whole, whichever is nearer, as Compose's does. `PINNED`, the default, keeps the bar in place, and iOS always does. On iOS a page that a finger lets go with the title half under the bar settles so that the title shows whole or not at all.

`setContextual(true)` turns the bar into Material 3's contextual top app bar in the accent color, also on iOS in place of UIKit's edit mode: the page sets the title, e.g. the selection's count, and a close button covers the navigation, e.g. the shell's back button, until `setContextual(false)`, the close or the shell's Back ends it and the back button returns with its action. `onContextualClose` is called after the close or Back, e.g. to clear the selection.

The bar has an overflow menu behind an ellipsis on iOS and the vertical dots on Android, as UINavigationBar's and Compose's AppBarRow. Actions beyond `setMaxActions(n)` or beyond the width the bar leaves them next to the navigation and 96 px of title go there from the last, in their order, an `IconButton` with its icon and words and a toggle as a check item that follows it both ways. A node without a menu form, anything but an `IconButton`, a `ToggleButton` or a `Button` with words, stays in the bar. `getOverflowItems()` are always in the menu, after those actions, as UIKit's additionalOverflowItems, with a `CheckMenuItem` for a toggle.

```java
page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
var bar = page.getTopAppBar();
bar.getOverflowItems().addAll(new CheckMenuItem("Camera"), new MenuItem("Export"));
bar.setOnContextualClose(event -> selection.clear());
bar.setTitle(selection.size() + " selected");
bar.setContextual(true);
```

### Tabs in a page

A plain `TabPane` gets `IndicatorTabPaneSkin`, whose indicator slides to the selected tab. On Android these are Material 3's primary tabs, with the indicator under the label, a divider under the row and a ripple on press, and a tab is selected when the finger lifts on it, not when it goes down. iOS has no tabs inside a page, so they look like its segmented control, a gray track with a raised indicator over the whole tab.

The CSS property `-mobile-tab-indicator` (`label` or `tab`) picks one of the two indicators independent of the platform. With `-mobile-tab-mode: fixed`, the Android theme's default, the tabs on top of a pane that gets its width from its parent share that width equally like Material's fixed tabs, through the pane's `tabMinWidth` and `tabMaxWidth`, which the skin sets, and with `scrollable`, the iOS theme's default and the one for many tabs, each tab is as wide as its label.

### NavigationDrawer

Destinations beyond the tabs in a modal drawer from the start edge. `Shell.setDrawer` puts a menu button on the top bar of each tab's first page and opens the drawer on a swipe from the start edge there. A tap on an item selects it, closes the drawer and runs the item's action. `addItem` returns the item, which `select` marks as the current destination without running it, as `Shell` does with its tabs, and whose `setBadge` shows a dot or a count at its trailing end, e.g. bound to the tab's badge. On Android it is Material 3's modal navigation drawer with the selected item on a pill. iOS has no drawer, so it gets the same one with the rows of the iPad's sidebar.

```java
var devices = shell.addTab("Devices", Icons.SEARCH, new DevicesPage());
var settings = shell.addTab("Settings", Icons.CHECK, new SettingsPage());
var drawer = new NavigationDrawer("Robots");
var devicesItem = drawer.addItem("Devices", Icons.SEARCH, () -> shell.select(devices));
var settingsItem = drawer.addItem("Settings", Icons.CHECK, () -> shell.select(settings));
shell.selectedTabProperty().subscribe(tab -> drawer.select(tab == devices ? devicesItem : settingsItem));
shell.setDrawer(drawer);
```

### SideSheet

A panel with a title and a close button that slides in from the end edge over a scrim, e.g. filters beside a list on a tablet. A tap on the scrim, back or a swipe towards its edge closes it, and the keyboard shortens its body. On Android it is Material 3's modal side sheet and moves with Material's curves. iOS has no side sheet and gets the same panel with the spring of its sheets.

```java
new SideSheet("Filters", filters).show(shell);
```

### BottomAppBar

Up to four actions of a page at the bottom, in place of the tab bar while the page shows. On Android it is Material 3's bottom app bar, the actions at the start and the page's FAB at the end. On iOS it is a UIToolbar, the actions spread across the bar and the FAB's action as its last button, each on a disc of its own as on iOS 27.

```java
page.setBottomBar(new BottomAppBar(
        new IconButton(Icons.SEARCH, this::search),
        new IconButton(Icons.REFRESH, this::refresh)));
```

### FloatingToolbar

A few actions of a page, usually `IconButton`s, in one pill over the content, as Compose's floating toolbars and UIToolbar's floating bar of iOS 26. `page.setFloatingToolbar` shows it over the bottom center of the content, above the safe area and a bottom bar, and it hides with the chrome. It is a row, or a column with `setOrientation(Orientation.VERTICAL)`, and `setFab` puts a FAB after it, which `setExpanded(false)` shrinks the pill into.

An empty `Region` with `HBox.setHgrow(spacer, Priority.ALWAYS)` among the items splits them into groups, each its own capsule on iOS. `setScrollBehavior(EXIT_ALWAYS)` lets a page's toolbar leave the screen as its `ScrollPane` scrolls, and the style class `vibrant` takes Material 3's vibrant colors on Android.

```java
var tools = new FloatingToolbar(
        new IconButton(Icons.EDIT, this::edit),
        new IconButton(Icons.SHARE, this::share));
tools.setFab(new FloatingActionButton(Icons.ADD, this::add));
tools.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
page.setFloatingToolbar(tools);
```

### FloatingActionButton

The main action of a page, e.g. a new recording, as a `Button` with the style class `fab`. On Android it is Material 3's FAB with the ripple, over the bottom right of the content, at the end of a bottom app bar, or on top of the navigation rail from the medium width on. iOS has no FAB, so the shell shows the same action as the last button of the top bar, or of the toolbar when the page has a bottom bar.

`setSize` picks `MEDIUM` or `LARGE`, each also a style class, and `SMALL`, which Material 3 Expressive deprecates, is still there, and the constructor with a text makes the extended FAB with a label. On iOS the same text is the title of the bar button after its icon, as SwiftUI's toolbar Label with titleAndIcon, so `setText` can carry state such as a running recording time on both platforms. Without a text it is the icon alone.

```java
page.setFab(new FloatingActionButton(Icons.ADD, this::record));
var large = new FloatingActionButton(Icons.ADD, this::record);
large.setSize(FloatingActionButton.Size.LARGE);
var extended = new FloatingActionButton(Icons.ADD, "Record", this::record);
extended.setText("00:42");
```

## Buttons and cards

### Button and ToggleButton

Plain `Button` and `ToggleButton` take the theme's touch size and shapes, and AtlantaFX's variants `accent`, `success`, `destructive` and `flat` as style classes. `tonal`, `elevated` and `outlined` are Compose's filled tonal, elevated and outlined buttons on Android, the elevated one with a shadow while the button caches itself, and UIKit's tinted, gray and bordered buttons on iOS. On Android they get `RippleButtonSkin` and `RippleToggleButtonSkin`, which play Android's touch ripple from the touch point, on iOS a press dims them.

The style classes `small` and `large` are one step around the default size, which the platforms name differently:

| Style class | iOS | Android |
|---|---|---|
| `small` | UIButton's small (28 pt) | Compose's ExtraSmall (32 dp) |
| none, the default | UIButton's medium (34 pt) | Compose's Small (40 dp) |
| `large` | UIButton's large (50 pt) | Compose's Medium (56 dp) |

There is no `mini`, `medium` or `extra-large`, and a size class the theme does not know gives the default size.

`CheckBox`, `RadioButton`, `MenuButton`, `SplitMenuButton` and `Hyperlink` are themed the same way, a hyperlink on Android as an underlined text in the accent since Material 3 has no links. On iOS a `RadioButton` gets `CheckmarkRadioButtonSkin` and is a row of a list with a single choice: as wide as its parent lets it, the text at the start and a checkmark at the end of the selected one.

On iOS a `Button`, `ToggleButton`, `CheckBox`, `RadioButton` or `Hyperlink` that the finger slid off keeps its pressed look and still acts when the finger lifts within about 70 pt of it, as a UIControl does, unless a scroll or another gesture took that touch. On Android it lets go at its own edge.

### IconButton

`IconButton` is a 48x48 touch target around a 24x24 icon, for the bars and rows, and a screen reader says the icon's text. It runs its action on a tap and looks the same on both platforms apart from the theme's colors and fonts. An action that takes the button gets it, e.g. to show a sheet from it. `setBadge` puts a badge at the icon's top trailing corner as Compose's BadgedBox, `""` for a dot or a text such as a count, and null takes it away.

```java
var refresh = new IconButton(Icons.REFRESH, this::refresh);
var more = new IconButton(Icons.MORE, button -> actions.show(button));
```

### Cards

A `Card` is a `VBox` with the style class `card`: Material 3's filled card on Android and a grouped surface on iOS, both with the medium radius. `Card.Kind.OUTLINED` puts it on the page color with a border, `ELEVATED` raises it with a shadow, as the style classes `outlined` and `elevated` do on any region. While it has a shadow the card caches itself, so that a scrolling page does not draw the shadow again in every frame.

```java
var card = new Card(Card.Kind.ELEVATED, heading, body);
```

A `CardGrid` puts cards in as many columns as fit, each at least `minColumnWidth` wide (160 by default) as Compose's `GridCells.Adaptive`, so a phone shows two and a tablet more; a single column is narrower only when the grid is. Each card fills its column, and a row is as tall as its tallest card. With an `aspectRatio` all cards take that shape instead, and with the style class `photos` the gaps shrink to the hairline of a photo app. The grid lays out every card, also those out of view, so it suits a few dozen. A photo library needs a virtualized grid, which the library does not have yet.

```java
var products = new CardGrid(arm, gripper, base);
var photos = new CardGrid(thumbnails);
photos.setAspectRatio(1);
photos.getStyleClass().add(Styles.PHOTOS);
```

## Overlays

The seven overlays (`BottomSheet`, `ActionSheet`, `SceneDialog`, `Popover`, `Snackbar`, `SideSheet`, `PhotoViewer`) implement `Overlay`, as JavaFX's `PopupWindow`: `show`, `hide`, `isShowing`, `showingProperty`, `onShown` and `onHidden`. Callbacks follow one rule: a control's event is an `EventHandler<ActionEvent>` property (`onAction`), an overlay's `onShown` and `onHidden` are `Runnable` properties, set with `() ->` as a builder step's `Runnable`, and a result is a `Consumer<T>` passed to `show`.

### BottomSheet

A sheet over the bottom of the screen that `show` brings up over a fading scrim, through the shell above the node where there is one, and that a drag down or back closes. It holds grouped actions with an optional hint, choices with a check on the current one, a message with buttons, or a list in a `scrollArea` that scrolls below a fixed top. `ActionStyle.DESTRUCTIVE` marks an action as destructive and `ActionStyle.DISABLED` grays it out. An action closes the sheet and runs once it has gone. On a docked sheet, which stays, it runs at once.

A sheet shown while another shows stacks on top of it with its own scrim, as UIKit's sheet presented from a sheet and Compose's stacked ModalBottomSheets, and closing it returns to the one below as it was.

On iOS the sheet moves with UIKit's spring. On Android it moves as Compose's ModalBottomSheet with the Standard and Expressive motion schemes: it slides up from the bottom edge on the DefaultSpatial spring, goes back down on FastEffects, and a drag that lets it go flings it away on DefaultSpatial with the finger's speed. With the Views scheme it moves as Views' BottomSheetDialog, whose window rises a little while it fades in.

By default the sheet rests at its whole height, as tall as its content up to most of the screen. `detents(Detent.MEDIUM, Detent.LARGE)` lets it rest at part of its height as well, as the detents of UISheetPresentationController and the partially expanded state of Compose's ModalBottomSheet: about half the screen on iOS, half the sheet and at most half the screen with Compose's motion schemes on Android, BottomSheetBehavior's peek height with the Views scheme. `Detent.height(240)` rests it at a fixed height, as UIKit's custom detent and Compose's peek height, at most the whole sheet, and the sheet orders its detents by the height each has on the screen.

It opens at the smallest, a drag or a fling moves it between them or away from the smallest, and a drag up below the largest moves the sheet before its content scrolls. `selectedDetentProperty()` is where it rests, which the app can set to move it or, before the sheet shows, to open it at another detent. It goes back to null when the sheet closes, so the next show opens it at the smallest again, as Compose's show().

On Android with Compose's schemes back first takes it from the largest down to the medium one. Where Compose's spring overshoots the largest detent the sheet stops at its top, while Compose stretches the sheet over the gap.

`closeAction` adds a close button to the title row and `headerAction` an action such as Done at its trailing end, which moves the close button to the leading end, as an iOS sheet's navigation bar and Material's full-screen dialog have them. `footer` keeps the main buttons at the bottom, above the safe area and the keyboard, while the content scrolls on under them.

```java
new BottomSheet("Arm")
        .section("Actions")
        .action(Icons.REFRESH, "Restart", "takes a few seconds", this::restart)
        .action(Icons.CLOSE, "Remove", null, this::remove, ActionStyle.DESTRUCTIVE)
        .show(shell);

new BottomSheet("Modules").detents(Detent.MEDIUM, Detent.LARGE).scrollArea(modules).show(shell);
```

`page.setBottomSheet(sheet)` docks a standard bottom sheet on a page instead, as Compose's BottomSheetScaffold and UIKit's sheet up to its `largestUndimmedDetentIdentifier`. It shows with the page without a `show` and without a scrim, rests at its smallest detent as a peek, often a `Detent.height`, and a drag moves it between its detents as the modal sheet's does but never away. The content above it takes taps, a tap there leaves the sheet where it is, and `hide()` does not close it. It rests where it was when the page shows again, and `setBottomSheet(null)` takes it off, after which it reports `onHidden`. Over a floating tab bar it rests above the bar.

```java
page.setBottomSheet(new BottomSheet("Nearby modules").detents(Detent.height(96), Detent.MEDIUM, Detent.LARGE));
```

### ActionSheet

A choice among a few actions for what the user just did. On iOS it is UIAlertController's action sheet of iOS 27. `show(button)` presents it from a source as a popover pointing at the button, 240 pt wide and without Cancel, which grows out of the arrow and shrinks back into it while it fades, a tap outside or back dismiss it. A centered one, `setCentered(true)`, shows without a source as the alert's card in the middle of the screen with the title, the message and the actions as stacked capsules, Cancel the last of them, and it zooms in from 120 % and fades as the alert does. Under Reduce Motion both only fade.

On Android both are Material's modal bottom sheet with the actions as rows and no Cancel, the scrim, a drag or back dismiss it instead. A tapped action closes it, then runs.

The actions are the list `getActions()` of `Action`, which `action` adds to. `ActionStyle.DESTRUCTIVE` draws an action red and `ActionStyle.DISABLED` grays it out and ignores its taps, as a disabled UIAlertAction. `ActionSheet.confirm(button, title, message, action, style, run)` shows one action from the button that confirms what the user just did, with the arguments of `SceneDialog.confirm`.

```java
new ActionSheet("Arm", "3 modules")
        .action("Share", this::share)
        .action("Delete", this::delete, ActionStyle.DESTRUCTIVE)
        .show(button);
```

### SceneDialog

A `DialogPane` over a scrim inside the scene, instead of the window that `Dialog` and `Alert` open, so it moves like the platform's alert and stays within the app's bounds on the phones. On iOS it is UIAlertController's alert of iOS 27, a card 320 pt wide, which fades in while it shrinks from 120 %. On Android it is Material 3's basic dialog, which grows from 86 %, and a tap on the scrim cancels it as well. A button closes it with its `ButtonType`, back with the cancel button's type or null. `setCancelable(false)` leaves only the buttons.

While the keyboard is up it sits in the middle of what the keyboard leaves of the root. A card taller than that room keeps its height, gives up its margins and ends on the keyboard, so its buttons stay above it and its top is what leaves the root.

`alert`, `confirm`, `prompt` and `choose` show at once and return the dialog, `alert` with the buttons given, OK without any, for a message that needs no answer. The constructors build one without showing it, `new SceneDialog(title, message, buttons...)` as `Alert`'s and `new SceneDialog(pane)` for the app's own `DialogPane`, which `show(from, onResult)` shows.

An app's own `Dialog` or `Alert` shows the same way through `SceneDialog.show(dialog, shell, result -> ...)`, with its pane, buttons, result converter and filters, and gets its result in the callback. Its stock `show()` and `showAndWait()` still open the desktop's window, which on a phone is a bare panel without scrim or motion. On Android a stock `Dialog` that is left open while the app goes to the background and the phone is then rotated leaves a black landscape screen until the phone is rotated back. The adapter is not affected.

On Android every `DialogPane` ends in text buttons with the dismissing action before the confirming one, through `MaterialButtonBarSkin`, unless the app sets the button bar's own order. On iOS its actions are capsules through `CupertinoButtonBarSkin`, two side by side with Cancel first, three or more stacked with Cancel last, with the same exception.

```java
SceneDialog.confirm(shell, "Delete arm?", "Its modules stay connected.", this::delete);
```

### Popover

Content in a bubble that points at the control that opened it, below it where it fits, then above or beside it. On iOS it is UIPopoverPresentationController's popover with its arrow, on Android, where Material 3 has none, a menu's surface without an arrow. At the compact width both show the content in a bottom sheet instead, as UIKit adapts a popover on a phone, and one that shows moves between the bubble and the sheet when the width class crosses compact, e.g. on a rotation. The root's keyboard pushes the bubble up, and content taller than the bubble scrolls in it. A tap outside or back closes it.

```java
var popover = new Popover(filters);
button.setOnAction(event -> popover.show(button));
```

### Snackbar

A short message about something that just happened, with at most one action, that goes away by itself after 4 s or the time given to `duration`. On Android it is Material's snackbar, a dark bar above the tab bar or the FAB that fades in while it grows. iOS has no snackbar, so it is a light banner like a notification that slides down from under the status bar. A swipe dismisses it and a finger on the bar holds it until it lifts. A new one on the same root waits until the one showing and those before it have gone, as Compose's SnackbarHostState queues them, and back leaves it alone, as Android's does. With the Views scheme on Android it sends the one showing away instead and only the newest waits, as Views' SnackbarManager.

The action is a text button with `actionText` that fires `onAction`, which `action(text, runnable)` sets both of, and `dismissActionVisible` adds Compose's close icon after it. A tapped action closes it, then runs. `show(from, onResult)` also reports once how it went, as Compose's SnackbarResult: `ACTION_PERFORMED` after the action has run, or `DISMISSED` when it timed out, was swiped or hidden, or another one sent it away. It reports as it starts to leave, not after its exit motion, so an undo deletes for good on `DISMISSED` and needs no listener on the snackbar's parent.

```java
new Snackbar("Arm deleted").action("Undo", this::restore).show(shell, result -> {
    if (result == Snackbar.Result.DISMISSED) {
        deleteForGood();
    }
});
```

### PhotoViewer

Photos over the whole screen on a black backdrop, after the Photos apps of both platforms: pinch or double tap to zoom, drag to pan, swipe between the photos and down to close. A tap shows or hides its bars, the `topBar` with a close button by default, an optional `bottomBar` with e.g. share and delete, and the caption of `captionFactory`. Given a `thumbnailLookup` from an index to the thumbnail on the screen, the photo grows out of the tapped thumbnail and shrinks into the one of the photo it closes on, as iOS Photos and Google Photos do, otherwise it fades.

```java
var viewer = new PhotoViewer(photos);
viewer.setBottomBar(actions);
viewer.setThumbnailLookup(grid.getChildren()::get);
viewer.setSelectedIndex(index);
viewer.show(thumbnail);
```

## Inputs

### Text fields

Plain `TextField`, `PasswordField` and `TextArea` get the caret in the accent with the platform's blink and the phones' handles at the ends of a selection. On the phones the caret shows and blinks only while the keyboard is up for the field (`MobileTheme.Host.setSystemKeyboardOwner`), as a native field that is not the first responder has none, so a field that keeps the focus with the keyboard down draws nothing at rest.

- On iOS that is `CaretTextFieldSkin` and `CaretTextAreaSkin`, with UIKit's blink and lollipop handles. The field's outline there is a third of a point, which is one device pixel on 3x iPhones and a lighter single pixel on 2x devices (iPads, older iPhones).
- On Android a text field gets `MaterialTextFieldSkin`, Material 3's outlined field whose prompt text is the label that floats onto the outline once the field has focus or text, with Material's blink and teardrop handles.

Under a `MobileRoot` the handles of the focused field are drawn on a layer of the root above the app, as the platforms draw theirs in windows of their own, so a finger takes a knob that hangs over the field below. They take the theme's `-color-primary`, or that of the field's `dark-scheme` or `light-scheme` container, not one that is set on a single field. A handle that is dragged past the other one takes the selection to its far side, as in UIKit and in Android's browser text, and with `-mobile-handles-cross: false` on a field it stops one character before the other, as in Android's EditText.

A lens shows the text under the finger there too, larger: UIKit's loupe while a finger rests on the text or drags an end of the selection, Android's magnifier while a finger drags a handle or, after resting on the text, moves over it.

A finger that rests on the text of an iOS field takes the caret along under the loupe, and where it rests near the caret the caret stays and the edit menu comes up when it lifts. On Android it selects the word, or puts the caret on the empty space after the text, and the handles and the toolbar come when it lifts. A double tap selects the word, and a second tap that stays down and drags takes whole words along, up to the one under the finger. A triple tap selects the paragraph, which is all of a single-line field.

The edit menu is drawn on the root's menu layer, above the handles, at UIKit's distances from the line and the handles on iOS, where it fades in and the one after a tap on the caret waits out a double tap. Without a `MobileRoot` it is a popup window. A finger gives a text field or area the focus when it lifts as a tap, so a scroll of the page or of an area that starts on it leaves the keyboard down.

A `PasswordField` shows the character just typed for a second and a half before masking it, as Compose's secure field and UIKit's secure entry do, on Android while the system's Show passwords setting is on and always on iOS, which has no such setting. On iOS a character typed over a selection is masked at once, as UIKit's is (`-mobile-reveal-over-selection`). `-mobile-reveal-last-typed: false` on a field turns the reveal off, and on the desktop and in kiosk mode it is off unless the app turns it on with `MobileFx.setShowPasswords(true)`.

The software keyboard and its input come from `mobilefx-host`.

```java
var name = new TextField("Ada Lovelace");
name.setPromptText("Name");
```

### OnScreenKeyboard

The phone's software keyboard drawn in the scene, for a desktop without one: the iPhone's keyboard on the iOS platform and Gboard's on Android, with their pages of digits and symbols. It is only the keys. It hands what they type to `onType`, `onDelete`, `onReturn` and `onDone` and leaves the text, the focus and its motion to its host, as the desktop keyboard of `mobilefx-host` does. `setKeys` takes the `InputTraits.Keys` of a field, `setReturnKey` the return key, and `setLocale` the language whose letters it shows, e.g. German's QWERTZ.

```java
var keyboard = new OnScreenKeyboard();
keyboard.setKeys(InputTraits.Keys.NUMBER);
keyboard.setOnType(key -> field.appendText(key));
keyboard.setOnDelete(() -> field.deletePreviousChar());
```

### FormField

A text field with its label above it and a problem below it, e.g. a malformed address. `setProblem` shows the message and marks the field `:invalid`, null clears it. `getText()` is the text as typed, empty for none. The field takes the focus only on a tap, so a form does not open the keyboard when it shows.

`FormField.multiline()` makes one whose field is a `TextArea`, one row tall until its text grows it, without a limit by default, so `getField()` is a `TextInputControl`. `setMinRows` and `setMaxRows` bound its rows as Compose's `minLines` and `maxLines`, the minimum winning over a lower maximum. A single-line field ignores both.

`onAction` runs on Return as a `TextField`'s on every kind of field, and on a multiline one, as Compose's `TextField` with an `imeAction`, only once `InputTraits.setReturnKey` on its field sets an action key. Until then Return is a new line.

On Android it is an outlined field whose label rests on the first line and floats to the outline, as Compose's `OutlinedTextField` with several lines.

```java
var address = new FormField("Address", "10.0.0.");
address.setProblem("Not an IP address");
```

### OneTimeCodeField

A box per digit of a code sent by message, six by default (`length`), as Apple's two-factor sign-in shows them. Neither UIKit nor Compose has one. The boxes show one text field laid over them, so the keyboard, paste and the edit menu work as in any field: a digit goes after the last one wherever the caret was, backspace takes the last one, and a whole code pasted or filled in replaces the digits there.

It sets `InputTraits.Keys.ONE_TIME_CODE` on its field, the number pad (on the iPad the full keyboard, whose bar has room for the code) with the code that iOS (`textContentType` `oneTimeCode`) and Android (the autofill hint `smsOTPCode`) offer from a message, as far as the platform library's host passes it on. Reading the SMS itself needs Google Play services and is not part of the library. `onComplete` is called once the last box is filled, and `setInvalid(true)` marks a wrong code until the next edit.

```java
var code = new OneTimeCodeField();
code.setOnComplete(event -> verify(code.getCode()));
```

### Input masks

`InputMasks` makes `TextFormatter`s that put a pattern's separators into a field while it is typed in, for card numbers, IBANs or a national form such as `pattern("(###) ###-####")` for one country. In a pattern `#` takes a digit, `A` a letter and `*` either, letters in upper case, and anything else is a separator that shows once a character after it is typed. Pasted text keeps what fits, a backspace over a separator takes the character before it, and the formatter's value is the text without separators.

`install` sets one on a field, a `FormField`'s too, keeps the text that is there and asks for the number keyboard where the pattern takes digits only, and for `Keys.CHARACTERS` (upper case letters and digits without corrections) where it takes letters. `card()` switches to American Express' groups of four, six and five digits for a number that starts with 34 or 37.

`phone()` has no pattern and takes a number of any country the way the field of iOS Contacts does: digits, a `+` in front, and spaces, dashes, dots and parentheses where they are typed, at most 15 digits. It asks for the phone pad, whose number from the contact card the system offers to fill in and which lands unchanged. Its value is the `+` and the digits, with no validation, so an app that checks the number shows its problem with `setProblem`.

```java
var card = new FormField("Card number", "");
InputMasks.install(card.getField(), InputMasks.card());
InputMasks.install(phone.getField(), InputMasks.phone());
```

### SearchBar

A field for a search query with a magnifying-glass icon in front and a clear button behind the text, which expands into a search view over the `MobileRoot` while the search is active. A tap on the field or typing into it starts the search, the focus alone does not, since JavaFX focuses a scene's first control when its window shows.

On Android it is Compose Material 3's SearchBar: the view grows from the bar to the whole screen with the field at the top, a back arrow in place of the magnifying glass, a divider and the results below it, on Compose's motion scheme springs or with Views' timings under the Views scheme. On iOS it is UISearchController with the UISearchBar of iOS 27: the field moves to the top of the bar, the shell's page goes up with it, a round close button labeled Close appears beside the field, and the results show over the page once there is text. Without results the page stays live under the field, for a page that filters itself.

Back, Escape and a navigation end the search and keep the text, the close button also clears it. The app listens to the text, to Enter through the editor's action and to `expandedProperty()`, and may set it itself.

`getScopes()` adds UISearchBar's scope bar from two titles on, a segmented control below the field on iOS and a row of filter chips above the results on Android, where Material has none. `getActions()` takes nodes inside the field's end, e.g. a microphone.

```java
var search = new SearchBar();
search.setResults(resultsList);
search.getScopes().setAll("All", "Connected", "Offline");
search.textProperty().addListener((obs, old, text) -> filter(text));
search.getEditor().setOnAction(event -> submit(search.getText()));
page.getTopAppBar().setSearch(search);
```

In a `TopAppBar` it takes the title's place on Android, as Compose's AppBarWithSearch, and on iOS it sits below the medium or large title as UINavigationItem's stacked search bar, scrolls away with the title and snaps with it at rest. iOS leaves it out below a small title. A result that pushes a page ends the search, where UIKit keeps it active under the pushed page.

### Switch

The on and off state of a setting, a `ToggleButton` with the style class `switch` that `SwitchSkin` draws as a track with a thumb. On iOS it is UISwitch at 51x31 pt, its thumb moves with a spring that a quick second tap turns around midway. On Android it is MaterialSwitch at 52x32 dp, which moves in 250 ms. The text does not show, the row around the switch says what it does. Any `ToggleButton` with the style class looks the same.

```java
var wifi = new Switch();
wifi.setOnAction(event -> setWifi(wifi.isSelected()));
```

### Slider

A plain `Slider`. On iOS it gets `CupertinoSliderSkin`, a UISlider where only the thumb moves the value, a tap on the track does nothing, a value set by code springs the thumb there and the track is tinted from its minimum up to the thumb. On Android it gets `MaterialSliderSkin`, Material 3's slider with the active track up to the handle, a gap on either side of it and a stop dot at the end. There a tap on the track jumps the value, and a slider that snaps to its ticks shows the value in a bubble over the pressed handle.

Icons at a slider's ends are an `HBox` with the icons beside the slider, as UISlider's value images were only decorative. The newer Control Center form with the icons inside the track is not part of the library. A vertical slider, as Compose's `VerticalSlider` (public from material3 1.5), is a `Slider` with `Orientation.VERTICAL`, which both skins draw with the minimum at the bottom, and a drag of its thumb is the slider's, not the page's scroll.

```java
var volume = new Slider(0, 100, 40);
volume.setOrientation(Orientation.VERTICAL);
```

### RangeSlider

A range between a low and a high value with a thumb for each, e.g. a filter from 20 to 80 %. On Android it is Material 3's range slider, whose handles narrow while pressed, a tap jumps the nearer thumb there and a snapping slider shows the value over the pressed handle. iOS has no range slider and gets two UISlider thumbs on one track, which follow the finger from where it grabbed them. Low stays between min and high and high between low and max, so a value past the other stops there: raise high before low when both move up. `snapToTicks`, `majorTickUnit` and `blockIncrement` work as on `Slider`.

```java
var range = new RangeSlider(0, 100, 20, 70);
range.lowProperty().addListener(obs -> filter(range.getLow(), range.getHigh()));
```

### Joystick

An on-screen stick for driving a robot with a thumb. Neither platform has one in its controls, so it looks like the thumbstick of Apple's `GCVirtualController` on both: a translucent base in a hairline ring, so it also shows on a card, and a thumb disc of half its size, no text, with Material 3's colors on Android. The thumb follows the finger up to the base's rim and springs back to the middle when it lifts, under reduced motion it jumps back. While a finger holds it the base fills a step stronger and the thumb grows a little, and `active` is true, which a robot can take as its deadman.

`x` and `y` go from -1 to 1, with up positive as on a game controller, and drop to 0 the moment the finger lifts. A dead zone around the middle gives 0 (`deadZone`, 10 % of the reach by default), an axis lock moves the thumb only sideways or only up and down in a pill-shaped base, and a dynamic stick appears where a thumb goes down anywhere in its area and is gone when it lifts. A finger feels a tick where it leaves the dead zone and at the rim, unless `hapticFeedback` is off.

Each stick follows its own finger by its touch point, so two of them work at once, and a drag that starts on one never scrolls the page around it. The style classes `small` and `large` size it, and `on-media` draws it in white for a stick over a camera view.

```java
var drive = new Joystick();
var steer = new Joystick();
steer.setAxis(Joystick.Axis.HORIZONTAL);
drive.yProperty().addListener(obs -> robot.setSpeed(drive.getY()));
```

### Spinner

A plain `Spinner`. It gets `StepperSkin` with the value at the start and both buttons side by side at the end, a button disabled while the value sits at its bound. On iOS that is a UIStepper with minus and plus. Material 3 has no stepper, so on Android it stays an outlined field with its arrow buttons, each a 48 dp target. On iOS a tap steps when the finger lifts and a held button repeats with UIStepper's delays, on Android a button steps at the press and repeats with the spinner's `initialDelay` and `repeatDelay`.

An editable spinner types its value on both, with the number keys it sets through `InputTraits.setKeyboard`. The editor of a spinner of integers or doubles keeps what is typed or pasted to the characters of its number, as an Android `EditText` for numbers does on both platforms: digits, for doubles one decimal separator of the format locale, for a negative minimum one minus in front. The other characters of a pasted text are left out. It does so with a `TextFormatter` on the editor that goes with the skin. An editor that has the app's own `TextFormatter` keeps it and its rules. A finger on a button leaves the focus where it is, so the keyboard comes up only for a tap on the value.

### SegmentedControl

A row of mutually exclusive choices of equal width. The segments are `ToggleButton`s in the control's `ToggleGroup`, which keeps one selected once one is. On iOS it is UISegmentedControl, a gray track whose raised indicator springs to the new selection. On Android it is Material 3's outlined segmented buttons, whose tonal indicator jumps as Material's does.

```java
var period = new SegmentedControl("Day", "Week", "Month");
period.setSelectedIndex(1);
period.selectedIndexProperty().addListener(obs -> show(period.getSelectedIndex()));
```

With the selection mode `MULTIPLE` the segments leave the group and each toggles on its own, Material 3's multi-choice segmented buttons with a check in each selected one on Android and on iOS, whose UISegmentedControl picks one only, each selected segment raised on its own. The app reads each segment's `selectedProperty()`, `selectedIndex` is the lowest selected one, and a limit on how many is the app's own.

```java
var views = new SegmentedControl("Charts", "3D", "Video");
views.setSelectionMode(SelectionMode.MULTIPLE);
views.getSegments().get(0).setSelected(true);
```

### Chips

`FilterChip` is a compact on and off filter, a `ToggleButton` with the style class `chip`: Material 3's filter chip on Android with a check in front while selected, a capsule on iOS, gray and in the tint while selected. `InputChip` is an entered value with a close button after the text, e.g. a recipient or a tag, Material 3's input chip on Android and a token like a mail recipient on iOS. `AssistChip` is a suggested action with an icon before the text, Material 3's outlined assist chip on Android and a plain capsule button on iOS. The last two are buttons with the style classes `chip` and `input` or `assist`. Without an icon an `AssistChip` is Material 3's suggestion chip.

`MenuChip` is a filter of several values, a `MenuButton` with the style classes `chip` and `menu-chip`: Compose's filter chip with a drop-down arrow on Android, a pop-up capsule button with its chevrons on iOS. The app sets its text to the chosen value, and it shows selected while one of its `CheckMenuItem`s is. The style class `elevated` lifts a chip on Android with a fill and a shadow, as Compose's elevated chips, and changes nothing on iOS. Compose has no elevated input chip, so it has no effect on an `InputChip`.

```java
var grippers = new FilterChip("Grippers");
grippers.setSelected(true);
var tag = new InputChip("Arm", () -> removeTag("Arm"));
var add = new AssistChip(Icons.ADD, "Add module", this::addModule);
var size = new MenuChip("Any size", new CheckMenuItem("Small"), new CheckMenuItem("Large"));
```

A `ChipGroup` picks one of several values with `FilterChip`s, Material's choice chips: at most one chip is on, a tap on another moves the choice there and a tap on the selected one keeps it. On iOS, which has no chips, a `SegmentedControl` or a menu answers the same question. The chips go into the app's own row, e.g. a `FlowPane`, and the value starts as null, which can have a chip of its own such as "All".

```java
var sizes = new ChipGroup<>(Arrays.asList(null, "Small", "Large"), size -> size == null ? "All" : size);
sizes.valueProperty().subscribe(size -> filter(size));
var row = new FlowPane(8, 8, sizes.getChips().toArray(Node[]::new));
```

## Pickers

### WheelPicker

One column of values on a wheel that a finger spins, which keeps going for the distance UIScrollView's deceleration would cover and then springs onto the nearest row. It is UIPickerView's drum, and Android, which has no wheel of its own, shows the same drum as a borrowed iOS idiom. The selection changes when the wheel comes to rest, a tap on a row turns to it, and a `StringConverter` gives the rows their text. The wheel ends at its first and last row unless `setWrapAround(true)` makes it endless. Several side by side make a picker of their own.

```java
var hours = new WheelPicker<>(IntStream.range(0, 24).boxed().toList());
hours.setSelectedIndex(9);
hours.selectedIndexProperty().addListener(obs -> setHour(hours.getSelectedItem()));
```

### TimePicker

A time of day, as UIDatePicker's wheels on iOS and as a field that opens Compose Material 3's time picker dialog on Android. On iOS the wheels for the hour, the minute and, on a 12 hour clock, AM or PM lie under one band. On Android the field shows the time, a tap opens `TimePickerDialog` with the clock dial, and OK takes the time. The dial picks the hour first and then turns to the minutes, a tap goes to the nearest hour or five minutes and a drag to any minute in the step, and a 24 hour clock has the hours 12 to 23 on an inner ring. The keyboard button bottom left switches to two text fields, and the dialog can also be shown by itself.

The clock and the order of the wheels follow the format locale unless `setUse24Hour` says otherwise, and `setMinuteStep` gives the minute wheel and the dial's drag steps that divide 60, up to 30. The clock is the locale's hour cycle where it has one, as in `en-US-u-hc-h23`, which is how the phone's 24 hour setting arrives. The hour and minute wheels are endless. AM or PM changes each time a finger or a fling takes the hour wheel between 11 and 12, and the value with it, the minutes turn by themselves. Otherwise the value changes when a wheel comes to rest, and it has no seconds.

```java
var alarm = new TimePicker(LocalTime.of(21, 45));
alarm.setUse24Hour(true);
alarm.setMinuteStep(5);
```

### WheelDatePicker

A date on wheels for the month, the day and the year, in the order of the format locale, the iOS form of UIDatePicker's wheels. On Android prefer `DatePicker`, which opens Material 3's date picker. It is the compact alternative to a calendar. The wheels list only the months and days between `min` and `max`, a day past the end of the month moves to its last day, and the value changes when a wheel comes to rest. The month and day wheels are endless while they list a whole year and month.

```java
var date = new WheelDatePicker(LocalDate.now());
date.setMin(LocalDate.now().minusMonths(6));
date.setMax(LocalDate.now());
```

### CalendarView

A month of days to pick a date from, one implementation for both platforms in the look of UICalendarView and the inline UIDatePicker on iOS and of Material 3's date picker on Android. The chevrons and a sideways swipe change the month, which slides over, and a tap on the month and year shows wheels for both. Days outside `min` and `max` are disabled. The weeks start on the first day of the format locale's week, with the weekdays named as UIKit does on iOS (MON) and as Material does on Android (M), which `-mobile-weekday-style: short-standalone` or `narrow-standalone` changes per calendar. The action runs when the user picks a day, also the one already picked.

```java
var calendar = new CalendarView(LocalDate.now());
calendar.setMin(LocalDate.now());
calendar.setOnAction(event -> book(calendar.getValue()));
```

### DatePicker

A plain `DatePicker` gets `CalendarDatePickerSkin`, which shows a `CalendarView` in its popup instead of the stock calendar. A pick closes it. Below a `MobileRoot` the calendar is drawn in the scene like a menu: it drops below the field where it fits, else above it, stays clear of the system bars given to `MobileTheme.Host.setSystemSafeArea` and of the keyboard, and keeps its height, so without room on either side of the field it lies over the field. Without a root it shows in the popup window of JavaFX, which places it.

In the Android theme it takes the keyboard down through `MobileTheme.Host.setSystemHideKeyboard` while the field keeps the focus, as Material's date picker is a dialog over which no keyboard shows. Its field asks for the keys of a date through `InputTraits.setKeyboard`. A date picker with a day cell factory or another chronology keeps the stock calendar in its popup window, which knows them, and the calendar has no week numbers.

### ColorGrid

A color picked from a grid of swatches like the grid of UIColorPickerViewController, on both platforms: a row of grays from white to black over the hues from dark to light, 12 per row, inside a hairline so the white and the black swatch show on a page of their color. `SWATCHES` lists the colors row by row and `SWATCH_NAMES` what a screen reader says for each. A color that is not a swatch shows no selection.

```java
var color = new ColorGrid();
color.setValue(ColorGrid.SWATCHES.get(4 * ColorGrid.COLUMNS + 2));
color.valueProperty().addListener((obs, old, value) -> paint(value));
```

## Lists

### ListItem

A list row with an optional leading node, a title over a muted subtitle, a trailing node such as a tag or a switch, several of them in an `HBox`, and an accessory at the end. The whole row is the touch target while it has an `onAction` handler or its `gestures()` are used, a plain row leaves the taps to its buttons, and a tap runs the tap of `gestures()` and fires `onAction`. `setContent` puts a node under the text, e.g. a slider or a progress bar, several of them in a `VBox`.

On iOS it is a UITableViewCell, with a gray highlight that fades after the release and a separator inset to the text. On Android it is Material 3's list item with the ripple and without dividers, unless the row or an ancestor has the style class `dividers`. The `DISCLOSURE` accessory is iOS's chevron of a row that opens a page and shows nothing on Android, `CHECKMARK` is a check in the accent and `DETAIL` an info button that fires `onDetail`.

```java
var row = new ListItem();
row.setTitle("Arm");
row.setSubtitle("3 modules");
row.setTrailing(new Tag(Tag.Kind.WARNING, "40 C"));
row.setAccessory(ListItem.Accessory.DISCLOSURE);
row.setOnAction(event -> shell.push(new ArmPage()));
```

### ListGroup

Rows under an optional header, inset from the sides with rounded outer corners: UITableView's inset grouped section on iOS and Compose's segmented list items on Android, as SwiftUI's `Section`. `setFooter` adds a muted text under the rows, which wraps. A page of groups goes into `Page.groupedScrollPane` for the grouped background.

```java
var robot = new ListGroup("Robot", ListItem.toggle("Connected", connected), new ListItem("Firmware", "1.4.2"));
robot.setFooter("Changes apply on the next start.");
page.setContent(Page.groupedScrollPane(new VBox(robot, about)));
```

### ListSection

The header of a section of rows, UITableView's section header and the header of Compose's lists. `setSticky(true)` pins it at the top of a scrolling pane until the next one pushes it up. As an item of a `ListView` its cell is no list item, so a tap on it selects nothing.

```java
var arms = new ListSection("Arms");
arms.setSticky(true);
rows.getChildren().addAll(arms, new ListItem("Arm 1"), new ListItem("Arm 2"));
```

### SectionIndex

A narrow strip of the sections' titles at the trailing edge of a list, UITableView's section index on iOS, where a tap or a drag along it picks the section under the finger, with a haptic for each new one. Android has none, so there it is a borrowed idiom in Material's type and colors. Given a `ScrollPane` and its `ListSection`s it jumps the pane to each header, given only titles it runs `onAction` with `getSelectedIndex()`. The app places it over the list's trailing edge.

```java
var index = new SectionIndex(scroll, arms, grippers, bases);
var indexed = new StackPane(scroll, index);
StackPane.setAlignment(index, Pos.CENTER_RIGHT);
```

### SwipeRow

A row that a finger drags to the left to uncover actions behind it, like the mail lists of both platforms. Let go past half of the actions or with a flick and it stays open, otherwise it goes back, and a tap on the open row closes it. So does a touch anywhere else: on iOS that is all the touch does, as in a UITableView, on Android it also taps or scrolls what it hit. A button in the row lets go of its press once the row swipes.

On iOS the row follows the finger past its actions, and let go past about half of its width it runs the first action, the one at the edge, like UIKit's full swipe. On iOS it settles with a spring that keeps the finger's speed, on Android in 200 ms on Material's standard curve. `ActionStyle.DESTRUCTIVE` draws an action red, a swipe action cannot be `DISABLED`. `setSwipeEnabled(false)` closes the row and ignores drags, e.g. while the list selects. `reset()` closes the row with its motion, `reset(false)` at once, e.g. in a list cell that takes another item.

```java
var swipe = new SwipeRow(row)
        .action(Icons.REFRESH, "Again", this::repeat)
        .action(Icons.CLOSE, "Delete", this::delete, ActionStyle.DESTRUCTIVE);
```

The actions are the lists `getActions()` and `getLeadingActions()` of `Action`, from the edge inwards, and `action` and `leadingAction` add to them. A change closes the row and the next swipe shows the new actions, as UIKit asks for a row's actions at each swipe, so an action can come and go with the state of what the row shows.

```java
var remove = new Action(Icons.CLOSE, "Remove", this::remove, ActionStyle.DESTRUCTIVE);
module.onlineProperty().subscribe(online -> {
    if (online) {
        swipe.getActions().remove(remove);
    } else if (!swipe.getActions().contains(remove)) {
        swipe.getActions().add(0, remove);
    }
});
```

### PullToRefresh

Pulling a list down past its top shows a refresh indicator, UIRefreshControl's plain spinner on iOS, whose spokes show one by one as the pull goes on, and Material's disc with an arrow on Android, and letting go past the threshold refreshes. The indicator follows the finger at half its speed. On iOS the list goes down with it, as under a UIRefreshControl, on Android the list stays where it is and the indicator comes down over it, as in a SwipeRefreshLayout.

The refresh returns false when it cannot run right now, and the second constructor's `busy` keeps the indicator turning until a longer refresh is done. The pull is a `StackPane` with the scroll pane and the indicator, and takes the place of the scroll pane in the layout, e.g. as the page's content. The scroll pane has its content already. A `ListView` goes in the same way, with the theme's list skin.

```java
var scroll = new ScrollPane(rows);
var pull = new PullToRefresh(scroll, this::refresh);
setContent(pull);
```

### ScrollPane and ListView

A plain `ScrollPane` gets `ScrollingScrollPaneSkin` and a plain `ListView` `ScrollingListViewSkin`, which a finger scrolls once a drag passes the touch slop, go on after the release as far and as long as the platform's fling, UIScrollView's on iOS and RecyclerView's on Android, and show a thin scroll bar only while they move. On iOS the bar is UIScrollView's indicator, a thumb of 3 pt that stays 3 pt off the edge, with no track behind it. On Android the fling is the one of AOSP's OverScroller, and a vendor's own lists on the same phone may differ, as One UI's go farther after a slow flick. A press during a fling stops it and is no tap, and a tap on a list cell selects it even when the finger moved a little.

Past an edge iOS has UIScrollView's rubber band and bounce, also for content shorter than the pane, and Android the stretch of Android 12's edge effect, only when the content overflows. A `ScrollPane` scrolls sideways when only its horizontal bar may show or when its content overflows only sideways, e.g. a plot in a page, and leaves a drag up or down to the page around it. A list inside a list of the same direction scrolls by itself while it overflows, a drag that starts at its end goes to the outer one, and a `TextArea` keeps its stock scrolling, since its drags select text. A pane whose drags the app handles itself, e.g. plots it pages through, goes without the finger scrolling with `Scrolling.ownsDrags(pane)`, before or after its skin is made.

On iOS a `ListView` looks like a plain UITableView, without a frame and with a line under each row that starts and ends at the margins like the text. On Android it keeps its outline and has no dividers. Its rows are as wide as the list, as UITableView's and LazyColumn's, so a long line ends in an ellipsis instead of pushing what trails it out of view. A cell that shows a `ListItem`, as its graphic or in a `SwipeRow`, takes the row's height and divider in place of the list's row height and line.

A row with an `onAction`, e.g. one that opens a page, takes no selection by itself, as Compose's clickable ListItem, so a tapped row is not still selected on the way back, and the `ListItem` shows the press. A row without one still selects.

`Scrolling.setOnEndReached(scroll, handler)` runs the handler once the scroll comes within one viewport of the end of its content, as React Native's onEndReached, e.g. to load the next page of a feed. It runs once per approach, again after the content got longer or the scroll came back, and also for a first page shorter than the screen. A `ListView` gets the same by its items with the theme's list skin, at a distance estimated from the rows that show.

`Scrolling.setOnStartReached(scroll, handler)` is its twin at the start, e.g. for a chat that loads older messages above. It runs once the scroll has left the start and comes within one viewport of it again, so a list or page that simply starts at its top does not run it, and again after more came in above. Items that come in above the rows in view leave those rows where they are, as Compose's LazyColumn keeps its first visible item, and a list whose rows stack from the end, as a chat's, counts from its start also when its rows are shorter than the list. A `ScrollPane` keeps its offset instead, so content added above moves what shows.

### Carousel

A row of items, e.g. image cards, that a finger scrolls sideways, Material 3's carousel on both platforms. `MULTI_BROWSE` shows large items from the start, then a medium and a small one, which grow and shrink as they scroll, `HERO` one large item and a small one, and both come to rest on an item. `UNCONTAINED` items have the same width and come to rest anywhere, after a flick as far on as a scrolling page of the platform. Each item is clipped to its shape, not scaled. iOS has no carousel of its own and gets this one with its radius and the paging of its scroll views. `indexProperty()` is the first large item and scrolls there when set.

```java
var carousel = new Carousel(cards);
carousel.setLayout(Carousel.Layout.HERO);
```

### Pager

Pages as wide as the pager, one at a time, that a finger drags sideways onto the next, as Compose's `HorizontalPager` and the scroll style of UIPageViewController. A release comes to rest on the page before or after the finger, on iOS where a paged UIScrollView's deceleration would stop and on Android on in the direction of a flick or else on the nearer page, and either moves a page at most. `selectedIndexProperty()` is the page on screen and moves there when set or by `select`, on the same spring as after a release, in place with a cross-fade under `CROSS_FADE` and at once with animations `OFF`.

Unlike JavaFX's `Pagination`, which builds a page when it shows, every page stays in the scene at the full size and the ones out of sight are hidden, so e.g. the axes of plots on hidden pages keep up. `setPannable(false)` leaves sideways drags to the content, e.g. a plot that a finger scrubs, and the pages then move only by code. A `PageIndicator` shows the dots, and a screen reader reads the page that shows and scrolls a page at a time.

```java
var pager = new Pager(charts);
var dots = new PageIndicator(pager);
next.setOnAction(event -> pager.setSelectedIndex(pager.getSelectedIndex() + 1));
```

### ImageRegion

An image that fills a region, as UIImageView and Compose's Image, e.g. an item of a `Carousel` or a `Pager` or a tile of a photo grid. `CROP`, the default, scales it to fill the region and cuts it around its middle, and `FIT` fits it inside in the middle with the background around it. The corners follow the region's background radius. It has no size of its own and takes the one its parent or its pref size gives it, and until the image is loaded the background shows (`-color-image-region-bg`).

```java
var picture = new ImageRegion(product.picture());
picture.setContentScale(ImageRegion.ContentScale.FIT);
picture.setPrefHeight(160);
```

### Avatar

A person's picture in a circle, or without one the initials of their name on a tint, after Material 3's avatar and the iOS Contacts monogram: gray with white initials on iOS, Material's primary container on Android. The initials are those of the first and the last word of the name, or `initials` of the app's own, a short text such as a device's model ("T25"), and a screen reader says the name. A text of three letters takes the pseudo-class `:long`, which the theme gives a smaller type that fits the circle at each size.

The tint is `-color-avatar-bg` with initials in `-color-avatar-fg`, which an app sets in its stylesheet or on one avatar. The property `colorByName` (`-mobile-color-by-name` in a stylesheet) picks one of the theme's eight tones by the name instead (`-color-avatar-1` to `-color-avatar-8` and their `-fg`), the same for the same name, while an app's own `-color-avatar-bg` still wins. `Avatar.Size` is `SMALL`, `MEDIUM` or `LARGE`, which the theme sizes.

An `AvatarGroup` overlaps its avatars, each with a ring of the background, and shows a "+N" avatar for the people past `maxShown`.

```java
row.setLeading(new Avatar("Ada Lovelace", photo));
var people = new AvatarGroup(new Avatar("Ada Lovelace"), new Avatar("Grace Hopper"), new Avatar("Alan Turing"));
```

## Feedback

### Progress

A plain `ProgressBar` and `ProgressIndicator`. On iOS they get `CupertinoProgressBarSkin`, a UIProgressView whose indeterminate state slides a third of the track across, and `CupertinoProgressIndicatorSkin`, UIActivityIndicatorView's eight spokes, with a ring that fills clockwise for a known progress. On Android they get `MaterialProgressBarSkin` and `MaterialProgressIndicatorSkin`, Material 3's linear and circular indicators with a gap, a track and a stop dot, indeterminate with the timing of Material Components. The indeterminate ones keep running under reduced motion, as on both systems.

### Skeleton

Placeholders for content that is still loading, after SwiftUI's `redacted(reason: .placeholder)`. While `loading` is true, each line of text and each image or icon of its content shows as a rounded gray fill in its place, and the rest, such as the rows, cards and separators, stays as it is. An app fills the content with stand-in data while it loads and with the real data after. On iOS the fills stay still, as SwiftUI's do. Compose has no placeholder of its own, so Android adds the shimmer of accompanist's placeholder, a highlight that sweeps across the fills, which `-mobile-shimmer` switches on or off. The shimmer stops under reduced motion and whenever the skeleton is hidden, out of the scene or loaded.

```java
var skeleton = new Skeleton(rows);
skeleton.setLoading(true);
load().thenRun(() -> Platform.runLater(() -> skeleton.setLoading(false)));
```

### Tag

A short status label in a tinted box, e.g. a temperature warning in a row. `Tag.Kind` is `OK`, `WARNING`, `ERROR` or `MUTED`. It looks the same on both platforms, in the medium weight of each one's text font.

```java
row.setTrailing(new Tag(Tag.Kind.ERROR, "ERR"));
```

### EmptyState

A centered icon, title and line of explanation for a screen with nothing to show yet, the same on both platforms.

```java
var empty = new EmptyState(Icons.REFRESH, "No devices", "Pull down to search again.");
```

### Tooltips

A plain `Tooltip`. JavaFX shows tooltips only on a hover, so the theme adds the touch trigger below a `MobileRoot`: a long press shows Material 3's plain tooltip in inverse colors above the node until 1.5 s after the finger lifts, and a button under the finger does not fire. UIKit has no tooltips on an iPhone, so iOS gets the same one with its own corners and type. A long press that opens a `ContextMenu`, edits a text field or runs a `Gestures` long press shows no tooltip.

It is drawn in the scene on the root's tooltip layer, inside the root, and `back()` hides it. The `Tooltip` then hears `onShowing`, `onShown`, `onHiding` and `onHidden` as from its window, and its `isShowing()` stays false. `-mobile-tooltips` of the root is true by default, and with `.mobile-root { -mobile-tooltips: false; }` in a stylesheet a long press below that root shows none. A pointer's hover on the desktop shows the tooltip as before in either case.

A `RichTooltip` adds a title and an optional action to the text, in a card at its node: Compose's RichTooltip on Android and TipKit's popover tip on iOS. It is set as any tooltip, so a long press shows it, or `showInScene(node)` shows it from code. It stays until a tap outside or on its node, its action, Escape or `hideInScene()`. `setCaretVisible(true)` adds Compose's caret at the node, and iOS always has its arrow.

A `Tip` shows such a card the way TipKit does. `show(node)` shows it only while it is not invalidated, its `condition` holds and it showed fewer times than `maxDisplayCount`, and its action invalidates it for good. `MobileFx.persistTips()` of `mobilefx-host` keeps the count and the invalidation across starts, without it they last as long as the instance.

```java
var help = new RichTooltip("Deadman", "The robot stops when the thumb lifts.");
help.setActionText("Learn more");
help.setOnAction(event -> openHelp());
button.setTooltip(help);

var tip = new Tip("tips.pin");
tip.setTitle("Pin actions");
tip.setText("Hold an action to pin it to the bar.");
tip.setActionText("Got it");
tip.setMaxDisplayCount(3);
tip.show(button);
```

### Ripple

Android's touch ripple spreads from the touch point of a pressed button, toggle button, list row or tab of a `TabPane`, and from the middle on a key. It comes with the Android theme's skins and needs no app code. With the animations off it is a plain press layer. On iOS a press shows as a highlight instead.

## Menus and popups

`ChoiceBox`, `ComboBox`, `MenuButton`, `SplitMenuButton` and `ContextMenu` stay the stock controls. On iOS their menus look like UIMenu, with 42 pt rows, 10 pt above the first and below the last, a band between groups and a checkmark before the selected item. On Android they are Material 3's menus, with 48 dp rows, a divider between groups and the selected item in a container color. A `MenuItem` with the style class `title`, which `Menus.title("Appearance")` makes, is a section's caption, which UIMenu has and Material's menu does not.

Below a `MobileRoot` the menus of a `MenuButton`, a `SplitMenuButton` and a `ChoiceBox`, the list of a `ComboBox` and the calendar of a `DatePicker` are drawn in the scene on the root's menu layer, inside the root, the safe area and above the keyboard. They open with UIMenu's spring from the control on iOS and with Material's vertical expansion on Android, and close with a motion too: on Android a menu fades out over 230 ms and the list of a `ChoiceBox` or a `ComboBox` over 85 ms, as measured on a Galaxy S20, and on iOS the menu shrinks back toward its control over 100 ms, which is not measured against UIMenu yet.

A row that is a `Menu` shows its items in place under a row that leads back. A finger that moves in a menu scrolls it and picks nothing when it lifts, and the menu scrolls like a page of the platform: a flick goes on after the lift, past an end with the rubber band or the stretch, and a touch on rows that are on their way stops them without choosing one. A press beside an open menu or a `DatePicker`'s calendar only closes it, on iOS also one beside the list of a `ChoiceBox` or a `ComboBox`, which on Android goes on to what it hit as with Material's exposed dropdown menu. The root's `back()` closes the menu, and so does the shell's.

The `ContextMenu` of a control below a root is drawn in the scene as well, from the point of the long press or right click that asks for it. The root makes the long press of a touch itself, after which the control under the finger does not act at the lift. An app that shows a `ContextMenu` itself calls `Menus.show(menu, node, sceneX, sceneY)` in place of `menu.show(node, screenX, screenY)`, which still opens the window. The menu's `onShowing`, `onShown`, `onHiding` and `onHidden` run as for its window, while its `isShowing()` stays false, and a text field keeps its own edit menu.

Without a root above the control each of these opens the popup window of JavaFX instead, as in a plain desktop app with the stylesheet, and so do an app's own `menu.show`, a `DatePicker` with a day cell factory or another chronology and the controls inside the window of a stock `Dialog`. The theme styles that window and the library does nothing else to it: JavaFX places it, it opens and closes in one frame, a touch beside it and a drag inside it do what JavaFX does with them, and Escape and `back()` close it. That is the desktop's case. On a phone the root of the scene is a `MobileRoot`.

A `ChoiceBox` gets `DropDownChoiceBoxSkin`, whose menu in the scene drops below the box like a combo box's instead of lying over it, or opens above it without room below. A `ComboBox` gets `ScrollingComboBoxSkin`, whose list a finger can scroll without closing it. On iOS the list is a UIMenu as well, 250 pt wide whatever the box's width, with the checkmark in its column before the rows (`CheckmarkListCellSkin`), and in the scene it lies over the box, down from the top of the box's capsule in the upper half of the root and up from its bottom in the lower half, as a `ChoiceBox`'s menu does there.

The closed box of both is as wide as its selected item on iOS, like UIKit's pop-up button, and as wide as its widest item on Android, like a Spinner, which an app changes per control with `-mobile-width: selected` or `widest`. A `ChoiceBox`'s groups show their titles (a `SeparatorMenuItem` whose content has the style class `title`) under the line between them, as a menu's section titles. With `-mobile-group-titles: false` its menu leaves the titles out and only the line parts the groups, as Material's menu does. An editable `ComboBox` keeps the width of its widest item on both, and a pick from its list leaves the caret behind the text.

A `MenuButton` and a `SplitMenuButton` get `TouchMenuButtonSkin`, which has the label and the arrow button of the stock skins without the accelerators and mnemonics of a desktop's menu items. A `SplitMenuButton` opens its menu from the arrow, and its label stays a button.

On iOS the menu opens at the press and takes that finger, which in the scene lights the row it slides over, chooses the row it lifts on and leaves the menu open when it lifts anywhere else, on Android the button is pressed while held and opens the menu when the finger lifts on it. On iOS the menu of a `MenuButton` in the scene lies over its button as the lists do, so a tap where the button was picks the row under it, and a `SplitMenuButton`'s drops below it as on Android.

On iOS a `MenuButton` is a plain capsule like UIKit's pull-down button, as with AtlantaFX's style class `no-arrow`, and the style class `arrow` marks its menu with a chevron, which a `SplitMenuButton` always has. On Android both mark it with Material's caret. An icon-only `MenuButton` takes AtlantaFX's style class `button-icon` and is then the touch target of an `IconButton` around its icon, 44 pt on iOS and 48 dp on Android, with no arrow on either platform.

An app without a shell closes what shows on the root on back with the root's `back()`, and a popup window or the window of a stock `Dialog` with `MobileTheme.hidePopup(window)`.

## Languages

The words the controls bring along, such as the cancel button of an action sheet, the edit menu of a text field and what a screen reader says for an icon button or a sheet's grabber, come from the resource bundle `us/hebi/mobilefx/controls/Strings.properties` in the language of the default locale, which the launcher sets to the app's language. The library has English and 30 more languages, worded as UIKit and Compose Material 3 word them on each platform, and falls back to English for any other. Right-to-left languages are not among them yet.

An app changes a single word where the control takes one, as `ActionSheet.setCancelText`, `SearchBar.setPromptText` or `setAccessibleText`. It adds a language with its own `Strings_<language>.properties` in the package `us/hebi/mobilefx/controls` on the class path, with every key of the English file.

An app declares its languages in the system property `mobile.app.languages`, a comma separated list with the fallback first such as `en,de`, as a `-D` of the image build and of the JVM preview, as `examples/pom.xml` passes it. `MobileFxLauncher` takes the first of the phone's languages that the app declares, with the phone's region, and the fallback when there is none. An app that declares nothing is in English, so an English-only app shows English words throughout. Dates, times and numbers follow the format locale instead, which stays the phone's. A native image has words only for the locales in `-H:IncludeLocales`, so that list names the declared languages besides the locales the app formats for.

## FXML

Every control has a no-argument constructor and plain bean properties, so FXML and SceneBuilder build them like the stock controls. The child elements of a container go to its natural list or slot: the actions of a `TopAppBar` or a `BottomAppBar`, the items of a `Carousel` or a `WheelPicker`, the pages of a `Pager`, the segments of a `SegmentedControl`, the avatars of an `AvatarGroup`, the content of a `MobileRoot`, a `SideSheet`, a `Popover` or a `Skeleton`, the row of a `SwipeRow` and the pane of a `SceneDialog`.

A button's action is `onAction` on the controller, as is a snackbar's with its `actionText`, an input chip's close `onClose`, a code field's `onComplete`, and an icon is an `fx:constant` of `Icons` or of an app's own icon enum, `<icon><Icons fx:constant="REFRESH"/></icon>`.

The keyboard of a field is set on the field as GridPane's constraints are, `<TextField InputTraits.keyboard="NUMBER"/>`, and so are a list's reordering (`<ListView ListReorder.reorderable="true"/>`) and a control's menu preview (`Menus.preview`): `FXMLLoader` finds a static `setX(target, value)` on the JVM, and these classes carry the `MobileFxml` metadata it needs in a native image.

Pages are code and page bodies are FXML: a `Page` loads its file once and sets what `FXMLLoader` built as its content, and the shell's tabs stay `addTab` calls. The overlays are declared in the file like any node and shown from the controller with their `show` methods, they never show where the file puts them.

In a native image an app that loads the controls from FXML calls `MobileFxml.enableReflection()` once, e.g. in `main` or `start`. That registers the controls' public constructors and methods for reflection, so they need no metadata of their own, and an app that never calls it carries none of it. The app's controllers, their `@FXML` fields and handler methods still need the app's own reflection metadata. The library itself does not depend on `javafx-fxml`, the app brings it.

`MobileFxml` registers only the library's own types. The stock JavaFX types that a file sets as values, such as an `Insets` for a padding, a `Pos` for an alignment, a `Color`, a `Duration` or a `Font`, are created through reflection as well, and which of them a page uses is the app's business, so they go into the app's own metadata, as a `@Reachable` of the reachability annotations or an entry in the `reachability-metadata.json` under the app's `META-INF/native-image`. The same holds for an `fx:constant` of the app's own enums, such as its icon enum. The sampler's `fxml-page.fxml` sets its spacing and padding through `style` and needs none of them, a typical page adds a few.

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

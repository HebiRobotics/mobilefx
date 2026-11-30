# Navigation

The root of the scene, the shell with its tabs and pages, and the bars and buttons that move between them.

Each picture shows iOS and Android, light and dark.

## MobileRoot

The root of a scene. Its content is the app, usually a `Shell`, which fills it and gives it its size. Above the content it keeps one layer each for sheets, dialogs, popovers, snackbars, menus and tooltips, in that order from the bottom, so what shows over the app is drawn inside the scene and a menu is always above a sheet.

Each layer is laid out on its own: an overlay that shows, moves or resizes does not lay out or restyle the app, and the app does not lay out an overlay. An empty layer draws nothing and takes no touch. The library's sheets, dialogs, popovers and snackbars show on these layers: each takes a node of the scene in its `show`, e.g. the shell, and finds the root above it.

The menus of a `MenuButton`, a `SplitMenuButton` and a `ChoiceBox`, the list of a `ComboBox`, the calendar of a `DatePicker` and the `ContextMenu` of a control below a root show on its menu layer as well, and the tooltip that a long press shows on Android on its tooltip layer, which takes no touch. Without a root a long press shows no tooltip. The desktop's hover tooltip is JavaFX's. Without a root above them they open the stock popup window of JavaFX, as in a plain desktop app with the stylesheet: the theme styles it and the library does nothing else to it. A sheet, dialog, popover or snackbar has no such window to fall back on: its `show` from a node without a root above it throws an `IllegalStateException`.

`showOverlay` puts an app's own overlay on the popover layer, above sheets and dialogs and below menus and tooltips, and `hideOverlay` takes it away. The overlay gets the root's size and places what it shows in its `layoutChildren`. A region takes every touch within its bounds unless its `pickOnBounds` is false. Then a touch goes through to the app where the overlay draws nothing, and an overlay that closes on a tap outside brings its own scrim, a region with a background, which may be transparent.

`showSystemOverlay` and `hideSystemOverlay` do the same for what draws as the system does above the app, e.g. the bars of a screenshot, on a layer above all others. It takes a touch only where the overlay picks one, e.g. the keys of 3-button navigation in a `SystemBarsPreview`, so the overlay needs `pickOnBounds` false, and back, the keyboard and `overlayShowingProperty()` leave it alone.

`applyKeyboard` is the one entry for the software keyboard. It takes the keyboard's overlap of the scene as `MobileFx` reports it and, in step with the system's animation, lifts a sheet above it, shortens a side sheet's body, pushes a popover up and lays an app's overlays out again. `keyboardOverlapProperty()` is how far the keyboard covers the root, also as the root moves: an overlap in scene pixels, not the keyboard's height, so the iPad's floating keyboard is 0 and the home indicator or navigation bar counts.

`back()` closes the menu, popover, side sheet, sheet or search view that was shown last, or cancels the dialog when that was the last, and returns false when none showed, e.g. for the back handler of an app without a `Shell`. Escape does the same. A sheet, a side sheet and a dialog take the focus when they show, so a text field under the scrim gives up the keyboard, and give it back to the node that had it when they close. A dialog does so on iOS, and on Android for a dialog with a field: Material's alert without one leaves the focus with the text field that has it and the keyboard up, and typing goes on after it.

`overlayShowingProperty()` is true while a sheet, dialog, popover, menu or an app's own overlay is on the root, until it has left after its exit animation, but not for a snackbar or a tooltip: an app hides or pauses a native view drawn above the scene, e.g. a camera preview, while it is true, as the library never touches one.

`MobileRoot.of(node)` is the nearest root above a node, null without one. On a phone that is the scene's root. A phone-sized frame inside a larger scene has its own, as each page of `example-sampler` on the desktop.

The controls change their nodes before a pulse styles them and place or draw what depends on final positions after its layout, through hooks that the root runs in every pulse of its scene. Where each control does its work within a pulse is in [docs/architecture.md](../architecture.md).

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

## Shell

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

## Page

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

## ScreenOrientation

The orientations a page keeps the phone to while it shows, as a view controller's supportedInterfaceOrientations: `ANY` as the phone is held within the orientations the app declares, `PORTRAIT`, `LANDSCAPE` left or right, `LANDSCAPE_LEFT`, and `ALL`, upside down too. `Page.setOrientationLock` sets a page's, and null keeps to the shell's `setOrientationLock`, `ANY` by default. The shell sets the next page's as a navigation starts, so landscape to landscape does not turn through portrait, and `mobilefx-host` maps it to the phone's lock.

```java
shell.setOrientationLock(ScreenOrientation.PORTRAIT);
var teleop = new TeleopPage();
teleop.setOrientationLock(ScreenOrientation.LANDSCAPE);
shell.push(teleop);
```

## ListDetailPage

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

## LicensesPage

The app's open source licenses, as Flutter's LicensePage, Android's oss-licenses screen and the Acknowledgements of iOS apps: the app's name, version and legalese above a row per license, which opens its full text. It is a `ListDetailPage` that starts with the library's own licenses, and the app adds its own to `getLicenses()`. The version and the legalese may be null.

```java
var licenses = new LicensesPage("Robots", "1.2.0", null);
licenses.getLicenses().add(LicensesPage.License.fromResource("chart-fx", "Apache License 2.0", null, RobotsApp.class, "chart-fx.txt"));
shell.push(licenses);
```

## TopAppBar

The app bar of a page, with a navigation button, the title and action buttons. On iOS the title is centered and semibold like UINavigationBar's, on Android it sits at the start like Material's top app bar. The shell sets the back button of a pushed page, a chevron on iOS and Material's arrow on Android, and the menu button of the drawer. `setTitleSize(MEDIUM)` or `LARGE` puts a large title above the page's content that collapses into the bar's title while it scrolls: UINavigationBar's large title on iOS, which has one size, and Material 3's medium and large top app bars on Android. It needs a page whose scroller is a `ScrollPane` (`Page.getScroller`).

![TopAppBar](../images/controls/top-app-bars--title-and-actions.png)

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

## Tabs in a page

A plain `TabPane` gets `IndicatorTabPaneSkin`, whose indicator slides to the selected tab. On Android these are Material 3's primary tabs, with the indicator under the label, a divider under the row and a ripple on press, and a tab is selected when the finger lifts on it, not when it goes down. iOS has no tabs inside a page, so they look like its segmented control, a gray track with a raised indicator over the whole tab.

![Tabs in a page](../images/controls/selection--tabs.png)

The CSS property `-mobile-tab-indicator` (`label` or `tab`) picks one of the two indicators independent of the platform. With `-mobile-tab-mode: fixed`, the Android theme's default, the tabs on top of a pane that gets its width from its parent share that width equally like Material's fixed tabs, through the pane's `tabMinWidth` and `tabMaxWidth`, which the skin sets, and with `scrollable`, the iOS theme's default and the one for many tabs, each tab is as wide as its label.

## NavigationDrawer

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

## SideSheet

A panel with a title and a close button that slides in from the end edge over a scrim, e.g. filters beside a list on a tablet. A tap on the scrim, back or a swipe towards its edge closes it, and the keyboard shortens its body. On Android it is Material 3's modal side sheet and moves with Material's curves. iOS has no side sheet and gets the same panel with the spring of its sheets.

```java
new SideSheet("Filters", filters).show(shell);
```

## BottomAppBar

Up to four actions of a page at the bottom, in place of the tab bar while the page shows. On Android it is Material 3's bottom app bar, the actions at the start and the page's FAB at the end. On iOS it is a UIToolbar, the actions spread across the bar and the FAB's action as its last button, each on a disc of its own as on iOS 27.

```java
page.setBottomBar(new BottomAppBar(
        new IconButton(Icons.SEARCH, this::search),
        new IconButton(Icons.REFRESH, this::refresh)));
```

## FloatingToolbar

A few actions of a page, usually `IconButton`s, in one pill over the content, as Compose's floating toolbars and UIToolbar's floating bar of iOS 26. `page.setFloatingToolbar` shows it over the bottom center of the content, above the safe area and a bottom bar, and it hides with the chrome. It is a row, or a column with `setOrientation(Orientation.VERTICAL)`, and `setFab` puts a FAB after it, which `setExpanded(false)` shrinks the pill into.

![FloatingToolbar](../images/controls/buttons--floating-toolbar.png)

An empty `Region` with `HBox.setHgrow(spacer, Priority.ALWAYS)` among the items splits them into groups, each its own capsule on iOS. `setScrollBehavior(EXIT_ALWAYS)` lets a page's toolbar leave the screen as its `ScrollPane` scrolls, and the style class `vibrant` takes Material 3's vibrant colors on Android.

```java
var tools = new FloatingToolbar(
        new IconButton(Icons.EDIT, this::edit),
        new IconButton(Icons.SHARE, this::share));
tools.setFab(new FloatingActionButton(Icons.ADD, this::add));
tools.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
page.setFloatingToolbar(tools);
```

## FloatingActionButton

The main action of a page, e.g. a new recording, as a `Button` with the style class `fab`. On Android it is Material 3's FAB with the ripple, over the bottom right of the content, at the end of a bottom app bar, or on top of the navigation rail from the medium width on. iOS has no FAB, so the shell shows the same action as the last button of the top bar, or of the toolbar when the page has a bottom bar.

![FloatingActionButton](../images/controls/buttons--floating-action-buttons.png)

`setSize` picks `MEDIUM` or `LARGE`, each also a style class, and `SMALL`, which Material 3 Expressive deprecates, is still there, and the constructor with a text makes the extended FAB with a label. On iOS the same text is the title of the bar button after its icon, as SwiftUI's toolbar Label with titleAndIcon, so `setText` can carry state such as a running recording time on both platforms. Without a text it is the icon alone.

```java
page.setFab(new FloatingActionButton(Icons.ADD, this::record));
var large = new FloatingActionButton(Icons.ADD, this::record);
large.setSize(FloatingActionButton.Size.LARGE);
var extended = new FloatingActionButton(Icons.ADD, "Record", this::record);
extended.setText("00:42");
```

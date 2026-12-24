# Navigation

The root of the scene, the shell with its tabs and pages, and the bars and buttons that move between them.

Each picture shows iOS and Android, light and dark.

## MobileRoot

The root of a scene. Its content is the app, usually a `Shell`, which fills the root and gives it its size. Above the content the root keeps one layer each for sheets, dialogs, popovers, snackbars, menus, and tooltips, in that order from the bottom. What shows over the app is therefore drawn inside the scene, and a menu is always above a sheet.

Each layer is laid out independently. An overlay that shows, moves, or resizes does not lay out or restyle the app, and the app does not lay out an overlay. An empty layer draws nothing and takes no touch. The library's sheets, dialogs, popovers, and snackbars show on these layers. Each takes a node of the scene in its `show`, for example the shell, and finds the root above it.

The menus of a `MenuButton`, a `SplitMenuButton` and a `ChoiceBox`, the list of a `ComboBox`, the calendar of a `DatePicker` in the iOS theme, and the `ContextMenu` of a control inside a root also show on the root's menu layer. The tooltip shown by a long press goes on the tooltip layer. That layer takes no touch.

Without a root, a long press shows no tooltip, and the desktop's hover tooltip is JavaFX's. The menus and lists then open JavaFX's stock popup window, as [Menus and popups](menus-and-popups.md) describes. A sheet, dialog, popover or snackbar has no window to fall back on. Its `show` from a node without a root above it throws an `IllegalStateException`.

`showOverlay` puts an app's own overlay on the popover layer, above sheets and dialogs and below menus and tooltips. `hideOverlay` removes it. The overlay gets the root's size and places its content in its `layoutChildren`. A region takes every touch within its bounds unless its `pickOnBounds` is false, which lets touches through to the app where the overlay draws nothing. An overlay that closes on a tap outside needs its own scrim, a region with a background, which may be transparent.

`showFullScreen` shows a separate part of the app over the whole root, such as a `Shell` with its own tabs, as SwiftUI's fullScreenCover and a full-screen Compose Dialog do. `hideFullScreen` removes it. Back first goes back within its shell, then hides it. The full-screen content has no result of its own. It returns one through its own callback, as the view of a fullScreenCover does through a binding or closure.

```java
var sizes = new SizePage();
sizes.setOnDone(size -> {
    apply(size);
    root.hideFullScreen(sizes);
});
root.showFullScreen(sizes);
```

`showSheet` shows a single page the same way, with a close button and in a form that fits the window. [Overlays](overlays.md#a-page-in-a-sheet) describes it.

`showSystemOverlay` and `hideSystemOverlay` do the same for content that imitates the system UI above the app, such as the system bars in a screenshot, on a layer above all others. That layer only takes touches where the overlay picks them, such as the keys of 3-button navigation in a `SystemBarsPreview`, so the overlay needs `pickOnBounds` false. Back, the keyboard and `overlayShowingProperty()` ignore it.

`setKeyboardOverlap` is the single entry point for the software keyboard. It takes the keyboard's overlap of the scene as `MobileFx` reports it. In step with the system's animation it lifts a sheet above the keyboard, shortens a side sheet's body, pushes a popover up and lays out the app's overlays again. `keyboardOverlapProperty()` is how far the keyboard covers the root, also while the root moves. It is the overlap in scene pixels, not the keyboard's height. The iPad's floating keyboard gives 0, and the overlap includes the home indicator or navigation bar.

`back()` closes the menu, popover, side sheet, sheet or search view shown last, or cancels the dialog if that was last. It returns false when nothing was showing, for example for the back handler of an app without a `Shell`. Escape does the same. A sheet, a side sheet and a dialog take the focus when they show, so a text field under the scrim loses the keyboard. When they close they give the focus back to the node that had it. Dialogs always do this on iOS. On Android only a dialog with a field does. Material's alert without one leaves the focus with the text field and the keyboard up, and typing continues in the field.

`overlayShowingProperty()` is true while a sheet, dialog, popover, menu or an app's own overlay is on the root, until its exit animation has finished. Snackbars and tooltips do not count. While it is true, an app hides or pauses any native view drawn above the scene, such as a camera preview. The library never touches native views.

`MobileRoot.of(node)` is the nearest root above a node, or null. On a phone that is the scene's root. A phone-sized frame inside a larger scene has its own root, as each page of `example-sampler` does on the desktop.

The controls change their nodes before a pulse styles them, and place or draw what depends on final positions after its layout. [docs/architecture.md](../architecture.md) explains where in a pulse each control does its work.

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

The pages of an app, as the content of a `MobileRoot`. It holds a stack of pages per tab and the tab bar at the bottom. Its sheets and the drawer show on the root's layers.

`push` shows a page, and `replace` swaps the top page for a sibling, which slides in from the right with `SlideDirection.NEXT` and from the left with `PREVIOUS`. `back()` handles the first of these that applies:

1. Cancel the window of a stock `Dialog`.
2. Close a JavaFX popup window.
3. Close what the root's `back()` closes.
4. Pop a page.
5. Return to the first tab.

A tap on the tab that is already showing pops it to its root page. `addTab` returns the tab. `select` shows it, and its `setBadge` puts a dot or a count at its icon. `selectedTabProperty()` is the tab that shows.

Given a function instead of a page, `addTab` creates the tab's root page when the tab is first selected, as SwiftUI's TabView does. A Compose NavHost does the same. The page can then use its own tab and tabs added after it. The first tab shows at once and creates its page in `addTab`.

| | iOS | Android |
|---|---|---|
| A pushed page | slides in from the right with UIKit's spring over the darkening page below | moves with Material's shared axis transition |
| Back | a swipe from the left edge drags the page back | the system back comes from the app's back handler |
| Another tab | its content switches at once, as UITabBarController does | fades through |
| From the medium width on (`widthClassProperty()`) | keeps its tab bar | shows the tabs on Material's navigation rail at the left |

The shell pads its bars for `safeAreaProperty()`. The exception is iOS on a phone in portrait. There the tab bar and a page's toolbar float over the home indicator as on iOS 27, and the tab bar is a capsule with the selected tab in its own capsule. They also float over the end of the page. A `ScrollPane` or `ListView` as the page's content runs under them to the shell's bottom and scrolls its last row clear of them (`Page.getBottomContentInset()`). Other content ends above them.

The root's `setKeyboardOverlap` lifts the bottom of the shell's pages above the software keyboard along with the sheets, also for a shell that ends above the scene's bottom edge. A page that cannot scroll keeps its size. On Android the shell moves it up with its bars, just far enough that the focused field's bottom sits on the keyboard, as Android pans a window without a scroll container. On iOS the keyboard covers the end of the page, since UIKit moves nothing.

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

A `MobileApplication` from `mobilefx-host` passes the keyboard to its root and sends the system back to the root's shell, so the app only fills the root. Content outside a shell gets the same from the root itself. The root pads the bottom of the `ScrollPane` around the focused text field up to the keyboard and scrolls the field into view. For a text area taller than the space left, it scrolls the caret into view. A test, or an app that builds its own scene, calls `root.setKeyboardOverlap(overlap, duration, curve)` itself, for example from `MobileFx.keyboardOverlapProperty()`.

## Page

One screen of the shell: a `TopAppBar` and the content below it. The content is given to `new Page(title, content)` or set with `setContent`, also while the page shows. A page is built once and shown many times. `onShow` and `onHide` report when, and `onRemoved` runs once when the page is gone for good. If one of them throws, the exception is logged and the navigation continues.

`setFab` gives the page a main action, `setBottomBar` a bar of actions instead of the tab bar, and `setBottomSheet` a standard bottom sheet docked at its bottom (see BottomSheet). All of them also work while the page shows. `onBack` returns true when the page handled back itself, for example to leave a selection or to ask about unsaved changes. `shell.pop()` then leaves the page without asking it again, as UIKit's popViewController and Compose's popBackStack do. `setTabBarVisible(false)` hides the tab bar, and `setChromeVisible(false)` also hides the app bar and FAB, for example for a full screen plot. In a subclass, `column(content)` centers content in a readable column on tablets, `columnWidth` wide. Put the column into the page's `ScrollPane`, created by `Page.createScrollPane(content)`.

A large title and the inset at the bottom need the page's scroller, which is its content by default. A page that wraps its `ScrollPane`, `ListView` or `PullToRefresh` area, for example under an empty state, sets it with `setScroller`, like UIKit's `contentScrollView`. Pages look the same on both platforms, their bars do not.

```java
class DevicesPage extends Page {

    DevicesPage() {
        super("Devices");
        getTopAppBar().getActions().setAll(new IconButton(Icons.REFRESH, this::refresh));
        setFab(new FloatingActionButton(Icons.ADD, this::addDevice));
        setContent(Page.createScrollPane(column(rows)));
    }

    private final VBox rows = new VBox();

}
```

The content is passed to `new Page(title, content)` or set with `setContent`, which also works while the page is showing.

### Padding and scrolling

The shell adds no padding around the content. A plain `Label` or `Button` therefore starts directly at the left edge of the screen, and the app needs to set a padding or an alignment, for example with a `VBox`. Lists such as `ListItem` and `ListGroup` already have the right insets.

These methods help with the layout of the content:

- `Page.createScrollPane(content)` creates a `ScrollPane` that scrolls vertically and is as wide as the page. It adds no padding either.
- `Page.createGroupedScrollPane(content)` creates the same `ScrollPane` for a page of `ListGroup`s. On iOS it has the gray background of grouped lists. The space around the groups comes from the `ListGroup`s.
- `column(content)` is available in subclasses. It limits the content to a readable width (`columnWidth`) and centers it on tablets. The column belongs inside of the `ScrollPane`.

A large title and the inset at the bottom depend on the node that scrolls the page, which is the content by default. If a page wraps the `ScrollPane`, `ListView`, or `PullToRefresh` in another node, for example to show an empty state, the scrolling node has to be set with `setScroller`. This is similar to contentScrollView in UIKit.

### Bars and buttons

The following properties can also be changed while the page is showing:

- `setFab` sets the main action of the page as a floating action button (FAB).
- `setBottomAppBar` shows a bar of actions instead of the tab bar.
- `setBottomSheet` docks a [BottomSheet](overlays.md#docked-sheets) at the bottom of the page.
- `setTabBarVisible(false)` hides the tab bar.
- `setChromeVisible(false)` hides all bars and the FAB, for example for a full-screen plot.

### Lifecycle

A page is created once and can be shown many times. `onShow` and `onHide` are called whenever the page shows and hides, and `onRemoved` is called once when the page is gone for good. An exception in one of these methods is logged, and the navigation continues.

### Handling back

A page can override `onBack` and return true if it handled back itself, for example to end a selection. The page below asks before it discards any changes:

```java
@Override
public boolean onBack() {
    if (!edited) {
        return false;
    }
    new SceneDialog("Discard changes?", null, ButtonType.CANCEL, ButtonType.OK)
            .show(getShell(), result -> {
                if (result == ButtonType.OK) {
                    getShell().pop();
                }
            });
    return true;
}
```

`shell.pop()` leaves the page without asking again, like popViewController in UIKit and popBackStack in Compose.

## OrientationLock

The orientations a page allows while it shows, like a view controller's supportedInterfaceOrientations:

- `ANY` follows the phone's rotation within the orientations the app declares.
- `PORTRAIT`.
- `LANDSCAPE`, left or right.
- `LANDSCAPE_LEFT`.
- `ALL`, including upside down.

`Page.setOrientationLock` sets a page's orientation. With null the page uses the shell's `setOrientationLock`, which is `ANY` by default. The shell applies the next page's orientation when a navigation starts, so going from landscape to landscape does not rotate through portrait. `mobilefx-host` maps it to the phone's orientation lock.

```java
shell.setOrientationLock(OrientationLock.PORTRAIT);
var teleop = new TeleopPage();
teleop.setOrientationLock(OrientationLock.LANDSCAPE);
shell.push(teleop);
```

## ListDetailPage

A list beside the detail of its selection, like Compose's `ListDetailPaneScaffold`. On iOS it matches UIKit's `UISplitViewController`. The app gives it the list page and a placeholder page, usually an empty one with its own bar, and the shell shows it like any other page. At the expanded width the list takes a 360 px pane on the left, and `showDetail` puts the detail page into the pane beside it. Each pane has its own app bar, FAB and content. The placeholder shows until there is a detail. At narrower widths, on both platforms, the list shows alone and `showDetail` pushes the detail onto the tab's stack.

`setTiledFrom(MEDIUM)` also tiles from the medium width, for example on a phone in landscape, like Compose's pane scaffold directive. `setTiledFrom(null)` never tiles, for example on a large phone in landscape that counts as EXPANDED. A back or a swipe that pops the detail clears `detailProperty()`. `showDetail(sibling, direction)` moves to a sibling of the detail, such as the next module. In the pane it replaces the detail in place. Otherwise it works like the shell's `replace`, which slides the sibling in from that side, and the sibling becomes the page's detail.

When the width or `tiledFrom` changes so that the page starts or stops tiling, the detail moves between the stack and the pane without animation. Back goes to the detail page first, then to the list page, then clears a detail beside the list, and only then goes to the shell. The list's bar gets the shell's back or drawer button. The shell's bottom slot shows the detail's bottom bar while a detail shows, and the list's otherwise.

```java
var devices = new DevicesPage();
var empty = new Page("", new StackPane());
var split = new ListDetailPage(devices, empty);
devices.setOnOpen(device -> split.showDetail(new DevicePage(device)));
shell.addTab("Devices", Icons.SEARCH, split);
```

## LicensesPage

The app's open source licenses, like Flutter's LicensePage. Android apps show them on the oss-licenses screen. iOS apps show them as Acknowledgements. It shows the app's name, version, and legal text above a row per license. Each row opens the license's full text. It is a `ListDetailPage` that starts with the library's own licenses, and the app adds its own to `getLicenses()`. The version and the legalese may be null.

```java
var licenses = new LicensesPage("Robots", "1.2.0", null);
licenses.getLicenses().add(LicensesPage.License.fromResource("chart-fx", "Apache License 2.0", null, RobotsApp.class, "chart-fx.txt"));
shell.push(licenses);
```

## TopAppBar

The app bar of a page, with a navigation button, the title, and action buttons. On iOS the title is centered and semibold like UINavigationBar's. On Android it sits at the start like Material's top app bar. The shell sets the back button of a pushed page and the menu button of the drawer. The back button is a chevron on iOS and Material's arrow on Android. `setTitleSize(MEDIUM)` or `LARGE` puts a large title above the page content. The large title collapses into the bar title as the page scrolls. On iOS that is the large title of UINavigationBar, and it has only one size. On Android it is Material 3's medium and large top app bars. A large title needs a page with a `ScrollPane` or a `ListView` as its scroller (`Page.getScroller`). The title follows when the page changes its scroller.

![TopAppBar](../images/controls/top-app-bars--title-and-actions.png)

`setScrollBehavior(ENTER_ALWAYS)` is Material 3's enter-always scroll behavior for such a page. The bar hides with the finger as the page scrolls down and shows again on any scroll up. When scrolling stops, the bar snaps to fully shown or fully hidden, whichever is nearer. Compose does the same. `PINNED`, the default, keeps the bar in place, as iOS always does. If the finger releases a page with a medium or large title half under the bar, the page scrolls until the title is fully visible or fully hidden.

`setContextual(true)` turns the bar into Material 3's contextual top app bar in the accent color. iOS uses it too, instead of UIKit's edit mode. The page sets the title, for example the number of selected items, and a close button covers the navigation button, such as the shell's back button. `setContextual(false)`, the close button or the shell's Back ends it, and the back button returns with its action. `onContextualClose` is called after the close button or Back, for example to clear the selection.

The bar has an overflow menu. On iOS it sits behind an ellipsis, like UINavigationBar's. On Android it sits behind the vertical dots, like Compose's AppBarRow. Actions move into the menu when they exceed `setMaxActions(n)` or do not fit next to the navigation button and 96 px of title. They move starting with the last, and keep their order in the menu. An `IconButton` becomes an item with its icon and text. A toggle becomes a check item, kept in sync both ways. Anything other than an `IconButton`, a `ToggleButton` or a `Button` with text has no menu form and stays in the bar. `getOverflowItems()` are always in the menu, after the moved actions, like UIKit's additionalOverflowItems. Use a `CheckMenuItem` for a toggle among the overflow items.

```java
page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
var bar = page.getTopAppBar();
bar.getOverflowItems().addAll(new CheckMenuItem("Camera"), new MenuItem("Export"));
bar.setOnContextualClose(event -> selection.clear());
bar.setTitle(selection.size() + " selected");
bar.setContextual(true);
```

## Tabs in a page

A plain `TabPane` gets `IndicatorTabPaneSkin`, whose indicator slides to the selected tab. On Android these are Material 3's primary tabs, with the indicator under the label, a divider under the row and a ripple on press. A tab is selected when the finger lifts on it, not when it touches down. iOS has no tabs inside a page, so they look like its segmented control, a gray track with a raised indicator over the whole tab.

![Tabs in a page](../images/controls/selection--tabs.png)

The CSS property `-mobile-tab-indicator` (`label` or `tab`) picks either indicator on either platform. With `-mobile-tab-mode: fixed`, the Android theme's default, tabs on top of a pane that gets its width from its parent share that width equally, like Material's fixed tabs. The skin does this through the pane's `tabMinWidth` and `tabMaxWidth`. With `scrollable`, the iOS theme's default and the mode for many tabs, each tab is as wide as its label.

## NavigationDrawer

More destinations than the tabs, in a modal drawer from the start edge. `Shell.setDrawer` puts a menu button on the top bar of each tab's first page, and a swipe from the start edge on those pages opens the drawer. A tap on an item selects it, closes the drawer and runs the item's action. `addItem` returns the item. `select` marks it as the current destination without running it, as `Shell` does with its tabs. Its `setBadge` shows a dot or a count at its trailing end, for example bound to the tab's badge. On Android the drawer is Material 3's modal navigation drawer with the selected item on a pill. iOS has no drawer, so it gets the same drawer with the rows of the iPad's sidebar.

```java
var devices = shell.addTab("Devices", Icons.SEARCH, new DevicesPage());
var settings = shell.addTab("Settings", Icons.CHECK, new SettingsPage());
var drawer = new NavigationDrawer("Robots");
var devicesItem = drawer.addItem("Devices", Icons.SEARCH, () -> shell.select(devices));
var settingsItem = drawer.addItem("Settings", Icons.CHECK, () -> shell.select(settings));
shell.selectedTabProperty().subscribe(tab -> drawer.select(tab == devices ? devicesItem : settingsItem));
shell.setDrawer(drawer);
```

`Shell.setDrawer` adds a menu button to the top bar on the first page of each tab. On iOS, and on Android with the Views motion scheme, a swipe from the start edge of these pages opens the drawer as well.

A tap on an item selects it, closes the drawer, and runs the action. `addItem` returns the item. `select` marks an item as the current destination without running the action, which is useful when the tab changes. `setBadge` on the item shows a dot or a count, at the icon on Android and at the end of the row on iOS. The badge can be bound to the badge of the tab.

On Android this is the modal navigation drawer of Material 3 with the selected item on a pill. iOS has no drawer, so it uses the same one with the rows of the iPad sidebar.

On wide screens the items show next to the pages instead of the tabs, and the drawer does not open. On Android they are on the navigation rail from the medium width on, and on iOS they are in the sidebar from 1061 pt on. `Shell.setDrawerTileable(false)` always keeps the drawer modal.

## SideSheet

A panel with a title and a close button that slides in from the end edge over a scrim, for example filters beside a list on a tablet. A tap on the scrim, back or a swipe towards its edge closes it. The keyboard shortens its body. On Android it is Material 3's modal side sheet and moves with Material's curves. iOS has no side sheet, so it gets the same panel with the spring of iOS sheets.

```java
new SideSheet("Filters", filters).show(shell);
```

## BottomAppBar

Up to four actions of a page at the bottom, replacing the tab bar while the page shows. On Android it is Material 3's bottom app bar, with the actions at the start and the page's FAB at the end. On iOS it is a UIToolbar, with the actions spread across the bar and the FAB's action as the last button, each on its own disc as on iOS 27.

```java
page.setBottomAppBar(new BottomAppBar(
        new IconButton(Icons.SEARCH, this::search),
        new IconButton(Icons.REFRESH, this::refresh)));
```

## FloatingToolbar

A few actions of a page, usually `IconButton`s, in one pill over the content, like Compose's floating toolbars. On iOS it matches the floating UIToolbar of iOS 26. `page.setFloatingToolbar` shows it over the bottom center of the content, above the safe area and any bottom bar. It hides with the chrome. It is a row, or a column with `setOrientation(Orientation.VERTICAL)`. `setFab` puts a FAB after it, and `setExpanded(false)` shrinks the pill into the FAB.

![FloatingToolbar](../images/controls/buttons--floating-toolbar.png)

An empty `Region` with `HBox.setHgrow(spacer, Priority.ALWAYS)` among the items splits them into groups, each its own capsule on iOS. `setScrollBehavior(EXIT_ALWAYS)` moves the toolbar off screen as the page's `ScrollPane` scrolls. On Android the style class `vibrant` uses Material 3's vibrant colors.

```java
var tools = new FloatingToolbar(
        new IconButton(Icons.EDIT, this::edit),
        new IconButton(Icons.SHARE, this::share));
tools.setFab(new FloatingActionButton(Icons.ADD, this::add));
tools.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
page.setFloatingToolbar(tools);
```

## FloatingActionButton

The main action of a page, for example starting a recording, as a `Button` with the style class `fab`. On Android it is Material 3's FAB with the ripple. It sits over the bottom right of the content, at the end of a bottom app bar, or at the top of the navigation rail from the medium width on. iOS has no FAB, so the shell shows the same action as the last button of the top bar, or of the toolbar when the page has a bottom bar.

![FloatingActionButton](../images/controls/buttons--floating-action-buttons.png)

`setSize` picks `MEDIUM` or `LARGE`, each also a style class. `SMALL` is deprecated in Material 3 Expressive but still available. The constructor with a text creates the extended FAB with a label. On iOS the same text is the bar button's title after its icon, like SwiftUI's toolbar Label with titleAndIcon. That way `setText` can show state such as a running recording time on both platforms. Without a text the button shows only the icon.

```java
page.setFab(new FloatingActionButton(Icons.ADD, this::record));
var large = new FloatingActionButton(Icons.ADD, this::record);
large.setSize(FloatingActionButton.Size.LARGE);
var extended = new FloatingActionButton(Icons.ADD, "Record", this::record);
extended.setText("00:42");
```

# Navigation

An app consists of pages, and a `Shell` shows them with tabs and a way back. Around it are the root of the scene and the bars and buttons to move between the pages.

Each picture shows iOS and Android, light and dark.

## MobileRoot

_MobileRoot_ is the root node of the scene. It contains the app, typically a `Shell`, and shows the sheets, dialogs, and menus above it. The size of the root follows the content:

```java
stage.setScene(new Scene(new MobileRoot(shell)));
```

A `MobileApplication` from `mobilefx-host` gets a finished root, so it only needs to set the content.

`MobileRoot.of(node)` returns the nearest root above a node, or null if there is none. On a phone this is the root of the scene. A larger scene can also contain several roots, such as the phone-sized pages of `example-sampler` on the desktop.

### Layers

The root has a separate layer above the content for each type of overlay. From bottom to top, these are full-screen content, sheets, dialogs, popovers, snackbars, menus, and tooltips. Everything that shows over the app is therefore drawn inside the scene, and a menu is always above a sheet.

Each layer is laid out independently, so an overlay that shows, moves, or resizes does not cause a layout of the app. An empty layer draws nothing and lets all touches through. [Architecture](../architecture.md) explains where in a pulse each control changes, styles, and places nodes.

The following popups also use the layers if the control is inside a root:

- The menu layer has the menus of `MenuButton`, `SplitMenuButton`, and `ChoiceBox`, the list of a `ComboBox`, the calendar of a `DatePicker` on iOS, and the `ContextMenu` of a control.
- The tooltip layer has the tooltips shown by a long press. Plain tooltips take no touches.

Without a root, menus and lists open in the popup windows of JavaFX (see [Menus and popups](menus-and-popups.md)). Tooltips only show when hovering with a mouse, and a long press does nothing. The [overlays](overlays.md), such as sheets and dialogs, require a root. Calling `show` with a node in a scene without a root throws an `IllegalStateException`.

### Custom overlays

`showOverlay` shows a custom overlay above sheets and dialogs, but below menus and tooltips. `hideOverlay` removes it. The overlay is as large as the root and places the content in `layoutChildren`. The example below shows a card above the keyboard:

```java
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

By default a region takes every touch within the bounds. Setting `pickOnBounds` to false lets touches through to the app wherever the overlay draws nothing. An overlay that should close on a tap outside needs a scrim, which is a region with a background that may be transparent.

`showSystemOverlay` and `hideSystemOverlay` do the same on a layer above all others. This is meant for content that imitates the system UI, such as the system bars in a screenshot. The overlay needs `pickOnBounds` set to false and only takes touches where it draws something, such as the keys of the 3-button navigation in a `SystemBarsPreview`. It is ignored by back, the keyboard, and `overlayShowingProperty()`.

### Full-screen content

`showFullScreen` shows a separate part of the app over the whole root, such as a `Shell` with different tabs. This is similar to fullScreenCover in SwiftUI and to a full-screen Dialog in Compose. `hideFullScreen` removes the content again:

```java
var sizes = new SizeChooser();
sizes.setOnDone(size -> {
    apply(size);
    root.hideFullScreen(sizes);
});
root.showFullScreen(sizes);
```

Back first goes back inside the shell of the full-screen content and then hides the content. There is no built-in result, so the content has to return it through a callback as in the example.

`showSheet` shows a single page in a separate shell with a close button. The size of the window decides how much of the root the page covers, see [A page in a sheet](overlays.md#a-page-in-a-sheet).

### Back and focus

`back()` closes the overlay that was opened last, such as a menu, popover, side sheet, sheet, or search view. A dialog gets canceled. It returns false if there was nothing to close, so an app without a `Shell` can use it in a back handler. The Escape key does the same.

Sheets, side sheets, and dialogs take the focus when they open, which hides the keyboard of a text field below them. When they close, the focus returns to the node that had it before. The exception is a dialog without a text field on Android. As in Material, it leaves the focus and the keyboard with the current text field, so users can continue typing.

`overlayShowingProperty()` is true while full-screen content, a sheet, dialog, popover, menu, or custom overlay is showing, until the exit animation is done. Snackbars and tooltips do not count. Apps can use this property to hide or pause native views that are drawn above the scene, such as a camera preview. The library never touches native views.

### Keyboard

`setKeyboardOverlap` tells the root how far the software keyboard covers the scene, using the values reported by `MobileFx`. Several things then move together with the animation of the system:

- A sheet moves above the keyboard.
- The body of a side sheet gets shorter.
- A popover gets pushed up.
- Custom overlays get laid out again.

A `MobileApplication` does this automatically. Tests and apps that create the scene themselves have to call `root.setKeyboardOverlap(overlap, duration, curve)`, for example with the values of `MobileFx.keyboardOverlapProperty()`.

`keyboardOverlapProperty()` is how far the keyboard currently covers the root in scene pixels. Note that this is not the height of the keyboard. It includes the home indicator or navigation bar, and it is 0 for the floating keyboard of the iPad.

Content outside of a shell also stays visible. The root adds padding below the `ScrollPane` around the focused text field and scrolls the field into view. For a text area that is taller than the remaining space, it scrolls to the caret.

## Shell

_Shell_ contains the pages of an app and is typically the content of a `MobileRoot`. It has a stack of pages for each tab, and the tab bar:

```java
@Override
public void start(MobileRoot root) {
    var shell = new Shell();
    shell.addTab("Devices", Icons.SEARCH, new DevicesPage());
    // created when the tab is selected for the first time, so the settings field is already set
    logs = shell.addTab("Logs", Icons.REFRESH, tab -> new LogsPage(shell, settings));
    settings = shell.addTab("Settings", Icons.CHECK, new SettingsPage());
    root.setContent(shell);
}
```

The navigation follows the platform:

| | iOS | Android |
|---|---|---|
| A pushed page | slides in from the right with the spring of UIKit, while the page below gets darker | moves with the shared axis transition of Material |
| Back | a swipe from the left edge drags the page back | the system back comes from the back handler of the app |
| Another tab | the content switches immediately, as in UITabBarController | fades through |
| Tabs on larger screens | from 690 pt on, the tab bar is at the top, as on the iPad. A phone in landscape keeps it at the bottom | from the medium width on (`widthClassProperty()`), the tabs are on the navigation rail of Material at the left, unless the screen is too low for it |

### Tabs

`addTab` returns the tab. `select` shows a tab, and `setBadge` on the tab puts a dot or a count at the icon. `selectedTabProperty()` is the tab that is currently showing. A tap on this tab goes back to the root page of the tab. The tab bar only shows if there are at least two tabs.

`addTab` also accepts a function instead of a page. The root page is then created when the tab is selected for the first time, as with TabView in SwiftUI and NavHost in Compose. This way the page can use its tab and any tabs that were added later. The first tab is selected right away, so `addTab` immediately creates the page.

### Going forward and back

`push` shows a new page on top of the current one. `replace` swaps the top page for a sibling, such as the next entry of a list. The sibling slides in from the right with `SlideDirection.NEXT` and from the left with `PREVIOUS`.

`back()` does the first of the following things that applies:

1. Cancel the window of a stock `Dialog`.
2. Close a popup window of JavaFX.
3. Close the overlay that was opened last, or go back in the full-screen content (see [Back and focus](#back-and-focus)).
4. Collapse an expanded navigation rail that covers the pages.
5. End the contextual mode of the top app bar.
6. Let the page handle it (`Page.onBack`).
7. Pop a page.
8. Return to the first tab.

### Safe area and floating bars

The shell keeps the bars clear of the system bars and the display cutout, using `safeAreaProperty()`.

On iOS the tab bar and the toolbar of a page float over the end of the page and over the home indicator, as in iOS 27. The tab bar is a capsule with another capsule around the selected tab. On a phone in landscape the bars do not float.

If the content of the page is a `ScrollPane` or a `ListView`, it continues below the floating bars and can be scrolled until the last row is clear of them (see `Page.getBottomContentInset()`). Any other content ends above the bars.

### Pages and the keyboard

When the software keyboard opens, the shell lifts the bottom of the pages above it. A page that cannot scroll keeps the same size, and the behavior depends on the platform:

- iOS: the keyboard covers the end of the page, as in UIKit.
- Android: the shell moves the page up together with the bars, just far enough that the focused field sits directly on the keyboard. Android pans windows without a scroll container the same way.

## Page

_Page_ is one screen of the shell. It has a `TopAppBar` and the content below:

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

_ScreenOrientation_ contains the orientations that a page allows while it is showing, like supportedInterfaceOrientations of a view controller:

- `ANY` follows the rotation of the phone within the orientations declared by the app.
- `PORTRAIT` is upright only.
- `LANDSCAPE` is left or right.
- `LANDSCAPE_LEFT` is the side with the top edge of the phone at the left.
- `ALL` includes upside down.

The orientation can be set for the whole shell and for a single page:

```java
shell.setOrientationLock(OrientationLock.PORTRAIT);
var teleop = new TeleopPage();
teleop.setOrientationLock(OrientationLock.LANDSCAPE);
shell.push(teleop);
```

A page without an orientation uses the one of the shell, which is `ANY` by default. The shell applies the orientation of the next page when a navigation starts, so going from one landscape page to another does not rotate through portrait. `mobilefx-host` passes the orientation on to the phone.

## ListDetailPage

_ListDetailPage_ shows a list next to the details of the selected entry, like ListDetailPaneScaffold in Compose and UISplitViewController in UIKit. It needs a page for the list and a placeholder page, which is typically empty:

```java
var devices = new DevicesPage();
var empty = new Page("", new StackPane());
var split = new ListDetailPage(devices, empty);
devices.setOnOpen(device -> split.showDetail(new DevicePage(device)));
shell.addTab("Devices", Icons.SEARCH, split);
```

The layout depends on the width:

- At the expanded width, the list has a 360 px wide pane on the left, and `showDetail` puts the detail page into the pane next to it. Each pane has a separate app bar, FAB, and content. The placeholder is shown while there is no detail.
- At smaller widths only the list is shown, and `showDetail` pushes the detail page onto the stack of the tab.

`setTiledFrom(MEDIUM)` also shows both panes from the medium width on, for example on a phone in landscape. `setTiledFrom(null)` never does, not even on a large phone in landscape that counts as expanded.

### Changing the detail

`showDetail(sibling, direction)` moves to a sibling of the detail, such as the next module. In a pane it replaces the detail in place. Otherwise the sibling slides in from the given side, as with `Shell.replace`. `detailProperty()` is cleared when the user goes back from the detail to the list.

When the page starts or stops showing both panes, the detail moves between the pane and the stack without an animation.

### Bars and back

The app bar of the list has the back or drawer button of the shell. At the bottom, the shell shows the bottom bar of the detail while a detail is open, and otherwise the one of the list.

While both panes are showing, back does the first of the following things that applies:

1. Ask the detail page.
2. Ask the list page.
3. Pop a page that was pushed on top of the detail.
4. Clear the detail.
5. Continue with the shell.

## LicensesPage

_LicensesPage_ shows the open source licenses of an app, like LicensePage in Flutter, the oss-licenses screen on Android, and the Acknowledgements of iOS apps:

```java
var licenses = new LicensesPage("Robots", "1.2.0", null);
licenses.getLicenses().add(LicensesPage.License.fromResource("chart-fx", "Apache License 2.0", null, RobotsApp.class, "chart-fx.txt"));
shell.push(licenses);
```

At the top it shows the name, the version, and the legal text of the app. The version and the legal text may be null. Each license has a row that opens the full text. The licenses of the library are already in the list, and the app adds the remaining ones to `getLicenses()`.

## TopAppBar

_TopAppBar_ is the bar at the top of a page. It has a navigation button, a title, action buttons, and an overflow menu:

```java
page.getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
var bar = page.getTopAppBar();
bar.getOverflowItems().addAll(new CheckMenuItem("Camera"), new MenuItem("Export"));
bar.setOnContextualClose(event -> selection.clear());
bar.setTitle(selection.size() + " selected");
bar.setContextual(true);
```

![TopAppBar](../images/controls/top-app-bars--title-and-actions.png)

On iOS the title is centered and semibold, as in UINavigationBar. On Android it is at the start, as in the top app bar of Material. The shell adds the back button of a pushed page, which is a chevron on iOS and an arrow on Android, and the menu button of a drawer.

### Large titles

`setTitleSize(MEDIUM)` or `LARGE` shows a large title above the content, which collapses into the bar as the page scrolls. On Android these are the medium and large top app bars of Material 3. On iOS both are the large title of UINavigationBar, which has only one size.

This requires a page that scrolls with a `ScrollPane` or a `ListView` (see `Page.getScroller`). If the finger lifts while the title is half under the bar, the page scrolls until the title is either completely visible or completely hidden.

### Scroll behavior

With `setScrollBehavior(ENTER_ALWAYS)`, the bar on Android hides with the finger as the page scrolls down and comes back on any scroll up. When the scrolling stops, the bar snaps to whichever of the two states is closer, as in Compose. The default is `PINNED`, which keeps the bar in place. On iOS the bar always stays in place.

### Contextual mode

`setContextual(true)` turns the bar into the contextual top app bar of Material 3 in the accent color, for example while items are selected. iOS uses the same bar instead of the edit mode of UIKit. The page sets the title, such as the number of selected items, and a close button temporarily replaces the navigation button.

The mode ends with the close button, with back, or with `setContextual(false)`. `onContextualClose` is called after the close button or back, for example to clear the selection.

### Overflow menu

The button of the overflow menu shows an ellipsis on iOS and three vertical dots on Android. Actions move into the menu if there are more than `setMaxActions(n)`, or if they don't fit next to the navigation button and 96 px of the title. They move starting with the last one and keep the order in the menu:

- An `IconButton` becomes an item with the icon and the text.
- A toggle becomes a check item that stays in sync in both directions.
- A `Button` or `ToggleButton` with a text becomes an item with this text.
- Anything else stays in the bar.

The items in `getOverflowItems()` are always in the menu, below the moved actions, like additionalOverflowItems in UIKit. A toggle among these items should be a `CheckMenuItem`.

## Tabs in a page

_TabPane_ is the JavaFX control to switch between sections within a page. It gets a skin (`IndicatorTabPaneSkin`) with an indicator that slides to the selected tab:

- iOS: a gray track with a raised indicator over the whole tab. iOS has no tabs inside a page, so they look like the segmented control.
- Android: the primary tabs of Material 3, with the indicator under the label, a divider under the row, and a ripple on press. A tab is selected when the finger lifts, not when it touches down.

![Tabs in a page](../images/controls/selection--tabs.png)

Two CSS properties change this on either platform:

| Property | Value | Effect |
|---|---|---|
| `-mobile-tab-indicator` | `label` | The indicator is under the label (default on Android). |
| | `underline` | The indicator is under the whole tab, like the secondary tabs of Material 3. |
| | `tab` | The indicator covers the whole tab (default on iOS). |
| `-mobile-tab-mode` | `fixed` | All tabs have the same width and fill the row, like the fixed tabs of Material (default on Android). |
| | `scrollable` | Each tab is as wide as the label, which works better for many tabs (default on iOS). |

The `fixed` mode only applies to tabs at the top of a pane that gets the width from the parent. The skin sets the `tabMinWidth` and `tabMaxWidth` of the pane.

## NavigationDrawer

_NavigationDrawer_ shows more destinations than fit on the tabs. It is a modal panel that slides in from the start edge:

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

_SideSheet_ is a panel with a title and a close button that slides in from the end edge over the dimmed page (scrim). A typical use case is filters next to a list on a tablet:

```java
new SideSheet("Filters", filters).show(shell);
```

A tap on the scrim, back, or a swipe toward the edge closes the panel and calls `onDismissed`. The close button does not call `onDismissed`. The body gets shorter while the keyboard is open.

On Android this is the modal side sheet of Material 3 with the curves of Material. iOS has no side sheet, so it uses the same panel with the spring of iOS sheets.

## BottomAppBar

_BottomAppBar_ shows up to four actions at the bottom of a page and replaces the tab bar while the page is showing:

```java
page.setBottomAppBar(new BottomAppBar(
        new IconButton(Icons.SEARCH, this::search),
        new IconButton(Icons.REFRESH, this::refresh)));
```

The actions are spread across the bar. The look depends on the platform:

- iOS: a UIToolbar with each action on a separate disc, as in iOS 27. The FAB of the page becomes the last button.
- Android: the bottom app bar of Material 3. The FAB of the page sits above the bar.

## FloatingToolbar

_FloatingToolbar_ shows a few actions of a page, typically `IconButton`s, in a pill over the content. It is similar to the floating toolbars in Compose and to the floating UIToolbar in iOS 26:

```java
var tools = new FloatingToolbar(
        new IconButton(Icons.EDIT, this::edit),
        new IconButton(Icons.SHARE, this::share));
tools.setFab(new FloatingActionButton(Icons.ADD, this::add));
tools.setScrollBehavior(FloatingToolbar.ScrollBehavior.EXIT_ALWAYS);
page.setFloatingToolbar(tools);
```

![FloatingToolbar](../images/controls/buttons--floating-toolbar.png)

The toolbar sits over the bottom center of the content, above the safe area and any bottom bar. `setChromeVisible(false)` on the page hides it together with the other bars.

- `setOrientation(Orientation.VERTICAL)` shows a column instead of a row.
- `setFab` adds a FAB after the pill, and `setExpanded(false)` shrinks the pill into the FAB.
- `setScrollBehavior(EXIT_ALWAYS)` moves the toolbar off the screen on Android while the `ScrollPane` of the page scrolls down. On iOS the toolbar always stays in place.
- The style class `vibrant` uses the vibrant colors of Material 3 on Android.

An empty `Region` with `HBox.setHgrow(spacer, Priority.ALWAYS)` splits the items of a row into groups. On iOS each group is a separate capsule.

## FloatingActionButton

_FloatingActionButton_ (FAB) is the main action of a page, for example to start a recording. It is a `Button` with the style class `fab`:

```java
page.setFab(new FloatingActionButton(Icons.ADD, this::record));
var large = new FloatingActionButton(Icons.ADD, this::record);
large.setSize(FloatingActionButton.Size.LARGE);
var extended = new FloatingActionButton(Icons.ADD, "Record", this::record);
extended.setText("00:42");
```

![FloatingActionButton](../images/controls/buttons--floating-action-buttons.png)

The place depends on the platform:

- iOS: there is no FAB, so the action is the last button of the top bar, or of the bottom bar if the page has one.
- Android: the FAB of Material 3 sits over the bottom right of the content, above a bottom app bar if there is one. When the tabs are on the navigation rail, the FAB is at the top of the rail, unless the page has a bottom app bar.

The default size is `REGULAR`, and `setSize` selects a larger one with `MEDIUM` or `LARGE`. `SMALL` is still available, but it is deprecated in Material 3 Expressive. All sizes except `REGULAR` are also style classes.

The constructor with a text creates an extended FAB with a label. `setText` can change the label later, for example to show the running time of a recording. On iOS the text only shows next to the icon if the page has a bottom bar, and the top bar only shows the icon.

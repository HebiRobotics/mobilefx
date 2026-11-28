package us.hebi.mobilefx.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * One screen: its own app bar plus content. The shell shows one page per tab at a time and keeps
 * the pushed ones in a stack, so a page is built once and shown many times.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Page {

    public Page(String title) {
        this(title, null);
    }

    public Page(String title, Node content) {
        topAppBar = new TopAppBar(title);
        setContent(content);
        bottomSheet.addListener((obs, old, sheet) -> ModalSheet.undock(old));
    }

    /**
     * The page's own top app bar, which starts with the page's title
     */
    public TopAppBar getTopAppBar() {
        return topAppBar;
    }

    /**
     * The shell whose stack the page is on or beside whose list it shows, null before it is in one and after it left
     */
    public final Shell getShell() {
        return shell;
    }

    void setShell(Shell shell) {
        this.shell = shell;
    }

    /**
     * What the page shows below its top app bar, as Tab's content. A change while the page shows swaps it in place.
     */
    public final ObjectProperty<Node> contentProperty() {
        return content;
    }

    @SuppressWarnings("unchecked")
    public final <T extends Node> T getContent() {
        return (T) content.get();
    }

    public final void setContent(Node content) {
        this.content.set(content);
    }

    /**
     * What scrolls the page, as UIKit's contentScrollView: a medium or large title collapses with it,
     * and it scrolls its end clear of the shell's floating bar. A ScrollPane, a ListView or a
     * PullToRefresh, by default the content. A page that wraps it, e.g. under an empty state,
     * sets it here. A change swaps the view, but a collapsing title, a FAB or a bottom bar that exits keep
     * following the first one, so set it before the page shows.
     */
    public final ObjectProperty<Node> scrollerProperty() {
        return scroller;
    }

    public final Node getScroller() {
        return scroller.get() != null ? scroller.get() : getContent();
    }

    public final void setScroller(Node scroller) {
        this.scroller.set(scroller);
    }

    /**
     * The page's main action, which the shell shows over the bottom right of the content on Android, above a bottom
     * bar, and in the top bar or the bottom bar on iOS. Null for none.
     */
    public final ObjectProperty<FloatingActionButton> fabProperty() {
        return fab;
    }

    public final FloatingActionButton getFab() {
        return fab.get();
    }

    public final void setFab(FloatingActionButton fab) {
        this.fab.set(fab);
    }

    /**
     * False hides the tab bar or bottom bar, the page's app bar and its FAB unless it is
     * {@link #fabVisibleWithoutChromeProperty() visible without the chrome} while the page shows, e.g. for a full
     * screen plot. A page without {@link #tabBarVisibleProperty() the tab bar} never shows it. True by default. In a
     * {@link ListDetailPage} the split page's value counts, not its panes'.
     */
    public final BooleanProperty chromeVisibleProperty() {
        return chromeVisible;
    }

    public final boolean isChromeVisible() {
        return chromeVisible.get();
    }

    public final void setChromeVisible(boolean value) {
        chromeVisible.set(value);
    }

    /**
     * True keeps the FAB over the content while the page {@link #chromeVisibleProperty() hides the chrome}, also on
     * iOS, e.g. a camera's shutter over a full screen view. On iOS a FAB whose action is in a bottom bar goes with the
     * bar. False by default.
     */
    public final BooleanProperty fabVisibleWithoutChromeProperty() {
        return fabVisibleWithoutChrome;
    }

    public final boolean isFabVisibleWithoutChrome() {
        return fabVisibleWithoutChrome.get();
    }

    public final void setFabVisibleWithoutChrome(boolean value) {
        fabVisibleWithoutChrome.set(value);
    }

    /**
     * A bar of actions in place of the tab bar while the page shows. Null for none.
     */
    public final ObjectProperty<BottomAppBar> bottomBarProperty() {
        return bottomBar;
    }

    public final BottomAppBar getBottomBar() {
        return bottomBar.get();
    }

    public final void setBottomBar(BottomAppBar bottomBar) {
        this.bottomBar.set(bottomBar);
    }

    /**
     * A few actions in a pill, which the shell shows over the bottom center of the content, 16 dp above its bottom as
     * Compose's ScreenOffset (FloatingToolbar.kt:690, androidx-main 0fdef378), above the safe area and above a bottom
     * bar, with a snackbar above it, and hides with the chrome. Null for none.
     */
    public final ObjectProperty<FloatingToolbar> floatingToolbarProperty() {
        return floatingToolbar;
    }

    public final FloatingToolbar getFloatingToolbar() {
        return floatingToolbar.get();
    }

    public final void setFloatingToolbar(FloatingToolbar floatingToolbar) {
        this.floatingToolbar.set(floatingToolbar);
    }

    /**
     * A standard bottom sheet docked on the page, as Compose's BottomSheetScaffold and UIKit's sheet with
     * largestUndimmedDetentIdentifier: it shows with the page without a scrim and rests at its smallest detent as a
     * peek, e.g. a {@link BottomSheet.Detent#height}, a drag moves it between its detents but never away, on an iPhone
     * it is a floating card below LARGE, like the modal sheet, and at LARGE covers the top app bar, and the content
     * behind it takes taps. The card sits at the screen's bottom only on a page that extends under the system bars.
     * Null for none, which takes one off.
     */
    public final ObjectProperty<BottomSheet> bottomSheetProperty() {
        return bottomSheet;
    }

    public final BottomSheet getBottomSheet() {
        return bottomSheet.get();
    }

    public final void setBottomSheet(BottomSheet bottomSheet) {
        this.bottomSheet.set(bottomSheet);
    }

    /**
     * False hides the page's top app bar while it shows, as UINavigationController's isNavigationBarHidden, e.g. for
     * a map, and the content starts below the status bar. True by default.
     */
    public final BooleanProperty topAppBarVisibleProperty() {
        return topAppBarVisible;
    }

    public final boolean isTopAppBarVisible() {
        return topAppBarVisible.get();
    }

    public final void setTopAppBarVisible(boolean value) {
        topAppBarVisible.set(value);
    }

    /**
     * False hides the tab bar while the page shows, e.g. a camera view, as hidesBottomBarWhenPushed: on iOS it fades
     * out in place after a push and shows at once on the way back. True by default.
     */
    public final BooleanProperty tabBarVisibleProperty() {
        return tabBarVisible;
    }

    public final boolean isTabBarVisible() {
        return tabBarVisible.get();
    }

    public final void setTabBarVisible(boolean value) {
        tabBarVisible.set(value);
    }

    /**
     * True runs the content up under the page's top app bar, which draws no background, as UIKit's
     * configureWithTransparentBackground and Flutter's extendBodyBehindAppBar, e.g. a map or a camera's picture to the
     * top edge with the bar's buttons over it. A medium or large title shows as the small one meanwhile, and a FAB or a
     * docked sheet stays where it was. False by default.
     */
    public final BooleanProperty topAppBarTransparentProperty() {
        return topAppBarTransparent;
    }

    public final boolean isTopAppBarTransparent() {
        return topAppBarTransparent.get();
    }

    public final void setTopAppBarTransparent(boolean value) {
        topAppBarTransparent.set(value);
    }

    /**
     * True gives the content the whole window, under the status bar, a cutout and the home indicator or navigation
     * bar, as SwiftUI's ignoresSafeArea() and Compose's edge-to-edge, e.g. a camera's picture. The content then keeps
     * its controls out of {@link #safeAreaProperty()} itself, as with Compose's WindowInsets. The page's bars, the tab
     * bar and a FAB keep out of the system's, and the page's {@link #scrollerProperty() scroller} starts and ends clear of
     * them and scrolls on under them, as UIScrollView's contentInsetAdjustmentBehavior and a LazyColumn's contentPadding.
     * In a {@link ListDetailPage} the split page's value counts. False by default.
     */
    public final BooleanProperty extendsUnderSystemBarsProperty() {
        return extendsUnderSystemBars;
    }

    public final boolean isExtendsUnderSystemBars() {
        return extendsUnderSystemBars.get();
    }

    public final void setExtendsUnderSystemBars(boolean value) {
        extendsUnderSystemBars.set(value);
    }

    /**
     * [px] the edges of the content that the status bar, a cutout and the home indicator or navigation bar cover while
     * the page {@link #extendsUnderSystemBarsProperty() extends under them}, as Compose's WindowInsets. On iOS also the
     * home indicator's edge of a page without the tab bar whose content is its scroller, which scrolls on under it as a
     * UIScrollView. Empty otherwise. Unlike SwiftUI's safeAreaInsets it leaves out the page's own bars: 0 at an edge
     * where one of them shows, which keeps out of the system's: see
     * {@link #topContentInsetProperty()} under a transparent top app bar and {@link #getContentInset()} over a bar that
     * floats. Follows a rotation. From the shell's chrome.
     */
    public final ReadOnlyObjectProperty<Insets> safeAreaProperty() {
        return safeArea.getReadOnlyProperty();
    }

    public final Insets getSafeArea() {
        return safeArea.get();
    }

    void setSafeArea(Insets value) {
        safeArea.set(value);
    }

    /**
     * The appearance of the system bars while the page shows, as UIViewController's preferredStatusBarStyle and
     * Compose's enableEdgeToEdge(SystemBarStyle.dark(...)): DARK for light icons over a dark picture under them in the
     * light mode as well. On iOS the window's style, which the keyboard and the system's sheets follow too. Null, the
     * default, follows the app's {@link MobileTheme#appearanceProperty() appearance}.
     */
    public final ObjectProperty<MobileTheme.Appearance> systemBarsAppearanceProperty() {
        return systemBarsAppearance;
    }

    public final MobileTheme.Appearance getSystemBarsAppearance() {
        return systemBarsAppearance.get();
    }

    public final void setSystemBarsAppearance(MobileTheme.Appearance value) {
        systemBarsAppearance.set(value);
    }

    /**
     * The orientations the phone keeps to while the page shows, as a view controller's supportedInterfaceOrientations.
     * The shell sets the next page's as a navigation starts, so landscape to landscape does not turn through portrait.
     * Null, the default, keeps to the shell's {@link Shell#orientationLockProperty()}.
     */
    public final ObjectProperty<ScreenOrientation> orientationLockProperty() {
        return orientationLock;
    }

    public final ScreenOrientation getOrientationLock() {
        return orientationLock.get();
    }

    public final void setOrientationLock(ScreenOrientation value) {
        orientationLock.set(value);
    }

    // the page's own lock or else its shell's, see MobileTheme.followPage
    ScreenOrientation orientationLock() {
        if (getOrientationLock() != null) {
            return getOrientationLock();
        }
        return shell != null ? shell.getOrientationLock() : ScreenOrientation.ANY;
    }

    // the page's own screen-on or its shell's, see MobileTheme.followPage
    boolean keepScreenOn() {
        return isKeepScreenOn() || (shell != null && shell.isKeepScreenOn());
    }

    /**
     * True keeps the screen from dimming and locking while the page shows, e.g. a live plot, as does the shell's
     * {@link Shell#keepScreenOnProperty()}. False by default.
     */
    public final BooleanProperty keepScreenOnProperty() {
        return keepScreenOn;
    }

    public final boolean isKeepScreenOn() {
        return keepScreenOn.get();
    }

    public final void setKeepScreenOn(boolean value) {
        keepScreenOn.set(value);
    }

    /**
     * [px] how far the transparent top app bar and the status bar under it cover the top of the content, below which
     * the app keeps its own controls, as UIKit's safeAreaInsets.top. 0 while the bar has its background or is hidden.
     * From the shell's layout.
     */
    public final ReadOnlyDoubleProperty topContentInsetProperty() {
        return topContentInset.getReadOnlyProperty();
    }

    public final double getTopContentInset() {
        return topContentInset.get();
    }

    void setTopContentInset(double value) {
        topContentInset.set(value);
    }

    /**
     * @return true if the page consumed back itself, e.g. to leave selection mode
     */
    public boolean onBack() {
        return false;
    }

    /**
     * Runs on every return to the page, e.g. back from a pushed page or a window taking its shell's scene back, so
     * one-time work needs the app's own guard.
     */
    public void onShow() {
    }

    /**
     * Runs whenever the page stops showing, e.g. under a pushed page, for another tab, when its shell's scene leaves its
     * window or the shell its scene, before the next page's onShow.
     */
    public void onHide() {
    }

    /**
     * Runs once after the page left its stack, e.g. on back, replace, popToRoot or as a list-detail page's removed
     * detail, and its view left the scene, or when its shell left the scene, where it closes what it owns, e.g. a native
     * view. A page under another page or in another tab is not removed.
     */
    public void onRemoved() {
    }

    /**
     * [px] how far the shell's bar floats over the bottom of the content, as UIKit's adjustedContentInset. The
     * page's scroller shows under the bar and scrolls its end clear of it and of a FAB over it, as the bottom
     * content padding of Material's lists, other content ends above the bar.
     */
    public double getContentInset() {
        return contentInset;
    }

    void setContentInset(double contentInset) {
        this.contentInset = contentInset;
    }

    // the content, or the scroll pane a PullToRefresh holds, has the style class grouped, whose background the bar and the
    // edge fade take on iOS
    boolean isGrouped() {
        var content = getContent() instanceof PullToRefresh pull ? pull.getScroll() : getContent();
        return content != null && content.getStyleClass().contains(Styles.GROUPED);
    }

    // of the page whose scroller it is, 0 for any other
    static double contentInset(Node scroller) {
        return scroller.getProperties().get(Page.class) instanceof Page page ? page.scrollerInset : 0;
    }

    // [px] of the page whose scroller it is the safe area's top, which the scroller starts below and scrolls on under,
    // 0 for any other
    static double safeTop(Node scroller) {
        return scroller.getProperties().get(Page.class) instanceof Page page ? page.getSafeArea().getTop() : 0;
    }

    // the content inset and a FAB over the scroller, from the shell's layout
    double getScrollerInset() {
        return scrollerInset;
    }

    void setScrollerInset(double scrollerInset) {
        this.scrollerInset = scrollerInset;
    }

    /**
     * [px] the readable width of {@link #column}, 720 by default
     */
    public final DoubleProperty columnWidthProperty() {
        return columnWidth;
    }

    public final double getColumnWidth() {
        return columnWidth.get();
    }

    public final void setColumnWidth(double value) {
        columnWidth.set(value);
    }

    /**
     * The content of a single column page, centered at a readable width on tablets, where full width
     * rows put the name and its value far apart. Goes into the page's ScrollPane.
     */
    protected Region column(Region content) {
        content.maxWidthProperty().bind(columnWidth);
        var column = new StackPane(content);
        column.setAlignment(Pos.TOP_CENTER);
        return column;
    }

    /**
     * A page's content in a ScrollPane at the page's width that scrolls only up and down, as a table view's rows,
     * which also scroll on a phone in landscape. A page of ListGroups takes {@link #groupedScrollPane}. The content may
     * be null and set later.
     */
    public static ScrollPane scrollPane(Node content) {
        var scroll = new ScrollPane(content);
        Skins.verticalOnly(scroll);
        return scroll;
    }

    /**
     * A page of ListGroups in a {@link #scrollPane} with the style class grouped, for the grouped background. The
     * content may be null and set later.
     */
    public static ScrollPane groupedScrollPane(Node content) {
        var scroll = scrollPane(content);
        scroll.getStyleClass().add(Styles.GROUPED);
        return scroll;
    }

    private final TopAppBar topAppBar;
    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");
    private final ObjectProperty<Node> scroller = new SimpleObjectProperty<>(this, "scroller");
    private final ObjectProperty<FloatingActionButton> fab = new SimpleObjectProperty<>(this, "fab");
    private final BooleanProperty chromeVisible = new SimpleBooleanProperty(this, "chromeVisible", true);
    private final BooleanProperty fabVisibleWithoutChrome = new SimpleBooleanProperty(this, "fabVisibleWithoutChrome");
    private final ObjectProperty<BottomAppBar> bottomBar = new SimpleObjectProperty<>(this, "bottomBar");
    private final ObjectProperty<FloatingToolbar> floatingToolbar = new SimpleObjectProperty<>(this, "floatingToolbar");
    private final ObjectProperty<BottomSheet> bottomSheet = new SimpleObjectProperty<>(this, "bottomSheet");
    private final BooleanProperty topAppBarVisible = new SimpleBooleanProperty(this, "topAppBarVisible", true);
    private final BooleanProperty tabBarVisible = new SimpleBooleanProperty(this, "tabBarVisible", true);
    private final BooleanProperty topAppBarTransparent = new SimpleBooleanProperty(this, "topAppBarTransparent");
    private final BooleanProperty extendsUnderSystemBars = new SimpleBooleanProperty(this, "extendsUnderSystemBars");
    private final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(this, "safeArea", Insets.EMPTY);
    private final ObjectProperty<MobileTheme.Appearance> systemBarsAppearance = new SimpleObjectProperty<>(this, "systemBarsAppearance");
    private final ObjectProperty<ScreenOrientation> orientationLock = new SimpleObjectProperty<>(this, "orientationLock");
    private final BooleanProperty keepScreenOn = new SimpleBooleanProperty(this, "keepScreenOn");
    private final ReadOnlyDoubleWrapper topContentInset = new ReadOnlyDoubleWrapper(this, "topContentInset");
    private Shell shell;
    private double contentInset;
    private double scrollerInset;
    private final DoubleProperty columnWidth = new SimpleDoubleProperty(this, "columnWidth", COLUMN_WIDTH);

    private static final double COLUMN_WIDTH = 720;

}

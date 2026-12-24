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
 * A screen of the app, with a top app bar and the content below it. The {@link Shell} has a stack of pages for each tab
 * and shows the top page of the selected tab. The other pages stay in their stacks, so a page is only built once and
 * can be shown many times.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class Page {

    /**
     * Creates a page without content. The title can be changed later with {@code getTopAppBar().setTitle(...)}.
     */
    public Page(String title) {
        this(title, null);
    }

    /**
     * Creates a page. The title can be changed later with {@code getTopAppBar().setTitle(...)}.
     */
    public Page(String title, Node content) {
        topAppBar = new TopAppBar(title);
        setContent(content);
        bottomSheet.addListener((obs, old, sheet) -> ModalSheet.undock(old));
    }

    /**
     * The top app bar of the page. It starts with the title of the page.
     */
    public TopAppBar getTopAppBar() {
        return topAppBar;
    }

    /**
     * The shell that contains the page, either in a stack or in a pane of a {@link ListDetailPage}. Null before the
     * page was added and after it was removed.
     */
    public final Shell getShell() {
        return shell;
    }

    void setShell(Shell shell) {
        this.shell = shell;
    }

    /**
     * The node below the top app bar. If the content changes while the page shows, it is swapped in place.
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
     * The node that scrolls the page: a ScrollPane, a ListView, or a {@link PullToRefresh}. The default is the content.
     * If the scroller is only a part of the content, e.g., because it sits under an empty state, it has to be set here.
     * <p>
     * A medium or large title collapses as the scroller scrolls, and the end of the scroller stays clear of the
     * floating bars of the shell.
     * <p>
     * The scroller can change while the page shows, and a collapsing title then follows the new one. However, a FAB
     * that collapses, or a top or bottom bar that hides on scroll, keeps following the first scroller. A page with one
     * of those has to set the scroller before it shows.
     * <p>
     * Similar to contentScrollView in UIKit.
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
     * The button for the main action of the page. Null for none. The position depends on the platform:
     * <ul>
     * <li>Android: over the bottom right of the content and above a bottom bar, or in the navigation rail on wide
     * screens</li>
     * <li>iOS: a button in the bottom bar, or in the top app bar if the page has no bottom bar</li>
     * </ul>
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
     * Whether the bars and the FAB show together with the page. False hides the tab bar or bottom bar, the top app bar,
     * the floating toolbar, and the FAB, e.g., for a full-screen plot. The FAB can stay visible with
     * {@link #fabVisibleWithoutChromeProperty()}. True by default.
     * <p>
     * True does not show a tab bar that was hidden with {@link #tabBarVisibleProperty()}. For a {@link ListDetailPage}
     * only the value of the ListDetailPage counts, and the values of the pages in the panes are ignored.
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
     * Whether the FAB stays over the content while {@link #chromeVisibleProperty()} hides the bars, e.g., for the
     * shutter button of a camera. This also works on iOS, where the FAB is normally a button in a bar. However, if the
     * page has a bottom bar on iOS, the FAB is hidden together with the bar. False by default.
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
     * A bar with actions that replaces the tab bar while the page shows. Null for none.
     */
    public final ObjectProperty<BottomAppBar> bottomAppBarProperty() {
        return bottomAppBar;
    }

    public final BottomAppBar getBottomAppBar() {
        return bottomAppBar.get();
    }

    public final void setBottomAppBar(BottomAppBar bottomBar) {
        this.bottomAppBar.set(bottomBar);
    }

    /**
     * A toolbar with a few actions over the bottom center of the content. Null for none.
     * <p>
     * The toolbar sits 16 dp above the bottom of the content, like ScreenOffset in Compose, and stays clear of a bottom
     * bar and the safe area. On iOS it reaches 6 pt into the safe area, like the toolbar in UIKit. A snackbar shows
     * above the toolbar. The toolbar is hidden if {@link #chromeVisibleProperty()} is false.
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
     * A sheet that is docked at the bottom of the page. Null for none, which also removes a docked sheet.
     * <p>
     * The sheet shows together with the page. It has no scrim, so the content behind it still takes taps. It rests
     * at the smallest detent by default, such as a {@link BottomSheet.Detent#height}. Users can drag it to the other
     * detents but can't close it.
     * <p>
     * On an iPhone the sheet is a floating card, like a modal sheet. At LARGE it covers the top app bar. The card only
     * reaches the bottom of the screen if the page {@link #extendsUnderSystemBarsProperty() extends under the system
     * bars}.
     * <p>
     * Similar to BottomSheetScaffold in Compose and to a sheet with largestUndimmedDetentIdentifier in UIKit.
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
     * Whether the top app bar shows together with the page. Without the bar the content starts below the status bar,
     * e.g., for a map. True by default.
     * <p>
     * Similar to isNavigationBarHidden of UINavigationController in UIKit.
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
     * Whether the tab bar shows together with the page. False hides the tab bar, e.g., for a camera view. For a
     * {@link ListDetailPage} only the value of the ListDetailPage counts. On iOS the tab bar fades out after a push and
     * shows immediately on the way back. True by default.
     * <p>
     * Similar to hidesBottomBarWhenPushed in UIKit.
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
     * Whether the content extends under the top app bar. The bar then has no background, so only the title and the
     * buttons are drawn over the content, e.g., over a map or a camera picture. False by default.
     * <p>
     * A medium or large title shows as a small one while the bar is transparent. A FAB or a docked sheet does not move.
     * <p>
     * Similar to configureWithTransparentBackground in UIKit and to extendBodyBehindAppBar in Flutter.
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
     * Whether the content covers the whole window, including the areas under the status bar, a cutout, and the home
     * indicator or navigation bar. This is useful for a camera picture, for example. False by default.
     * <p>
     * The app has to keep the controls in the content clear of {@link #safeAreaProperty()}. The following parts stay
     * clear automatically:
     * <ul>
     * <li>The bars of the page, the tab bar, and a FAB</li>
     * <li>The start and the end of the {@link #scrollerProperty() scroller}. In between, the scroller scrolls under the
     * system bars.</li>
     * </ul>
     * For a {@link ListDetailPage} only the value of the ListDetailPage counts, and the values of the pages in the
     * panes are ignored.
     * <p>
     * Similar to ignoresSafeArea() in SwiftUI and to edge-to-edge in Compose. The scroller behaves like
     * contentInsetAdjustmentBehavior of UIScrollView, or like the contentPadding of a LazyColumn.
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
     * [px] The edges of the content that are covered by the system bars, a display cutout, and the home indicator. The
     * shell updates the value, e.g., after a rotation. It is empty, except for:
     * <ul>
     * <li>A page that {@link #extendsUnderSystemBarsProperty() extends under the system bars}</li>
     * <li>iOS: the edge of the home indicator on a page without a tab bar, if the content is also the scroller. The
     * content then scrolls under the home indicator, like a UIScrollView.</li>
     * </ul>
     * The value is 0 at an edge where a bar of the page shows, because the bar already stays clear of the system bars.
     * The bars of the page are not included. {@link #topContentInsetProperty()} covers a transparent top app bar, and
     * {@link #getBottomContentInset()} covers a floating bar at the bottom.
     * <p>
     * Similar to WindowInsets in Compose. In contrast to safeAreaInsets in SwiftUI, the bars of the page don't count.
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
     * The appearance of the system bars while the page shows. DARK shows light icons, e.g., for a dark picture under
     * the bars while the app is in light mode. Null follows the {@link MobileTheme#appearanceProperty() appearance} of
     * the app. The default is null.
     * <p>
     * On iOS this changes the style of the window, so the keyboard and the sheets of the system follow it too.
     * <p>
     * Similar to preferredStatusBarStyle of UIViewController in UIKit and to enableEdgeToEdge(SystemBarStyle.dark(...))
     * in Compose.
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
     * The orientations that the phone can rotate to while the page shows. Null uses the value of
     * {@link Shell#orientationLockProperty()}. The default is null.
     * <p>
     * The shell applies the value of the next page as soon as a navigation starts. Going from one landscape page to
     * another therefore does not rotate through portrait.
     * <p>
     * Similar to supportedInterfaceOrientations of a view controller in UIKit.
     */
    public final ObjectProperty<OrientationLock> orientationLockProperty() {
        return orientationLock;
    }

    public final OrientationLock getOrientationLock() {
        return orientationLock.get();
    }

    public final void setOrientationLock(OrientationLock value) {
        orientationLock.set(value);
    }

    // the lock of the page, otherwise the one of the shell, see MobileTheme.setShownPage
    OrientationLock getEffectiveOrientationLock() {
        if (getOrientationLock() != null) {
            return getOrientationLock();
        }
        return shell != null ? shell.getOrientationLock() : OrientationLock.ANY;
    }

    // whether the page or the shell keeps the screen on, see MobileTheme.setShownPage
    boolean isScreenKeptOn() {
        return isKeepScreenOn() || (shell != null && shell.isKeepScreenOn());
    }

    /**
     * Whether the screen is kept from dimming and locking while the page shows, e.g., for a live plot. False by
     * default. {@link Shell#keepScreenOnProperty()} does the same for all pages of the shell.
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
     * [px] How much of the top of the content is covered by the status bar and a
     * {@link #topAppBarTransparentProperty() transparent} top app bar. The app has to keep the controls in the content
     * below this height. The value is 0 while the bar has a background or is hidden. The shell updates the value during
     * layout.
     * <p>
     * Similar to safeAreaInsets.top in UIKit.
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
     * Called when the user navigates back, before the page is removed. A page can override this to handle back itself,
     * e.g., to leave a selection mode. {@link Shell#pop()} removes the page without calling this method, e.g., after
     * the user chose to discard changes.
     *
     * @return true if the page has handled back and should stay
     */
    public boolean onBack() {
        return false;
    }

    /**
     * Called every time the page shows. This includes a return from a pushed page, or if the scene of the shell is set
     * on a window again. Work that should only run once needs a separate check.
     */
    public void onShow() {
    }

    /**
     * Called every time the page stops showing, before onShow of the next page. The page may still be in use, for
     * example under a pushed page or in another tab. It is also called if the scene of the shell leaves the window, or
     * if the shell leaves the scene.
     */
    public void onHide() {
    }

    /**
     * Called once after the page was removed from the stack and is no longer in the scene, or after the shell has left
     * the scene. This is the place to close resources of the page, such as a native view.
     * <p>
     * A page is removed by going back, by replace or popToRoot, or if it was the detail of a {@link ListDetailPage} and
     * the detail changes. A page under another page or in another tab is not removed.
     */
    public void onRemoved() {
    }

    /**
     * [px] How much of the bottom of the content is covered by a floating bar of the shell. The scroller of the page
     * shows under the bar. The end of the scroller stays clear of the bar, and also of a FAB above the bar. Other
     * content ends above the bar.
     * <p>
     * Similar to adjustedContentInset in UIKit and to the bottom content padding of lists in Material.
     */
    public double getBottomContentInset() {
        return bottomContentInset;
    }

    void setBottomContentInset(double contentInset) {
        this.bottomContentInset = contentInset;
    }

    // Whether the content, or the scroll pane of a PullToRefresh, has the style class grouped. On iOS the top app bar
    // and the edge fade then use the grouped background.
    boolean isGrouped() {
        var content = getContent() instanceof PullToRefresh pull ? pull.getScroll() : getContent();
        return content != null && content.getStyleClass().contains(Styles.GROUPED);
    }

    // the scroller inset of the page that the scroller belongs to, 0 without a page
    static double getScrollerInset(Node scroller) {
        return scroller.getProperties().get(Page.class) instanceof Page page ? page.scrollerInset : 0;
    }

    // [px] the top safe area of the page that the scroller belongs to, 0 without a page. The scroller starts below the
    // safe area and scrolls under it.
    static double getTopSafeArea(Node scroller) {
        return scroller.getProperties().get(Page.class) instanceof Page page ? page.getSafeArea().getTop() : 0;
    }

    // [px] the bottom that the end of the scroller stays clear of: the bottom content inset, the safe area, and a FAB.
    // Set by the shell during layout.
    double getScrollerInset() {
        return scrollerInset;
    }

    void setScrollerInset(double scrollerInset) {
        this.scrollerInset = scrollerInset;
    }

    /**
     * [px] The maximum width of the content in {@link #createColumn}, 720 by default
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
     * Creates a column for the content of the page. The column is centered and not wider than
     * {@link #columnWidthProperty()}. Otherwise the name and the value of a row would be far apart on a tablet. The
     * result is meant to go into the ScrollPane of the page.
     */
    protected Region createColumn(Region content) {
        content.maxWidthProperty().bind(columnWidth);
        var column = new StackPane(content);
        column.setAlignment(Pos.TOP_CENTER);
        return column;
    }

    /**
     * Creates a ScrollPane for the content of a page. The content is as wide as the page and only scrolls up and down.
     * Without a ScrollPane, a page that is too tall for a phone in landscape can't scroll. A page with ListGroups
     * should use {@link #createGroupedScrollPane}. The content may be null and set later.
     */
    public static ScrollPane createScrollPane(Node content) {
        var scroll = new ScrollPane(content);
        Skins.setVerticalOnly(scroll);
        return scroll;
    }

    /**
     * Creates a ScrollPane like {@link #createScrollPane} for a page with ListGroups. It has the style class grouped, which
     * sets the grouped background. The content may be null and set later.
     * <p>
     * The ScrollPane does not add any padding. Each {@link ListGroup} already has padding at the sides, so a box around
     * the groups should not add more. Other nodes start at the edge of the page and need padding, such as a button
     * below a group.
     */
    public static ScrollPane createGroupedScrollPane(Node content) {
        var scroll = createScrollPane(content);
        scroll.getStyleClass().add(Styles.GROUPED);
        return scroll;
    }

    private final TopAppBar topAppBar;
    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");
    private final ObjectProperty<Node> scroller = new SimpleObjectProperty<>(this, "scroller");
    private final ObjectProperty<FloatingActionButton> fab = new SimpleObjectProperty<>(this, "fab");
    private final BooleanProperty chromeVisible = new SimpleBooleanProperty(this, "chromeVisible", true);
    private final BooleanProperty fabVisibleWithoutChrome = new SimpleBooleanProperty(this, "fabVisibleWithoutChrome");
    private final ObjectProperty<BottomAppBar> bottomAppBar = new SimpleObjectProperty<>(this, "bottomAppBar");
    private final ObjectProperty<FloatingToolbar> floatingToolbar = new SimpleObjectProperty<>(this, "floatingToolbar");
    private final ObjectProperty<BottomSheet> bottomSheet = new SimpleObjectProperty<>(this, "bottomSheet");
    private final BooleanProperty topAppBarVisible = new SimpleBooleanProperty(this, "topAppBarVisible", true);
    private final BooleanProperty tabBarVisible = new SimpleBooleanProperty(this, "tabBarVisible", true);
    private final BooleanProperty topAppBarTransparent = new SimpleBooleanProperty(this, "topAppBarTransparent");
    private final BooleanProperty extendsUnderSystemBars = new SimpleBooleanProperty(this, "extendsUnderSystemBars");
    private final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(this, "safeArea", Insets.EMPTY);
    private final ObjectProperty<MobileTheme.Appearance> systemBarsAppearance = new SimpleObjectProperty<>(this, "systemBarsAppearance");
    private final ObjectProperty<OrientationLock> orientationLock = new SimpleObjectProperty<>(this, "orientationLock");
    private final BooleanProperty keepScreenOn = new SimpleBooleanProperty(this, "keepScreenOn");
    private final ReadOnlyDoubleWrapper topContentInset = new ReadOnlyDoubleWrapper(this, "topContentInset");
    private Shell shell;
    private double bottomContentInset;
    private double scrollerInset;
    private final DoubleProperty columnWidth = new SimpleDoubleProperty(this, "columnWidth", COLUMN_WIDTH);

    private static final double COLUMN_WIDTH = 720;

}

package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * The main container of an app, which is typically the content of a {@link MobileRoot}. It holds the pages, with a tab
 * bar for the main destinations and a separate stack of pages for each tab. {@link #push} opens a page on top of the
 * current one, and {@link #back} returns to the previous one. The sheets of the shell show on the layers of the root.
 * <p>
 * The transitions follow the platform, see {@link Motion}. For example, a pushed page on iOS slides in from the right,
 * and going back reverses the motion. The new page is the current page and gets input as soon as the transition starts.
 * Another navigation first finishes a transition that is still running, so switching quickly can't interrupt the
 * callbacks of a page.
 * <p>
 * On Android the tabs are on a navigation rail at the left from the medium width on, if the height is at least 480 dp.
 * A phone in landscape therefore keeps them in the navigation bar. An optional {@link NavigationDrawer} holds more
 * destinations. On a wide screen the drawer shows next to the pages, see {@link #drawerTileableProperty()}.
 * <p>
 * Similar to UITabBarController with a navigation stack for each tab in UIKit, and to a NavigationBar with a NavHost in
 * Compose.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Shell extends StackPane {

    /**
     * The window size classes of Material, which also match the compact and regular widths of the iPad
     */
    public enum WidthClass {COMPACT, MEDIUM, EXPANDED}

    /**
     * The side from which a sibling page slides in: NEXT from the right, PREVIOUS from the left
     */
    public enum SlideDirection {NEXT, PREVIOUS}

    // NEXT and PREVIOUS replace a page by a sibling from the right or the left
    private enum Move {NONE, FADE, FORWARD, BACK, NEXT, PREVIOUS}

    public Shell() {
        getStyleClass().add("shell");
        pages.getStyleClass().add("pages");
        chrome = new Chrome(this, pages);
        tabBarScrollBehavior = new TabBarScrollBehavior(this, chrome);
        LargeContentPress.install(chrome.getTabBar(), tabs);
        getChildren().add(chrome.getFrame());
        // if a page cannot shrink enough for the keyboard, the top bar stays in place and the keyboard covers the end
        // of the page
        setAlignment(chrome.getFrame(), Pos.TOP_CENTER);
        // clips the pages, so a sliding page is not visible in the side insets of a phone in landscape
        var pagesClip = new Rectangle();
        pagesClip.widthProperty().bind(pages.widthProperty());
        pagesClip.heightProperty().bind(pages.heightProperty());
        pages.setClip(pagesClip);
        pageDim.getStyleClass().add("page-dim");
        pageDim.setMouseTransparent(true);
        // Android has its own back gesture
        if (!Motion.ANDROID) {
            pages.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onEdgePressed);
            pages.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onEdgeDragged);
            pages.addEventFilter(MouseEvent.MOUSE_RELEASED, this::onEdgeReleased);
        }
        pages.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onDrawerEdgePressed);
        pages.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onDrawerEdgeDragged);
        pages.addEventFilter(MouseEvent.MOUSE_RELEASED, this::onDrawerEdgeReleased);
        pages.addEventFilter(Gestures.CANCELED, this::onDrawerEdgeCanceled);
        pages.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onPagePressed);
        pages.addEventHandler(MouseEvent.MOUSE_RELEASED, this::onPageReleased);
        // If the shell fills the scene, the size classes are set from the scene size before the pulse. If it is inside
        // a smaller frame, such as a sampler page, they are set in the layout pass, after the CSS pass of the pulse.
        // The shell is then styled at once. Otherwise the bars would be drawn with the styles of the old state for one
        // frame, e.g., when the tabs move from the rail to the tab bar.
        compactHeight.addListener((obs, old, value) -> {
            pseudoClassStateChanged(COMPACT, value);
            updateSidebarButtons();
            retile();
            applyChrome();
            styleInLayout();
        });
        heightProperty().addListener(obs -> updateHeightClass(getHeight()));
        appliedSafeArea.addListener((obs, old, insets) -> applyChrome());
        // shows the FAB or its action in a bar, depending on the platform of the stylesheet
        motion.addListener(obs -> {
            syncDrawerTiling();
            updateSidebarButtons();
            retile();
            applyChrome();
            showTabLabels(false);
        });
        alwaysShowTabLabels.addListener(obs -> showTabLabels(false));
        sidebarExpanded.addListener(obs -> updateSidebar());
        sidebarExpandable.addListener(obs -> {
            chrome.animateRail();
            updateSidebarButtons();
            applyChrome();
        });
        tabBarMinimizesOnScroll.addListener(obs -> applyChrome());
        drawerTileable.addListener(obs -> {
            if (syncDrawerTiling()) {
                applyChrome();
            }
        });
        orientationLock.addListener(systemChanged);
        keepScreenOn.addListener(systemChanged);
        heightProperty().addListener(obs -> applyKeyboard());
        parentProperty().addListener(obs -> updateKeyboardRoot());
        widthProperty().addListener(obs -> {
            updateWidthClass(getWidth());
            if (padOnResize) {
                applyKeyboard();
            }
        });
        widthClass.addListener((obs, old, value) -> {
            pseudoClassStateChanged(MEDIUM, value == WidthClass.MEDIUM);
            pseudoClassStateChanged(EXPANDED, value == WidthClass.EXPANDED);
            syncDrawerTiling();
            retile();
            applyChrome();
            styleInLayout();
        });

        // Escape goes back. The system back of Android comes through the back handler of MobilePlatform. The filter is
        // on the scene because without a focus owner the key event targets the scene and never reaches the shell. A
        // popup gets Escape before the scene, so a filter on each popup turns it into one back.
        sceneProperty().addListener((obs, previous, scene) -> {
            updateKeyboardRoot();
            if (previous != null) {
                previous.widthProperty().removeListener(sceneResized);
                previous.heightProperty().removeListener(sceneResized);
                previous.removeEventFilter(KeyEvent.KEY_RELEASED, backKey);
                previous.focusOwnerProperty().removeListener(focus);
                previous.windowProperty().removeListener(windowChanged);
                removePopupFilter();
            }
            if (scene != null) {
                scene.addEventFilter(KeyEvent.KEY_RELEASED, backKey);
                scene.focusOwnerProperty().addListener(focus);
                scene.windowProperty().addListener(windowChanged);
                updateShowingPage();
                // the bars get the scene after the shell, and only then can the paddings of the theme be read
                Platform.runLater(this::applyChrome);
                scene.widthProperty().addListener(sceneResized);
                scene.heightProperty().addListener(sceneResized);
                updateSizeClasses();
                setShownPage(getCurrentPage());
            } else {
                // The shell was removed with its pages still on the stack, such as in a full-screen cover. The page
                // gets onHide first, as on back.
                updateShowingPage();
                List.copyOf(arrived).forEach(this::callRemovedOnce);
            }
        });
    }

    /**
     * Creates a shell with a single stack of pages and no tabs. Similar to UINavigationController(rootViewController:)
     * in UIKit.
     */
    public Shell(Page root) {
        this();
        addTab("", null, root);
        stackOnly = true;
    }

    // ignores the height of 0 before the first layout
    private void updateHeightClass(double height) {
        compactHeight.set(height > 0 && height < COMPACT_HEIGHT);
        boolean low = height > 0 && height < RAIL_HEIGHT;
        if (low != railHeightCompact) {
            railHeightCompact = low;
            syncDrawerTiling();
            applyChrome();
            styleInLayout();
        }
    }

    // below Compose's medium height class, where Material has no rail
    boolean isRailHeightCompact() {
        return railHeightCompact;
    }

    private void updateWidthClass(double width) {
        var next = width >= EXPANDED_WIDTH ? WidthClass.EXPANDED : width >= MEDIUM_WIDTH ? WidthClass.MEDIUM : WidthClass.COMPACT;
        // the user's choice stays when the width grows past SIDEBAR_WIDTH, as UIKit keeps it through a rotation
        boolean crossed = (width >= SIDEBAR_WIDTH) != (classWidth >= SIDEBAR_WIDTH);
        boolean topCrossed = (width >= TOP_TAB_BAR_WIDTH) != (classWidth >= TOP_TAB_BAR_WIDTH);
        double splitWidth = getSplitWidth();
        boolean splitCrossed = (width >= splitWidth) != (classWidth >= splitWidth);
        // When the width shrinks below SIDEBAR_WIDTH, a shown sidebar hides to the tab bar at the top, as iPadOS does
        // in portrait. The same holds for the first styled width with a tab bar at the top, so a sidebar that the app
        // opened starts hidden there.
        boolean styled = motion.getStyleOrigin() != null && width > 0;
        boolean first = !widthFollowed && width >= TOP_TAB_BAR_WIDTH;
        boolean hides = styled && !isMaterial() && width < SIDEBAR_WIDTH && (classWidth >= SIDEBAR_WIDTH || first);
        widthFollowed |= styled;
        classWidth = width;
        widthClass.set(next);
        // the split view of the iPad also tiles or untiles within a width class
        if (splitCrossed) {
            retile();
        }
        if (hides) {
            setSidebarExpanded(false);
        }
        if (crossed) {
            updateSidebarButtons();
        }
        // the sidebar of the iPad and the tab bar at the top also change within a width class
        if (syncDrawerTiling() || crossed || topCrossed) {
            applyChrome();
            styleInLayout();
        }
    }

    // Sets the size classes from the size that the shell gets in the next layout. This only works while each parent
    // between the scene and the shell gives all of the inner space to the child. A rotation sets the width and the
    // height of the scene one after the other, so each class follows its value separately.
    private void updateSizeClasses() {
        var scene = getScene();
        if (scene == null || scene.getWidth() <= 0 || scene.getHeight() <= 0) {
            return;
        }
        double width = scene.getWidth();
        double height = scene.getHeight();
        for (Node node = this; node != scene.getRoot(); node = node.getParent()) {
            if (!(node.getParent() instanceof Region parent) || !MobileRoot.fills(parent, node)) {
                return;
            }
            width -= parent.snappedLeftInset() + parent.snappedRightInset();
            height -= parent.snappedTopInset() + parent.snappedBottomInset();
        }
        beforePulse = true;
        try {
            updateWidthClass(width);
            updateHeightClass(height);
        } finally {
            beforePulse = false;
        }
    }

    // In the layout pass the new styles have to be applied at once. Before the pulse the regular CSS pass does it.
    private void styleInLayout() {
        if (!beforePulse) {
            applyCss();
        }
    }

    // Watches the windows of the app only while the scene is in a window. Otherwise the static list would keep a scene
    // that the stage released.
    private void addPopupFilter() {
        if (watchingPopups) {
            return;
        }
        watchingPopups = true;
        Window.getWindows().addListener(popups);
    }

    private void removePopupFilter() {
        if (!watchingPopups) {
            return;
        }
        watchingPopups = false;
        Window.getWindows().removeListener(popups);
        Window.getWindows().forEach(window -> window.removeEventFilter(KeyEvent.ANY, popupKey));
    }

    private void onWindowsChanged(ListChangeListener.Change<? extends Window> change) {
        while (change.next()) {
            for (Window window : change.getRemoved()) {
                window.removeEventFilter(KeyEvent.ANY, popupKey);
            }
            for (Window window : change.getAddedSubList()) {
                if (isOwnPopup(window)) {
                    window.addEventFilter(KeyEvent.ANY, popupKey);
                }
            }
        }
    }

    // Escape in a popup goes back, which hides the topmost popup. The event is consumed, so a second shell in the same
    // window, such as one shown full screen, does not go back again.
    private void onPopupKey(KeyEvent event) {
        if (event.getCode() != KeyCode.ESCAPE || event.isConsumed()) {
            return;
        }
        if (event.getEventType() == KeyEvent.KEY_RELEASED) {
            back();
        }
        event.consume();
    }

    // updates the MobileRoot above the shell, which reports how far the keyboard covers the pages
    private void updateKeyboardRoot() {
        var found = MobileRoot.of(this);
        if (found == keyboardRoot) {
            return;
        }
        if (keyboardRoot != null) {
            keyboardRoot.keyboardOverlapProperty().removeListener(keyboardChanged);
        }
        keyboardRoot = found;
        if (found != null) {
            found.keyboardOverlapProperty().addListener(keyboardChanged);
        }
        applyKeyboard();
    }

    // moves the page if the newly focused field is under the open keyboard
    private void onFocusOwner() {
        if (getKeyboardOverlap() > 0) {
            pan(KeyboardPadding.revealFocusOwner(this), true);
        }
    }

    private void onKeyReleased(KeyEvent event) {
        if (event.isConsumed()) {
            // e.g. the Escape that closed an overlay of the root in a filter before this one
            return;
        }
        if (event.getCode() == KeyCode.ESCAPE) {
            back();
            event.consume();
        }
    }

    // The press decides, because a tap on a control can change the target of the release before the release gets here.
    // One example is the send button of a chat that swaps the icon.
    private void onPagePressed(MouseEvent event) {
        var focused = getScene() == null ? null : getScene().getFocusOwner();
        fieldPress = isPageField(focused) && !isOnControl(event.getTarget()) ? new Point2D(event.getSceneX(), event.getSceneY()) : null;
    }

    private boolean isOnControl(EventTarget target) {
        for (Node node = target instanceof Node at ? at : null; node != null && node != pages; node = node.getParent()) {
            // a row with a tap, e.g., one that shows an alert over the field
            if (node.isFocusTraversable() || node.getProperties().containsKey(Gestures.class)) {
                return true;
            }
        }
        return false;
    }

    // A tap beside the controls takes the focus from the field, which hides the keyboard. If the page has a scroller,
    // the scroller does the same (FingerScroller.keepTextFocus). This was decided for this library, UIKit and Compose
    // leave it to the app.
    private void onPageReleased(MouseEvent event) {
        var press = fieldPress;
        fieldPress = null;
        var focused = getScene() == null ? null : getScene().getFocusOwner();
        if (press == null || event.getButton() != MouseButton.PRIMARY || !isPageField(focused)
                || press.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            return;
        }
        requestFocus();
    }

    /**
     * Adds a tab for an existing root page. The first tab is selected immediately.
     * <p>
     * The text comes before the icon, as in UITabBarItem and in the constructor Tab(text, content) of JavaFX. In
     * Action, IconButton, and the actions of a sheet the icon comes first.
     */
    public Tab addTab(String text, Icon icon, Page root) {
        return addTab(text, icon, tab -> root);
    }

    /**
     * Adds a tab and creates the root page when the tab is selected for the first time. The page can therefore use the
     * Tab objects of this tab and of tabs that are added later. The first tab is selected immediately, so this call
     * also creates the page. The tab bar only shows if there are at least two tabs. The text comes before the icon, as
     * in {@link #addTab(String, Icon, Page)}.
     * <p>
     * Similar to the content of a tab in a SwiftUI TabView, and to a destination of a NavHost in Compose.
     */
    public Tab addTab(String text, Icon icon, Function<Tab, Page> root) {
        if (stackOnly) {
            throw new IllegalStateException("a shell of one page stack takes no tabs");
        }
        var tab = new Tab(text, icon, root);
        // tapping the tab that is already showing goes back to its root, as on both platforms
        Gestures.install(tab.button).onTap(() -> {
            if (tabBarScrollBehavior.expand()) {
                return;
            }
            if (tab == current) {
                popToRoot();
            } else {
                select(tab);
            }
            // a row of the sidebar over the pages closes it
            if (isSidebarOverlay()) {
                setSidebarExpanded(false);
            }
        });
        tabs.add(tab);
        chrome.addTab(tab);
        if (current == null) {
            select(tab);
        } else {
            updateSidebarButtons();
            applyChrome();
        }
        return tab;
    }

    /**
     * Opens the page on top of the current page. If a {@link ListDetailPage} shows a detail next to the list, the page
     * opens on top of the detail in the same pane. Does nothing if the page is already on top.
     */
    public void push(Page page) {
        var tiled = findTiledDetailOnTop();
        // on the stack once, e.g. a deep link to the page that shows
        if (current.stack.peek() == page || tiled != null && tiled.getTopPanePage() == page) {
            return;
        }
        if (tiled != null) {
            setBackButton(page);
            page.setShell(this);
            changePane(tiled, () -> tiled.pushInPane(page));
            return;
        }
        closeOverlays();
        setBackButton(page);
        page.setShell(this);
        current.stack.push(page);
        show(page, Move.FORWARD);
    }

    /**
     * Replaces the top page with a sibling, such as the next entry of the list it came from. The sibling slides in from
     * the given side.
     * <p>
     * If the top page is the pushed detail of a {@link ListDetailPage}, the sibling becomes the new detail. If the
     * detail is next to the list, the top page of the detail pane is replaced without motion.
     *
     * @param direction NEXT when it comes from the right. Null throws a NullPointerException.
     */
    public void replace(Page page, SlideDirection direction) {
        Objects.requireNonNull(direction, "direction");
        var tiled = findTiledDetailOnTop();
        if (tiled != null && tiled.getTopPanePage() == page) {
            return;
        }
        if (tiled != null && tiled.getPaneStack().isEmpty()) {
            showDetail(tiled, page, direction);
            return;
        }
        if (tiled != null) {
            setBackButton(page);
            changePane(tiled, () -> {
                tiled.replaceInPane(page);
                page.setShell(this);
            });
            return;
        }
        closeOverlays();
        setBackButton(page);
        var replaced = current.stack.pop();
        replaced.setShell(null);
        if (current.stack.peek() instanceof ListDetailPage split && split.getDetail() == replaced) {
            split.setDetail(page);
        }
        page.setShell(this);
        current.stack.push(page);
        show(page, direction == SlideDirection.NEXT ? Move.NEXT : Move.PREVIOUS);
    }

    /**
     * Goes back by one step, like the back action on Android. The first of these steps that applies is used:
     * <ul>
     * <li>Close the topmost popup window of JavaFX, or cancel the window of a Dialog or an Alert</li>
     * <li>Close the overlay that was shown last, see {@link MobileRoot#back}. This can be a tooltip, a menu, a
     * {@link Popover}, a cancelable {@link SceneDialog}, the drawer, a {@link SideSheet}, or a sheet.</li>
     * <li>Go back inside the full-screen content, or close it</li>
     * <li>Collapse a rail or sidebar that is expanded over the pages</li>
     * <li>Close a contextual top app bar</li>
     * <li>Let the page handle it in {@link Page#onBack()}</li>
     * <li>Remove the top page</li>
     * <li>Select the first tab</li>
     * </ul>
     * <p>
     * A {@link Snackbar} stays open, as on Android. {@link #pop()} leaves the page without asking it.
     *
     * @return false if there was nothing left to go back to
     */
    public boolean back() {
        if (hidePopup()) {
            return true;
        }
        var root = MobileRoot.of(this);
        if (root != null && root.back()) {
            return true;
        }
        return backInShell();
    }

    // Goes back without the overlays of the root. The root calls this for the shell of a full-screen cover.
    boolean backInShell() {
        if (hidePopup()) {
            return true;
        }
        if (chrome.isRailModal() && isSidebarExpanded() && isSidebarExpandable()) {
            setSidebarExpanded(false);
            return true;
        }
        // before the first tab, such as one added by the app once it loaded
        if (current == null) {
            return false;
        }
        if (getCurrentPage().getTopAppBar().closeContextual()) {
            return true;
        }
        if (getCurrentPage().onBack()) {
            return true;
        }
        if (current.stack.size() > 1) {
            removeTop();
            show(current.stack.peek(), Move.BACK);
            return true;
        }
        if (current != tabs.get(0)) {
            select(tabs.get(0));
            return true;
        }
        return false;
    }

    /**
     * Goes back to the root page of the current tab, like a second tap on the tab. This is useful after selecting the
     * tab for a file that was opened from another app, for example.
     */
    public void popToRoot() {
        closeOverlays();
        var move = current.stack.size() > 1 ? Move.BACK : Move.NONE;
        while (current.stack.size() > 1) {
            removeTop();
        }
        if (current.stack.peek() instanceof ListDetailPage split && !split.getPaneStack().isEmpty()) {
            changePane(split, split::popPaneToDetail);
        }
        show(current.stack.peek(), move);
    }

    /**
     * Leaves the current page without asking {@link Page#onBack()}. This is useful for the discard button of a "Discard
     * changes?" dialog, for example.
     * <p>
     * If a detail shows next to its list, each call removes the top page of the detail pane, where {@link #push} adds
     * pages. The detail itself is removed last.
     * <p>
     * Similar to popViewController of UINavigationController and to popBackStack of NavController.
     *
     * @return false if the current tab only has the root page
     */
    public boolean pop() {
        closeOverlays();
        if (current == null) {
            return false;
        }
        var tiled = findTiledDetailOnTop();
        if (tiled != null) {
            if (tiled.getPaneStack().isEmpty()) {
                tiled.clearDetail();
            } else {
                popInPane(tiled);
            }
            return true;
        }
        if (current.stack.size() <= 1) {
            return false;
        }
        removeTop();
        show(current.stack.peek(), Move.BACK);
        return true;
    }

    /**
     * Scrolls the current page to the top, like a tap on the status bar on iOS. Does nothing while a sheet is open or
     * while two panes are next to each other, because UIKit does not scroll either if there is more than one scroll
     * view.
     */
    public void scrollToTop() {
        var page = getCurrentPage();
        if (page == null || isSheetShowing() || getPanes(page).size() > 1) {
            return;
        }
        var scroller = findScroller(getPanes(page).getFirst().getScroller());
        var scrolls = scroller instanceof ListView<?> ? scroller.lookup(".virtual-flow") : scroller;
        if (scrolls != null && scrolls.getProperties().get(Scrolling.class) instanceof FingerScroller scrolling) {
            scrolling.scrollToTop();
        }
    }

    // A pushed detail that leaves the stack is also cleared in its list-detail page. A detail beside its list leaves
    // the shell together with the list-detail page.
    private void removeTop() {
        var page = current.stack.pop();
        page.setShell(null);
        if (page instanceof ListDetailPage split && split.getDetail() != null) {
            split.getDetail().setShell(null);
            split.getPaneStack().forEach(pane -> pane.setShell(null));
        }
        if (current.stack.peek() instanceof ListDetailPage split && split.getDetail() == page) {
            split.setDetail(null);
        }
    }

    /**
     * Shows the content in a modal sheet. The sheet goes on top of any sheets that are already open.
     */
    public void showSheet(Region content) {
        showSheet(content, null);
    }

    /**
     * Shows the content in a modal sheet. The sheet goes on top of any sheets that are already open, which stay as they
     * are.
     * <p>
     * If the shell has neither a scene nor a {@link MobileRoot}, nothing is shown and onClose runs immediately. A shell
     * in a scene without a MobileRoot throws an IllegalStateException.
     *
     * @param onClose runs when the sheet starts to close, null for none
     */
    public void showSheet(Region content, Runnable onClose) {
        addSheet(content, onClose);
    }

    // returns null if no sheet was shown
    private ModalSheet addSheet(Region content, Runnable onClose) {
        var sheet = ModalSheet.show(this, content, () -> {
            sheets.removeIf(shown -> !shown.isShowing());
            sheetShowing.set(!sheets.isEmpty());
            if (onClose != null) {
                onClose.run();
            }
        });
        if (sheet != null) {
            sheets.add(sheet);
            sheetShowing.set(true);
        }
        return sheet;
    }

    /**
     * Closes all open sheets of the shell. Similar to calling dismiss on the presenting view controller in UIKit.
     */
    public void hideSheets() {
        for (var sheet : List.copyOf(sheets).reversed()) {
            sheet.hide();
        }
    }

    /**
     * Whether a sheet of the shell is open. The value turns false as soon as the last sheet starts to close, even if
     * the animation is still running.
     */
    public final ReadOnlyBooleanProperty sheetShowingProperty() {
        return sheetShowing.getReadOnlyProperty();
    }

    public final boolean isSheetShowing() {
        return sheetShowing.get();
    }

    /**
     * Sets a modal drawer for destinations beyond the tabs. It opens with a menu button in the top bar of the first
     * page of each tab. On iOS, and on Android with {@link MobileTheme.AndroidMotion#VIEWS}, a swipe from the start
     * edge of such a page opens the drawer as well.
     * <p>
     * On a wide screen the items of the drawer show next to the pages and replace the tabs, so they should include the
     * destinations of the tabs. See {@link #drawerTileableProperty()} for the widths. Null removes the drawer.
     */
    public void setDrawer(NavigationDrawer drawer) {
        boolean wasTiled = isDrawerTiled();
        if (this.drawer != null) {
            this.drawer.showingProperty().removeListener(drawerChanged);
            this.drawer.selectedItemProperty().removeListener(drawerSelected);
            this.drawer.getItems().removeListener(drawerItemsChanged);
            if (wasTiled) {
                untileDrawer();
            }
            if (this.drawer != drawer) {
                if (drawerSwiping) {
                    this.drawer.hide();
                }
                drawerStart = null;
                drawerSwiping = false;
            }
        }
        this.drawer = drawer;
        if (drawer != null) {
            drawer.showingProperty().addListener(drawerChanged);
            drawer.selectedItemProperty().addListener(drawerSelected);
            drawer.getItems().addListener(drawerItemsChanged);
        }
        drawerShowing.set(drawer != null && drawer.isShowing());
        syncDrawerTiling();
        updateMenuButtons();
        if (wasTiled || isDrawerTiled()) {
            applyChrome();
        }
    }

    public NavigationDrawer getDrawer() {
        return drawer;
    }

    /**
     * Opens the drawer and closes any open sheets of the shell. Does nothing while the drawer shows next to the pages.
     */
    public void showDrawer() {
        if (drawer != null && !isDrawerTiled()) {
            hideSheets();
            drawer.show(this);
        }
    }

    /**
     * Closes the drawer. Does nothing while the drawer shows next to the pages.
     */
    public void hideDrawer() {
        if (drawer != null && !isDrawerTiled()) {
            drawer.hide();
        }
    }

    /**
     * Whether the items of the drawer show next to the pages in place of the tabs if there is enough room. The default
     * is true, and false keeps the drawer modal. The place depends on the platform:
     * <ul>
     * <li>Android: on the navigation rail from the medium width on, if the height is at least 480 dp. The content of
     * the drawer is above the items while the rail is expanded, and hidden while it is collapsed.</li>
     * <li>iOS: in a sidebar like the one of the iPad from 1061 pt on</li>
     * </ul>
     * <p>
     * Similar to Compose, where the expanded WideNavigationRail replaces the navigation drawer.
     */
    public final BooleanProperty drawerTileableProperty() {
        return drawerTileable;
    }

    public final boolean isDrawerTileable() {
        return drawerTileable.get();
    }

    public final void setDrawerTileable(boolean value) {
        drawerTileable.set(value);
    }

    /**
     * Whether the items of the drawer currently show next to the pages, either on the rail or in a sidebar like the one
     * of the iPad. The drawer can't be opened or closed while this is true.
     */
    public final ReadOnlyBooleanProperty drawerTiledProperty() {
        return drawerTiled.getReadOnlyProperty();
    }

    public final boolean isDrawerTiled() {
        return drawerTiled.get();
    }

    // On Material's rail wherever the rail shows, beside the pages where the iPad shows its sidebar, otherwise modal.
    // True when that changed.
    private boolean syncDrawerTiling() {
        boolean material = isMaterial();
        boolean tiled = drawer != null && drawerTileable.get()
                && (material ? widthClass.get() != WidthClass.COMPACT && !railHeightCompact : classWidth >= SIDEBAR_WIDTH);
        if (tiled == isDrawerTiled() && (!tiled || material == drawerOnRail)) {
            return false;
        }
        if (isDrawerTiled()) {
            untileDrawer();
        }
        if (tiled) {
            tileDrawer();
        }
        updateMenuButtons();
        return true;
    }

    // a modal drawer that shows or is being swiped open leaves at once, without motion
    private void tileDrawer() {
        drawerStart = null;
        drawerSwiping = false;
        drawer.setTiled(true);
        drawerOnRail = isMaterial();
        if (drawerOnRail) {
            updateRailItems();
            drawer.setContentHost(chrome.getRailContent());
        } else {
            chrome.setTiledDrawer(drawer);
        }
        drawerTiled.set(true);
    }

    private void untileDrawer() {
        chrome.setTiledDrawer(null);
        if (drawerOnRail) {
            drawerOnRail = false;
            drawer.setContentHost(null);
            clearDrawerTabs();
            chrome.setRailItems(null);
        }
        drawer.setTiled(false);
        drawerTiled.set(false);
    }

    // creates a rail item for each item of the drawer, and a tap activates the item of the drawer
    private void updateRailItems() {
        clearDrawerTabs();
        for (var item : drawer.getItems()) {
            var tab = new Tab(item.getText(), item.getIcon(), null);
            tab.button.setId("drawer-" + item.getText().toLowerCase());
            tab.badgeProperty().bind(item.badgeProperty());
            Gestures.install(tab.button).onTap(() -> drawer.activate(item));
            drawerTabs.put(item, tab);
        }
        updateDrawerTabSelection();
        chrome.setRailItems(List.copyOf(drawerTabs.values()));
    }

    private void clearDrawerTabs() {
        for (var tab : drawerTabs.values()) {
            tab.badgeProperty().unbind();
        }
        drawerTabs.clear();
    }

    private void updateDrawerTabSelection() {
        var selected = drawer.getSelectedItem();
        drawerTabs.forEach((item, tab) -> {
            tab.button.pseudoClassStateChanged(SELECTED, item == selected);
            tab.button.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        });
    }

    // sets the menu button in the top bar of the first page of each tab while the drawer is modal
    private void updateMenuButtons() {
        for (Tab tab : tabs) {
            if (!tab.stack.isEmpty()) {
                tab.stack.getLast().getTopAppBar().setNavigationIcon(drawer == null || isDrawerTiled() ? null : createMenuButton());
            }
        }
        updateSidebarButtons();
    }

    // Adds the show button of UISplitViewController to the top bar of the first page of each tab while the tab sidebar
    // of the iPad is hidden. This is only needed at a compact height, since otherwise the tab bar at the top has a
    // button (Chrome). A top bar with other navigation, such as the menu button of the drawer, does not get one.
    private void updateSidebarButtons() {
        boolean shown = canShowSidebarBeside() && !isSidebarExpanded() && !isDrawerTiled() && !isTabBarOnTop();
        for (Tab tab : tabs) {
            if (tab.stack.isEmpty()) {
                continue;
            }
            var bar = tab.stack.getLast().getTopAppBar();
            var navigation = bar.getNavigationIcon();
            if (shown && navigation == null) {
                var button = new IconButton(Icons.SHOW_SIDEBAR, () -> setSidebarExpanded(true));
                button.getStyleClass().add(SIDEBAR_BUTTON);
                bar.setNavigationIcon(button);
            } else if (!shown && navigation != null && navigation.getStyleClass().contains(SIDEBAR_BUTTON)) {
                bar.setNavigationIcon(null);
            }
        }
    }

    // Whether the tabs can show as the tab sidebar of the iPad. While the sidebar is hidden, the tab bar shows instead.
    boolean canShowSidebarBeside() {
        return !isMaterial() && isSidebarExpandable() && tabs.size() > 1 && classWidth >= SIDEBAR_WIDTH;
    }

    // whether the iPad tab sidebar shows in place of the tab bar, if no drawer is beside the pages (Chrome.apply)
    boolean isSidebarShown() {
        return canShowSidebarBeside() && isSidebarExpanded();
    }

    // Below the width for the sidebar, the tab bar at the top has the show button, and the sidebar shows over the
    // pages. This is the same as on iPadOS in portrait.
    boolean canShowSidebarAbove() {
        return !isMaterial() && isSidebarExpandable() && classWidth < SIDEBAR_WIDTH && isTabBarOnTop();
    }

    // whether the tab sidebar of the iPad shows over the pages with a scrim, while the tab bar is hidden (Chrome.apply)
    boolean isSidebarOverlay() {
        return canShowSidebarAbove() && isSidebarExpanded();
    }

    // The floating tab bar of UITabBarController in iPadOS 18. It is at the top at a regular width while the tab
    // sidebar is hidden. At a compact height, such as on a phone in landscape, the bar stays at the bottom.
    boolean isTabBarOnTop() {
        return !isMaterial() && tabs.size() > 1 && !isDrawerTiled() && !isSidebarShown() && !compactHeight.get()
                && classWidth >= TOP_TAB_BAR_WIDTH;
    }

    // whether the page is the first page of a tab
    boolean isFirstPage(Page page) {
        return tabs.stream().anyMatch(tab -> !tab.stack.isEmpty() && tab.stack.getLast() == page);
    }

    // Whether there is a place for the show button while the sidebar is hidden. The tab bar at the top always has one.
    // At a compact height the button is on the first page of the current tab, but it does not replace the menu button
    // of a modal drawer or a node set by the app.
    boolean hasSidebarButtonPlace() {
        if (!compactHeight.get()) {
            return true;
        }
        if (current == null || current.stack.isEmpty()) {
            return false;
        }
        var navigation = current.stack.getLast().getTopAppBar().getNavigationIcon();
        return navigation == null || navigation.getStyleClass().contains(SIDEBAR_BUTTON);
    }

    // updates the expansion of the rail on Material, and the tab sidebar of the iPad and the show buttons on iOS
    private void updateSidebar() {
        chrome.animateRail();
        if (!isMaterial()) {
            updateSidebarButtons();
            applyChrome();
        }
    }

    /**
     * Whether the modal drawer is open, see {@link SideSheet#showingProperty()}. The value is also false without a
     * drawer and while the drawer shows next to the pages.
     */
    public final ReadOnlyBooleanProperty drawerShowingProperty() {
        return drawerShowing.getReadOnlyProperty();
    }

    public final boolean isDrawerShowing() {
        return drawerShowing.get();
    }

    /**
     * Whether the current page shows the bars around it, see {@link Page#chromeVisibleProperty()}. The value is true
     * without a page.
     */
    public final ReadOnlyBooleanProperty chromeVisibleProperty() {
        return chromeVisible.getReadOnlyProperty();
    }

    public final boolean isChromeVisible() {
        return chromeVisible.get();
    }

    /**
     * [scene px] The insets that are covered by the system bars, a display cutout, and the home indicator. The default
     * is null, which uses the insets of the system ({@link SystemServices#setSystemSafeArea}).
     * <p>
     * Empty insets keep the paddings of the stylesheet. In the iOS theme these match an iPhone 14 Pro.
     */
    public final ObjectProperty<Insets> safeAreaProperty() {
        return safeArea;
    }

    public final Insets getSafeArea() {
        return safeArea.get();
    }

    public final void setSafeArea(Insets value) {
        safeArea.set(value);
    }

    /**
     * Whether every tab shows its label. If false, only the selected tab shows a label, and the icons of the other tabs
     * are centered. The default is true.
     * <p>
     * This only affects the navigation bar and the rail on Android, because the tab bar on iOS always shows the labels.
     * Similar to alwaysShowLabel of NavigationBarItem in Compose.
     */
    public final BooleanProperty alwaysShowTabLabelsProperty() {
        return alwaysShowTabLabels;
    }

    public final boolean isAlwaysShowTabLabels() {
        return alwaysShowTabLabels.get();
    }

    public final void setAlwaysShowTabLabels(boolean value) {
        alwaysShowTabLabels.set(value);
    }

    /**
     * Whether the sidebar is expanded. The default is false.
     * <ul>
     * <li>Android: the navigation rail expands, like WideNavigationRail in Compose</li>
     * <li>iOS: the tabs move to a sidebar, like .tabSidebar of UITabBarController. The sidebar is next to the pages
     * from 1061 pt on. On narrower screens that have the tab bar at the top, it is over the pages.</li>
     * </ul>
     * <p>
     * The shell changes the value as well, e.g., for the buttons of the sidebar, a tap on the scrim, the back action,
     * or a tap on a row while the sidebar is over the pages. On iOS the value also turns false when the width drops
     * below 1061 pt, and when the first width is below 1061 pt but wide enough for the tab bar at the top.
     */
    public final BooleanProperty sidebarExpandedProperty() {
        return sidebarExpanded;
    }

    public final boolean isSidebarExpanded() {
        return sidebarExpanded.get();
    }

    public final void setSidebarExpanded(boolean value) {
        sidebarExpanded.set(value);
    }

    /**
     * Whether the sidebar can be expanded. The default is true. If false, the rail on Android has a fixed width as in
     * Compose, and the tabs on iOS stay in the tab bar, like the mode .tabBar of UITabBarController.
     */
    public final BooleanProperty sidebarExpandableProperty() {
        return sidebarExpandable;
    }

    public final boolean isSidebarExpandable() {
        return sidebarExpandable.get();
    }

    public final void setSidebarExpandable(boolean value) {
        sidebarExpandable.set(value);
    }

    /**
     * Whether the tab bar makes room for the page when the page scrolls down. The default is false.
     * <ul>
     * <li>iOS: the tab bar shrinks to the icon of the selected tab at the leading edge. Scrolling up, reaching the top
     * of the page, or a tap on the icon brings the whole bar back. The tab bar of an iPhone in landscape and the tab
     * bar at the top of an iPad stay.</li>
     * <li>Android: the navigation bar floats over the end of the page and hides with the finger, like
     * {@link BottomAppBar.ScrollBehavior#EXIT_ALWAYS}</li>
     * </ul>
     * <p>
     * This only works for pages that scroll with a ScrollPane, also inside a PullToRefresh. The ScrollPane needs the
     * skin of the theme.
     * <p>
     * Similar to tabBarMinimizeBehavior = .onScrollDown of UITabBarController. The NavigationBar in Compose has no
     * scroll behavior, so on Android this is the behavior of the bottom app bar (HideBottomViewOnScrollBehavior in
     * Views).
     */
    public final BooleanProperty tabBarMinimizesOnScrollProperty() {
        return tabBarMinimizesOnScroll;
    }

    public final boolean isTabBarMinimizesOnScroll() {
        return tabBarMinimizesOnScroll.get();
    }

    public final void setTabBarMinimizesOnScroll(boolean value) {
        tabBarMinimizesOnScroll.set(value);
    }

    /**
     * The allowed orientations for pages that don't set any, see {@link Page#orientationLockProperty()}. The default is
     * ANY. Full-screen content with a separate shell uses the lock of that shell. Similar to the supported orientations
     * of an app in the Info.plist or in the Android manifest.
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

    /**
     * Whether the screen stays on while any page of the shell is showing, e.g., during a recording. The default is
     * false. {@link Page#keepScreenOnProperty()} does the same for a single page.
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

    List<Tab> getTabs() {
        return tabs;
    }

    // the insets set by the app, otherwise those of the system, or null if there are none
    Insets getAppliedSafeArea() {
        return appliedSafeArea.get();
    }

    /**
     * Returns the nearest shell above the node, or the node itself if it is a shell. Null if there is none. For
     * example, a row in a page can use this to push another page.
     */
    public static Shell of(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof Shell shell) {
                return shell;
            }
        }
        return null;
    }

    /**
     * Returns the safe area of the shell above the node. Without a shell, or if the shell does not set one, this is the
     * safe area of the system. Empty insets also count as not set, unless the {@link MobileRoot} is inside a frame
     * instead of being the root of the scene. For a node inside a page sheet ({@link MobileRoot#showSheet}) it is
     * always the safe area of the system. Null if there is none.
     */
    public static Insets findSafeArea(Node node) {
        var shell = of(node);
        // The shell of a page sheet only has the part of the safe area that the sheet reaches, but the overlays cover
        // the whole window.
        var own = shell != null && !PageSheet.isInSheet(shell) ? shell.safeAreaProperty().get() : null;
        var root = MobileRoot.of(node);
        boolean window = root == null || root.getParent() == null;
        return own == null || own.equals(Insets.EMPTY) && window ? MobileTheme.getSystemSafeArea() : own;
    }

    // goes through the shell above the node if there is one, so hideSheets and sheetShowing include the sheet
    static ModalSheet showSheet(Node from, Region content, Runnable onClose) {
        var shell = of(from);
        if (shell == null) {
            return ModalSheet.show(from, content, onClose);
        }
        var sheet = shell.addSheet(content, onClose);
        if (sheet != null) {
            // the shell shows the sheet, but the color scheme and the accent come from the node
            MobileRoot.inheritStyle(sheet, from);
        }
        return sheet;
    }

    /**
     * [scene px] How far the keyboard covers the shell, computed on each call. It includes the area of the home
     * indicator or navigation bar.
     * <p>
     * This is not the height of the keyboard. For example, the floating keyboard of an iPad has an overlap of 0.
     */
    public double getKeyboardOverlap() {
        double overlap = keyboardRoot == null ? 0 : keyboardRoot.getHostKeyboardOverlap();
        var scene = getScene();
        if (overlap <= 0 || scene == null) {
            return overlap;
        }
        // The keyboard covers the scene below the shell first, such as the safe area the app pads its root by. A
        // full-screen cover that is still moving up does not count, so this uses the final position of the shell.
        double below = scene.getHeight() - Nodes.getSceneBounds(this).getMaxY() + FullScreenCover.getOffset(this);
        return Math.max(0, overlap - below);
    }

    /**
     * Whether the height is compact, like on a phone in landscape. The bars are slimmer then.
     */
    public final ReadOnlyBooleanProperty compactHeightProperty() {
        return compactHeight.getReadOnlyProperty();
    }

    public final boolean isCompactHeight() {
        return compactHeight.get();
    }

    /**
     * The class for the width of the shell: COMPACT for phones, MEDIUM for small tablets in portrait, and EXPANDED for
     * tablets in landscape and large tablets in portrait. Stylesheets can use the pseudo-classes :medium and :expanded.
     */
    public final ReadOnlyObjectProperty<WidthClass> widthClassProperty() {
        return widthClass.getReadOnlyProperty();
    }

    public final WidthClass getWidthClass() {
        return widthClass.get();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // Whether pages and sheets move as in Material (-mobile-motion). The edge swipe and the back key depend on the
    // operating system instead.
    boolean isMaterial() {
        return motion.get().isAndroid();
    }

    MobileTheme.AndroidMotion getScheme() {
        return scheme.get();
    }

    /**
     * Creates a back button for a top bar. It shows a chevron in the iOS theme and the arrow of Material in the Android
     * theme.
     */
    public IconButton createBackButton() {
        var button = new IconButton(Icons.BACK, this::back);
        // the theme hides the one of the other platform
        button.getChildren().add(Icons.ARROW_BACK.create());
        button.getStyleClass().add("back-button");
        return button;
    }

    // a page that was pushed before keeps its button
    private void setBackButton(Page page) {
        var navigation = page.getTopAppBar().getNavigationIcon();
        if (navigation == null || !navigation.getStyleClass().contains("back-button")) {
            page.getTopAppBar().setNavigationIcon(createBackButton());
        }
    }

    // a detail beside the list has no back button, because going back works through the page of the list
    static void clearBackButton(Page page) {
        var navigation = page.getTopAppBar().getNavigationIcon();
        if (navigation != null && navigation.getStyleClass().contains("back-button")) {
            page.getTopAppBar().setNavigationIcon(null);
        }
    }

    private IconButton createMenuButton() {
        return new IconButton(Icons.MENU, this::showDrawer);
    }

    public final Page getCurrentPage() {
        return currentPage.get();
    }

    /**
     * The page that is showing, which is the top page of the selected tab. Null before the first tab is added. The
     * value changes when a transition starts, not when it ends.
     */
    public final ReadOnlyObjectProperty<Page> currentPageProperty() {
        return currentPage.getReadOnlyProperty();
    }

    public final Tab getSelectedTab() {
        return selectedTab.get();
    }

    /**
     * The tab that is showing. Null before the first tab is added. The value changes after
     * {@link #currentPageProperty()}.
     */
    public final ReadOnlyObjectProperty<Tab> selectedTabProperty() {
        return selectedTab.getReadOnlyProperty();
    }

    /**
     * Shows the tab with the pages that were open before. The first call creates the root page. A tab of another shell
     * throws an IllegalArgumentException.
     */
    public void select(Tab tab) {
        if (!tabs.contains(tab)) {
            throw new IllegalArgumentException("not a tab of this shell: " + (tab == null ? null : tab.text));
        }
        closeOverlays();
        tabBarScrollBehavior.expand();
        if (tab.stack.isEmpty()) {
            var root = Objects.requireNonNull(tab.root.apply(tab), () -> "no root page for tab " + tab.text);
            if (drawer != null && !isDrawerTiled()) {
                root.getTopAppBar().setNavigationIcon(createMenuButton());
            }
            root.setShell(this);
            tab.stack.push(root);
            updateSidebarButtons();
        }
        if (current != null) {
            current.button.pseudoClassStateChanged(SELECTED, false);
            current.button.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        }
        current = tab;
        tab.button.pseudoClassStateChanged(SELECTED, true);
        tab.button.notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED);
        showTabLabels(true);
        show(tab.stack.peek(), Move.FADE);
        selectedTab.set(tab);
    }

    // Applies the orientation lock and the keep-screen-on setting of the page. A shell that is not in a scene or is
    // covered does not change them.
    private void setShownPage(Page page) {
        if (page == null || getScene() == null) {
            return;
        }
        var root = MobileRoot.of(this);
        if (root == null || !FullScreenCover.isCovered(root, this)) {
            MobileTheme.setShownPage(page);
        }
    }

    private void show(Page page, Move move) {
        var previous = currentPage.get();
        if (previous == page) {
            return;
        }
        setShownPage(page);
        cancelEdgeSwipe();
        finishPageMotion();
        leave(previous);
        if (page instanceof ListDetailPage split) {
            split.setTiled(shouldTile(split));
            // a list-detail page at the top of the stack has no pushed detail above it
            if (!split.isTiled()) {
                split.setDetail(null);
            }
        }

        var view = getOrCreateView(page);
        var outgoing = shownView;
        shownView = view;
        double width = pages.getWidth();
        // UITabBarController swaps the content of a tab at once, at every motion level
        boolean atOnce = move == Move.NONE || move == Move.FADE && !isMaterial() || !Motion.isAnimated(this) || outgoing == null || width <= 0;
        if (move == Move.FORWARD && !atOnce && !isMaterial()) {
            chrome.requestTabBarFadeOut();
        }
        if (atOnce) {
            putOnTop(view);
            hideOtherPages(view);
        } else if (Motion.isCrossFade(this)) {
            // UIKit's cross-fade in place of a push or pop, also for Material's moves
            outgoing.setMouseTransparent(true);
            putOnTop(view);
            view.setOpacity(0);
            playPageMotion(view, new Timeline(new KeyFrame(Motion.PAGE_CROSS_FADE,
                    new KeyValue(view.opacityProperty(), 1, Interpolator.EASE_BOTH), new KeyValue(outgoing.opacityProperty(), 0, Interpolator.EASE_BOTH))));
        } else if (move == Move.FADE && isMaterial()) {
            // fade through, the old tab only shows for a moment and takes no taps
            outgoing.setMouseTransparent(true);
            putOnTop(view);
            view.setOpacity(0);
            view.setScaleX(FADE_THROUGH_SCALE);
            view.setScaleY(FADE_THROUGH_SCALE);
            // a scaled page draws its text and icons anew each frame, a cached one scales a texture, see SceneMenu.play
            view.setCacheHint(CacheHint.SCALE);
            view.setCache(true);
            playPageMotion(view, new Timeline(
                    new KeyFrame(Motion.FADE_THROUGH_OUT, new KeyValue(outgoing.opacityProperty(), 0, Motion.EXIT)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY, new KeyValue(view.opacityProperty(), 0)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY.add(Motion.FADE_THROUGH_IN), new KeyValue(view.opacityProperty(), 1, Motion.ENTER)),
                    new KeyFrame(Motion.AXIS, new KeyValue(view.scaleXProperty(), 1, Motion.EMPHASIZED),
                            new KeyValue(view.scaleYProperty(), 1, Motion.EMPHASIZED))));
        } else if (isMaterial()) {
            // shared axis X, both pages move a little and the new one fades in over the old one
            double side = move == Move.FORWARD || move == Move.NEXT ? AXIS_SLIDE : -AXIS_SLIDE;
            outgoing.setMouseTransparent(true);
            putOnTop(view);
            view.setTranslateX(side);
            view.setOpacity(0);
            playPageMotion(view, new Timeline(
                    new KeyFrame(Motion.AXIS_FADE_OUT, new KeyValue(outgoing.opacityProperty(), 0, Motion.EXIT)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY, new KeyValue(view.opacityProperty(), 0)),
                    new KeyFrame(Motion.AXIS_FADE_IN_DELAY.add(Motion.AXIS_FADE_IN), new KeyValue(view.opacityProperty(), 1, Motion.ENTER)),
                    new KeyFrame(Motion.AXIS, new KeyValue(view.translateXProperty(), 0, Motion.EMPHASIZED),
                            new KeyValue(outgoing.translateXProperty(), -side, Motion.EMPHASIZED))));
        } else {
            outgoing.setMouseTransparent(true);
            slide(move, view, outgoing, 0);
            // the page that moves on top covers the other one, which darkens under it
            if (move == Move.BACK) {
                putUnder(view);
                pages.getChildren().add(1, pageDim);
            } else if (move == Move.FORWARD) {
                pages.getChildren().add(pageDim);
                putOnTop(view);
            } else {
                putOnTop(view);
            }
            springPages(move, view, outgoing, Motion.PAGE, 0, 0, true);
        }
        // The view is styled now, so changes that the skins make in a second CSS pass are already in the first frame,
        // as in MobileRoot.setContent.
        // Not in a scene that left its window. That scene dropped its styles, and a window that takes the scene back
        // styles it again.
        if (getScene() == null || getScene() != windowlessScene || getScene().getWindow() != null) {
            view.applyCss();
        }
        arrive(page);
    }

    // a navigation closes the popover, side sheet, or sheet of the previous page
    private void closeOverlays() {
        var root = MobileRoot.of(this);
        if (root != null) {
            root.closeForNavigation();
        }
    }

    private void leave(Page previous) {
        // If the focus left with the page, it would go to the first control of the scene, such as the field of the next
        // page.
        if (getScene() != null && isInPages(getScene().getFocusOwner())) {
            requestFocus();
        }
        if (previous != null) {
            removePageListeners(previous);
            // only once, since a page already gets onHide when the scene leaves the window
            if (previous == showingPage) {
                showingPage = null;
                callHide(previous);
            }
            for (Page pane : getPanes(previous)) {
                Nodes.setShown(pane.getTopAppBar(), true);
            }
        }
    }

    private void arrive(Page page) {
        arrived.add(page);
        currentPage.set(page);
        applyChrome();
        addPageListeners(page);
        // without a window, onShow has to wait until a window takes the scene back
        if (!hiddenWithoutWindow) {
            showingPage = page;
            callShow(page);
        }
    }

    // A page hides when the scene leaves the window, and shows again when a window takes the scene back. Similar to
    // viewDidDisappear in UIKit when the root view controller of the window is replaced. Nothing happens for a hidden
    // or minimized window.
    private void updateShowingPage() {
        boolean now = getScene() != null && getScene().getWindow() != null;
        if (now) {
            addPopupFilter();
        } else {
            removePopupFilter();
        }
        if (now == onWindow) {
            return;
        }
        onWindow = now;
        if (now) {
            showPageInWindow();
        } else {
            hidePageWithoutWindow();
        }
    }

    private void hidePageWithoutWindow() {
        hiddenWithoutWindow = true;
        windowlessScene = getScene();
        var page = showingPage;
        showingPage = null;
        if (page != null) {
            callHide(page);
        }
    }

    private void showPageInWindow() {
        if (hiddenWithoutWindow) {
            hiddenWithoutWindow = false;
            windowlessScene = null;
            var page = getCurrentPage();
            if (page != null) {
                // so a later removal sends onRemoved for what onShow reopened
                arrived.add(page);
                showingPage = page;
                callShow(page);
            }
        }
    }

    private static void callShow(Page page) {
        try {
            page.onShow();
        } catch (RuntimeException e) {
            logThrown("onShow", page, e);
        }
    }

    private static void callHide(Page page) {
        try {
            page.onHide();
        } catch (RuntimeException e) {
            logThrown("onHide", page, e);
        }
    }

    /**
     * Creates a binding that is true while pages slide over each other on iOS, also during a swipe back from the edge
     */
    BooleanBinding createSlidingBinding() {
        return pageDim.parentProperty().isNotNull();
    }

    // Called once the page sheet around this shell is gone, so the pages can be shown in another shell
    void releasePages() {
        removePageListeners(getCurrentPage());
        while (!current.stack.isEmpty()) {
            removeTop();
        }
        currentPage.set(null);
        chrome.releaseScrollers();
    }

    private void callRemovedOnce(Page page) {
        if (arrived.remove(page)) {
            callRemoved(page);
        }
    }

    static void callRemoved(Page page) {
        try {
            page.onRemoved();
        } catch (RuntimeException e) {
            logThrown("onRemoved", page, e);
        }
    }

    // the navigation goes on, since a throw halfway would leave the stack popped under the page that still shows
    static void logThrown(String callback, Page page, RuntimeException e) {
        System.getLogger("mobilefx-controls").log(System.Logger.Level.ERROR,
                "the " + callback + " of page \"" + page.getTopAppBar().titleProperty().get() + "\" threw", e);
    }

    private void addPageListeners(Page page) {
        for (Page pane : getPanes(page)) {
            pane.contentProperty().addListener(barsChanged);
            pane.scrollerProperty().addListener(barsChanged);
            pane.fabProperty().addListener(barsChanged);
            pane.bottomAppBarProperty().addListener(barsChanged);
            pane.floatingToolbarProperty().addListener(barsChanged);
            pane.bottomSheetProperty().addListener(barsChanged);
            pane.topAppBarVisibleProperty().addListener(behaviorChanged);
            pane.topAppBarTransparentProperty().addListener(behaviorChanged);
            pane.tabBarVisibleProperty().addListener(behaviorChanged);
            pane.fabVisibleWithoutChromeProperty().addListener(behaviorChanged);
            addBarListener(pane.getBottomAppBar());
        }
        page.chromeVisibleProperty().addListener(behaviorChanged);
        page.extendsUnderSystemBarsProperty().addListener(behaviorChanged);
        page.orientationLockProperty().addListener(systemChanged);
        page.keepScreenOnProperty().addListener(systemChanged);
        page.systemBarsAppearanceProperty().addListener(systemChanged);
    }

    private void removePageListeners(Page page) {
        for (Page pane : getPanes(page)) {
            pane.contentProperty().removeListener(barsChanged);
            pane.scrollerProperty().removeListener(barsChanged);
            pane.fabProperty().removeListener(barsChanged);
            pane.bottomAppBarProperty().removeListener(barsChanged);
            pane.floatingToolbarProperty().removeListener(barsChanged);
            pane.bottomSheetProperty().removeListener(barsChanged);
            pane.topAppBarVisibleProperty().removeListener(behaviorChanged);
            pane.topAppBarTransparentProperty().removeListener(behaviorChanged);
            pane.tabBarVisibleProperty().removeListener(behaviorChanged);
            pane.fabVisibleWithoutChromeProperty().removeListener(behaviorChanged);
            removeBarListener(pane.getBottomAppBar());
        }
        page.chromeVisibleProperty().removeListener(behaviorChanged);
        page.extendsUnderSystemBarsProperty().removeListener(behaviorChanged);
        page.orientationLockProperty().removeListener(systemChanged);
        page.keepScreenOnProperty().removeListener(systemChanged);
        page.systemBarsAppearanceProperty().removeListener(systemChanged);
    }

    // a bottom bar that turns EXIT_ALWAYS floats over the page, see Chrome.apply
    private void addBarListener(BottomAppBar bar) {
        if (bar != null) {
            bar.scrollBehaviorProperty().addListener(behaviorChanged);
        }
    }

    private void removeBarListener(BottomAppBar bar) {
        if (bar != null) {
            bar.scrollBehaviorProperty().removeListener(behaviorChanged);
        }
    }

    // the pages that show for the page, each with its own bars
    static List<Page> getPanes(Page page) {
        return page instanceof ListDetailPage split ? split.getPanes() : List.of(page);
    }

    // the page whose bottom bar takes the slot of the shell
    static Page getBottomBarPage(Page page) {
        return page instanceof ListDetailPage split ? split.getBottomBarPage() : page;
    }

    private boolean shouldTile(ListDetailPage page) {
        if (page.getTiledFrom() == WidthClass.EXPANDED && !isMaterial()) {
            return classWidth >= getSplitWidth();
        }
        return page.getTiledFrom() != null && widthClass.get().compareTo(page.getTiledFrom()) >= 0;
    }

    // a phone in landscape, which has UIKit's compact height
    private double getSplitWidth() {
        return compactHeight.get() ? PHONE_SPLIT_WIDTH : SPLIT_WIDTH;
    }

    // From ListDetailPage.showDetail: into the pane beside the list, otherwise pushed above the page, popped, or
    // swapped as replace does. Without motion for a null direction.
    void showDetail(ListDetailPage page, Page detail, SlideDirection direction) {
        var swap = direction == null ? Move.NONE : direction == SlideDirection.NEXT ? Move.NEXT : Move.PREVIOUS;
        var old = page.getDetail();
        if (old != null) {
            old.setShell(null);
        }
        if (detail != null) {
            detail.setShell(this);
        }
        if (page.isTiled()) {
            if (detail != null) {
                clearBackButton(detail);
            }
            changePane(page, () -> page.setDetail(detail));
            return;
        }
        var tab = tabs.stream().filter(candidate -> candidate.stack.contains(page)).findFirst().orElse(null);
        if (tab == null) {
            page.setDetail(detail);
            return;
        }
        var top = tab == current ? tab.stack.peek() : null;
        if (old != null) {
            tab.stack.remove(old);
        }
        if (detail != null) {
            setBackButton(detail);
            insertAbove(tab.stack, page, List.of(detail));
        }
        page.setDetail(detail);
        if (top == page || top != null && top == old) {
            closeOverlays();
            show(tab.stack.peek(), detail == null ? Move.BACK : old == null ? Move.FORWARD : swap);
        }
    }

    // called by ListDetailPage.onBack, removes the top page in the detail pane
    void popInPane(ListDetailPage page) {
        changePane(page, page::popInPane);
    }

    // called by ListDetailPage.showDetail for the current detail, removes the pages that were pushed on top of it in
    // the detail pane
    void popPaneToDetail(ListDetailPage page) {
        changePane(page, page::popPaneToDetail);
    }

    // The list-detail page on top of the stack if the detail pane takes pushes and swaps, otherwise null. Similar to
    // the secondary navigation controller of UISplitViewController.
    private ListDetailPage findTiledDetailOnTop() {
        return current.stack.peek() instanceof ListDetailPage split && split.isTiled() && split.getDetail() != null ? split : null;
    }

    // changes what the detail pane shows and rebuilds it in place without motion
    private void changePane(ListDetailPage page, Runnable change) {
        boolean shows = page == getCurrentPage();
        if (shows) {
            closeOverlays();
            var focused = getScene() == null ? null : getScene().getFocusOwner();
            if (isInside(focused, page.getPanes().getLast().getTopAppBar().getParent())) {
                requestFocus();
            }
            removePageListeners(page);
        }
        page.swapPane(change, () -> {
            if (shows) {
                fill(shownView, page);
                shownView.applyCss();
                addPageListeners(page);
                applyChrome();
            }
        });
    }

    // Moves the detail and the pages pushed above it between the pane and the stack, e.g., when the width crosses the
    // class from which a list-detail page tiles, or when tiledFrom changes. On the stack they are right above the
    // list-detail page. The visible page is shown again without motion.
    void retile() {
        var shown = getCurrentPage();
        boolean reshow = shown != null && current.stack.stream().anyMatch(page -> page instanceof ListDetailPage split
                && shouldTile(split) != split.isTiled() && (split == shown || !split.isTiled() && split.getDetail() != null));
        if (reshow) {
            cancelEdgeSwipe();
            finishPageMotion();
            leave(shown);
        }
        for (Tab tab : tabs) {
            for (Page page : List.copyOf(tab.stack)) {
                if (page instanceof ListDetailPage split && shouldTile(split) != split.isTiled()) {
                    boolean tiled = shouldTile(split);
                    var detail = split.getDetail();
                    if (detail != null && tiled) {
                        var pages = new ArrayList<>(tab.stack);
                        int at = pages.indexOf(detail);
                        split.getPaneStack().addAll(pages.subList(0, at));
                        pages.subList(0, at + 1).forEach(arrived::remove);
                        pages.subList(0, at + 1).clear();
                        tab.stack.clear();
                        tab.stack.addAll(pages);
                        clearBackButton(detail);
                    } else if (detail != null) {
                        setBackButton(detail);
                        var moved = new ArrayList<>(split.getPaneStack());
                        moved.add(detail);
                        split.getPaneStack().clear();
                        insertAbove(tab.stack, split, moved);
                        arrived.addAll(moved);
                    }
                    split.setTiled(tiled);
                }
            }
        }
        if (reshow) {
            var page = current.stack.peek();
            // the panes moved to other views, so all views are created again
            views.clear();
            shownView = getOrCreateView(page);
            putOnTop(shownView);
            hideOtherPages(shownView);
            shownView.applyCss();
            arrive(page);
        }
    }

    // the top of the stack comes first
    private static void insertAbove(Deque<Page> stack, Page below, List<Page> above) {
        var pages = new ArrayList<>(stack);
        pages.addAll(pages.indexOf(below), above);
        stack.clear();
        stack.addAll(pages);
    }

    private static boolean isInside(Node node, Node parent) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (at == parent) {
                return true;
            }
        }
        return false;
    }

    // A FAB, bottom bar, or content that is set while the page shows goes into the shown view at once. A running motion
    // continues, such as the fade of a tab when onShow sets a FAB.
    private void onBarsChanged(ObservableValue<?> obs, Object old, Object value) {
        var page = getCurrentPage();
        if (old instanceof BottomAppBar bar) {
            bar.setFab(null);
            bar.setExitScroll(null);
            removeBarListener(bar);
        }
        if (value instanceof BottomAppBar bar) {
            addBarListener(bar);
        }
        if (old instanceof FloatingToolbar toolbar) {
            toolbar.setExitScroll(null);
        }
        // A FAB or floating toolbar is swapped in place, so a docked sheet stays. The pulse styles the new node.
        var swapped = getPanes(page).stream().filter(pane -> pane.fabProperty() == obs || pane.floatingToolbarProperty() == obs).findFirst();
        if (swapped.isPresent() && swapped.get().getContent() != null) {
            var area = (StackPane) swapped.get().getContent().getParent();
            if (obs == swapped.get().fabProperty()) {
                placeFab(area, swapped.get());
            } else {
                placeFloatingToolbar(area, swapped.get());
            }
        } else {
            fill(shownView, page);
            shownView.applyCss();
        }
        applyChrome();
    }

    // The view of a page on a stack stays among the pages while others show over it. Going back to the page is then
    // cheap, because JavaFX only matches the styles again for a view that has left the scene.
    private VBox getOrCreateView(Page page) {
        var view = views.get(page);
        if (view == null) {
            view = createView(page);
            views.put(page, view);
        } else {
            fill(view, page);
        }
        return view;
    }

    // Shows the view above the other pages, or below them in putUnder. A view that is already in the pages is only
    // moved, so it stays in the scene.
    private void putOnTop(VBox view) {
        reveal(view);
        if (view.getParent() != pages) {
            pages.getChildren().add(view);
        } else {
            view.toFront();
        }
    }

    private void putUnder(VBox view) {
        reveal(view);
        if (view.getParent() != pages) {
            pages.getChildren().addFirst(view);
        } else {
            view.toBack();
        }
    }

    private static void reveal(VBox view) {
        view.setVisible(true);
        view.setManaged(true);
    }

    private static VBox createView(Page page) {
        var view = new VBox() {
            // the pane for a screen reader, labeled by the title of the page
            @Override
            public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                Object pane = MobileRoot.queryPaneAttribute(attribute, page.getTopAppBar().getTitle());
                return pane != null ? pane : super.queryAccessibleAttribute(attribute, parameters);
            }

            // places the edge fade below the bar over the top of the content, and a docked sheet over the area
            @Override
            protected void layoutChildren() {
                super.layoutChildren();
                if (!getChildren().isEmpty() && getChildren().getFirst() instanceof TopAppBar bar && bar.getEdgeFade().getParent() == this) {
                    bar.getEdgeFade().resizeRelocate(bar.getLayoutX(), bar.getLayoutY() + bar.getHeight(), bar.getWidth(),
                            bar.isVisible() && !bar.isTransparent() ? Chrome.EDGE_FADE_REACH : 0);
                }
                if (getChildren().size() > 1 && getChildren().getLast() instanceof ModalSheet dock && getChildren().get(1) instanceof Region area) {
                    dock.resizeRelocate(area.getLayoutX(), area.getLayoutY(), area.getWidth(), area.getHeight());
                }
            }
        };
        view.getStyleClass().add("page");
        fill(view, page);
        return view;
    }

    private static void fill(VBox view, Page page) {
        if (page instanceof ListDetailPage split) {
            fillPanes(view, split);
            return;
        }
        var content = page.getContent();
        // set before the large title goes on top of the content, also for a view that shows without Chrome.apply
        page.getTopAppBar().setTransparent(page.isTopAppBarTransparent());
        if (findScroller(page.getScroller()) instanceof ScrollPane scroll) {
            page.getTopAppBar().installLargeTitle(scroll);
            page.getTopAppBar().setEnterScroll(scroll);
        } else if (page.getScroller() instanceof ListView<?> list) {
            // not yet in a PullToRefresh. A list in one keeps the title in the bar.
            page.getTopAppBar().installLargeTitle(list);
        } else {
            page.getTopAppBar().uninstallLargeTitle();
        }
        var bottomBar = page.getBottomAppBar();
        if (bottomBar != null && findScroller(page.getScroller()) instanceof ScrollPane scroll) {
            bottomBar.setExitScroll(scroll);
        }
        // the content stays in the area of the view as a FAB or a sheet comes and goes, so a finger on it keeps its
        // gesture
        var area = content != null && content.getParent() instanceof StackPane parent && parent.getParent() == view ? parent : createArea(page, content);
        area.setAlignment(Pos.TOP_LEFT);
        area.getChildren().removeIf(child -> child != content);
        placeFab(area, page);
        placeFloatingToolbar(area, page);
        view.pseudoClassStateChanged(GROUPED, page.isGrouped());
        page.getTopAppBar().pseudoClassStateChanged(GROUPED, page.isGrouped());
        page.getTopAppBar().getEdgeFade().pseudoClassStateChanged(GROUPED, page.isGrouped());
        view.getChildren().removeIf(ModalSheet.class::isInstance);
        var children = List.of(page.getTopAppBar(), area, page.getTopAppBar().getEdgeFade());
        if (!view.getChildren().equals(children)) {
            view.getChildren().setAll(children);
        }
        // over the FAB and the bars, as UIKit's sheet at its large detent covers the navigation bar, on the area
        var sheet = page.getBottomSheet();
        if (sheet != null) {
            var dock = ModalSheet.dock(area, sheet);
            dock.setManaged(false);
            view.getChildren().add(dock);
        }
        VBox.setVgrow(area, Priority.ALWAYS);
        applyBottomContentInset(view, page);
    }

    // Places the FAB of the page over the content and under a docked sheet. On iOS the FAB becomes a button in the
    // bottom bar, or in the top bar if there is no bottom bar.
    private static void placeFab(StackPane area, Page page) {
        var fab = page.getFab();
        if (fab != null && findScroller(page.getScroller()) instanceof ScrollPane scroll) {
            fab.setCollapseScroll(scroll);
        }
        var bottomBar = page.getBottomAppBar();
        if (bottomBar != null) {
            bottomBar.setFab(fab);
        }
        page.getTopAppBar().setFabAction(fab != null && bottomBar == null ? fab.getToolbarButton() : null);
        area.getChildren().removeIf(child -> child instanceof FloatingActionButton);
        if (fab != null) {
            StackPane.setAlignment(fab, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(fab, Chrome.computeFabMargin(page));
            area.getChildren().add(Math.min(1, area.getChildren().size()), fab);
        }
    }

    // places the floating toolbar of the page over the bottom center of the content, over the FAB and under a docked
    // sheet
    private static void placeFloatingToolbar(StackPane area, Page page) {
        var toolbar = page.getFloatingToolbar();
        var children = area.getChildren();
        children.removeIf(child -> child instanceof FloatingToolbar);
        if (toolbar != null) {
            toolbar.setExitScroll(findScroller(page.getScroller()) instanceof ScrollPane scroll ? scroll : null);
            StackPane.setAlignment(toolbar, Pos.BOTTOM_CENTER);
            StackPane.setMargin(toolbar, Chrome.computeFloatingToolbarMargin(page));
            children.add(toolbar);
        }
    }

    // The area of the content below the bar. Under a transparent bar the content extends to the top of the view, while
    // the FAB and a docked sheet stay in the area. Each child is placed only once, as a StackPane would. Moving the
    // content a second time in the same pass would request another layout in every pulse (Node.layoutY).
    private static StackPane createArea(Page page, Node content) {
        var area = new StackPane() {
            @Override
            protected void layoutChildren() {
                var bar = page.getTopAppBar();
                double above = bar.isTransparent() && bar.isVisible() ? getLayoutY() : 0;
                page.setTopContentInset(above);
                if (above <= 0) {
                    super.layoutChildren();
                    return;
                }
                double left = snappedLeftInset();
                double top = snappedTopInset();
                double width = getWidth() - left - snappedRightInset();
                double height = getHeight() - top - snappedBottomInset();
                for (Node child : getManagedChildren()) {
                    if (child == content) {
                        layoutInArea(content, left, top - above, width, height + above, 0, Insets.EMPTY, HPos.LEFT, VPos.TOP);
                    } else {
                        var alignment = Objects.requireNonNullElse(getAlignment(child), getAlignment());
                        layoutInArea(child, left, top, width, height, 0, getMargin(child), alignment.getHpos(), alignment.getVpos());
                    }
                }
            }
        };
        if (content != null) {
            area.getChildren().add(content);
        }
        return area;
    }

    // Shows the list alone, or beside the detail or the placeholder. Each pane is a separate view of a page.
    private static void fillPanes(VBox view, ListDetailPage page) {
        var panes = page.getPanes();
        for (Page pane : panes) {
            pane.setBottomContentInset(page.getBottomContentInset());
        }
        if (panes.size() == 1) {
            fill(view, panes.getFirst());
            return;
        }
        var list = createView(panes.getFirst());
        list.setMinWidth(ListDetailPage.LIST_WIDTH);
        list.setPrefWidth(ListDetailPage.LIST_WIDTH);
        list.setMaxWidth(ListDetailPage.LIST_WIDTH);
        var divider = new Region();
        divider.getStyleClass().add("list-detail-divider");
        var detail = createView(panes.getLast());
        // The detail gets the rest of the row, so the pref width has to be 0. HBox grows a child in whole device pixels
        // at a fractional scale. If the pref width followed the pane, such as with a ColorGridPicker, it would be off
        // by a pixel on each pass, and the page would lay out on every pulse (HBox.growOrShrinkAreaWidths).
        detail.setMinWidth(0);
        detail.setPrefWidth(0);
        HBox.setHgrow(detail, Priority.ALWAYS);
        var row = new HBox(list, divider, detail);
        // HBox takes the min heights of its children at their pref widths, which is 0 for the detail. Wrapped text,
        // such as in an EmptyState, would then have a word per line and stretch the page and the viewport of the list
        // below the window.
        row.setMinHeight(0);
        VBox.setVgrow(row, Priority.ALWAYS);
        view.setPadding(Insets.EMPTY);
        view.getChildren().setAll(row);
    }

    // A scroller as the content applies the inset of the page in the skin. Other content ends above the floating bar.
    private static void applyBottomContentInset(VBox view, Page page) {
        var scroller = findScroller(page.getScroller());
        if (scroller != null) {
            scroller.getProperties().put(Page.class, page);
            scroller.requestLayout();
        } else {
            view.setPadding(new Insets(0, 0, page.getBottomContentInset(), 0));
        }
        // a docked sheet rests above the floating bar, as content that does not scroll ends there
        var dock = page.getBottomSheet() != null ? ModalSheet.of(page.getBottomSheet()) : null;
        if (dock != null) {
            dock.setPadding(new Insets(0, 0, scroller != null ? page.getBottomContentInset() : 0, 0));
        }
    }

    // [px] the bottom safe area of a page that scrolls or extends under the home indicator, less the distance that the
    // keyboard already lifts the pages
    double computeSafeBottom(Page page) {
        return Math.max(0, page.getSafeArea().getBottom() - pages.getPadding().getBottom());
    }

    // the ScrollPane or ListView of a page, or the ScrollPane of a PullToRefresh
    static Parent findScroller(Node node) {
        if (node instanceof ScrollPane || node instanceof ListView<?>) {
            return (Parent) node;
        }
        return node instanceof PullToRefresh pull ? pull.getScroll() : null;
    }

    // Sets how much of the current page the floating bar covers, less the distance that the keyboard lifts the page off
    // the bar. Also tells the top bars where the tab bar at the top is, and pads the snackbars over the bars, since
    // their layer is laid out after the shell. Both set only what changed. A snackbar already has :safe-area when it is
    // shown, so the layout changes no style.
    @Override
    protected void layoutChildren() {
        var page = getCurrentPage();
        double inset = Math.max(0, chrome.getFloatingHeight() - pages.getPadding().getBottom());
        chrome.sizeEdgeFade(inset);
        if (page != null) {
            chrome.updateTabSpans(page);
            boolean changed = page.getBottomContentInset() != inset;
            page.setBottomContentInset(inset);
            for (Page pane : getPanes(page)) {
                // The end of a scroller also clears the FAB over it, with the FAB margin below and above. If the page
                // extends under the system bar at the bottom, the scroller clears that bar too.
                var fab = pane.getFab();
                double scrollerInset = inset + computeSafeBottom(pane) + (fab != null && fab.isVisible()
                        ? snapSizeY(fab.prefHeight(-1)) + 2 * Chrome.FAB_MARGIN : 0);
                if (changed || pane.getScrollerInset() != scrollerInset) {
                    pane.setBottomContentInset(inset);
                    pane.setScrollerInset(scrollerInset);
                    applyBottomContentInset(pane == page ? shownView : (VBox) pane.getTopAppBar().getParent(), pane);
                }
                if (fab != null && !Chrome.computeFabMargin(pane).equals(StackPane.getMargin(fab))) {
                    StackPane.setMargin(fab, Chrome.computeFabMargin(pane));
                }
                var toolbar = pane.getFloatingToolbar();
                if (toolbar != null && !Chrome.computeFloatingToolbarMargin(pane).equals(StackPane.getMargin(toolbar))) {
                    StackPane.setMargin(toolbar, Chrome.computeFloatingToolbarMargin(pane));
                }
            }
        }
        var root = MobileRoot.of(this);
        if (root != null && !root.isCovered(this)) {
            for (Node overlay : root.getOverlays()) {
                if (overlay instanceof Snackbar snackbar) {
                    chrome.padSnackbar(snackbar);
                }
            }
        }
        super.layoutChildren();
    }

    // Leaves out the padding of the pages for the keyboard. Otherwise a parent that keeps the min height would grow the
    // shell below the scene for a page that cannot shrink. The keyboard would then cover more of the shell, and the
    // shell would grow without an end.
    @Override
    protected double computeMinHeight(double width) {
        return super.computeMinHeight(width) - pages.getPadding().getBottom();
    }

    /* iOS edge swipe back, from the left edge and never over a control that follows the finger itself */

    private void onEdgePressed(MouseEvent event) {
        if (edgeUnder != null) {
            // a swipe whose release never came, such as when the app went to the background under the finger
            settleEdgeSwipe();
        }
        edgeStart = null;
        // also without motion, where the page follows the finger as a scroller does and ends at once
        if (event.getButton() != MouseButton.PRIMARY
                || !startsEdgeSwipe(event.getPickResult().getIntersectedNode(), event.getSceneX(), event.getSceneY())) {
            return;
        }
        edgeStart = new Point2D(event.getSceneX(), event.getSceneY());
        edgeNanos = nanoTime.getAsLong();
        edgeFinger.press(edgeNanos, event.getSceneX(), event.isSynthesized());
    }

    private boolean startsEdgeSwipe(Node picked, double sceneX, double sceneY) {
        return current != null && current.stack.size() >= 2 && !isSheetShowing()
                && pages.sceneToLocal(sceneX, sceneY).getX() <= EDGE_WIDTH && !Drag.isInDraggable(picked);
    }

    private void onEdgeDragged(MouseEvent event) {
        if (edgeStart == null) {
            return;
        }
        double x = event.getSceneX();
        if (edgeUnder == null) {
            if (edgeStart.distance(x, event.getSceneY()) <= Gestures.TOUCH_SLOP) {
                return;
            }
            // a control that the finger rested on keeps it, as from a scroller
            boolean kept = !isMaterial() && Gestures.isKeptByControl(event.getTarget(), pages, nanoTime.getAsLong() - edgeNanos);
            if (x - edgeStart.getX() <= Math.abs(event.getSceneY() - edgeStart.getY()) || kept) {
                edgeStart = null;
                return;
            }
            // Not consumed, so a row or button under the finger sees it leave the touch slop and releases. A scroller
            // or swipe row under it forgets the press before it would start to follow.
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
            startEdgeSwipe(x);
            return;
        }
        event.consume();
        edgeFinger.addSample(nanoTime.getAsLong(), x);
        // the page follows the finger from where the swipe started
        slide(Move.BACK, edgeUnder, shownView, (x - edgeOrigin) / pages.getWidth());
    }

    private void startEdgeSwipe(double x) {
        finishPageMotion();
        var under = current.stack.stream().skip(1).findFirst().orElseThrow();
        edgeUnder = getOrCreateView(under);
        edgeOrigin = x;
        edgeFinger.addSample(nanoTime.getAsLong(), x);
        putUnder(edgeUnder);
        pages.getChildren().add(1, pageDim);
        slide(Move.BACK, edgeUnder, shownView, 0);
        // UIKit shows the tab bar of the page under at once, regardless of how far the finger has moved
        if (!isMaterial() && !getCurrentPage().isTabBarVisible() && under.isTabBarVisible()
                && getBottomBarPage(under).getBottomAppBar() == null) {
            chrome.holdTabBar();
            applyChrome();
        }
    }

    private void onEdgeReleased(MouseEvent event) {
        if (edgeStart == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        edgeStart = null;
        if (edgeUnder == null) {
            return;
        }
        event.consume();
        settleEdgeSwipe();
    }

    private void settleEdgeSwipe() {
        var under = edgeUnder;
        edgeUnder = null;
        double width = pages.getWidth();
        double progress = shownView.getTranslateX() / width;
        // a finger that stopped before it lifted has no speed left
        double fingerPixelsPerSecond = edgeFinger.getReleaseVelocity(nanoTime.getAsLong(), Motion.Style.IOS);
        double velocity = Math.max(-MAX_EDGE_VELOCITY, Math.min(MAX_EDGE_VELOCITY, fingerPixelsPerSecond)) / width;
        var outgoing = shownView;
        chrome.releaseTabBar();
        // where the page would coast to decides, as in UIKit. A page that handles back itself stays.
        if (progress + velocity * EDGE_PROJECTION_SECONDS <= 0.5 || getCurrentPage().onBack()) {
            springPages(Move.BACK, under, outgoing, Motion.EDGE_SWIPE, progress, velocity, false);
            // a tab bar that showed for the page under fades out again
            if (!getCurrentPage().isTabBarVisible() && chrome.getTabBar().isVisible()) {
                if (Motion.isAnimated(this)) {
                    chrome.requestTabBarFadeOut();
                }
                applyChrome();
            }
            return;
        }
        removeTop();
        setShownPage(current.stack.peek());
        leave(getCurrentPage());
        shownView = under;
        outgoing.setMouseTransparent(true);
        springPages(Move.BACK, under, outgoing, Motion.EDGE_SWIPE, progress, velocity, true);
        arrive(current.stack.peek());
    }

    // a navigation while a finger holds the pages, such as a removed device that pops everything
    private void cancelEdgeSwipe() {
        edgeStart = null;
        if (edgeUnder != null) {
            edgeUnder = null;
            chrome.releaseTabBar();
            hideOtherPages(shownView);
        }
    }

    // whether a touch on a native view, seen by the host, starts the swipe back or the swipe that opens the drawer
    boolean startsSwipeOver(NativeView view, double sceneX, double sceneY) {
        return isOnPage(view) && (startsEdgeSwipe(view, sceneX, sceneY) || startsDrawerSwipe(view, sceneX, sceneY));
    }

    private boolean isOnPage(NativeView view) {
        boolean onPage = false;
        for (Node node = view; node != null && node != this; node = node.getParent()) {
            onPage |= node == pages;
        }
        return onPage;
    }

    /* The swipe from the left edge that opens the drawer on the first page of a tab, where iOS has no swipe back.
       The filters are on both platforms. The gesture navigation of Android uses the edge first for the back gesture,
       so there the swipe only reaches the app with the navigation buttons. It also needs the DrawerLayout of the Views
       scheme, because the ModalWideNavigationRail of Compose in the standard and expressive schemes only opens with
       the button (WideNavigationRail.kt:662, :725). */

    private void onDrawerEdgePressed(MouseEvent event) {
        if (drawerSwiping && drawer.isShownDragged()) {
            // a swipe whose release never came, as for the swipe back
            drawer.endDrag();
        }
        drawerStart = null;
        drawerSwiping = false;
        if (event.getButton() != MouseButton.PRIMARY
                || !startsDrawerSwipe(event.getPickResult().getIntersectedNode(), event.getSceneX(), event.getSceneY())) {
            return;
        }
        drawerStart = new Point2D(event.getSceneX(), event.getSceneY());
    }

    private boolean startsDrawerSwipe(Node picked, double sceneX, double sceneY) {
        boolean modalRail = isMaterial() && scheme.get() != MobileTheme.AndroidMotion.VIEWS;
        return drawer != null && !modalRail && !isDrawerTiled() && (current == null || current.stack.size() <= 1) && !isSheetShowing()
                && pages.sceneToLocal(sceneX, sceneY).getX() <= EDGE_WIDTH && !Drag.isInDraggable(picked);
    }

    // a control under the finger that took the drag, such as a swipe row or the pages of the tabs
    private void onDrawerEdgeCanceled(Event event) {
        if (!drawerSwiping) {
            drawerStart = null;
        }
    }

    private void onDrawerEdgeDragged(MouseEvent event) {
        if (drawerStart == null) {
            return;
        }
        if (drawerSwiping) {
            // not once it moves by itself, such as when hidden or shown again
            if (drawer.isShownDragged()) {
                event.consume();
                drawer.dragTo(event.getSceneX());
            }
            return;
        }
        if (drawerStart.distance(event.getSceneX(), event.getSceneY()) <= Gestures.TOUCH_SLOP) {
            return;
        }
        if (event.getSceneX() - drawerStart.getX() <= Math.abs(event.getSceneY() - drawerStart.getY())) {
            drawerStart = null;
            return;
        }
        drawerSwiping = true;
        // not consumed, as for the swipe back
        Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
        drawer.showDragged(this, event.getSceneX(), event.isSynthesized());
    }

    private void onDrawerEdgeReleased(MouseEvent event) {
        if (drawerStart == null || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        drawerStart = null;
        if (drawerSwiping && drawer.isShownDragged()) {
            event.consume();
            drawer.endDrag();
        }
        drawerSwiping = false;
    }

    // as in NavigationBarItem: the label fades on DefaultEffects, icon and indicator move on FastSpatial
    private void showTabLabels(boolean animate) {
        boolean all = alwaysShowTabLabels.get() || !isMaterial();
        boolean moves = animate && Motion.isAnimated(this);
        var alpha = moves ? Motion.Token.DEFAULT_EFFECTS.getSpring(scheme.get(), this) : null;
        var size = moves ? Motion.Token.FAST_SPATIAL.getSpring(scheme.get(), this) : null;
        for (Tab tab : tabs) {
            tab.showLabel(all || tab == current, moves, alpha, size);
        }
    }

    void applyChrome() {
        var page = getCurrentPage();
        if (page == null) {
            return;
        }
        chrome.setVisible(page.isChromeVisible());
        chromeVisible.set(page.isChromeVisible());
        pseudoClassStateChanged(TOP_TABS, isTabBarOnTop());
        chrome.apply(page);
        var pane = getBottomBarPage(page);
        boolean bar = tabs.size() > 1 && !isDrawerTiled() && !isSidebarShown() && !isTabBarOnTop()
                && (isMaterial() ? widthClass.get() == WidthClass.COMPACT || railHeightCompact : !compactHeight.get());
        if (!bar) {
            tabBarScrollBehavior.snapWhole();
        }
        tabBarScrollBehavior.setScroll(isTabBarMinimizesOnScroll() && bar && pane.getBottomAppBar() == null
                && findScroller(pane.getScroller()) instanceof ScrollPane scroll ? scroll : null);
        for (var sheet : sheets) {
            sheet.pad();
        }
        var root = MobileRoot.of(this);
        if (root != null && !root.isCovered(this)) {
            for (Node overlay : root.getOverlays()) {
                if (overlay instanceof Snackbar snackbar) {
                    chrome.padSnackbar(snackbar);
                } else if (overlay instanceof SideSheet side) {
                    chrome.padSideSheet(side);
                }
            }
        }
        // before the pulse the pages pad once they have their new size, in the layout
        if (beforePulse) {
            padOnResize = true;
        } else {
            applyKeyboard();
        }
    }

    void padSideSheet(SideSheet side) {
        chrome.padSideSheet(side);
    }

    void padSnackbar(Snackbar snackbar) {
        chrome.padSnackbar(snackbar);
    }

    // see TabBarScrollBehavior
    double getTabBarOffset() {
        return tabBarScrollBehavior.getHeightOffset();
    }

    // Pads the pages from the bottom up to the keyboard, which covers the tab bar. The root moves the overlays. A page
    // without a scroller keeps its height. In UIKit the rows of a UIStackView keep their frames under the keyboard
    // (iPhone 14 Pro, iOS 27). Android resizes a window with a scroll container anywhere in it, otherwise it pans. A
    // change of the height or the chrome comes during a layout and pads at once. A keyboard frame pads in the
    // pre-layout of the root, together with the overlays and the other shells.
    private void applyKeyboard() {
        padOnResize = false;
        if (padPages(false)) {
            layout();
            revealPageField();
        }
    }

    // Returns false if there is no keyboard and no padding to remove. The argument laidOut is true if only the keyboard
    // has changed since the last layout, so the positions of that layout are still valid.
    boolean padPages(boolean laidOut) {
        double height = getKeyboardOverlap();
        var frame = chrome.getFrame();
        if (height <= 0 && pages.getPadding().getBottom() == 0 && panTo == 0 && frame.getTranslateY() == 0) {
            keyboardCovers = false;
            return false;
        }
        var focused = getScene() == null ? null : getScene().getFocusOwner();
        holdScrolls();
        if (height <= 0) {
            keyboardCovers = false;
        } else if (isPageField(focused)) {
            keyboardCovers = !hasScroller(findPageView(focused));
        }
        if (keyboardCovers) {
            pages.setPadding(Insets.EMPTY);
            chrome.padPageAreas(getCurrentPage());
            return true;
        }
        if (!laidOut) {
            layout();
        }
        // Pages at their min height moved the tab bar with the last lift, so the bar is measured without the padding.
        var body = chrome.getBody();
        if (pages.getPadding().getBottom() > 0 && (body.getHeight() <= body.minHeight(-1) || frame.getHeight() <= frame.minHeight(-1))) {
            pages.setPadding(Insets.EMPTY);
            layout();
        }
        double belowPages = getHeight() - frame.getLayoutY() - body.getBoundsInParent().getMaxY();
        pages.setPadding(new Insets(0, 0, Math.max(0, height - belowPages), 0));
        chrome.padPageAreas(getCurrentPage());
        return true;
    }

    // The rows of the tiled panes stay where they are as the pages pad. The rows in the primary column of the iPad also
    // stay in place under the keyboard (iOS 27, iPad Pro 11" simulator, Settings, Android not measured). The vvalue is
    // a fraction of the range, and the padding changes the range. A single page keeps the fraction instead.
    private void holdScrolls() {
        heldScrolls.clear();
        var page = getCurrentPage();
        if (page == null || getPanes(page).size() < 2) {
            return;
        }
        for (Page pane : getPanes(page)) {
            if (findScroller(pane.getScroller()) instanceof ScrollPane scroll) {
                heldScrolls.put(scroll, scroll.getVvalue() * KeyboardPadding.getScrollRange(scroll));
            }
        }
    }

    // Called after the layout of padPages. Restores the scroll positions of the tiled panes and then moves the focused
    // field above the keyboard.
    void revealPageField() {
        heldScrolls.forEach((scroll, offset) -> {
            double range = KeyboardPadding.getScrollRange(scroll);
            scroll.setVvalue(range <= 0 ? 0 : Math.min(1, offset / range));
        });
        heldScrolls.clear();
        if (keyboardCovers) {
            var focused = getScene() == null ? null : getScene().getFocusOwner();
            pan(isPageField(focused) ? focused : null, false);
        } else {
            pan(KeyboardPadding.revealFocusOwner(this), false);
        }
    }

    private boolean isPageField(Node focused) {
        return KeyboardPadding.takesText(focused) && isInPages(focused);
    }

    // Android's adjustPan. The frame goes up with its bars until the bottom of a field that nothing scrolls sits on
    // the keyboard (seen on Android 13). UIKit moves nothing.
    private void pan(Node field, boolean animated) {
        var frame = chrome.getFrame();
        double to = 0;
        if (field != null && isMaterial() && isInPages(field)) {
            double bottom = sceneToLocal(Nodes.getSceneBounds(field)).getMaxY() - frame.getTranslateY();
            to = Math.min(0, getHeight() - getKeyboardOverlap() - bottom);
        }
        if (panMotion.getStatus() == Animation.Status.RUNNING && to == panTo) {
            return;
        }
        panMotion.stop();
        panTo = to;
        if (animated && Motion.isAnimated(this) && frame.getTranslateY() != to) {
            // the keyboard stays where it is, such as for the next field
            panMotion.getKeyFrames().setAll(new KeyFrame(PAN, new KeyValue(frame.translateYProperty(), to, Motion.STANDARD)));
            panMotion.play();
        } else {
            frame.setTranslateY(to);
        }
    }

    private boolean isInPages(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent == pages) {
                return true;
            }
        }
        return false;
    }

    // Moves the view of the page up while the search field moves up on iOS (SearchView). The bottom of the view stays
    // where it was, on the keyboard or under the tab bar, like a table view in UIKit.
    void setLift(Node view, double by) {
        view.setTranslateY(by);
        lifted = by != 0 ? view : null;
        if (view.getParent() == pages) {
            double height = pages.getHeight() - pages.snappedTopInset() - pages.snappedBottomInset();
            view.resize(view.getLayoutBounds().getWidth(), height - Math.min(0, by));
        }
    }

    // the view of the page around the node, null outside the pages
    Node findPageView(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent.getParent() == pages) {
                return parent;
            }
        }
        return null;
    }

    // whether there is a ScrollPane or ListView anywhere in the node, except inside a text control such as a TextArea
    private static boolean hasScroller(Node node) {
        if (node instanceof ScrollPane || node instanceof ListView<?>) {
            return true;
        }
        if (node instanceof Parent parent && !(node instanceof TextInputControl)) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (hasScroller(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void playPageMotion(Node view, Animation motion) {
        pageMotionEnd = () -> hideOtherPages(view);
        pageMotion = motion;
        pageMotion.setOnFinished(e -> finishPageMotion());
        pageMotion.play();
    }

    /**
     * Moves the pages from the progress to the end of the move (1), or back to its start (0)
     *
     * @param velocity [progress/s] such as from the finger that lifted
     */
    private void springPages(Move move, Node incoming, Node outgoing, Spring spring, double progress, double velocity, boolean complete) {
        var kept = complete ? incoming : outgoing;
        if (!Motion.isAnimated(this)) {
            hideOtherPages(kept);
            return;
        }
        var motion = new SpringTransition(PAGE_PRECISION, value -> slide(move, incoming, outgoing, value));
        motion.setValue(progress);
        pageMotionEnd = () -> hideOtherPages(kept);
        pageMotion = motion;
        motion.setOnFinished(e -> finishPageMotion());
        motion.animateTo(complete ? 1 : 0, spring, velocity);
        if (motion.getStatus() == Animation.Status.STOPPED) {
            finishPageMotion();
        }
    }

    // 0 shows the outgoing page in place, 1 the incoming one
    private void slide(Move move, Node incoming, Node outgoing, double progress) {
        double width = pages.getWidth();
        double p = Math.max(0, Math.min(1, progress));
        switch (move) {
            case FORWARD -> {
                incoming.setTranslateX(width * (1 - p));
                outgoing.setTranslateX(-width * PARALLAX * p);
                pageDim.setOpacity(p);
            }
            case BACK -> {
                incoming.setTranslateX(-width * PARALLAX * (1 - p));
                outgoing.setTranslateX(width * p);
                pageDim.setOpacity(1 - p);
            }
            case NEXT -> {
                incoming.setTranslateX(width * (1 - p));
                outgoing.setTranslateX(-width * p);
            }
            case PREVIOUS -> {
                incoming.setTranslateX(-width * (1 - p));
                outgoing.setTranslateX(width * p);
            }
            default -> throw new IllegalArgumentException("no slide for " + move);
        }
    }

    // Hides all other views. They stay in the scene, because removing a view would end a press on it.
    private void hideOtherPages(Node view) {
        views.keySet().removeIf(page -> tabs.stream().noneMatch(tab -> tab.stack.contains(page)));
        pages.getChildren().removeIf(child -> child != view && !views.containsValue(child));
        // also the pages a width change moved onto the stack, which never got a view there
        List.copyOf(arrived).stream().filter(page -> tabs.stream().noneMatch(tab -> tab.stack.contains(page)))
                .forEach(this::callRemovedOnce);
        for (Node child : pages.getChildren()) {
            child.setVisible(child == view);
            child.setManaged(child == view);
            child.setTranslateX(0);
            child.setOpacity(1);
            child.setScaleX(1);
            child.setScaleY(1);
            child.setCache(false);
            child.setCacheHint(CacheHint.DEFAULT);
            child.setMouseTransparent(false);
        }
    }

    private void finishPageMotion() {
        if (pageMotion != null) {
            var end = pageMotionEnd;
            pageMotion.stop();
            pageMotion = null;
            pageMotionEnd = null;
            end.run();
        }
    }

    private boolean hidePopup() {
        return getScene() != null && MobileTheme.hidePopup(getScene().getWindow());
    }

    private boolean isOwnPopup(Window window) {
        return getScene() != null && MobileTheme.isOwnPopup(window, getScene().getWindow());
    }

    // [px] The icon of a tab and then the label, in three forms:
    // - WideNavigationRailItem in the expanded rail: 20 dp from the start of the item, the indicator 56 dp high, and
    //   8 dp between icon and label (WideNavigationRail.kt WNRItemHorizontalPadding,
    //   NavigationRailHorizontalItemTokens).
    // - ShortNavigationBarItem at a compact height: in the middle of the item, the indicator 40 dp high, and 4 dp
    //   between (NavigationBarHorizontalItemTokens, ShortNavigationBar.kt StartIconToLabelPadding).
    // - The tab sidebar of the iPad: a row of 44 pt selected as a whole, with 12 pt between icon and label as in the
    //   tiled drawer.
    enum TabRowStyle {
        RAIL(false, false, 20, 56, 8),
        BAR(true, false, 0, 40, 4),
        SIDEBAR(false, true, 0, 44, 12);

        TabRowStyle(boolean centered, boolean fills, double start, double height, double gap) {
            this.centered = centered;
            this.fills = fills;
            this.start = start;
            this.height = height;
            this.gap = gap;
        }

        final boolean centered;
        // the indicator as wide as the item
        final boolean fills;
        final double start;
        final double height;
        final double gap;
    }

    /**
     * A tab of the shell, created by {@link #addTab}. It is not a {@link javafx.scene.control.Tab}, since the shell is
     * not a TabPane.
     */
    public static final class Tab {

        private Tab(String text, Icon icon, Function<Tab, Page> root) {
            this.text = text;
            this.icon = icon;
            this.root = root;
            iconNode = icon == null ? new Region() : icon.create();
            pill = new StackPane(iconNode) {
                @Override
                protected void layoutChildren() {
                    super.layoutChildren();
                    if (badge != null && !badgeAtLabel) {
                        IconButton.layoutBadge(badge, iconNode);
                    }
                }
            };
            pill.getStyleClass().add("pill");
            label = new Label(text);
            label.getStyleClass().add(TextRole.TAB.getStyleClass());
            // measures the label in the style of a row, also while the visible label has the style of the column
            rowLabel = new Label(text);
            rowLabel.getStyleClass().add("row-label");
            rowLabel.setManaged(false);
            rowLabel.setVisible(false);
            button = new VBox(pill, label, rowLabel) {
                // When a label is hidden, the icon moves from above the label to the middle of the item. In a minimized
                // tab bar the selected icon is in the middle and the rest are faded.
                @Override
                protected void layoutChildren() {
                    // a row at rest does not need the layout of the column first
                    if (row == 1) {
                        layOutRow(this);
                        return;
                    }
                    super.layoutChildren();
                    double shift = (1 - labelSize.get()) * (label.getHeight() + getSpacing()) / 2;
                    double middle = minimizedSelected ? minimized * (getHeight() / 2 - pill.getLayoutY() - pill.getHeight() / 2) : 0;
                    pill.setTranslateY(shift + middle);
                    label.setTranslateY(shift);
                    double shown = Math.max(0, Math.min(1, 1 - minimized));
                    label.setOpacity(labelAlpha.get() * shown);
                    iconNode.setOpacity(minimizedSelected ? 1 : shown);
                    if (badge != null) {
                        badge.setOpacity(minimizedSelected ? 1 : shown);
                        if (badgeAtLabel) {
                            IconButton.layoutBadge(badge, label);
                        }
                    }
                    if (row > 0) {
                        layOutRow(this);
                    }
                }

                @Override
                public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
                    if (attribute == AccessibleAttribute.SELECTED) {
                        return getPseudoClassStates().contains(SELECTED);
                    }
                    return super.queryAccessibleAttribute(attribute, parameters);
                }

                @Override
                public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
                    if (!Gestures.fire(this, action)) {
                        super.executeAccessibleAction(action, parameters);
                    }
                }
            };
            button.getStyleClass().add("tab");
            button.setId("tab-" + text.toLowerCase());
            button.setAccessibleRole(AccessibleRole.TAB_ITEM);
            button.setAccessibleText(text);
            labelAlpha.addListener(obs -> button.requestLayout());
            labelSize.addListener(obs -> button.requestLayout());
            badgeText.addListener((obs, old, value) -> {
                pill.getChildren().remove(badge);
                button.getChildren().remove(badge);
                badge = value == null ? null : IconButton.createBadge(value);
                placeBadge();
                button.setAccessibleText(IconButton.getTextWithBadge(text, value));
            });
        }

        // The tab bar at the top of the iPad hides the icon and the pill. There the badge sits beside the label at the
        // top trailing corner, set by the chrome.
        void setBadgeAtLabel(boolean value) {
            if (value != badgeAtLabel) {
                badgeAtLabel = value;
                placeBadge();
            }
        }

        private void placeBadge() {
            var parent = badgeAtLabel ? button : pill;
            if (badge != null && badge.getParent() != parent) {
                (badgeAtLabel ? pill : button).getChildren().remove(badge);
                parent.getChildren().add(badge);
                // an unmanaged child does not request a layout
                parent.requestLayout();
            }
        }

        /**
         * The text of the tab
         */
        public String getText() {
            return text;
        }

        /**
         * The icon of the tab, null for none
         */
        public Icon getIcon() {
            return icon;
        }

        /**
         * The badge of the tab in the tab bar or on the rail. Null shows no badge, an empty string shows a dot, and any
         * other value is shown as text, such as a count formatted by the app.
         * <p>
         * Similar to UITabBarItem.badgeValue in UIKit and to BadgedBox in Compose.
         */
        public StringProperty badgeProperty() {
            return badgeText;
        }

        public String getBadge() {
            return badgeText.get();
        }

        public void setBadge(String value) {
            badgeText.set(value);
        }

        /**
         * Whether the tab is disabled. Taps do nothing, but {@link Shell#select} still shows the tab.
         * <p>
         * Similar to UITabBarItem.isEnabled in UIKit and to NavigationBarItem(enabled = false) in Compose.
         */
        public BooleanProperty disableProperty() {
            return button.disableProperty();
        }

        public boolean isDisable() {
            return button.isDisable();
        }

        public void setDisable(boolean value) {
            button.setDisable(value);
        }

        /**
         * Whether the tab is disabled, either by {@link #disableProperty()} or because the shell is disabled. This
         * matches Tab and TabPane in JavaFX.
         */
        public ReadOnlyBooleanProperty disabledProperty() {
            return button.disabledProperty();
        }

        public boolean isDisabled() {
            return button.isDisabled();
        }

        // see TabBarScrollBehavior. The other tabs are out of reach while the bar minimizes and gone once it has.
        void setMinimizeProgress(double progress, boolean selected) {
            minimized = progress;
            minimizedSelected = selected;
            button.setMouseTransparent(!selected && progress > 0);
            button.setVisible(selected || progress < 1);
            button.requestLayout();
        }

        // From 0, the icon above the label, to 1, the icon and then the label in the form of the row
        void setRowProgress(double progress, TabRowStyle form) {
            if (progress != row || form != rowForm) {
                row = progress;
                rowForm = form;
                button.pseudoClassStateChanged(ICON_START, progress >= 0.5);
                button.requestLayout();
            }
        }

        // [px] from the start of the item to the end of the indicator of a rail row
        double computeRowWidth() {
            return TabRowStyle.RAIL.start + computeRowIndicatorWidth(TabRowStyle.RAIL);
        }

        private double computeRowIndicatorWidth(TabRowStyle form) {
            return button.snapSizeX(ROW_PADDING + iconNode.prefWidth(-1) + form.gap + rowLabel.prefWidth(-1) + ROW_PADDING);
        }

        // The places in the column are computed for the collapsed width of the item, so the indicator stays at the
        // start as the rail widens. The indicator and the icon move. The single label fades out and back in, and
        // switches its style and place halfway (NavigationItem.kt:488-499 and placeAnimatedLabelAndIcon, androidx-main
        // 0fdef378).
        private void layOutRow(VBox button) {
            double p = row;
            var form = rowForm;
            double dx = (Math.max(button.minWidth(-1), button.prefWidth(-1)) - button.getWidth()) / 2;
            double indicator = form.fills ? button.getWidth() : computeRowIndicatorWidth(form);
            double start = form.centered ? (button.getWidth() - indicator) / 2 : form.start;
            double top = form.centered ? (button.getHeight() - form.height) / 2 : 0;
            pill.resizeRelocate(MathUtils.lerp(pill.getLayoutX() + dx, start, p),
                    MathUtils.lerp(pill.getLayoutY() + pill.getTranslateY(), top, p),
                    MathUtils.lerp(pill.getWidth(), indicator, p), MathUtils.lerp(pill.getHeight(), form.height, p));
            pill.setTranslateY(0);
            double width = label.prefWidth(-1);
            double height = label.prefHeight(width);
            if (p < 0.5) {
                label.relocate(label.getLayoutX() + dx, label.getLayoutY());
            } else {
                label.setTranslateY(0);
                double x = (ROW_PADDING + iconNode.prefWidth(-1) + form.gap - start * (1 - p)) * p;
                label.resizeRelocate(start + x, (button.getHeight() - height) / 2, width, height);
            }
            label.setOpacity(4 * (p - 0.5) * (p - 0.5) * (p < 0.5 ? label.getOpacity() : 1));
            // a row at rest, also where the minimized tab bar had faded the icon
            if (p == 1) {
                iconNode.setOpacity(1);
                if (badge != null) {
                    badge.setOpacity(1);
                }
            }
        }

        // Uses the springs of the scheme. The Views scheme uses the 100 ms tween that Compose had before the springs
        // (from memory).
        void showLabel(boolean shown, boolean moves, Spring alpha, Spring size) {
            double target = shown ? 1 : 0;
            labelMotion.stop();
            if (!moves) {
                labelAlpha.set(target);
                labelSize.set(target);
                return;
            }
            if (labelAlpha.get() == target && labelSize.get() == target) {
                return;
            }
            labelMotion.getKeyFrames().setAll(
                    new KeyFrame(alpha != null ? Motion.computeDuration(alpha) : Motion.SHORT,
                            new KeyValue(labelAlpha, target, Motion.createCurve(alpha, Motion.STANDARD))),
                    new KeyFrame(size != null ? Motion.computeDuration(size) : Motion.SHORT,
                            new KeyValue(labelSize, target, Motion.createCurve(size, Motion.STANDARD))));
            labelMotion.playFromStart();
        }

        final String text;
        // null for none
        final Icon icon;
        final Function<Tab, Page> root;
        // empty until the first select creates the root
        final Deque<Page> stack = new ArrayDeque<>();
        final VBox button;
        private final StackPane pill;
        private final Node iconNode;
        private final Label label;
        private final Label rowLabel;
        // 1 for a label that shows and its icon above it, 0 for a hidden one and its icon in the middle
        private final DoubleProperty labelAlpha = new SimpleDoubleProperty(1);
        private final DoubleProperty labelSize = new SimpleDoubleProperty(1);
        private final Timeline labelMotion = new Timeline();
        private double minimized;
        private boolean minimizedSelected;
        // see arrange
        private double row;
        private TabRowStyle rowForm = TabRowStyle.RAIL;
        private final StringProperty badgeText = new SimpleStringProperty(this, "badge");
        private Label badge;
        // see setBadgeAtLabel
        private boolean badgeAtLabel;

    }

    private final StackPane pages = new StackPane() {
        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            if (lifted != null) {
                setLift(lifted, lifted.getTranslateY());
            }
        }
    };
    // the view of the page that the search on iOS moved up, see lift
    private Node lifted;
    private final Chrome chrome;
    // darkens the page under a slide on iOS
    private final Region pageDim = new Region();
    private final List<Tab> tabs = new ArrayList<>();
    // from Shell(Page), whose one tab never shows
    private boolean stackOnly;
    private final ReadOnlyObjectWrapper<Page> currentPage = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Tab> selectedTab = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyBooleanWrapper compactHeight = new ReadOnlyBooleanWrapper();
    private boolean railHeightCompact;
    private final ReadOnlyObjectWrapper<WidthClass> widthClass = new ReadOnlyObjectWrapper<>(WidthClass.COMPACT);
    private final InvalidationListener sceneResized = obs -> updateSizeClasses();
    // while updateSizeClasses sets the size classes, see styleInLayout
    private boolean beforePulse;
    // the chrome changed before the pulse, see applyChrome
    private boolean padOnResize;
    private final EventHandler<KeyEvent> backKey = this::onKeyReleased;
    private final EventHandler<KeyEvent> popupKey = this::onPopupKey;
    private final ListChangeListener<Window> popups = this::onWindowsChanged;
    private final InvalidationListener windowChanged = obs -> updateShowingPage();
    private boolean watchingPopups;
    private boolean onWindow;
    // the scene left its window, see hidePageWithoutWindow
    private boolean hiddenWithoutWindow;
    // the scene whose window left, which dropped its styles
    private Scene windowlessScene;
    // the page that got onShow without onHide
    private Page showingPage;
    private final ChangeListener<Node> focus = (obs, old, owner) -> onFocusOwner();
    private final ChangeListener<Object> barsChanged = this::onBarsChanged;
    private final InvalidationListener behaviorChanged = obs -> applyChrome();
    private final InvalidationListener systemChanged = obs -> setShownPage(getCurrentPage());
    private final ObjectProperty<Insets> safeArea = new SimpleObjectProperty<>();
    private final BooleanProperty alwaysShowTabLabels = new SimpleBooleanProperty(this, "alwaysShowTabLabels", true);
    private final BooleanProperty tabBarMinimizesOnScroll = new SimpleBooleanProperty(this, "tabBarMinimizesOnScroll");
    private final BooleanProperty sidebarExpanded = new SimpleBooleanProperty(this, "sidebarExpanded");
    private final BooleanProperty sidebarExpandable = new SimpleBooleanProperty(this, "sidebarExpandable", true);
    private final ObjectProperty<OrientationLock> orientationLock = new SimpleObjectProperty<>(this, "orientationLock", OrientationLock.ANY) {
        @Override
        public void set(OrientationLock value) {
            super.set(Objects.requireNonNull(value));
        }
    };
    private final BooleanProperty keepScreenOn = new SimpleBooleanProperty(this, "keepScreenOn");
    private final TabBarScrollBehavior tabBarScrollBehavior;
    private final ObjectBinding<Insets> appliedSafeArea = Bindings.createObjectBinding(
            () -> safeArea.get() != null ? safeArea.get() : MobileTheme.getSystemSafeArea(), safeArea, MobileTheme.systemSafeAreaProperty());
    // The listener in the root asks for the pulse. This is a change listener, because an invalidation listener only
    // fires again after a read, and maybe nothing else reads the overlap of the root.
    private final ChangeListener<Number> keyboardChanged = (obs, old, overlap) -> this.keyboardRoot.addKeyboardShell(this);
    // of the frame while the keyboard stays, see pan
    private final Timeline panMotion = new Timeline();
    // [px] the translateY that the frame has or is moving to
    private double panTo;
    // the keyboard is up over a page without a scroller. It covers the page (iOS), or Android pans at its full height,
    // see applyKeyboard
    private boolean keyboardCovers;
    // [px] how far each tiled pane scrolled before the pages padded, see holdScrolls
    private final Map<ScrollPane, Double> heldScrolls = new IdentityHashMap<>();
    // [px] position of a press beside the controls while a text field of the page has the focus, see onPageReleased
    private Point2D fieldPress;
    // null without one, the shell then has no keyboard
    private MobileRoot keyboardRoot;
    private Tab current;
    private VBox shownView;
    private final Map<Page, VBox> views = new IdentityHashMap<>();
    // arrived and not yet removed, so that onRemoved runs once
    private final Set<Page> arrived = Collections.newSetFromMap(new IdentityHashMap<>());
    // the sheets of showSheet until they close, from the lowest
    private final List<ModalSheet> sheets = new ArrayList<>();
    private final ReadOnlyBooleanWrapper sheetShowing = new ReadOnlyBooleanWrapper();
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);
    private final StyleableObjectProperty<MobileTheme.AndroidMotion> scheme = Motion.createSchemeProperty(this, SCHEME);
    private NavigationDrawer drawer;
    private final ReadOnlyBooleanWrapper drawerShowing = new ReadOnlyBooleanWrapper();
    private final BooleanProperty drawerTileable = new SimpleBooleanProperty(this, "drawerTileable", true);
    private final ReadOnlyBooleanWrapper drawerTiled = new ReadOnlyBooleanWrapper(this, "drawerTiled");
    // [px] the width that the size classes follow
    private double classWidth;
    // whether a width was followed after the stylesheet set the platform, see updateWidthClass
    private boolean widthFollowed;
    private final ChangeListener<Boolean> drawerChanged = (obs, old, showing) -> drawerShowing.set(showing);
    // whether the items of the drawer are on the rail, see updateRailItems
    private boolean drawerOnRail;
    private final Map<NavigationDrawer.Item, Tab> drawerTabs = new LinkedHashMap<>();
    private final InvalidationListener drawerSelected = obs -> updateDrawerTabSelection();
    private final InvalidationListener drawerItemsChanged = obs -> {
        if (drawerOnRail) {
            updateRailItems();
            applyChrome();
        }
    };
    private final ReadOnlyBooleanWrapper chromeVisible = new ReadOnlyBooleanWrapper(true);
    private Point2D drawerStart;
    private boolean drawerSwiping;
    private Animation pageMotion;
    private Runnable pageMotionEnd;
    private Point2D edgeStart;
    // the page that an edge swipe uncovers, null while there is none
    private VBox edgeUnder;
    private double edgeOrigin;
    // of the press
    private long edgeNanos;
    private final DragVelocity edgeFinger = new DragVelocity(Orientation.HORIZONTAL);
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    // the label of a tab beside the icon, in the style of the expanded rail, see Tab.setRowProgress
    private static final PseudoClass ICON_START = PseudoClass.getPseudoClass("icon-start");
    // [px] 16 dp beside icon and label in the indicator of a row, same as $sidebar-pill-padding in the scss for the
    // sidebar of the iPad
    private static final double ROW_PADDING = 16;
    private static final PseudoClass COMPACT = PseudoClass.getPseudoClass("compact-height");
    private static final PseudoClass MEDIUM = PseudoClass.getPseudoClass("medium");
    private static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");
    static final PseudoClass GROUPED = PseudoClass.getPseudoClass("grouped");
    // the tabs in the tab bar at the top of the iPad, see isTabBarOnTop
    private static final PseudoClass TOP_TABS = PseudoClass.getPseudoClass("top-tabs");
    // below this a phone is in landscape
    private static final double COMPACT_HEIGHT = 520;
    // Compose's compact height class, where NavigationSuiteScaffold shows the short navigation bar in place of the rail
    // (WindowSizeClass.HeightSizeClasses, NavigationSuiteScaffold.kt:1168-1180, androidx-main 0fdef378)
    static final double RAIL_HEIGHT = 480;
    // in scene px, which are points on iOS and dp on Android
    static final double MEDIUM_WIDTH = 600;
    private static final double EXPANDED_WIDTH = 840;
    // the tab sidebar of the iPad shows from 1061 pt
    private static final double SIDEBAR_WIDTH = 1061;
    // the split view of the iPad tiles from 770 pt, measured 2026-10-14
    private static final double SPLIT_WIDTH = 770;
    // from Apple's size classes, only a Plus or Max iPhone is regular width in landscape, from 896 pt
    private static final double PHONE_SPLIT_WIDTH = 896;
    // The tab bar of the iPad is at the top from 690 pt, the smallest window width measured at the regular size class.
    // 655 pt measured compact, and the widths between are not measured.
    private static final double TOP_TAB_BAR_WIDTH = 690;
    // the show button in the top bar of a first page while the tab sidebar is hidden
    private static final String SIDEBAR_BUTTON = "sidebar-button";

    // the page underneath moves 30 % of the way on iOS
    private static final double PARALLAX = 0.30;
    private static final double PAGE_PRECISION = 0.001;
    // The edge swipe of UIKit starts within about 20 pt of the edge and goes back when the page would coast past half.
    // The drag of DrawerLayout in the Views scheme starts within 20 dp.
    private static final double EDGE_WIDTH = 20;
    private static final double EDGE_PROJECTION_SECONDS = 0.15;
    // [px/s] a faster flick would only shorten the spring to nothing
    private static final double MAX_EDGE_VELOCITY = 5000;
    // Material's shared axis moves the pages only 30 dp, and fade through grows the new tab from 92 %
    private static final double AXIS_SLIDE = 30;
    private static final double FADE_THROUGH_SCALE = 0.92;
    // between the keyboard and what sits on it, such as the buttons of a sheet or the focused field
    static final double KEYBOARD_GAP = 16;
    // the window on Android 13 was up within 250 ms
    private static final Duration PAN = Duration.millis(250);

    private static final CssMetaData<Shell, Motion.Style> MOTION = Motion.createStyleMetaData(shell -> shell.motion);
    private static final CssMetaData<Shell, MobileTheme.AndroidMotion> SCHEME = Motion.createSchemeMetaData(shell -> shell.scheme);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(StackPane.getClassCssMetaData(),
            MOTION, SCHEME);

}

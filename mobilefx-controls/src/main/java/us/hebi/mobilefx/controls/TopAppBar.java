package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.TextBoundsType;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The bar at the top of a page. It shows an optional navigation button, the title, buttons for actions, and an overflow
 * menu. {@link #setContextual} turns it into a selection bar ("3 selected") in the accent color.
 * <p>
 * The title can also be shown in a larger size, see {@link TitleSize}. A medium or large title sits on top of the
 * scrolling content of the page and collapses into the bar as the page scrolls. A {@link SearchBar} replaces the title
 * on Android and sits below the large title on iOS.
 * <p>
 * A large title and a search bar below it have to scroll together with the page. The effect depends on the scroller:
 * <ul>
 * <li>ScrollPane: the content moves into a VBox below the title. The VBox stays the content of the ScrollPane until the
 * page uses another scroller.</li>
 * <li>ListView: the title and the search bar become the header of the list</li>
 * <li>ListView inside a {@link PullToRefresh}: not supported, so the title stays in the bar</li>
 * </ul>
 * <p>
 * Similar to UINavigationBar in UIKit and to the top app bars in Material 3.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TopAppBar extends HBox {

    /**
     * The size of the title:
     * <ul>
     * <li>SMALL: the title is in the bar</li>
     * <li>MEDIUM and LARGE: the title is below the bar until the page scrolls. On Android these are the medium and
     * large top app bars of Material 3. On iOS both are the large title of UINavigationBar, which only has one
     * size.</li>
     * </ul>
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum TitleSize {SMALL, MEDIUM, LARGE}

    /**
     * How the bar reacts to scrolling, as in Material 3. On iOS the bar always stays in place.
     * <ul>
     * <li>PINNED: the bar stays in place</li>
     * <li>ENTER_ALWAYS: the bar moves off the screen with the finger as the page scrolls down, and comes back with the
     * finger on any scroll up. At rest the bar is either completely shown or completely hidden, whichever is closer. If
     * the end of the page stops a fling, the bar continues with the remaining speed first.</li>
     * </ul>
     * <p>
     * Similar to enterAlwaysScrollBehavior in Compose.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, ENTER_ALWAYS}

    public TopAppBar() {
        getStyleClass().add("top-app-bar");
        this.title.getStyleClass().addAll("title", TextRole.BAR_TITLE.getStyleClass());
        largeTitleText.textProperty().bind(this.title.textProperty());
        // screen readers read the title as a heading, as in UINavigationBar. Compose has no heading here
        // (docs/limitations.md).
        this.title.setAccessibleRoleDescription(HEADING);
        largeTitleText.setAccessibleRoleDescription(HEADING);
        column.getStyleClass().add("large-title-content");
        titleSize.addListener(obs -> {
            applyTitleSize();
            markTitleBelow();
            if (enterScroll != null) {
                updateScrolled();
            }
        });
        scrollBehavior.addListener(obs -> {
            setHeightOffset(heightOffset);
            installBarSnap();
        });
        applyTitleSize();
        navigationButton.addListener(obs -> updateNavigation());
        actionButtons.addListener((ListChangeListener<Node>) change -> updateActions());
        overflowItems.addListener((ListChangeListener<MenuItem>) change -> updateActions());
        maxActions.addListener(obs -> requestLayout());
        searchSlot.getStyleClass().add("search-slot");
        search.addListener(obs -> placeSearch());
        largeTitle.localToSceneTransformProperty().addListener(obs -> updateTitle());
        largeTitle.heightProperty().addListener(obs -> updateTitle());
        this.title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(this.title, Priority.ALWAYS);
        this.title.alignmentProperty().addListener(obs -> requestLayout());
        this.title.graphicProperty().addListener(obs -> {
            updateTitle();
            markTitleBelow();
        });
        this.title.textProperty().addListener(obs -> markTitleBelow());
        subtitle.getStyleClass().addAll("subtitle", TextRole.BAR_SUBTITLE.getStyleClass());
        largeSubtitleText.getStyleClass().add("subtitle");
        largeSubtitleText.textProperty().bind(subtitle.textProperty());
        subtitle.setManaged(false);
        subtitle.setMouseTransparent(true);
        subtitle.textProperty().addListener(obs -> {
            updateTitle();
            requestLayout();
        });
        navigationIcon.getStyleClass().add("navigation");
        actions.getStyleClass().add("actions");
        // the title truncates, and the buttons keep their size
        navigationIcon.setMinWidth(Region.USE_PREF_SIZE);
        actions.setMinWidth(Region.USE_PREF_SIZE);
        // centers the buttons if the bar is taller, e.g., 48 dp buttons in the 64 dp bar of Material
        actions.setAlignment(Pos.CENTER_RIGHT);
        scrolledContainer.getStyleClass().add("scrolled-container");
        scrolledContainer.setManaged(false);
        scrolledContainer.setMouseTransparent(true);
        scrolledContainer.setOpacity(0);
        getChildren().addAll(scrolledContainer, navigationIcon, this.title, subtitle, actions);
        edgeFade.getStyleClass().add("top-edge-fade");
        edgeFade.setManaged(false);
        edgeFade.setMouseTransparent(true);
    }

    public TopAppBar(String title) {
        this();
        setTitle(title);
    }

    /**
     * The button at the left of the bar, usually back or close. Null for none. The contextual bar shows a close button
     * instead.
     */
    public final ObjectProperty<Node> navigationIconProperty() {
        return navigationButton;
    }

    public final Node getNavigationIcon() {
        return navigationButton.get();
    }

    public final void setNavigationIcon(Node button) {
        navigationButton.set(button);
    }

    // the contextual bar replaces the navigation button with a close button, and the button returns afterward
    private void updateNavigation() {
        var button = contextual ? getCloseButton() : getNavigationIcon();
        if (button == null) {
            navigationIcon.getChildren().clear();
        } else {
            navigationIcon.getChildren().setAll(button);
        }
        markSearchNeighbors();
    }

    private IconButton getCloseButton() {
        if (close == null) {
            close = new IconButton(Icons.CLOSE, this::closeContextual);
        }
        return close;
    }

    // the action of the close button, also called for back while the bar is contextual
    boolean closeContextual() {
        if (!contextual) {
            return false;
        }
        setContextual(false);
        if (getOnContextualClose() != null) {
            getOnContextualClose().handle(new ActionEvent(this, null));
        }
        return true;
    }

    /**
     * The buttons at the right of the bar. On iOS the shell adds the button for the FAB of the page after them, unless
     * the page has a bottom bar.
     * <p>
     * If there are more buttons than {@link #maxActionsProperty()} or if the bar is too narrow, the last ones move into
     * the overflow menu. This works for an {@link IconButton}, and for a ToggleButton or Button with a text. Any other
     * node stays in the bar, and so does a {@link #setPinned pinned} button.
     * <p>
     * Similar to AppBarRow in Compose and to the bar button items in UIKit.
     */
    public final ObservableList<Node> getActions() {
        return actionButtons;
    }

    /**
     * Keeps an action in the bar, so it never moves into the overflow menu. Off by default. Similar to the fixed bar
     * button groups in UIKit.
     */
    public static void setPinned(Node action, boolean pinned) {
        if (pinned) {
            action.getProperties().put(PINNED, true);
        } else {
            action.getProperties().remove(PINNED);
        }
        if (action.getParent() != null) {
            action.getParent().requestLayout();
        }
    }

    public static boolean isPinned(Node action) {
        return Boolean.TRUE.equals(action.getProperties().get(PINNED));
    }

    // the FAB of the page as the last action on iOS, set by the shell
    void setFabAction(Node button) {
        fabAction = button;
        updateActions();
    }

    /**
     * The maximum number of actions in the bar. The remaining ones move into the overflow menu. Unlimited by default.
     * Similar to maxItemCount in Compose.
     */
    public final IntegerProperty maxActionsProperty() {
        return maxActions;
    }

    public final int getMaxActions() {
        return maxActions.get();
    }

    public final void setMaxActions(int value) {
        maxActions.set(value);
    }

    /**
     * Items that are always in the overflow menu. They show below the actions that moved into the menu. Similar to
     * additionalOverflowItems in UIKit.
     */
    public final ObservableList<MenuItem> getOverflowItems() {
        return overflowItems;
    }

    private MenuButton getOverflowButton() {
        if (overflow == null) {
            overflow = new MenuButton();
            overflow.getStyleClass().addAll("button-icon", "overflow");
            Icons.bindOverflowButton(overflow);
        }
        return overflow;
    }

    // Adds the actions, the overflow button if there are actions or items, and the action of the FAB. The layout only
    // shows and hides these nodes, so all of them are styled in the CSS pass before the layout.
    private void updateActions() {
        // an action that was removed while it was in the menu becomes visible again
        for (Node action : overflowed) {
            if (!actionButtons.contains(action)) {
                Nodes.setShown(action, true);
            }
        }
        overflowed.retainAll(actionButtons);
        menuItems.keySet().retainAll(actionButtons);
        var children = new ArrayList<Node>(actionButtons);
        if (!actionButtons.isEmpty() || !overflowItems.isEmpty()) {
            children.add(getOverflowButton());
        }
        if (fabAction != null) {
            children.add(fabAction);
        }
        if (!actions.getChildren().equals(children)) {
            actions.getChildren().setAll(children);
        }
        updateOverflowMenu();
        markSearchNeighbors();
    }

    // Shows the overflow button if the menu has items. The menu is only changed if the items differ, so an open menu
    // stays open.
    private void updateOverflowMenu() {
        var items = new ArrayList<MenuItem>();
        for (Node action : overflowed) {
            items.add(menuItems.computeIfAbsent(action, ActionMenuItems::of));
        }
        if (!items.isEmpty() && !overflowItems.isEmpty()) {
            items.add(overflowSeparator);
        }
        items.addAll(overflowItems);
        if (overflow != null) {
            if (!overflow.getItems().equals(items)) {
                overflow.getItems().setAll(items);
            }
            Nodes.setShown(overflow, !items.isEmpty());
        }
    }

    // Moves actions into the overflow menu, starting with the last one. Pinned actions and nodes without a menu item
    // stay. This happens for actions beyond maxActions, and if the bar does not have enough room next to the
    // navigation button and the min width of the title. The result only depends on the widths of the buttons, so
    // another layout does not change it.
    private void fitActions() {
        var out = new ArrayList<Node>();
        int shown = actionButtons.size();
        for (int i = actionButtons.size() - 1; i >= 0 && shown > Math.max(0, getMaxActions()); i--) {
            if (canOverflow(actionButtons.get(i))) {
                out.add(actionButtons.get(i));
                shown--;
            }
        }
        double room = getWidth() - snappedLeftInset() - snappedRightInset() - snapSizeX(navigationIcon.prefWidth(-1))
                - TITLE_MIN_WIDTH - 2 * getSpacing() - actions.snappedLeftInset() - actions.snappedRightInset();
        if (!Double.isNaN(tabLeft)) {
            double navigationWidth = snapSizeX(navigationIcon.prefWidth(-1));
            // the navigation button and the actions are on the same side of the tab bar
            boolean together = navigationBeyondTabs != actionsBeforeTabs;
            room = Math.min(room, (actionsBeforeTabs ? tabLeft - snappedLeftInset() : getWidth() - snappedRightInset() - tabRight)
                    - getSpacing() - (together && navigationWidth > 0 ? navigationWidth + getSpacing() : 0)
                    - actions.snappedLeftInset() - actions.snappedRightInset());
        }
        for (int i = actionButtons.size() - 1; i >= 0 && getWidth() > 0 && computeActionsWidth(out) > room; i--) {
            if (!out.contains(actionButtons.get(i)) && canOverflow(actionButtons.get(i))) {
                out.add(actionButtons.get(i));
            }
        }
        var overflowed = new ArrayList<>(actionButtons);
        overflowed.retainAll(out);
        if (!overflowed.equals(this.overflowed)) {
            for (Node action : this.overflowed) {
                Nodes.setShown(action, true);
            }
            for (Node action : overflowed) {
                Nodes.setShown(action, false);
            }
            this.overflowed = overflowed;
            updateOverflowMenu();
        }
    }

    private boolean canOverflow(Node action) {
        return !isPinned(action) && menuItems.computeIfAbsent(action, ActionMenuItems::of) != null;
    }

    // [px] of the visible buttons, the overflow button, and the action of the FAB, without the insets of the actions
    private double computeActionsWidth(List<Node> out) {
        double width = 0;
        int count = 0;
        for (Node action : actionButtons) {
            if (!out.contains(action)) {
                width += computeWidth(action);
                count++;
            }
        }
        if (!out.isEmpty() || !overflowItems.isEmpty()) {
            width += computeOverflowWidth();
            count++;
        }
        // Android hides the iOS button of the FAB
        if (fabAction != null && fabAction.isManaged()) {
            width += computeWidth(fabAction);
            count++;
        }
        return width + Math.max(0, count - 1) * actions.getSpacing();
    }

    // the overflow button is in the bar and styled even while it is hidden
    private double computeOverflowWidth() {
        return computeWidth(getOverflowButton());
    }

    // the same width as in the layout of HBox, e.g., the 48 px touch target of an icon button around a smaller icon
    private double computeWidth(Node node) {
        return snapSizeX(Math.max(node.minWidth(-1), node.prefWidth(-1)));
    }

    /**
     * The title of the page. A medium or large title shows the same text. Empty by default.
     */
    public final StringProperty titleProperty() {
        return title.textProperty();
    }

    public final String getTitle() {
        return title.getText();
    }

    public final void setTitle(String text) {
        title.setText(text);
    }

    /**
     * A node in the title of the bar. It is placed before the text, or replaces the title if the text is empty.
     * <p>
     * With a medium or large title, the bar always shows only this node. The large title only shows the text, and the
     * area for it stays blank if the text is empty. The contextual bar only shows the text, like the select mode of the
     * Files app.
     * <p>
     * Similar to titleView in UIKit and to the title slot of the app bars in Compose and Flutter.
     */
    public final ObjectProperty<Node> titleGraphicProperty() {
        return title.graphicProperty();
    }

    public final Node getTitleGraphic() {
        return title.getGraphic();
    }

    public final void setTitleGraphic(Node graphic) {
        title.setGraphic(graphic);
    }

    /**
     * A line below the title. Null or empty for none. On iOS this makes the title in the bar smaller. If there
     * is a {@link #titleGraphicProperty() title graphic}, the subtitle starts below the text and not below the graphic.
     * <p>
     * A medium or large title also shows the subtitle and gets taller. In that case, the bar does not show the subtitle
     * next to a title graphic. The contextual bar never shows it.
     * <p>
     * Similar to the subtitle of UINavigationItem in UIKit and of the top app bars in Compose.
     */
    public final StringProperty subtitleProperty() {
        return subtitle.textProperty();
    }

    public final String getSubtitle() {
        return subtitle.getText();
    }

    public final void setSubtitle(String text) {
        subtitle.setText(text);
    }

    /**
     * The size of the title. A change takes effect the next time the page shows. MEDIUM and LARGE only work if the
     * {@link Page#scrollerProperty() scroller} of the page is a ScrollPane, a {@link PullToRefresh} with a ScrollPane,
     * or a ListView.
     * <p>
     * The content of a ScrollPane is then wrapped in a VBox ("large-title-content") below the title. This also applies
     * to content that is set later.
     */
    public final ObjectProperty<TitleSize> titleSizeProperty() {
        return titleSize;
    }

    public final TitleSize getTitleSize() {
        return titleSize.get();
    }

    public final void setTitleSize(TitleSize size) {
        titleSize.set(size);
    }

    /**
     * The search bar of the page, null for none. The position depends on the platform:
     * <ul>
     * <li>Android: in the bar between the navigation button and the actions. It replaces the title, including a medium
     * or large one. The contextual bar hides the search bar.</li>
     * <li>iOS: below the medium or large title. It scrolls away together with the title, and both snap at rest. It
     * stays visible in the contextual bar, as in the edit mode of UIKit. With a small title the search bar is not
     * shown.</li>
     * </ul>
     * <p>
     * On iOS this needs the same kinds of scrollers as {@link #titleSizeProperty()}.
     * <p>
     * Similar to AppBarWithSearch in Compose, and in UIKit to the searchController of UINavigationItem with
     * hidesSearchBarWhenScrolling.
     */
    public final ObjectProperty<SearchBar> searchProperty() {
        return search;
    }

    public final SearchBar getSearch() {
        return search.get();
    }

    public final void setSearch(SearchBar bar) {
        search.set(bar);
    }

    // Android: in the bar, as AppBarWithSearch in Compose. iOS: below the large title in the column.
    private void placeSearch() {
        var bar = getSearch();
        if (placed != null && placed != bar) {
            int at = getChildren().indexOf(placed);
            if (at >= 0) {
                getChildren().set(at, title);
            }
            searchSlot.getChildren().clear();
            placed.pseudoClassStateChanged(AFTER_NAVIGATION, false);
            placed.pseudoClassStateChanged(BEFORE_ACTIONS, false);
        }
        placed = bar;
        markSearchNeighbors();
        if (bar != null) {
            HBox.setHgrow(bar, Priority.ALWAYS);
            int at = getChildren().indexOf(isSearchShownInBar() ? title : bar);
            if (at >= 0) {
                getChildren().set(at, isSearchShownInBar() ? bar : title);
            }
            if (isSearchInBar()) {
                searchSlot.getChildren().clear();
            } else {
                searchSlot.getChildren().setAll(bar);
            }
        }
        largeTitle.setManaged(getTitleSize() != TitleSize.SMALL && !isSearchInBar() && !transparent);
        updateTitle();
        // the shell also calls this in every chrome pass, so it must not cause a layout if nothing has changed
        if (isLargeTitleInScroller()) {
            var stacked = createColumnChildren(scroll != null ? column.getChildren().getLast() : null);
            if (!column.getChildren().equals(stacked)) {
                column.getChildren().setAll(stacked);
            }
        }
    }

    // AppBarWithSearch in Compose pads the search bar with SearchBarAsTopBarPadding next to the navigation icon and the
    // actions. Without a neighbor it uses the padding of the bar.
    private void markSearchNeighbors() {
        var bar = getSearch();
        if (bar != null) {
            bar.pseudoClassStateChanged(AFTER_NAVIGATION, isSearchShownInBar() && getNavigationIcon() != null);
            bar.pseudoClassStateChanged(BEFORE_ACTIONS, isSearchShownInBar() && !actions.getChildren().isEmpty());
        }
    }

    private boolean isSearchInBar() {
        return material && getSearch() != null;
    }

    // The contextual bar of Material shows the title in place of the search bar. The large title stays hidden.
    private boolean isSearchShownInBar() {
        return isSearchInBar() && !contextual;
    }

    // the large title, the search bar of iOS, and the content of the page (null for the header of a list)
    private List<Node> createColumnChildren(Node content) {
        var stacked = new ArrayList<Node>(List.of(largeTitle));
        if (!searchSlot.getChildren().isEmpty()) {
            stacked.add(searchSlot);
        }
        if (content != null) {
            stacked.add(content);
        }
        return stacked;
    }

    /**
     * How the bar reacts to scrolling. ENTER_ALWAYS only works if the {@link Page#scrollerProperty() scroller} of the
     * page is a ScrollPane with the skin of the theme, or a {@link PullToRefresh} with one. The default is PINNED.
     */
    public final ObjectProperty<ScrollBehavior> scrollBehaviorProperty() {
        return scrollBehavior;
    }

    public final ScrollBehavior getScrollBehavior() {
        return scrollBehavior.get();
    }

    public final void setScrollBehavior(ScrollBehavior behavior) {
        scrollBehavior.set(behavior);
    }

    // The ScrollPane that ENTER_ALWAYS and :scrolled follow. The shell sets it once.
    void setEnterScroll(ScrollPane scroll) {
        if (enterScroll != null) {
            return;
        }
        enterScroll = scroll;
        scrollOffset = Scrolling.getVerticalOffset(scroll);
        scroll.vvalueProperty().addListener(obs -> {
            // scrolling moves the bar again, so the animations of the bar stop
            barFling.stop();
            barSnap.stop();
            double down = Scrolling.getVerticalOffset(scroll) - scrollOffset;
            scrollOffset += down;
            setHeightOffset(heightOffset - down);
            updateScrolled();
        });
        // a new scroll range changes the offset in pixels without a scroll
        scroll.viewportBoundsProperty().addListener(obs -> {
            scrollOffset = Scrolling.getVerticalOffset(scroll);
            setHeightOffset(heightOffset);
            updateScrolled();
        });
        installBarSnap();
        updateScrolled();
    }

    // The scrolled container color of Material. The small bar in Compose uses it once more than 1 % of the row covers
    // the content. The medium and large bars blend the color as the title collapses, see blend.
    private void updateScrolled() {
        double row = Math.max(0, getHeight() - snappedTopInset());
        pseudoClassStateChanged(SCROLLED, getTitleSize() == TitleSize.SMALL
                && Scrolling.getVerticalOffset(enterScroll) > SCROLLED_FRACTION * row);
    }

    // Only for a bar that snaps at rest. Installing it for every page would replace the direction of a ScrollPane that
    // may scroll sideways (FingerScroller.switchDirection).
    private void installBarSnap() {
        if (enterScroll != null && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS) {
            FingerScroller.install(enterScroll).setSnap(this::computeRestOffset, this::getHeight).onEdgeFling(this::settle);
        }
    }

    // settleAppBar in Compose, for a fling that was stopped by the end of the page. Only the bar continues, with the
    // remaining speed on the fling spline of Android. It snaps from the position where the fling ends.
    void settle(double velocity) {
        if (!isPartWay()) {
            return;
        }
        double way = -Motion.SCROLL_SPLINE.computeDistance(velocity);
        if (Math.abs(velocity) <= 1 || way == 0) {
            snapBar();
        } else if (!Motion.isAnimated(this)) {
            setHeightOffset(heightOffset + way);
            snapBar();
        } else {
            barFling.start(way);
        }
    }

    // moves only the bar to the closer end, while computeRestOffset() also moves the content
    private void snapBar() {
        if (!isPartWay()) {
            return;
        }
        double row = Math.max(0, getHeight() - snappedTopInset());
        double to = -heightOffset / row < ENTER_SNAP_FRACTION ? 0 : -row;
        if (!Motion.isAnimated(this)) {
            setHeightOffset(to);
            return;
        }
        var scheme = enterScroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
        var spring = Motion.Token.DEFAULT_EFFECTS.getSpring(scheme, this);
        barSnap.setValue(heightOffset);
        if (spring != null) {
            barSnap.animateTo(to, spring, 0);
        } else {
            barSnap.animateTo(to, Motion.computeTopAppBarSnapDuration(Math.abs(to - heightOffset), getHeight()), Motion.DECELERATE);
        }
    }

    // Whether more than 1 % but not all of the row is hidden, for ENTER_ALWAYS on Material. settleAppBar in Compose
    // snaps the bar in this case.
    private boolean isPartWay() {
        double row = Math.max(0, getHeight() - snappedTopInset());
        return material && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS && !transparent
                && -heightOffset >= SETTLE_FRACTION * row && heightOffset > -row;
    }

    // Whether the tab bar of the iPad is at the top in the row of this bar, set by the shell. A small title of a pushed
    // page then moves to a row below. The stylesheet adds this row as the bottom padding of the bar (:title-below). The
    // first page of a tab shows no title in the bar, as in UIKit.
    void setTabBarInRow(boolean tabsInRow, boolean firstPage) {
        if (tabsInRow == this.tabsInRow && firstPage == this.firstPage) {
            return;
        }
        this.tabsInRow = tabsInRow;
        this.firstPage = firstPage;
        markTitleBelow();
        updateTitle();
    }

    private void markTitleBelow() {
        boolean titled = getTitle() != null && !getTitle().isEmpty() || getTitleGraphic() != null;
        pseudoClassStateChanged(TITLE_BELOW, tabsInRow && !firstPage && titled && getTitleSize() == TitleSize.SMALL);
    }

    // the title in the bar is hidden to make room for the tab bar at the top, see setTabBarInRow
    private boolean isTitleReplacedByTabs() {
        return tabsInRow && firstPage;
    }

    private boolean isTitleBelow() {
        return getPseudoClassStates().contains(TITLE_BELOW);
    }

    // The start and end of the tab bar at the top of an iPad, in the coordinates of the shell. NaN for none. Set in the
    // layout of the shell. The navigation button and the actions stay clear of the tab bar, so fewer actions may fit.
    // The title is hidden if it would be under the tab bar.
    void setTabSpan(double start, double end) {
        if (Double.compare(start, tabStart) == 0 && Double.compare(end, tabEnd) == 0) {
            return;
        }
        tabStart = start;
        tabEnd = end;
        requestLayout();
    }

    // Converts the span of the tab bar to the coordinates of this bar, if the two overlap. Also picks the side of the
    // tab bar for the buttons. The navigation button moves to the right of the tab bar if there is no room for it on
    // the left. The actions move to the left of the tab bar if not even the last one fits on the right.
    private void updateTabSpan() {
        double x = 0;
        for (Node at = this; at != null && !(at instanceof Shell); at = at.getParent()) {
            x += at.getLayoutX();
        }
        boolean over = !Double.isNaN(tabStart) && tabEnd - x > 0 && tabStart - x < getWidth();
        tabLeft = over ? tabStart - x : Double.NaN;
        tabRight = over ? tabEnd - x : Double.NaN;
        double navigationWidth = snapSizeX(navigationIcon.prefWidth(-1));
        navigationBeyondTabs = over && navigationWidth > 0 && tabLeft - getSpacing() - snappedLeftInset() < navigationWidth;
        actionsBeforeTabs = over && !actions.getChildren().isEmpty()
                && getWidth() - snappedRightInset() - tabRight - getSpacing() < computeWidth(actions.getChildren().getLast());
    }

    // after the layout of HBox, with a translation like for the title
    private void keepClearOfTabs() {
        navigationIcon.setTranslateX(navigationBeyondTabs ? tabRight + getSpacing() - navigationIcon.getLayoutX() : 0);
        actions.setTranslateX(actionsBeforeTabs ? tabLeft - getSpacing() - actions.getWidth() - actions.getLayoutX() : 0);
    }

    private void setTitleUnderTabBar(boolean hidden) {
        if (hidden != titleUnderTabBar) {
            titleUnderTabBar = hidden;
            updateTitle();
        }
    }

    // whether the theme is Material, set by the shell
    void setMaterial(boolean material) {
        this.material = material;
        setHeightOffset(heightOffset);
        placeSearch();
    }

    // [px] between the negative height of the row and 0, like heightOffset of TopAppBarState in Compose. At the
    // negative height the bar is hidden except for the padding of the safe area. The bar never moves farther than the
    // page has scrolled, so the top of the content shows below the bar.
    private void setHeightOffset(double offset) {
        boolean follows = material && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS && enterScroll != null
                && enterScroll.getSkin() instanceof ScrollingScrollPaneSkin && !transparent;
        double row = Math.max(0, getHeight() - snappedTopInset());
        double clamped = follows ? Math.min(0, Math.max(offset, -Math.min(row, scrollOffset))) : 0;
        if (clamped != heightOffset) {
            heightOffset = clamped;
            applyHeightOffset();
            requestSnackbarLayout();
        }
    }

    // A snackbar at the top is placed below the bar by the layout of the shell. This is only needed while one is shown.
    private void requestSnackbarLayout() {
        var root = MobileRoot.of(this);
        var shell = Shell.of(this);
        if (root == null || shell == null) {
            return;
        }
        for (var node : root.getLayer(MobileRoot.Layer.SNACKBAR).getNodes()) {
            if (node instanceof Snackbar snackbar && snackbar.isTop()) {
                shell.requestLayout();
                return;
            }
        }
    }

    // The row moves up under the padding of the safe area, which keeps the color of the bar. The content fills the
    // space that becomes free.
    private void applyHeightOffset() {
        double top = snappedTopInset();
        for (Node child : getChildren()) {
            if (child == scrolledContainer) {
                continue;
            }
            child.setTranslateY(heightOffset - (child == title ? titleLift : 0));
            if (heightOffset == 0 || top <= 0) {
                child.setClip(null);
            } else {
                clipAbove(child, top - child.getLayoutY() - child.getTranslateY());
            }
        }
        if (heightOffset == 0) {
            setClip(null);
        } else {
            barClip.setWidth(getWidth());
            barClip.setHeight(getHeight() + heightOffset);
            setClip(barClip);
        }
        if (enterScroll != null && enterScroll.getSkin() instanceof ScrollingScrollPaneSkin skin) {
            skin.setShownAbove(-heightOffset);
        }
    }

    private static void clipAbove(Node child, double y) {
        var clip = child.getClip() instanceof Rectangle rectangle ? rectangle : new Rectangle();
        child.setClip(clip);
        var bounds = child.getLayoutBounds();
        clip.setX(bounds.getMinX());
        clip.setWidth(bounds.getWidth());
        clip.setY(y);
        clip.setHeight(Math.max(0, bounds.getMaxY() - y));
    }

    double getHeightOffset() {
        return heightOffset;
    }

    private void applyTitleSize() {
        largeTitle.getStyleClass().setAll("large-title", getTitleSize().name().toLowerCase());
        largeTitle.setManaged(getTitleSize() != TitleSize.SMALL && !isSearchInBar() && !transparent);
        Nodes.setShown(searchSlot, !transparent);
        updateTitle();
    }

    // Adds the large title on top of the content of the scroll pane. The shell calls this, also if the page changes the
    // scroller.
    void installLargeTitle(ScrollPane scroll) {
        if (this.scroll == scroll) {
            return;
        }
        uninstallLargeTitle();
        if (getTitleSize() == TitleSize.SMALL) {
            return;
        }
        this.scroll = scroll;
        scroll.contentProperty().addListener(onContent);
        wrapScrollContent();
        FingerScroller.install(scroll).setSnap(this::computeRestOffset, this::getHeight);
    }

    // Makes the large title the header of the list. The header collapses before the rows scroll. This also applies to a
    // skin that is set later.
    void installLargeTitle(ListView<?> list) {
        if (this.list == list) {
            return;
        }
        uninstallLargeTitle();
        if (getTitleSize() == TitleSize.SMALL) {
            return;
        }
        this.list = list;
        list.skinProperty().addListener(onSkin);
        updateListHeader();
    }

    // Removes the large title from the scroller and restores the content of a ScrollPane. This is used if the page no
    // longer scrolls or gets another scroller. The title then shows in the bar.
    void uninstallLargeTitle() {
        if (scroll != null) {
            scroll.contentProperty().removeListener(onContent);
            if (scroll != enterScroll) {
                FingerScroller.install(scroll).setSnap(null, null);
            }
            if (scroll.getContent() == column) {
                var content = column.getChildren().getLast();
                column.getChildren().setAll(createColumnChildren(null));
                VBox.setVgrow(content, null);
                scroll.setContent(content);
            }
            scroll = null;
        } else if (list != null) {
            list.skinProperty().removeListener(onSkin);
            if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.getHeader() == column) {
                skin.setHeader(null);
                skin.getScroller().setSnap(null, null);
            }
            list = null;
        } else {
            return;
        }
        updateTitle();
    }

    private void updateListHeader() {
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin) {
            column.getChildren().setAll(createColumnChildren(null));
            skin.setHeader(column);
            skin.getScroller().setSnap(this::computeRestOffset, this::getHeight);
        }
        updateTitle();
    }

    // whether the large title is on top of the content of the scroll pane or the rows of the list
    private boolean isLargeTitleInScroller() {
        return scroll != null ? scroll.getContent() == column
                : list != null && list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.getHeader() == column;
    }

    // Returns the scroll offset where the page should rest. A large title is either completely shown or completely
    // hidden, as in UINavigationBar and settleAppBar in Compose. The same applies to an ENTER_ALWAYS bar. The content
    // scrolls by the distance that the bar has to move.
    double computeRestOffset(double offset) {
        if (isPartWay()) {
            double row = Math.max(0, getHeight() - snappedTopInset());
            return offset + heightOffset + (-heightOffset / row < ENTER_SNAP_FRACTION ? 0 : row);
        }
        // includes the search bar on iOS, which scrolls away with the title (hidesSearchBarWhenScrolling)
        double height = largeTitle.getHeight() + (searchSlot.getParent() == column ? searchSlot.getHeight() : 0);
        if (!isLargeTitleInScroller() || transparent || offset <= 0 || offset >= height) {
            return offset;
        }
        return offset < height * SNAP_FRACTION ? 0 : height;
    }

    // moves the content of the page below the title, also content that is set later
    private void wrapScrollContent() {
        var content = scroll.getContent();
        if (content == null || content == column) {
            return;
        }
        VBox.setVgrow(content, Priority.ALWAYS);
        column.getChildren().setAll(createColumnChildren(content));
        scroll.setContent(column);
        updateTitle();
    }

    // The large title scrolls with the content, also past the top. The title in the bar fades in during the second half
    // of the way. Each title is only visible to screen readers while it shows. A title graphic always shows alone in
    // the bar, as titleView in UIKit.
    private void updateTitle() {
        double height = largeTitle.getHeight();
        if (!isLargeTitleInScroller() || getTitleSize() == TitleSize.SMALL || isSearchInBar() || transparent) {
            largeTitle.setVisible(false);
            pseudoClassStateChanged(TITLE_VIEW, false);
            markSubtitled(false);
            setTitleOpacity(1);
            updateScrolledColor(0);
            return;
        }
        // read through the property, because the listener only fires again after a read
        var top = largeTitle.getLocalToSceneTransform().transform(0, 0);
        Region scroller = scroll != null ? scroll : list;
        double offset = scroller.snappedTopInset() - scroller.sceneToLocal(top).getY();
        boolean titleView = getTitleGraphic() != null && !contextual;
        largeTitle.setVisible(height <= 0 || offset < height);
        pseudoClassStateChanged(TITLE_VIEW, titleView);
        markSubtitled(titleView);
        setTitleOpacity(titleView ? 1 : height <= 0 ? 0 : Math.max(0, Math.min(1, (offset / height - FADE_START) / (1 - FADE_START))));
        updateScrolledColor(height <= 0 ? 0 : Math.max(0, Math.min(1, offset / height)));
    }

    // TwoRowsTopAppBar in Compose uses lerp(containerColor, scrolledContainerColor,
    // FastOutLinearInEasing(collapsedFraction)). Here a layer with the scrolled color fades in over the bar. The color
    // comes from the stylesheet on Android.
    private void updateScrolledColor(double collapsedFraction) {
        scrolledContainer.setOpacity(material ? Motion.FAST_OUT_LINEAR_IN.interpolate(0.0, 1.0, collapsedFraction) : 0);
    }

    // The bar shows the subtitle while it shows the text of the title, but never while it is contextual. The large
    // title always shows it.
    private void markSubtitled(boolean titleView) {
        boolean any = getSubtitle() != null && !getSubtitle().isEmpty();
        pseudoClassStateChanged(SUBTITLED, any && !titleView && !contextual && title.getParent() == this);
        largeTitle.pseudoClassStateChanged(SUBTITLED, any);
    }

    private boolean isSubtitled() {
        return getPseudoClassStates().contains(SUBTITLED);
    }

    private void setTitleOpacity(double opacity) {
        if (isTitleReplacedByTabs() || titleUnderTabBar) {
            opacity = 0;
        }
        title.setOpacity(opacity);
        title.setVisible(opacity > 0);
        subtitle.setOpacity(opacity);
        subtitle.setVisible(opacity > 0 && isSubtitled());
    }

    // the scroll edge effect of UIKit below the bar, which the shell places over the top of the page content
    Region getEdgeFade() {
        return edgeFade;
    }

    Region getLargeTitle() {
        return largeTitle;
    }

    // For Page.topAppBarTransparent, where the content extends under the bar. A medium or large title shows as a small
    // one, because it would cover the top of the content. The search bar below it on iOS is hidden too. An ENTER_ALWAYS
    // bar stays in place.
    void setTransparent(boolean value) {
        if (value == transparent) {
            return;
        }
        transparent = value;
        pseudoClassStateChanged(TRANSPARENT, value);
        setViewOrder(value ? -1 : 0);
        applyTitleSize();
        setHeightOffset(heightOffset);
    }

    boolean isTransparent() {
        return transparent;
    }

    /**
     * A centered title (iOS) is in the middle of the bar. If the buttons would cover it, iOS centers it between the
     * buttons. Material only moves it aside as far as needed. Both truncate a title that still does not fit.
     */
    @Override
    protected void layoutChildren() {
        updateTabSpan();
        fitActions();
        super.layoutChildren();
        keepClearOfTabs();
        scrolledContainer.resizeRelocate(0, 0, getWidth(), getHeight());
        // the height of the row may have changed, and the clips need the new positions
        setHeightOffset(heightOffset);
        if (heightOffset != 0) {
            applyHeightOffset();
        }
        if (title.getAlignment().getHpos() != HPos.CENTER || title.getParent() != this) {
            title.setTranslateX(0);
            setTitleUnderTabBar(false);
            placeSubtitle();
            return;
        }
        // the row below the tab bar has the whole width of the bar
        boolean below = isTitleBelow();
        double left = below ? snappedLeftInset() : navigationIcon.getLayoutX() + navigationIcon.getTranslateX() + navigationIcon.getWidth();
        double right = below ? getWidth() - snappedRightInset() : actions.getLayoutX() + actions.getTranslateX();
        double width = Math.max(0, Math.min(Math.max(title.prefWidth(-1), isSubtitled() ? computeTextOffset() + subtitle.prefWidth(-1) : 0), right - left));
        double center = snappedLeftInset() + (getWidth() - snappedLeftInset() - snappedRightInset()) / 2;
        double x = Math.max(left, Math.min(center - width / 2, right - width));
        if (!material && x != center - width / 2) {
            x = left + (right - left - width) / 2;
        }
        // A managed child that moves away from the position of HBox requests another layout of the bar (Node.layoutX).
        // HBox then moves it back, so there would be a layout in every pulse. A translation does not request a layout.
        title.resize(snapSizeX(width), title.getHeight());
        title.setTranslateX(snapPositionX(x) - title.getLayoutX());
        setTitleUnderTabBar(!below && !Double.isNaN(tabLeft) && x < tabRight && x + width > tabLeft);
        placeSubtitle();
    }

    // Places the subtitle over the area of the title, whose padding leaves a line for it. If the texts are larger than
    // the lines, both move apart by the same distance until they no longer overlap. The height of the row stays the
    // same, as the 54 pt of UINavigationBar and the 64 dp of Compose.
    private void placeSubtitle() {
        double overlap = 0;
        if (isSubtitled()) {
            double height = title.getHeight();
            double titleEnd = computeTextMiddle(title, height) + getLineHeight(title) / 2;
            double subtitleStart = computeTextMiddle(subtitle, height) - getLineHeight(subtitle) / 2;
            overlap = Math.max(0, titleEnd - subtitleStart);
        }
        // minus the distance to the row below the tab bar
        titleLift = snapSizeY(overlap / 2) - (isTitleBelow() ? snappedBottomInset() : 0);
        title.setTranslateY(heightOffset - titleLift);
        double before = computeTextOffset();
        subtitle.resizeRelocate(title.getLayoutX() + title.getTranslateX() + before, title.getLayoutY() + snapSizeY(overlap - titleLift),
                Math.max(0, title.getWidth() - before), title.getHeight());
    }

    // [px] width of the title graphic and the gap before the text. The subtitle starts after it. 0 without a text.
    private double computeTextOffset() {
        var graphic = title.getGraphic();
        boolean hasText = title.getText() != null && !title.getText().isEmpty();
        return graphic == null || !hasText ? 0 : snapSizeX(graphic.prefWidth(-1) + title.getGraphicTextGap());
    }

    // [px] from the top of the label to the middle of the padded area, where the themes center the text
    private static double computeTextMiddle(Label label, double height) {
        return label.snappedTopInset() + (height - label.snappedTopInset() - label.snappedBottomInset()) / 2;
    }

    // [px] height of a line, measured the same way as in Labeled
    private double getLineHeight(Label label) {
        return TextUtils.getHeight(label.getFont(), "1", 0, TextBoundsType.LOGICAL_VERTICAL_CENTER);
    }

    /**
     * Turns the bar into a selection bar, or back into the normal bar. The selection bar has a close button in place of
     * the navigation button. The page has to set the title, such as "3 selected".
     * <p>
     * Similar to the contextual top app bar in Material 3. iOS uses the same bar instead of the edit mode of UIKit.
     */
    public void setContextual(boolean value) {
        contextual = value;
        pseudoClassStateChanged(CONTEXTUAL, value);
        updateNavigation();
        placeSearch();
    }

    public boolean isContextual() {
        return contextual;
    }

    /**
     * Called after the user has closed the contextual bar with the close button or by navigating back. The page can
     * clear the selection here. It is not called for {@link #setContextual}.
     */
    public final ObjectProperty<EventHandler<ActionEvent>> onContextualCloseProperty() {
        return onContextualClose;
    }

    public final EventHandler<ActionEvent> getOnContextualClose() {
        return onContextualClose.get();
    }

    public final void setOnContextualClose(EventHandler<ActionEvent> handler) {
        onContextualClose.set(handler);
    }

    // below the other children of the bar, see blend
    private final Region scrolledContainer = new Region();
    // not a child of the bar, the page view of the shell shows it below the bar
    private final Region edgeFade = new Region();
    private final StackPane navigationIcon = new StackPane();
    // a title that wraps (Material) is cut off after the second line, so a long title leaves room for the page
    private final Label title = new Label() {
        @Override
        protected double computePrefHeight(double width) {
            double height = super.computePrefHeight(width);
            if (!isWrapText()) {
                return height;
            }
            // the same measurement as for the text in Labeled
            double twoLines = TextUtils.getHeight(getFont(), "1\n2", getLineSpacing(), TextBoundsType.LOGICAL_VERTICAL_CENTER);
            return Math.min(height, snappedTopInset() + twoLines + snappedBottomInset());
        }

        // keeps the CSS type of Label
        @Override
        public String getTypeSelector() {
            return "Label";
        }
    };
    private final Label subtitle = new Label();
    private final HBox actions = new HBox();
    private final ObjectProperty<Node> navigationButton = new SimpleObjectProperty<>(this, "navigationIcon");
    private final ObservableList<Node> actionButtons = FXCollections.observableArrayList();
    private final IntegerProperty maxActions = new SimpleIntegerProperty(this, "maxActions", Integer.MAX_VALUE);
    private final ObservableList<MenuItem> overflowItems = FXCollections.observableArrayList();
    private MenuButton overflow;
    // the actions that the last fitActions moved into the overflow menu, in the order of the actions
    private List<Node> overflowed = new ArrayList<>();
    private final Map<Node, MenuItem> menuItems = new IdentityHashMap<>();
    private final SeparatorMenuItem overflowSeparator = new SeparatorMenuItem();
    private Node fabAction;
    private final Label largeTitleText = new Label();
    private final Label largeSubtitleText = new Label();
    // The large title of iOS 27 above the subtitle. The baseline of the subtitle is 16 pt above the bottom, and the
    // baseline of the title is 6 pt above the ascent of the subtitle. The height is the ascent of the title, the line
    // of the subtitle, and these 22 pt, but at least the height in the theme. The lines use the metrics of SF, and the
    // texts are centered in them, as in the themes.
    private final StackPane largeTitle = new StackPane(largeTitleText, largeSubtitleText) {
        @Override
        protected double computePrefHeight(double width) {
            if (!grows()) {
                return super.computePrefHeight(width);
            }
            double title = largeTitleText.getFont().getSize();
            double subtitle = largeSubtitleText.getFont().getSize();
            return snappedTopInset() + SF_ASCENT * title + (SF_ASCENT + SF_DESCENT) * subtitle + LARGE_SUBTITLE_GAP
                    + LARGE_SUBTITLE_BASELINE + snappedBottomInset();
        }

        @Override
        protected void layoutChildren() {
            if (!grows()) {
                super.layoutChildren();
                return;
            }
            // extra space of the min height goes above the text, and the pixel from snapping goes below
            double height = Math.max(computePrefHeight(-1), minHeight(-1));
            double subtitleBaseline = height - snappedBottomInset() - LARGE_SUBTITLE_BASELINE;
            double titleBaseline = subtitleBaseline - SF_ASCENT * largeSubtitleText.getFont().getSize() - LARGE_SUBTITLE_GAP;
            placeLine(largeSubtitleText, subtitleBaseline);
            placeLine(largeTitleText, titleBaseline);
        }

        private void placeLine(Label label, double baseline) {
            double size = label.getFont().getSize();
            double width = getWidth() - snappedLeftInset() - snappedRightInset();
            layoutInArea(label, snappedLeftInset(), baseline - SF_ASCENT * size, width, (SF_ASCENT + SF_DESCENT) * size,
                    0, HPos.LEFT, VPos.CENTER);
        }

        private boolean grows() {
            return !material && getPseudoClassStates().contains(SUBTITLED);
        }
    };
    private final VBox column = new VBox();
    private final ObjectProperty<SearchBar> search = new SimpleObjectProperty<>(this, "search");
    // holds the search bar below the large title on iOS
    private final StackPane searchSlot = new StackPane();
    // the search bar that placeSearch has added
    private SearchBar placed;
    private final ObjectProperty<TitleSize> titleSize = new SimpleObjectProperty<>(this, "titleSize", TitleSize.SMALL);
    private ScrollPane scroll;
    private ListView<?> list;
    private final InvalidationListener onContent = obs -> wrapScrollContent();
    private final InvalidationListener onSkin = obs -> updateListHeader();
    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private ScrollPane enterScroll;
    // [px] offset of enterScroll after the last change
    private double scrollOffset;
    private double heightOffset;
    // [px] how far the title moves up if the title and the subtitle do not fit in the lines, see placeSubtitle
    private double titleLift;
    private boolean material;
    // the tab bar of the iPad is at the top in the row of this bar
    private boolean tabsInRow;
    // this bar belongs to the first page of a tab
    private boolean firstPage;
    // [px] in the shell and in the bar, NaN for none, see setTabSpan and updateTabSpan
    private double tabStart = Double.NaN;
    private double tabEnd = Double.NaN;
    private double tabLeft = Double.NaN;
    private double tabRight = Double.NaN;
    private boolean navigationBeyondTabs;
    private boolean actionsBeforeTabs;
    // the title is hidden because it would be under the tab bar
    private boolean titleUnderTabBar;
    private boolean contextual;
    private boolean transparent;
    private IconButton close;
    private final ObjectProperty<EventHandler<ActionEvent>> onContextualClose = new SimpleObjectProperty<>(this, "onContextualClose");
    private final Rectangle barClip = new Rectangle();
    // package-private for the tests, see settle
    final BarFling barFling = new BarFling(this::getHeightOffset, this::setHeightOffset, this::snapBar);
    final SpringTransition barSnap = new SpringTransition(SNAP_PRECISION, this::setHeightOffset);

    private static final PseudoClass CONTEXTUAL = PseudoClass.getPseudoClass("contextual");
    private static final PseudoClass SCROLLED = PseudoClass.getPseudoClass("scrolled");
    private static final PseudoClass TRANSPARENT = PseudoClass.getPseudoClass("transparent");
    private static final PseudoClass TITLE_VIEW = PseudoClass.getPseudoClass("title-view");
    private static final PseudoClass SUBTITLED = PseudoClass.getPseudoClass("subtitled");
    private static final PseudoClass TITLE_BELOW = PseudoClass.getPseudoClass("title-below");
    private static final PseudoClass AFTER_NAVIGATION = PseudoClass.getPseudoClass("after-navigation");
    private static final PseudoClass BEFORE_ACTIONS = PseudoClass.getPseudoClass("before-actions");
    // fraction of the large title that has to be under the bar before the title in the bar starts to fade in
    private static final double FADE_START = 0.5;
    // [em] the ascent and descent of SF, from UIFont on iOS 27
    private static final double SF_ASCENT = 0.952;
    private static final double SF_DESCENT = 0.241;
    // [px] from the bottom to the baseline of the large subtitle, and from the ascent of the subtitle to the baseline
    // of the title
    private static final double LARGE_SUBTITLE_BASELINE = 16;
    private static final double LARGE_SUBTITLE_GAP = 6;
    // Fraction of the large title that has to be under the bar to collapse it at rest, collapsedFraction in Compose.
    // Not measured on iOS. The title of UIKit goes back after a drag of 30 pt that was held, which scrolls 20 of the
    // 52 pt.
    private static final double SNAP_FRACTION = 0.5;
    // fraction of the row that has to be hidden to hide the ENTER_ALWAYS bar at rest, collapsedFraction in Compose
    private static final double ENTER_SNAP_FRACTION = 0.5;
    // hidden fraction of the row below which the ENTER_ALWAYS bar counts as shown, collapsedFraction in Compose
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;
    // fraction of the row for the scrolled container color, overlappedFraction in Compose
    private static final double SCROLLED_FRACTION = 0.01;
    // [px] The min width of the title next to the actions, the size of two 48 dp touch targets in Material. On a phone
    // with 360 dp, a navigation button, and four actions, this fits a short title or a few letters of a long one.
    private static final double TITLE_MIN_WIDTH = 96;
    private static final Object PINNED = new Object(); // in the properties of an action
    private static final String HEADING = "heading"; // the role description AccessibleTree in mobilefx-host flags

}

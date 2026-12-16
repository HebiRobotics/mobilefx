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
 * TopAppBar as UINavigationBar. On Android it is Material 3's top app bar. It is the bar of a page with an optional
 * navigation button, the title, action buttons, and an overflow menu. The contextual state turns it into the selection
 * bar ("3 selected") in the accent color. A medium or large title sits on top of the page's scrolling content and
 * collapses into the bar's own title as it scrolls. A {@link SearchBar} takes the title's place on Android and sits
 * below the large title on iOS. For both, the bar moves the content of the page's ScrollPane into a column of its own
 * below the title. That column is the ScrollPane's content until the page scrolls in another scroller. Above the
 * ListView of a page, the column holds only the title and the search bar, as the header of the list. A ListView
 * inside a PullToRefresh keeps the title in the bar.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class TopAppBar extends HBox {

    /**
     * SMALL is the title in the bar. MEDIUM and LARGE are Material 3's medium and large top app bars on Android. On
     * iOS both are UINavigationBar's large title, which has one size.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum TitleSize {SMALL, MEDIUM, LARGE}

    /**
     * Material 3's scroll behaviors of the top app bar. PINNED stays. ENTER_ALWAYS hides with the finger as the page
     * scrolls down and shows again with the finger on any scroll up. At rest it shows or hides whole, whichever is
     * nearer, as Compose's enterAlwaysScrollBehavior, after going on with a fling stopped by the page's end. iOS keeps
     * the bar pinned.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ScrollBehavior {PINNED, ENTER_ALWAYS}

    public TopAppBar() {
        getStyleClass().add("top-app-bar");
        this.title.getStyleClass().addAll("title", TextRole.BAR_TITLE.getStyleClass());
        largeTitleText.textProperty().bind(this.title.textProperty());
        // read as a heading, as UINavigationBar's title is, also on Android, where Compose marks none (README)
        this.title.setAccessibleRoleDescription(HEADING);
        largeTitleText.setAccessibleRoleDescription(HEADING);
        column.getStyleClass().add("large-title-content");
        titleSize.addListener(obs -> {
            applyTitleSize();
            markTitleBelow();
            if (enterScroll != null) {
                showScrolled();
            }
        });
        scrollBehavior.addListener(obs -> {
            setHeightOffset(heightOffset);
            restWith();
        });
        applyTitleSize();
        navigationButton.addListener(obs -> showNavigation());
        actionButtons.addListener((ListChangeListener<Node>) change -> layoutActions());
        overflowItems.addListener((ListChangeListener<MenuItem>) change -> layoutActions());
        maxActions.addListener(obs -> requestLayout());
        searchSlot.getStyleClass().add("search-slot");
        search.addListener(obs -> placeSearch());
        largeTitle.localToSceneTransformProperty().addListener(obs -> collapse());
        largeTitle.heightProperty().addListener(obs -> collapse());
        this.title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(this.title, Priority.ALWAYS);
        this.title.alignmentProperty().addListener(obs -> requestLayout());
        this.title.graphicProperty().addListener(obs -> {
            collapse();
            markTitleBelow();
        });
        this.title.textProperty().addListener(obs -> markTitleBelow());
        subtitle.getStyleClass().addAll("subtitle", TextRole.BAR_SUBTITLE.getStyleClass());
        largeSubtitleText.getStyleClass().add("subtitle");
        largeSubtitleText.textProperty().bind(subtitle.textProperty());
        subtitle.setManaged(false);
        subtitle.setMouseTransparent(true);
        subtitle.textProperty().addListener(obs -> {
            collapse();
            requestLayout();
        });
        navigation.getStyleClass().add("navigation");
        actions.getStyleClass().add("actions");
        // the title truncates, and the buttons keep their size
        navigation.setMinWidth(Region.USE_PREF_SIZE);
        actions.setMinWidth(Region.USE_PREF_SIZE);
        // centered in a bar taller than they are, Material's 64 dp around its 48 dp buttons
        actions.setAlignment(Pos.CENTER_RIGHT);
        scrolledContainer.getStyleClass().add("scrolled-container");
        scrolledContainer.setManaged(false);
        scrolledContainer.setMouseTransparent(true);
        scrolledContainer.setOpacity(0);
        getChildren().addAll(scrolledContainer, navigation, this.title, subtitle, actions);
        edgeFade.getStyleClass().add("top-edge-fade");
        edgeFade.setManaged(false);
        edgeFade.setMouseTransparent(true);
    }

    public TopAppBar(String title) {
        this();
        setTitle(title);
    }

    /**
     * Back or close on the left, null for none. The contextual bar shows its own close in its place.
     */
    public final ObjectProperty<Node> navigationProperty() {
        return navigationButton;
    }

    public final Node getNavigation() {
        return navigationButton.get();
    }

    public final void setNavigation(Node button) {
        navigationButton.set(button);
    }

    // the contextual bar's close in place of the navigation, which comes back with it
    private void showNavigation() {
        var button = contextual ? closeButton() : getNavigation();
        if (button == null) {
            navigation.getChildren().clear();
        } else {
            navigation.getChildren().setAll(button);
        }
        markSearchNeighbors();
    }

    private IconButton closeButton() {
        if (close == null) {
            close = new IconButton(Icons.CLOSE, this::closeContextual);
        }
        return close;
    }

    // the close button's action, also Back's while the bar is contextual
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
     * The buttons on the right, before the FAB's action added by a shell on iOS. Those beyond
     * {@link #maxActionsProperty()} or the bar's width go into the overflow menu, starting from the last, as Compose's
     * AppBarRow and UINavigationBar's items do. This applies to an {@link IconButton}, a ToggleButton, or a Button with
     * words, unless {@link #setPinned pinned}. Any other node stays in the bar.
     */
    public final ObservableList<Node> getActions() {
        return actionButtons;
    }

    /**
     * Keeps an action in the bar where the others go into the overflow menu, as UIKit's fixed bar button groups. Off
     * by default.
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

    // the page's FAB as the last action on iOS, from the shell
    void setFabAction(Node button) {
        fabAction = button;
        layoutActions();
    }

    /**
     * The most actions the bar shows, Compose's maxItemCount. The others go into the overflow menu. Unlimited by
     * default.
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
     * The items that are always in the overflow menu, after the actions that went into the menu. UIKit's
     * additionalOverflowItems.
     */
    public final ObservableList<MenuItem> getOverflowItems() {
        return overflowItems;
    }

    private MenuButton overflowButton() {
        if (overflow == null) {
            overflow = new MenuButton();
            overflow.getStyleClass().addAll("button-icon", "overflow");
            Icons.bindOverflow(overflow);
        }
        return overflow;
    }

    // The actions, the overflow button while there are actions or items, then the FAB's action. The layout only shows
    // and hides them, so each is styled in the CSS pass before the layout.
    private void layoutActions() {
        // a removed action leaves visible, as it came
        for (Node action : overflowed) {
            if (!actionButtons.contains(action)) {
                Nodes.setShown(action, true);
            }
        }
        overflowed.retainAll(actionButtons);
        menuItems.keySet().retainAll(actionButtons);
        var children = new ArrayList<Node>(actionButtons);
        if (!actionButtons.isEmpty() || !overflowItems.isEmpty()) {
            children.add(overflowButton());
        }
        if (fabAction != null) {
            children.add(fabAction);
        }
        if (!actions.getChildren().equals(children)) {
            actions.getChildren().setAll(children);
        }
        fillOverflow();
        markSearchNeighbors();
    }

    // The overflow button while its menu has items. An open menu and its button stay while the items stay the same.
    private void fillOverflow() {
        var items = new ArrayList<MenuItem>();
        for (Node action : overflowed) {
            items.add(menuItems.computeIfAbsent(action, ActionMenuItem::of));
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

    // Starting from the last, the unpinned actions with a menu item go into the overflow menu beyond maxActions. They
    // also go while they would take more room than the bar leaves next to the navigation and the title's minimum. Only
    // the widths of the buttons decide, so a layout ends where it started.
    private void fitActions() {
        var out = new ArrayList<Node>();
        int shown = actionButtons.size();
        for (int i = actionButtons.size() - 1; i >= 0 && shown > Math.max(0, getMaxActions()); i--) {
            if (canOverflow(actionButtons.get(i))) {
                out.add(actionButtons.get(i));
                shown--;
            }
        }
        double room = getWidth() - snappedLeftInset() - snappedRightInset() - snapSizeX(navigation.prefWidth(-1))
                - TITLE_MIN_WIDTH - 2 * getSpacing() - actions.snappedLeftInset() - actions.snappedRightInset();
        if (!Double.isNaN(tabLeft)) {
            double navigationWidth = snapSizeX(navigation.prefWidth(-1));
            // on the same side of the tab bar
            boolean together = navigationBeyondTabs != actionsBeforeTabs;
            room = Math.min(room, (actionsBeforeTabs ? tabLeft - snappedLeftInset() : getWidth() - snappedRightInset() - tabRight)
                    - getSpacing() - (together && navigationWidth > 0 ? navigationWidth + getSpacing() : 0)
                    - actions.snappedLeftInset() - actions.snappedRightInset());
        }
        for (int i = actionButtons.size() - 1; i >= 0 && getWidth() > 0 && actionsWidth(out) > room; i--) {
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
            fillOverflow();
        }
    }

    private boolean canOverflow(Node action) {
        return !isPinned(action) && menuItems.computeIfAbsent(action, ActionMenuItem::of) != null;
    }

    // [px] of the buttons that stay, the overflow button and the FAB's action, without the actions' insets
    private double actionsWidth(List<Node> out) {
        double width = 0;
        int count = 0;
        for (Node action : actionButtons) {
            if (!out.contains(action)) {
                width += widthOf(action);
                count++;
            }
        }
        if (!out.isEmpty() || !overflowItems.isEmpty()) {
            width += overflowWidth();
            count++;
        }
        // not the FAB's iOS button, which Android hides
        if (fabAction != null && fabAction.isManaged()) {
            width += widthOf(fabAction);
            count++;
        }
        return width + Math.max(0, count - 1) * actions.getSpacing();
    }

    // styled in the bar also while it does not show
    private double overflowWidth() {
        return widthOf(overflowButton());
    }

    // as HBox lays it out, such as an icon button's 48 px target around a smaller icon
    private double widthOf(Node node) {
        return snapSizeX(Math.max(node.minWidth(-1), node.prefWidth(-1)));
    }

    /**
     * The bar's title, also shown by a medium or large title. Empty by default.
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
     * A node in the bar's title, as UIKit's titleView. Compose's app bars have a title slot for it. Flutter's do too.
     * It takes the title's place while the title is empty, otherwise it sits before the text. With a medium or large
     * title it shows alone in the bar at every offset, as UIKit's titleView. The large title then shows only the text,
     * and its band stays blank while the title is empty. The contextual bar shows only the text, as the Files app's
     * select mode does.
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
     * A line below the title, UINavigationItem's subtitle and the subtitle of Compose's top app bars. Null or empty for
     * none. It shows below the bar's title, which gets smaller on iOS. With a title graphic it starts under the text,
     * past the graphic. It also shows below the medium or large title, whose band grows for it. The contextual bar
     * leaves it out, and so does a title graphic over a medium or large title.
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
     * Takes effect when the page shows next, and only for a page whose content is a ScrollPane or a
     * {@link PullToRefresh}. Its content, also one set later, is then wrapped in a VBox ("large-title-content") below
     * the title.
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
     * A search bar in the app bar, null for none. On Android it is Compose's AppBarWithSearch, in place of the title
     * between the navigation and the action buttons. It also replaces a medium or large title. On iOS it is
     * UINavigationItem's searchController stacked below the medium or large title. That needs a page whose content is a
     * ScrollPane or a PullToRefresh. It scrolls away with the title as with hidesSearchBarWhenScrolling, and both snap
     * at rest. iOS leaves it out below a small title. On Android the contextual bar replaces it while the contextual
     * bar shows. iOS keeps it, as in UIKit's edit mode.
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

    // Compose's AppBarWithSearch on Android. On iOS under the large title in the page's column.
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
            int at = getChildren().indexOf(isSearchInRow() ? title : bar);
            if (at >= 0) {
                getChildren().set(at, isSearchInRow() ? bar : title);
            }
            if (isSearchInBar()) {
                searchSlot.getChildren().clear();
            } else {
                searchSlot.getChildren().setAll(bar);
            }
        }
        largeTitle.setManaged(getTitleSize() != TitleSize.SMALL && !isSearchInBar() && !transparent);
        collapse();
        // also from each of the shell's chrome passes, which must not lay the page out anew
        if (isHosted()) {
            var stacked = stacked(scroll != null ? column.getChildren().getLast() : null);
            if (!column.getChildren().equals(stacked)) {
                column.getChildren().setAll(stacked);
            }
        }
    }

    // Compose's AppBarWithSearch pads the search bar by SearchBarAsTopBarPadding beside the navigation icon and the
    // actions. At its ends it uses the bar's own padding.
    private void markSearchNeighbors() {
        var bar = getSearch();
        if (bar != null) {
            bar.pseudoClassStateChanged(AFTER_NAVIGATION, isSearchInRow() && getNavigation() != null);
            bar.pseudoClassStateChanged(BEFORE_ACTIONS, isSearchInRow() && !actions.getChildren().isEmpty());
        }
    }

    private boolean isSearchInBar() {
        return material && getSearch() != null;
    }

    // Material's contextual bar shows the title in the search bar's place, and keeps the large title out as before
    private boolean isSearchInRow() {
        return isSearchInBar() && !contextual;
    }

    // the large title, iOS's search bar, and the page's content. Above a list there is no content.
    private List<Node> stacked(Node content) {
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
     * Only for a page whose content is a ScrollPane with the theme's skin, also inside a PullToRefresh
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

    // The page's ScrollPane, followed by ENTER_ALWAYS and :scrolled. Set once by the shell.
    void enterWith(ScrollPane scroll) {
        if (enterScroll != null) {
            return;
        }
        enterScroll = scroll;
        scrollOffset = Scrolling.getOffset(scroll);
        scroll.vvalueProperty().addListener(obs -> {
            // the content takes the bar along again
            barFling.stop();
            barSnap.stop();
            double down = Scrolling.getOffset(scroll) - scrollOffset;
            scrollOffset += down;
            setHeightOffset(heightOffset - down);
            showScrolled();
        });
        // a new range moves the pixels without a scroll
        scroll.viewportBoundsProperty().addListener(obs -> {
            scrollOffset = Scrolling.getOffset(scroll);
            setHeightOffset(heightOffset);
            showScrolled();
        });
        restWith();
        showScrolled();
    }

    // Material's scrolled container color, as on Compose's small bar once the content is under it by more than 1 % of
    // the row. The medium and large bars blend it with the title's collapse, see blend.
    private void showScrolled() {
        double row = Math.max(0, getHeight() - snappedTopInset());
        pseudoClassStateChanged(SCROLLED, getTitleSize() == TitleSize.SMALL
                && Scrolling.getOffset(enterScroll) > SCROLLED_FRACTION * row);
    }

    // Only with a bar that snaps at rest. Otherwise a page's pane that may scroll sideways keeps its own
    // (Scrolling.along).
    private void restWith() {
        if (enterScroll != null && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS) {
            Scrolling.install(enterScroll).onRest(this::rest, this::getHeight).onEdgeFling(this::settle);
        }
    }

    // Compose's settleAppBar after a fling stopped by the page's end. Only the bar goes on, with the speed left on
    // Android's fling spline, and snaps from where that ends.
    void settle(double velocity) {
        if (!isPartWay()) {
            return;
        }
        double way = -Motion.SCROLL_SPLINE.distance(velocity);
        if (Math.abs(velocity) <= 1 || way == 0) {
            snapBar();
        } else if (!Motion.isOn(this)) {
            setHeightOffset(heightOffset + way);
            snapBar();
        } else {
            barFling.start(way);
        }
    }

    // only the bar, to its nearer end from rest, as rest() does with the content
    private void snapBar() {
        if (!isPartWay()) {
            return;
        }
        double row = Math.max(0, getHeight() - snappedTopInset());
        double to = -heightOffset / row < ENTER_SNAP_FRACTION ? 0 : -row;
        if (!Motion.isOn(this)) {
            setHeightOffset(to);
            return;
        }
        var scheme = enterScroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
        var spring = Motion.Token.DEFAULT_EFFECTS.spring(scheme, this);
        barSnap.set(heightOffset);
        if (spring != null) {
            barSnap.animateTo(spring, to, 0);
        } else {
            barSnap.animateTo(to, Motion.topAppBarSnap(Math.abs(to - heightOffset), getHeight()), Motion.DECELERATE);
        }
    }

    // Material's ENTER_ALWAYS bar with more than 1 % but not all of its row hidden, which Compose's settleAppBar snaps
    private boolean isPartWay() {
        double row = Math.max(0, getHeight() - snappedTopInset());
        return material && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS && !transparent
                && -heightOffset >= SETTLE_FRACTION * row && heightOffset > -row;
    }

    // The iPad's tab bar at the top in the bar's row, from the shell. A pushed page's small title goes to a row below
    // it, added by the stylesheet as the bar's bottom padding (:title-below). A tab's first page shows no title in the
    // bar, as in UIKit.
    void setTitleBelow(boolean tabsInRow, boolean firstPage) {
        if (tabsInRow == this.tabsInRow && firstPage == this.firstPage) {
            return;
        }
        this.tabsInRow = tabsInRow;
        this.firstPage = firstPage;
        markTitleBelow();
        collapse();
    }

    private void markTitleBelow() {
        boolean titled = getTitle() != null && !getTitle().isEmpty() || getTitleGraphic() != null;
        pseudoClassStateChanged(TITLE_BELOW, tabsInRow && !firstPage && titled && getTitleSize() == TitleSize.SMALL);
    }

    // the bar's title makes room for the tab bar at the top, see setTitleBelow
    private boolean isTitleUnderTabs() {
        return tabsInRow && firstPage;
    }

    private boolean isTitleBelow() {
        return getPseudoClassStates().contains(TITLE_BELOW);
    }

    // The iPad's tab bar at the top from start to end in the shell, NaN for none, from the shell's layout. In the bar's
    // first row the navigation and the actions keep out of it, with as many actions as the room beside it allows. The
    // title hides where it would lie under it.
    void setTabSpan(double start, double end) {
        if (Double.compare(start, tabStart) == 0 && Double.compare(end, tabEnd) == 0) {
            return;
        }
        tabStart = start;
        tabEnd = end;
        requestLayout();
    }

    // The tab bar in the bar's coordinates where it reaches the bar, at the bar's place in this layout. Also on which
    // side of the tab bar the navigation and the actions go. The navigation goes beyond the tab bar where the tab bar
    // covers the bar's start. The actions go before the tab bar where it leaves no room for the last of them at the
    // end.
    private void spanTabs() {
        double x = 0;
        for (Node at = this; at != null && !(at instanceof Shell); at = at.getParent()) {
            x += at.getLayoutX();
        }
        boolean over = !Double.isNaN(tabStart) && tabEnd - x > 0 && tabStart - x < getWidth();
        tabLeft = over ? tabStart - x : Double.NaN;
        tabRight = over ? tabEnd - x : Double.NaN;
        double navigationWidth = snapSizeX(navigation.prefWidth(-1));
        navigationBeyondTabs = over && navigationWidth > 0 && tabLeft - getSpacing() - snappedLeftInset() < navigationWidth;
        actionsBeforeTabs = over && !actions.getChildren().isEmpty()
                && getWidth() - snappedRightInset() - tabRight - getSpacing() < widthOf(actions.getChildren().getLast());
    }

    // after HBox's layout, by a translation like the title's
    private void keepClearOfTabs() {
        navigation.setTranslateX(navigationBeyondTabs ? tabRight + getSpacing() - navigation.getLayoutX() : 0);
        actions.setTranslateX(actionsBeforeTabs ? tabLeft - getSpacing() - actions.getWidth() - actions.getLayoutX() : 0);
    }

    private void hideTitleUnderTabs(boolean hidden) {
        if (hidden != titleUnderTabBar) {
            titleUnderTabBar = hidden;
            collapse();
        }
    }

    // whether the theme is Material's, from the shell
    void setMaterial(boolean material) {
        this.material = material;
        setHeightOffset(heightOffset);
        placeSearch();
    }

    // [px] between minus the row's height (the bar hidden up to the safe area's padding) and 0, as Compose's
    // TopAppBarState.heightOffset. Never more than the page is scrolled, so the content's top shows under the bar.
    private void setHeightOffset(double offset) {
        boolean follows = material && getScrollBehavior() == ScrollBehavior.ENTER_ALWAYS && enterScroll != null
                && enterScroll.getSkin() instanceof ScrollingScrollPaneSkin && !transparent;
        double row = Math.max(0, getHeight() - snappedTopInset());
        double clamped = follows ? Math.min(0, Math.max(offset, -Math.min(row, scrollOffset))) : 0;
        if (clamped != heightOffset) {
            heightOffset = clamped;
            applyHeightOffset();
            moveSnackbars();
        }
    }

    // the shell's layout, which puts a snackbar at the top under the bar where it is now, only while one shows there
    private void moveSnackbars() {
        var root = MobileRoot.of(this);
        var shell = Shell.of(this);
        if (root == null || shell == null) {
            return;
        }
        for (var node : root.getLayer(MobileRoot.Layer.SNACKBAR).children()) {
            if (node instanceof Snackbar snackbar && snackbar.isTop()) {
                shell.requestLayout();
                return;
            }
        }
    }

    // The row goes up under the safe area's padding, which keeps the bar's color. The content shows in the room the row
    // left.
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
            skin.setAbove(-heightOffset);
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
        collapse();
    }

    // Puts the large title on top of the page's scroll content. The shell calls this and moves the title to the next
    // scroller of the page.
    void collapseWith(ScrollPane scroll) {
        if (this.scroll == scroll) {
            return;
        }
        release();
        if (getTitleSize() == TitleSize.SMALL) {
            return;
        }
        this.scroll = scroll;
        scroll.contentProperty().addListener(onContent);
        wrap();
        Scrolling.install(scroll).onRest(this::rest, this::getHeight);
    }

    // Makes the large title the header of the page's list. The header collapses before the rows scroll. A skin set
    // later gets it too.
    void collapseWith(ListView<?> list) {
        if (this.list == list) {
            return;
        }
        release();
        if (getTitleSize() == TitleSize.SMALL) {
            return;
        }
        this.list = list;
        list.skinProperty().addListener(onSkin);
        host();
    }

    // Takes the large title out of its scroller, and gives a ScrollPane its content back. For a page that no longer
    // scrolls, or that gets another scroller. The title then shows in the bar.
    void release() {
        if (scroll != null) {
            scroll.contentProperty().removeListener(onContent);
            if (scroll != enterScroll) {
                Scrolling.install(scroll).onRest(null, null);
            }
            if (scroll.getContent() == column) {
                var content = column.getChildren().getLast();
                column.getChildren().setAll(stacked(null));
                VBox.setVgrow(content, null);
                scroll.setContent(content);
            }
            scroll = null;
        } else if (list != null) {
            list.skinProperty().removeListener(onSkin);
            if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.getHeader() == column) {
                skin.setHeader(null);
                skin.scrolling().onRest(null, null);
            }
            list = null;
        } else {
            return;
        }
        collapse();
    }

    private void host() {
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin) {
            column.getChildren().setAll(stacked(null));
            skin.setHeader(column);
            skin.scrolling().onRest(this::rest, this::getHeight);
        }
        collapse();
    }

    // on top of the page's scroll content or the rows of its list
    private boolean isHosted() {
        return scroll != null ? scroll.getContent() == column
                : list != null && list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.getHeader() == column;
    }

    // Once the page rests, UINavigationBar's large title shows whole or not at all. So does Material's ENTER_ALWAYS
    // bar, as Compose's settleAppBar. This scrolls the content as far as the bar has to go.
    double rest(double offset) {
        if (material) {
            if (!isPartWay()) {
                return offset;
            }
            double row = Math.max(0, getHeight() - snappedTopInset());
            return offset + heightOffset + (-heightOffset / row < ENTER_SNAP_FRACTION ? 0 : row);
        }
        // with iOS's search bar below it, which scrolls away with it, hidesSearchBarWhenScrolling
        double height = largeTitle.getHeight() + (searchSlot.getParent() == column ? searchSlot.getHeight() : 0);
        if (!isHosted() || transparent || offset <= 0 || offset >= height) {
            return offset;
        }
        return offset < height * SNAP_FRACTION ? 0 : height;
    }

    // new content of the page goes below the title as well, and the column itself stays
    private void wrap() {
        var content = scroll.getContent();
        if (content == null || content == column) {
            return;
        }
        VBox.setVgrow(content, Priority.ALWAYS);
        column.getChildren().setAll(stacked(content));
        scroll.setContent(column);
        collapse();
    }

    // The large title scrolls with the content, also past the top. The bar's own title fades in over the second half
    // of its way under the bar. A screen reader sees each only while it shows. A title graphic stays alone in the bar
    // meanwhile, as UIKit's titleView.
    private void collapse() {
        double height = largeTitle.getHeight();
        if (!isHosted() || getTitleSize() == TitleSize.SMALL || isSearchInBar() || transparent) {
            largeTitle.setVisible(false);
            pseudoClassStateChanged(TITLE_VIEW, false);
            markSubtitled(false);
            showTitle(1);
            blend(0);
            return;
        }
        // through the property, which listens again only once it was read
        var top = largeTitle.getLocalToSceneTransform().transform(0, 0);
        Region scroller = scroll != null ? scroll : list;
        double offset = scroller.snappedTopInset() - scroller.sceneToLocal(top).getY();
        boolean titleView = getTitleGraphic() != null && !contextual;
        largeTitle.setVisible(height <= 0 || offset < height);
        pseudoClassStateChanged(TITLE_VIEW, titleView);
        markSubtitled(titleView);
        showTitle(titleView ? 1 : height <= 0 ? 0 : Math.max(0, Math.min(1, (offset / height - FADE_START) / (1 - FADE_START))));
        blend(height <= 0 ? 0 : Math.max(0, Math.min(1, offset / height)));
    }

    // Compose's TwoRowsTopAppBar: lerp(containerColor, scrolledContainerColor,
    // FastOutLinearInEasing(collapsedFraction)). Here a layer of the scrolled color over the bar's own, colored by the
    // stylesheet on Android.
    private void blend(double collapsedFraction) {
        scrolledContainer.setOpacity(material ? Motion.FAST_OUT_LINEAR_IN.interpolate(0.0, 1.0, collapsedFraction) : 0);
    }

    // The bar's subtitle below its title while that shows its text, never in the contextual bar. The large title's
    // subtitle whenever there is one.
    private void markSubtitled(boolean titleView) {
        boolean any = getSubtitle() != null && !getSubtitle().isEmpty();
        pseudoClassStateChanged(SUBTITLED, any && !titleView && !contextual && title.getParent() == this);
        largeTitle.pseudoClassStateChanged(SUBTITLED, any);
    }

    private boolean isSubtitled() {
        return getPseudoClassStates().contains(SUBTITLED);
    }

    private void showTitle(double opacity) {
        if (isTitleUnderTabs() || titleUnderTabBar) {
            opacity = 0;
        }
        title.setOpacity(opacity);
        title.setVisible(opacity > 0);
        subtitle.setOpacity(opacity);
        subtitle.setVisible(opacity > 0 && isSubtitled());
    }

    // UIKit's scroll edge effect under the bar, put over the top of the page's content by the shell
    Region getEdgeFade() {
        return edgeFade;
    }

    Region getLargeTitle() {
        return largeTitle;
    }

    // Page.topAppBarTransparent, over the page's content, which runs on under it. A medium or large title shows as the
    // small one meanwhile, since under the bar it would cover the content's top. iOS's search bar below it goes with
    // it. An ENTER_ALWAYS bar stays put.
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
     * A centered title (iOS) sits in the middle of the bar like UINavigationBar's. Where the buttons would cover it,
     * iOS centers it between them and truncates it. Material moves it aside and truncates only what still does not fit.
     */
    @Override
    protected void layoutChildren() {
        spanTabs();
        fitActions();
        super.layoutChildren();
        keepClearOfTabs();
        scrolledContainer.resizeRelocate(0, 0, getWidth(), getHeight());
        // within the row's new height, and the clips at the new places
        setHeightOffset(heightOffset);
        if (heightOffset != 0) {
            applyHeightOffset();
        }
        if (title.getAlignment().getHpos() != HPos.CENTER || title.getParent() != this) {
            title.setTranslateX(0);
            hideTitleUnderTabs(false);
            placeSubtitle();
            return;
        }
        // the row below the tab bar's has the bar's whole width
        boolean below = isTitleBelow();
        double left = below ? snappedLeftInset() : navigation.getLayoutX() + navigation.getTranslateX() + navigation.getWidth();
        double right = below ? getWidth() - snappedRightInset() : actions.getLayoutX() + actions.getTranslateX();
        double width = Math.max(0, Math.min(Math.max(title.prefWidth(-1), isSubtitled() ? beforeText() + subtitle.prefWidth(-1) : 0), right - left));
        double center = snappedLeftInset() + (getWidth() - snappedLeftInset() - snappedRightInset()) / 2;
        double x = Math.max(left, Math.min(center - width / 2, right - width));
        if (!material && x != center - width / 2) {
            x = left + (right - left - width) / 2;
        }
        // A managed child moved off HBox's place asks the bar for its next layout (Node.layoutX). HBox then moves it
        // back, which gives a layout on every pulse. A translation asks for none.
        title.resize(snapSizeX(width), title.getHeight());
        title.setTranslateX(snapPositionX(x) - title.getLayoutX());
        hideTitleUnderTabs(!below && !Double.isNaN(tabLeft) && x < tabRight && x + width > tabLeft);
        placeSubtitle();
    }

    // Over the title's place, whose padding leaves the subtitle its line. Texts larger than their lines move apart by
    // the same distance until they touch. The row keeps its height, as UINavigationBar's 54 pt and Compose's 64 dp do.
    private void placeSubtitle() {
        double overlap = 0;
        if (isSubtitled()) {
            double height = title.getHeight();
            double titleEnd = middle(title, height) + lineHeight(title) / 2;
            double subtitleStart = middle(subtitle, height) - lineHeight(subtitle) / 2;
            overlap = Math.max(0, titleEnd - subtitleStart);
        }
        // less the distance down to the row below the tab bar's
        titleLift = snapSizeY(overlap / 2) - (isTitleBelow() ? snappedBottomInset() : 0);
        title.setTranslateY(heightOffset - titleLift);
        double before = beforeText();
        subtitle.resizeRelocate(title.getLayoutX() + title.getTranslateX() + before, title.getLayoutY() + snapSizeY(overlap - titleLift),
                Math.max(0, title.getWidth() - before), title.getHeight());
    }

    // [px] of the title graphic and its gap before the title's text, under which the subtitle starts, 0 without a text
    private double beforeText() {
        var graphic = title.getGraphic();
        boolean hasText = title.getText() != null && !title.getText().isEmpty();
        return graphic == null || !hasText ? 0 : snapSizeX(graphic.prefWidth(-1) + title.getGraphicTextGap());
    }

    // [px] below the top of a label of this height of the middle of its padded area, where the themes center its text
    private static double middle(Label label, double height) {
        return label.snappedTopInset() + (height - label.snappedTopInset() - label.snappedBottomInset()) / 2;
    }

    // [px] of a line of the label's text, as Labeled measures its own
    private double lineHeight(Label label) {
        return TextUtils.getHeight(label.getFont(), "1", 0, TextBoundsType.LOGICAL_VERTICAL_CENTER);
    }

    /**
     * The selection bar of Material 3's contextual top app bar. Its close button takes the place of the navigation,
     * such as the shell's back button, until it ends. iOS has no such bar and gets the same one in place of UIKit's
     * edit mode. The page sets the title, such as "3 selected".
     */
    public void setContextual(boolean value) {
        contextual = value;
        pseudoClassStateChanged(CONTEXTUAL, value);
        showNavigation();
        placeSearch();
    }

    public boolean isContextual() {
        return contextual;
    }

    /**
     * Called after the close button or the shell's Back ended the contextual bar, such as to clear the selection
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

    // under the bar's children, see blend
    private final Region scrolledContainer = new Region();
    // not a child, the shell's page view holds it below the bar
    private final Region edgeFade = new Region();
    private final StackPane navigation = new StackPane();
    // where the theme wraps it (Material), cut after the second line so a long title leaves the page its room
    private final Label title = new Label() {
        @Override
        protected double computePrefHeight(double width) {
            double height = super.computePrefHeight(width);
            if (!isWrapText()) {
                return height;
            }
            // the lines of Labeled's own text
            double twoLines = TextUtils.getHeight(getFont(), "1\n2", getLineSpacing(), TextBoundsType.LOGICAL_VERTICAL_CENTER);
            return Math.min(height, snappedTopInset() + twoLines + snappedBottomInset());
        }

        // styled as the Label it was
        @Override
        public String getTypeSelector() {
            return "Label";
        }
    };
    private final Label subtitle = new Label();
    private final HBox actions = new HBox();
    private final ObjectProperty<Node> navigationButton = new SimpleObjectProperty<>(this, "navigation");
    private final ObservableList<Node> actionButtons = FXCollections.observableArrayList();
    private final IntegerProperty maxActions = new SimpleIntegerProperty(this, "maxActions", Integer.MAX_VALUE);
    private final ObservableList<MenuItem> overflowItems = FXCollections.observableArrayList();
    private MenuButton overflow;
    // the actions in the overflow menu, in their order, as of the last fitActions
    private List<Node> overflowed = new ArrayList<>();
    private final Map<Node, MenuItem> menuItems = new IdentityHashMap<>();
    private final SeparatorMenuItem overflowSeparator = new SeparatorMenuItem();
    private Node fabAction;
    private final Label largeTitleText = new Label();
    private final Label largeSubtitleText = new Label();
    // iOS 27's large title over its subtitle. The subtitle's baseline is 16 pt above the bottom, and the title's 6 pt
    // above the subtitle's ascent. The band is as high as the title's ascent, the subtitle's line, and these 22 pt, at
    // least the theme's height. On SF's lines with the texts centered in them, as the themes do.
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
            // the room of the theme's least height above the text, the snapped height's pixel below it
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
    // the bar's place below the large title on iOS
    private final StackPane searchSlot = new StackPane();
    // where placeSearch put it
    private SearchBar placed;
    private final ObjectProperty<TitleSize> titleSize = new SimpleObjectProperty<>(this, "titleSize", TitleSize.SMALL);
    private ScrollPane scroll;
    private ListView<?> list;
    private final InvalidationListener onContent = obs -> wrap();
    private final InvalidationListener onSkin = obs -> host();
    private final ObjectProperty<ScrollBehavior> scrollBehavior = new SimpleObjectProperty<>(this, "scrollBehavior", ScrollBehavior.PINNED);
    private ScrollPane enterScroll;
    // [px] of enterScroll, as of the last change
    private double scrollOffset;
    private double heightOffset;
    // [px] the title goes up where its text and the subtitle's outgrow their lines, see placeSubtitle
    private double titleLift;
    private boolean material;
    // the iPad's tab bar at the top is in the bar's row
    private boolean tabsInRow;
    // the bar of a tab's first page
    private boolean firstPage;
    // [px] in the shell and in the bar, NaN for none, see setTabSpan and spanTabs
    private double tabStart = Double.NaN;
    private double tabEnd = Double.NaN;
    private double tabLeft = Double.NaN;
    private double tabRight = Double.NaN;
    private boolean navigationBeyondTabs;
    private boolean actionsBeforeTabs;
    // the title in the first row would lie under the tab bar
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
    // of the large title's height under the bar before the bar's title starts to show
    private static final double FADE_START = 0.5;
    // [em] of SF's ascent and descent, UIFont's on iOS 27
    private static final double SF_ASCENT = 0.952;
    private static final double SF_DESCENT = 0.241;
    // [px] of the large subtitle's baseline above the band's bottom, and of the title's baseline above the subtitle's
    // ascent
    private static final double LARGE_SUBTITLE_BASELINE = 16;
    private static final double LARGE_SUBTITLE_GAP = 6;
    // of the large title's height under the bar from which it collapses at rest. Not measured. UIKit's goes back
    // after a held drag of 30 pt, which scrolls 20 of its 52 pt.
    private static final double SNAP_FRACTION = 0.5;
    // of the row hidden from which the ENTER_ALWAYS bar hides at rest, Compose's collapsedFraction
    private static final double ENTER_SNAP_FRACTION = 0.5;
    // of the row hidden below which the ENTER_ALWAYS bar counts as shown, Compose's collapsedFraction
    private static final double SETTLE_FRACTION = 0.01;
    // [px]
    private static final double SNAP_PRECISION = 0.5;
    // of the row, Compose's overlappedFraction for the scrolled container color
    private static final double SCROLLED_FRACTION = 0.01;
    // [px] the title keeps beside the actions, two of Material's 48 dp targets. That fits a short title, or a few
    // letters of a long one, on a 360 dp phone with a navigation button and four actions.
    private static final double TITLE_MIN_WIDTH = 96;
    private static final Object PINNED = new Object(); // in the properties of an action
    private static final String HEADING = "heading"; // the role description AccessibleTree in mobilefx-host flags

}

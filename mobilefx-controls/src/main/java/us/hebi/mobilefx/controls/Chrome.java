package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.css.StyleOrigin;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The frame of a {@link Shell} around its pages. It holds the tab bar or a page's bottom bar, below the pages or
 * floating over their end with a fade behind as UIKit's does. It also holds Material's navigation rail with the tabs
 * or the drawer's items, the iPad's tab sidebar on that rail and its tiled drawer, the FAB or its copies in the
 * toolbar and the rail, and their paddings for the safe area
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class Chrome {

    Chrome(Shell shell, StackPane pages) {
        this.shell = shell;
        this.pages = pages;
        frame.getStyleClass().add("frame");
        // the pages take the touches above the bar
        floating.setPickOnBounds(false);
        edgeFade.getStyleClass().add("edge-fade");
        edgeFade.setMouseTransparent(true);
        edgeFade.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(edgeFade, Pos.BOTTOM_CENTER);
        listEdgeFade.getStyleClass().add("edge-fade");
        listEdgeFade.setMouseTransparent(true);
        listEdgeFade.setMaxHeight(Region.USE_PREF_SIZE);
        listEdgeFade.setMaxWidth(ListDetailPage.LIST_WIDTH);
        StackPane.setAlignment(listEdgeFade, Pos.BOTTOM_LEFT);
        Nodes.setShown(listEdgeFade, false);
        body.getChildren().addAll(pages, edgeFade, listEdgeFade, floating);
        frame.setCenter(body);
        tabBar.getStyleClass().add("tab-bar");
        // only what the theme draws of it. The page takes the touches beside and below UITabBar's capsule
        tabBar.setPickOnBounds(false);
        frame.setBottom(tabBar);
        // the first item of the tab bar at the top
        sidebarShow.getStyleClass().add("sidebar-toggle");
        sidebarShow.setIcon(Icons.SHOW_SIDEBAR);
        sidebarShow.setOnAction(event -> shell.setSidebarExpanded(true));
        Nodes.setShown(sidebarShow, false);
        tabBar.getChildren().add(sidebarShow);
        // then hidden as without the fade
        tabBarFade.setOnFinished(e -> {
            tabBarFading = false;
            shell.applyChrome();
        });
        rail.getStyleClass().add("rail");
        railHeader.getStyleClass().add("header");
        railFab.getStyleClass().add("fab-slot");
        railContent.getStyleClass().add("content-slot");
        railContent.setAlignment(Pos.TOP_LEFT);
        railContent.getChildren().addListener((ListChangeListener<Node>) change -> updateRailContentVisibility());
        Nodes.setShown(railContent, false);
        railItems.getStyleClass().add("items");
        // 24 dp from the rail's start as in NavigationRailSamples.kt. The header's padding is the FAB's 20
        VBox.setMargin(railMenu, new Insets(0, 0, 0, 4));
        railMenu.setIcon(Icons.MENU);
        railMenu.setOnAction(event -> shell.setSidebarExpanded(!shell.isSidebarExpanded()));
        sidebarToggle.getStyleClass().add("sidebar-toggle");
        sidebarToggle.setIcon(Icons.HIDE_SIDEBAR);
        sidebarToggle.setOnAction(event -> shell.setSidebarExpanded(false));
        Nodes.setShown(sidebarToggle, false);
        railHeader.getChildren().addAll(railMenu, sidebarToggle, railFab, railContent);
        rail.getChildren().addAll(railHeader, railItems);
        railWidth.addListener(obs -> rail.requestLayout());
        railScrim = Scrims.create(() -> shell.setSidebarExpanded(false));
        railScrim.setVisible(false);
        railFade.addListener(obs -> {
            railScrim.setOpacity(railFade.get());
            if (railSidebar) {
                railSlot.requestLayout();
            }
        });
        railSlide.setOnFinished(event -> endSlide());
        railSlot.getStyleClass().add("rail-slot");
        // the rail and the scrim take the touches, and the pages beside them the rest
        railSlot.setPickOnBounds(false);
        railSlot.getChildren().addAll(railScrim, rail);
        // the scrim over the whole frame, also when only the frame's width changes and the slot keeps its size
        frame.widthProperty().addListener(obs -> railSlot.requestLayout());
        frame.heightProperty().addListener(obs -> railSlot.requestLayout());
        railRow.addListener(obs -> {
            arrangeTabs();
            railItems.requestLayout();
        });
        Nodes.setShown(rail, false);
        Nodes.setShown(railSlot, false);
        frame.setLeft(railSlot);
    }

    // off the page's scrollers, which outlive the shell of a page sheet
    void releaseScrollers() {
        edge.setScroller(null, null);
        listEdge.setScroller(null, null);
    }

    BorderPane getFrame() {
        return frame;
    }

    // the pages and the bar that floats over them, in the frame
    StackPane getBody() {
        return body;
    }

    // [px] how far the bar and the system's bar below it cover the end of the pages. 0 for a bar below them and for a
    // tab bar over a page that hides the tab bar
    double getFloatingHeight() {
        var bar = floating.getBottom();
        if (bar == null || !bar.isVisible() || bar == tabBar && tabBarOver) {
            return 0;
        }
        var margin = BorderPane.getMargin(bar);
        return floating.snapSizeY(bar.prefHeight(-1) + (margin == null ? 0 : margin.getBottom()));
    }

    // UIKit's scroll edge effect under a bar that floats over the end of the page, from the bottom to
    // EDGE_FADE_REACH above the bar. None while the keyboard takes the inset. Runs in the shell's layout.
    void sizeEdgeFade(double inset) {
        edgeFade.setPrefHeight(inset > 0 ? getFloatingHeight() + EDGE_FADE_REACH : 0);
        listEdgeFade.setPrefHeight(edgeFade.getPrefHeight());
    }

    Region getTabBar() {
        return tabBar;
    }

    // Tells the top bars of the panes which part of their first row the tab bar at the top takes, see
    // TopAppBar.setTabSpan. The tab bar is centered over the pages as BorderPane would put it. Runs in the layout of
    // the shell, before the layout of the bars.
    void updateTabSpans(Page page) {
        boolean top = floating.getTop() == tabBar && tabBar.isVisible();
        double left = frame.snappedLeftInset();
        double width = shell.getWidth() - left - frame.snappedRightInset();
        double capsule = Math.min(width, floating.snapSizeX(tabBar.prefWidth(-1)));
        double start = top ? floating.snapPositionX(left + (width - capsule) / 2) : Double.NaN;
        for (Page pane : Shell.getPanes(page)) {
            pane.getTopAppBar().setTabSpan(start, top ? start + capsule : Double.NaN);
        }
    }

    // see TabBarScrollBehavior
    void setTabBarMinimizeProgress(double progress, Node selected) {
        tabBar.setMinimizeProgress(progress, selected);
    }

    // UITabBarController's tab bar shows at once at the start of a swipe back to a page with it, held until the
    // swipe ends. Takes effect with the next apply.
    void holdTabBar() {
        tabBarHeld = true;
    }

    void releaseTabBar() {
        tabBarHeld = false;
    }

    // fades the tab bar out in place under a pushed page that hides it, as in UITabBarController, from the next apply
    void requestTabBarFadeOut() {
        fadeTabBar = true;
    }

    void addTab(Shell.Tab tab) {
        tabs.add(tab);
        arrangeTabs();
        (railTabs == tabs ? railItems : tabBar).getChildren().add(tab.button);
        HBox.setHgrow(tab.button, Priority.ALWAYS);
    }

    boolean isVisible() {
        return visible;
    }

    void setVisible(boolean visible) {
        this.visible = visible;
    }

    // The only place that shows or hides the bars and pads them for the safe area. A hidden bar's edge pads
    // the frame instead. Also shows or hides the FAB or the rail's FAB.
    void apply(Page page) {
        var panes = Shell.getPanes(page);
        var bottomBar = Shell.getBottomBarPage(page).getBottomAppBar();
        // The tab bar of the iPad at the top is in the row of the top bar. As in UIKit, it also stays over a page that
        // hides the tab bar.
        boolean top = shell.isTabBarOnTop();
        Region bottom = bottomBar != null ? bottomBar : top ? null : tabBar;
        boolean material = shell.isMaterial();
        // UIKit's bars float over the end of the page, which scrolls on under them, except in landscape. So does
        // Material's bottom app bar that scrolls away
        boolean compact = shell.compactHeightProperty().get();
        if (bottomBar != null) {
            bottomBar.setMaterial(material);
        }
        boolean floats = !material && !compact || bottomBar != null && bottomBar.isExitAlways()
                || bottomBar == null && material && shell.isTabBarMinimizesOnScroll();
        var slot = floats ? floating : frame;
        var other = floats ? frame : floating;
        if (!top && floating.getTop() == tabBar) {
            floating.setTop(null);
            BorderPane.setAlignment(tabBar, null);
            tabBar.setMaxWidth(Region.USE_COMPUTED_SIZE);
        }
        if (slot.getBottom() != bottom || other.getBottom() != null) {
            other.setBottom(null);
            slot.setBottom(bottom);
        }
        if (top && floating.getTop() != tabBar) {
            floating.setTop(tabBar);
            BorderPane.setAlignment(tabBar, Pos.TOP_CENTER);
            // as wide as its items
            tabBar.setMaxWidth(Region.USE_PREF_SIZE);
        }
        tabBar.setPaged(top);
        // one tab shows neither bar nor rail, as an app of one stack on both platforms. Neither does a drawer beside
        // the pages, whose items are the destinations
        boolean tabs = this.tabs.size() > 1 && tiledDrawer == null && drawerTabs == null;
        // the tabs on Material's navigation rail from the medium width on, but not at a compact height, as in
        // NavigationSuiteScaffold. On iOS they show as the iPad's tab sidebar on the rail from its width while it is
        // not hidden
        boolean overlay = tabs && !material && shell.isSidebarOverlay();
        // over the pages it slides in, and out once closed, but not when the width changes
        boolean slide = overlay != railOver && Motion.isAnimated(shell) && (overlay || railShowing && !shell.isSidebarExpanded());
        double slideFrom = railShowing ? railFade.get() : 0;
        if (overlay != railOver) {
            railOver = overlay;
            railSlide.stop();
            railSliding = slide && !overlay;
        }
        boolean sidebar = tabs && !material && (shell.isSidebarShown() || overlay || railSliding);
        boolean sidebarChanged = sidebar != railSidebar;
        railSidebar = sidebar;
        boolean showRail = drawerTabs != null || tabs && (material ? shell.widthClassProperty().get() != Shell.WidthClass.COMPACT
                && !shell.isRailHeightCompact() : sidebar);
        var onRail = drawerTabs != null ? drawerTabs : showRail ? this.tabs : List.<Shell.Tab>of();
        if (!onRail.equals(railTabs)) {
            if (railTabs == this.tabs) {
                tabBar.getChildren().setAll(getButtons(this.tabs));
                tabBar.getChildren().addFirst(sidebarShow);
                tabBar.getChildren().addAll(tabBar.previous, tabBar.next);
            }
            railTabs = onRail;
            railItems.getChildren().setAll(getButtons(onRail));
        }
        // NavigationSuiteScaffold's ShortNavigationBarMedium replaces the rail at a compact height, with its items'
        // icons at the start (NavigationSuiteScaffold.kt:1168-1180 and NavigationSuiteItem)
        barRows = tabs && material && !showRail && shell.getWidthClass() != Shell.WidthClass.COMPACT;
        arrangeTabs();
        boolean bottomVisible = visible && (bottomBar != null || tabs && !top && !showRail && page.isTabBarVisible());
        // a tab bar over a page that hides the tab bar keeps its place, at full opacity while held, or while the bar
        // fades out
        tabBarOver = tabs && bottom == tabBar && visible && !showRail && !bottomVisible
                && (tabBarHeld || tabBarFading || fadeTabBar && tabBar.isVisible());
        fadeTabBar = false;
        if (tabBarOver && !tabBarHeld && !tabBarFading) {
            tabBarFading = true;
            tabBarFade.playFromStart();
        } else if (!tabBarOver || tabBarHeld) {
            tabBarFading = false;
            tabBarFade.stop();
            tabBar.setOpacity(1);
        }
        bottomVisible |= tabBarOver;
        if (bottom != null) {
            Nodes.setShown(bottom, bottomVisible);
        }
        // not while the sidebar is over the pages, since the sidebar has the tabs
        if (top) {
            Nodes.setShown(tabBar, visible && !sidebar);
        }
        // UITabBarController's button that shows the sidebar where it can show
        Nodes.setShown(sidebarShow, top && (shell.canShowSidebarBeside() || shell.canShowSidebarAbove()));
        if (bottomBar != null) {
            bottomBar.moveFab();
        }
        // the iPad's tab sidebar stays beside a pushed page that hides the tab bar, as UIKit keeps it
        boolean railVisible = visible && showRail && (page.isTabBarVisible() || sidebar);
        Nodes.setShown(rail, railVisible);
        Nodes.setShown(railSlot, railVisible);
        boolean menu = railVisible && !sidebar && shell.isSidebarExpandable();
        Nodes.setShown(railMenu, menu);
        // only where the show button has a place, else the sidebar could not come back
        boolean toggle = railVisible && sidebar && shell.hasSidebarButtonPlace();
        Nodes.setShown(sidebarToggle, toggle);
        // the FAB in the rail's header, as a copy without the label. For a list beside its detail, the list's FAB
        var first = panes.getFirst();
        boolean fabInRail = showRail && !sidebar && first.getFab() != null && first.getBottomAppBar() == null;
        for (Page pane : panes) {
            Nodes.setShown(pane.getTopAppBar(), visible && pane.isTopAppBarVisible());
            pane.getTopAppBar().setMaterial(material);
            pane.getTopAppBar().setTabBarInRow(top, shell.isFirstPage(pane));
            if (pane.getTopAppBar().isTransparent() != pane.isTopAppBarTransparent()) {
                pane.getTopAppBar().setTransparent(pane.isTopAppBarTransparent());
                // the content runs up under the bar or goes back below it, see Shell.createArea
                if (pane.getContent() != null && pane.getContent().getParent() instanceof Parent area) {
                    area.requestLayout();
                }
            }
            if (pane.getFab() != null) {
                pane.getFab().setMaterial(material);
                Nodes.setShown(pane.getFab(), visible ? material && !(fabInRail && pane == first)
                        : pane.isFabVisibleWithoutChrome() && (material || pane.getBottomAppBar() == null));
                Nodes.setShown(pane.getFab().getToolbarButton(), !material);
            }
            if (pane.getFloatingToolbar() != null) {
                pane.getFloatingToolbar().setMaterial(material);
                Nodes.setShown(pane.getFloatingToolbar(), visible);
            }
        }
        var twin = fabInRail ? first.getFab().getRailButton() : null;
        railFab.getChildren().setAll(twin != null ? List.of(twin) : List.of());
        Nodes.setShown(railFab, fabInRail);
        updateRailContentVisibility();
        rail.pseudoClassStateChanged(HEADLESS, !fabInRail && !menu && !toggle);
        // a rail that shows or goes, a new rail FAB, a new width class (a resized window), or the sidebar applies the
        // state at once
        var widthClass = shell.getWidthClass();
        boolean modal = railVisible && (sidebar ? overlay || railSliding : widthClass == Shell.WidthClass.MEDIUM);
        if (railVisible != railShowing || twin != railButton || widthClass != railWidthClass || sidebarChanged || modal != railModal) {
            railShowing = railVisible;
            railButton = twin;
            railWidthClass = widthClass;
            railModal = modal;
            snapRail();
        }
        if (slide) {
            slideSidebar(slideFrom, overlay ? 1 : 0);
        }
        // a tiled list's fade is separate from its detail's, as UIKit's edge effect belongs to each scroll view
        boolean tiled = panes.size() > 1;
        var last = panes.getLast();
        listEdge.setScroller(tiled ? Shell.findScroller(first.getScroller()) : null, tiled ? first.getTopAppBar().getEdgeFade() : null);
        listEdgeFade.pseudoClassStateChanged(Shell.GROUPED, tiled && first.isGrouped());
        Nodes.setShown(listEdgeFade, tiled);
        var margin = tiled ? BESIDE_LIST : null;
        if (StackPane.getMargin(edgeFade) != margin) {
            StackPane.setMargin(edgeFade, margin);
        }
        edge.setScroller(Shell.findScroller(last.getScroller()), last.getTopAppBar().getEdgeFade());
        edgeFade.pseudoClassStateChanged(Shell.GROUPED, last.isGrouped());
        // the safe area the frame pads, below a page without the tab bar, in the page's grouped background
        frame.pseudoClassStateChanged(Shell.GROUPED, last.isGrouped());

        var insets = shell.getAppliedSafeArea();
        // unknown, except in a page sheet, whose card may keep clear of all of it
        boolean none = insets == null || insets.equals(Insets.EMPTY) && !PageSheet.isInSheet(shell);
        // a page under the system bars takes the whole window. Its bars, a FAB, and its scroller's ends keep out of
        // them
        boolean under = !none && page.isExtendsUnderSystemBars();
        // a tab bar that only floats over the page, such as during a swipe back, leaves the page the insets it has at rest
        boolean aboveBar = bottomVisible && !(tabBarOver && floats);
        boolean scrolls = panes.stream().allMatch(pane -> pane.getScroller() == pane.getContent() && Shell.findScroller(pane.getContent()) != null);
        // An undimmed sheet over the window docks at the bottom of the screen, as in UIKit. The area of the page stays
        // clear of the home indicator. This is also used where padding of the frame would lift the tab bar over the
        // page, or would be visible below the pages on the iPad.
        boolean padsAreas = !none && !under && !material && !aboveBar
                && (panes.stream().anyMatch(pane -> pane.getBottomSheet() != null) || (tabBarOver || top) && !scrolls);
        areaBottom = padsAreas ? insets.getBottom() : 0;
        // UIScrollView's content runs on under the home indicator below a page without the tab bar, with its end inset
        // clear of it. Content that does not scroll ends above it
        boolean scrollsUnder = visible && !none && !under && !material && !aboveBar && !padsAreas && scrolls;
        frame.setPadding(none || under ? Insets.EMPTY : new Insets(
                visible ? 0 : insets.getTop(), insets.getRight(),
                bottomVisible || padsAreas || scrollsUnder ? 0 : insets.getBottom(), insets.getLeft()));
        boolean sides = under && (insets.getLeft() > 0 || insets.getRight() > 0);
        boolean drawerVisible = visible && tiledDrawer != null;
        if (tiledDrawer != null) {
            Nodes.setShown(tiledDrawer, visible);
        }
        boolean railBeside = railVisible && !(sidebar && railModal);
        double left = under && !railBeside && !drawerVisible ? insets.getLeft() : 0;
        double right = under ? insets.getRight() : 0;
        double bottomEdge = (under && !aboveBar) || scrollsUnder ? insets.getBottom() : 0;
        boolean barsShown = panes.stream().allMatch(pane -> visible && pane.isTopAppBarVisible());
        // the row of the tab bar at the top replaces a hidden top bar, and UIKit counts it in the safe area
        double row = top && visible ? TOP_TAB_ROW : 0;
        double safeTop = (none ? 0 : insets.getTop()) + row;
        var homeOnly = scrollsUnder ? new Insets(0, 0, bottomEdge, 0) : Insets.EMPTY;
        page.setSafeArea(under ? new Insets(barsShown ? 0 : safeTop, right, bottomEdge, left) : homeOnly);
        // UIKit's bars float over the home indicator where the stylesheet puts them, the tab bar except in landscape.
        // Android's navigation bar holds buttons at the bottom, so on an Android phone the bars float above the
        // navigation bar.
        var tabInset = none || floats && !material ? null : new Insets(0, 0, insets.getBottom(), 0);
        if (top) {
            // at the top of the safe area. The stylesheet's padding holds the iPhone's where the platform has none
            padForSafeArea(tabBar, none ? null : Insets.EMPTY);
            BorderPane.setMargin(tabBar, none ? null : new Insets(insets.getTop(), 0, 0, 0));
        } else {
            padForSafeArea(tabBar, sides ? new Insets(0, insets.getRight(), tabInset == null ? 0 : insets.getBottom(), insets.getLeft()) : tabInset);
        }
        if (bottom != null) {
            BorderPane.setMargin(bottom, none || !floats || material || !Motion.ANDROID ? null : new Insets(0, 0, insets.getBottom(), 0));
        }
        if (bottomBar != null) {
            var barInset = none || !material ? null : new Insets(0, 0, insets.getBottom(), 0);
            padForSafeArea(bottomBar, sides ? new Insets(0, insets.getRight(), barInset == null ? 0 : insets.getBottom(), insets.getLeft()) : barInset);
        }
        for (Page pane : panes) {
            // a list beside its detail keeps out of the start edge, and the detail out of the end
            double start = pane == first ? left : 0;
            double end = pane == last ? right : 0;
            padForSafeArea(pane.getTopAppBar(), none ? null : new Insets(insets.getTop(), end, 0, start));
            if (pane.getContent() != null && pane.getContent().getParent() instanceof Region area) {
                boolean barTop = none && row == 0 || under || !visible || pane.isTopAppBarVisible();
                padArea(area, barTop && !padsAreas ? null : new Insets(barTop ? 0 : safeTop, 0, 0, 0));
            }
            if (pane != page) {
                pane.setSafeArea(under ? new Insets(visible && pane.isTopAppBarVisible() ? 0 : safeTop, end, bottomEdge, start) : homeOnly);
            }
            // the scroller's start below the status bar, which it scrolls on under, see ScrollingScrollPaneSkin
            var safe = pane.getSafeArea();
            if (Shell.findScroller(pane.getScroller()) instanceof Region scroller && (under || scroller.getProperties().containsKey(SafeAreaPadding.class))) {
                padForSafeArea(scroller, under && (safe.getTop() > 0 || safe.getRight() > 0 || safe.getLeft() > 0)
                        ? new Insets(safe.getTop(), safe.getRight(), 0, safe.getLeft()) : null);
            }
            var fab = pane.getFab();
            if (fab != null && !computeFabMargin(pane).equals(StackPane.getMargin(fab))) {
                StackPane.setMargin(fab, computeFabMargin(pane));
            }
            var toolbar = pane.getFloatingToolbar();
            if (toolbar != null && !computeFloatingToolbarMargin(pane).equals(StackPane.getMargin(toolbar))) {
                StackPane.setMargin(toolbar, computeFloatingToolbarMargin(pane));
            }
        }
        // out of the home indicator beside a page under the system bars or one that runs on under it, since the
        // frame does not pad those
        double sideBottom = under || padsAreas || scrollsUnder ? insets.getBottom() : 0;
        padForSafeArea(rail, none ? null : new Insets(insets.getTop(), 0, sideBottom, under ? insets.getLeft() : 0));
        // as the rail
        if (tiledDrawer != null) {
            padForSafeArea(tiledDrawer.getPanel(), none ? null
                    : new Insets(insets.getTop(), 0, sideBottom, under ? insets.getLeft() : 0));
        }
    }

    // the keyboard's lift taken off the home indicator that the areas keep out of, after Shell.padPages
    void padPageAreas(Page page) {
        if (areaBottom == 0 || page == null) {
            return;
        }
        for (Page pane : Shell.getPanes(page)) {
            if (pane.getContent() != null && pane.getContent().getParent() instanceof Region area) {
                padArea(area, SafeAreaPadding.of(area).inset);
            }
        }
    }

    // the content's area below the status bar in place of a hidden top bar, see Shell.fill. It also keeps out
    // of the home indicator where the frame does not (areaBottom), less the keyboard's lift of the pages, which already
    // keeps them out. Null for none.
    private void padArea(Region area, Insets top) {
        padForSafeArea(area, top == null ? null : new Insets(top.getTop(), 0, Math.max(0, areaBottom - pages.getPadding().getBottom()), 0));
    }

    private void arrangeTabs() {
        for (var tab : railTabs) {
            tab.setRowProgress(railRow.get(), getRailRowStyle());
            tab.setBadgeAtLabel(false);
        }
        if (railTabs != tabs) {
            boolean top = shell.isTabBarOnTop();
            for (var tab : tabs) {
                tab.setRowProgress(barRows ? 1 : 0, Shell.TabRowStyle.BAR);
                tab.setBadgeAtLabel(top);
            }
        }
    }

    // the row style of the rail or of the tab sidebar of the iPad
    private Shell.TabRowStyle getRailRowStyle() {
        return railSidebar ? Shell.TabRowStyle.SIDEBAR : Shell.TabRowStyle.RAIL;
    }

    private static List<Node> getButtons(List<Shell.Tab> tabs) {
        return tabs.stream().<Node>map(tab -> tab.button).toList();
    }

    // The drawer's content in the header slot of the expanded rail, above the gap to the items, as Compose's header
    private void updateRailContentVisibility() {
        Nodes.setShown(railContent, drawerTabs != null && rail.isVisible() && isRailExpanded() && !railContent.getChildren().isEmpty());
    }

    // Shell's sidebarExpanded where the rail expands. The menu button's glyph, the rail's width, and its items' rows
    // move on DefaultSpatial, the modal rail's width on FastSpatial, and its scrim on DefaultEffects
    // (WideNavigationRail.kt:274-296, :541-546, :695-700). The rail's FAB becomes an extended FAB with its own motion.
    // At once where it does not show.
    void animateRail() {
        boolean expanded = isRailExpanded();
        railMenu.setIcon(expanded ? MENU_OPEN : Icons.MENU);
        updateRailContentVisibility();
        // apply slides the sidebar over the pages
        if (railSidebar && railModal) {
            return;
        }
        if (!railShowing || railSidebar || !Motion.isAnimated(shell)) {
            snapRail();
            return;
        }
        if (railButton != null) {
            railButton.setExpanded(expanded);
        }
        double target = expanded ? 1 : 0;
        // Compose's motion also for the Views scheme, which has no rail of its own
        var scheme = shell.getScheme() == MobileTheme.AndroidMotion.VIEWS ? MobileTheme.AndroidMotion.STANDARD : shell.getScheme();
        var row = Motion.Token.DEFAULT_SPATIAL.getSpring(scheme, shell);
        var width = railModal ? Motion.Token.FAST_SPATIAL.getSpring(scheme, shell) : row;
        var fade = Motion.Token.DEFAULT_EFFECTS.getSpring(scheme, shell);
        railMotion.stop();
        railMotion.getKeyFrames().setAll(
                new KeyFrame(Motion.computeDuration(width), new KeyValue(railWidth, target, Motion.createCurve(width))),
                new KeyFrame(Motion.computeDuration(row), new KeyValue(railRow, target, Motion.createCurve(row))));
        if (railModal) {
            railMotion.getKeyFrames().add(new KeyFrame(Motion.computeDuration(fade), new KeyValue(railFade, target, Motion.createCurve(fade))));
        }
        if (expanded && railModal) {
            setRailModal(true);
        }
        railMotion.setOnFinished(event -> setRailModal(railModal && expanded));
        railMotion.playFromStart();
    }

    // the app's sidebarExpanded on Material's rail, ignored by a rail that does not expand
    private boolean isRailExpanded() {
        return shell.isMaterial() && shell.isSidebarExpanded() && shell.isSidebarExpandable();
    }

    // the rail over the pages at the medium width
    boolean isRailModal() {
        return railModal;
    }

    private void snapRail() {
        boolean expanded = railShowing && isRailExpanded();
        railMotion.stop();
        railWidth.set(expanded ? 1 : 0);
        // the sidebar's rows, which neither expand nor collapse
        railRow.set(expanded || railSidebar ? 1 : 0);
        // the sidebar over the pages shows whole
        boolean over = railModal && (expanded || railSidebar);
        railFade.set(over ? 1 : 0);
        setRailModal(over);
        railMenu.setIcon(isRailExpanded() ? MENU_OPEN : Icons.MENU);
        if (railButton != null) {
            railButton.setExpandedImmediately(expanded);
        }
    }

    // The sidebar over the pages slides in from the start edge as the scrim fades in, and slides out the same way, as
    // in UITabBarController. It uses the spring of the drawer panel on iOS, or the fade of the drawer with cross-fade
    // (SideSheet.animateTo).
    private void slideSidebar(double from, double target) {
        railCrossFade = Motion.isCrossFade(shell);
        railSlide.setValue(from);
        if (railCrossFade) {
            railSlide.animateTo(target, Motion.CROSS_FADE, Interpolator.LINEAR);
        } else {
            railSlide.animateTo(target, Motion.SHEET, 0);
        }
        if (railSlide.getStatus() == Animation.Status.STOPPED) {
            endSlide();
        }
    }

    // gone once it slid out
    private void endSlide() {
        if (railSliding) {
            railSliding = false;
            shell.applyChrome();
        }
    }

    // Shows the expanded rail over the pages with its scrim until the rail has collapsed, like ModalWideNavigationRail.
    // The sidebar keeps its look.
    private void setRailModal(boolean shown) {
        rail.pseudoClassStateChanged(MODAL, shown && !railSidebar);
        railScrim.setVisible(shown);
        railSlot.setViewOrder(shown ? -1 : 0);
    }

    // The drawer's items on Material's rail in place of the tabs, as rail items made by the shell. Null for the tabs.
    void setRailItems(List<Shell.Tab> items) {
        drawerTabs = items;
    }

    // where the drawer's content goes while its items are on the rail
    Pane getRailContent() {
        return railContent;
    }

    // the iPad's drawer beside the pages in the rail's place, null for the rail
    void setTiledDrawer(SideSheet drawer) {
        // hidden with the chrome, the modal one shows again
        if (tiledDrawer != null) {
            Nodes.setShown(tiledDrawer, true);
        }
        tiledDrawer = drawer;
        frame.setLeft(drawer != null ? drawer : railSlot);
    }

    // Material's margin of a FAB over the content, plus the safe area of a page under the system bars. The FAB also
    // stays above a bottom bar or tab bar that floats over the end of a scrolling page (Scaffold.kt:234-243).
    static Insets computeFabMargin(Page page) {
        var safe = page.getSafeArea();
        double bar = getFloatingBarHeight(page, false);
        var shell = page.getShell();
        double safeBottom = shell == null ? safe.getBottom() : shell.computeSafeBottom(page);
        return new Insets(FAB_MARGIN, FAB_MARGIN + safe.getRight(), FAB_MARGIN + safeBottom + bar, FAB_MARGIN + safe.getLeft());
    }

    // The ScreenOffset of Compose below a floating toolbar over the bottom center of the content. The toolbar is above
    // the safe area and above a bottom bar or tab bar that floats over the end of a scrolling page. The capsules of
    // UIToolbar sit 6 pt into the safe area (iOS 27, iPhone 14 Pro, measured: 34 -> 28), which the keyboard covers.
    static Insets computeFloatingToolbarMargin(Page page) {
        var safe = page.getSafeArea();
        double bar = getFloatingBarHeight(page, true);
        var shell = page.getShell();
        double safeBottom = shell == null ? safe.getBottom() : shell.computeSafeBottom(page);
        boolean ios = shell != null && !shell.isMaterial();
        double bottom = ios ? Math.max(SCREEN_OFFSET, safeBottom - IOS_TOOLBAR_INTO_SAFE_AREA) : SCREEN_OFFSET + safeBottom;
        return new Insets(0, safe.getRight(), bottom + bar, safe.getLeft());
    }

    // [px] of the bar over a page that scrolls on under it, less the part of Material's tab bar that has gone down as
    // the tab bar exits, since Scaffold places them by the bar's height. A FAB in a bottom bar goes down on its own.
    private static double getFloatingBarHeight(Page page, boolean followBottomBar) {
        if (Shell.findScroller(page.getScroller()) == null) {
            return 0;
        }
        double exited = 0;
        if (page.getBottomAppBar() != null) {
            exited = followBottomBar ? page.getBottomAppBar().getHeightOffset() : 0;
        } else if (page.getShell() != null) {
            exited = page.getShell().getTabBarOffset();
        }
        return Math.max(0, page.getBottomContentInset() + exited);
    }

    // The panel reaches under the status bar and the bottom edge's bars. Its body stays out of them and out of a cutout
    // on the panel's side
    void padSideSheet(SideSheet side) {
        var insets = Shell.findSafeArea(shell);
        padForSafeArea(side.getPanel(), insets == null || insets.equals(Insets.EMPTY) ? null : new Insets(insets.getTop(),
                side.isStart() ? 0 : insets.getRight(), insets.getBottom(), side.isStart() ? insets.getLeft() : 0));
    }

    // At the bottom above the tab bar, the keyboard, or the gesture area, and above a FAB as Material anchors it, also
    // without a safe area. At the top under the status bar, on Android also under the page's top app bar, as an app's
    // SnackbarHost in the content of a Scaffold. Runs again in the shell's layout, with the sizes of its pulse.
    void padSnackbar(Snackbar snackbar) {
        var insets = Objects.requireNonNullElse(Shell.findSafeArea(shell), Insets.EMPTY);
        if (!snackbar.isTop()) {
            double below = insets.getBottom();
            // Material's bar floats only while it scrolls away, the iPad's tab bar is at the top
            var bottom = (Region) (frame.getBottom() != null ? frame.getBottom() : floating.getBottom());
            // where the page's area ends, above the frame's or its own padding or a bar in the frame, and under a
            // floating one
            double end = frame.getPadding().getBottom() + areaBottom;
            if (bottom != null && bottom.isVisible()) {
                // less the part of an exiting bar that has gone down, since Scaffold places it by the bar's height
                double exited = bottom instanceof BottomAppBar bar ? bar.getHeightOffset() : bottom == tabBar ? shell.getTabBarOffset() : 0;
                below = bottom.prefHeight(-1) + exited;
                end += bottom == frame.getBottom() ? below : 0;
            }
            // the window resizes for the keyboard, which covers the bars
            double keyboard = shell.getKeyboardOverlap();
            below = Math.max(below, keyboard);
            end = Math.max(end, keyboard);
            var page = shell.getCurrentPage() == null ? null : Shell.getBottomBarPage(shell.getCurrentPage());
            if (page != null && page.getFab() != null && page.getFab().isVisible()) {
                below += FAB_MARGIN + page.getFab().prefHeight(-1);
            }
            // or above a floating toolbar's top, less the part that has gone down
            var toolbar = page == null ? null : page.getFloatingToolbar();
            if (toolbar != null && toolbar.isVisible()) {
                double top = computeFloatingToolbarMargin(page).getBottom() + toolbar.prefHeight(-1) + toolbar.getHeightOffset();
                below = Math.max(below, end + Math.max(0, top));
            }
            // its own padding above what is below it
            SafeAreaPadding.of(snackbar).set(new Insets(0, insets.getRight(), 0, insets.getLeft()), below);
        } else if (shell.isMaterial()) {
            double above = insets.getTop();
            if (shell.getCurrentPage() != null) {
                for (Page pane : Shell.getPanes(shell.getCurrentPage())) {
                    // less the part of a bar that has gone up as the page scrolled
                    var bar = pane.getTopAppBar();
                    if (bar.isVisible()) {
                        above = Math.max(above, bar.prefHeight(-1) + bar.getHeightOffset());
                    }
                }
            }
            SafeAreaPadding.of(snackbar).setAtTop(new Insets(0, insets.getRight(), 0, insets.getLeft()), above);
        } else {
            padForSafeArea(snackbar, new Insets(insets.getTop(), insets.getRight(), 0, insets.getLeft()));
        }
    }

    // A pane's fade at the bottom and its top bar's, which show there is more content in its ScrollPane or ListView
    private static final class ScrollEdge {

        ScrollEdge(Region fade) {
            this.fade = fade;
        }

        void setScroller(Parent scroller, Region topFade) {
            this.topFade = topFade;
            if (scroller == this.scroller) {
                return;
            }
            if (this.scroller != null) {
                this.scroller.needsLayoutProperty().removeListener(changed);
                if (this.scroller instanceof ScrollPane scroll) {
                    scroll.vvalueProperty().removeListener(changed);
                } else if (this.scroller instanceof ListView<?> list) {
                    list.skinProperty().removeListener(changed);
                }
            }
            this.scroller = scroller;
            if (scroller != null) {
                // after its layout, which sizes the content
                scroller.needsLayoutProperty().addListener(changed);
                if (scroller instanceof ScrollPane scroll) {
                    scroll.vvalueProperty().addListener(changed);
                } else if (scroller instanceof ListView<?> list) {
                    list.skinProperty().addListener(changed);
                }
            }
            updateFades();
        }

        // Sets :content-under while the content continues below the viewport, or above it for the fade of the top bar.
        // Keeps the state until the layout of the scroller has sized the content.
        private void updateFades() {
            if (scroller != null && scroller.isNeedsLayout()) {
                return;
            }
            var flow = scroller instanceof ListView<?> list ? findFlow(list) : null;
            if (flow != this.flow) {
                if (this.flow != null) {
                    this.flow.positionProperty().removeListener(changed);
                }
                if (flow != null) {
                    flow.positionProperty().addListener(changed);
                }
                this.flow = flow;
            }
            boolean under;
            boolean over;
            if (flow != null) {
                boolean overflows = flow.isVertical() && flow.overflows();
                under = overflows && flow.getPosition() < 1;
                over = overflows && flow.getPosition() > 0;
            } else if (scroller instanceof ScrollPane scroll && scroll.getContent() != null && scroll.getViewportBounds() != null) {
                boolean overflows = scroll.getContent().getLayoutBounds().getHeight() > scroll.getViewportBounds().getHeight();
                under = overflows && scroll.getVvalue() < scroll.getVmax();
                over = overflows && scroll.getVvalue() > scroll.getVmin();
            } else {
                under = false;
                over = false;
            }
            fade.pseudoClassStateChanged(CONTENT_UNDER, under);
            if (topFade != null) {
                topFade.pseudoClassStateChanged(CONTENT_UNDER, over);
            }
        }

        private final Region fade;
        // the fade of the pane's top bar, which the shell puts under the bar
        private Region topFade;
        private Parent scroller;
        private ScrollingVirtualFlow<?> flow;
        private final ChangeListener<Object> changed = (obs, old, value) -> updateFades();

    }

    private static ScrollingVirtualFlow<?> findFlow(ListView<?> list) {
        if (list.getSkin() instanceof SkinBase<?> skin) {
            for (var child : skin.getChildren()) {
                if (child instanceof ScrollingVirtualFlow<?> flow) {
                    return flow;
                }
            }
        }
        return null;
    }

    // Pads a snackbar without a shell as padSnackbar does, with the system's safe area in place of the shell's
    static void padSnackbarAlone(Snackbar snackbar, Node from, boolean top, boolean material) {
        var insets = Objects.requireNonNullElse(Shell.findSafeArea(from), Insets.EMPTY);
        var sides = new Insets(0, insets.getRight(), 0, insets.getLeft());
        if (!top) {
            SafeAreaPadding.of(snackbar).set(sides, insets.getBottom());
        } else if (material) {
            SafeAreaPadding.of(snackbar).setAtTop(sides, insets.getTop());
        } else {
            padForSafeArea(snackbar, new Insets(insets.getTop(), insets.getRight(), 0, insets.getLeft()));
        }
    }

    // Pads the node per side with the larger of the stylesheet's padding and the inset, which covers that edge. Null
    // leaves the stylesheet's.
    static void padForSafeArea(Region node, Insets inset) {
        SafeAreaPadding.of(node).set(inset, 0);
    }

    // UITabBar's capsule, which TabBarScrollBehavior shrinks from the whole bar to the selected tab at the leading edge, as
    // wide as it is high in the margins of its fill. The tabs keep their places in the whole bar. The selected one
    // moves and narrows to a circle in the minimized capsule.
    private static final class TabBar extends HBox {

        TabBar() {
            // tabs added, removed, or moved to the rail
            getChildren().addListener((ListChangeListener<Node>) change -> whole.clear());
            for (var pager : List.of(previous, next)) {
                pager.getStyleClass().add("tab-page");
                pager.setManaged(false);
                pager.setVisible(false);
            }
            previous.setIcon(Icons.BACK);
            previous.setAccessibleText(Messages.get("tabs.previous.ios"));
            previous.setOnAction(event -> turnPage(-1));
            next.setIcon(Icons.CHEVRON);
            next.setAccessibleText(Messages.get("tabs.next.ios"));
            next.setOnAction(event -> turnPage(1));
            getChildren().addAll(previous, next);
        }

        // UITabBarController's tab bar at the top, whose item area pages where the tabs do not fit. Made by the chrome,
        // which also lays it out again for a tab selected from elsewhere
        void setPaged(boolean paged) {
            if (paged == this.paged) {
                if (paged) {
                    requestLayout();
                }
                return;
            }
            this.paged = paged;
            if (!paged) {
                previous.setVisible(false);
                next.setVisible(false);
                for (Node child : getManagedChildren()) {
                    if (isTab(child)) {
                        child.setVisible(true);
                    }
                }
            }
            requestLayout();
        }

        // The tabs in pages of the item area, each with the tabs that fit whole, in order, and at least one
        private List<List<Node>> computePages() {
            var pages = new ArrayList<List<Node>>();
            double width = 0;
            for (Node child : getManagedChildren()) {
                if (!isTab(child)) {
                    continue;
                }
                double tab = computeWidth(child);
                if (pages.isEmpty() || width + getSpacing() + tab > PAGE_WIDTH) {
                    pages.add(new ArrayList<>());
                    width = tab;
                } else {
                    width += getSpacing() + tab;
                }
                pages.getLast().add(child);
            }
            return pages;
        }

        // the page that was shown last, or the page of the selected tab after the selection has changed
        private int updateShownPage(List<List<Node>> pages) {
            Node selected = null;
            for (Node child : getManagedChildren()) {
                if (isTab(child) && child.getPseudoClassStates().contains(SELECTED)) {
                    selected = child;
                }
            }
            if (selected != lastSelected) {
                lastSelected = selected;
                onPage = selected;
            }
            for (int i = 0; i < pages.size(); i++) {
                if (pages.get(i).contains(onPage)) {
                    return i;
                }
            }
            return 0;
        }

        private void turnPage(int by) {
            var pages = computePages();
            int page = Math.max(0, Math.min(pages.size() - 1, updateShownPage(pages) + by));
            onPage = pages.isEmpty() ? null : pages.get(page).getFirst();
            requestLayout();
        }

        @Override
        protected double computePrefWidth(double height) {
            if (!paged) {
                return super.computePrefWidth(height);
            }
            var pages = computePages();
            int page = updateShownPage(pages);
            double width = snappedLeftInset() + snappedRightInset();
            int count = 0;
            for (Node child : getManagedChildren()) {
                if (!isTab(child)) {
                    width += computeWidth(child);
                    count++;
                }
            }
            if (page > 0) {
                width += computeWidth(previous);
                count++;
            }
            if (!pages.isEmpty()) {
                for (Node tab : pages.get(page)) {
                    width += computeWidth(tab);
                    count++;
                }
            }
            if (page < pages.size() - 1) {
                width += computeWidth(next);
                count++;
            }
            return width + Math.max(0, count - 1) * getSpacing();
        }

        @Override
        protected double computeMinWidth(double height) {
            if (paged) {
                return computePrefWidth(height);
            }
            return progress > 0 ? Math.min(super.computeMinWidth(height), computeMaxWidth(height)) : super.computeMinWidth(height);
        }

        void setMinimizeProgress(double progress, Node selected) {
            this.progress = progress;
            this.selected = selected;
            requestLayout();
            if (getParent() != null) {
                getParent().requestLayout();
            }
        }

        @Override
        protected double computeMaxWidth(double height) {
            if (progress > 0 && getParent() instanceof Region) {
                double whole = getWholeWidth();
                var fill = getFillInsets();
                double minimized = getHeight() + fill.getLeft() + fill.getRight() - fill.getTop() - fill.getBottom();
                return Math.max(0, whole - progress * (whole - minimized));
            }
            return super.computeMaxWidth(height);
        }

        @Override
        protected void layoutChildren() {
            if (paged) {
                layOutPage();
                return;
            }
            if (progress == 0 || whole.isEmpty() || getWholeWidth() != capturedWidth) {
                // a minimized bar lays the tabs out at the width of the whole bar once, such as after a rotation
                double width = getWidth();
                capturedWidth = getWholeWidth();
                if (progress > 0) {
                    resize(capturedWidth, getHeight());
                }
                super.layoutChildren();
                whole.clear();
                for (Node child : getManagedChildren()) {
                    whole.put(child, new BoundingBox(child.getLayoutX(), child.getLayoutY(),
                            child.getLayoutBounds().getWidth(), child.getLayoutBounds().getHeight()));
                }
                if (progress == 0) {
                    return;
                }
                resize(width, getHeight());
            }
            var fill = getFillInsets();
            double side = getHeight() - fill.getTop() - fill.getBottom();
            for (Node child : getManagedChildren()) {
                var at = whole.get(child);
                if (at == null) {
                    continue;
                }
                if (child != selected) {
                    child.resizeRelocate(at.getMinX(), at.getMinY(), at.getWidth(), at.getHeight());
                    continue;
                }
                // its capsule, wider than the tab by the overlap, as a circle in the capsule's inset
                double gap = at.getMinY() - fill.getTop();
                double overlap = child instanceof Region region && region.getBackground() != null
                        && !region.getBackground().getFills().isEmpty()
                        ? -region.getBackground().getFills().getLast().getInsets().getLeft() : 0;
                double x = fill.getLeft() + gap + overlap;
                double width = side - 2 * gap - 2 * overlap;
                child.resizeRelocate(at.getMinX() + progress * (x - at.getMinX()), at.getMinY(),
                        Math.max(0, at.getWidth() + progress * (width - at.getWidth())), at.getHeight());
            }
        }

        // The sidebar's show button, the back chevron on later pages, the page's tabs at their widths, and the forward
        // chevron while there is a next page. The other tabs are hidden
        private void layOutPage() {
            var pages = computePages();
            int page = updateShownPage(pages);
            var tabs = pages.isEmpty() ? List.<Node>of() : pages.get(page);
            double top = snappedTopInset();
            double height = getHeight() - top - snappedBottomInset();
            double x = snappedLeftInset();
            for (Node child : getManagedChildren()) {
                if (!isTab(child)) {
                    x = place(child, x, top, height);
                }
            }
            previous.setVisible(page > 0);
            if (page > 0) {
                x = place(previous, x, top, height);
            }
            for (Node child : getManagedChildren()) {
                if (isTab(child)) {
                    child.setVisible(tabs.contains(child));
                    if (tabs.contains(child)) {
                        x = place(child, x, top, height);
                    }
                }
            }
            next.setVisible(page < pages.size() - 1);
            if (next.isVisible()) {
                place(next, x, top, height);
            }
        }

        // [px] where the next item starts
        private double place(Node child, double x, double top, double height) {
            double width = computeWidth(child);
            // as HBox fills the height
            double childHeight = snapSizeY(Math.max(child.minHeight(-1), Math.min(height, child.maxHeight(-1))));
            child.resizeRelocate(x, top + snapPositionY((height - childHeight) / 2), width, childHeight);
            return x + width + getSpacing();
        }

        private double computeWidth(Node node) {
            return snapSizeX(Math.max(node.minWidth(-1), node.prefWidth(-1)));
        }

        private static boolean isTab(Node node) {
            return node.getStyleClass().contains("tab");
        }

        // [px] the content width of the parent, which the whole bar fills
        private double getWholeWidth() {
            return getParent() instanceof Region parent
                    ? parent.getWidth() - parent.snappedLeftInset() - parent.snappedRightInset() : getWidth();
        }

        // the insets of the topmost fill, which is the capsule
        private Insets getFillInsets() {
            var background = getBackground();
            return background == null || background.getFills().isEmpty() ? Insets.EMPTY
                    : background.getFills().getLast().getInsets();
        }

        private double progress;
        private Node selected;
        // where the tabs are in the whole bar
        private final Map<Node, Bounds> whole = new IdentityHashMap<>();
        // [px] the whole width they were laid out at
        private double capturedWidth;
        // UIKit's chevrons that page the tab bar at the top
        private final IconButton previous = new IconButton();
        private final IconButton next = new IconButton();
        private boolean paged;
        // the selected tab as of the last page shown, and a tab on the showing page
        private Node lastSelected;
        private Node onPage;

        // [px] UITabBarController's item area at the top is at most 436 pt wide, measured with 10 tabs that overflow it
        private static final double PAGE_WIDTH = 436;
        private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    }

    // The rail in the frame's left and its scrim over the whole frame. At the medium width the rail expands over the
    // pages as ModalWideNavigationRail's default does, and the collapsed one keeps its place
    // (WideNavigationRail.kt:622-643).
    private final class RailSlot extends Pane {

        @Override
        protected double computeMinWidth(double height) {
            return getFrameWidth();
        }

        @Override
        protected double computePrefWidth(double height) {
            return getFrameWidth();
        }

        @Override
        protected double computeMinHeight(double width) {
            return rail.minHeight(-1);
        }

        @Override
        protected double computePrefHeight(double width) {
            return rail.prefHeight(-1);
        }

        @Override
        protected void layoutChildren() {
            double width = getRailWidth();
            // the sidebar over the pages comes from just outside the start edge, or stays in place as it fades
            boolean over = railModal && railSidebar;
            double x = over && !railCrossFade ? snapPositionX(-(1 - railFade.get()) * width) : 0;
            rail.setOpacity(over && railCrossFade ? railFade.get() : 1);
            rail.resizeRelocate(x, 0, width, getHeight());
            if (getParent() instanceof Region parent) {
                railScrim.resizeRelocate(-getLayoutX(), -getLayoutY(), parent.getWidth(), parent.getHeight());
            }
        }

        private double getFrameWidth() {
            return railModal ? railSidebar ? 0 : rail.getCollapsedWidth() : getRailWidth();
        }

        private double getRailWidth() {
            return snapSizeX(Math.max(rail.minWidth(-1), rail.prefWidth(-1)));
        }

    }

    // WideNavigationRail's width from the collapsed one to the wider of its header and its items' rows within 220 and
    // 360 dp (NavigationRailExpandedTokens, WideNavigationRail.kt's measure policy)
    private final class Rail extends VBox {

        @Override
        protected double computePrefWidth(double height) {
            double p = railWidth.get();
            if (p == 0) {
                return super.computePrefWidth(height);
            }
            double content = Math.max(railHeader.prefWidth(-1), railItems.getRowWidth());
            double expanded = Math.max(RAIL_EXPANDED_MIN_WIDTH, Math.min(RAIL_EXPANDED_MAX_WIDTH, content));
            return snappedLeftInset() + snapSizeX(MathUtils.lerp(railItems.getColumnWidth(), expanded, p)) + snappedRightInset();
        }

        double getCollapsedWidth() {
            return snapSizeX(Math.max(minWidth(-1), snappedLeftInset() + railItems.getColumnWidth() + snappedRightInset()));
        }

    }

    // WideNavigationRail's items, from the stylesheet's spacing and least height to none and the row's height
    // (WideNavigationRail.kt:286-296)
    private final class RailItems extends VBox {

        // [px] the widest item as collapsed
        double getColumnWidth() {
            double width = 0;
            for (Node child : getManagedChildren()) {
                width = Math.max(width, Math.max(child.minWidth(-1), child.prefWidth(-1)));
            }
            return snappedLeftInset() + width + snappedRightInset();
        }

        // [px] the widest row as expanded
        double getRowWidth() {
            double width = 0;
            for (var tab : railTabs) {
                width = Math.max(width, tab.computeRowWidth());
            }
            return snappedLeftInset() + width + snappedRightInset();
        }

        @Override
        protected double computePrefWidth(double height) {
            double p = railRow.get();
            return p == 0 ? super.computePrefWidth(height) : MathUtils.lerp(getColumnWidth(), getRowWidth(), p);
        }

        @Override
        protected double computeMinHeight(double width) {
            return railRow.get() == 0 ? super.computeMinHeight(width) : computePrefHeight(width);
        }

        @Override
        protected double computePrefHeight(double width) {
            if (railRow.get() == 0) {
                return super.computePrefHeight(width);
            }
            var children = getManagedChildren();
            double height = snappedTopInset() + snappedBottomInset() + getItemSpacing() * Math.max(0, children.size() - 1);
            for (Node child : children) {
                height += getItemHeight(child);
            }
            return height;
        }

        @Override
        protected void layoutChildren() {
            if (railRow.get() == 0) {
                super.layoutChildren();
                return;
            }
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            for (Node child : getManagedChildren()) {
                double height = getItemHeight(child);
                child.resizeRelocate(x, y, width, height);
                y += height + getItemSpacing();
            }
        }

        private double getItemSpacing() {
            return snapSpaceY(MathUtils.lerp(getSpacing(), 0, railRow.get()));
        }

        private double getItemHeight(Node child) {
            double column = Math.max(child.minHeight(-1), child.prefHeight(-1));
            return snapSizeY(MathUtils.lerp(column, getRailRowStyle().height, railRow.get()));
        }

    }

    // A node's safe area, kept apart from the stylesheet's padding, which follows the platform and states such as
    // :compact-height. :safe-area turns off the :ios rules that stand in for the iPhone 14 Pro's safe area. Each time CSS
    // sets the padding, before the layout pass, it is taken as the stylesheet's and the safe area is applied over it
    // again. That uses an inline style's origin, so the next pass that styles the node sets the stylesheet's again.
    private static final class SafeAreaPadding implements ChangeListener<Insets> {

        static SafeAreaPadding of(Region node) {
            return (SafeAreaPadding) node.getProperties().computeIfAbsent(SafeAreaPadding.class, key -> new SafeAreaPadding(node));
        }

        @SuppressWarnings("unchecked")
        private SafeAreaPadding(Region node) {
            this.node = node;
            padding = (StyleableProperty<Insets>) node.paddingProperty();
            theme = node.getPadding();
            themeOrigin = padding.getStyleOrigin();
            node.paddingProperty().addListener(this);
        }

        // null for none, below adds to the bottom
        void set(Insets inset, double below) {
            set(inset, false, 0, below);
        }

        // For a snackbar at the top, which keeps the larger of the stylesheet's top and bottom padding from the edge,
        // so Android's 16 px under the bar there too and an app's own larger top padding in its place. Above adds to it
        void setAtTop(Insets inset, double above) {
            set(inset, true, above, 0);
        }

        private void set(Insets inset, boolean top, double above, double below) {
            if (Objects.equals(inset, this.inset) && top == this.top && above == this.above && below == this.below) {
                return;
            }
            this.inset = inset;
            this.top = top;
            this.above = above;
            this.below = below;
            node.pseudoClassStateChanged(SAFE_AREA, inset != null);
            apply();
        }

        @Override
        public void changed(ObservableValue<? extends Insets> obs, Insets old, Insets value) {
            if (applying) {
                return;
            }
            theme = value;
            themeOrigin = padding.getStyleOrigin();
            if (inset != null) {
                apply();
            }
        }

        private void apply() {
            applying = true;
            try {
                if (inset == null) {
                    padding.applyStyle(themeOrigin, theme);
                } else {
                    double edge = top ? Math.max(theme.getTop(), theme.getBottom()) : theme.getTop();
                    padding.applyStyle(StyleOrigin.INLINE, new Insets(Math.max(edge, inset.getTop()) + above,
                            Math.max(theme.getRight(), inset.getRight()), Math.max(theme.getBottom(), inset.getBottom()) + below,
                            Math.max(theme.getLeft(), inset.getLeft())));
                }
            } finally {
                applying = false;
            }
        }

        private final Region node;
        private final StyleableProperty<Insets> padding;
        private Insets theme;
        private StyleOrigin themeOrigin;
        private Insets inset;
        private boolean top;
        private double above;
        private double below;
        private boolean applying;

    }

    private final Shell shell;
    private final StackPane pages;
    private final BorderPane frame = new BorderPane();
    private final StackPane body = new StackPane();
    // holds the bottom bar while it floats over the pages, otherwise the frame's own slot holds it
    private final BorderPane floating = new BorderPane();
    // between the pages and the floating bar, drawn by the stylesheet on iOS
    private final Region edgeFade = new Region();
    private final ScrollEdge edge = new ScrollEdge(edgeFade);
    // the same over a tiled list, and the other beside it over the detail
    private final Region listEdgeFade = new Region();
    private final ScrollEdge listEdge = new ScrollEdge(listEdgeFade);
    private final TabBar tabBar = new TabBar();
    private final Timeline tabBarFade = new Timeline(
            new KeyFrame(Motion.TAB_BAR_FADE_DELAY, new KeyValue(tabBar.opacityProperty(), 1)),
            new KeyFrame(Motion.TAB_BAR_FADE, new KeyValue(tabBar.opacityProperty(), 0, Motion.TAB_BAR_FADE_CURVE)));
    // the tab bar shows over a page that hides it, held for a swipe back or fading out
    private boolean tabBarOver;
    private boolean tabBarHeld;
    private boolean tabBarFading;
    private boolean fadeTabBar;
    // takes the tab buttons from the tab bar while it shows
    private final RailSlot railSlot = new RailSlot();
    private final Region railScrim;
    private final Rail rail = new Rail();
    private final VBox railHeader = new VBox();
    private final IconButton railMenu = new IconButton();
    // hides the iPad's tab sidebar, as UITabBarController's button at the top of its sidebar does, and shows it again
    // from the tab bar at the top
    private final IconButton sidebarToggle = new IconButton();
    private final IconButton sidebarShow = new IconButton();
    private final StackPane railFab = new StackPane();
    private final StackPane railContent = new StackPane();
    private final RailItems railItems = new RailItems();
    private final List<Shell.Tab> tabs = new ArrayList<>();
    private boolean visible = true;
    // the tabs or the drawer's items on the rail, else none. The tabs in rows on the bar
    private List<Shell.Tab> railTabs = List.of();
    private boolean barRows;
    // the rail shows, with the rail's copy of the FAB or null
    private boolean railShowing;
    private FloatingActionButton railButton;
    private Shell.WidthClass railWidthClass;
    private boolean railModal;
    // the rail is the iPad's tab sidebar
    private boolean railSidebar;
    // 0 collapsed, 1 expanded: the rail's width and its items' arrangement
    private final DoubleProperty railWidth = new SimpleDoubleProperty();
    private final DoubleProperty railRow = new SimpleDoubleProperty();
    // 0 to 1 the modal rail's scrim
    private final DoubleProperty railFade = new SimpleDoubleProperty();
    private final Timeline railMotion = new Timeline();
    // the iPad's tab sidebar over the pages as of the last apply, sliding out after it closed, on railFade
    private boolean railOver;
    private boolean railSliding;
    private boolean railCrossFade;
    private final SpringTransition railSlide = new SpringTransition(SLIDE_PRECISION, railFade::set);
    // in the frame's left in place of the rail, null while the drawer is modal
    private SideSheet tiledDrawer;
    // the drawer's items on the rail in place of the tabs, null for the tabs
    private List<Shell.Tab> drawerTabs;
    // [px] the home indicator as of the last apply where the pages' areas keep out of it instead of the frame, else 0
    private double areaBottom;

    // Material's menu_open, the menu button of the expanded rail
    static final Icon MENU_OPEN = Icon.ofPath("menu-open", Icons.MENU.getText(), "M4 7h11M4 12h8M4 17h11M20 8l-4 4 4 4");
    // [px] NavigationRailExpandedTokens.ContainerWidthMinimum and ContainerWidthMaximum
    private static final double RAIL_EXPANDED_MIN_WIDTH = 220;
    private static final double RAIL_EXPANDED_MAX_WIDTH = 360;
    // Material's 16 dp between the FAB and the edges of the content
    static final double FAB_MARGIN = 16;
    // [px] FloatingToolbarDefaults.ScreenOffset (FloatingToolbar.kt:690, androidx-main 0fdef378)
    static final double SCREEN_OFFSET = 16;
    static final double IOS_TOOLBAR_INTO_SAFE_AREA = 6;
    // [px] UIKit's ScrollEdgeEffectView at the top reaches 40 pt below the navigation bar's 113 (153 pt, iPhone 14 Pro,
    // iOS 27), for the top bar's fade and also used for the bottom one
    static final double EDGE_FADE_REACH = 40;
    // [px] the row of the tab bar at the top, the library's iOS bar row ($bar-height), where UIKit's is 54 pt (T 86
    // below a safe area of 32 on the iPad)
    private static final double TOP_TAB_ROW = 44;
    private static final Insets BESIDE_LIST = new Insets(0, 0, 0, ListDetailPage.LIST_WIDTH);
    // a rail without a header, whose items start below the top space
    private static final PseudoClass HEADLESS = PseudoClass.getPseudoClass("headless");
    private static final PseudoClass MODAL = PseudoClass.getPseudoClass("modal");
    private static final double SLIDE_PRECISION = 0.001;
    private static final PseudoClass SAFE_AREA = PseudoClass.getPseudoClass("safe-area");
    private static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");

}

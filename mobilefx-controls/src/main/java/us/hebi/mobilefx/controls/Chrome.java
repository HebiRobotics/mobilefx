package us.hebi.mobilefx.controls;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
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
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The frame of a {@link Shell} around its pages: the tab bar or a page's bottom bar, below the pages or
 * floating over their end as UIKit's with a fade behind, Material's navigation rail or a tiled drawer, the FAB or its
 * twins, and their paddings for the safe area
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class Chrome {

    Chrome(Shell shell, StackPane pages) {
        this.shell = shell;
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
        // only what the theme draws of it, the page takes the touches beside and below UITabBar's capsule
        tabBar.setPickOnBounds(false);
        frame.setBottom(tabBar);
        // then hidden as without the fade
        tabBarFade.setOnFinished(e -> {
            tabBarFading = false;
            shell.applyChrome();
        });
        rail.getStyleClass().add("rail");
        railFab.getStyleClass().add("fab-slot");
        railItems.getStyleClass().add("items");
        rail.getChildren().addAll(railFab, railItems);
        Nodes.setShown(rail, false);
        frame.setLeft(rail);
    }

    BorderPane getFrame() {
        return frame;
    }

    // the pages and the bar that floats over them, in the frame
    StackPane getBody() {
        return body;
    }

    // [px] how far the bar and the system's bar below it cover the end of the pages, 0 for one below them and for a
    // tab bar over a page that hides it
    double getFloatingHeight() {
        var bar = floating.getBottom();
        if (bar == null || !bar.isVisible() || bar == tabBar && tabBarOver) {
            return 0;
        }
        var margin = BorderPane.getMargin(bar);
        return floating.snapSizeY(bar.prefHeight(-1) + (margin == null ? 0 : margin.getBottom()));
    }

    // UIKit's scroll edge effect under a bar that floats over the end of the page, from the bottom to
    // EDGE_FADE_REACH above the bar, none while the keyboard takes the inset. In the shell's layout.
    void sizeEdgeFade(double inset) {
        edgeFade.setPrefHeight(inset > 0 ? getFloatingHeight() + EDGE_FADE_REACH : 0);
        listEdgeFade.setPrefHeight(edgeFade.getPrefHeight());
    }

    Region getTabBar() {
        return tabBar;
    }

    // see TabBarMinimize
    void minimizeTabBar(double progress, Node selected) {
        tabBar.minimize(progress, selected);
    }

    // UITabBarController's tab bar shows at once at the start of a swipe back to a page with it, true until the
    // swipe ends. Takes effect with the next apply.
    void holdTabBar(boolean held) {
        tabBarHeld = held;
    }

    // UITabBarController's tab bar fades out in place under a pushed page that hides it, from the next apply
    void fadeOutTabBar() {
        fadeTabBar = true;
    }

    void addTab(Node button) {
        tabButtons.add(button);
        (railShown ? railItems : tabBar).getChildren().add(button);
        HBox.setHgrow(button, Priority.ALWAYS);
    }

    boolean isVisible() {
        return visible;
    }

    void setVisible(boolean visible) {
        this.visible = visible;
    }

    // The only place that shows or hides the bars and pads them for the safe area. A hidden bar's edge pads
    // the frame instead. Also shows or hides the FAB or its twin.
    void apply(Page page) {
        var panes = Shell.panes(page);
        var bottomBar = Shell.bottomPane(page).getBottomBar();
        Region bottom = bottomBar != null ? bottomBar : tabBar;
        boolean material = shell.isMaterial();
        // UIKit's bars float over the end of the page, which scrolls on under them, except in landscape, and Material's
        // bottom app bar that scrolls away
        boolean compact = shell.compactProperty().get();
        if (bottomBar != null) {
            bottomBar.arrange(!material);
        }
        boolean floats = !material && !compact || bottomBar != null && bottomBar.exits()
                || bottomBar == null && material && shell.isTabBarMinimizesOnScroll();
        var slot = floats ? floating : frame;
        var other = floats ? frame : floating;
        if (slot.getBottom() != bottom) {
            other.setBottom(null);
            slot.setBottom(bottom);
        }
        // one tab shows neither bar nor rail, as an app of one stack on both platforms, nor does a tiled drawer, whose
        // items are the destinations
        boolean tabs = tabButtons.size() > 1 && tiledDrawer == null;
        // the tabs on Material's navigation rail from the medium width on, iOS keeps the tab bar as UITabBar does
        boolean showRail = tabs && material && shell.widthClassProperty().get() != Shell.WidthClass.COMPACT;
        if (showRail != railShown) {
            railShown = showRail;
            (showRail ? railItems : tabBar).getChildren().setAll(tabButtons);
        }
        boolean bottomVisible = visible && (bottomBar != null || tabs && !showRail && page.isTabBarVisible());
        // a tab bar over a page that hides it keeps its place, at full opacity while it is held or as it fades out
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
        Nodes.setShown(bottom, bottomVisible);
        Nodes.setShown(rail, visible && showRail && page.isTabBarVisible());
        // the FAB on top of the rail, as a twin without the label, the list's beside its detail
        var first = panes.getFirst();
        boolean fabInRail = showRail && first.getFab() != null && first.getBottomBar() == null;
        for (Page pane : panes) {
            Nodes.setShown(pane.getTopAppBar(), visible && pane.isTopAppBarVisible());
            pane.getTopAppBar().setMaterial(material);
            if (pane.getTopAppBar().isTransparent() != pane.isTopAppBarTransparent()) {
                pane.getTopAppBar().setTransparent(pane.isTopAppBarTransparent());
                // the content runs up under the bar or goes back below it, see Shell.area
                if (pane.getContent() != null && pane.getContent().getParent() instanceof Parent area) {
                    area.requestLayout();
                }
            }
            if (pane.getFab() != null) {
                pane.getFab().setMaterial(material);
                Nodes.setShown(pane.getFab(),
                        visible ? material && !(fabInRail && pane == first) : pane.isFabVisibleWithoutChrome());
                Nodes.setShown(pane.getFab().toolbarButton(), !material);
            }
        }
        railFab.getChildren().setAll(fabInRail ? List.of(first.getFab().railButton()) : List.of());
        Nodes.setShown(railFab, fabInRail);
        // a tiled list's fade apart from its detail's, as UIKit's edge effect is each scroll view's
        boolean tiled = panes.size() > 1;
        var last = panes.getLast();
        listEdge.follow(tiled ? Shell.scroller(first.getScroller()) : null, tiled ? first.getTopAppBar().getEdgeFade() : null);
        listEdgeFade.pseudoClassStateChanged(Shell.GROUPED, tiled && first.isGrouped());
        Nodes.setShown(listEdgeFade, tiled);
        var margin = tiled ? BESIDE_LIST : null;
        if (StackPane.getMargin(edgeFade) != margin) {
            StackPane.setMargin(edgeFade, margin);
        }
        edge.follow(Shell.scroller(last.getScroller()), last.getTopAppBar().getEdgeFade());
        edgeFade.pseudoClassStateChanged(Shell.GROUPED, last.isGrouped());

        var insets = shell.getAppliedSafeArea();
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        // a page under the system bars takes the whole window and keeps out of them itself
        boolean under = page.isExtendsUnderSystemBars();
        page.setSafeArea(none || !under ? Insets.EMPTY : insets);
        frame.setPadding(none || under ? Insets.EMPTY : new Insets(
                visible ? 0 : insets.getTop(), insets.getRight(),
                bottomVisible ? 0 : insets.getBottom(), insets.getLeft()));
        boolean sides = under && (insets.getLeft() > 0 || insets.getRight() > 0);
        boolean railVisible = visible && showRail && page.isTabBarVisible();
        boolean drawerVisible = visible && tiledDrawer != null;
        if (tiledDrawer != null) {
            Nodes.setShown(tiledDrawer, visible);
        }
        double left = under && !railVisible && !drawerVisible ? insets.getLeft() : 0;
        double right = under ? insets.getRight() : 0;
        double bottomEdge = under && !bottomVisible ? insets.getBottom() : 0;
        boolean barsShown = panes.stream().allMatch(pane -> visible && pane.isTopAppBarVisible());
        page.setSafeArea(under ? new Insets(barsShown ? 0 : insets.getTop(), right, bottomEdge, left) : Insets.EMPTY);
        // UIKit's bars float over the home indicator where the stylesheet puts them, the tab bar except in landscape.
        // Android's navigation bar holds buttons there, so on an Android phone they float above it.
        var tabInset = none || floats && !material ? null : new Insets(0, 0, insets.getBottom(), 0);
        padForSafeArea(tabBar, sides ? new Insets(0, insets.getRight(), tabInset == null ? 0 : insets.getBottom(), insets.getLeft()) : tabInset);
        BorderPane.setMargin(bottom, none || !floats || material || !Motion.ANDROID ? null : new Insets(0, 0, insets.getBottom(), 0));
        if (bottomBar != null) {
            var barInset = none || !material ? null : new Insets(0, 0, insets.getBottom(), 0);
            padForSafeArea(bottomBar, sides ? new Insets(0, insets.getRight(), barInset == null ? 0 : insets.getBottom(), insets.getLeft()) : barInset);
        }
        for (Page pane : panes) {
            // a list beside its detail keeps out of the start edge, the detail out of the end
            double start = pane == first ? left : 0;
            double end = pane == last ? right : 0;
            padForSafeArea(pane.getTopAppBar(), none ? null : new Insets(insets.getTop(), end, 0, start));
            // the content's area below the status bar in place of a hidden top bar, see Shell.fill
            if (pane.getContent() != null && pane.getContent().getParent() instanceof Region area) {
                padForSafeArea(area, none || under || !visible || pane.isTopAppBarVisible() ? null : new Insets(insets.getTop(), 0, 0, 0));
            }
        }
        padForSafeArea(rail, none ? null : new Insets(insets.getTop(), 0, 0, under ? insets.getLeft() : 0));
        // as the rail, and out of the bottom edge of a page under the system bars, which the frame does not pad
        if (tiledDrawer != null) {
            padForSafeArea(tiledDrawer.getPanel(), none ? null
                    : new Insets(insets.getTop(), 0, under ? insets.getBottom() : 0, under ? insets.getLeft() : 0));
        }
    }

    // the drawer beside the pages in the rail's place, null for the rail
    void tileDrawer(SideSheet drawer) {
        // hidden with the chrome, the modal one shows again
        if (tiledDrawer != null) {
            Nodes.setShown(tiledDrawer, true);
        }
        tiledDrawer = drawer;
        frame.setLeft(drawer != null ? drawer : rail);
    }

    // Material's margin of a FAB over the content, and the safe area of a page under the system bars
    static Insets fabMargin(Page page) {
        var safe = page.getSafeArea();
        return new Insets(FAB_MARGIN, FAB_MARGIN + safe.getRight(), FAB_MARGIN + safe.getBottom(), FAB_MARGIN + safe.getLeft());
    }

    // The panel reaches under the status bar and the bottom edge's bars, its body stays out of them and
    // out of a cutout on the panel's side
    void padSideSheet(SideSheet side) {
        var insets = Shell.safeArea(shell);
        padForSafeArea(side.getPanel(), insets == null || insets.equals(Insets.EMPTY) ? null : new Insets(insets.getTop(),
                side.isStart() ? 0 : insets.getRight(), insets.getBottom(), side.isStart() ? insets.getLeft() : 0));
    }

    // Under the status bar on iOS, above the tab bar or the gesture area on Android and above a FAB as
    // Material anchors it, also without a safe area. Again in the shell's layout, with the sizes of its pulse.
    void padSnackbar(Snackbar snackbar) {
        var insets = Objects.requireNonNullElse(Shell.safeArea(shell), Insets.EMPTY);
        if (shell.isMaterial()) {
            double below = insets.getBottom();
            // Material's bar floats only while it scrolls away
            var bottom = (Region) (frame.getBottom() != null ? frame.getBottom() : floating.getBottom());
            if (bottom.isVisible()) {
                below = bottom.prefHeight(-1);
            }
            var page = shell.getCurrentPage() == null ? null : Shell.bottomPane(shell.getCurrentPage());
            if (page != null && page.getFab() != null && page.getFab().isVisible() && page.getBottomBar() == null) {
                below += FAB_MARGIN + page.getFab().prefHeight(-1);
            }
            // its own padding above what is below it
            SafeArea.of(snackbar).set(new Insets(0, insets.getRight(), 0, insets.getLeft()), below);
        } else {
            padForSafeArea(snackbar, new Insets(insets.getTop(), insets.getRight(), 0, insets.getLeft()));
        }
    }

    // A pane's fade at the bottom and its top bar's, which tell about the content of its ScrollPane or ListView
    private static final class ScrollEdge {

        ScrollEdge(Region fade) {
            this.fade = fade;
        }

        void follow(Parent scroller, Region topFade) {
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
            show();
        }

        // :content-under while the content runs on below the viewport, i.e. under the bar, or for the top bar's fade
        // above it. Kept as it was until the scroller's layout has sized the content.
        private void show() {
            if (scroller != null && scroller.isNeedsLayout()) {
                return;
            }
            var flow = scroller instanceof ListView<?> list ? flow(list) : null;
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
        // the pane's top bar's, which the shell puts under it
        private Region topFade;
        private Parent scroller;
        private ScrollingVirtualFlow<?> flow;
        private final ChangeListener<Object> changed = (obs, old, value) -> show();

    }

    private static ScrollingVirtualFlow<?> flow(ListView<?> list) {
        if (list.getSkin() instanceof SkinBase<?> skin) {
            for (var child : skin.getChildren()) {
                if (child instanceof ScrollingVirtualFlow<?> flow) {
                    return flow;
                }
            }
        }
        return null;
    }

    // Pads the node per side with the larger of the stylesheet's padding and the inset, which takes the edge it
    // covers. Null leaves the stylesheet's.
    static void padForSafeArea(Region node, Insets inset) {
        SafeArea.of(node).set(inset, 0);
    }

    // UITabBar's capsule, which TabBarMinimize shrinks from the whole bar to the selected tab at the leading edge, as wide
    // as it is high in the margins of its fill. The tabs keep where they were in the whole bar, the selected one moves
    // and narrows to a circle in the minimized capsule.
    private static final class TabBar extends HBox {

        TabBar() {
            // tabs added, removed or moved to the rail
            getChildren().addListener((ListChangeListener<Node>) change -> whole.clear());
        }

        void minimize(double progress, Node selected) {
            this.progress = progress;
            this.selected = selected;
            requestLayout();
            if (getParent() != null) {
                getParent().requestLayout();
            }
        }

        @Override
        protected double computeMinWidth(double height) {
            return progress > 0 ? Math.min(super.computeMinWidth(height), computeMaxWidth(height)) : super.computeMinWidth(height);
        }

        @Override
        protected double computeMaxWidth(double height) {
            if (progress > 0 && getParent() instanceof Region) {
                double whole = wholeWidth();
                var fill = fill();
                double minimized = getHeight() + fill.getLeft() + fill.getRight() - fill.getTop() - fill.getBottom();
                return Math.max(0, whole - progress * (whole - minimized));
            }
            return super.computeMaxWidth(height);
        }

        @Override
        protected void layoutChildren() {
            if (progress == 0 || whole.isEmpty() || wholeWidth() != capturedWidth) {
                // a minimized bar lays the tabs out at the whole bar's width once, e.g. after a rotation
                double width = getWidth();
                capturedWidth = wholeWidth();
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
            var fill = fill();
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

        // [px] the parent's content width, which the whole bar fills
        private double wholeWidth() {
            return getParent() instanceof Region parent
                    ? parent.getWidth() - parent.snappedLeftInset() - parent.snappedRightInset() : getWidth();
        }

        // the insets of the topmost fill, the capsule's
        private Insets fill() {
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

    }

    // A node's safe area, kept apart from the stylesheet's padding, which follows the platform and states such as
    // :compact. :safe-area takes off the :ios rules that stand in for the iPhone 14 Pro's safe area. Each time CSS
    // sets the padding, which is before the layout pass, it is taken as the stylesheet's and the safe area goes back
    // over it, with an inline style's origin so the next pass that styles the node sets the stylesheet's again.
    private static final class SafeArea implements ChangeListener<Insets> {

        static SafeArea of(Region node) {
            return (SafeArea) node.getProperties().computeIfAbsent(SafeArea.class, key -> new SafeArea(node));
        }

        @SuppressWarnings("unchecked")
        private SafeArea(Region node) {
            this.node = node;
            padding = (StyleableProperty<Insets>) node.paddingProperty();
            theme = node.getPadding();
            themeOrigin = padding.getStyleOrigin();
            node.paddingProperty().addListener(this);
        }

        // null for none, below adds to the bottom
        void set(Insets inset, double below) {
            if (Objects.equals(inset, this.inset) && below == this.below) {
                return;
            }
            this.inset = inset;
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
                    padding.applyStyle(StyleOrigin.INLINE, new Insets(Math.max(theme.getTop(), inset.getTop()),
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
        private double below;
        private boolean applying;

    }

    private final Shell shell;
    private final BorderPane frame = new BorderPane();
    private final StackPane body = new StackPane();
    // holds the bottom bar while it floats over the pages, the frame's own slot holds it otherwise
    private final BorderPane floating = new BorderPane();
    // between the pages and the floating bar, the stylesheet draws it on iOS
    private final Region edgeFade = new Region();
    private final ScrollEdge edge = new ScrollEdge(edgeFade);
    // the same over a tiled list, the other beside it over the detail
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
    private final VBox rail = new VBox();
    private final StackPane railFab = new StackPane();
    private final VBox railItems = new VBox();
    private final List<Node> tabButtons = new ArrayList<>();
    private boolean visible = true;
    private boolean railShown;
    // in the frame's left in place of the rail, null while the drawer is modal
    private SideSheet tiledDrawer;

    // Material's 16 dp between the FAB and the edges of the content
    static final double FAB_MARGIN = 16;
    // [px] UIKit's ScrollEdgeEffectView at the top reaches 40 pt below the navigation bar's 113 (153 pt, iPhone 14 Pro,
    // MotionRef), for the top bar's fade and taken for the bottom one
    static final double EDGE_FADE_REACH = 40;
    private static final Insets BESIDE_LIST = new Insets(0, 0, 0, ListDetailPage.LIST_WIDTH);
    private static final PseudoClass SAFE_AREA = PseudoClass.getPseudoClass("safe-area");
    private static final PseudoClass CONTENT_UNDER = PseudoClass.getPseudoClass("content-under");

}

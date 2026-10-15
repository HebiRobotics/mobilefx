package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The frame of a {@link Shell} around its pages: the tab bar or a page's bottom bar, below the pages or
 * floating over their end as UIKit's, Material's navigation rail, the FAB or its twins, and their paddings
 * for the safe area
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
        body.getChildren().addAll(pages, floating);
        frame.setCenter(body);
        tabBar.getStyleClass().add("tab-bar");
        // only what the theme draws of it, the page takes the touches beside and below UITabBar's capsule
        tabBar.setPickOnBounds(false);
        frame.setBottom(tabBar);
        rail.getStyleClass().add("rail");
        railFab.getStyleClass().add("fab-slot");
        railItems.getStyleClass().add("items");
        rail.getChildren().addAll(railFab, railItems);
        setBarVisible(rail, false);
        frame.setLeft(rail);
    }

    BorderPane getFrame() {
        return frame;
    }

    // the pages and the bar that floats over them, in the frame
    StackPane getBody() {
        return body;
    }

    // [px] how far the bar covers the end of the pages, 0 for one below them
    double getFloatingHeight() {
        var bar = floating.getBottom();
        return bar != null && bar.isVisible() ? floating.snapSizeY(bar.prefHeight(-1)) : 0;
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

    // The only place that shows or hides the bars and pads them for the safe area. Inline styles beat
    // the stylesheet, so these repeat the other paddings of the .top-bar, .tab-bar and .snackbar rules.
    // A hidden bar's edge pads the frame instead. Also shows or hides the FAB or its twin.
    void apply(Page page) {
        var bottomBar = page.getBottomBar();
        Region bottom = bottomBar != null ? bottomBar : tabBar;
        boolean material = shell.isMaterial();
        // UIKit's bars float over the end of the page, which scrolls on under them, except in landscape
        boolean compact = shell.compactProperty().get();
        boolean floats = !material && !compact;
        var slot = floats ? floating : frame;
        var other = floats ? frame : floating;
        if (slot.getBottom() != bottom) {
            other.setBottom(null);
            slot.setBottom(bottom);
        }
        // the tabs on Material's navigation rail from the medium width on, iOS keeps the tab bar as UITabBar does
        boolean showRail = material && shell.widthClassProperty().get() != Shell.WidthClass.COMPACT;
        if (showRail != railShown) {
            railShown = showRail;
            (showRail ? railItems : tabBar).getChildren().setAll(tabButtons);
        }
        boolean bottomVisible = visible && (bottomBar != null || !showRail && !page.isFullScreen());
        setBarVisible(bottom, bottomVisible);
        setBarVisible(rail, visible && showRail && !page.isFullScreen());
        setBarVisible(page.getTopBar(), visible);
        // the FAB on top of the rail, as a twin without the label
        boolean fabInRail = showRail && page.getFab() != null && bottomBar == null;
        if (page.getFab() != null) {
            setBarVisible(page.getFab(), visible && material && !fabInRail);
            setBarVisible(page.getFab().toolbarButton(), !material);
        }
        railFab.getChildren().setAll(fabInRail ? List.of(page.getFab().railButton()) : List.of());
        setBarVisible(railFab, fabInRail);
        if (bottomBar != null) {
            bottomBar.arrange(!material);
        }

        var insets = shell.getAppliedSafeArea();
        boolean none = insets == null || insets.equals(Insets.EMPTY);
        frame.setPadding(none ? Insets.EMPTY : new Insets(
                visible ? 0 : insets.getTop(), insets.getRight(),
                bottomVisible ? 0 : insets.getBottom(), insets.getLeft()));
        // UIKit's bars float over the home indicator where the stylesheet puts them, the tab bar except in landscape
        tabBar.setStyle(none || floats ? "" : compact
                ? padding(0, 0, Math.max(2, insets.getBottom()), 0)
                : padding(4, 0, Math.max(8, insets.getBottom()), 0));
        if (bottomBar != null) {
            bottomBar.setStyle(none || !material ? "" : padding(0, 0, insets.getBottom(), 0));
        }
        page.getTopBar().setStyle(none ? "" : padding(insets.getTop(), 4, 0, 4));
        rail.setStyle(none ? "" : padding(insets.getTop(), 0, 0, 0));
    }

    // The panel reaches under the status bar and the bottom edge's bars, its body stays out of them and
    // out of a cutout on the panel's side
    void padSideSheet(SideSheet side) {
        var insets = Shell.safeArea(shell);
        side.getPanel().setStyle(insets == null || insets.equals(Insets.EMPTY) ? "" : padding(insets.getTop(),
                side.isStart() ? 0 : insets.getRight(), insets.getBottom(), side.isStart() ? insets.getLeft() : 0));
    }

    // Under the status bar on iOS, above the tab bar or the gesture area on Android and above a FAB as
    // Material anchors it, also without a safe area
    void padSnackbar(Snackbar snackbar) {
        var insets = Objects.requireNonNullElse(Shell.safeArea(shell), Insets.EMPTY);
        if (shell.isMaterial()) {
            double below = insets.getBottom();
            // Material's bar never floats
            var bottom = (Region) frame.getBottom();
            if (bottom.isVisible()) {
                // with the padding applyChrome may have set a moment ago
                bottom.applyCss();
                below = bottom.prefHeight(-1);
            }
            var page = shell.getCurrentPage();
            if (page != null && page.getFab() != null && page.getFab().isVisible() && page.getBottomBar() == null) {
                page.getFab().applyCss();
                below += FAB_MARGIN + page.getFab().prefHeight(-1);
            }
            snackbar.setStyle(padding(0, Math.max(16, insets.getRight()), below + 16, Math.max(16, insets.getLeft())));
        } else {
            snackbar.setStyle(padding(Math.max(8, insets.getTop()), Math.max(8, insets.getRight()), 8, Math.max(8, insets.getLeft())));
        }
    }

    static void setBarVisible(Node bar, boolean visible) {
        bar.setVisible(visible);
        bar.setManaged(visible);
    }

    static String padding(double top, double right, double bottom, double left) {
        return "-fx-padding: " + top + "px " + right + "px " + bottom + "px " + left + "px;";
    }

    private final Shell shell;
    private final BorderPane frame = new BorderPane();
    private final StackPane body = new StackPane();
    // holds the bottom bar while it floats over the pages, the frame's own slot holds it otherwise
    private final BorderPane floating = new BorderPane();
    private final HBox tabBar = new HBox();
    // takes the tab buttons from the tab bar while it shows
    private final VBox rail = new VBox();
    private final StackPane railFab = new StackPane();
    private final VBox railItems = new VBox();
    private final List<Node> tabButtons = new ArrayList<>();
    private boolean visible = true;
    private boolean railShown;

    // Material's 16 dp between the FAB and the edges of the content
    static final double FAB_MARGIN = 16;

}

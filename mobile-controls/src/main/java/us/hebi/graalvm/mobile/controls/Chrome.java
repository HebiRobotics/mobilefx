package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * The frame of a {@link Shell} around its pages: the tab bar or a page's bottom bar, Material's navigation
 * rail, the FAB or its twins, and their paddings for the safe area
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class Chrome {

    Chrome(Shell shell, StackPane pages) {
        this.shell = shell;
        frame.getStyleClass().add("frame");
        frame.setCenter(pages);
        tabBar.getStyleClass().add("tab-bar");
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
    // the stylesheet, so these repeat the other paddings of the .top-bar, .tab-bar, .bottom-sheet,
    // .action-sheet and .snackbar rules. A hidden bar's edge pads the frame instead. Also shows or
    // hides the FAB or its twin.
    void apply(Page page, ScrollPane sheet) {
        var bottomBar = page.getBottomBar();
        Region bottom = bottomBar != null ? bottomBar : tabBar;
        if (frame.getBottom() != bottom) {
            frame.setBottom(bottom);
        }
        boolean material = shell.isMaterial();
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
        boolean compact = shell.compactProperty().get();
        boolean floating = !material && !compact;
        tabBar.setStyle(none || floating ? "" : compact
                ? padding(0, 0, Math.max(2, insets.getBottom()), 0)
                : padding(4, 0, Math.max(8, insets.getBottom()), 0));
        if (bottomBar != null) {
            bottomBar.setStyle(none || !material ? "" : padding(0, 0, insets.getBottom(), 0));
        }
        page.getTopBar().setStyle(none ? "" : padding(insets.getTop(), 4, 0, 4));
        rail.setStyle(none ? "" : padding(insets.getTop(), 0, 0, 0));
        if (sheet != null) {
            // a card in the middle stays out of the status bar as well
            boolean centered = StackPane.getAlignment(sheet) == Pos.CENTER;
            sheet.getContent().setStyle(none ? "" : padding(centered ? Math.max(16, insets.getTop()) : 8, 0, Math.max(16, insets.getBottom()), 0));
        }
        for (Node child : shell.getChildren()) {
            if (child instanceof Snackbar snackbar) {
                padSnackbar(snackbar);
            } else if (child instanceof SideSheet side) {
                padSideSheet(side);
            }
        }
    }

    // The panel reaches under the status bar and the bottom edge's bars, its body stays out of them and
    // out of a cutout on the panel's side
    void padSideSheet(SideSheet side) {
        var insets = shell.getAppliedSafeArea();
        side.getPanel().setStyle(insets == null || insets.equals(Insets.EMPTY) ? "" : padding(insets.getTop(),
                side.isStart() ? 0 : insets.getRight(), insets.getBottom(), side.isStart() ? insets.getLeft() : 0));
    }

    // Under the status bar on iOS, above the tab bar or the gesture area on Android and above a FAB as
    // Material anchors it, also without a safe area
    void padSnackbar(Snackbar snackbar) {
        var insets = shell.getAppliedSafeArea() == null ? Insets.EMPTY : shell.getAppliedSafeArea();
        if (shell.isMaterial()) {
            double below = insets.getBottom();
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

    private static String padding(double top, double right, double bottom, double left) {
        return "-fx-padding: " + top + "px " + right + "px " + bottom + "px " + left + "px;";
    }

    private final Shell shell;
    private final BorderPane frame = new BorderPane();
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

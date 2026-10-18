package us.hebi.mobile.ui.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobile.ui.controls.MobileRoot.Layer;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The root's overlayShowing: true for a sheet, dialog, popover, an app's own overlay or a menu until it left its
 * layer, false for a snackbar and a tooltip.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class OverlayShowingTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void eachCoveringOverlay() {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            var changes = new ArrayList<Boolean>();
            root.overlayShowingProperty().addListener((obs, old, showing) -> changes.add(showing));
            assertFalse(root.isOverlayShowing());

            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            assertTrue(root.isOverlayShowing(), "sheet");
            sheet.hide();
            assertFalse(root.isOverlayShowing(), "sheet hidden");

            var dialog = SceneDialog.message("Delete?", null, ButtonType.OK, ButtonType.CANCEL);
            dialog.show(content, result -> {
            });
            assertTrue(root.isOverlayShowing(), "dialog");
            dialog.cancel();
            assertFalse(root.isOverlayShowing(), "dialog cancelled");

            var popover = new Popover(new Label("Content"));
            popover.show(button);
            assertTrue(root.isOverlayShowing(), "popover");
            popover.hide();
            assertFalse(root.isOverlayShowing(), "popover hidden");

            var own = new Region();
            root.showOverlay(own);
            assertTrue(root.isOverlayShowing(), "the app's own");
            root.hideOverlay(own);
            assertFalse(root.isOverlayShowing(), "the app's own hidden");

            SceneMenu.show(new ContextMenu(new MenuItem("Copy")), button, 100, 100);
            assertEquals(1, root.getLayer(Layer.MENU).children().size());
            assertTrue(root.isOverlayShowing(), "menu");
            assertTrue(root.back());
            assertTrue(root.getLayer(Layer.MENU).children().isEmpty());
            assertFalse(root.isOverlayShowing(), "menu closed");

            assertEquals(List.of(true, false, true, false, true, false, true, false, true, false), changes);
        });
    }

    // a preview must not blink on every toast
    @TestFx
    public void snackbarsAndTooltipsDoNotCount() {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            new Snackbar("Deleted").show(content);
            assertEquals(1, root.getLayer(Layer.SNACKBAR).children().size());
            assertFalse(root.isOverlayShowing(), "snackbar");

            var tooltip = new SceneTooltip(new Tooltip("Tip"), button, () -> {
            });
            tooltip.show(root);
            assertTrue(tooltip.isShowing());
            assertFalse(root.isOverlayShowing(), "tooltip");
            tooltip.dismiss();
            assertFalse(root.isOverlayShowing());
        });
    }

    @TestFx
    public void staysTrueWhileAnotherShows() {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            var popover = new Popover(new Label("Content"));
            popover.show(button);
            assertTrue(root.isOverlayShowing());
            popover.hide();
            assertTrue(root.isOverlayShowing(), "the sheet still shows");
            sheet.hide();
            assertFalse(root.isOverlayShowing());
        });
    }

    // until the last of stacked sheets left, whichever closes first
    @TestFx
    public void staysTrueUntilTheLastStackedSheet() {
        for (boolean lowerFirst : new boolean[]{false, true}) {
            FxPlatform.runAndWait(() -> {
                var content = new StackPane();
                var root = root(content);
                var lower = ModalSheet.show(content, new BottomSheet("Settings"), null);
                var upper = ModalSheet.show(content, new BottomSheet("Rate"), null);
                assertEquals(2, root.getLayer(Layer.SHEET).children().size());
                (lowerFirst ? lower : upper).hide();
                assertTrue(root.isOverlayShowing(), "one still shows");
                (lowerFirst ? upper : lower).hide();
                assertFalse(root.isOverlayShowing());
            });
        }
    }

    // until the sheet left its layer, not as it starts to leave
    @TestFx
    public void falseAfterTheExitAnimation() {
        FxPlatform.runAndWait(() -> {
            var content = new StackPane();
            var root = root(content);
            root.getScene().getPreferences().setReducedMotion(false);
            var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
            sheet.finishMotion();
            sheet.hide();
            assertFalse(sheet.isShowing());
            assertNotNull(sheet.getParent(), "still closing");
            assertTrue(root.isOverlayShowing(), "while it closes");
            sheet.finishMotion();
            assertNull(sheet.getParent());
            assertFalse(root.isOverlayShowing());
        });
    }

    // under reduced motion, so an overlay is there and gone at once
    private static MobileRoot root(Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        return root;
    }

    private static final double WIDTH = 700;
    private static final double HEIGHT = 800;

}

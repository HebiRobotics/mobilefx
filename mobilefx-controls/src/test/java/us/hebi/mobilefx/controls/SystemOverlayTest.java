package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAttribute;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The system overlay of the root. It has the size of the root and is above a sheet, a popover, and a menu. It only
 * takes the touches that its nodes pick, does not count for overlayShowing, and back does not close it.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class SystemOverlayTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void rejectsOverlayPickingOnBounds() {
        FxTestToolkit.runAndWait(() -> {
            var root = root(new StackPane());
            assertThrows(IllegalArgumentException.class, () -> root.showSystemOverlay(new Region()));
        });
    }

    @FxTest
    public void showsAboveAllOverlays() {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Open");
            var content = new StackPane(button);
            var root = root(content);
            var bars = new Region();
            bars.setPickOnBounds(false);
            root.showSystemOverlay(bars);
            assertFalse(root.isOverlayShowing(), "alone");
            assertFalse(((List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN)).contains(bars.getParent()),
                    "not read as the app's");

            ModalSheet.show(content, new BottomSheet("Sheet"), null);
            new Popover(new Label("Content")).show(button);
            SceneMenu.show(new ContextMenu(new MenuItem("Copy")), button, 100, 100);
            root.layout();
            var layers = root.getChildrenUnmodifiable();
            var layer = (Parent) layers.get(layers.size() - 1);
            assertSame(layer, bars.getParent(), "on the root's topmost layer");
            assertFalse(((List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN)).contains(layer),
                    "not read above a modal sheet either");
            assertEquals(List.of(bars), layer.getChildrenUnmodifiable());
            assertFalse(layer.isPickOnBounds(), "takes only what its overlay picks");
            assertEquals(WIDTH, bars.getWidth());
            assertEquals(HEIGHT, bars.getHeight());

            assertTrue(root.back(), "the menu");
            assertTrue(root.back(), "the popover");
            assertTrue(root.back(), "the sheet");
            assertFalse(root.back(), "none for back");
            assertSame(layer, bars.getParent(), "back leaves it");
            assertFalse(root.isOverlayShowing(), "with the others gone");
            root.hideSystemOverlay(bars);
            assertNull(bars.getParent());
        });
    }

    // under reduced motion, so an overlay is there and gone at once
    private static MobileRoot root(StackPane content) {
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

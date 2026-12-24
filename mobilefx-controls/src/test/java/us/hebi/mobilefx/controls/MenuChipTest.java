package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A MenuChip has the minimum touch target of the platform and an arrow at the end. A tap opens its items with the same
 * touch skin as a MenuButton, and the chip is selected while one of its check items is.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class MenuChipTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void chipWithItsArrow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var chip = new MenuChip("Size", new MenuItem("Small"), new MenuItem("Large"));
                layOut(chip, platform);
                assertEquals(List.of("menu-button", "chip", "menu-chip", TextRole.CHIP.getStyleClass()), chip.getStyleClass());
                assertInstanceOf(TouchMenuButtonSkin.class, chip.getSkin(), platform.name());
                assertEquals(platform.isIos() ? 44 : 48, chip.getHeight(), platform.name());
                var arrow = (Region) chip.lookup(".arrow-button");
                assertTrue(arrow.isVisible(), platform.name());
                assertTrue(arrow.getWidth() > 0, platform.name());
                if (platform.isAndroid()) {
                    // the 18 dp icon 8 dp after the text and 8 dp from the end
                    assertEquals(26, arrow.getWidth(), 1, "snapped to whole pixels");
                    assertEquals(8, chip.getWidth() - arrow.getBoundsInParent().getMaxX(), 1);
                    assertEquals(16, chip.lookup(".label").getBoundsInParent().getMinX(), 1);
                }
            });
        }
    }

    @FxTest
    public void tapShowsItsItems() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var chip = new MenuChip("Size", new MenuItem("Small"), new MenuItem("Medium"), new MenuItem("Large"));
                var root = new MobileRoot(new StackPane(chip));
                var scene = new Scene(root, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                root.applyCss();
                root.layout();
                FakeTouch.tap(chip);
                assertTrue(chip.isShowing(), platform.name());
                var menu = root.getLayer(MobileRoot.Layer.MENU).getNodes().stream()
                        .filter(SceneMenu.class::isInstance).map(SceneMenu.class::cast).findFirst().orElseThrow();
                assertEquals(3, menu.getCard().lookupAll(".menu-item").size(), platform.name());
                chip.hide();
            });
        }
    }

    @FxTest
    public void selectedWhileACheckItemIs() {
        FxTestToolkit.runAndWait(() -> {
            var small = new CheckMenuItem("Small");
            var large = new CheckMenuItem("Large");
            var chip = new MenuChip("Size", new MenuItem("Any"), small);
            assertFalse(isSelected(chip));
            small.setSelected(true);
            assertTrue(isSelected(chip));
            chip.getItems().add(large);
            small.setSelected(false);
            assertFalse(isSelected(chip));
            large.setSelected(true);
            assertTrue(isSelected(chip));
            chip.getItems().remove(large);
            assertFalse(isSelected(chip), "a removed item no longer counts");
            large.setSelected(false);
            large.setSelected(true);
            assertFalse(isSelected(chip));
        });
    }

    private static boolean isSelected(Node chip) {
        return chip.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected"));
    }

    private static void layOut(Node chip, MobileOs platform) {
        var root = new StackPane(chip);
        var scene = new Scene(root, 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

}

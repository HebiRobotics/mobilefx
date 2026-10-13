package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator of a pulled list is UIRefreshControl's plain spinner on iOS, which turns only while it
 * shows, and Material's disc with the arrow on Android
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PullToRefreshTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    // UIRefreshControl of iOS 27 (r2-check/r2-184644-001.txt): a spoke of 3.67 x 10 pt that ends 15 pt from the middle
    @Test
    public void iosIndicatorIsThePlainSpinner() throws Exception {
        var pull = shown(MobileOs.IOS);
        FxPlatform.runAndWait(() -> {
            var indicator = (Region) pull.getArea().lookup(".pull-indicator");
            var spinner = (ProgressIndicator) indicator.lookup(".progress-indicator");
            var skin = assertInstanceOf(ActivityIndicatorSkin.class, spinner.getSkin());
            assertFalse(indicator.isVisible(), "at rest");
            assertFalse(skin.isAnimating(), "at rest");

            pull.pulled(100);
            pull.getArea().applyCss();
            pull.getArea().layout();
            assertTrue(indicator.isVisible());
            assertTrue(indicator.getBackground() == null || indicator.getBackground().isEmpty(), "no disc");
            assertNull(indicator.getEffect(), "no shadow");
            assertFalse(indicator.lookup(".icon").isVisible(), "no arrow");
            assertTrue(spinner.isVisible());
            assertEquals(30, spinner.getWidth());
            assertEquals(30, spinner.getHeight());
            var spokes = spinner.lookupAll(".spoke").stream().filter(Node::isVisible).map(Region.class::cast).toList();
            assertEquals(8, spokes.size());
            for (Region spoke : spokes) {
                assertEquals(3.67, spoke.getWidth(), 0.5);
                assertEquals(10, spoke.getHeight(), 0.5);
            }
            assertTrue(skin.isAnimating(), "turns while it shows");
            assertNotEquals(0, indicator.getRotate());
            assertEquals(0, indicator.getRotate() + spinner.getRotate(), "the spokes stay upright");

            pull.pulled(0);
            assertFalse(indicator.isVisible());
            assertFalse(skin.isAnimating(), "no frames at rest");
        });
    }

    @Test
    public void androidIndicatorIsTheDiscWithTheArrow() throws Exception {
        var pull = shown(MobileOs.ANDROID);
        FxPlatform.runAndWait(() -> {
            var indicator = (Region) pull.getArea().lookup(".pull-indicator");
            pull.pulled(100);
            pull.getArea().applyCss();
            pull.getArea().layout();
            assertTrue(indicator.isVisible());
            assertEquals(40, indicator.getWidth());
            assertEquals(40, indicator.getHeight());
            assertEquals(20, indicator.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), "the disc");
            assertNotNull(indicator.getEffect(), "its shadow");
            assertTrue(indicator.lookup(".icon").isVisible(), "the arrow");
            var spinner = indicator.lookup(".progress-indicator");
            assertFalse(spinner.isVisible());
            assertFalse(spinner.isManaged());
        });
    }

    private static PullToRefresh shown(MobileOs platform) throws Exception {
        var pull = FxPlatform.runAndWait(() -> {
            var rows = new VBox(new Region());
            rows.setMinHeight(600);
            return new PullToRefresh(new ScrollPane(rows), rows, () -> true);
        });
        FxPlatform.showScene(() -> {
            var scene = new Scene(pull.getArea());
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return scene;
        }, 393, 400);
        FxPlatform.waitForEvents();
        return pull;
    }

}

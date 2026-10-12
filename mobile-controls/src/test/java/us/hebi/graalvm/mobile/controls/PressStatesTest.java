package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Background;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pressed and selected states of Hyperlink and ToggleButton as the themes compute them: on iOS a
 * link without an underline and both dimmed while pressed like a button, on Android an underlined
 * link and the ripple on the plain toggle button but not on chips and segments. No visited colour.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PressStatesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void hyperlink() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var link = new Hyperlink("link");
                var visited = new Hyperlink("visited");
                visited.setVisited(true);
                layOut(platform, link, visited);
                boolean ios = platform == MobileOs.IOS;
                assertEquals(!ios, link.isUnderline(), platform.name());
                assertEquals(link.getTextFill(), visited.getTextFill(), platform.name() + " no visited colour");
                assertEquals(ios ? 44 : 48, link.getHeight(), 0.5, platform.name() + " touch target");
                var fill = link.getTextFill();
                link.arm();
                link.applyCss();
                assertEquals(fill, link.getTextFill(), platform.name());
                assertEquals(!ios, link.isUnderline(), platform.name() + " armed");
                assertEquals(ios ? 0.6 : 1, link.getOpacity(), 1e-6, platform.name() + " armed");
            });
        }
    }

    @Test
    public void iosToggleDimsAndFills() throws Exception {
        FxPlatform.runAndWait(() -> {
            var off = new ToggleButton("off");
            var on = new ToggleButton("on");
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            assertNotEquals(fill(off.getBackground()), fill(on.getBackground()), "selected is filled");
            for (var toggle : new ToggleButton[]{off, on}) {
                toggle.arm();
                toggle.applyCss();
                assertEquals(0.6, toggle.getOpacity(), 1e-6, toggle.getText());
            }
        });
    }

    @Test
    public void androidToggleRipples() throws Exception {
        FxPlatform.runAndWait(() -> {
            var toggle = new ToggleButton("toggle");
            var chip = new Chip("chip");
            var segments = new SegmentedControl("one", "two");
            var on = new Switch();
            layOut(MobileOs.ANDROID, toggle, chip, segments, on);
            assertInstanceOf(RippleToggleButtonSkin.class, toggle.getSkin());
            assertInstanceOf(SwitchSkin.class, on.getSkin());
            assertTrue(ripple(toggle).isVisible());
            assertFalse(ripple(chip).isVisible(), "a chip keeps its own press look");
            assertFalse(ripple(segments.getSegments().get(0)).isVisible(), "a segment too");
            toggle.arm();
            assertEquals(1, toggle.lookup(".wave").getOpacity(), "a press layer without motion");
            toggle.disarm();
            assertEquals(0, toggle.lookup(".wave").getOpacity());
        });
    }

    private static Node ripple(Node node) {
        return node.lookup(".ripple");
    }

    private static Object fill(Background background) {
        return background == null || background.getFills().isEmpty() ? null
                : background.getFills().get(background.getFills().size() - 1).getFill();
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new VBox(nodes);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        // the first pass creates the skins
        root.applyCss();
        root.applyCss();
        root.layout();
    }

}

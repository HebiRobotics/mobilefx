package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UIKit's Large Content Viewer of the tab bar, measured on the iOS 27 simulator: none up to xxxLarge, from AX1 on a
 * finger that rests on a tab shows the tab's name in a 220 pt square in the middle of the root, which follows the
 * finger over the tabs while the selection stays, and the lift selects the tab under it. A tap selects without it,
 * Android never shows it, and the scene rests once it went.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class LargeContentPressTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(MobileTheme.Appearance.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @BeforeEach
    public void fakeHost() {
        host = FxTester.runAndWait(FakeHost::install);
    }

    @AfterEach
    public void closeHost() {
        FxTester.runAndWait(() -> {
            host.close();
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        });
    }

    @FxTest
    public void noneUpToXxxLarge() throws Exception {
        for (double scale : new double[]{1, XXX_LARGE}) {
            var shell = shell(MobileOs.IOS, scale);
            var two = button(shell, 1);
            Touch.press(two);
            FxTester.advance(Duration.millis(600));
            assertNull(viewer(shell), scale + ": none");
            Touch.release(two.getScene(), center(two).getX(), center(two).getY());
            assertSame(shell.getTabs().get(1), shell.getSelectedTab(), scale + ": the lift selects as a tap");
        }
    }

    @FxTest
    public void showsFromAx1AfterTheDelay() throws Exception {
        for (double scale : new double[]{AX1, AX5}) {
            var shell = shell(MobileOs.IOS, scale);
            var first = shell.getSelectedTab();
            var two = button(shell, 1);
            Touch.press(two);
            FxTester.advance(LargeContentPress.DELAY.subtract(Duration.millis(40)));
            assertNull(viewer(shell), scale + ": not yet");
            FxTester.advance(Duration.millis(200));
            var viewer = viewer(shell);
            assertNotNull(viewer, scale + ": after the delay");
            var card = viewer.getCard();
            var bounds = card.localToScene(card.getLayoutBounds());
            assertEquals(220, bounds.getWidth(), 0.01, scale + "");
            assertEquals(220, bounds.getHeight(), 0.01, scale + "");
            var root = MobileRoot.of(shell);
            assertEquals(root.getWidth() / 2, bounds.getCenterX(), 0.5, scale + ": centered");
            assertEquals(root.getHeight() / 2, bounds.getCenterY(), 0.5, scale + ": centered");
            assertEquals("Two", viewer.getLabel().getText(), scale + "");
            assertEquals(Math.round(FontScaleTables.px(MobileOs.IOS, TextRole.TITLE_1, scale)), viewer.getLabel().getFont().getSize(),
                    0.01, scale + ": Title 1");
            assertSame(first, shell.getSelectedTab(), scale + ": the selection stays while it shows");

            Touch.release(two.getScene(), center(two).getX(), center(two).getY());
            assertSame(shell.getTabs().get(1), shell.getSelectedTab(), scale + ": the lift selects");
            FxTester.finishTransitions();
            assertNull(viewer(shell), scale + ": gone after its fade");
        }
    }

    @FxTest
    public void followsTheFingerAndTheLiftSelects() throws Exception {
        var shell = shell(MobileOs.IOS, AX5);
        var first = shell.getSelectedTab();
        var one = button(shell, 0);
        var three = button(shell, 2);
        Touch.press(one);
        FxTester.advance(Duration.millis(300));
        assertEquals("One", viewer(shell).getLabel().getText());
        var scene = one.getScene();
        Touch.drag(scene, center(three).getX(), center(three).getY());
        FxTester.advance(Duration.millis(50));
        assertEquals("Three", viewer(shell).getLabel().getText(), "the tab under the finger");
        assertSame(first, shell.getSelectedTab(), "the selection stays");
        assertTrue(three.getPseudoClassStates().contains(Gestures.ACTIVE), "pressed under the finger");
        assertFalse(one.getPseudoClassStates().contains(Gestures.ACTIVE));

        Touch.release(scene, center(three).getX(), center(three).getY());
        assertSame(shell.getTabs().get(2), shell.getSelectedTab(), "the tab under the lift");
        assertFalse(three.getPseudoClassStates().contains(Gestures.ACTIVE));
        FxTester.settle(scene);
        assertNull(viewer(shell));
        assertEquals(0, Pulses.countPulses(scene, Duration.millis(300)), "no redraws at rest");
    }

    @FxTest
    public void tapSelectsWithoutIt() throws Exception {
        var shell = shell(MobileOs.IOS, AX5);
        var two = button(shell, 1);
        Touch.press(two);
        FxTester.advance(Duration.millis(100));
        Touch.release(two.getScene(), center(two).getX(), center(two).getY());
        assertSame(shell.getTabs().get(1), shell.getSelectedTab());
        FxTester.advance(Duration.millis(300));
        assertNull(viewer(shell), "never shown");
    }

    @FxTest
    public void noneOnAndroid() throws Exception {
        var shell = shell(MobileOs.ANDROID, AX5);
        var two = button(shell, 1);
        Touch.press(two);
        FxTester.advance(Duration.millis(600));
        assertNull(viewer(shell));
        Touch.release(two.getScene(), center(two).getX(), center(two).getY());
        assertSame(shell.getTabs().get(1), shell.getSelectedTab());
    }

    // three tabs at the text size, on the platform's theme
    private Shell shell(MobileOs platform, double scale) throws Exception {
        MobileTheme.setPlatform(platform);
        Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        host.setFontScale(scale);
        var shell = new Shell();
        for (String name : new String[]{"One", "Two", "Three"}) {
            shell.addTab(name, Icons.CHECK, tab -> new Page(name, new StackPane()));
        }
        var scene = FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 700);
        FxTester.settle(scene);
        return shell;
    }

    private static Node button(Shell shell, int index) {
        return shell.getTabs().get(index).button;
    }

    private static LargeContentViewer viewer(Shell shell) {
        var shown = MobileRoot.of(shell).getLayer(Layer.TOOLTIP).children();
        return shown.isEmpty() ? null : (LargeContentViewer) shown.getFirst();
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    private FakeHost host;

    private static final double XXX_LARGE = 23 / 17.0;
    private static final double AX1 = 28 / 17.0;
    private static final double AX5 = 53 / 17.0;

}

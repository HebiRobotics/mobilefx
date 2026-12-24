package us.hebi.mobilefx.sampler;

import io.fair_acc.chartfx.ui.css.StyleGroup;
import javafx.application.ColorScheme;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.text.Text;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Helpers that the sampler tests would otherwise copy.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
public final class SamplerTests {

    /**
     * Shows the shell on a phone of the size.
     */
    public static Shell show(Callable<Shell> create, double width, double height) throws Exception {
        var shell = FxTestToolkit.runAndWait(create);
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    /**
     * Shows the shell on a phone of the size with the safe area, null for none.
     */
    public static Shell show(Callable<Shell> create, double width, double height, Insets safeArea) throws Exception {
        var shell = FxTestToolkit.runAndWait(create);
        FxTestToolkit.runAndWait(() -> shell.setSafeArea(safeArea));
        FxTestToolkit.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    /**
     * Presses and releases the primary button at the center of the node.
     */
    public static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
    }

    // synthesized, as JavaFX makes them from touch
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                new PickResult(node, scene.getX(), scene.getY()));
    }

    /**
     * The text of all labels and texts in the content of the page, without the hidden style nodes of chart-fx.
     */
    public static List<String> texts(Page page) {
        var texts = new ArrayList<String>();
        for (var node : page.getContent().lookupAll("*")) {
            if (node instanceof Labeled labeled) {
                texts.add(labeled.getText());
            } else if (node instanceof Text text && !isHiddenStyleNode(text)) {
                texts.add(text.getText());
            }
        }
        return texts;
    }

    // chart-fx 11.3.1 measures tick labels with a Text in the axis' StyleGroup, which StyleUtil.hiddenStyleNode hides,
    // and draws them on its canvas, so that Text holds whichever label it measured last
    private static boolean isHiddenStyleNode(Text text) {
        return text.getParent() instanceof StyleGroup;
    }

    /**
     * The first list item in the content with the title.
     */
    public static ListItem row(Node content, String title) {
        return content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(row -> title.equals(row.getTitle())).findFirst().orElseThrow();
    }

    /**
     * iOS light theme without animations for the duration of a test class.
     */
    public static class IosLightNoAnimations implements BeforeAllCallback, AfterAllCallback {

        @Override
        public void beforeAll(ExtensionContext context) throws Exception {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
            FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
        }

        @Override
        public void afterAll(ExtensionContext context) {
            FxTestToolkit.resetTheme();
        }

    }

    private SamplerTests() {
    }

}

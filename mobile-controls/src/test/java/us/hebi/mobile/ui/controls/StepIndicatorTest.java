package us.hebi.mobile.ui.controls;

import javafx.css.PseudoClass;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Done, current and upcoming steps with their lines, the words for a screen reader, and the theme's circles in equal
 * columns with the lines between them and the names under them
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class StepIndicatorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void doneCurrentAndUpcoming() {
        FxPlatform.runAndWait(() -> {
            var steps = new StepIndicator("Account", "Robot", "Network", "Done");
            steps.setCurrentStep(1);
            var circles = parts(steps, ".circle");
            var lines = parts(steps, ".line");
            assertEquals(4, circles.size());
            assertEquals(3, lines.size());
            assertTrue(is(circles.get(0), DONE));
            assertTrue(is(circles.get(1), CURRENT));
            assertFalse(is(circles.get(2), DONE) || is(circles.get(2), CURRENT), "upcoming");
            assertFalse(circles.get(0).lookup(".number").isVisible(), "a check instead of the number");
            assertTrue(circles.get(0).lookup(".icon").isVisible());
            assertTrue(circles.get(1).lookup(".number").isVisible());
            assertFalse(circles.get(1).lookup(".icon").isVisible());
            assertTrue(is(lines.get(0), DONE), "to the current step");
            assertFalse(is(lines.get(1), DONE));

            steps.setCurrentStep(4);
            for (Node node : circles) {
                assertTrue(is(node, DONE), "all done");
            }
            for (Node node : lines) {
                assertTrue(is(node, DONE));
            }
        });
    }

    @Test
    public void readsTheStep() {
        var locale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.ENGLISH);
            FxPlatform.runAndWait(() -> {
                var steps = new StepIndicator("Account", "Robot", "Network");
                steps.setCurrentStep(1);
                assertEquals("Step 2 of 3, Robot", steps.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                steps.setCurrentStep(3);
                assertEquals("Step 3 of 3, Network", steps.queryAccessibleAttribute(AccessibleAttribute.TEXT), "the last once all are done");
                var unnamed = new StepIndicator(3);
                assertEquals("Step 1 of 3", unnamed.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                unnamed.setAccessibleText("Setup");
                assertEquals("Setup", unnamed.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            });
        } finally {
            Locale.setDefault(locale);
        }
    }

    @Test
    public void themedColumnsLinesAndNames() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var steps = FxPlatform.runAndWait(() -> new StepIndicator("Account", "Robot", "Network"));
            var unnamed = FxPlatform.runAndWait(() -> new StepIndicator(3));
            FxPlatform.showScene(() -> {
                var themed = new Scene(new MobileRoot(new StackPane(new VBox(16, steps, unnamed))));
                themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return themed;
            }, 393, 600);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var circles = parts(steps, ".circle");
                var lines = parts(steps, ".line");
                var names = parts(steps, ".name");
                double column = steps.getWidth() / 3;
                for (int i = 0; i < 3; i++) {
                    var circle = circles.get(i).getBoundsInParent();
                    assertEquals(24, circle.getWidth(), platform.toString());
                    assertEquals((i + 0.5) * column, circle.getCenterX(), 1, platform + " in the middle of its column");
                    var name = names.get(i).getBoundsInParent();
                    assertTrue(name.getMinY() >= circle.getMaxY() - 0.5, "under it");
                    assertEquals(circle.getCenterX(), name.getCenterX(), 1);
                }
                var line = lines.get(0).getBoundsInParent();
                assertTrue(line.getMinX() >= circles.get(0).getBoundsInParent().getMaxX() - 0.5, "from the first circle");
                assertTrue(line.getMaxX() <= circles.get(1).getBoundsInParent().getMinX() + 0.5, "to the second");
                assertEquals(circles.get(0).getBoundsInParent().getCenterY(), line.getCenterY(), 1);
                assertTrue(steps.getHeight() > 24, "with the names");
                assertEquals(24, unnamed.getHeight(), 0.5, platform + " no room for names it does not have");
            });
        }
    }

    private static List<Region> parts(StepIndicator steps, String selector) {
        return steps.lookupAll(selector).stream().map(Region.class::cast).toList();
    }

    private static boolean is(Node node, PseudoClass state) {
        return node.getPseudoClassStates().contains(state);
    }

    private static final PseudoClass DONE = PseudoClass.getPseudoClass("done");
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

}

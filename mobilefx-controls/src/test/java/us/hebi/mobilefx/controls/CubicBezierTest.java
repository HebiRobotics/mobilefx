package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.css.CssParser;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Curves that overshoot, like the iOS springs. A y outside of 0..1 works in SPLINE and in CSS cubic-bezier(). An x
 * outside of 0..1 is rejected, as the CSS easing spec asks.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class CubicBezierTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void splineOvershoots() {
        var overshoot = Interpolator.SPLINE(0.3, 1.4, 0.6, 1);
        double max = 0;
        for (int i = 0; i <= 100; i++) {
            max = Math.max(max, overshoot.interpolate(0.0, 1.0, i / 100.0));
        }
        assertEquals(1.053, max, 0.001);
        assertEquals(-0.071, Interpolator.SPLINE(0.3, -0.4, 0.6, 1).interpolate(0.0, 1.0, 0.1), 0.001, "and undershoots");
        assertThrows(IllegalArgumentException.class, () -> Interpolator.SPLINE(1.2, 0, 0.6, 1));
    }

    @FxTest
    public void cssParsesYOutsideTheUnitRange() {
        assertEquals(List.of(), parseErrors(".a { transition: -fx-translate-x 300ms cubic-bezier(0.3, 1.4, 0.6, 1); }"));
        assertEquals(List.of(), parseErrors(".a { transition-timing-function: cubic-bezier(0.3, -0.5, 0.6, 1.4); }"));
    }

    @FxTest
    public void cssRejectsXOutsideTheUnitRange() {
        // Reported twice, once for the argument and once for the declaration. The declaration is dropped with a warning
        // in the log.
        var errors = parseErrors(".a { transition: -fx-translate-x 300ms cubic-bezier(1.2, 0, 0.6, 1); }");
        assertEquals(2, errors.size(), errors.toString());
        assertTrue(errors.get(0).startsWith("Expected '<number [0,1]>'"), errors.get(0));
        assertTrue(errors.get(1).contains("Expected '<number [0,1]>' while parsing 'transition'"), errors.get(1));
        errors = parseErrors(".a { transition-timing-function: cubic-bezier(0.3, 0, -0.1, 1); }");
        assertTrue(errors.get(1).contains("Expected '<number [0,1]>' while parsing 'transition-timing-function'"), errors.toString());
    }

    @FxTest
    public void cssTransitionOvershoots() throws Exception {
        var overshoot = new Region();
        overshoot.getStyleClass().addAll("box", "overshoot");
        var rejected = new Region();
        rejected.getStyleClass().addAll("box", "rejected");
        // CSS transitions run only on a showing node
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new HBox(overshoot, rejected));
            scene.getStylesheets().add(stylesheet("""
                    .box { -fx-translate-x: 0; -fx-pref-width: 10; -fx-pref-height: 10; }
                    .box.moved { -fx-translate-x: 100; }
                    .overshoot { transition: -fx-translate-x 600ms cubic-bezier(0.3, 1.4, 0.6, 1); }
                    .rejected { transition: -fx-translate-x 600ms cubic-bezier(1.2, 0, 0.6, 1); }
                    """));
            return scene;
        }, 200, 100);
        FxTestToolkit.waitForEvents();

        double[] max = new double[1];
        FxTestToolkit.runAndWait(() -> {
            new AnimationTimer() {
                @Override
                public void handle(long now) {
                    max[0] = Math.max(max[0], overshoot.getTranslateX());
                    if (overshoot.getTranslateX() == 100 && max[0] > 100) {
                        stop();
                    }
                }
            }.start();
            overshoot.getStyleClass().add("moved");
            rejected.getStyleClass().add("moved");
            overshoot.applyCss();
            rejected.applyCss();
            // the rejected declaration is dropped, so there is no transition and the value jumps
            assertEquals(100, rejected.getTranslateX());
            assertTrue(overshoot.getTranslateX() < 100, "starts a transition");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> overshoot.getTranslateX() == 100));
        // The curve peaks at 1.053. The top is flat, so a pulse every 16 ms nearly hits it.
        assertEquals(105.3, max[0], 0.5);
    }

    private static List<String> parseErrors(String css) {
        return FxTestToolkit.runAndWait(() -> {
            var errors = CssParser.errorsProperty();
            errors.clear();
            new CssParser().parse(css);
            var messages = errors.stream().map(CssParser.ParseError::getMessage).toList();
            errors.clear();
            return messages;
        });
    }

    private static String stylesheet(String css) {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
    }

}

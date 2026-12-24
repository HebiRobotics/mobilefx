package us.hebi.mobilefx.testing;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Snackbar;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Waits until a transition is over, and is not idle while an animation runs. An endless animation fails with an error
 * that contains the animation and its node. What a test class left running is stopped, and a timer that is not due
 * stays pending.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FxTestToolkitWaitForIdleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void waitsForIdleAfterATransition() throws Exception {
        var box = new Region();
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var move = new TranslateTransition(Duration.millis(300), box);
        move.setToX(100);
        move.play();
        assertFalse(FxTestToolkit.isIdle(scene));
        FxTestToolkit.waitForIdle(scene);
        assertTrue(FxTestToolkit.isIdle(scene));
        assertEquals(100, box.getTranslateX());
    }

    @FxTest
    public void isNotIdleWhileAnAnimationRuns() throws Exception {
        var box = new Region();
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var fade = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.opacityProperty(), 0)));
        fade.play();
        FxTestToolkit.advance(Duration.millis(500));
        assertFalse(FxTestToolkit.isIdle(scene));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(0, box.getOpacity());
    }

    @FxTest
    public void throwsOnAnEndlessAnimation() throws Exception {
        var box = new Region();
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var spin = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.rotateProperty(), 360)));
        spin.setCycleCount(Animation.INDEFINITE);
        spin.play();
        try {
            var error = assertThrows(IllegalStateException.class, () -> FxTestToolkit.waitForIdle(scene));
            assertTrue(error.getMessage().contains("Timeline of Region"), error.getMessage());
        } finally {
            spin.stop();
        }
    }

    // the Timeline of the caret in the stock skin, which leads to the field through the handler of the key frame and
    // the blink property of the skin
    @FxTest
    public void errorContainsTheNodeOfACaretThatBlinks() throws Exception {
        var field = new TextField();
        var box = new StackPane(field);
        var scene = FxTestToolkit.showScene(() -> new Scene(box), 300, 300);
        field.requestFocus();
        try {
            var error = assertThrows(IllegalStateException.class, () -> FxTestToolkit.waitForIdle(scene));
            assertTrue(error.getMessage().contains("Timeline of TextField"), error.getMessage());
        } finally {
            box.getChildren().clear();
        }
        FxTestToolkit.waitForIdle(scene);
    }

    // what a test class leaves running, an endless Timeline on the stage and the caret of a field without a window
    @FxTest
    public void clearsTheStageAndTheAnimations() throws Exception {
        var box = new Region();
        var scene = FxTestToolkit.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var spin = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.rotateProperty(), 360)));
        spin.setCycleCount(Animation.INDEFINITE);
        spin.play();
        var field = new TextField("x");
        var windowless = new StackPane(field);
        new Scene(windowless, 300, 300);
        windowless.applyCss();
        windowless.layout();
        field.positionCaret(1);
        assertFalse(FxTestToolkit.isIdle(scene));
        FxTestToolkit.clearStageAndAnimations();
        FxTestToolkit.waitForIdle();
        assertEquals(Animation.Status.STOPPED, spin.getStatus());
    }

    @FxTest
    public void leavesATimerThatIsNotDue() throws Exception {
        var host = new MobileRoot();
        var scene = FxTestToolkit.showScene(() -> {
            var shown = new Scene(host);
            shown.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            shown.getPreferences().setReducedMotion(true);
            return shown;
        }, 393, 600);
        var snackbar = new Snackbar("Saved");
        snackbar.setDuration(Duration.seconds(4));
        snackbar.show(host);
        FxTestToolkit.waitForIdle(scene);
        assertTrue(snackbar.isShowing());
        FxTestToolkit.advance(Duration.seconds(4));
        FxTestToolkit.waitForIdle(scene);
        assertFalse(snackbar.isShowing());
    }

}

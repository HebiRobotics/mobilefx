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
 * Settles past a transition, is not at rest while an animation runs, gives up on an endless one naming it and its
 * node, stops what a test class left running, and leaves a timer that is not due pending
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FxTesterSettleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void settlesAfterATransition() throws Exception {
        var box = new Region();
        var scene = FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var move = new TranslateTransition(Duration.millis(300), box);
        move.setToX(100);
        move.play();
        assertFalse(FxTester.isAtRest(scene));
        FxTester.settle(scene);
        assertTrue(FxTester.isAtRest(scene));
        assertEquals(100, box.getTranslateX());
    }

    @FxTest
    public void notAtRestWhileAnAnimationRuns() throws Exception {
        var box = new Region();
        var scene = FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var fade = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.opacityProperty(), 0)));
        fade.play();
        FxTester.advance(Duration.millis(500));
        assertFalse(FxTester.isAtRest(scene));
        FxTester.settle(scene);
        assertEquals(0, box.getOpacity());
    }

    @FxTest
    public void throwsOnAnEndlessAnimation() throws Exception {
        var box = new Region();
        var scene = FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var spin = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.rotateProperty(), 360)));
        spin.setCycleCount(Animation.INDEFINITE);
        spin.play();
        try {
            var error = assertThrows(IllegalStateException.class, () -> FxTester.settle(scene));
            assertTrue(error.getMessage().contains("Timeline of Region"), error.getMessage());
        } finally {
            spin.stop();
        }
    }

    // the caret's Timeline of the stock skin, behind its key frame's handler and the skin's blink property
    @FxTest
    public void namesTheNodeOfACaretThatBlinks() throws Exception {
        var field = new TextField();
        var box = new StackPane(field);
        var scene = FxTester.showScene(() -> new Scene(box), 300, 300);
        field.requestFocus();
        try {
            var error = assertThrows(IllegalStateException.class, () -> FxTester.settle(scene));
            assertTrue(error.getMessage().contains("Timeline of TextField"), error.getMessage());
        } finally {
            box.getChildren().clear();
        }
        FxTester.settle(scene);
    }

    // what a test class leaves running, an endless Timeline on the stage and the caret of a field without a window
    @FxTest
    public void comesToRest() throws Exception {
        var box = new Region();
        var scene = FxTester.showScene(() -> new Scene(new StackPane(box)), 300, 300);
        var spin = new Timeline(new KeyFrame(Duration.seconds(1), new KeyValue(box.rotateProperty(), 360)));
        spin.setCycleCount(Animation.INDEFINITE);
        spin.play();
        var field = new TextField("x");
        var windowless = new StackPane(field);
        new Scene(windowless, 300, 300);
        windowless.applyCss();
        windowless.layout();
        field.positionCaret(1);
        assertFalse(FxTester.isAtRest(scene));
        FxTester.comeToRest();
        FxTester.finishTransitions();
        assertEquals(Animation.Status.STOPPED, spin.getStatus());
    }

    @FxTest
    public void leavesATimerThatIsNotDue() throws Exception {
        var host = new MobileRoot();
        var scene = FxTester.showScene(() -> {
            var shown = new Scene(host);
            shown.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            shown.getPreferences().setReducedMotion(true);
            return shown;
        }, 393, 600);
        var snackbar = new Snackbar("Saved");
        snackbar.setDuration(Duration.seconds(4));
        snackbar.show(host);
        FxTester.settle(scene);
        assertTrue(snackbar.isShowing());
        FxTester.advance(Duration.seconds(4));
        FxTester.settle(scene);
        assertFalse(snackbar.isShowing());
    }

}

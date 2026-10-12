package us.hebi.graalvm.mobile.controls;

import javafx.animation.AnimationTimer;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.skin.ButtonSkin;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's buttons get the ripple, iOS's keep Button's skin. The ripple follows the Android 16 phone's timing,
 * with reduced motion it is a plain press layer.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class RippleButtonSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void onlyAndroidRipples() throws Exception {
        FxPlatform.runAndWait(() -> {
            var android = new Button("Android");
            layOut(new StackPane(android), MobileOs.ANDROID);
            assertInstanceOf(RippleButtonSkin.class, android.getSkin());
            var ios = new Button("iOS");
            layOut(new StackPane(ios), MobileOs.IOS);
            assertEquals(ButtonSkin.class, ios.getSkin().getClass());
        });
    }

    @Test
    public void pressLayerWithoutMotion() throws Exception {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Button");
            layOut(new StackPane(button), MobileOs.ANDROID);
            var wave = wave(button);
            assertEquals(0, wave.getOpacity());
            button.arm();
            assertEquals(1, wave.getOpacity());
            assertTrue(wave.getRadius() >= Math.hypot(button.getWidth(), button.getHeight()) / 2);
            button.disarm();
            assertEquals(0, wave.getOpacity());
        });
    }

    @Test
    public void idleRippleIsNotRendered() throws Exception {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Button");
            var root = new StackPane(button);
            layOut(root, MobileOs.ANDROID);
            var ripple = button.lookup(".ripple");
            assertEquals(0, ripple.getOpacity());
            button.arm();
            root.applyCss();
            assertEquals(0.1, ripple.getOpacity(), 1e-6);
            button.disarm();
            root.applyCss();
            assertEquals(0, ripple.getOpacity());
        });
    }

    @Test
    public void staysBehindTheLabel() throws Exception {
        FxPlatform.runAndWait(() -> {
            var button = new Button("Button");
            var root = new StackPane(button);
            layOut(root, MobileOs.ANDROID);
            button.setGraphic(new Label("graphic"));
            root.applyCss();
            root.layout();
            assertInstanceOf(Ripple.class, button.getChildrenUnmodifiable().get(0));
            assertEquals(3, button.getChildrenUnmodifiable().size());
        });
    }

    @Test
    public void tapWithMotion() throws Exception {
        var button = new Button("Button");
        var samples = new ArrayList<double[]>();
        var timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                var wave = wave(button);
                samples.add(new double[]{now / 1e6, wave.getOpacity(), wave.getRadius()});
            }
        };
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(button));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 300, 200);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            timer.start();
            button.arm();
            button.disarm();
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
            return !samples.isEmpty() && samples.get(samples.size() - 1)[1] == 0
                    && samples.stream().anyMatch(sample -> sample[1] > 0);
        }));
        FxPlatform.runAndWait(timer::stop);
        var showing = PseudoClass.getPseudoClass("showing");
        assertFalse(FxPlatform.runAndWait(() -> button.lookup(".ripple").getPseudoClassStates().contains(showing)), "idle after the exit");
        double radius = Math.hypot(button.getWidth() / 2, button.getHeight() / 2);
        List<double[]> visible = samples.stream().filter(sample -> sample[1] > 0).toList();
        // the first frame with the wave is about one frame into the enter
        double start = visible.get(0)[0] - 1000.0 / 60;
        double end = visible.get(visible.size() - 1)[0] - start;
        for (double[] sample : visible) {
            double millis = sample[0] - start;
            if (millis > 120 && millis < 430) {
                assertEquals(1, sample[1], 0.01, "faded in, not yet out at " + millis);
            }
            if (millis > 280) {
                assertEquals(radius, sample[2], 0.5, "spread at " + millis);
            }
        }
        // out after 450 + 375 ms
        assertEquals(825, end, 50);
    }

    private static void layOut(StackPane root, MobileOs platform) {
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Circle wave(Button button) {
        return (Circle) button.lookup(".wave");
    }

}

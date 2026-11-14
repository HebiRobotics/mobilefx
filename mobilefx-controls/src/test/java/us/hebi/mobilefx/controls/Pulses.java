package us.hebi.mobilefx.controls;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.util.Duration;
import us.hebi.mobilefx.testing.FxTester;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts a scene's pulses, against the wall clock outside a {@link us.hebi.mobilefx.testing.FxTest}
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Pulses {

    /**
     * The pulses while the calling thread sleeps, in a {@link us.hebi.mobilefx.testing.FxTest} the frames of the
     * duration that asked for one. Any running animation pulses about 18 times in 300 ms.
     */
    public static int countPulses(Scene scene, Duration duration) throws InterruptedException {
        var pulses = new AtomicInteger();
        Runnable pulsed = pulses::incrementAndGet;
        FxTester.runAndWait(() -> scene.addPostLayoutPulseListener(pulsed));
        if (Platform.isFxApplicationThread()) {
            FxTester.advance(duration);
        } else {
            Thread.sleep((long) duration.toMillis());
        }
        FxTester.runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
        return pulses.get();
    }

    /**
     * Returns once 100 ms went by without a pulse, e.g. past the motion that a test class before left running
     */
    public static void waitForRest(Scene scene) throws Exception {
        FxTester.waitFor(5, TimeUnit.SECONDS, () -> countPulses(scene, Duration.millis(100)) == 0);
    }

}

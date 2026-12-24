package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.util.Duration;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts the pulses of a scene in the stepped time of a {@link us.hebi.mobilefx.testing.FxTest}
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class Pulses {

    /**
     * Counts the frames within the duration that asked for a pulse. Any running animation pulses about 18 times
     * in 300 ms.
     */
    public static int countPulses(Scene scene, Duration duration) {
        var pulses = new AtomicInteger();
        Runnable pulsed = pulses::incrementAndGet;
        scene.addPostLayoutPulseListener(pulsed);
        FxTestToolkit.advance(duration);
        scene.removePostLayoutPulseListener(pulsed);
        return pulses.get();
    }

    /**
     * Returns once 100 ms went by without a pulse, e.g. past the motion that a test class before left running
     */
    public static void waitUntilNoPulses(Scene scene) throws Exception {
        FxTestToolkit.waitFor(() -> countPulses(scene, Duration.millis(100)) == 0);
    }

}

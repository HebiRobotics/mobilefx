package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.tk.Toolkit;
import javafx.animation.Animation;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import us.hebi.mobile.platform.MobilePlatform.AppState;

import java.util.function.LongSupplier;

/**
 * The clock for JavaFX's animations on Android and iOS. It stops while the app is in the background, so animations
 * continue where they stopped. Without this clock JavaFX uses System.nanoTime, which also counts the time in the
 * background. After the return a finite animation would then end at once, an indefinite Timeline would run the handlers
 * of every missed cycle, and an AnimationTimer would get one very long step.
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
final class AnimationClock {

    static final AnimationClock INSTANCE = new AnimationClock(System::nanoTime);

    AnimationClock(LongSupplier system) {
        this.system = system;
    }

    // JavaFX's timer also follows the stepped time of a test. A JDK with built-in JavaFX modules does not export the
    // timer. This clock is used there instead, and returns the same time outside of tests
    static long animationNanos() {
        return TIMER_ACCESSIBLE ? PrimaryTimer.nanos() : INSTANCE.nanos();
    }

    // Called on the thread that reports the state. On the FX thread, iOS could suspend the app before the clock stops
    void setAppState(AppState state) {
        if (state == AppState.BACKGROUND) {
            suspend();
        } else {
            resume();
        }
    }

    void suspend() {
        if (!suspended) {
            suspendedAt = nanos();
            suspended = true;
        }
    }

    void resume() {
        if (suspended) {
            offset = system.getAsLong() - suspendedAt;
            suspended = false;
        }
    }

    /**
     * [ns] can be called from any thread
     */
    long nanos() {
        return suspended ? suspendedAt : system.getAsLong() - offset;
    }

    // A separate class, so that the internal packages are only loaded where JavaFX exports them
    private static final class PrimaryTimer {

        static long nanos() {
            return Toolkit.getToolkit().getPrimaryTimer().nanos();
        }

    }

    private static final boolean TIMER_ACCESSIBLE = canAccess("com.sun.javafx.tk") && canAccess("com.sun.scenario.animation");

    private static boolean canAccess(String javafxPackage) {
        return Animation.class.getModule().isExported(javafxPackage, AnimationClock.class.getModule());
    }

    private final LongSupplier system;
    private volatile boolean suspended; // written after the times below, so that other threads see them too
    private long suspendedAt; // [ns]
    private long offset; // [ns] spent in the background

}

@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(className = "com.sun.scenario.animation.AbstractPrimaryTimer")
final class Target_com_sun_scenario_animation_AbstractPrimaryTimer {

    @Alias
    private long fixedPulseLength;
    @Alias
    private long debugNanos;

    @Substitute
    public long nanos() {
        return fixedPulseLength > 0 ? debugNanos : AnimationClock.INSTANCE.nanos();
    }

}

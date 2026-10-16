package us.hebi.mobile.ui.controls;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Starts JavaFX on its headless platform (JavaFX 26+) once per JVM and runs work on the FX thread,
 * the part of HEBI-Java's fx-harness that the tests here need
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class FxPlatform {

    public static synchronized void startOrAttach() throws Exception {
        if (started) {
            return;
        }
        // the snapshots carry fonts and formatted numbers
        Locale.setDefault(Locale.ENGLISH);
        if (System.getProperty("glass.platform") == null) {
            System.setProperty("glass.platform", "Headless");
        }
        var latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException toolkitAlreadyRunning) {
            Platform.runLater(latch::countDown);
        }
        if (!latch.await(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
            throw new TimeoutException("the JavaFX toolkit did not start within " + FX_TIMEOUT_MILLIS + " ms");
        }
        runAndWait(() -> Platform.setImplicitExit(false));
        started = true;
    }

    /**
     * The run with JavaFX's touch input (-Ptouch), where the stock skins show a scroll bar only under a finger
     */
    public static boolean isTouch() {
        return Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    }

    /**
     * Shows the scene on the one stage of the JVM, CSS transitions run only on a showing node
     */
    public static Scene showScene(Callable<Scene> content, double width, double height) throws Exception {
        startOrAttach();
        return runAndWait(() -> {
            if (stage == null) {
                stage = new Stage();
            }
            var scene = content.call();
            // a new scene in a hidden window like an app's first, a showing one would run CSS transitions into its theme
            stage.hide();
            stage.setScene(scene);
            stage.setWidth(width);
            stage.setHeight(height);
            stage.show();
            return scene;
        });
    }

    public static <T> T runAndWait(Callable<T> callable) {
        if (Platform.isFxApplicationThread()) {
            try {
                return callable.call();
            } catch (Exception e) {
                throw unchecked(e);
            }
        }
        var future = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                future.complete(callable.call());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
        });
        try {
            return future.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw unchecked(e.getCause());
        } catch (InterruptedException | TimeoutException e) {
            throw new RuntimeException(e);
        }
    }

    public static void runAndWait(Runnable runnable) {
        runAndWait(() -> {
            runnable.run();
            return null;
        });
    }

    /**
     * Returns once the queued events have been handled and the pulses they caused have run
     */
    public static void waitForEvents() {
        runAndWait(() -> {
        });
        var done = new CompletableFuture<Void>();
        runAndWait(() -> new AnimationTimer() {

            @Override
            public void handle(long now) {
                if (--remaining <= 0) {
                    stop();
                    done.complete(null);
                }
            }

            private int remaining = PULSE_ROUNDS;

        }.start());
        try {
            done.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | InterruptedException | TimeoutException e) {
            throw new RuntimeException(e);
        }
        runAndWait(() -> {
        });
    }

    /**
     * Returns once a pause of that length has run on the pulses, which a timer of up to that length that started
     * before it has outlasted, however late the pulses come
     */
    public static void waitOut(Duration duration) {
        var done = new CompletableFuture<Void>();
        runAndWait(() -> {
            var pause = new PauseTransition(duration);
            pause.setOnFinished(event -> done.complete(null));
            pause.play();
        });
        try {
            done.get((long) duration.toMillis() + FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | InterruptedException | TimeoutException e) {
            throw new RuntimeException(e);
        }
        // the rest of the pulse that ended it
        runAndWait(() -> {
        });
    }

    /**
     * The scene as MobileTheme leaves it for the level, any but SYSTEM, without the theme's other changes: the reduced
     * motion preference and :motion-reduced, :motion-cross-fade or :motion-off on its root. On the FX thread.
     */
    public static void setAnimations(Scene scene, MobileTheme.Animations level) {
        scene.getPreferences().setReducedMotion(level != MobileTheme.Animations.FULL);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_REDUCED, level == MobileTheme.Animations.REDUCED
                || level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_CROSS_FADE, level == MobileTheme.Animations.CROSS_FADE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_OFF, level == MobileTheme.Animations.OFF);
    }

    /**
     * The scene as MobileTheme leaves it for Android's motion scheme: :motion-standard, :motion-expressive or
     * :motion-views on its root, and through them -mobile-motion-scheme. On the FX thread.
     */
    public static void setAndroidMotion(Scene scene, MobileTheme.AndroidMotion scheme) {
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_STANDARD, scheme == MobileTheme.AndroidMotion.STANDARD);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_EXPRESSIVE, scheme == MobileTheme.AndroidMotion.EXPRESSIVE);
        scene.getRoot().pseudoClassStateChanged(MobileTheme.MOTION_VIEWS, scheme == MobileTheme.AndroidMotion.VIEWS);
    }

    /**
     * Polls the condition on the calling thread, which must therefore not be the FX thread
     */
    public static void waitFor(long timeout, TimeUnit unit, Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (!Boolean.TRUE.equals(condition.call())) {
            if (System.nanoTime() > deadline) {
                throw new TimeoutException("condition not met within " + timeout + " " + unit.toString().toLowerCase());
            }
            Thread.sleep(POLL_INTERVAL_MILLIS);
        }
    }

    /**
     * The pulses while the calling thread sleeps, which must therefore not be the FX thread. Any running animation
     * pulses about 18 times in 300 ms.
     */
    public static int countPulses(Scene scene, Duration duration) throws InterruptedException {
        var pulses = new AtomicInteger();
        Runnable pulsed = pulses::incrementAndGet;
        runAndWait(() -> scene.addPostLayoutPulseListener(pulsed));
        Thread.sleep((long) duration.toMillis());
        runAndWait(() -> scene.removePostLayoutPulseListener(pulsed));
        return pulses.get();
    }

    /**
     * Returns once 100 ms went by without a pulse, e.g. past the motion that a test class before left running
     */
    public static void waitForRest(Scene scene) throws Exception {
        waitFor(5, TimeUnit.SECONDS, () -> countPulses(scene, Duration.millis(100)) == 0);
    }

    /**
     * The scene phases of a pulse at once on the FX thread, its pre-layout listeners, CSS and layout passes and its
     * post-layout listeners, for checks between the events of one touch that the next pulse would show. No
     * animations run.
     */
    public static void layoutPulse(Scene scene) {
        runListeners(scene, "preLayoutPulseListeners");
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        runListeners(scene, "postLayoutPulseListeners");
    }

    private static void runListeners(Scene scene, String field) {
        try {
            var listeners = Scene.class.getDeclaredField(field);
            listeners.setAccessible(true);
            if (listeners.get(scene) instanceof List<?> list) {
                for (Object listener : List.copyOf(list)) {
                    ((Runnable) listener).run();
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static RuntimeException unchecked(Throwable error) {
        if (error instanceof RuntimeException runtime) {
            return runtime;
        }
        if (error instanceof Error fatal) {
            throw fatal;
        }
        return new RuntimeException(error);
    }

    private static boolean started;
    private static Stage stage;

    private static final int PULSE_ROUNDS = 2;
    private static final int POLL_INTERVAL_MILLIS = 50;
    private static final int FX_TIMEOUT_MILLIS = 10_000;

}

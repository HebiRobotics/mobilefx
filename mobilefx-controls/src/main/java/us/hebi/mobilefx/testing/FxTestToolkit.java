package us.hebi.mobilefx.testing;

import com.sun.javafx.tk.Toolkit;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyProperty;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Skin;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.ControlClock;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.AndroidMotion;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.SystemServices;

import java.lang.ref.Reference;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Starts JavaFX once per JVM and runs work on the FX thread. By default it uses the headless platform of JavaFX 26 and
 * later, so tests do not open any windows.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class FxTestToolkit {

    public static synchronized void ensureStarted() throws Exception {
        if (started) {
            return;
        }
        // the snapshots contain fonts and formatted numbers
        Locale.setDefault(Locale.ENGLISH);
        if (System.getProperty("glass.platform") == null) {
            System.setProperty("glass.platform", "Headless");
        }
        // Metal is the default on macOS, but it has no surface in a headless window. Every frame fails ("Native
        // backbuffer texture from Glass is nil") and requests the next pulse, so a scene never comes to rest. The
        // software pipeline draws into the headless frame buffer.
        if ("Headless".equalsIgnoreCase(System.getProperty("glass.platform")) && System.getProperty(PRISM_ORDER) == null
                && System.getProperty("os.name", "").startsWith("Mac")) {
            System.setProperty(PRISM_ORDER, "sw");
        }
        // With this property every pulse moves the animations by exactly 1/60 s, so a @FxTest can step them. The
        // toolkit reads the property when it creates the timer.
        boolean fixedPulses = System.getProperty(FIXED_PULSE_LENGTH) == null;
        if (fixedPulses) {
            System.setProperty(FIXED_PULSE_LENGTH, "true");
        }
        var latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException toolkitAlreadyRunning) {
            if (fixedPulses) {
                // Too late for a toolkit that is already running. A @FxTest reports this
                System.clearProperty(FIXED_PULSE_LENGTH);
            }
            Platform.runLater(latch::countDown);
        }
        latch.await();
        runAndWait(() -> Platform.setImplicitExit(false));
        runAndWait(FxTestToolkit::skipHeldPulses);
        started = true;
    }

    /**
     * Turns off all animations and stops the progress indicators, so every frame shows the final state for a
     * screenshot. Closing the result restores the previous settings. Can be called from any thread.
     */
    public static FrozenMotion freezeMotion() {
        return new FrozenMotion();
    }

    /**
     * Holds the settings from before {@link #freezeMotion}, and restores them when it is closed
     */
    public static final class FrozenMotion implements AutoCloseable {

        private FrozenMotion() {
            previousProgress = System.setProperty(STILL_PROGRESS, "true");
            previousAnimations = runAndWait(() -> {
                var previous = MobileTheme.getAnimations();
                MobileTheme.setAnimations(Animations.OFF);
                return previous;
            });
        }

        @Override
        public void close() {
            if (previousProgress == null) {
                System.clearProperty(STILL_PROGRESS);
            } else {
                System.setProperty(STILL_PROGRESS, previousProgress);
            }
            runAndWait(() -> MobileTheme.setAnimations(previousAnimations));
        }

        private final String previousProgress;
        private final Animations previousAnimations;

    }

    /**
     * Whether the tests run with the touch input of JavaFX (-Ptouch). In this case the stock skins only show a scroll
     * bar during a touch.
     */
    public static boolean isTouch() {
        return Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    }

    /**
     * Installs the theme with the given platform and color scheme, also after another test class has removed it. The
     * theme keeps this color scheme and does not follow the system. Can be called from any thread.
     */
    public static void useTheme(MobileOs platform, ColorScheme scheme) throws Exception {
        ensureStarted();
        runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(scheme == ColorScheme.DARK ? Appearance.DARK : Appearance.LIGHT);
            Application.setUserAgentStylesheet(SystemServices.getStylesheet());
        });
    }

    /**
     * Removes the scene from the shared stage, resets the settings of the theme to the defaults, and removes the
     * stylesheet. This reverts {@link #useTheme}, but the theme stays installed. Can be called from any thread.
     */
    public static void resetTheme() {
        runAndWait(() -> {
            emptyStage();
            MobileTheme.setPlatform(MobileOs.getDefaultPlatform());
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.setAnimations(Animations.SYSTEM);
            MobileTheme.setAndroidMotion(AndroidMotion.STANDARD);
            MobileTheme.clearAccent();
            MobileTheme.setFontFamily(null, null);
            Application.setUserAgentStylesheet(null);
        });
    }

    /**
     * Removes the scene from the shared stage and stops all animations and animation timers that are still running.
     * {@link FxTest} calls this after the last test of a class. Can be called from any thread.
     */
    static void clearStageAndAnimations() {
        runAndWait(() -> {
            emptyStage();
            try {
                for (Object running : findRunningAnimations()) {
                    if (running instanceof Animation animation) {
                        animation.stop();
                    } else if (running instanceof AnimationTimer timer) {
                        timer.stop();
                    }
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static void emptyStage() {
        if (stage != null) {
            stage.hide();
            stage.setScene(null);
        }
    }

    /**
     * Shows the scene on a stage that is shared by all tests of the JVM. CSS transitions only run for nodes that are
     * showing.
     */
    public static Scene showScene(Callable<Scene> content, double width, double height) throws Exception {
        ensureStarted();
        return runAndWait(() -> {
            if (stage == null) {
                stage = new Stage();
            }
            var scene = content.call();
            // Set the new scene while the window is hidden, like the first scene of an app. In a showing window, CSS
            // transitions would run while the theme gets applied.
            stage.hide();
            stage.setScene(scene);
            stage.setWidth(width);
            stage.setHeight(height);
            // Stay inside the headless screen of 1000 x 1000. A window that draws past the edge throws an
            // IndexOutOfBoundsException.
            stage.setX(0);
            stage.setY(0);
            stage.show();
            return scene;
        });
    }

    public static <T> T runAndWait(Callable<T> callable) {
        if (Platform.isFxApplicationThread()) {
            try {
                return callable.call();
            } catch (Exception e) {
                throw toUnchecked(e);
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
            return future.get();
        } catch (ExecutionException e) {
            throw toUnchecked(e.getCause());
        } catch (InterruptedException e) {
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
     * Waits until the queued events have been handled and the resulting pulses have run. In a {@link FxTest} it
     * immediately steps two frames.
     */
    public static void waitForEvents() {
        if (Platform.isFxApplicationThread()) {
            for (int i = 0; i < PULSE_ROUNDS; i++) {
                runFrame();
            }
            return;
        }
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
            done.get();
        } catch (ExecutionException | InterruptedException e) {
            throw new RuntimeException(e);
        }
        runAndWait(() -> {
        });
    }

    /**
     * Waits until a pause with the given duration has finished. The pause runs on the pulses, so any timer that was
     * started earlier with the same or a shorter duration has finished as well, even if the pulses are late.
     */
    public static void waitFor(Duration duration) {
        if (Platform.isFxApplicationThread()) {
            advance(duration);
            runFrame();
            return;
        }
        var done = new CompletableFuture<Void>();
        runAndWait(() -> {
            var pause = new PauseTransition(duration);
            pause.setOnFinished(event -> done.complete(null));
            pause.play();
        });
        try {
            done.get();
        } catch (ExecutionException | InterruptedException e) {
            throw new RuntimeException(e);
        }
        // wait for the rest of the pulse that ended the pause
        runAndWait(() -> {
        });
    }

    /**
     * Waits until the condition is true. In a {@link FxTest} this steps the time frame by frame. Other threads check
     * the condition regularly in real time.
     */
    public static void waitFor(Callable<Boolean> condition) throws Exception {
        if (Platform.isFxApplicationThread()) {
            while (!Boolean.TRUE.equals(condition.call())) {
                runFrame();
            }
            return;
        }
        while (!Boolean.TRUE.equals(condition.call())) {
            Thread.sleep(POLL_INTERVAL_MILLIS);
        }
    }

    /**
     * Calls {@link MobileRoot#back()} until all overlays are closed and the exit animations have finished. This also
     * closes full-screen content. A dialog that can't be closed with back is closed with the result null, such as a
     * dialog that is not cancelable or a Dialog without a cancel button. Can be called from any thread.
     */
    public static void closeOverlays(MobileRoot root) throws Exception {
        waitFor(() -> runAndWait(() -> {
            if (root.isOverlayShowing()) {
                // the children for a screen reader start with the topmost modal overlay
                var shown = (List<?>) root.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
                root.back();
                if (shown.getFirst() instanceof SceneDialog dialog && dialog.isShowing()) {
                    dialog.close(null);
                }
            }
            return !root.isOverlayShowing();
        }));
    }

    /**
     * Immediately runs the parts of a pulse that belong to the scene: the pre-layout listeners, the CSS and layout
     * passes, and the post-layout listeners. Animations do not run. This is useful to check a state between the events
     * of a single touch that would normally show with the next pulse. FX thread only.
     */
    public static void runLayoutPulse(Scene scene) {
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

    /**
     * Immediately steps all frames in the given duration. For each frame, the timers of the controls move by 1/60 s,
     * all queued actions run, and then the pulse runs if one was requested. The pulse moves the animations by 1/60 s as
     * well. This only works in a {@link FxTest}.
     */
    public static void advance(Duration duration) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("this method only works in a @FxTest, because it steps the time");
        }
        for (long stepped = 0; stepped < Math.round(duration.toMillis() * 1e6); stepped += FRAME_NANOS) {
            runFrame();
        }
    }

    /**
     * Steps frames until no more pulse is requested, so all animations and CSS transitions have finished. It throws if
     * this takes more than 10 s of stepped time. This only works in a {@link FxTest}.
     */
    public static void waitForIdle() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("this method only works in a @FxTest, because it steps the time");
        }
        long stepped = 0;
        do {
            if (stepped > FINISH_NANOS) {
                throw new IllegalStateException("still moving after " + FINISH_NANOS / 1_000_000_000 + " s of stepped time");
            }
            runFrame();
            stepped += FRAME_NANOS;
        } while (isPulseDue());
    }

    /**
     * Steps frames until the scene is idle, see {@link #isIdle(Scene)}. It throws if this takes more than 10 s of
     * stepped time. The timers of the controls only move by the stepped frames and are not waited for, so a snackbar
     * with a timeout may still be showing. This only works in a {@link FxTest}.
     * <p>
     * Similar to pumpAndSettle in Flutter.
     */
    public static void waitForIdle(Scene scene) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("this method only works in a @FxTest, because it steps the time");
        }
        long stepped = 0;
        do {
            if (stepped > FINISH_NANOS) {
                throw new IllegalStateException("not idle after " + FINISH_NANOS / 1_000_000_000 + " s of stepped time: " + describeActivity(scene));
            }
            runFrame();
            stepped += FRAME_NANOS;
        } while (!isIdle(scene));
    }

    /**
     * Whether the scene is idle, i.e., no animation is running, no pulse was requested, and the layout is done. FX
     * thread only.
     */
    public static boolean isIdle(Scene scene) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("reads the pulses on the FX thread only");
        }
        return !isPulseDue() && !scene.getRoot().isNeedsLayout();
    }

    private static String describeActivity(Scene scene) {
        try {
            var toolkit = Toolkit.getToolkit();
            var unrest = new ArrayList<String>();
            if (ANIMATION_RUNNABLE.get(toolkit) != null) {
                unrest.add("an animation or animation timer runs" + describeRunningAnimations());
            }
            if (PULSE_REQUESTED.getBoolean(NEXT_PULSE_REQUESTED.get(toolkit))) {
                unrest.add("a pulse was asked for");
            }
            if (scene.getRoot().isNeedsLayout()) {
                unrest.add("the layout is pending");
            }
            return String.join(", ", unrest);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // Lists the running animations and animation timers by class, together with the node that they belong to if one was
    // found. Returns an empty text if this JavaFX version stores the receivers of the primary timer in a different
    // place.
    private static String describeRunningAnimations() {
        try {
            var running = new ArrayList<String>();
            for (Object animation : findRunningAnimations()) {
                var type = animation.getClass();
                var name = type.isAnonymousClass() || type.isHidden() ? type.getName() : type.getSimpleName();
                var owner = findOwner(animation);
                running.add(owner == null ? name : name + " of " + owner);
            }
            return ": " + String.join(", ", running);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    // all running Animations and AnimationTimers, read from the receivers of the primary timer
    private static List<Object> findRunningAnimations() throws ReflectiveOperationException {
        var primaryTimer = Class.forName("com.sun.scenario.animation.AbstractPrimaryTimer");
        var receiver = Class.forName("com.sun.scenario.animation.AbstractPrimaryTimer$ReceiverRecord").getDeclaredMethod("receiver");
        receiver.setAccessible(true);
        var timer = Toolkit.getToolkit().getPrimaryTimer();
        var running = new ArrayList<>();
        for (var receivers : List.of("receivers", "animationTimers")) {
            var records = primaryTimer.getDeclaredField(receivers);
            records.setAccessible(true);
            for (Object record : ((Object[]) records.get(timer)).clone()) {
                if (record != null) {
                    running.add(findEnclosing(receiver.invoke(record)));
                }
            }
        }
        return running;
    }

    // returns the Animation or AnimationTimer that contains the receiver as an inner class
    private static Object findEnclosing(Object receiver) throws ReflectiveOperationException {
        var outer = receiver.getClass().getDeclaredField("this$0");
        outer.setAccessible(true);
        return outer.get(receiver);
    }

    // Finds the closest node that can be reached from the key frames or fields of the animation, also through skins,
    // properties, and references. For example, the caret Timeline of a TextFieldSkin leads to the TextField through the
    // event handler and the blink property.
    private static Node findOwner(Object animation) throws IllegalAccessException {
        var seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Object> level = List.of(animation);
        for (int depth = 0; depth < OWNER_DEPTH && !level.isEmpty(); depth++) {
            var next = new ArrayList<>();
            for (Object value : level) {
                if (value instanceof Node node) {
                    return node;
                }
                if (value == null || value instanceof Scene || value instanceof Window || !seen.add(value)) {
                    continue;
                }
                if (value instanceof Skin<?> skin) {
                    next.add(skin.getSkinnable());
                } else if (value instanceof Reference<?> reference) {
                    next.add(reference.get());
                } else if (value instanceof ReadOnlyProperty<?> property) {
                    next.add(property.getBean());
                    next.add(property.getValue());
                } else if (value instanceof Timeline timeline) {
                    for (var frame : timeline.getKeyFrames()) {
                        next.add(frame.getOnFinished());
                        frame.getValues().forEach(keyValue -> next.add(keyValue.getTarget()));
                    }
                } else if (!value.getClass().isArray() && !value.getClass().getName().startsWith("java.")) {
                    for (var type = value.getClass(); type != Object.class; type = type.getSuperclass()) {
                        for (var field : type.getDeclaredFields()) {
                            if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive() && field.trySetAccessible()) {
                                next.add(field.get(value));
                            }
                        }
                    }
                }
            }
            level = next;
        }
        return null;
    }

    /**
     * Stops the pulses of the toolkit timer, so pulses only run when a {@link FxTest} steps them. Otherwise the nested
     * event loop of runQueued would also run the pulses of the toolkit. FX thread only.
     */
    static void pauseToolkitPulses() {
        // a pulse that is already queued would release the hold when it ends
        runQueued();
        held = true;
        updatePulseHold();
    }

    /**
     * Lets the toolkit timer post pulses again. FX thread only.
     */
    static void resumeToolkitPulses() {
        held = false;
        updatePulseHold();
    }

    // Skips a pulse that the toolkit posted before the hold. Otherwise the pulse would release the hold when it ends,
    // and the toolkit timer would post more pulses, which each move the animations by another 1/60 s.
    private static void skipHeldPulses() {
        try {
            var toolkit = Toolkit.getToolkit();
            var pulse = (Runnable) PULSE_RUNNABLE.get(toolkit);
            PULSE_RUNNABLE.set(toolkit, (Runnable) () -> {
                if (!held) {
                    pulse.run();
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // the toolkit does not post a pulse while it believes that one is running
    private static void updatePulseHold() {
        try {
            ((AtomicBoolean) PULSE_RUNNING.get(Toolkit.getToolkit())).set(held);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void runFrame() {
        ControlClock.advance(FRAME_NANOS);
        runQueued();
        try {
            var toolkit = Toolkit.getToolkit();
            if (isPulseDue()) {
                try {
                    ANIMATION_PULSE.invoke(toolkit, false);
                } catch (InvocationTargetException e) {
                    if (!isHeadlessClearRect(e.getCause())) {
                        throw e;
                    }
                    // The window keeps the old bounds in this pulse, which also happens in the regular pulses of the
                    // toolkit. The next pulse tries again.
                    toolkit.requestNextPulse();
                }
            }
            updatePulseHold();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        runQueued();
    }

    // whether an animation is running or a scene has requested a pulse
    private static boolean isPulseDue() {
        try {
            var toolkit = Toolkit.getToolkit();
            return ANIMATION_RUNNABLE.get(toolkit) != null || PULSE_REQUESTED.getBoolean(NEXT_PULSE_REQUESTED.get(toolkit));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // HeadlessWindow.clearRect (JavaFX 27) does not clip. It fails if a window shrinks while it reaches past the
    // headless screen of 1000 x 1000, such as a popup at the edge, because it clears the old area in a frame buffer
    // with the width of the screen. The regular pulses of the toolkit log the exception and continue.
    private static boolean isHeadlessClearRect(Throwable error) {
        return error instanceof IndexOutOfBoundsException && Arrays.stream(error.getStackTrace())
                .anyMatch(frame -> frame.getClassName().equals("com.sun.glass.ui.headless.HeadlessWindow") && frame.getMethodName().equals("clearRect"));
    }

    // runs all actions that are queued in runLater so far, using a nested event loop that ends with the last one
    private static void runQueued() {
        var key = new Object();
        Platform.runLater(() -> Platform.exitNestedEventLoop(key, null));
        Platform.enterNestedEventLoop(key);
    }

    private static RuntimeException toUnchecked(Throwable error) {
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
    private static final long FRAME_NANOS = 1_000_000_000L / 60;
    private static final long FINISH_NANOS = 10_000_000_000L;
    // The pulse of QuantumToolkit without the rendering. It runs the animations and then the scenes. The fields tell
    // whether a pulse is needed for a running animation or a scene that requested one.
    private static final Method ANIMATION_PULSE;
    private static final Field ANIMATION_RUNNABLE;
    private static final Field NEXT_PULSE_REQUESTED;
    private static final Field PULSE_REQUESTED;
    private static final Field PULSE_RUNNING;
    private static final Field PULSE_RUNNABLE;
    private static final int OWNER_DEPTH = 8;
    private static boolean held;

    static {
        try {
            var quantum = Class.forName("com.sun.javafx.tk.quantum.QuantumToolkit");
            ANIMATION_PULSE = quantum.getDeclaredMethod("pulse", boolean.class);
            ANIMATION_RUNNABLE = quantum.getDeclaredField("animationRunnable");
            NEXT_PULSE_REQUESTED = quantum.getDeclaredField("nextPulseRequested");
            PULSE_REQUESTED = Class.forName("com.sun.javafx.tk.quantum.QuantumToolkit$PulseTask").getDeclaredField("isRunning");
            PULSE_RUNNING = quantum.getDeclaredField("pulseRunning");
            PULSE_RUNNABLE = quantum.getDeclaredField("pulseRunnable");
            for (var member : new AccessibleObject[]{ANIMATION_PULSE, ANIMATION_RUNNABLE, NEXT_PULSE_REQUESTED, PULSE_REQUESTED, PULSE_RUNNING, PULSE_RUNNABLE}) {
                member.setAccessible(true);
            }
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    private static final int POLL_INTERVAL_MILLIS = 50;
    static final String FIXED_PULSE_LENGTH = "com.sun.scenario.animation.fixed.pulse.length";
    static final String PRISM_ORDER = "prism.order";

    // read by ProgressLoop
    private static final String STILL_PROGRESS = "mobilefx.testing.stillProgress";

}

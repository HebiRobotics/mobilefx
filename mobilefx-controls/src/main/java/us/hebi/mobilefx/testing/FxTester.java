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
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Skin;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.ControlClock;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.AndroidMotion;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;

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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Starts JavaFX on its headless platform (JavaFX 26+) once per JVM and runs work on the FX thread. This is what the
 * tests here need of a headless harness
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class FxTester {

    public static synchronized void startOrAttach() throws Exception {
        if (started) {
            return;
        }
        // the snapshots carry fonts and formatted numbers
        Locale.setDefault(Locale.ENGLISH);
        if (System.getProperty("glass.platform") == null) {
            System.setProperty("glass.platform", "Headless");
        }
        // Metal, the default on macOS, has no surface in a headless window. It fails every frame ("Native backbuffer
        // texture from Glass is nil") and asks for the next pulse, so a scene never comes to rest. The software
        // pipeline draws into the headless frame buffer.
        if ("Headless".equalsIgnoreCase(System.getProperty("glass.platform")) && System.getProperty(PRISM_ORDER) == null
                && System.getProperty("os.name", "").startsWith("Mac")) {
            System.setProperty(PRISM_ORDER, "sw");
        }
        // animations in steps of 1/60 s per pulse, stepped by a @FxTest. Read when the toolkit's timer is created
        boolean fixedPulses = System.getProperty(FIXED_PULSE_LENGTH) == null;
        if (fixedPulses) {
            System.setProperty(FIXED_PULSE_LENGTH, "true");
        }
        var latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException toolkitAlreadyRunning) {
            if (fixedPulses) {
                // too late for the running toolkit, a @FxTest reports that
                System.clearProperty(FIXED_PULSE_LENGTH);
            }
            Platform.runLater(latch::countDown);
        }
        if (!latch.await(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
            throw new TimeoutException("the JavaFX toolkit did not start within " + FX_TIMEOUT_MILLIS + " ms");
        }
        runAndWait(() -> Platform.setImplicitExit(false));
        runAndWait(FxTester::skipHeldPulses);
        started = true;
    }

    /**
     * Makes every frame an end state for screenshots, with no animations and still progress, until closed. From any
     * thread.
     */
    public static FrozenMotion freezeMotion() {
        return new FrozenMotion();
    }

    /**
     * The animations and still progress setting from before {@link #freezeMotion}, restored by close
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
     * The run with JavaFX's touch input (-Ptouch), where the stock skins show a scroll bar only under a finger
     */
    public static boolean isTouch() {
        return Platform.isSupported(ConditionalFeature.INPUT_TOUCH);
    }

    /**
     * Sets the theme to the platform and scheme from any thread, also after a test class removed it. The theme stays
     * pinned there instead of following the system
     */
    public static void useTheme(MobileOs platform, ColorScheme scheme) throws Exception {
        startOrAttach();
        runAndWait(() -> {
            var stylesheet = MobileTheme.getStylesheet(platform);
            MobileTheme.install();
            MobileTheme.setPlatform(platform);
            MobileTheme.setAppearance(scheme == ColorScheme.DARK ? Appearance.DARK : Appearance.LIGHT);
            Application.setUserAgentStylesheet(stylesheet);
        });
    }

    /**
     * Takes the scene off the shared stage, then resets the theme's settings to their defaults and removes the
     * stylesheet. This undoes {@link #useTheme} up to its install. From any thread.
     */
    public static void resetTheme() {
        runAndWait(() -> {
            emptyStage();
            MobileTheme.setPlatform(MobileOs.family());
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.setAnimations(Animations.SYSTEM);
            MobileTheme.setAndroidMotion(AndroidMotion.STANDARD);
            MobileTheme.setAccent(null, null);
            Application.setUserAgentStylesheet(null);
        });
    }

    /**
     * Takes the scene off the shared stage and stops every animation and animation timer still running, as a
     * {@link FxTest} class does after its last test. From any thread.
     */
    static void comeToRest() {
        runAndWait(() -> {
            emptyStage();
            try {
                for (Object running : running()) {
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
     * Shows the scene on the one stage of the JVM, since CSS transitions run only on a showing node
     */
    public static Scene showScene(Callable<Scene> content, double width, double height) throws Exception {
        startOrAttach();
        return runAndWait(() -> {
            if (stage == null) {
                stage = new Stage();
            }
            var scene = content.call();
            // a new scene in a hidden window like an app's first. A showing one would run CSS transitions into its
            // theme
            stage.hide();
            stage.setScene(scene);
            stage.setWidth(width);
            stage.setHeight(height);
            // in the headless screen of 1000 x 1000, where a window that draws past the edge throws an
            // IndexOutOfBoundsException
            stage.setX(0);
            stage.setY(0);
            stage.show();
            return scene;
        });
    }

    public static <T> T runAndWait(Callable<T> callable) {
        return runAndWait(callable, FX_TIMEOUT_MILLIS);
    }

    static <T> T runAndWait(Callable<T> callable, int timeoutMillis) {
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
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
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
     * Returns once the queued events have been handled and the pulses they caused have run. In a {@link FxTest} it
     * steps that many frames at once.
     */
    public static void waitForEvents() {
        if (Platform.isFxApplicationThread()) {
            for (int i = 0; i < PULSE_ROUNDS; i++) {
                frame();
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
            done.get(FX_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (ExecutionException | InterruptedException | TimeoutException e) {
            throw new RuntimeException(e);
        }
        runAndWait(() -> {
        });
    }

    /**
     * Returns once a pause of that length has run on the pulses. A timer of up to that length started before it has
     * then run out, however late the pulses come
     */
    public static void waitOut(Duration duration) {
        if (Platform.isFxApplicationThread()) {
            advance(duration);
            frame();
            return;
        }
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
     * Steps the time of a {@link FxTest} frame by frame on the FX thread, and polls in real time off it
     */
    public static void waitFor(long timeout, TimeUnit unit, Callable<Boolean> condition) throws Exception {
        if (Platform.isFxApplicationThread()) {
            for (long stepped = 0; !Boolean.TRUE.equals(condition.call()); stepped += FRAME_NANOS) {
                if (stepped > unit.toNanos(timeout)) {
                    throw new TimeoutException("condition not met within " + timeout + " " + unit.toString().toLowerCase() + " of stepped time");
                }
                frame();
            }
            return;
        }
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (!Boolean.TRUE.equals(condition.call())) {
            if (System.nanoTime() > deadline) {
                throw new TimeoutException("condition not met within " + timeout + " " + unit.toString().toLowerCase());
            }
            Thread.sleep(POLL_INTERVAL_MILLIS);
        }
    }

    /**
     * Runs the scene phases of a pulse at once on the FX thread: its pre-layout listeners, CSS and layout passes, and
     * its post-layout listeners. This is for checks between the events of one touch that the next pulse would show.
     * No animations run.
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

    /**
     * Steps the frames of the duration at once, in a {@link FxTest}. Each frame moves the controls' timers on by
     * 1/60 s, runs the actions queued so far, and then runs the requested pulse, which moves the animations on by as
     * much
     */
    public static void advance(Duration duration) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("steps the time of a @FxTest only");
        }
        for (long stepped = 0; stepped < Math.round(duration.toMillis() * 1e6); stepped += FRAME_NANOS) {
            frame();
        }
    }

    /**
     * Steps frames until one asks for no pulse, past every running motion and CSS transition, in a {@link FxTest}
     */
    public static void finishTransitions() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("steps the time of a @FxTest only");
        }
        long stepped = 0;
        do {
            if (stepped > FINISH_NANOS) {
                throw new IllegalStateException("still moving after " + FINISH_NANOS / 1_000_000_000 + " s of stepped time");
            }
            frame();
            stepped += FRAME_NANOS;
        } while (isPulseDue());
    }

    /**
     * Steps frames until the scene is at rest, in a {@link FxTest}, as Flutter's pumpAndSettle does. The controls'
     * timers move on only by the frames it steps, so a snackbar's timer stays pending until a call steps past it.
     */
    public static void settle(Scene scene) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("steps the time of a @FxTest only");
        }
        long stepped = 0;
        do {
            if (stepped > FINISH_NANOS) {
                throw new IllegalStateException("not at rest after " + FINISH_NANOS / 1_000_000_000 + " s of stepped time: " + unrest(scene));
            }
            frame();
            stepped += FRAME_NANOS;
        } while (!isAtRest(scene));
    }

    /**
     * Whether the scene is at rest: no animation runs, no pulse was requested, and its layout is done. On the FX
     * thread.
     */
    public static boolean isAtRest(Scene scene) {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("reads the pulses on the FX thread only");
        }
        return !isPulseDue() && !scene.getRoot().isNeedsLayout();
    }

    private static String unrest(Scene scene) {
        try {
            var toolkit = Toolkit.getToolkit();
            var unrest = new ArrayList<String>();
            if (ANIMATION_RUNNABLE.get(toolkit) != null) {
                unrest.add("an animation or animation timer runs" + runningAnimations());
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

    // each running animation and animation timer by its class, with the node it belongs to where one is found. Empty
    // where this JavaFX keeps the primary timer's receivers elsewhere
    private static String runningAnimations() {
        try {
            var running = new ArrayList<String>();
            for (Object animation : running()) {
                var type = animation.getClass();
                var name = type.isAnonymousClass() || type.isHidden() ? type.getName() : type.getSimpleName();
                var owner = owner(animation);
                running.add(owner == null ? name : name + " of " + owner);
            }
            return ": " + String.join(", ", running);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "";
        }
    }

    // each running Animation and AnimationTimer, from the primary timer's receivers
    private static List<Object> running() throws ReflectiveOperationException {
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
                    running.add(enclosing(receiver.invoke(record)));
                }
            }
        }
        return running;
    }

    // the Animation or AnimationTimer whose inner class the receiver is
    private static Object enclosing(Object receiver) throws ReflectiveOperationException {
        var outer = receiver.getClass().getDeclaredField("this$0");
        outer.setAccessible(true);
        return outer.get(receiver);
    }

    // the nearest node reached from the animation's key frames or fields, also through skins, properties, and
    // references, such as from a TextFieldSkin's caret Timeline over its handler and blink property to the TextField
    private static Node owner(Object animation) throws IllegalAccessException {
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
     * Whether the pulses of a {@link FxTest} run only when it steps them, not also from the toolkit's timer whenever a
     * nested loop of runQueued lets them in. On the FX thread.
     */
    static void holdPulses(boolean hold) {
        if (hold) {
            // a pulse already queued would release the hold as it ends
            runQueued();
        }
        held = hold;
        hold();
    }

    // A pulse posted by the toolkit before the hold does nothing while held. Otherwise it would release the hold as it
    // ends and let the toolkit's timer post the next, each moving the animations on by another 1/60 s.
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

    // the toolkit posts no pulse while it believes one is running
    private static void hold() {
        try {
            ((AtomicBoolean) PULSE_RUNNING.get(Toolkit.getToolkit())).set(held);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void frame() {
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
                    // the window kept its old bounds in this pulse, as with the toolkit's own pulses. The next one
                    // tries again
                    toolkit.requestNextPulse();
                }
            }
            hold();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        runQueued();
    }

    // a running animation or a scene that asked for a pulse
    private static boolean isPulseDue() {
        try {
            var toolkit = Toolkit.getToolkit();
            return ANIMATION_RUNNABLE.get(toolkit) != null || PULSE_REQUESTED.getBoolean(NEXT_PULSE_REQUESTED.get(toolkit));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // A window that shrinks while it reaches past the headless screen of 1000 x 1000, such as a popup at its edge,
    // clears its old area in a frame buffer of that width without clipping it (HeadlessWindow.clearRect, JavaFX 27).
    // The toolkit's own pulses log it and go on.
    private static boolean isHeadlessClearRect(Throwable error) {
        return error instanceof IndexOutOfBoundsException && Arrays.stream(error.getStackTrace())
                .anyMatch(frame -> frame.getClassName().equals("com.sun.glass.ui.headless.HeadlessWindow") && frame.getMethodName().equals("clearRect"));
    }

    // the actions that runLater queued so far, in a nested loop that ends with the one queued last
    private static void runQueued() {
        var key = new Object();
        Platform.runLater(() -> Platform.exitNestedEventLoop(key, null));
        Platform.enterNestedEventLoop(key);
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
    private static final long FRAME_NANOS = 1_000_000_000L / 60;
    private static final long FINISH_NANOS = 10_000_000_000L;
    // QuantumToolkit's pulse without the rendering: the animations, then the scenes. Also whether a pulse is due,
    // for a running animation or a scene that asked for one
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
    private static final int FX_TIMEOUT_MILLIS = 10_000;
    /** The budget for a whole FxTest body, which runs as one FX event */
    static final int FX_TEST_TIMEOUT_MILLIS = 120_000;
    static final String FIXED_PULSE_LENGTH = "com.sun.scenario.animation.fixed.pulse.length";
    static final String PRISM_ORDER = "prism.order";

    // read by ProgressLoop
    private static final String STILL_PROGRESS = "mobilefx.testing.stillProgress";

}

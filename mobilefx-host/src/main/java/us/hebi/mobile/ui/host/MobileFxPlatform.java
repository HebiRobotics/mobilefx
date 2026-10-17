package us.hebi.mobile.ui.host;

import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.util.Duration;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.ui.controls.MobileTheme.Appearance;
import us.hebi.mobile.ui.controls.MobileTheme.Keys;

import java.util.function.BooleanSupplier;

/**
 * MobilePlatform's state as read-only properties that change on the FX thread, and the state of
 * the window JavaFX renders into with what an app asks of it. Use it from the FX thread, the
 * first use starts the reports of the host.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class MobileFxPlatform {

    public static ReadOnlyObjectProperty<AppState> appStateProperty() {
        return appState.getReadOnlyProperty();
    }

    /**
     * Whether the system is set to its dark appearance
     */
    public static ReadOnlyBooleanProperty darkProperty() {
        return dark.getReadOnlyProperty();
    }

    /**
     * Whether the system asks apps to leave out animations
     */
    public static ReadOnlyBooleanProperty reducedMotionProperty() {
        return reducedMotion.getReadOnlyProperty();
    }

    /**
     * Whether iOS's Prefer Cross-Fade Transitions is on, a part of Reduce Motion. Always false on Android.
     */
    public static ReadOnlyBooleanProperty crossFadeProperty() {
        return crossFade.getReadOnlyProperty();
    }

    /**
     * Whether the app's interface is turned sideways
     */
    public static ReadOnlyBooleanProperty landscapeProperty() {
        return landscape.getReadOnlyProperty();
    }

    /**
     * [scene px] what the system bars, a display cutout and the home indicator cover of the scene
     * from its edges
     */
    public static ReadOnlyObjectProperty<Insets> safeAreaProperty() {
        return safeArea.getReadOnlyProperty();
    }

    /**
     * The software keyboard and how the system moves it there
     *
     * @param height   [scene px] the keyboard's overlap of the scene from its bottom edge, including
     *                 the home indicator or navigation bar underneath, 0 while hidden
     * @param duration the system's own animation, zero for a jump
     * @param curve    the system's timing curve
     */
    public record Keyboard(double height, Duration duration, Interpolator curve) {

        public static final Keyboard HIDDEN = new Keyboard(0, Duration.ZERO, Interpolator.LINEAR);

    }

    /**
     * Changes when the keyboard starts to move, so the app can move along
     */
    public static ReadOnlyObjectProperty<Keyboard> keyboardProperty() {
        return keyboard.getReadOnlyProperty();
    }

    /**
     * The finger that JavaFX turns into mouse events, as the system sampled it. The events have no time,
     * whole pixels on Android, and one place where the system took several
     *
     * @param pressNanos when it went down, on the system's clock for touches: MobilePlatform.clockNanos() on
     *                   iOS, SystemClock.uptimeMillis's on Android, which unlike it stops in deep sleep
     * @param liftNanos  when it lifted, 0 while it is down. On Android also 0 if it lifted before another
     *                   finger, which the mouse goes on with
     * @param nanos      when each sample was taken, oldest first: the press and every move since, of a long
     *                   drag the newest, which reach back a tenth of a second at least
     * @param x          [scene px] of each sample. On Android always in the stage's scene, which the scene
     *                   of a popup is offset from
     * @param y          [scene px] of each sample
     */
    public record Touch(long pressNanos, long liftNanos, long[] nanos, double[] x, double[] y) {
    }

    /**
     * The finger behind the mouse event that is being handled, the first one down of several. In a
     * handler of the release it has lifted. On Android a handler may find samples newer than its event,
     * and after a stall a finger that went down since
     */
    public static Touch getTouch() {
        long[] nanos = new long[touchCount];
        double[] x = new double[touchCount];
        double[] y = new double[touchCount];
        for (int i = 0; i < touchCount; i++) {
            int index = (touchStart + i) % TOUCH_SAMPLES;
            nanos[i] = touchNanos[index];
            x[i] = touchX[index];
            y[i] = touchY[index];
        }
        return new Touch(touchPressNanos, touchLiftNanos, nanos, x, y);
    }

    /**
     * @param handler called on the FX thread for Android's system back, true if the app went back
     *                itself. Without one or on false the app goes to the background, as the system
     *                does for a launcher's root activity since Android 12. iOS has no system back
     */
    public static void setBackHandler(BooleanSupplier handler) {
        backHandler = handler;
    }

    /**
     * The orientations the app keeps to. A landscape side is named by the way the phone is turned from portrait
     */
    public enum OrientationLock {
        /**
         * Turns as the phone is held, within the orientations the app declares
         */
        NONE,
        PORTRAIT,
        PORTRAIT_UPSIDE_DOWN,
        /**
         * The phone turned a quarter to the left, its top edge at the left
         */
        LANDSCAPE_LEFT,
        /**
         * The phone turned a quarter to the right, its top edge at the right
         */
        LANDSCAPE_RIGHT,
        /**
         * Left or right as the phone is held
         */
        LANDSCAPE,
        /**
         * Every orientation as the phone is held, upside down too
         */
        ALL

        // FxActivity and mobile_jfx.m know these by their order
    }

    /**
     * Keeps the app in those orientations until unlocked again with NONE
     */
    public static void setOrientationLock(OrientationLock lock) {
        orientationLock(lock.ordinal());
    }

    /**
     * Keeps the screen from dimming and locking until turned off again
     */
    public static void setKeepScreenOn(boolean on) {
        keepScreenOn(on ? 1 : 0);
    }

    /**
     * For an app with its own light or dark setting: the icons of the status and the navigation
     * bar on Android, on iOS the style of the window, which its status bar, the keyboard and the
     * system's sheets follow. darkProperty keeps telling what the system is set to
     *
     * @param appearance SYSTEM follows the system, as without a call
     */
    public static void setAppearance(Appearance appearance) {
        appDark(switch (appearance) {
            case SYSTEM -> -1;
            case LIGHT -> 0;
            case DARK -> 1;
        });
    }

    /**
     * The software keyboard a node gets from the next time it has the focus, null for the default:
     * text, or the password keyboard for a password field
     */
    public static void setKeyboardType(Node node, Keys keys) {
        if (keys != null) {
            node.getProperties().put(Keys.class, keys);
        } else {
            node.getProperties().remove(Keys.class);
        }
    }

    /**
     * Lets the software keyboard edit a node that has its own text model while that node has the
     * focus, null takes it away again. JavaFX's text controls need none
     */
    public static void setEditableText(Node node, EditableText text) {
        if (text != null) {
            node.getProperties().put(EditableText.class, text);
        } else {
            node.getProperties().remove(EditableText.class);
        }
    }

    /**
     * Gives a node the focus and leaves the software keyboard down until a tap on the node, as Android does
     * for the text field that has the focus again once a dialog or sheet over it has closed
     */
    public static void focusWithoutKeyboard(Node node) {
        TextInput.focusWithoutKeyboard(node);
    }

    /**
     * Shows the presented frames and JavaFX's pulses per second over the app, which the host counts and draws
     * outside JavaFX. A debug aid, off unless -Dmobile.ui.frameCounter=true was set before the first use
     */
    public static BooleanProperty frameCounterProperty() {
        return frameCounter;
    }

    @CEntryPoint(name = "mobile_jfx_safe_area")
    static void safeArea(IsolateThread thread, double top, double right, double bottom, double left) {
        Insets insets = new Insets(top, right, bottom, left);
        Platform.runLater(() -> safeArea.set(insets));
    }

    // The curve as the control points of a cubic bezier
    @CEntryPoint(name = "mobile_jfx_keyboard")
    static void keyboard(IsolateThread thread, double height, double seconds, double x1, double y1, double x2, double y2) {
        Keyboard moved = new Keyboard(height, Duration.seconds(seconds), Interpolator.SPLINE(x1, y1, x2, y2));
        Platform.runLater(() -> keyboard.set(moved));
    }

    @CEntryPoint(name = "mobile_jfx_back")
    static void back(IsolateThread thread) {
        try {
            Platform.runLater(() -> {
                BooleanSupplier handler = backHandler;
                if (handler == null || !handler.getAsBoolean()) {
                    leave();
                }
            });
        } catch (IllegalStateException toolkitNotStarted) {
            leave();
        }
    }

    private static void leave() {
        if (org.graalvm.nativeimage.Platform.includedIn(ANDROID.class)) {
            moveToBack();
        }
    }

    // A sample of the finger, before glass gets the event it is part of. iOS sends it on the FX thread. Android's
    // comes from the activity's thread and is queued ahead of glass's event, which monocle hands to the FX
    // thread in two turns of the same queue (AndroidInputDeviceRegistry, then MouseInput): the samples of the
    // events that waited in between are there before the handler runs
    @CEntryPoint(name = "mobile_jfx_touch")
    static void touch(IsolateThread thread, int phase, long nanos, double x, double y) {
        if (Platform.isFxApplicationThread()) {
            sample(phase, nanos, x, y);
        } else {
            Platform.runLater(() -> sample(phase, nanos, x, y));
        }
    }

    private static void sample(int phase, long nanos, double x, double y) {
        if (phase == TOUCH_LIFT) {
            touchLiftNanos = nanos;
            return;
        }
        if (phase == TOUCH_PRESS) {
            touchCount = 0;
            touchPressNanos = nanos;
            touchLiftNanos = 0;
        }
        // a ring, the oldest is overwritten when full
        int newest = (touchStart + touchCount) % TOUCH_SAMPLES;
        touchNanos[newest] = nanos;
        touchX[newest] = x;
        touchY[newest] = y;
        if (touchCount < TOUCH_SAMPLES) {
            touchCount++;
        } else {
            touchStart = (touchStart + 1) % TOUCH_SAMPLES;
        }
    }

    // mobile_jfx.c
    @CFunction("mobile_jfx_move_to_back")
    private static native void moveToBack();

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_set_orientation_lock")
    private static native void orientationLock(int lock);

    // mobile_jfx.c and mobile_jfx.m
    @CFunction("mobile_jfx_keep_screen_on")
    private static native void keepScreenOn(int on);

    // mobile_jfx.c and mobile_jfx.m: 1 dark, 0 light, -1 as the system
    @CFunction("mobile_jfx_app_dark")
    private static native void appDark(int dark);

    // mobile_jfx.c and mobile_jfx.m: the host sends the safe area now and from then on what changes,
    // each report with the reporting thread's own handle
    @CFunction("mobile_jfx_observe")
    private static native void observe();

    private static void readDisplay() {
        dark.set(MobilePlatform.isDark());
        reducedMotion.set(MobilePlatform.isReducedMotion());
        crossFade.set(MobilePlatform.isCrossFade());
        landscape.set(MobilePlatform.isLandscape());
    }

    private MobileFxPlatform() {
    }

    private static final ReadOnlyObjectWrapper<AppState> appState = new ReadOnlyObjectWrapper<>(MobilePlatform.getAppState());
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper(MobilePlatform.isDark());
    private static final ReadOnlyBooleanWrapper reducedMotion = new ReadOnlyBooleanWrapper(MobilePlatform.isReducedMotion());
    private static final ReadOnlyBooleanWrapper crossFade = new ReadOnlyBooleanWrapper(MobilePlatform.isCrossFade());
    private static final ReadOnlyBooleanWrapper landscape = new ReadOnlyBooleanWrapper(MobilePlatform.isLandscape());
    private static final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(Insets.EMPTY);
    private static final ReadOnlyObjectWrapper<Keyboard> keyboard = new ReadOnlyObjectWrapper<>(Keyboard.HIDDEN);
    private static final BooleanProperty frameCounter = new SimpleBooleanProperty(Boolean.getBoolean("mobile.ui.frameCounter"));
    private static volatile BooleanSupplier backHandler;

    // FxActivity and mobile_jfx.m, a move is 1
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_LIFT = 2;
    // a tenth of a second of a screen that samples 640 times a second, phones do 120 to 480
    private static final int TOUCH_SAMPLES = 64;

    // FX thread only: the newest samples of the finger
    private static final long[] touchNanos = new long[TOUCH_SAMPLES];
    private static final double[] touchX = new double[TOUCH_SAMPLES];
    private static final double[] touchY = new double[TOUCH_SAMPLES];
    private static int touchStart;
    private static int touchCount;
    private static long touchPressNanos;
    private static long touchLiftNanos;

    static {
        MobilePlatform.addAppStateListener(appState::set, Platform::runLater);
        MobilePlatform.addDisplayListener(MobileFxPlatform::readDisplay, Platform::runLater);
        observe();
        frameCounter.addListener((property, old, on) -> FrameCounter.show(on));
        FrameCounter.show(frameCounter.get());
    }

}

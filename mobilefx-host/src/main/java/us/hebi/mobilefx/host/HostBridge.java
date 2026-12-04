package us.hebi.mobilefx.host;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.geom.PickRay;
import com.sun.javafx.scene.NodeHelper;
import com.sun.javafx.scene.input.PickResultChooser;
import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.stage.Window;
import javafx.util.Duration;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.TouchSamples;
import us.hebi.mobilefx.host.MobileFx.Keyboard;
import us.hebi.mobilefx.host.internal.FxThread;
import us.hebi.mobilefx.host.internal.NativeViewCut;
import us.hebi.mobilefx.host.internal.NativeViewHole;

import java.util.List;

/**
 * The host's side that the library and its MobileApplication use and an app does not: the reports of the safe area,
 * the keyboard and the finger, the frame's time, and the text a node lets the software keyboard edit
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class HostBridge {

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
    record Touch(long pressNanos, long liftNanos, long[] nanos, double[] x, double[] y) {
    }

    /**
     * The finger behind the mouse event that is being handled, the first one down of several. In a
     * handler of the release it has lifted. On Android a handler may find samples newer than its event,
     * and after a stall a finger that went down since
     */
    static Touch getTouch() {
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
     * The time of the frame being made, on the system's clock for touches as {@link Touch}: the vsync of the display
     * link's frame on iOS. 0 on Android and the desktop, and while iOS's display link is paused
     */
    static long getFrameNanos() {
        return frameNanos0();
    }

    /**
     * Hides iOS's status bar or shows it again, as the glass controller's prefersStatusBarHidden. Nothing elsewhere
     */
    static void setStatusBarHidden(boolean hidden) {
        statusBarHidden0(hidden ? 1 : 0);
    }

    /**
     * Hands iOS's software keyboard to the finger of the drag that just started, which UIKit then moves along below the
     * keyboard's top and puts down or back up at the lift, as keyboardDismissMode interactive. False where it did not,
     * as without a finger on glass's view, and elsewhere
     */
    static boolean keyboardFollowsFinger() {
        return keyboardFollowsFinger0() != 0;
    }

    // Build.VERSION.RELEASE, e.g. "13" or "8.1.0", which Android 11 and later start with their major version. A preview
    // of the next version names it by its codename instead
    private static boolean isAndroid11() {
        String version = MobilePlatform.getOsVersion().orElse("");
        int end = 0;
        while (end < version.length() && Character.isDigit(version.charAt(end))) {
            end++;
        }
        return end == 0 ? !version.isEmpty() : Integer.parseInt(version.substring(0, end)) >= 11;
    }

    /**
     * Lets the software keyboard edit a node that has its own text model while that node has the
     * focus, null takes it away again. JavaFX's text controls need none
     */
    static void setEditableText(Node node, EditableText text) {
        if (text != null) {
            node.getProperties().put(EditableText.class, text);
        } else {
            node.getProperties().remove(EditableText.class);
        }
    }

    /**
     * Gives a node the focus with its software keyboard up, which a focus alone leaves down
     */
    static void showKeyboard(Node node) {
        TextInput.showKeyboard(node);
    }

    /**
     * Puts the software keyboard of the node that keeps the focus down until a tap on the node
     */
    static void hideKeyboard(Node node) {
        TextInput.hideKeyboard(node);
    }

    /**
     * The node that the software keyboard is up for, null while it is down
     */
    static ReadOnlyObjectProperty<Node> keyboardOwnerProperty() {
        return TextInput.keyboardOwnerProperty();
    }

    // a desktop's come from JavaFX, its color scheme too
    static void setSystemSettings() {
        MobileTheme.Host.setSystemDark(MobileFx.systemDarkProperty());
        MobileTheme.Host.setSystemAppearance(appearance -> MobilePlatform.setAppearance(switch (appearance) {
            case SYSTEM -> MobilePlatform.Appearance.SYSTEM;
            case LIGHT -> MobilePlatform.Appearance.LIGHT;
            case DARK -> MobilePlatform.Appearance.DARK;
        }));
        MobileTheme.Host.setSystemReducedMotion(MobileFx.reducedMotionProperty());
        MobileTheme.Host.setSystemCrossFade(MobileFx.crossFadeProperty());
        MobileTheme.Host.setSystemShowPasswords(MobileFx.showPasswordsProperty());
        MobileTheme.Host.setSystemFontScale(MobileFx.fontScaleProperty());
        MobileTheme.Host.setSystemSafeArea(MobileFx.safeAreaProperty());
        MobileTheme.Host.setSystemTouch(() -> {
            var touch = getTouch();
            return new TouchSamples(touch.liftNanos(), touch.nanos(), touch.x(), touch.y());
        });
        if (MobilePlatform.isIos()) {
            MobileTheme.Host.setSystemFrameNanos(HostBridge::getFrameNanos);
            MobileTheme.Host.setSystemStatusBarHidden(HostBridge::setStatusBarHidden);
            MobileTheme.Host.setSystemKeyboardFollowsFinger(HostBridge::keyboardFollowsFinger);
        }
        if (MobilePlatform.isAndroid() && isAndroid11()) {
            MobileTheme.Host.setSystemKeyboardScroll(KEYBOARD_SCROLL);
        }
        // the launcher sets the desktop's keyboard up with -Dmobilefx.keyboard, only the phones have native views
        // below the stage
        if (MobilePlatform.isAndroid() || MobilePlatform.isIos()) {
            setSystemKeyboard();
            MobileTheme.Host.setSystemHole(NativeViewHole::new, NativeViewCut::new);
        }
        MobileTheme.Host.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        MobileTheme.Host.setSystemHaptics(kind -> MobilePlatform.haptic(switch (kind) {
            case SELECTION -> MobilePlatform.Haptic.SELECTION;
            case LONG_PRESS -> MobilePlatform.Haptic.LONG_PRESS;
            case THRESHOLD -> MobilePlatform.Haptic.THRESHOLD;
            case TOGGLE_ON -> MobilePlatform.Haptic.TOGGLE_ON;
            case TOGGLE_OFF -> MobilePlatform.Haptic.TOGGLE_OFF;
        }));
        MobileTheme.Host.setSystemOrientationLock(lock -> MobilePlatform.setOrientationLock(switch (lock) {
            case ANY -> MobilePlatform.OrientationLock.NONE;
            case PORTRAIT -> MobilePlatform.OrientationLock.PORTRAIT;
            case LANDSCAPE -> MobilePlatform.OrientationLock.LANDSCAPE;
            case LANDSCAPE_LEFT -> MobilePlatform.OrientationLock.LANDSCAPE_LEFT;
            case ALL -> MobilePlatform.OrientationLock.ALL;
        }));
        MobileTheme.Host.setSystemKeepScreenOn(MobilePlatform::setKeepScreenOn);
    }

    // the phones', and the desktop's with DesktopKeyboard, ahead of the theme and the first scene
    static void setSystemKeyboard() {
        MobileTheme.Host.setSystemShowKeyboard(HostBridge::showKeyboard);
        MobileTheme.Host.setSystemHideKeyboard(HostBridge::hideKeyboard);
        MobileTheme.Host.setSystemKeyboardOwner(keyboardOwnerProperty());
    }

    @CEntryPoint(name = "mobilefx_host_safe_area")
    static void safeArea(IsolateThread thread, double top, double right, double bottom, double left) {
        Insets insets = new Insets(top, right, bottom, left);
        Platform.runLater(() -> MobileFx.safeArea.set(insets));
    }

    // The curve as the control points of a cubic bezier
    @CEntryPoint(name = "mobilefx_host_keyboard")
    static void keyboard(IsolateThread thread, double height, double seconds, double x1, double y1, double x2, double y2) {
        Keyboard moved = new Keyboard(height, Duration.seconds(seconds), Interpolator.SPLINE(x1, y1, x2, y2));
        Platform.runLater(() -> MobileFx.keyboard.set(moved));
    }

    // The keyboard's overlap in each frame of the display while a finger moves it, on the FX thread (keyboardFollowsFinger)
    @CEntryPoint(name = "mobilefx_host_keyboard_followed")
    static void keyboardFollowed(IsolateThread thread, double height) {
        Keyboard moved = new Keyboard(height, Duration.ZERO, Interpolator.LINEAR);
        if (Platform.isFxApplicationThread()) {
            MobileFx.keyboard.set(moved);
        } else {
            Platform.runLater(() -> MobileFx.keyboard.set(moved));
        }
    }

    // A sample of the finger, before glass gets the event it is part of. iOS sends it on the FX thread. Android's
    // comes from the activity's thread and is queued ahead of glass's event, which monocle hands to the FX
    // thread in two turns of the same queue (AndroidInputDeviceRegistry, then MouseInput): the samples of the
    // events that waited in between are there before the handler runs
    @CEntryPoint(name = "mobilefx_host_touch")
    static void touch(IsolateThread thread, int phase, long nanos, double x, double y) {
        if (Platform.isFxApplicationThread()) {
            sample(phase, nanos, x, y);
        } else {
            Platform.runLater(() -> sample(phase, nanos, x, y));
        }
    }

    // A tap on iOS's status bar, which UIKit hands to the hidden scroll view of mobilefx_host.m
    @CEntryPoint(name = "mobilefx_host_scroll_to_top")
    static void scrollToTop(IsolateThread thread) {
        Platform.runLater(() -> {
            for (Window window : Window.getWindows()) {
                if (window.getScene() != null && window.getScene().getRoot() instanceof MobileRoot root
                        && root.lookup(".shell") instanceof Shell shell) {
                    shell.scrollToTop();
                }
            }
        });
    }

    /**
     * The id of the interactive native view whose hole JavaFX picks at a point, 0 for none: the view that gets the
     * touch going down there, for its whole gesture. The topmost showing window at the point picks, as glass gives
     * the touch to that one. On the FX thread
     *
     * @param x [scene px] on the screen, which the primary stage's scene fills
     * @param y [scene px] on the screen
     */
    static int pickNativeView(double x, double y) {
        return idOf(pickedView(x, y));
    }

    // pickNativeView for a touch going down: one that goes to a view takes the focus from a text, which hides the
    // keyboard, as the root takes it when the keyboard goes (MobileRoot.blurOnKeyboardHide). iOS hit tests a touch
    // more than once
    static int touchNativeView(double x, double y) {
        NativeView view = pickedView(x, y);
        int id = idOf(view);
        Scene scene = view == null ? null : view.getScene();
        if (id != 0 && scene != null && TextInput.textOf(scene.getFocusOwner()) != null) {
            scene.getRoot().requestFocus();
        }
        return id;
    }

    // the view whose hole the topmost showing window at the point picks, null for none
    private static NativeView pickedView(double x, double y) {
        List<Window> windows = Window.getWindows();
        for (int i = windows.size() - 1; i >= 0; i--) {
            Window window = windows.get(i);
            Scene scene = window.getScene();
            double windowX = x - window.getX();
            double windowY = y - window.getY();
            if (scene == null || windowX < 0 || windowY < 0 || windowX >= window.getWidth() || windowY >= window.getHeight()) {
                continue;
            }
            var picked = new PickResultChooser();
            NodeHelper.pickNode(scene.getRoot(), new PickRay(windowX - scene.getX(), windowY - scene.getY(), 1,
                    Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY), picked);
            // the hole of a view that is not interactive is mouse transparent
            return picked.getIntersectedNode() instanceof NativeViewHole hole && hole.getParent() instanceof NativeView view ? view : null;
        }
        return null;
    }

    private static int idOf(NativeView view) {
        return view != null ? view.getNativeId() : 0;
    }

    // From the hit test of glass's host view in mobilefx_host.m, on iOS's main thread, which is the FX thread
    @CEntryPoint(name = "mobilefx_host_native_view_pick")
    static int nativeViewPick(IsolateThread thread, double x, double y) {
        return touchNativeView(x, y);
    }

    // From Android's FxView, which holds the touch until the id is back on its UI thread
    @CEntryPoint(name = "mobilefx_host_native_view_pick_later")
    static void nativeViewPickLater(IsolateThread thread, double x, double y) {
        Platform.runLater(() -> {
            // answers also when the pick throws, FxView holds the gesture until then
            int id = 0;
            try {
                id = touchNativeView(x, y);
            } finally {
                nativeViewPicked0(id);
            }
        });
    }

    // The edge swipe of UIKit over a native view, from the recognizer in mobilefx_host.m on the FX thread: whether one
    // may start where the finger went down, in scene px on the screen, over the view that pickNativeView finds
    @CEntryPoint(name = "mobilefx_host_edge_swipe_may_start")
    static int edgeSwipeMayStart(IsolateThread thread, double x, double y) {
        NativeView view = pickedView(x, y);
        if (view == null) {
            return 0;
        }
        Point2D point = toScene(view.getScene(), x, y);
        return MobileTheme.Host.startsEdgeSwipe(view, point.getX(), point.getY()) ? 1 : 0;
    }

    // Its press where the finger went down, then its moves and its lift, also a cancel's, x and y as above: mouse
    // events at the view picked at the press, as JavaFX's from glass's touches. Not synthesized, the system's samples
    // are of the touches of glass's views only
    @CEntryPoint(name = "mobilefx_host_edge_swipe")
    static void edgeSwipe(IsolateThread thread, int phase, double x, double y) {
        if (phase == TOUCH_PRESS) {
            edgeSwipeView = pickedView(x, y);
        }
        NativeView view = edgeSwipeView;
        if (phase == TOUCH_LIFT) {
            edgeSwipeView = null;
        }
        Scene scene = view == null ? null : view.getScene();
        if (scene == null || scene.getWindow() == null) {
            return;
        }
        Point2D point = toScene(scene, x, y);
        var type = phase == TOUCH_PRESS ? MouseEvent.MOUSE_PRESSED : phase == TOUCH_LIFT ? MouseEvent.MOUSE_RELEASED : MouseEvent.MOUSE_DRAGGED;
        // a throw of an app's handler goes to the uncaught handler, as one from glass's events does
        try {
            Event.fireEvent(view, new MouseEvent(type, point.getX(), point.getY(), x, y, MouseButton.PRIMARY, 1, false, false, false, false,
                    phase != TOUCH_LIFT, false, false, false, false, false, new PickResult(view, point.getX(), point.getY())));
        } catch (Throwable e) {
            FxThread.reportUncaught(e);
        }
    }

    // a point in scene px on the screen in a shown scene
    private static Point2D toScene(Scene scene, double x, double y) {
        Window window = scene.getWindow();
        return new Point2D(x - window.getX() - scene.getX(), y - window.getY() - scene.getY());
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

    // starts the reports, from MobileFx's first use
    static void observe() {
        observe0();
    }

    private HostBridge() {
    }

    // Android's software keyboard as Compose's imeNestedScroll moves it, through WindowInsetsAnimationController of
    // Android 11, in dp, which are JavaFX px on Android
    private static final MobileTheme.Host.KeyboardScroll KEYBOARD_SCROLL = new MobileTheme.Host.KeyboardScroll() {
        @Override
        public void scrolled(double pixels) {
            keyboardScrolled0(pixels);
        }

        @Override
        public void released(double pixelsPerSecond) {
            keyboardReleased0(pixelsPerSecond);
        }

        @Override
        public double shown() {
            return keyboardShown0();
        }
    };

    // FxActivity and mobilefx_host.m, a move is 1
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_LIFT = 2;
    // a tenth of a second of a screen that samples 640 times a second, phones do 120 to 480
    private static final int TOUCH_SAMPLES = 64;

    // FX thread only: the view of the edge swipe that a finger holds, null for none
    private static NativeView edgeSwipeView;

    // FX thread only: the newest samples of the finger
    private static final long[] touchNanos = new long[TOUCH_SAMPLES];
    private static final double[] touchX = new double[TOUCH_SAMPLES];
    private static final double[] touchY = new double[TOUCH_SAMPLES];
    private static int touchStart;
    private static int touchCount;
    private static long touchPressNanos;
    private static long touchLiftNanos;

    // ================== NATIVE SECTION ==================

    // The host sends the safe area now and from then on what changes, each report with the reporting
    // thread's own handle. A desktop has no safe area and no software keyboard
    private static void observe0() {
        MobileNatives.missing();
    }

    // mobilefx_host.m on iOS
    private static long frameNanos0() {
        return 0;
    }

    // mobilefx_host.m on iOS
    private static void statusBarHidden0(int hidden) {
    }

    // mobilefx_host.m on iOS
    private static int keyboardFollowsFinger0() {
        return 0;
    }

    // mobilefx_host.c on Android
    private static void nativeViewPicked0(int id) {
    }

    // mobilefx_host.c on Android
    private static void keyboardScrolled0(double dp) {
    }

    // mobilefx_host.c on Android
    private static void keyboardReleased0(double dpPerSecond) {
    }

    // mobilefx_host.c on Android
    private static double keyboardShown0() {
        return 0;
    }

}

// see META-INF/mobile/native/android/mobilefx_host.c and ios/mobilefx_host.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(HostBridge.class)
final class HostBridgeSubstitutions {

    @Substitute
    @CFunction("mobilefx_host_observe")
    private static native void observe0();

}

// see META-INF/mobile/native/android/mobilefx_host.c
@Platforms(ANDROID.class)
@TargetClass(HostBridge.class)
final class HostBridgeAndroid {

    @Substitute
    @CFunction("mobilefx_host_native_view_picked")
    private static native void nativeViewPicked0(int id);

    @Substitute
    @CFunction("mobilefx_host_keyboard_scrolled")
    private static native void keyboardScrolled0(double dp);

    @Substitute
    @CFunction("mobilefx_host_keyboard_released")
    private static native void keyboardReleased0(double dpPerSecond);

    @Substitute
    @CFunction("mobilefx_host_keyboard_shown")
    private static native double keyboardShown0();

}

// see META-INF/mobile/native/ios/mobilefx_host.m
@Platforms(IOS.class)
@TargetClass(HostBridge.class)
final class HostBridgeIos {

    @Substitute
    @CFunction("mobilefx_host_frame_nanos")
    private static native long frameNanos0();

    @Substitute
    @CFunction("mobilefx_host_status_bar_hidden")
    private static native void statusBarHidden0(int hidden);

    @Substitute
    @CFunction("mobilefx_host_keyboard_follows_finger")
    private static native int keyboardFollowsFinger0();

}

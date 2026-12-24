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
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.controls.TouchSamples;
import us.hebi.mobilefx.host.MobileFx.KeyboardOverlap;
import us.hebi.mobilefx.host.internal.FxThread;
import us.hebi.mobilefx.host.internal.NativeViewOuterHole;
import us.hebi.mobilefx.host.internal.NativeViewHole;

import java.util.List;

/**
 * The host's side, used by the library and its MobileApplication but not by an app: the reports of the safe area,
 * the keyboard, and the touch, the frame's time, and the text a node lets the software keyboard edit
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class HostBridge {

    /**
     * The touch that JavaFX turns into mouse events, with the samples the system took. The mouse events carry no
     * time, Android reports whole pixels, and one event position can cover several samples
     *
     * @param pressNanos when it went down, on the system's clock for touches: MobilePlatform.clockNanos() on
     *                   iOS, and SystemClock.uptimeMillis's clock on Android, which unlike clockNanos stops in
     *                   deep sleep
     * @param liftNanos  when it lifted, 0 while it is down. On Android also 0 if it lifted before another
     *                   finger, which the mouse continues with
     * @param canceled   whether the system took it away, such as for a home swipe. Glass reports that as a lift
     * @param nanos      when each sample was taken, oldest first: the press and every move since. For a long
     *                   drag the newest samples, which reach back at least a tenth of a second
     * @param x          [scene px] of each sample. On Android always in the stage's scene, from which the
     *                   scene of a popup is offset
     * @param y          [scene px] of each sample
     */
    record Touch(long pressNanos, long liftNanos, boolean canceled, long[] nanos, double[] x, double[] y) {
    }

    /**
     * The touch behind the mouse event being handled, the first one down of several. In a handler of
     * the release it has lifted. On Android a handler may find samples newer than its event, and after
     * a stall a finger that went down since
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
        return new Touch(touchPressNanos, touchLiftNanos, touchCanceled, nanos, x, y);
    }

    /**
     * The time of the frame being made, on the system's clock for touches as {@link Touch}: the vsync of the display
     * link's frame on iOS. 0 on Android and the desktop, and while iOS's display link is paused
     */
    static long getFrameNanos() {
        return frameNanos0();
    }

    /**
     * Hides iOS's status bar or shows it again, through the glass controller's prefersStatusBarHidden. Does nothing
     * elsewhere
     */
    static void setStatusBarHidden(boolean hidden) {
        statusBarHidden0(hidden ? 1 : 0);
    }

    /**
     * Hands iOS's software keyboard to the finger of the drag that just started. UIKit then moves the keyboard with the
     * finger below its top edge and puts it down or back up at the lift, as with keyboardDismissMode interactive. False
     * where it did not, such as without a finger on glass's view, and on other platforms
     */
    static boolean handKeyboardToFinger() {
        return handKeyboardToFinger0() != 0;
    }

    // Reads Build.VERSION.RELEASE, e.g., "13" or "8.1.0", which starts with the major version on Android 11 and later.
    // A preview of the next version has a codename instead
    private static boolean isAndroid11OrLater() {
        String version = MobilePlatform.getOsVersion().orElse("");
        int end = 0;
        while (end < version.length() && Character.isDigit(version.charAt(end))) {
            end++;
        }
        return end == 0 ? !version.isEmpty() : Integer.parseInt(version.substring(0, end)) >= 11;
    }

    /**
     * Lets the software keyboard edit a node that has its own text model while that node has the
     * focus. null removes it again. JavaFX's text controls need none
     */
    static void setEditableText(Node node, EditableText text) {
        if (text != null) {
            node.getProperties().put(EditableText.class, text);
        } else {
            node.getProperties().remove(EditableText.class);
        }
    }

    /**
     * Gives a node the focus with its software keyboard up. A focus alone leaves the keyboard down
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

    // a desktop's come from JavaFX, as does its color scheme
    static void setSystemSettings() {
        SystemServices.setSystemDark(MobileFx.systemDarkProperty());
        SystemServices.setOnAppearanceChanged(appearance -> MobilePlatform.setAppearance(switch (appearance) {
            case SYSTEM -> MobilePlatform.Appearance.SYSTEM;
            case LIGHT -> MobilePlatform.Appearance.LIGHT;
            case DARK -> MobilePlatform.Appearance.DARK;
        }));
        SystemServices.setSystemReducedMotion(MobileFx.reducedMotionProperty());
        SystemServices.setSystemCrossFade(MobileFx.crossFadeProperty());
        SystemServices.setSystemShowPasswords(MobileFx.showPasswordsProperty());
        SystemServices.setSystemFontScale(MobileFx.fontScaleProperty());
        SystemServices.setSystemSafeArea(MobileFx.safeAreaProperty());
        SystemServices.setSystemTouchSamples(() -> {
            var touch = getTouch();
            return new TouchSamples(touch.liftNanos(), touch.canceled(), touch.nanos(), touch.x(), touch.y());
        });
        if (MobilePlatform.isIos()) {
            SystemServices.setSystemFrameNanos(HostBridge::getFrameNanos);
            SystemServices.setOnStatusBarHiddenChanged(HostBridge::setStatusBarHidden);
            SystemServices.setSystemKeyboardHandover(HostBridge::handKeyboardToFinger);
        }
        if (MobilePlatform.isAndroid() && isAndroid11OrLater()) {
            SystemServices.setSystemKeyboardScroll(KEYBOARD_SCROLL);
        }
        // the launcher sets up the desktop's keyboard with -Dmobilefx.keyboard. Only the phones have native views
        // below the stage
        if (MobilePlatform.isAndroid() || MobilePlatform.isIos()) {
            setSystemKeyboard();
            SystemServices.setNativeViewHoleFactories(NativeViewHole::new, NativeViewOuterHole::new);
        }
        SystemServices.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        SystemServices.setOnPlayHaptic(kind -> MobilePlatform.playHaptic(switch (kind) {
            case SELECTION -> MobilePlatform.Haptic.SELECTION;
            case LONG_PRESS -> MobilePlatform.Haptic.LONG_PRESS;
            case THRESHOLD -> MobilePlatform.Haptic.THRESHOLD;
            case TOGGLE_ON -> MobilePlatform.Haptic.TOGGLE_ON;
            case TOGGLE_OFF -> MobilePlatform.Haptic.TOGGLE_OFF;
        }));
        SystemServices.setOnOrientationLockChanged(lock -> MobilePlatform.setOrientationLock(switch (lock) {
            case ANY -> MobilePlatform.OrientationLock.ANY;
            case PORTRAIT -> MobilePlatform.OrientationLock.PORTRAIT;
            case LANDSCAPE -> MobilePlatform.OrientationLock.LANDSCAPE;
            case LANDSCAPE_LEFT -> MobilePlatform.OrientationLock.LANDSCAPE_LEFT;
            case ALL -> MobilePlatform.OrientationLock.ALL;
        }));
        SystemServices.setOnKeepScreenOnChanged(MobilePlatform::setKeepScreenOn);
    }

    // the phones', and the desktop's with DesktopKeyboard, ahead of the theme and the first scene
    static void setSystemKeyboard() {
        SystemServices.setOnShowKeyboard(HostBridge::showKeyboard);
        SystemServices.setOnHideKeyboard(HostBridge::hideKeyboard);
        SystemServices.setSystemKeyboardOwner(keyboardOwnerProperty());
    }

    @CEntryPoint(name = "mobilefx_host_safe_area")
    static void onSafeArea(IsolateThread thread, double top, double right, double bottom, double left) {
        Insets insets = new Insets(top, right, bottom, left);
        Platform.runLater(() -> MobileFx.safeArea.set(insets));
    }

    // The curve as the control points of a cubic bezier
    @CEntryPoint(name = "mobilefx_host_keyboard")
    static void onKeyboard(IsolateThread thread, double height, double seconds, double x1, double y1, double x2, double y2) {
        KeyboardOverlap moved = new KeyboardOverlap(height, Duration.seconds(seconds), Interpolator.SPLINE(x1, y1, x2, y2));
        Platform.runLater(() -> MobileFx.keyboard.set(moved));
    }

    // The keyboard's overlap in each frame of the display while a finger moves it, on the FX thread
    // (handKeyboardToFinger)
    @CEntryPoint(name = "mobilefx_host_keyboard_followed")
    static void onKeyboardDragged(IsolateThread thread, double height) {
        KeyboardOverlap moved = new KeyboardOverlap(height, Duration.ZERO, Interpolator.LINEAR);
        if (Platform.isFxApplicationThread()) {
            MobileFx.keyboard.set(moved);
        } else {
            Platform.runLater(() -> MobileFx.keyboard.set(moved));
        }
    }

    // A sample of the touch, before glass gets the event it is part of. iOS sends it on the FX thread. Android's
    // comes from the activity's thread and is queued ahead of glass's event, which monocle passes to the FX
    // thread in two turns of the same queue (AndroidInputDeviceRegistry, then MouseInput). So the samples of the
    // events that waited in between are there before the handler runs
    @CEntryPoint(name = "mobilefx_host_touch")
    static void onTouch(IsolateThread thread, int phase, long nanos, double x, double y) {
        if (Platform.isFxApplicationThread()) {
            addTouchSample(phase, nanos, x, y);
        } else {
            Platform.runLater(() -> addTouchSample(phase, nanos, x, y));
        }
    }

    // A tap on iOS's status bar, which UIKit passes to the hidden scroll view of mobilefx_host.m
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
     * The id of the interactive native view whose hole JavaFX picks at a point, 0 for none. That view gets a touch that
     * goes down at the point, for the touch's whole gesture. The topmost showing window at the point picks, since glass
     * gives the touch to that window. On the FX thread
     *
     * @param x [scene px] on the screen, which the primary stage's scene fills
     * @param y [scene px] on the screen
     */
    static int pickNativeView(double x, double y) {
        return getId(findPickedView(x, y));
    }

    // Same as pickNativeView, but for a touch that goes down. If the touch goes to a view, a focused text loses the
    // focus to the root, which hides the keyboard. The root also takes the focus when the keyboard closes
    // (MobileRoot.clearFocusOnKeyboardHide). iOS hit tests a touch more than once
    static int touchNativeView(double x, double y) {
        NativeView view = findPickedView(x, y);
        int id = getId(view);
        Scene scene = view == null ? null : view.getScene();
        if (id != 0 && scene != null && TextInput.getEditableText(scene.getFocusOwner()) != null) {
            scene.getRoot().requestFocus();
        }
        return id;
    }

    // the view whose hole is picked by the topmost showing window at the point, null for none
    private static NativeView findPickedView(double x, double y) {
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

    private static int getId(NativeView view) {
        return view != null ? view.getNativeId() : 0;
    }

    // From the hit test of the glass host view in mobilefx_host.m, on the iOS main thread, which is the FX thread
    @CEntryPoint(name = "mobilefx_host_native_view_pick")
    static int nativeViewPick(IsolateThread thread, double x, double y) {
        return touchNativeView(x, y);
    }

    // Called by Android's FxView, which holds the touch until the id is back on its UI thread
    @CEntryPoint(name = "mobilefx_host_native_view_pick_later")
    static void nativeViewPickLater(IsolateThread thread, double x, double y) {
        Platform.runLater(() -> {
            // answers also when the pick throws, since FxView holds the gesture until the answer
            int id = 0;
            try {
                id = touchNativeView(x, y);
            } finally {
                nativeViewPicked0(id);
            }
        });
    }

    // The edge swipe of UIKit over a native view, from the recognizer in mobilefx_host.m on the FX thread. Whether a
    // swipe may start where the finger went down, in scene px on the screen, over the view found by pickNativeView
    @CEntryPoint(name = "mobilefx_host_edge_swipe_may_start")
    static int edgeSwipeMayStart(IsolateThread thread, double x, double y) {
        NativeView view = findPickedView(x, y);
        if (view == null) {
            return 0;
        }
        Point2D point = toScene(view.getScene(), x, y);
        return SystemServices.canStartSwipe(view, point.getX(), point.getY()) ? 1 : 0;
    }

    // Its press where the finger went down, then its moves and its lift, also for a cancel, with x and y as above.
    // Mouse events at the view picked at the press, as JavaFX makes them from glass's touches. Not synthesized, since
    // the system's samples are of the touches of glass's views only
    @CEntryPoint(name = "mobilefx_host_edge_swipe")
    static void edgeSwipe(IsolateThread thread, int phase, double x, double y) {
        if (phase == TOUCH_PRESS) {
            edgeSwipeView = findPickedView(x, y);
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

    private static void addTouchSample(int phase, long nanos, double x, double y) {
        if (phase == TOUCH_LIFT || phase == TOUCH_CANCEL) {
            touchLiftNanos = nanos;
            touchCanceled = phase == TOUCH_CANCEL;
            return;
        }
        if (phase == TOUCH_PRESS) {
            touchCount = 0;
            touchPressNanos = nanos;
            touchLiftNanos = 0;
            touchCanceled = false;
        }
        // a ring, so the oldest is overwritten when full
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

    // starts the reports, called by the first use of MobileFx
    static void startReports() {
        observe0();
    }

    private HostBridge() {
    }

    // Android's software keyboard as Compose's imeNestedScroll moves it, through WindowInsetsAnimationController of
    // Android 11, in dp, which are JavaFX px on Android
    private static final SystemServices.KeyboardScroll KEYBOARD_SCROLL = new SystemServices.KeyboardScroll() {
        @Override
        public void moveBy(double pixels) {
            moveKeyboardBy0(pixels);
        }

        @Override
        public void release(double pixelsPerSecond) {
            releaseKeyboard0(pixelsPerSecond);
        }

        @Override
        public double getShownOverlap() {
            return getShownKeyboardOverlap0();
        }
    };

    // FxActivity and mobilefx_host.m, a move is 1
    private static final int TOUCH_PRESS = 0;
    private static final int TOUCH_LIFT = 2;
    private static final int TOUCH_CANCEL = 3;
    // a tenth of a second of a screen that samples 640 times a second, phones do 120 to 480
    private static final int TOUCH_SAMPLES = 64;

    // FX thread only: the view of the edge swipe held by a finger, null for none
    private static NativeView edgeSwipeView;

    // FX thread only: the newest samples of the touch
    private static final long[] touchNanos = new long[TOUCH_SAMPLES];
    private static final double[] touchX = new double[TOUCH_SAMPLES];
    private static final double[] touchY = new double[TOUCH_SAMPLES];
    private static int touchStart;
    private static int touchCount;
    private static long touchPressNanos;
    private static long touchLiftNanos;
    private static boolean touchCanceled;

    // ================== NATIVE SECTION ==================

    // The host sends the safe area now and every change from then on, each report with the reporting
    // thread's own handle. A desktop has no safe area and no software keyboard
    private static void observe0() {
        MobileNatives.requireLinked();
    }

    // mobilefx_host.m on iOS
    private static long frameNanos0() {
        return 0;
    }

    // mobilefx_host.m on iOS
    private static void statusBarHidden0(int hidden) {
    }

    // mobilefx_host.m on iOS
    private static int handKeyboardToFinger0() {
        return 0;
    }

    // mobilefx_host.c on Android
    private static void nativeViewPicked0(int id) {
    }

    // mobilefx_host.c on Android
    private static void moveKeyboardBy0(double dp) {
    }

    // mobilefx_host.c on Android
    private static void releaseKeyboard0(double dpPerSecond) {
    }

    // mobilefx_host.c on Android
    private static double getShownKeyboardOverlap0() {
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
    @CFunction("mobilefx_host_move_keyboard_by")
    private static native void moveKeyboardBy0(double dp);

    @Substitute
    @CFunction("mobilefx_host_release_keyboard")
    private static native void releaseKeyboard0(double dpPerSecond);

    @Substitute
    @CFunction("mobilefx_host_get_shown_keyboard_overlap")
    private static native double getShownKeyboardOverlap0();

}

// see META-INF/mobile/native/ios/mobilefx_host.m
@Platforms(IOS.class)
@TargetClass(HostBridge.class)
final class HostBridgeIos {

    @Substitute
    @CFunction("mobilefx_host_frame_nanos")
    private static native long frameNanos0();

    @Substitute
    @CFunction("mobilefx_host_set_status_bar_hidden")
    private static native void statusBarHidden0(int hidden);

    @Substitute
    @CFunction("mobilefx_host_hand_keyboard_to_finger")
    private static native int handKeyboardToFinger0();

}

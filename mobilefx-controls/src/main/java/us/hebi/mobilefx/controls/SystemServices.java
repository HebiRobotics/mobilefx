package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableDoubleValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.MobileTheme.Haptic;

import java.time.format.FormatStyle;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Connects the controls to features of the system that JavaFX does not provide, such as the safe area or haptic
 * feedback. mobilefx-host calls the setters, so apps don't need this class.
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
public final class SystemServices {

    /**
     * The stylesheet that {@link MobileTheme#install} sets for the platform and the text size of the system
     */
    public static String getStylesheet() {
        return MobileTheme.getCurrentStylesheet();
    }

    /**
     * Sets the dark mode of the system for {@link Appearance#SYSTEM}. The iOS and Android ports of glass do not report
     * it in the platform preferences of JavaFX, so the phones use MobileFx.systemDarkProperty() of mobilefx-host. Takes
     * effect at once.
     *
     * @param dark null for the preferences of JavaFX, as on the desktop
     */
    public static void setSystemDark(ObservableBooleanValue dark) {
        if (systemDark != null) {
            systemDark.removeListener(systemListener);
        }
        systemDark = dark;
        if (dark != null) {
            dark.addListener(systemListener);
        }
        if (MobileTheme.installed) {
            MobileTheme.restyleWindows();
        }
    }

    /**
     * Sets the callback that passes the appearance of the app on to the system (MobilePlatform.setAppearance of
     * mobilefx-platform). The system uses it for what it draws over and next to the scene:
     * <ul>
     * <li>Android: the icons of the status bar and the navigation bar. They would otherwise stay white on a light app
     * while the system is dark.</li>
     * <li>iOS: the style of the window, which the status bar, the keyboard, and the sheets of the system follow</li>
     * </ul>
     * The callback gets the current appearance at once, and the new one after every change.
     *
     * @param appearance gets the appearance on the FX thread. SYSTEM lets the system decide. Null for none, as on the
     *                   desktop
     */
    public static void setOnAppearanceChanged(Consumer<Appearance> appearance) {
        onAppearanceChanged = appearance;
        MobileTheme.sendSystemAppearance();
    }

    /**
     * Sets the callback that hides the status bar on iOS, for example over the black background of the PhotoViewer as
     * in Photos. It gets the current state at once. Similar to prefersStatusBarHidden of UIViewController.
     *
     * @param hidden gets true to hide the status bar and false to show it again, on the FX thread. Null for none, as on
     *               the desktop and on Android, where the overlays do not hide the status bar
     */
    public static void setOnStatusBarHiddenChanged(Consumer<Boolean> hidden) {
        onStatusBarHiddenChanged = hidden;
        if (hidden != null) {
            hidden.accept(MobileTheme.statusBarHidden);
        }
    }

    /**
     * Sets the reduced motion of the system for {@link Animations#SYSTEM}. The iOS and Android ports of glass do not
     * report it in the platform preferences of JavaFX, so the phones use MobileFx.reducedMotionProperty() of
     * mobilefx-host. Takes effect at once.
     *
     * @param reduced null for the preferences of JavaFX, as on the desktop
     */
    public static void setSystemReducedMotion(ObservableBooleanValue reduced) {
        if (systemReducedMotion != null) {
            systemReducedMotion.removeListener(systemListener);
        }
        systemReducedMotion = reduced;
        if (reduced != null) {
            reduced.addListener(systemListener);
        }
        if (MobileTheme.installed) {
            Window.getWindows().forEach(MobileTheme::styleWindow);
        }
    }

    /**
     * Sets the state of Prefer Cross-Fade Transitions on iOS (MobileFx.crossFadeProperty() of mobilefx-host). With the
     * iOS theme, {@link Animations#SYSTEM} becomes {@link Animations#CROSS_FADE} if this and reduced motion are on.
     * JavaFX has no such preference. Takes effect at once.
     *
     * @param crossFade null for none, as on the desktop
     */
    public static void setSystemCrossFade(ObservableBooleanValue crossFade) {
        if (systemCrossFade != null) {
            systemCrossFade.removeListener(systemListener);
        }
        systemCrossFade = crossFade;
        if (crossFade != null) {
            crossFade.addListener(systemListener);
        }
        if (MobileTheme.installed) {
            Window.getWindows().forEach(MobileTheme::styleWindow);
        }
    }

    /**
     * Sets whether a password field briefly shows the last typed character (MobileFx.showPasswordsProperty() of
     * mobilefx-host). On Android this is the Show passwords setting, and on iOS it is always true. JavaFX has no such
     * preference.
     *
     * @param showPasswords null for off, as without mobilefx-host
     */
    public static void setSystemShowPasswords(ObservableBooleanValue showPasswords) {
        systemShowPasswords = showPasswords;
    }

    /**
     * Sets the insets that are covered by the system bars, a display cutout, and the home indicator, such as
     * MobileFx.safeAreaProperty() of mobilefx-host. They are used by a {@link Shell} that has no safe area set,
     * and by the menus on a {@link MobileRoot}, such as the one of a ChoiceBox. The screen bounds on Android include
     * the bars. Takes effect at once.
     *
     * @param safeArea [scene px] null for none, as on the desktop
     */
    public static void setSystemSafeArea(ObservableValue<Insets> safeArea) {
        reportedSafeArea = safeArea;
        MobileTheme.bindSystemSafeArea(safeArea);
    }

    /**
     * Sets the text size of the system. The text of the controls and of custom nodes with a {@link TextRole} scales
     * with it. 1.0 is the default size of the platform. Takes effect at once on every window after
     * {@link MobileTheme#install()}.
     *
     * @param scale relative to the default size of the platform, such as fontScale on Android. Null for 1.0, as on the
     *              desktop
     */
    public static void setSystemFontScale(ObservableDoubleValue scale) {
        double old = MobileTheme.getFontScale();
        if (systemFontScale != null) {
            systemFontScale.removeListener(fontScaleListener);
        }
        systemFontScale = scale;
        if (scale != null) {
            scale.addListener(fontScaleListener);
        }
        if (MobileTheme.installed && MobileTheme.getFontScale() != old) {
            Application.setUserAgentStylesheet(MobileTheme.getCurrentStylesheet());
        }
    }

    /**
     * Sets the source of the touch samples of the system for the mouse event that is being handled. The controls use
     * them for the release speed of a {@link WheelPicker}, for example. The events of JavaFX have no timestamps, and
     * the handlers run in bunches while the FX thread is busy. mobilefx-host provides the samples. Takes effect at
     * once.
     *
     * @param touch called on the FX thread in a handler of the release. Null to use the times of the handlers, as on
     *              the desktop
     */
    public static void setSystemTouchSamples(Supplier<TouchSamples> touch) {
        systemTouchSamples = touch;
    }

    /**
     * Sets the source for the system time of the frame that is being rendered, on the same clock as the touch samples
     * ({@link #setSystemTouchSamples}). A drag uses it to resample the position of the finger for each frame. Takes
     * effect at once.
     *
     * @param frameNanos called on the FX thread during a pulse, returns 0 if unknown. Null to use the times of the
     *                   pulses, as on the desktop
     */
    public static void setSystemFrameNanos(LongSupplier frameNanos) {
        systemFrameNanos = frameNanos;
    }

    /**
     * Sets the action that focuses a node and shows the software keyboard for it. It is used by
     * {@link InputTraits#showKeyboard} and by controls that open the keyboard together with a field, such as a date
     * picker dialog in input mode. mobilefx-host provides it. Takes effect at once.
     *
     * @param show focuses the node and asks for the keyboard. Null to only call requestFocus, as on the desktop
     */
    public static void setOnShowKeyboard(Consumer<Node> show) {
        onShowKeyboard = show;
    }

    /**
     * Sets the action that hides the software keyboard of a node that keeps the focus. The keyboard comes back when the
     * user taps on the node. The date picker dialog of Material uses this for the field that opened it. mobilefx-host
     * provides the action. Takes effect at once.
     *
     * @param hide null for none, as on the desktop
     */
    public static void setOnHideKeyboard(Consumer<Node> hide) {
        onHideKeyboard = hide;
    }

    /**
     * Sets the node that the software keyboard is open for. The value is null while the keyboard is closed. A focused
     * text control only shows a blinking caret while the keyboard is open for it. On iOS, sheets, side sheets, and
     * dialogs give the keyboard back to that node when they close. mobilefx-host provides the node.
     * <p>
     * This is read when the skin of a text control is created, so it has to be set before {@link MobileTheme#install}
     * and the first scene.
     *
     * @param owner null for the focus owner, as on the desktop, where a focused text control always takes keys
     */
    public static void setSystemKeyboardOwner(ObservableValue<Node> owner) {
        systemKeyboardOwner = owner;
    }

    /**
     * Sets the action that hands the software keyboard to a drag that starts to scroll a container with
     * {@link KeyboardDismissMode#INTERACTIVE}. The drag then moves the keyboard, and
     * {@link MobileRoot#setKeyboardOverlap} gets the position in each frame. mobilefx-host provides this on iOS. Takes
     * effect at once. Similar to the interactive mode of UIScrollView.
     *
     * @param follow returns whether the drag got the keyboard. If not, INTERACTIVE hides the keyboard like ON_DRAG.
     *               Null for none
     */
    public static void setSystemKeyboardHandover(BooleanSupplier follow) {
        systemKeyboardHandover = follow;
    }

    /**
     * Sets how a drag in a container with {@link KeyboardDismissMode#INTERACTIVE} moves the software keyboard. A drag
     * down closes the keyboard before the content scrolls, and a drag up past the end of the content opens it.
     * mobilefx-host provides this on Android 11 and later. Takes effect at once. Similar to imeNestedScroll in Compose.
     *
     * @param scroll null for none, so INTERACTIVE hides the keyboard like ON_DRAG
     */
    public static void setSystemKeyboardScroll(KeyboardScroll scroll) {
        systemKeyboardScroll = scroll;
    }

    /**
     * Moves the software keyboard with a drag. All values are in scene px, and positive values open the keyboard.
     * Similar to WindowInsetsNestedScrollConnection in Compose.
     */
    public interface KeyboardScroll {

        /**
         * @param pixels distance that the finger moved the keyboard, positive toward shown
         */
        void moveBy(double pixels);

        /**
         * Called when the touch ends. The keyboard then animates to shown or hidden.
         *
         * @param pixelsPerSecond the release speed that the keyboard continues with, positive toward shown. 0 moves the
         *                        keyboard to the nearer state
         */
        void release(double pixelsPerSecond);

        /**
         * The overlap of the keyboard when it is fully shown, also after a rotation. 0 if it is not known yet.
         */
        double getShownOverlap();

    }

    /**
     * Sets the source for the date and time patterns of the system (MobilePlatform.getDateTimePattern of
     * mobilefx-platform). The controls use them for the medium date of a DatePicker on iOS, and for the order of the
     * wheels of a {@link WheelDatePicker} and a {@link TimePicker}. The patterns of iOS differ from the CLDR data of
     * the JDK. For example, the medium date for English in Austria is "dd.MM.y" on iOS and "d MMM y" in the JDK.
     * <p>
     * This is read when a skin is created, so it has to be set before {@link MobileTheme#install} and the first scene.
     *
     * @param patterns gets the style of the date and of the time, where either one can be null for none. Returns a
     *                 pattern for DateTimeFormatter.ofPattern, or null to use the one of the JDK. Null to always use
     *                 the JDK, as on the desktop
     */
    public static void setSystemDateTimePatterns(BiFunction<FormatStyle, FormatStyle, String> patterns) {
        systemDateTimePatterns = patterns;
    }

    /**
     * Sets the callback for the haptic feedback of the controls (MobilePlatform.playHaptic of mobilefx-platform). Takes
     * effect at once.
     *
     * @param haptics plays the feedback, called on the FX thread. Null for none, as on the desktop
     */
    public static void setOnPlayHaptic(Consumer<Haptic> haptics) {
        onPlayHaptic = haptics;
    }

    /**
     * Sets the callback that locks the phone to the {@link Page#orientationLockProperty() orientations} of the current
     * page (MobilePlatform.setOrientationLock of mobilefx-platform). It gets the current lock at once.
     *
     * @param lock gets the lock on the FX thread. Null for none, as on the desktop
     */
    public static void setOnOrientationLockChanged(Consumer<OrientationLock> lock) {
        onOrientationLockChanged = lock;
        if (lock != null) {
            lock.accept(MobileTheme.orientationLock);
        }
    }

    /**
     * Sets the callback that keeps the screen on while the current page or the
     * {@link Shell#keepScreenOnProperty() shell} asks for it (MobilePlatform.setKeepScreenOn of mobilefx-platform). It
     * gets the current state at once.
     *
     * @param on gets true to keep the screen on and false to let it dim again, on the FX thread. Null for none, as on
     *           the desktop
     */
    public static void setOnKeepScreenOnChanged(Consumer<Boolean> on) {
        onKeepScreenOnChanged = on;
        if (on != null) {
            on.accept(MobileTheme.keepScreenOn);
        }
    }

    /**
     * Sets how to create the hole that makes a native view visible, and the outer hole for it. Both need internals of
     * the JavaFX renderer (NativeViewHole and NativeViewOuterHole of mobilefx-host). The hole is created together with
     * the native view, and the outer hole is created when the view is added to a scene.
     *
     * @param hole      creates a rectangle that erases what the scene has drawn below it. Null for a transparent
     *                  rectangle, as on the desktop
     * @param outerHole creates a rectangle for a hole and the root that shows it. The root contains this rectangle. If
     *                  a parent of the hole is rendered into a texture, the outer hole erases the shape of the
     *                  hole from the frame. Null for none, as on the desktop
     */
    public static void setNativeViewHoleFactories(Supplier<Rectangle> hole, BiFunction<Rectangle, MobileRoot, Rectangle> outerHole) {
        systemHole = hole;
        systemOuterHole = outerHole;
    }

    /**
     * Whether a touch that starts on the platform view of a native view should swipe back or open the drawer of a shell
     * around it. JavaFX does not get the touches of the platform view, so the host has to ask.
     *
     * @param sceneX [scene px] where the finger went down
     * @param sceneY [scene px] where the finger went down
     */
    public static boolean canStartSwipe(NativeView view, double sceneX, double sceneY) {
        for (Node node = view; node != null; node = node.getParent()) {
            if (node instanceof Shell shell && shell.startsSwipeOver(view, sceneX, sceneY)) {
                return true;
            }
        }
        return false;
    }

    private SystemServices() {
    }

    static ObservableBooleanValue systemDark;
    static Consumer<Appearance> onAppearanceChanged;
    static Consumer<Boolean> onStatusBarHiddenChanged;
    static ObservableBooleanValue systemReducedMotion;
    static ObservableBooleanValue systemCrossFade;
    static ObservableBooleanValue systemShowPasswords;
    static final ReadOnlyObjectWrapper<Insets> systemSafeArea = new ReadOnlyObjectWrapper<>();
    static ObservableValue<Insets> reportedSafeArea;
    static ObservableDoubleValue systemFontScale;
    static Supplier<TouchSamples> systemTouchSamples;
    static LongSupplier systemFrameNanos;
    static Consumer<Node> onShowKeyboard;
    static Consumer<Node> onHideKeyboard;
    static ObservableValue<Node> systemKeyboardOwner;
    static BooleanSupplier systemKeyboardHandover;
    static KeyboardScroll systemKeyboardScroll;
    static BiFunction<FormatStyle, FormatStyle, String> systemDateTimePatterns;
    static Consumer<Haptic> onPlayHaptic;
    static Consumer<OrientationLock> onOrientationLockChanged;
    static Consumer<Boolean> onKeepScreenOnChanged;
    static Supplier<Rectangle> systemHole;
    static BiFunction<Rectangle, MobileRoot, Rectangle> systemOuterHole;
    private static final InvalidationListener systemListener = obs -> MobileTheme.restyleWindows();
    private static final ChangeListener<Number> fontScaleListener = (obs, old, value) -> {
        if (MobileTheme.installed) {
            Application.setUserAgentStylesheet(MobileTheme.getCurrentStylesheet());
        }
    };

}

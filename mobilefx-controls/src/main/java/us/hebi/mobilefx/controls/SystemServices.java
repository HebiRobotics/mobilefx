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
 * System features missing from JavaFX, passed on to the controls by mobilefx-host. Not for apps
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
public final class SystemServices {

    /**
     * The stylesheet {@link MobileTheme#install} sets, for the platform and the system's text size
     */
    public static String getStylesheet() {
        return MobileTheme.getCurrentStylesheet();
    }

    /**
     * The system's dark mode for {@link Appearance#SYSTEM} where JavaFX's platform preferences do not
     * have it. The iOS and Android ports of glass report none, so an app on the phones passes the
     * platform's dark property here (MobileFx.systemDarkProperty() of mobilefx-host). Takes effect at once.
     *
     * @param dark null for JavaFX's own preferences, as on the desktop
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
     * The appearance for what the system draws over and next to the scene (MobilePlatform.setAppearance of
     * mobilefx-platform). On Android these are the icons of the status and navigation bar, which otherwise stay
     * white on a light app under a dark system. On iOS this is the style of the window, which the status bar, the
     * keyboard, and the system's sheets follow. Takes effect at once and follows every change of the appearance.
     *
     * @param appearance gets the appearance on the FX thread, SYSTEM for the system to follow itself. Null for
     *                   none, as on the desktop
     */
    public static void setOnAppearanceChanged(Consumer<Appearance> appearance) {
        onAppearanceChanged = appearance;
        MobileTheme.sendSystemAppearance();
    }

    /**
     * Hides iOS's status bar, as UIViewController's prefersStatusBarHidden does, for example over the PhotoViewer's
     * black as in Photos. Takes effect at once and gets the current state when set.
     *
     * @param hidden gets true to hide it and false to show it again, on the FX thread. Null for none, as on the
     *               desktop
     *               and on Android, whose status bar the overlays do not hide
     */
    public static void setOnStatusBarHiddenChanged(Consumer<Boolean> hidden) {
        onStatusBarHiddenChanged = hidden;
        if (hidden != null) {
            hidden.accept(MobileTheme.statusBarHidden);
        }
    }

    /**
     * The system's reduced motion for {@link Animations#SYSTEM} where JavaFX's platform preferences
     * do not have it. The iOS and Android ports of glass do not report it either
     * (MobileFx.reducedMotionProperty() of mobilefx-host). Takes effect at once.
     *
     * @param reduced null for JavaFX's own preferences, as on the desktop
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
     * iOS's Prefer Cross-Fade Transitions, which turns the system's reduced motion into
     * {@link Animations#CROSS_FADE} for {@link Animations#SYSTEM} (MobileFx.crossFadeProperty() of mobilefx-host).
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
     * Whether a password field briefly shows the last typed character. This is Android's Show passwords and always
     * true on iOS (MobileFx.showPasswordsProperty() of mobilefx-host). JavaFX has no such preference.
     *
     * @param showPasswords null for off, as without mobilefx-host
     */
    public static void setSystemShowPasswords(ObservableBooleanValue showPasswords) {
        systemShowPasswords = showPasswords;
    }

    /**
     * The edges of the scene covered by the system bars and a cutout. Used by a {@link Shell} without its own safe
     * area and by the menus on a {@link MobileRoot}, such as a ChoiceBox's. Android's screen bounds include the
     * bars (MobileFx.safeAreaProperty() of mobilefx-host). Takes effect at once.
     *
     * @param safeArea [scene px] null for none, as on the desktop
     */
    public static void setSystemSafeArea(ObservableValue<Insets> safeArea) {
        reportedSafeArea = safeArea;
        MobileTheme.bindSystemSafeArea(safeArea);
    }

    /**
     * The system's text size. The controls' text follows it by its {@link TextRole}, also on an app's own
     * nodes. 1.0 is the platform's default size. Takes effect at once on every window after
     * {@link MobileTheme#install()}.
     *
     * @param scale of the platform's default size, such as Android's fontScale. Null for 1.0, as on the desktop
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
     * The system's samples of the touch behind the mouse event being handled, for the release speed of a
     * {@link WheelPicker}, for example. JavaFX's events carry no time, and their handlers run in bunches while
     * the FX thread is busy. The samples come from the host, passed on by MobileApplication of mobilefx-host.
     * Takes effect at once.
     *
     * @param touch asked on the FX thread in a handler of the release, null for the handlers' times, as on
     *              the desktop
     */
    public static void setSystemTouchSamples(Supplier<TouchSamples> touch) {
        systemTouchSamples = touch;
    }

    /**
     * The system's time of the frame being rendered, on the clock of the touch samples ({@link #setSystemTouchSamples}).
     * A drag uses it to resample the finger's position for each frame. Takes effect at once.
     *
     * @param frameNanos asked on the FX thread during a pulse, 0 where unknown, null for the pulses' times, as on
     *                   the desktop
     */
    public static void setSystemFrameNanos(LongSupplier frameNanos) {
        systemFrameNanos = frameNanos;
    }

    /**
     * Focuses a node and brings up its software keyboard. Used by {@link InputTraits#showKeyboard} and by
     * controls that bring up the keyboard with a field, such as a date picker dialog in input mode. The host
     * provides it, passed on by MobileApplication of mobilefx-host. Takes effect at once.
     *
     * @param show gives the node the focus and asks for its keyboard, null for its requestFocus, as on the desktop
     */
    public static void setOnShowKeyboard(Consumer<Node> show) {
        onShowKeyboard = show;
    }

    /**
     * Hides the software keyboard of a node that keeps the focus. A tap on the node brings it back. Material's date
     * picker dialog does this for the field it opened from. The host provides it, passed on by MobileApplication of
     * mobilefx-host. Takes effect at once.
     *
     * @param hide null for none, as on the desktop
     */
    public static void setOnHideKeyboard(Consumer<Node> hide) {
        onHideKeyboard = hide;
    }

    /**
     * The node that the software keyboard is up for, null while it is down. A focused text control shows and blinks
     * its caret only while the keyboard is up for it. iOS's sheets, side sheets, and dialogs give the keyboard back
     * to that node when they close. The host provides it, passed on by MobileApplication of mobilefx-host. Read
     * when a text control's skin is created, so set it before {@link MobileTheme#install} and the first scene.
     *
     * @param owner null for the focus owner, as on the desktop, where a focused text control always takes keys
     */
    public static void setSystemKeyboardOwner(ObservableValue<Node> owner) {
        systemKeyboardOwner = owner;
    }

    /**
     * Hands the software keyboard to a drag that starts to scroll a container with
     * {@link KeyboardDismissMode#INTERACTIVE}. The drag then moves the keyboard as in UIScrollView's interactive
     * mode, reported to {@link MobileRoot#setKeyboardOverlap} in each frame. The host provides it on iOS, passed on by
     * MobileApplication of mobilefx-host. Takes effect at once.
     *
     * @param follow whether it handed the keyboard over, null for none. Where it did not, INTERACTIVE hides the
     *               keyboard as ON_DRAG does
     */
    public static void setSystemKeyboardHandover(BooleanSupplier follow) {
        systemKeyboardHandover = follow;
    }

    /**
     * Moves the software keyboard with a drag in a container with {@link KeyboardDismissMode#INTERACTIVE}, as
     * Compose's imeNestedScroll does. A drag down closes the keyboard before the content scrolls. A drag up past
     * the content's end opens it. The host provides it on Android 11 and later, passed on by MobileApplication of
     * mobilefx-host. Takes effect at once.
     *
     * @param scroll null for none, INTERACTIVE then hides the keyboard as ON_DRAG does
     */
    public static void setSystemKeyboardScroll(KeyboardScroll scroll) {
        systemKeyboardScroll = scroll;
    }

    /**
     * The keyboard as Compose's WindowInsetsNestedScrollConnection moves it, in scene px, positive up
     */
    public interface KeyboardScroll {

        /**
         * @param pixels how far the finger moved it, positive toward shown
         */
        void moveBy(double pixels);

        /**
         * The touch ended, and the keyboard animates to shown or hidden
         *
         * @param pixelsPerSecond the release speed the keyboard continues with, positive toward shown, 0 to go to
         *                        the nearer state
         */
        void release(double pixelsPerSecond);

        /**
         * The keyboard's overlap once shown, as the host has it also after a rotation, 0 before it knows
         */
        double getShownOverlap();

    }

    /**
     * The system's date and time patterns, used by the controls as UIKit's use them. They set the medium date of
     * an iOS DatePicker and the order of the wheels of a {@link WheelDatePicker} and a {@link TimePicker}.
     * iOS's own table of the styles differs from the JDK's CLDR. For example, English in Austria has "dd.MM.y" as
     * the medium date where the JDK has "d MMM y" (MobilePlatform.getDateTimePattern of mobilefx-platform). Read
     * when a skin is created, so set it before {@link MobileTheme#install} and the first scene.
     *
     * @param patterns gets the style of the date and of the time, either null for none, and gives a pattern of
     *                 DateTimeFormatter.ofPattern or null for the JDK's. Null for the JDK's, as on the desktop
     */
    public static void setSystemDateTimePatterns(BiFunction<FormatStyle, FormatStyle, String> patterns) {
        systemDateTimePatterns = patterns;
    }

    /**
     * The haptic feedback of the controls (MobilePlatform.playHaptic of mobilefx-platform). Takes effect at once.
     *
     * @param haptics plays the feedback, asked on the FX thread. Null for none, as on the desktop
     */
    public static void setOnPlayHaptic(Consumer<Haptic> haptics) {
        onPlayHaptic = haptics;
    }

    /**
     * Locks the phone to the {@link Page#orientationLockProperty() orientations} of the page that shows
     * (MobilePlatform.setOrientationLock of mobilefx-platform). Takes effect at once and gets the current lock when
     * set.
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
     * Keeps the screen on while the page that shows or its {@link Shell#keepScreenOnProperty() shell} asks for it
     * (MobilePlatform.setKeepScreenOn of mobilefx-platform). Takes effect at once and gets the current state when
     * set.
     *
     * @param on gets true to keep it on and false to let it dim again, on the FX thread. Null for none, as on the
     *           desktop
     */
    public static void setOnKeepScreenOnChanged(Consumer<Boolean> on) {
        onKeepScreenOnChanged = on;
        if (on != null) {
            on.accept(MobileTheme.keepScreenOn);
        }
    }

    /**
     * The hole that shows the platform's view through a native view, and its outer hole. Both need JavaFX's renderer
     * internals (NativeViewHole and NativeViewOuterHole of mobilefx-host). Read when a native view joins a scene.
     *
     * @param hole makes a rectangle that erases what the scene drew below it. Null for a transparent rectangle, as
     *             on the desktop
     * @param outerHole  makes a rectangle for a hole and the root it shows under. The root holds it, and it erases the
     *             hole's shape from the frame where an ancestor renders the hole into a texture. Null for none, as
     *             on the desktop
     */
    public static void setNativeViewHoleFactories(Supplier<Rectangle> hole, BiFunction<Rectangle, MobileRoot, Rectangle> outerHole) {
        systemHole = hole;
        systemOuterHole = outerHole;
    }

    /**
     * Whether a shell around a native view swipes back or opens its drawer for a touch that starts on the
     * platform's view. JavaFX does not get that view's touches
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

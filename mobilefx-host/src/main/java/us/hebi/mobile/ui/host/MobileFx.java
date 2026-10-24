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
import javafx.util.Duration;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;

import java.util.function.BooleanSupplier;

/**
 * MobilePlatform's state as read-only properties that change on the FX thread, and the state of
 * the window JavaFX renders into with what an app asks of it. Use it from the FX thread, the
 * first use starts the reports of the host. A desktop has no safe area and no software keyboard,
 * its app is always active, and the frame counter is a plain property there.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class MobileFx {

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
     * MobilePlatform.setBackHandler with the handler on the FX thread
     *
     * @param handler called on the FX thread for Android's system back, true if the app went back
     *                itself. Without one or on false the app goes to the background, as the system
     *                does for a launcher's root activity since Android 12. iOS has no system back
     */
    public static void setBackHandler(BooleanSupplier handler) {
        MobilePlatform.setBackHandler(handler == null ? null : () -> {
            try {
                Platform.runLater(() -> {
                    if (!handler.getAsBoolean()) {
                        MobilePlatform.moveToBack();
                    }
                });
                return true;
            } catch (IllegalStateException toolkitNotStarted) {
                return false;
            }
        });
    }

    /**
     * Shows the presented frames and JavaFX's pulses per second over the app, which the host counts and draws
     * outside JavaFX. A debug aid, off unless -Dmobile.ui.frameCounter=true was set before the first use
     */
    public static BooleanProperty frameCounterProperty() {
        return frameCounter;
    }

    private static void readDisplay() {
        dark.set(MobilePlatform.isDark());
        reducedMotion.set(MobilePlatform.isReducedMotion());
        crossFade.set(MobilePlatform.isCrossFade());
        landscape.set(MobilePlatform.isLandscape());
    }

    private MobileFx() {
    }

    private static final ReadOnlyObjectWrapper<AppState> appState = new ReadOnlyObjectWrapper<>(MobilePlatform.getAppState());
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper(MobilePlatform.isDark());
    private static final ReadOnlyBooleanWrapper reducedMotion = new ReadOnlyBooleanWrapper(MobilePlatform.isReducedMotion());
    private static final ReadOnlyBooleanWrapper crossFade = new ReadOnlyBooleanWrapper(MobilePlatform.isCrossFade());
    private static final ReadOnlyBooleanWrapper landscape = new ReadOnlyBooleanWrapper(MobilePlatform.isLandscape());
    // HostBridge's reports
    static final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(Insets.EMPTY);
    static final ReadOnlyObjectWrapper<Keyboard> keyboard = new ReadOnlyObjectWrapper<>(Keyboard.HIDDEN);
    private static final BooleanProperty frameCounter = new SimpleBooleanProperty(Boolean.getBoolean("mobile.ui.frameCounter"));

    static {
        MobilePlatform.addAppStateListener(appState::set, Platform::runLater);
        MobilePlatform.addDisplayListener(MobileFx::readDisplay, Platform::runLater);
        HostBridge.observe();
        frameCounter.addListener((property, old, on) -> FrameCounter.show(on));
        FrameCounter.show(frameCounter.get());
    }

}

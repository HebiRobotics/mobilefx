package us.hebi.mobilefx.host;

import com.sun.javafx.tk.quantum.QuantumToolkit;
import javafx.animation.Interpolator;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobile.settings.MobileSettings;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Tip;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BinaryOperator;
import java.util.function.BooleanSupplier;

/**
 * Provides the state of the phone and of the window as read-only properties that change on the FX thread, such as the
 * dark mode, the safe area, and the software keyboard. It also has a few settings, such as the back handler.
 * <p>
 * This class is meant to be used on the FX thread once the toolkit runs. A first use from any other thread throws an
 * IllegalStateException. Apps without JavaFX can use {@link MobilePlatform} instead.
 * <p>
 * On the desktop there are a few differences:
 * <ul>
 * <li>The app is always active</li>
 * <li>There is no safe area, and no software keyboard other than the preview of -Dmobilefx.keyboard</li>
 * <li>{@link #landscapeProperty()} follows the size of the first Stage that shows, which may also be a splash screen.
 * Once this Stage has closed, it follows the next one</li>
 * <li>{@link #frameCounterVisibleProperty()} has no effect</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class MobileFx {

    /**
     * Whether the app is active, visible without taking input, or in the background. Always ACTIVE on the desktop.
     */
    public static ReadOnlyObjectProperty<AppState> appStateProperty() {
        start();
        return appState.getReadOnlyProperty();
    }

    /**
     * The time of the JavaFX animations, on the same clock as the timestamp of AnimationTimer.handle. Only the
     * difference between two calls has a meaning.
     * <p>
     * On Android and iOS the time stops while the app is in the background, so a game continues where it stopped. Use
     * Instant.now for anything that has to include the time in the background, such as a stopwatch.
     * <p>
     * On the desktop it is System.nanoTime. An FxTest steps the time, but only while an animation or an AnimationTimer
     * runs.
     *
     * @return [ns]
     */
    public static long animationNanos() {
        return AnimationClock.animationNanos();
    }

    /**
     * Creates a node for a native view that has no dedicated node class (the camera has CameraView). The view follows
     * the light or dark appearance of the app while it is shown. Closing the node closes the handle.
     */
    public static NativeView createNativeView(NativeViewHandle view) {
        return new NativeView(createPeer(view));
    }

    /** Creates the handle that a NativeView subclass passes to super. The view follows the light or dark appearance. */
    public static NativeView.Peer createPeer(NativeViewHandle view) {
        start();
        InvalidationListener appearance = ignored -> pushAppearance(view);
        pushAppearance(view);
        return new NativeView.Peer() {
            @Override
            public void setFrame(double x, double y, double width, double height) {
                runBetweenRenders(() -> view.setFrame(x, y, width, height));
            }

            @Override
            public void setShown(boolean shown) {
                runBetweenRenders(() -> view.setShown(shown));
                MobileTheme.darkProperty().removeListener(appearance);
                if (shown) {
                    MobileTheme.darkProperty().addListener(appearance);
                    pushAppearance(view);
                }
            }

            @Override
            public void setInteractive(boolean interactive) {
                runBetweenRenders(() -> view.setInteractive(interactive));
            }

            @Override
            public int getId() {
                return view.getId();
            }

            @Override
            public void close() {
                MobileTheme.darkProperty().removeListener(appearance);
                runBetweenRenders(view::close);
            }
        };
    }

    // the appearance of the app, which a shown view follows
    private static void pushAppearance(NativeViewHandle view) {
        var appearance = MobileTheme.isDark() ? MobilePlatform.Appearance.DARK : MobilePlatform.Appearance.LIGHT;
        runBetweenRenders(() -> view.setAppearance(appearance));
    }

    // on iOS between two renders, so the next present applies the change together with the frame that shows it
    private static void runBetweenRenders(Runnable change) {
        if (MobilePlatform.isIos()) {
            QuantumToolkit.runWithRenderLock(() -> {
                change.run();
                return null;
            });
        } else {
            change.run();
        }
    }

    /**
     * Whether the system is set to its dark appearance
     */
    public static ReadOnlyBooleanProperty systemDarkProperty() {
        start();
        return dark.getReadOnlyProperty();
    }

    /**
     * Whether the system asks apps to leave out animations
     */
    public static ReadOnlyBooleanProperty reducedMotionProperty() {
        start();
        return reducedMotion.getReadOnlyProperty();
    }

    /**
     * Whether iOS's Prefer Cross-Fade Transitions is on, a part of Reduce Motion. Always false on Android.
     */
    public static ReadOnlyBooleanProperty crossFadeProperty() {
        start();
        return crossFade.getReadOnlyProperty();
    }

    /**
     * Whether a password field shows the last typed character for a moment. On Android this is the Show passwords
     * setting, and on iOS it is always true. On the desktop it is false unless the app calls setShowPasswords.
     */
    public static ReadOnlyBooleanProperty showPasswordsProperty() {
        start();
        return showPasswords.getReadOnlyProperty();
    }

    /**
     * Lets a password field show the last typed character on the desktop and in kiosk mode. A no-op on Android and
     * iOS, where the system decides.
     */
    public static void setShowPasswords(boolean show) {
        start();
        if (!isPhone()) {
            showPasswords.set(show);
        }
    }

    /**
     * The text size setting of the system relative to the default size. The theme follows this value:
     * <ul>
     * <li>Android: the font scale</li>
     * <li>iOS: the size of the Body text style divided by 17. This is not a factor for other sizes, because the theme
     * sizes each text role by the tables of the platform</li>
     * <li>Desktop: 1.0</li>
     * </ul>
     */
    public static ReadOnlyDoubleProperty fontScaleProperty() {
        start();
        return fontScale.getReadOnlyProperty();
    }

    /**
     * Whether the interface of the app is turned sideways. On the desktop, whether the scene is wider than high.
     */
    public static ReadOnlyBooleanProperty landscapeProperty() {
        start();
        return landscape.getReadOnlyProperty();
    }

    /**
     * [scene px] the insets that are covered by the system bars, a display cutout, and the home indicator.
     * <p>
     * Layouts should use {@link MobileTheme#systemSafeAreaProperty()}, which also includes the preview on the desktop.
     * Tests can set that property with {@link us.hebi.mobilefx.testing.FakeHost#setSafeArea}.
     */
    public static ReadOnlyObjectProperty<Insets> safeAreaProperty() {
        start();
        return safeArea.getReadOnlyProperty();
    }

    /**
     * How far the software keyboard covers the scene, and how the system animates it
     *
     * @param overlap  [scene px] measured from the bottom edge of the scene, including the home indicator or the
     *                 navigation bar. This is not the height of the keyboard. 0 while the keyboard is hidden and for
     *                 the floating keyboards of the iPad
     * @param duration the duration of the system animation, zero for a jump
     * @param curve    the timing curve of the system animation
     */
    public record KeyboardOverlap(double overlap, Duration duration, Interpolator curve) {

        public static final KeyboardOverlap HIDDEN = new KeyboardOverlap(0, Duration.ZERO, Interpolator.LINEAR);

    }

    /**
     * Changes when the keyboard starts to move, so the app can move along. While a finger moves the keyboard
     * ({@code KeyboardDismissMode.INTERACTIVE}), it changes on every frame with a zero duration.
     */
    public static ReadOnlyObjectProperty<KeyboardOverlap> keyboardOverlapProperty() {
        start();
        return keyboard.getReadOnlyProperty();
    }

    /**
     * Sets the handler for the back action on Android. This is the same as {@link MobilePlatform#setBackHandler}, but
     * the handler runs on the FX thread. iOS has no system back.
     *
     * @param handler returns true if the app went back. If it returns false or if the handler is null, the app goes to
     *                the background, as the system does for the root launcher activity of an app since Android 12
     */
    public static void setBackHandler(BooleanSupplier handler) {
        start();
        MobilePlatform.setBackHandler(handler == null ? null : () -> {
            try {
                Platform.runLater(() -> {
                    if (!handler.getAsBoolean()) {
                        MobilePlatform.moveToBackground();
                    }
                });
                return true;
            } catch (IllegalStateException toolkitNotStarted) {
                return false;
            }
        });
    }

    /**
     * Whether the presented frames and the JavaFX pulses per second are shown in a label over the app. This is a debug
     * aid that the host counts and draws outside JavaFX. The default is false, unless -Dmobilefx.frameCounter=true was
     * set before the first use.
     */
    public static BooleanProperty frameCounterVisibleProperty() {
        start();
        return frameCounterVisible;
    }

    /**
     * Restores the light, dark, or system appearance that the user chose last, and saves every later change in
     * MobileSettings. Call this once at startup. A second call does nothing.
     */
    public static void persistAppearance() {
        start();
        if (!appearancePersisted) {
            appearancePersisted = true;
            persistAppearance(MobileSettings::getString, MobileSettings::putString);
        }
    }

    static void persistAppearance(BinaryOperator<String> get, BiConsumer<String, String> put) {
        String saved = get.apply(APPEARANCE_KEY, null);
        for (Appearance appearance : Appearance.values()) {
            if (appearance.name().equals(saved)) {
                MobileTheme.setAppearance(appearance);
            }
        }
        MobileTheme.appearanceProperty().addListener((property, old, appearance) ->
                put.accept(APPEARANCE_KEY, appearance.name()));
    }

    /**
     * Restores the display count and the invalidation of each Tip, and saves every change in MobileSettings. Call this
     * once at startup before the first tip. A second call does nothing.
     */
    public static void persistTips() {
        start();
        if (!tipsPersisted) {
            tipsPersisted = true;
            Tip.setStore(MobileSettings::getString, MobileSettings::putString);
        }
    }

    static void checkFxThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("MobileFx is used from the FX thread once the toolkit runs, "
                    + "e.g. in Application.start, not from " + Thread.currentThread().getName());
        }
    }

    private static boolean isPhone() {
        return MobilePlatform.isAndroid() || MobilePlatform.isIos();
    }

    // also called by tests, because the desktop gets no display reports
    static void readDisplay() {
        dark.set(MobilePlatform.isSystemDark());
        reducedMotion.set(MobilePlatform.isReducedMotion());
        crossFade.set(MobilePlatform.isCrossFade());
        if (isPhone()) {
            showPasswords.set(MobilePlatform.isShowPasswords());
        }
        fontScale.set(MobilePlatform.getFontScale());
        landscape.set(MobilePlatform.isLandscape());
    }

    // Window.getWindows() adds a window each time it shows. JavaFX does not tell which stage is the primary, so the
    // first one that shows is used, as in AndroidStageBounds. Once it has closed, the next one is used
    private static void useFirstStage(List<? extends Window> windows) {
        if (window != null && window.isShowing()) {
            return;
        }
        for (Window shown : windows) {
            if (shown instanceof Stage stage) {
                setStage(stage);
                return;
            }
        }
        setStage(null);
    }

    // also called by tests with their window, because earlier tests may leave windows open
    static void setStage(Stage stage) {
        if (window != null) {
            window.widthProperty().removeListener(windowResized);
            window.heightProperty().removeListener(windowResized);
            window.sceneProperty().removeListener(sceneChanged);
        }
        window = stage;
        setScene(window == null ? null : window.getScene());
        if (window != null) {
            window.widthProperty().addListener(windowResized);
            window.heightProperty().addListener(windowResized);
            window.sceneProperty().addListener(sceneChanged);
            windowResized.invalidated(null);
        }
    }

    private static void setScene(Scene now) {
        if (scene != null) {
            scene.widthProperty().removeListener(windowResized);
            scene.heightProperty().removeListener(windowResized);
        }
        scene = now;
        if (scene != null) {
            scene.widthProperty().addListener(windowResized);
            scene.heightProperty().addListener(windowResized);
        }
    }

    private MobileFx() {
    }

    private static final ReadOnlyObjectWrapper<AppState> appState = new ReadOnlyObjectWrapper<>(MobilePlatform.getAppState());
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper(MobilePlatform.isSystemDark());
    private static final ReadOnlyBooleanWrapper reducedMotion = new ReadOnlyBooleanWrapper(MobilePlatform.isReducedMotion());
    private static final ReadOnlyBooleanWrapper crossFade = new ReadOnlyBooleanWrapper(MobilePlatform.isCrossFade());
    private static final ReadOnlyBooleanWrapper showPasswords = new ReadOnlyBooleanWrapper(MobilePlatform.isShowPasswords());
    private static final ReadOnlyDoubleWrapper fontScale = new ReadOnlyDoubleWrapper(MobilePlatform.getFontScale());
    private static final ReadOnlyBooleanWrapper landscape = new ReadOnlyBooleanWrapper(MobilePlatform.isLandscape());
    // reported by HostBridge
    static final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(Insets.EMPTY);
    static final ReadOnlyObjectWrapper<KeyboardOverlap> keyboard = new ReadOnlyObjectWrapper<>(KeyboardOverlap.HIDDEN);
    private static final BooleanProperty frameCounterVisible = new SimpleBooleanProperty(Boolean.getBoolean("mobilefx.frameCounter"));
    static final String APPEARANCE_KEY = "mobilefx.appearance";
    private static boolean appearancePersisted;
    private static boolean tipsPersisted;
    // set on the FX thread, read on any
    private static volatile boolean started;
    // the window of the app on the desktop, FX thread only. Its scene is compared, because the size of the Stage
    // includes the decorations
    private static Stage window;
    private static Scene scene;
    private static final InvalidationListener windowResized = observable -> landscape.set(scene != null
            ? scene.getWidth() > scene.getHeight()
            : window.getWidth() > window.getHeight());
    private static final ChangeListener<Scene> sceneChanged = (property, old, now) -> {
        setScene(now);
        windowResized.invalidated(property);
    };

    // Runs on the first use and throws outside the FX thread. After a failed static initializer the class could not be
    // used again, so this is a method
    private static void start() {
        if (started) {
            return;
        }
        checkFxThread();
        started = true;
        MobilePlatform.addAppStateListener(appState::set, Platform::runLater);
        MobilePlatform.addDisplayListener(MobileFx::readDisplay, Platform::runLater);
        if (MobilePlatform.isAndroid() || MobilePlatform.isIos()) {
            MobilePlatform.addAppStateListener(AnimationClock.INSTANCE::setAppState, Runnable::run);
        }
        // reads the state again, since it may have changed between the initialization of the fields and the listener
        appState.set(MobilePlatform.getAppState());
        readDisplay();
        if (!MobilePlatform.isAndroid() && !MobilePlatform.isIos()) {
            Window.getWindows().addListener((ListChangeListener<Window>) change -> useFirstStage(change.getList()));
            useFirstStage(Window.getWindows());
        }
        HostBridge.startReports();
        frameCounterVisible.addListener((property, old, on) -> FrameCounter.setVisible(on));
        FrameCounter.setVisible(frameCounterVisible.get());
    }

    // a first use by this package on the FX thread, such as a keyboard report, also starts it
    static {
        if (Platform.isFxApplicationThread()) {
            start();
        }
    }

}

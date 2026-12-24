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
     * Whether the app is in front and taking input, visible without input, or in the background. Always ACTIVE on the
     * desktop.
     */
    public static ReadOnlyObjectProperty<AppState> appStateProperty() {
        start();
        return appState.getReadOnlyProperty();
    }

    /**
     * The time of JavaFX's animations, on the same clock as the now of AnimationTimer.handle. On Android and iOS it stops
     * while the app is in the background, so a game continues where it stopped. On the desktop it is System.nanoTime. An
     * FxTest steps it, but only while an animation or an AnimationTimer runs. Only the difference between two calls has a
     * meaning. Use Instant.now for anything that has to count the time in the background, such as a stopwatch.
     *
     * @return [ns]
     */
    public static long animationNanos() {
        return AnimationClock.animationNanos();
    }

    /**
     * A NativeView of a platform's view that has no node of its own (the camera's is CameraView), light or dark as the
     * app while shown. Closing the node closes the handle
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

    // The app's appearance, which a shown view follows
    private static void pushAppearance(NativeViewHandle view) {
        var appearance = MobileTheme.isDark() ? MobilePlatform.Appearance.DARK : MobilePlatform.Appearance.LIGHT;
        runBetweenRenders(() -> view.setAppearance(appearance));
    }

    // On iOS between two renders, so the next present carries the change along with the frame that shows it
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
     * Whether a password field shows the last typed character for a moment: Android's Show passwords setting,
     * always true on iOS, and on the desktop false unless the app calls setShowPasswords.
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
     * The system's text size relative to its default, which the theme follows: Android's font scale, on iOS the size
     * of the Body text style divided by 17, and 1.0 on the desktop. On iOS it is not a factor for other sizes, since
     * the theme sizes each text role by the platform's own tables
     */
    public static ReadOnlyDoubleProperty fontScaleProperty() {
        start();
        return fontScale.getReadOnlyProperty();
    }

    /**
     * Whether the app's interface is turned sideways
     */
    public static ReadOnlyBooleanProperty landscapeProperty() {
        start();
        return landscape.getReadOnlyProperty();
    }

    /**
     * [scene px] how much of the scene the system bars, a display cutout, and the home indicator cover
     * from its edges. App layout reads {@link MobileTheme#systemSafeAreaProperty()}, and tests set that with
     * {@link us.hebi.mobilefx.testing.FakeHost#setSafeArea}
     */
    public static ReadOnlyObjectProperty<Insets> safeAreaProperty() {
        start();
        return safeArea.getReadOnlyProperty();
    }

    /**
     * The software keyboard and how the system moves it into place
     *
     * @param overlap  [scene px] the keyboard's overlap of the scene from its bottom edge, not its height: 0 while
     *                 hidden and for the iPad's floating keyboard. Includes the home indicator or navigation bar
     * @param duration the system's own animation, zero for a jump
     * @param curve    the system's timing curve
     */
    public record KeyboardOverlap(double overlap, Duration duration, Interpolator curve) {

        public static final KeyboardOverlap HIDDEN = new KeyboardOverlap(0, Duration.ZERO, Interpolator.LINEAR);

    }

    /**
     * Changes when the keyboard starts to move, so the app can move along. Also changes with a zero duration in each
     * frame while a finger moves the keyboard ({@code KeyboardDismissMode.INTERACTIVE})
     */
    public static ReadOnlyObjectProperty<KeyboardOverlap> keyboardOverlapProperty() {
        start();
        return keyboard.getReadOnlyProperty();
    }

    /**
     * MobilePlatform.setBackHandler with the handler on the FX thread
     *
     * @param handler called on the FX thread for Android's system back. Returns true if the app went back
     *                itself. Without a handler or on false the app goes to the background, as the system
     *                does for a launcher's root activity since Android 12. iOS has no system back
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
     * Shows the presented frames and JavaFX's pulses per second over the app, counted and drawn by the host
     * outside JavaFX. A debug aid, off unless -Dmobilefx.frameCounter=true was set before the first use
     */
    public static BooleanProperty frameCounterVisibleProperty() {
        start();
        return frameCounterVisible;
    }

    /**
     * Restores the light, dark, or system appearance the user chose last and saves every later change in
     * MobileSettings. Call it once at startup. A second call does nothing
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
     * Restores each Tip's display count and invalidation and saves every change in MobileSettings. Call it once at
     * startup before the first tip. A second call does nothing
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

    // Also for a test, since the desktop gets no display reports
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
    // first one that shows is taken for it, as in AndroidStageBounds, and the next one once it closed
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

    // Also for a test's own window, since earlier tests may leave theirs open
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
    // HostBridge's reports
    static final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(Insets.EMPTY);
    static final ReadOnlyObjectWrapper<KeyboardOverlap> keyboard = new ReadOnlyObjectWrapper<>(KeyboardOverlap.HIDDEN);
    private static final BooleanProperty frameCounterVisible = new SimpleBooleanProperty(Boolean.getBoolean("mobilefx.frameCounter"));
    static final String APPEARANCE_KEY = "mobilefx.appearance";
    private static boolean appearancePersisted;
    private static boolean tipsPersisted;
    // set on the FX thread, read on any
    private static volatile boolean started;
    // the desktop's app window, FX thread only
    private static Stage window;
    private static Scene scene;
    private static final InvalidationListener windowResized = observable -> landscape.set(scene != null
            ? scene.getWidth() > scene.getHeight()
            : window.getWidth() > window.getHeight());
    private static final ChangeListener<Scene> sceneChanged = (property, old, now) -> {
        setScene(now);
        windowResized.invalidated(property);
    };

    // On the first use, which throws off the FX thread and leaves the class usable for the next use. A failed static
    // initializer would not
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
        // a report between the fields' first read and the listener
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

    // the package's own first use on the FX thread, such as a keyboard report, also starts it
    static {
        if (Platform.isFxApplicationThread()) {
            start();
        }
    }

}

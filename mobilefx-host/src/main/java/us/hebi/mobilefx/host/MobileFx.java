/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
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
 * MobilePlatform's state as read-only properties that change on the FX thread, and the state of
 * the window JavaFX renders into with what an app asks of it. Use it from the FX thread once the
 * toolkit runs; earlier it throws. The first use starts the reports of the host. A desktop has no
 * safe area and no software keyboard, other than -Dmobilefx.enableKeyboard's preview, its app is
 * always active, landscape follows the app's window, and the frame counter is a plain property
 * there. The desktop follows the first Stage that shows, also a splash shown before the app's, and
 * compares its scene's size, as the Stage's own includes the decorations.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class MobileFx {

    /**
     * Whether the app is in front and taking input, visible without input or in the background. Always ACTIVE on the
     * desktop.
     */
    public static ReadOnlyObjectProperty<AppState> appStateProperty() {
        start();
        return appState.getReadOnlyProperty();
    }

    /**
     * A NativeView of a platform's view that has no node of its own (the camera's is CameraView of mobilefx-camera), light or dark as the app while shown; closing the node closes the handle
     */
    public static NativeView nativeView(NativeViewHandle view) {
        return new NativeView(handleOf(view));
    }

    /** The handle a NativeView subclass passes to super, light or dark as the app while shown */
    public static NativeView.Handle handleOf(NativeViewHandle view) {
        start();
        InvalidationListener appearance = ignored -> pushAppearance(view);
        pushAppearance(view);
        return new NativeView.Handle() {
            @Override
            public void setFrame(double x, double y, double width, double height) {
                betweenRenders(() -> view.setFrame(x, y, width, height));
            }

            @Override
            public void setShown(boolean shown) {
                betweenRenders(() -> view.setShown(shown));
                MobileTheme.darkProperty().removeListener(appearance);
                if (shown) {
                    MobileTheme.darkProperty().addListener(appearance);
                    pushAppearance(view);
                }
            }

            @Override
            public void setInteractive(boolean interactive) {
                betweenRenders(() -> view.setInteractive(interactive));
            }

            @Override
            public int getId() {
                return view.getId();
            }

            @Override
            public void close() {
                MobileTheme.darkProperty().removeListener(appearance);
                betweenRenders(view::close);
            }
        };
    }

    // The app's appearance, which a shown view follows
    private static void pushAppearance(NativeViewHandle view) {
        var appearance = MobileTheme.isDark() ? MobilePlatform.Appearance.DARK : MobilePlatform.Appearance.LIGHT;
        betweenRenders(() -> view.setAppearance(appearance));
    }

    // On iOS between two renders, so the next present takes the change along with the frame that shows it
    private static void betweenRenders(Runnable change) {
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
    public static ReadOnlyBooleanProperty darkProperty() {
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
     * always true on iOS, and on the desktop off unless the app calls setShowPasswords.
     */
    public static ReadOnlyBooleanProperty showPasswordsProperty() {
        start();
        return showPasswords.getReadOnlyProperty();
    }

    /**
     * Lets a password field show the last typed character on the desktop and in kiosk mode, a no-op on Android and
     * iOS, where the system decides.
     */
    public static void setShowPasswords(boolean show) {
        start();
        if (!isPhone()) {
            showPasswords.set(show);
        }
    }

    /**
     * The system's text size over its default, which the theme follows: Android's font scale, on iOS Body's size over
     * 17, 1.0 on the desktop. On iOS no factor for other sizes, the theme sizes each text role by the platform's own
     * tables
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
     * [scene px] what the system bars, a display cutout and the home indicator cover of the scene
     * from its edges
     */
    public static ReadOnlyObjectProperty<Insets> safeAreaProperty() {
        start();
        return safeArea.getReadOnlyProperty();
    }

    /**
     * The software keyboard and how the system moves it there
     *
     * @param overlap  [scene px] the keyboard's overlap of the scene from its bottom edge, not its height: 0 while
     *                 hidden and for the iPad's floating keyboard, with the home indicator or navigation bar
     * @param duration the system's own animation, zero for a jump
     * @param curve    the system's timing curve
     */
    public record Keyboard(double overlap, Duration duration, Interpolator curve) {

        public static final Keyboard HIDDEN = new Keyboard(0, Duration.ZERO, Interpolator.LINEAR);

    }

    /**
     * Changes when the keyboard starts to move, so the app can move along, and with a zero duration in each frame of a
     * finger that moves it ({@code KeyboardDismissMode.INTERACTIVE})
     */
    public static ReadOnlyObjectProperty<Keyboard> keyboardOverlapProperty() {
        start();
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
        start();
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
     * outside JavaFX. A debug aid, off unless -Dmobilefx.frameCounter=true was set before the first use
     */
    public static BooleanProperty frameCounterProperty() {
        start();
        return frameCounter;
    }

    /**
     * Restores the light, dark or system appearance the user chose last and saves every later change in
     * MobileSettings. Call it once at startup, a second call does nothing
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
     * startup before the first tip, a second call does nothing
     */
    public static void persistTips() {
        start();
        if (!tipsPersisted) {
            tipsPersisted = true;
            Tip.setStore(MobileSettings::getString, MobileSettings::putString);
        }
    }

    static void checkReady() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("MobileFx is used from the FX thread once the toolkit runs, "
                    + "e.g. in Application.start, not from " + Thread.currentThread().getName());
        }
    }

    private static boolean isPhone() {
        return MobilePlatform.isAndroid() || MobilePlatform.isIos();
    }

    // Also for a test, as the desktop gets no display reports
    static void readDisplay() {
        dark.set(MobilePlatform.isDark());
        reducedMotion.set(MobilePlatform.isReducedMotion());
        crossFade.set(MobilePlatform.isCrossFade());
        if (isPhone()) {
            showPasswords.set(MobilePlatform.isShowPasswords());
        }
        fontScale.set(MobilePlatform.getFontScale());
        landscape.set(MobilePlatform.isLandscape());
    }

    // A window is added whenever it shows. JavaFX does not tell which stage is the primary, the first one that
    // shows is taken for it, as in AndroidStageBounds, and the next one once it closed
    private static void followWindow(List<? extends Window> windows) {
        if (window != null && window.isShowing()) {
            return;
        }
        for (Window shown : windows) {
            if (shown instanceof Stage stage) {
                followStage(stage);
                return;
            }
        }
        followStage(null);
    }

    // Also for a test's own window, as earlier tests may leave theirs open
    static void followStage(Stage stage) {
        if (window != null) {
            window.widthProperty().removeListener(windowResized);
            window.heightProperty().removeListener(windowResized);
            window.sceneProperty().removeListener(sceneChanged);
        }
        window = stage;
        followScene(window == null ? null : window.getScene());
        if (window != null) {
            window.widthProperty().addListener(windowResized);
            window.heightProperty().addListener(windowResized);
            window.sceneProperty().addListener(sceneChanged);
            windowResized.invalidated(null);
        }
    }

    private static void followScene(Scene now) {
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
    private static final ReadOnlyBooleanWrapper dark = new ReadOnlyBooleanWrapper(MobilePlatform.isDark());
    private static final ReadOnlyBooleanWrapper reducedMotion = new ReadOnlyBooleanWrapper(MobilePlatform.isReducedMotion());
    private static final ReadOnlyBooleanWrapper crossFade = new ReadOnlyBooleanWrapper(MobilePlatform.isCrossFade());
    private static final ReadOnlyBooleanWrapper showPasswords = new ReadOnlyBooleanWrapper(MobilePlatform.isShowPasswords());
    private static final ReadOnlyDoubleWrapper fontScale = new ReadOnlyDoubleWrapper(MobilePlatform.getFontScale());
    private static final ReadOnlyBooleanWrapper landscape = new ReadOnlyBooleanWrapper(MobilePlatform.isLandscape());
    // HostBridge's reports
    static final ReadOnlyObjectWrapper<Insets> safeArea = new ReadOnlyObjectWrapper<>(Insets.EMPTY);
    static final ReadOnlyObjectWrapper<Keyboard> keyboard = new ReadOnlyObjectWrapper<>(Keyboard.HIDDEN);
    private static final BooleanProperty frameCounter = new SimpleBooleanProperty(Boolean.getBoolean("mobilefx.frameCounter"));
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
        followScene(now);
        windowResized.invalidated(property);
    };

    // On the first use, which throws off the FX thread and leaves the class usable for the next, as a failed static
    // initializer would not
    private static void start() {
        if (started) {
            return;
        }
        checkReady();
        started = true;
        MobilePlatform.addAppStateListener(appState::set, Platform::runLater);
        MobilePlatform.addDisplayListener(MobileFx::readDisplay, Platform::runLater);
        // a report between the fields' first read and the listener
        readDisplay();
        if (!MobilePlatform.isAndroid() && !MobilePlatform.isIos()) {
            Window.getWindows().addListener((ListChangeListener<Window>) change -> followWindow(change.getList()));
            followWindow(Window.getWindows());
        }
        HostBridge.observe();
        frameCounter.addListener((property, old, on) -> FrameCounter.show(on));
        FrameCounter.show(frameCounter.get());
    }

    // the package's own first use on the FX thread, such as a keyboard report, starts it too
    static {
        if (Platform.isFxApplicationThread()) {
            start();
        }
    }

}

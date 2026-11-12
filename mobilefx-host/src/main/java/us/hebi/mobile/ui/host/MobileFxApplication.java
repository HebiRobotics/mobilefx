package us.hebi.mobile.ui.host;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.TouchSamples;

/**
 * The JavaFX application of a {@link MobileApplication}, which MobileFxLauncher hands over before the launch.
 * Public with its constructor for Application.launch, not API.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class MobileFxApplication extends Application {

    @Override
    public void start(Stage stage) {
        boolean phone = MobileOs.current() != MobileOs.DESKTOP;
        if (phone) {
            setSystemSettings();
        }
        MobileTheme.install();

        var root = new MobileRoot();
        var size = app.desktopSize();
        stage.setScene(phone ? new Scene(root) : new Scene(root, size.getWidth(), size.getHeight()));
        forward(root);
        if (!phone) {
            stage.setTitle(app.desktopTitle());
            escapeGoesBack(stage, root);
        }
        app.start(root);
        stage.show();
    }

    @Override
    public void stop() {
        app.stop();
    }

    // a desktop's come from JavaFX, its color scheme too
    private static void setSystemSettings() {
        MobileTheme.setSystemDark(MobileFx.darkProperty());
        MobileTheme.setSystemAppearance(appearance -> MobilePlatform.setAppearance(MobilePlatform.Appearance.valueOf(appearance.name())));
        MobileTheme.setSystemReducedMotion(MobileFx.reducedMotionProperty());
        MobileTheme.setSystemCrossFade(MobileFx.crossFadeProperty());
        MobileTheme.setSystemSafeArea(MobileFx.safeAreaProperty());
        MobileTheme.setSystemTouch(() -> {
            var touch = HostBridge.getTouch();
            return new TouchSamples(touch.liftNanos(), touch.nanos(), touch.x(), touch.y());
        });
        if (MobilePlatform.isIos()) {
            MobileTheme.setSystemFrameNanos(HostBridge::getFrameNanos);
            MobileTheme.setSystemStatusBarHidden(HostBridge::setStatusBarHidden);
        }
        // TextInput watches the phones' scenes only
        if (MobilePlatform.isAndroid() || MobilePlatform.isIos()) {
            MobileTheme.setSystemShowKeyboard(HostBridge::showKeyboard);
            MobileTheme.setSystemHideKeyboard(HostBridge::hideKeyboard);
            MobileTheme.setSystemKeyboardOwner(HostBridge.keyboardOwnerProperty());
        }
        MobileTheme.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        MobileTheme.setSystemHaptics(kind -> MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name())));
    }

    private static void forward(MobileRoot root) {
        MobileFx.keyboardProperty().addListener((obs, old, keyboard) ->
                root.applyKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve()));
        MobileFx.setBackHandler(() -> app.back(root));
        MobileFx.appStateProperty().addListener((obs, old, state) -> changed(old, state));
    }

    // The desktop's system back, ahead of the Escape of the root and the shell, which go back without the app.
    // Not one whose press a focused control took, e.g. a field that canceled its edit.
    void escapeGoesBack(Stage stage, MobileRoot root) {
        stage.addEventFilter(KeyEvent.KEY_PRESSED, event -> escapePressed = false);
        stage.addEventHandler(KeyEvent.KEY_PRESSED, event -> escapePressed = event.getCode() == KeyCode.ESCAPE);
        stage.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                if (escapePressed) {
                    app.back(root);
                }
                escapePressed = false;
                event.consume();
            }
        });
    }

    private static void changed(AppState old, AppState state) {
        if (state == AppState.BACKGROUND) {
            app.background();
        } else if (old == AppState.BACKGROUND) {
            app.foreground();
            if (state == AppState.ACTIVE) {
                app.active();
            }
        } else if (state == AppState.INACTIVE) {
            app.inactive();
        } else {
            app.active();
        }
    }

    // see escapeGoesBack
    private boolean escapePressed;

    // MobileFxLauncher's, before Application.launch makes this
    static MobileApplication app;

}

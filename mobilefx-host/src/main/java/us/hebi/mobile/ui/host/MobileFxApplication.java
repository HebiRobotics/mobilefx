package us.hebi.mobile.ui.host;

import javafx.application.Application;
import javafx.scene.Scene;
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
        Scene scene;
        if (phone) {
            scene = new Scene(root);
        } else {
            var size = app.desktopSize();
            scene = new Scene(root, size.getWidth(), size.getHeight());
        }
        stage.setScene(scene);
        if (phone) {
            forward(root);
        }
        app.start(root);
        stage.show();
    }

    @Override
    public void stop() {
        app.stop();
    }

    // the only methods that load the platform libraries, which a desktop does not have
    private static void setSystemSettings() {
        MobileTheme.setSystemDark(MobileFxPlatform.darkProperty());
        MobileTheme.setSystemAppearance(MobileFxPlatform::setAppearance);
        MobileTheme.setSystemReducedMotion(MobileFxPlatform.reducedMotionProperty());
        MobileTheme.setSystemCrossFade(MobileFxPlatform.crossFadeProperty());
        MobileTheme.setSystemSafeArea(MobileFxPlatform.safeAreaProperty());
        MobileTheme.setSystemTouch(() -> {
            var touch = MobileFxPlatform.getTouch();
            return new TouchSamples(touch.liftNanos(), touch.nanos(), touch.x(), touch.y());
        });
        MobileTheme.setSystemKeyboard(MobileFxPlatform::setKeyboardType);
        MobileTheme.setSystemFocusWithoutKeyboard(MobileFxPlatform::focusWithoutKeyboard);
        MobileTheme.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        MobileTheme.setSystemHaptics(kind -> MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name())));
    }

    private static void forward(MobileRoot root) {
        MobileFxPlatform.keyboardProperty().addListener((obs, old, keyboard) ->
                root.setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve()));
        MobileFxPlatform.setBackHandler(() -> app.back(root));
        MobileFxPlatform.appStateProperty().addListener((obs, old, state) -> changed(old, state));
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

    // MobileFxLauncher's, before Application.launch makes this
    static MobileApplication app;

}

package us.hebi.mobile.ui.host;

import javafx.application.Application;
import javafx.geometry.Dimension2D;
import javafx.scene.Scene;
import javafx.stage.Stage;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.Keys;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.TouchSamples;

/**
 * An app with one {@link MobileRoot} as its scene's root and the theme wired to the phone's settings, keyboard and
 * back. On the desktop it installs the theme only and shows the root in a window of {@link #desktopSize()}.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public abstract class MobileApplication extends Application {

    @Override
    public final void start(Stage stage) {
        this.stage = stage;
        boolean phone = MobileOs.current() != MobileOs.DESKTOP;
        if (phone) {
            setSystemSettings();
        }
        MobileTheme.install();

        root = new MobileRoot();
        Scene scene;
        if (phone) {
            scene = new Scene(root);
        } else {
            var size = desktopSize();
            scene = new Scene(root, size.getWidth(), size.getHeight());
        }
        stage.setScene(scene);
        if (phone) {
            forwardKeyboardAndBack();
        }
        start(root);
        stage.show();
    }

    /**
     * Fills the root before the stage shows, e.g. with {@code root.setContent(content)}. The content keeps out of the
     * system's bars itself, e.g. {@code content.paddingProperty().bind(MobileFxPlatform.safeAreaProperty())}. Back closes
     * the root's last overlay, else goes back in its shell; an app with its own back sets its own {@link MobileFxPlatform#setBackHandler} here.
     */
    protected abstract void start(MobileRoot root);

    protected final Stage getStage() {
        return stage;
    }

    protected final MobileRoot getRoot() {
        return root;
    }

    /**
     * The window's size on the desktop, a phone's by default
     */
    protected Dimension2D desktopSize() {
        return new Dimension2D(420, 900);
    }

    // the only methods that load the platform libraries, which a desktop does not have
    private static void setSystemSettings() {
        MobileTheme.setSystemDark(MobileFxPlatform.darkProperty());
        MobileTheme.setSystemAppDark(MobileFxPlatform::setAppDark);
        MobileTheme.setSystemReducedMotion(MobileFxPlatform.reducedMotionProperty());
        MobileTheme.setSystemCrossFade(MobileFxPlatform.crossFadeProperty());
        MobileTheme.setSystemSafeArea(MobileFxPlatform.safeAreaProperty());
        MobileTheme.setSystemTouch(() -> {
            var touch = MobileFxPlatform.getTouch();
            return new TouchSamples(touch.liftNanos(), touch.nanos(), touch.x(), touch.y());
        });
        MobileTheme.setSystemKeyboard((node, keys) -> MobileFxPlatform.setKeyboardType(node, keyboardType(keys)));
        MobileTheme.setSystemFocusWithoutKeyboard(MobileFxPlatform::focusWithoutKeyboard);
        MobileTheme.setSystemDateTimePatterns(MobilePlatform::getDateTimePattern);
        MobileTheme.setSystemHaptics(kind -> MobilePlatform.haptic(MobilePlatform.Haptic.valueOf(kind.name())));
    }

    private void forwardKeyboardAndBack() {
        MobileFxPlatform.keyboardProperty().addListener((obs, old, keyboard) ->
                root.setKeyboard(keyboard.height(), keyboard.duration(), keyboard.curve()));
        MobileFxPlatform.setBackHandler(() -> root.back() || root.lookup(".shell") instanceof Shell shell && shell.back());
    }

    // The platform library's keyboard for what a control takes, null for its default. A date keeps the text
    // keyboard on Android: Samsung's date keypad has digits only, without the separator of the date (S20)
    private static KeyboardType keyboardType(Keys keys) {
        if (keys == null) {
            return null;
        }
        return switch (keys) {
            case NUMBER -> KeyboardType.NUMBER;
            case DECIMAL -> KeyboardType.DECIMAL;
            case SIGNED_DECIMAL -> KeyboardType.SIGNED_DECIMAL;
            case DATE -> MobileOs.family() == MobileOs.IOS ? KeyboardType.DATE : null;
            case ONE_TIME_CODE -> KeyboardType.ONE_TIME_CODE;
            case PHONE -> KeyboardType.PHONE;
            case CHARACTERS -> KeyboardType.CHARACTERS;
        };
    }

    private Stage stage;
    private MobileRoot root;

}

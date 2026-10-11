package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.stage.Window;

import java.util.Objects;

/**
 * The look of the platform for every window of the app. The platform's stylesheet (ios.css or
 * android.css) is the user-agent stylesheet of the whole application, so plain JavaFX controls,
 * dialogs and popups get it without app code. The appearance becomes each scene's colour scheme,
 * which the dark tokens of the stylesheets follow, and the root of each scene gets :ios or :android
 * for the app's own stylesheets. Everything switches live, on the FX thread.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public final class MobileTheme {

    public enum Appearance {
        /**
         * Follows the system, through JavaFX's platform preferences or the source given to {@link #setSystemDark}
         */
        SYSTEM,
        LIGHT,
        DARK
    }

    /**
     * Sets the stylesheet and starts following the windows, once
     */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Application.setUserAgentStylesheet(getStylesheet(platform.get()));
        platform.addListener((obs, old, value) -> {
            Application.setUserAgentStylesheet(getStylesheet(value));
            Window.getWindows().forEach(MobileTheme::follow);
        });
        appearance.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(MobileTheme::follow);
            }
        });
        Window.getWindows().forEach(MobileTheme::follow);
    }

    /**
     * The stylesheet of a platform, e.g. for Scene.setUserAgentStylesheet without {@link #install}
     */
    public static String getStylesheet(MobileOs platform) {
        String name = switch (platform) {
            case IOS -> "ios.css";
            case ANDROID -> "android.css";
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
        return Objects.requireNonNull(MobileTheme.class.getResource("theme/" + name), name).toExternalForm();
    }

    /**
     * IOS or ANDROID, initially {@link MobileOs#family()}
     */
    public static ReadOnlyObjectProperty<MobileOs> platformProperty() {
        return platform.getReadOnlyProperty();
    }

    public static MobileOs getPlatform() {
        return platform.get();
    }

    /**
     * Picks the stylesheet, also on the phones, e.g. for a preview of the other platform
     */
    public static void setPlatform(MobileOs value) {
        if (value != MobileOs.IOS && value != MobileOs.ANDROID) {
            throw new IllegalArgumentException("no theme for " + value);
        }
        platform.set(value);
    }

    public static ObjectProperty<Appearance> appearanceProperty() {
        return appearance;
    }

    /**
     * The system's dark mode for {@link Appearance#SYSTEM} where JavaFX's platform preferences do not
     * have it. The iOS and Android ports of glass report none, so an app on the phones passes the
     * platform's dark property here (MobileFxPlatform.darkProperty() of mobile-platform-jfx).
     *
     * @param dark null for JavaFX's own preferences, as on the desktop
     */
    public static void setSystemDark(ObservableBooleanValue dark) {
        if (systemDark != null) {
            systemDark.removeListener(systemDarkListener);
        }
        systemDark = dark;
        if (dark != null) {
            dark.addListener(systemDarkListener);
        }
        if (installed) {
            Window.getWindows().forEach(MobileTheme::follow);
        }
    }

    private static void follow(Window window) {
        if (!window.getProperties().containsKey(MobileTheme.class)) {
            window.getProperties().put(MobileTheme.class, Boolean.TRUE);
            window.sceneProperty().addListener((obs, old, scene) -> apply(scene));
        }
        apply(window.getScene());
    }

    private static void apply(Scene scene) {
        if (scene == null) {
            return;
        }
        if (!scene.getProperties().containsKey(MobileTheme.class)) {
            scene.getProperties().put(MobileTheme.class, Boolean.TRUE);
            scene.rootProperty().addListener(obs -> apply(scene));
        }
        scene.getPreferences().setColorScheme(colorScheme());
        var root = scene.getRoot();
        if (root != null) {
            root.pseudoClassStateChanged(IOS, platform.get() == MobileOs.IOS);
            root.pseudoClassStateChanged(ANDROID, platform.get() == MobileOs.ANDROID);
        }
    }

    // null leaves the scene to the platform preferences
    private static ColorScheme colorScheme() {
        return switch (appearance.get()) {
            case LIGHT -> ColorScheme.LIGHT;
            case DARK -> ColorScheme.DARK;
            case SYSTEM -> systemDark == null ? null : systemDark.get() ? ColorScheme.DARK : ColorScheme.LIGHT;
        };
    }

    private MobileTheme() {
    }

    private static boolean installed;
    private static final ReadOnlyObjectWrapper<MobileOs> platform = new ReadOnlyObjectWrapper<>(MobileOs.family());
    private static final ObjectProperty<Appearance> appearance = new SimpleObjectProperty<>(Appearance.SYSTEM) {
        @Override
        public void set(Appearance value) {
            super.set(Objects.requireNonNull(value));
        }
    };
    private static ObservableBooleanValue systemDark;
    private static final InvalidationListener systemDarkListener = obs -> Window.getWindows().forEach(MobileTheme::follow);

    private static final PseudoClass IOS = PseudoClass.getPseudoClass("ios");
    private static final PseudoClass ANDROID = PseudoClass.getPseudoClass("android");

}

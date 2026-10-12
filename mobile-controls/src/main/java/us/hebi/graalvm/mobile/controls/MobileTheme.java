package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.Objects;

/**
 * The look of the platform for every window of the app. The platform's stylesheet (ios.css or
 * android.css) is the user-agent stylesheet of the whole application, so plain JavaFX controls,
 * dialogs and popups get it without app code. The appearance becomes each scene's colour scheme,
 * which the dark tokens of the stylesheets follow, the animations its reduced motion preference,
 * which {@link Motion#isOn} and the stylesheets' transitions follow, and the root of each scene gets
 * :ios or :android for the app's own stylesheets. The stock menus and lists open with the platform's
 * motion, and on Android a long press shows a node's tooltip. Everything switches live, on the FX
 * thread.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(condition = Object.class, resources = {"theme/ios.css", "theme/android.css"})
public final class MobileTheme {

    public enum Appearance {
        /**
         * Follows the system, through JavaFX's platform preferences or the source given to {@link #setSystemDark}
         */
        SYSTEM,
        LIGHT,
        DARK
    }

    public enum Animations {
        /**
         * Follows the system's reduced motion, through JavaFX's platform preferences or the source
         * given to {@link #setSystemReducedMotion}
         */
        SYSTEM,
        ON,
        OFF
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
        animations.addListener(obs -> Window.getWindows().forEach(MobileTheme::follow));
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(MobileTheme::follow);
            }
        });
        Window.getWindows().forEach(MobileTheme::follow);
    }

    /**
     * The stylesheet of a platform, e.g. for Scene.setUserAgentStylesheet without {@link #install}. The
     * popup of a ComboBox or DatePicker then takes its first CSS pass with the application's stylesheet,
     * Modena, whose lookups fail and log warnings, as JavaFX copies the scene's only when it shows.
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
            systemDark.removeListener(systemListener);
        }
        systemDark = dark;
        if (dark != null) {
            dark.addListener(systemListener);
        }
        if (installed) {
            Window.getWindows().forEach(MobileTheme::follow);
        }
    }

    /**
     * E.g. an app's Animations setting, OFF is the same as the system's reduced motion
     */
    public static ObjectProperty<Animations> animationsProperty() {
        return animations;
    }

    /**
     * The system's reduced motion for {@link Animations#SYSTEM} where JavaFX's platform preferences
     * do not have it, which the iOS and Android ports of glass do not report either
     * (MobileFxPlatform.reducedMotionProperty() of mobile-platform-jfx)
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
        if (installed) {
            Window.getWindows().forEach(MobileTheme::follow);
        }
    }

    /**
     * The edges of the scene the system bars and a cutout cover, for the stock popups outside a {@link Shell},
     * e.g. a ChoiceBox's menu. Android's screen bounds include the bars
     * (MobileFxPlatform.safeAreaProperty() of mobile-platform-jfx).
     *
     * @param safeArea [scene px] null for none, as on the desktop
     */
    public static void setSystemSafeArea(ObservableValue<Insets> safeArea) {
        systemSafeArea = safeArea;
    }

    // the node's shell's, else the system's
    static Insets getSafeArea(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof Shell shell && shell.safeAreaProperty().get() != null
                    && !shell.safeAreaProperty().get().equals(Insets.EMPTY)) {
                return shell.safeAreaProperty().get();
            }
        }
        return systemSafeArea == null || systemSafeArea.getValue() == null ? Insets.EMPTY : systemSafeArea.getValue();
    }

    private static void follow(Window window) {
        if (!window.getProperties().containsKey(MobileTheme.class)) {
            window.getProperties().put(MobileTheme.class, Boolean.TRUE);
            window.sceneProperty().addListener((obs, old, scene) -> apply(scene));
            if (window instanceof PopupWindow popup) {
                PopupMotion.follow(popup);
            }
            if (window instanceof ContextMenu menu) {
                MenuDrag.follow(menu);
            }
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
            TooltipPress.follow(scene);
        }
        scene.getPreferences().setColorScheme(colorScheme());
        scene.getPreferences().setReducedMotion(reducedMotion());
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

    // null leaves the scene to the platform preferences
    private static Boolean reducedMotion() {
        return switch (animations.get()) {
            case ON -> false;
            case OFF -> true;
            case SYSTEM -> systemReducedMotion == null ? null : systemReducedMotion.get();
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
    private static final ObjectProperty<Animations> animations = new SimpleObjectProperty<>(Animations.SYSTEM) {
        @Override
        public void set(Animations value) {
            super.set(Objects.requireNonNull(value));
        }
    };
    private static ObservableBooleanValue systemDark;
    private static ObservableBooleanValue systemReducedMotion;
    private static ObservableValue<Insets> systemSafeArea;
    private static final InvalidationListener systemListener = obs -> Window.getWindows().forEach(MobileTheme::follow);

    private static final PseudoClass IOS = PseudoClass.getPseudoClass("ios");
    private static final PseudoClass ANDROID = PseudoClass.getPseudoClass("android");

}

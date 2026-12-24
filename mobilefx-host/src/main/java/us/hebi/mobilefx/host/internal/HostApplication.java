package us.hebi.mobilefx.host.internal;

import javafx.application.Application;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.host.MobileApplication;
import us.hebi.mobilefx.host.MobileFx;
import us.hebi.mobilefx.host.internal.gtk.GtkTouch;

/**
 * The JavaFX application that runs a {@link MobileApplication}, which MobileFxLauncher sets before the launch.
 * The class and the constructor are only public for Application.launch and are not API.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
public final class HostApplication extends Application {

    @Override
    public void start(Stage stage) {
        boolean phone = MobileOs.current() != MobileOs.DESKTOP;
        if (phone) {
            systemSettings.run();
        }
        MobileTheme.install();

        var root = new MobileRoot();
        var size = app.getDesktopSize();
        if (!phone) {
            stage.setScene(new Scene(root, size.getWidth(), size.getHeight()));
        } else if (MobileOs.current().isAndroid()) {
            coverScreen(stage, root, Screen.getPrimary().getBounds());
        } else {
            stage.setScene(createScreenScene(root, Screen.getPrimary().getBounds()));
        }
        if (phone) {
            // platform views below the surface show through where NativeView clears the root
            stage.initStyle(StageStyle.TRANSPARENT);
            stage.getScene().setFill(Color.TRANSPARENT);
        }
        addHostListeners(root);
        if (!phone) {
            stage.setTitle(app.getDesktopTitle());
            GtkTouch.install();
            if (isKiosk()) {
                enterKiosk(stage);
            }
            goBackOnEscape(stage, root);
            var safeArea = parseSafeArea(System.getProperty("mobilefx.safeArea"));
            if (safeArea != null) {
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(safeArea));
            }
        }
        app.start(root);
        stage.show();
    }

    @Override
    public void stop() {
        app.stop();
    }

    static void addHostListeners(MobileRoot root) {
        MobileFx.keyboardOverlapProperty().addListener((obs, old, keyboard) ->
                root.setKeyboardOverlap(keyboard.overlap(), keyboard.duration(), keyboard.curve()));
        MobileFx.setBackHandler(() -> app.back(root));
        wasActive = MobileFx.appStateProperty().get() == AppState.ACTIVE;
        MobileFx.appStateProperty().addListener((obs, old, state) -> notifyApp(old, state));
    }

    // Monocle makes the focused window full screen only when the surface is redrawn
    // (MonocleWindowManager.repaintFromNative). On a first launch all redraws can come before the stage shows. The stage
    // then stays at the preferred size of the scene
    static void coverScreen(Stage stage, MobileRoot root, Rectangle2D screen) {
        stage.setScene(createScreenScene(root, screen));
        stage.setX(screen.getMinX());
        stage.setY(screen.getMinY());
    }

    // A scene that is created without a size is laid out once at the preferred size, even if the stage has a size. With
    // a preferred width or height of 0, every snapshot does this again (Scene.doCSSLayoutSyncForSnapshot)
    static Scene createScreenScene(MobileRoot root, Rectangle2D screen) {
        return new Scene(root, screen.getWidth(), screen.getHeight());
    }

    /**
     * Whether -Dmobilefx.kiosk=true is set, which runs the desktop as a touch device, such as a panel on a Pi
     */
    public static boolean isKiosk() {
        return Boolean.getBoolean("mobilefx.kiosk");
    }

    // Permanent full screen. Escape does not leave it and stays the back action
    static void enterKiosk(Stage stage) {
        stage.setFullScreenExitHint("");
        stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
        stage.setFullScreen(true);
        stage.getScene().setCursor(Cursor.NONE);
    }

    // The back action of the desktop. The root and the shell would go back without asking the app, so this handles
    // Escape before them. An Escape press that a focused control consumed is ignored, e.g., in a field that canceled
    // the edit.
    void goBackOnEscape(Stage stage, MobileRoot root) {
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

    // [scene px] the safe area of a phone from -Dmobilefx.safeArea for a preview, null for none
    static Insets parseSafeArea(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return switch (value.trim()) {
            // iPhone 14 Pro, measured in the device exports
            case "iphone" -> new Insets(59, 0, 34, 0);
            // Android 16 with three-button navigation, 124 and 137 px at density 3.25 (adb dumpsys window)
            case "android-tall" -> new Insets(124 / 3.25, 0, 137 / 3.25, 0);
            default -> {
                var edges = value.split(",");
                if (edges.length != 4) {
                    throw createUnknownSafeAreaError(value);
                }
                try {
                    yield new Insets(Double.parseDouble(edges[0].trim()), Double.parseDouble(edges[1].trim()),
                            Double.parseDouble(edges[2].trim()), Double.parseDouble(edges[3].trim()));
                } catch (NumberFormatException e) {
                    throw createUnknownSafeAreaError(value);
                }
            }
        };
    }

    private static IllegalArgumentException createUnknownSafeAreaError(String value) {
        return new IllegalArgumentException("mobilefx.safeArea takes iphone, android-tall or top,right,bottom,left in scene px, not '" + value + "'");
    }

    // iOS passes through BACKGROUND and INACTIVE at the start, so the app is only notified after it was active once
    static void notifyApp(AppState old, AppState state) {
        if (!wasActive) {
            wasActive = state == AppState.ACTIVE;
        } else if (state == AppState.BACKGROUND) {
            app.onBackground();
        } else if (old == AppState.BACKGROUND) {
            app.onForeground();
            if (state == AppState.ACTIVE) {
                app.onActive();
            }
        } else if (state == AppState.INACTIVE) {
            app.onInactive();
        } else {
            app.onActive();
        }
    }

    // see goBackOnEscape
    private boolean escapePressed;

    // set by MobileFxLauncher before Application.launch creates this class
    public static MobileApplication app;
    static boolean wasActive;
    public static Runnable systemSettings;

}

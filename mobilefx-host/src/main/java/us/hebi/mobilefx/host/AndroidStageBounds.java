package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Keeps the bounds of a second stage, such as a stock Dialog, and keeps the stage of the app at the size of the screen.
 * <p>
 * When the surface is redrawn after a resume or a rotation, monocle makes the focused window full screen
 * (MonocleWindowManager.repaintFromNative). While a dialog is open, this is the window of the dialog. When a
 * full-screen view closes, it takes the focused window out of full screen instead of the window that it belongs to
 * (MonocleView._exitFullscreen). At that point the window of the app has the focus, so it goes back to the bounds that
 * it had before the first redraw.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class AndroidStageBounds {

    static void install() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(AndroidStageBounds::addListeners);
            }
        });
    }

    // Window.getWindows() adds a window each time it shows. JavaFX does not tell which stage is the primary, so the
    // first one that shows is used
    private static void addListeners(Window window) {
        if (!(window instanceof Stage stage)) {
            return;
        }
        if (app == null) {
            app = stage;
        } else if (stage != app && stage.getProperties().putIfAbsent(AndroidStageBounds.class, true) == null) {
            stage.fullScreenProperty().addListener((property, old, fullScreen) -> {
                if (fullScreen) {
                    // monocle notifies the view before it gives the window the bounds of the screen, so this has to
                    // wait
                    Platform.runLater(() -> restore(stage));
                }
            });
        }
    }

    private static void restore(Stage stage) {
        stage.setFullScreen(false);
        // the redraw after a rotation resized the stage that had the focus instead of the stage of the app
        Rectangle2D screen = Screen.getPrimary().getBounds();
        if (app.isShowing() && !screen.equals(new Rectangle2D(app.getX(), app.getY(), app.getWidth(), app.getHeight()))) {
            app.setX(screen.getMinX());
            app.setY(screen.getMinY());
            app.setWidth(screen.getWidth());
            app.setHeight(screen.getHeight());
        }
    }

    private AndroidStageBounds() {
    }

    // FX thread only
    private static Stage app;

}

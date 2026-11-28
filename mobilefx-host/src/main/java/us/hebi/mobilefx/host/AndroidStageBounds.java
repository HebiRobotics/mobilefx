/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Keeps a second stage, as a stock Dialog's, at its own bounds and the app's stage at the screen's.
 * When the surface is redrawn after a resume or a rotation, monocle makes the window that has the
 * focus full screen (MonocleWindowManager.repaintFromNative), which is the dialog's while one is open.
 * A view that closes in full screen then takes the focused window out of it instead of its own
 * (MonocleView._exitFullscreen), by then the app's, which went back to its bounds before the first redraw.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
final class AndroidStageBounds {

    static void watch() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(AndroidStageBounds::watch);
            }
        });
    }

    // A window is added again whenever it shows. JavaFX does not tell which stage is the primary, the first
    // one that shows is taken for it
    private static void watch(Window window) {
        if (!(window instanceof Stage stage)) {
            return;
        }
        if (app == null) {
            app = stage;
        } else if (stage != app && stage.getProperties().putIfAbsent(AndroidStageBounds.class, true) == null) {
            stage.fullScreenProperty().addListener((property, old, fullScreen) -> {
                if (fullScreen) {
                    // monocle gives the window the screen's bounds after it told the view, so not from in here
                    Platform.runLater(() -> restore(stage));
                }
            });
        }
    }

    private static void restore(Stage stage) {
        stage.setFullScreen(false);
        // the redraw after a rotation resized the stage that had the focus, not the app's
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

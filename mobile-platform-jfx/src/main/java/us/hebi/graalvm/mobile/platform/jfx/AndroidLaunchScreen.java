package us.hebi.graalvm.mobile.platform.jfx;

import com.sun.javafx.perf.PerformanceTracker;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.stage.Window;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Has FxActivity take the cover off its window once JavaFX rendered the first frame of a scene.
 * The cover is the window background of the activity's theme, which Android shows while the app
 * starts, and the surface below it is black until that frame. iOS keeps its launch screen below
 * the scene.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
final class AndroidLaunchScreen {

    static void watch() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                change.getAddedSubList().forEach(AndroidLaunchScreen::watch);
            }
        });
    }

    // A window is added again whenever it shows
    private static void watch(Window window) {
        if (!hidden && window.getProperties().putIfAbsent(AndroidLaunchScreen.class, true) == null) {
            window.sceneProperty().addListener((property, old, scene) -> watch(scene));
            watch(window.getScene());
        }
    }

    // JavaFX tells nobody else about a frame. The task runs on the render thread after the frame went to the surface
    private static void watch(Scene scene) {
        if (hidden || scene == null) {
            return;
        }
        PerformanceTracker.getSceneTracker(scene).setOnRenderedFrameTask(() -> {
            PerformanceTracker.releaseSceneTracker(scene);
            if (!hidden) {
                hidden = true;
                hideLaunchScreen();
            }
        });
    }

    // mobile_jfx.c
    @CFunction("mobile_jfx_hide_launch_screen")
    private static native void hideLaunchScreen();

    private AndroidLaunchScreen() {
    }

    private static volatile boolean hidden;

}

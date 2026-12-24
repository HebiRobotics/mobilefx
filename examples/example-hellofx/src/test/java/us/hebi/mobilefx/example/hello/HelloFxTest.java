package us.hebi.mobilefx.example.hello;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.Find;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.file.Path;

/**
 * Taps on the button count up, and Reset in the menu sets the counter back to 0. The test also writes a picture of the
 * app after two taps, with the menu open and the Android system bars drawn, to target/snapshots/counter-android.png.
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public class HelloFxTest {

    @BeforeAll
    public static void theme() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void countsAndResets() throws Exception {
        var scene = start();
        FakeTouch.tap(Find.byText(scene, "Add one", Button.class));
        FakeTouch.tap(Find.byText(scene, "Add one", Button.class));
        Find.byText(scene, "2");

        openMenu(scene);
        FakeTouch.tap(Find.byText(scene, "Reset"));
        FxTestToolkit.waitForIdle(scene);
        Find.byText(scene, "0");
    }

    @FxTest
    public void writesASnapshot() throws Exception {
        try (var host = FakeHost.install();
             var frozen = FxTestToolkit.freezeMotion();
             var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            // the status bar and the gesture navigation of a Pixel
            host.setSafeArea(new Insets(26, 0, 24, 0));
            var scene = start();
            var bars = ((MobileRoot) scene.getRoot()).showSystemBarsPreview(MobileOs.ANDROID);
            bars.setStatusBarVisible(true);
            bars.setNavigationBarVisible(true);
            FakeTouch.tap(Find.byText(scene, "Add one", Button.class));
            FakeTouch.tap(Find.byText(scene, "Add one", Button.class));
            openMenu(scene);
            snapshots.setScale(3);
            snapshots.write("counter-android.png", scene.getRoot());
        }
    }

    private static Scene start() throws Exception {
        var root = new MobileRoot();
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(root);
            new HelloFx().start(root);
            return created;
        }, 393, 852);
        FxTestToolkit.waitForIdle(scene);
        return scene;
    }

    private static void openMenu(Scene scene) {
        FakeTouch.tap(Find.byStyle(scene, ".top-app-bar .overflow"));
        FxTestToolkit.waitForIdle(scene);
        Find.byText(scene, "Reset");
    }

}

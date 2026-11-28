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
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;

/**
 * The counter counts the taps of its button and the menu's Reset sets it back to 0. Writes the app after two taps with
 * the menu open and Android's system bars drawn to target/snapshots/getting-started-android.png, the picture of
 * docs/getting-started.md
 *
 * @author Florian Enner
 * @since 28 Nov 2026
 */
public class HelloFxTest {

    @BeforeAll
    public static void theme() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    @FxTest
    public void countsAndResets() throws Exception {
        var scene = start();
        Touch.tap(Find.byText(scene, "Add one", Button.class));
        Touch.tap(Find.byText(scene, "Add one", Button.class));
        Find.byText(scene, "2");

        openMenu(scene);
        Touch.tap(Find.byText(scene, "Reset"));
        FxTester.settle(scene);
        Find.byText(scene, "0");
    }

    @FxTest
    public void writesThePictureOfGettingStarted() throws Exception {
        try (var host = FakeHost.install();
             var frozen = FxTester.freezeMotion();
             var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            // a Pixel's status bar and gesture navigation
            host.setSafeArea(new Insets(26, 0, 24, 0));
            var scene = start();
            var bars = ((MobileRoot) scene.getRoot()).showSystemBarsPreview(MobileOs.ANDROID);
            bars.setStatusBarVisible(true);
            bars.setNavigationBarVisible(true);
            Touch.tap(Find.byText(scene, "Add one", Button.class));
            Touch.tap(Find.byText(scene, "Add one", Button.class));
            openMenu(scene);
            snapshots.setScale(3);
            snapshots.write("getting-started-android.png", scene.getRoot());
        }
    }

    private static Scene start() throws Exception {
        var root = new MobileRoot();
        var scene = FxTester.showScene(() -> {
            var created = new Scene(root);
            new HelloFx().start(root);
            return created;
        }, 393, 852);
        FxTester.settle(scene);
        return scene;
    }

    private static void openMenu(Scene scene) {
        Touch.tap(Find.byStyle(scene, ".top-app-bar .overflow"));
        FxTester.settle(scene);
        Find.byText(scene, "Reset");
    }

}

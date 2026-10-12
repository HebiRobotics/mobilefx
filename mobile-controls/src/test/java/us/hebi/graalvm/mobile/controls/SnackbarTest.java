package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * At the bottom on Android and the top on iOS, one per host, gone after its duration
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SnackbarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void edgeByPlatformOnePerHost() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var host = new StackPane();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                var first = new Snackbar("First");
                first.show(host);
                var second = new Snackbar("Second").action("Undo", () -> {
                });
                second.show(host);
                host.layout();
                assertFalse(host.getChildren().contains(first), platform.name());
                assertEquals(platform == MobileOs.IOS ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER, StackPane.getAlignment(second));
                var bar = (Region) second.lookup(".bar");
                assertEquals(platform == MobileOs.IOS ? 8 : 16, bar.getLayoutX(), platform.name());
                assertNotNull(second.lookup(".action"));
            });
        }
    }

    @Test
    public void goesAwayByItself() throws Exception {
        var host = FxPlatform.runAndWait(() -> new StackPane());
        FxPlatform.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxPlatform.runAndWait(() -> new Snackbar("Saved").duration(Duration.millis(100)));
        FxPlatform.runAndWait(() -> snackbar.show(host));
        assertTrue(FxPlatform.runAndWait(() -> host.getChildren().contains(snackbar)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !host.getChildren().contains(snackbar)));
    }

}

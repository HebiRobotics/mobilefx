package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * At the bottom on Android and the top on iOS, clear of a shell's safe area and tab bar, one per
 * host, gone after its duration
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
    public void clearOfTheShellsSafeAreaAndTabBar() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page") {
                    @Override
                    public Node getContent() {
                        return new StackPane();
                    }
                });
                var scene = new Scene(shell, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                shell.applyCss();
                shell.layout();
                var snackbar = new Snackbar("Saved");
                snackbar.show(shell);
                shell.layout();
                var bar = (Region) snackbar.lookup(".bar");
                if (platform == MobileOs.IOS) {
                    assertEquals(59, snackbar.getLayoutY() + bar.getLayoutY(), platform.name());
                } else {
                    var tabBar = (Region) shell.lookup(".tab-bar");
                    assertEquals(tabBar.getLayoutY() - 16, snackbar.getLayoutY() + bar.getLayoutY() + bar.getHeight(), platform.name());
                }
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

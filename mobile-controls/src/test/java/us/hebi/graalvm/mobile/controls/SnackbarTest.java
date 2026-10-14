package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * At the bottom on Android and the top on iOS, clear of a shell's safe area and tab bar, one per
 * host with the newest one waiting until it has gone, gone after its duration unless a finger holds it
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
                var host = new MobileRoot();
                var scene = new Scene(host, 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // the first one goes at once
                scene.getPreferences().setReducedMotion(true);
                var first = new Snackbar("First");
                first.show(host);
                var second = new Snackbar("Second").action("Undo", () -> {
                });
                second.show(host);
                host.layout();
                assertEquals(List.of(second), shown(host), platform.name());
                assertEquals(platform == MobileOs.IOS ? Pos.TOP_CENTER : Pos.BOTTOM_CENTER, second.getAlignment());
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
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var snackbar = new Snackbar("Saved");
                snackbar.show(shell);
                MobileRoot.of(shell).layout();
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
    public void newestWaitsUntilTheOneShowingHasGone() throws Exception {
        var host = FxPlatform.runAndWait(() -> new MobileRoot());
        FxPlatform.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var first = FxPlatform.runAndWait(() -> snackbar("First", Duration.minutes(1)));
        var second = FxPlatform.runAndWait(() -> snackbar("Second", Duration.minutes(1)));
        var third = FxPlatform.runAndWait(() -> snackbar("Third", Duration.minutes(1)));
        FxPlatform.runAndWait(() -> {
            first.show(host);
            second.show(host);
            assertEquals(List.of(first), shown(host), "the first one on its way out");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> shown(host).equals(List.of(second))));
        FxPlatform.runAndWait(() -> {
            // the newest one takes the waiting place, a hidden one that waits never shows
            third.show(host);
            first.show(host);
            first.hide();
            assertEquals(List.of(second), shown(host));
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> shown(host).isEmpty()));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertTrue(shown(host).isEmpty(), "none waiting: " + shown(host)));
    }

    @Test
    public void fingerHoldsIt() throws Exception {
        var host = FxPlatform.runAndWait(() -> new MobileRoot());
        FxPlatform.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxPlatform.runAndWait(() -> snackbar("Saved", Duration.millis(200)));
        FxPlatform.runAndWait(() -> {
            snackbar.show(host);
            host.layout();
            press(snackbar, MouseEvent.MOUSE_PRESSED);
        });
        Thread.sleep(600);
        FxPlatform.runAndWait(() -> {
            assertTrue(shown(host).contains(snackbar), "held");
            press(snackbar, MouseEvent.MOUSE_RELEASED);
            assertTrue(shown(host).contains(snackbar), "the duration starts over");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    @Test
    public void goesAwayByItself() throws Exception {
        var host = FxPlatform.runAndWait(() -> new MobileRoot());
        FxPlatform.showScene(() -> {
            var scene = new Scene(host);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 600);
        var snackbar = FxPlatform.runAndWait(() -> snackbar("Saved", Duration.millis(100)));
        FxPlatform.runAndWait(() -> snackbar.show(host));
        assertTrue(FxPlatform.runAndWait(() -> shown(host).contains(snackbar)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !shown(host).contains(snackbar)));
    }

    // on the root's snackbar layer
    private static Snackbar snackbar(String message, Duration duration) {
        var snackbar = new Snackbar(message);
        snackbar.setDuration(duration);
        return snackbar;
    }

    private static List<Node> shown(MobileRoot root) {
        return List.copyOf(root.getLayer(MobileRoot.Layer.SNACKBAR).getChildrenUnmodifiable());
    }

    private static void press(Snackbar snackbar, EventType<MouseEvent> type) {
        var bar = snackbar.lookup(".bar");
        var at = bar.localToScene(bar.getLayoutBounds().getCenterX(), bar.getLayoutBounds().getCenterY());
        Event.fireEvent(bar, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
    }

}

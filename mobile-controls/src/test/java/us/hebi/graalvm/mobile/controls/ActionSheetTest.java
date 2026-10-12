package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cancel apart on iOS and gone on Android, the actions at the theme's height, and a tapped action
 * that closes the sheet and runs, above the shell's safe area
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ActionSheetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void cancelOnlyOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var sheet = new ActionSheet("Title", "A message").action("Share", () -> {
                }).action("Delete", () -> {
                }).destructive();
                layOut(platform, sheet);
                var actions = sheet.lookupAll(".action").toArray(Node[]::new);
                assertEquals(2, actions.length);
                assertEquals(platform == MobileOs.IOS ? 57 : 56, ((Region) actions[0]).getHeight(), platform.name());
                assertTrue(actions[1].getStyleClass().contains("destructive"));
                var cancel = (Label) sheet.lookup(".cancel");
                if (platform == MobileOs.IOS) {
                    assertEquals(57, cancel.getHeight());
                    assertTrue(cancel.isVisible());
                } else {
                    assertEquals(0, cancel.getHeight());
                }
            });
        }
    }

    @Test
    public void actionClosesAndRuns() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxPlatform.runAndWait(Shell::new);
        var page = FxPlatform.runAndWait(() -> new Page("Page") {
            @Override
            public Node getContent() {
                return new StackPane();
            }
        });
        FxPlatform.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var scene = new Scene(shell);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 700);
        var sheet = FxPlatform.runAndWait(() -> new ActionSheet(null, null).action("Share", runs::incrementAndGet));
        FxPlatform.runAndWait(() -> sheet.show(shell));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(shell.isSheetShowing());
            var action = sheet.lookup(".action");
            action.fireEvent(mouse(action, MouseEvent.MOUSE_PRESSED));
            action.fireEvent(mouse(action, MouseEvent.MOUSE_RELEASED));
            assertEquals(1, runs.get());
            assertFalse(shell.isSheetShowing());
        });
    }

    @Test
    public void clearOfTheShellsSafeArea() throws Exception {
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
                shell.applyCss();
                shell.layout();
                var sheet = new ActionSheet(null, null).action("Share", () -> {
                });
                sheet.show(shell);
                shell.applyCss();
                assertEquals(16, sheet.snappedBottomInset(), platform.name());
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                shell.applyCss();
                assertEquals(34, sheet.snappedBottomInset(), platform.name());
            });
        }
    }

    private static void layOut(MobileOs platform, Node node) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 600);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    // in the middle of the node, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A button closes the dialog with its type, back cancels, the scrim cancels only on Android, and the
 * pane has the platform's width. On Android it and a plain DialogPane end in text buttons with the
 * confirming one last.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SceneDialogTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void buttonsBackAndScrim() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = new Shell();
                var scene = new Scene(shell, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                // closes at once
                scene.getPreferences().setReducedMotion(true);
                var results = new ArrayList<ButtonType>();

                var dialog = SceneDialog.message("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
                dialog.show(shell, results::add);
                shell.applyCss();
                shell.layout();
                double width = dialog.getDialogPane().getWidth();
                if (platform == MobileOs.IOS) {
                    assertEquals(270, width);
                } else {
                    assertTrue(width >= 280 && width <= 560, "Android at " + width);
                }
                ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
                assertEquals(ButtonType.OK, results.get(0));
                assertFalse(shell.getChildren().contains(dialog));

                dialog.show(shell, results::add);
                assertTrue(shell.back());
                assertEquals(ButtonType.CANCEL, results.get(1));

                dialog.show(shell, results::add);
                shell.applyCss();
                shell.layout();
                var scrim = dialog.lookup(".scrim");
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
                scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
                assertEquals(platform == MobileOs.ANDROID, !shell.getChildren().contains(dialog), platform.name());
            });
        }
    }

    @Test
    public void androidEndsInTextButtonsTheConfirmingOneLast() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var inline = new DialogPane();
                inline.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                var ordered = new DialogPane();
                ordered.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                ((ButtonBar) ordered.lookup(".button-bar")).setButtonOrder("OC");
                var dialog = SceneDialog.message("Save?", "The arm", ButtonType.YES, ButtonType.CANCEL, ButtonType.NO);
                var host = new StackPane();
                host.setMinHeight(300);
                var root = new VBox(inline, ordered, host);
                var scene = new Scene(root, 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                dialog.show(host, result -> {
                });
                // the first pass creates the skins
                root.applyCss();
                root.applyCss();
                root.layout();

                var ok = inline.lookupButton(ButtonType.OK);
                var cancel = inline.lookupButton(ButtonType.CANCEL);
                if (platform == MobileOs.IOS) {
                    assertEquals(new ButtonBar().getButtonOrder(), ((ButtonBar) inline.lookup(".button-bar")).getButtonOrder(), "as before");
                    assertNotEquals(fill(ok), fill(cancel), "as before");
                } else {
                    assertTrue(sceneX(cancel) < sceneX(ok), "the confirming action last");
                    assertEquals(fill(cancel), fill(ok), "both text buttons");
                    var pane = dialog.getDialogPane();
                    assertTrue(sceneX(pane.lookupButton(ButtonType.CANCEL)) < sceneX(pane.lookupButton(ButtonType.NO)));
                    assertTrue(sceneX(pane.lookupButton(ButtonType.NO)) < sceneX(pane.lookupButton(ButtonType.YES)));
                    assertEquals(fill(pane.lookupButton(ButtonType.NO)), fill(pane.lookupButton(ButtonType.YES)));
                }
                assertTrue(sceneX(ordered.lookupButton(ButtonType.OK)) < sceneX(ordered.lookupButton(ButtonType.CANCEL)),
                        platform.name() + " keeps the app's order");
            });
        }
    }

    @Test
    public void backWithoutCancelButton() throws Exception {
        FxPlatform.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(shell, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var results = new ArrayList<ButtonType>();

            var dialog = SceneDialog.message(null, "Saved", ButtonType.OK);
            dialog.show(shell, results::add);
            assertTrue(shell.back());
            assertFalse(shell.getChildren().contains(dialog));
            assertEquals(1, results.size());
            assertNull(results.get(0));

            dialog.setCancelable(false);
            dialog.show(shell, results::add);
            shell.applyCss();
            shell.layout();
            assertTrue(shell.back(), "consumed");
            var scrim = dialog.lookup(".scrim");
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_PRESSED));
            scrim.fireEvent(mouse(scrim, MouseEvent.MOUSE_RELEASED));
            assertTrue(shell.getChildren().contains(dialog), "stays");
            assertEquals(1, results.size());
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.OK)).fire();
            assertEquals(ButtonType.OK, results.get(1));
        });
    }

    @Test
    public void showAgainWhileClosing() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        FxPlatform.showScene(() -> {
            var scene = new Scene(shell);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 700);
        var results = new ArrayList<ButtonType>();
        var dialog = FxPlatform.runAndWait(() -> SceneDialog.message(null, "Again?", ButtonType.OK, ButtonType.CANCEL));
        FxPlatform.runAndWait(() -> {
            dialog.show(shell, results::add);
            // shown again before the fade out of the close ended
            dialog.close(ButtonType.OK);
            dialog.show(shell, results::add);
            assertTrue(shell.back(), "back still reaches it");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !shell.getChildren().contains(dialog)));
        assertEquals(List.of(ButtonType.CANCEL), FxPlatform.runAndWait(() -> List.copyOf(results)));
    }

    private static double sceneX(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinX();
    }

    private static Object fill(Node button) {
        var fills = ((Region) button).getBackground().getFills();
        return fills.get(fills.size() - 1).getFill();
    }

    // near the scrim's top left corner, outside the pane
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var scene = node.localToScene(5, 5);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

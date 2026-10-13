package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.skin.ButtonBarSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A button closes the dialog with its type, back cancels with the button that closes a Dialog's window,
 * the scrim cancels only on Android, and the pane has the platform's width and shows a message of any
 * length whole. On Android it and a plain DialogPane end in text buttons with the confirming one last,
 * each as wide as its label. The pane of a Dialog or Alert has no header band and no desktop icon.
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
    public void androidButtonsHugTheirLabelsAtTheTrailingEdge() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var dialog = SceneDialog.message("Save?", "The arm", ButtonType.OK, ButtonType.CANCEL);
                var host = new StackPane();
                var scene = new Scene(host, 393, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                dialog.show(host, result -> {
                });
                // the first pass creates the skins
                host.applyCss();
                host.applyCss();
                host.layout();

                var pane = dialog.getDialogPane();
                var bar = (ButtonBar) pane.lookup(".button-bar");
                var ok = (Button) pane.lookupButton(ButtonType.OK);
                var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
                if (platform == MobileOs.IOS) {
                    assertEquals(ok.getWidth(), cancel.getWidth(), "as before");
                    return;
                }
                assertEquals(MaterialButtonBarSkin.BUTTON_MIN_WIDTH, ok.getWidth(), "Material's least width");
                assertEquals(cancel.prefWidth(-1), cancel.getWidth(), 1, "its label and padding");
                assertTrue(cancel.getWidth() > ok.getWidth(), cancel.getWidth() + " > " + ok.getWidth());
                double paneEnd = pane.localToScene(pane.getLayoutBounds()).getMaxX();
                assertEquals(24, paneEnd - ok.localToScene(ok.getLayoutBounds()).getMaxX(), "from the card's edge");
                assertEquals(MaterialButtonBarSkin.BUTTON_SPACING, sceneX(ok) - sceneX(cancel) - cancel.getWidth(), "between them");

                // another skin gets the bar as ButtonBar had it
                double minWidth = new ButtonBar().getButtonMinWidth();
                bar.setSkin(new ButtonBarSkin(bar));
                assertTrue(ButtonBar.isButtonUniformSize(ok));
                assertEquals(minWidth, bar.getButtonMinWidth());
                host.layout();
                assertEquals(ok.getWidth(), cancel.getWidth());
            });
        }
    }

    @Test
    public void dialogsAndAlertsWithoutHeaderBandAndIcon() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var own = new StackPane();
                var adapted = new StackPane();
                var marked = new StackPane();
                var root = new VBox(own, adapted, marked);
                root.getChildren().forEach(host -> ((StackPane) host).setMinHeight(300));
                var scene = new Scene(root, 393, 900);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);

                var message = SceneDialog.message("Delete?", "The arm and its 3 modules", ButtonType.OK, ButtonType.CANCEL);
                message.show(own, result -> {
                });
                var alert = new Alert(Alert.AlertType.CONFIRMATION, "The arm and its 3 modules");
                alert.setHeaderText("Delete?");
                SceneDialog.show(alert, adapted, result -> {
                });
                var warning = new Alert(Alert.AlertType.WARNING, "The arm and its 3 modules");
                var mark = new Region();
                warning.setGraphic(mark);
                SceneDialog.show(warning, marked, result -> {
                });
                // the first pass creates the skins
                root.applyCss();
                root.applyCss();
                root.layout();

                var pane = alert.getDialogPane();
                var header = (Region) pane.lookup(".header-panel");
                var title = (Region) message.getDialogPane().lookup(".header-panel");
                assertNull(pane.getGraphic(), platform + " no desktop icon");
                assertFalse(hasFill(header), platform + " no band");
                assertEquals(title.getBoundsInParent(), header.getBoundsInParent(), platform + " where a SceneDialog has its title");
                assertEquals(message.getDialogPane().getHeight(), pane.getHeight(), platform.name());
                assertFalse(hasFill((Region) warning.getDialogPane().lookup(".header-panel")), platform + " no band");
                assertSame(mark, warning.getDialogPane().getGraphic(), platform + " the app's own");

                // the window of a Dialog keeps the header's padding
                var stock = new Alert(Alert.AlertType.INFORMATION, "The arm and its 3 modules");
                var stockPane = stock.getDialogPane();
                stockPane.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                stock.show();
                stockPane.applyCss();
                var stockHeader = (Region) stockPane.lookup(".header-panel");
                assertNull(stockPane.getGraphic(), platform + " no desktop icon");
                assertFalse(hasFill(stockHeader), platform + " no band");
                assertTrue(stockHeader.getPadding().getLeft() > 0, platform + " off the window's edge");
                ((Button) stockPane.lookupButton(ButtonType.OK)).fire();
                assertFalse(stock.isShowing());
            });
        }
    }

    @Test
    public void messageShowsWholeAtAnyLength() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var own = new StackPane();
                var adapted = new StackPane();
                var root = new VBox(own, adapted);
                root.getChildren().forEach(host -> ((StackPane) host).setMinHeight(600));
                var scene = new Scene(root, 393, 1200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                var message = SceneDialog.message(null, "", ButtonType.OK);
                message.show(own, result -> {
                });
                var alert = new Alert(Alert.AlertType.ERROR, "");
                alert.setHeaderText(null);
                SceneDialog.show(alert, adapted, result -> {
                });
                // the first pass creates the skins
                root.applyCss();

                // word by word, so that some lengths wrap between the pane's padding and not in its whole width
                var text = new StringBuilder();
                for (String word : LONG_MESSAGE.split(" ")) {
                    text.append(text.isEmpty() ? "" : " ").append(word);
                    for (DialogPane pane : List.of(message.getDialogPane(), alert.getDialogPane())) {
                        pane.setContentText(text.toString());
                        root.applyCss();
                        root.layout();
                        var content = (Label) pane.lookup(".content");
                        var shown = (Text) content.lookup(".text");
                        String at = platform + (pane == alert.getDialogPane() ? " alert" : " message") + " up to '" + word + "'";
                        assertFalse(content.isTextTruncated(), at);
                        assertEquals(8 + content.getFont().getSize(), sceneX(shown) - sceneX(pane), 0.5, at + ", from the pane's edge as before");
                        assertEquals(text.toString(), shown.getText(), at);
                        assertTrue(content.getHeight() >= content.prefHeight(content.getWidth()), at + ": " + content.getHeight());
                    }
                }

                // the title, a Dialog's header text and the buttons keep their distance to the pane's sides
                message.getDialogPane().setHeaderText("Update?");
                alert.setHeaderText("Update?");
                root.applyCss();
                root.layout();
                for (DialogPane pane : List.of(message.getDialogPane(), alert.getDialogPane())) {
                    String at = platform + (pane == alert.getDialogPane() ? " alert" : " message");
                    var title = pane.lookup(".header-panel > .label");
                    assertEquals(8, sceneX(title) - sceneX(pane), 0, at + " title");
                    var bar = pane.lookup(".button-bar > .container");
                    assertEquals(8, sceneX(bar) - sceneX(pane), 0, at + " buttons");
                    assertEquals(pane.getWidth() - 16, bar.getLayoutBounds().getWidth(), 0, at + " buttons");
                    assertFalse(((Label) pane.lookup(".content")).isTextTruncated(), at + " with a title");
                }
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
    public void cancelsWithTheButtonADialogWould() throws Exception {
        FxPlatform.runAndWait(() -> {
            var shell = new Shell();
            var scene = new Scene(shell, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            var discard = new ButtonType("Discard", ButtonBar.ButtonData.NO);
            var keep = new ButtonType("Keep", ButtonBar.ButtonData.NO);
            assertEquals(ButtonType.CANCEL, cancelled(shell, ButtonType.YES, ButtonType.NO, ButtonType.CANCEL), "Cancel before No");
            assertEquals(ButtonType.CANCEL, cancelled(shell, ButtonType.CANCEL, ButtonType.NO, ButtonType.YES), "in any order");
            assertEquals(ButtonType.NO, cancelled(shell, ButtonType.YES, ButtonType.NO), "No without a Cancel");
            assertEquals(keep, cancelled(shell, ButtonType.YES, discard, keep), "the last of two like No");
            assertNull(cancelled(shell, ButtonType.OK), "none");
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

    // what back closes a SceneDialog with these buttons with, which is what JavaFX closes a Dialog's window with
    private static ButtonType cancelled(Shell shell, ButtonType... buttons) {
        var results = new ArrayList<ButtonType>();
        SceneDialog.message(null, "Save?", buttons).show(shell, results::add);
        assertTrue(shell.back());
        assertEquals(1, results.size());
        var stock = new Dialog<ButtonType>();
        stock.getDialogPane().getButtonTypes().addAll(buttons);
        stock.show();
        stock.close();
        assertFalse(stock.isShowing());
        assertEquals(stock.getResult(), results.get(0), "as JavaFX with " + List.of(buttons));
        return results.get(0);
    }

    private static double sceneX(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinX();
    }

    private static Object fill(Node button) {
        var fills = ((Region) button).getBackground().getFills();
        return fills.get(fills.size() - 1).getFill();
    }

    private static boolean hasFill(Region region) {
        return region.getBackground() != null && region.getBackground().getFills().stream()
                .anyMatch(fill -> !Color.TRANSPARENT.equals(fill.getFill()));
    }

    private static final String LONG_MESSAGE = "The arm and its 3 modules need a firmware update before they can move again, "
            + "so do not unplug it while the lights blink or you will have to recover every single actuator by hand";

    // near the scrim's top left corner, outside the pane
    static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var scene = node.localToScene(5, 5);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

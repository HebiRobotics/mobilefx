package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cancel the last capsule of the alert's card on iOS and gone on Android, the actions at the theme's height,
 * and a tapped action that closes the sheet and runs, above the shell's safe area and on iOS in its middle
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
                assertEquals(platform == MobileOs.IOS ? 48 : 56, ((Region) actions[0]).getHeight(), platform.name());
                assertTrue(actions[1].getStyleClass().contains("destructive"));
                var cancel = (Label) sheet.lookup(".cancel");
                if (platform == MobileOs.IOS) {
                    assertEquals(48, cancel.getHeight());
                    assertTrue(cancel.isVisible());
                } else {
                    assertEquals(0, cancel.getHeight());
                }
            });
        }
    }

    // UIAlertController's action sheet of iOS 27 (gallery-Present-05.txt): the alert's card, 320 pt with a radius of
    // 34, the title 22 pt below the top and 30 pt from the sides, capsules of 288 x 48 pt 8 pt apart, Cancel last
    @Test
    public void iosCardAsUIAlertController() throws Exception {
        FxPlatform.runAndWait(() -> {
            var sheet = new ActionSheet("ActionSheet", "Arm, 3 modules").action("Share", () -> {
            }).action("Delete", () -> {
            }).destructive();
            layOut(MobileOs.IOS, sheet);
            var card = (Region) sheet.lookup(".body");
            assertEquals(320, card.getWidth());
            assertEquals((393 - 320) / 2.0, sceneX(card), 0.5, "in the middle");
            assertEquals(34, card.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), "the card's corners");
            assertNull(((Region) sheet.lookup(".group")).getBackground(), "one card");

            var title = (Label) sheet.lookup(".title");
            var message = (Label) sheet.lookup(".message");
            assertEquals(17, title.getFont().getSize());
            assertTrue(title.getFont().getStyle().contains("Bold"), title.getFont().getStyle());
            assertEquals(15, message.getFont().getSize());
            assertEquals("Regular", message.getFont().getStyle());
            assertEquals(30, sceneX(title) - sceneX(card), "title");
            assertEquals(30, sceneX(message) - sceneX(card), "message");
            assertEquals(22, sceneY(title) - sceneY(card), "above the title");
            // 7.67 and 20.33 pt on the phone's pixels, whole ones here
            assertEquals(7.67, sceneY(message) - sceneY(title) - title.getHeight(), 1, "between title and message");

            var capsules = new ArrayList<>(sheet.lookupAll(".action"));
            capsules.add(sheet.lookup(".cancel"));
            assertEquals(List.of("Share", "Delete", "Cancel"), capsules.stream().map(node -> ((Label) node).getText()).toList());
            assertTrue(capsules.get(1).getStyleClass().contains("destructive"));
            double y = sceneY(message) + message.getHeight() + 20.33;
            for (Node node : capsules) {
                var capsule = (Label) node;
                assertEquals(16, sceneX(capsule) - sceneX(card), capsule.getText());
                assertEquals(288, capsule.getWidth(), capsule.getText());
                assertEquals(48, capsule.getHeight(), capsule.getText());
                assertEquals(y, sceneY(capsule), 1, capsule.getText());
                assertTrue(capsule.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius() >= 24, capsule.getText() + " radius");
                assertEquals(17, capsule.getFont().getSize(), capsule.getText());
                assertEquals("Regular", capsule.getFont().getStyle(), capsule.getText());
                assertEquals(Pos.CENTER, capsule.getAlignment(), capsule.getText());
                y += 48 + 8;
            }
            var cancel = (Region) sheet.lookup(".cancel");
            assertEquals(sceneY(card) + card.getHeight() - 16, sceneY(cancel) + cancel.getHeight(), "above the card's bottom");
        });
    }

    @Test
    public void iosCardInTheMiddleOfTheSafeArea() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page") {
                    @Override
                    public Node getContent() {
                        return new StackPane();
                    }
                });
                var scene = new Scene(new MobileRoot(shell), 393, 852);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                for (Insets safeArea : new Insets[]{Insets.EMPTY, new Insets(59, 0, 34, 0)}) {
                    shell.safeAreaProperty().set(safeArea);
                    var sheet = new ActionSheet("ActionSheet", "Arm, 3 modules").action("Share", () -> {
                    });
                    sheet.show(shell);
                    shell.finishTransitions();
                    MobileRoot.of(shell).applyCss();
                    MobileRoot.of(shell).layout();
                    var body = (Region) sheet.lookup(".body");
                    String at = platform + " in " + safeArea;
                    if (platform == MobileOs.IOS) {
                        double middle = safeArea.getTop() + (852 - safeArea.getTop() - safeArea.getBottom()) / 2;
                        assertEquals(middle, sceneY(body) + body.getHeight() / 2, 0.5, at);
                        assertEquals(320, body.getWidth(), at);
                    } else {
                        assertEquals(852, sceneY(sheet) + sheet.getHeight(), at + " at the bottom");
                        assertEquals(393, body.getWidth(), at);
                    }
                    shell.closeSheet();
                    shell.finishTransitions();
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
            var scene = new Scene(new MobileRoot(shell));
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
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var sheet = new ActionSheet(null, null).action("Share", () -> {
                });
                sheet.show(shell);
                MobileRoot.of(shell).applyCss();
                assertEquals(16, sheet.snappedBottomInset(), platform.name());
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                MobileRoot.of(shell).applyCss();
                assertEquals(34, sheet.snappedBottomInset(), platform.name());
            });
        }
    }

    private static double sceneX(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinX();
    }

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinY();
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

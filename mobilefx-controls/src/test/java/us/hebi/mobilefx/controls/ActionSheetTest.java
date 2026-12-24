package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cancel the last capsule of the alert's card on iOS and gone on Android, the actions at the theme's height,
 * and a tapped action that closes the sheet and runs, above the shell's safe area and on iOS in its middle.
 * On iOS from a source a popover that grows out of its arrow, without one the alert's zoom, under Reduce Motion
 * fades only; Android's bottom sheet either way.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ActionSheetTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void cancelOnlyOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var sheet = new ActionSheet("Title", "A message").addAction("Share", () -> {
                }).addAction("Delete", () -> {
                }, ActionStyle.DESTRUCTIVE);
                layOut(platform, sheet);
                var actions = sheet.lookupAll(".action").toArray(Node[]::new);
                assertEquals(2, actions.length);
                assertEquals(platform.isIos() ? 48 : 56, ((Region) actions[0]).getHeight(), platform.name());
                assertTrue(actions[1].getStyleClass().contains("destructive"));
                var cancel = (Label) sheet.lookup(".cancel");
                if (platform.isIos()) {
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
    @FxTest
    public void iosCardAsUIAlertController() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var sheet = new ActionSheet("ActionSheet", "Arm, 3 modules").addAction("Share", () -> {
            }).addAction("Delete", () -> {
            }, ActionStyle.DESTRUCTIVE);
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

    @FxTest
    public void iosCardInTheMiddleOfTheSafeArea() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                var scene = new Scene(new MobileRoot(shell), 393, 852);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                for (Insets safeArea : new Insets[]{Insets.EMPTY, new Insets(59, 0, 34, 0)}) {
                    shell.safeAreaProperty().set(safeArea);
                    var sheet = new ActionSheet("ActionSheet", "Arm, 3 modules").addAction("Share", () -> {
                    });
                    sheet.setCentered(true);
                    sheet.show(shell);
                    FxTestToolkit.waitForIdle();
                    MobileRoot.of(shell).applyCss();
                    MobileRoot.of(shell).layout();
                    var body = (Region) sheet.lookup(".body");
                    String at = platform + " in " + safeArea;
                    if (platform.isIos()) {
                        double middle = safeArea.getTop() + (852 - safeArea.getTop() - safeArea.getBottom()) / 2;
                        assertEquals(middle, sceneY(body) + body.getHeight() / 2, 0.5, at);
                        assertEquals(320, body.getWidth(), at);
                    } else {
                        assertEquals(852, sceneY(sheet) + sheet.getHeight(), at + " at the bottom");
                        assertEquals(393, body.getWidth(), at);
                    }
                    shell.hideSheets();
                    FxTestToolkit.waitForIdle();
                }
            });
        }
    }

    // as UIAlertController, whose handler runs once the sheet has gone
    @FxTest
    public void actionClosesAndRuns() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var page = FxTestToolkit.runAndWait(() -> new Page("Page", new StackPane()));
        FxTestToolkit.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 700);
        var sheet = FxTestToolkit.runAndWait(() -> new ActionSheet(null, null).addAction("Share", runs::incrementAndGet));
        FxTestToolkit.runAndWait(() -> {
            sheet.setCentered(true);
            sheet.show(shell);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(shell.isSheetShowing());
            var modal = ModalSheet.of(sheet);
            modal.finishMotion();
            var action = sheet.lookup(".action");
            FakeTouch.tap(action);
            assertFalse(shell.isSheetShowing());
            assertEquals(0, runs.get(), "while it leaves");
            modal.finishMotion();
            assertEquals(1, runs.get(), "once it has gone");
        });
    }

    // shown again while it leaves, the new sheet takes the content over and the tapped action does not wait for it
    @FxTest
    public void actionRunsWhenAnotherSheetTakesOver() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var page = FxTestToolkit.runAndWait(() -> new Page("Page", new StackPane()));
        FxTestToolkit.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 700);
        var sheet = FxTestToolkit.runAndWait(() -> new ActionSheet(null, null).addAction("Share", runs::incrementAndGet));
        FxTestToolkit.runAndWait(() -> {
            sheet.setCentered(true);
            sheet.show(shell);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            ModalSheet.of(sheet).finishMotion();
            var action = sheet.lookup(".action");
            FakeTouch.tap(action);
            assertEquals(0, runs.get(), "while it leaves");
            sheet.show(shell);
            assertTrue(sheet.isShowing());
            assertEquals(1, runs.get(), "as the new sheet takes over");
            var second = ModalSheet.of(sheet);
            sheet.hide();
            second.finishMotion();
            assertEquals(1, runs.get(), "not again as the new one goes");
        });
    }

    // from a page that has left, as Compose's gone scope shows nothing. UIKit's view out of the window shows nothing
    // either.
    @FxTest
    public void nodeInNoSceneShowsNothing() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var page = new StackPane();
            var sheet = new ActionSheet("Delete?", null).addAction("Delete", () -> {
            });
            sheet.show(page);
            assertFalse(sheet.isShowing());
            assertFalse(sheet.showingProperty().get());
            assertNull(sheet.getParent());

            var confirmed = (ActionSheet) ActionSheet.confirm(page, "Delete?", null, "Delete", () -> {
            });
            assertFalse(confirmed.isShowing());
            assertNull(confirmed.getParent());
        });
    }

    // an action sheet on iOS: the action runs, a hide does not
    @FxTest
    public void confirmShowsASheetOnIos() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var page = FxTestToolkit.runAndWait(() -> new Page("Page", new StackPane()));
        var scene = FxTestToolkit.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var created = new Scene(new MobileRoot(shell));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            created.getPreferences().setReducedMotion(true);
            return created;
        }, 393, 700);
        var source = FxTestToolkit.runAndWait(() -> source(shell, 300, 120));
        FxTestToolkit.runAndWait(() -> {
            var shown = (ActionSheet) ActionSheet.confirm(source, "Delete?", "The arm", "Delete", runs::incrementAndGet,
                    ActionStyle.DESTRUCTIVE);
            shown.setId("delete");
            var sheet = (ActionSheet) popover(shell).getContent();
            assertSame(sheet, sheet.lookup("#delete"));
            assertTrue(sheet.isShowing());
            assertNull(scene.getRoot().lookup(".scene-dialog"));
            layOut(shell);
            assertTrue(sheet.lookup(".action").getStyleClass().contains("destructive"));
            sheet.hide();
            assertEquals(0, runs.get());
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            ActionSheet.confirm(source, null, null, "Update", runs::incrementAndGet);
            var sheet = (ActionSheet) popover(shell).getContent();
            layOut(shell);
            FakeTouch.tap(sheet.lookup(".action"));
            assertEquals(1, runs.get());
            assertFalse(sheet.isShowing());
        });
        assertThrows(NullPointerException.class, () -> ActionSheet.confirm(null, null, null, "Update", () -> {
        }));
    }

    // Material has no action sheet, so it is SceneDialog's confirm: the action runs, a cancel does not
    @FxTest
    public void confirmShowsADialogOnAndroid() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var page = FxTestToolkit.runAndWait(() -> new Page("Page", new StackPane()));
        var scene = FxTestToolkit.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var created = new Scene(new MobileRoot(shell));
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setReducedMotion(true);
            return created;
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> {
            var shown = (SceneDialog) ActionSheet.confirm(shell, "Delete?", "The arm", "Delete", runs::incrementAndGet,
                    ActionStyle.DESTRUCTIVE);
            shown.setId("delete");
            assertNull(scene.getRoot().lookup(".action-sheet"));
            var dialog = (SceneDialog) scene.getRoot().lookup(".scene-dialog");
            assertSame(dialog, scene.getRoot().lookup("#delete"));
            dialog.hide();
            assertEquals(0, runs.get());
            ActionSheet.confirm(shell, null, null, "Update", runs::incrementAndGet);
            dialog = (SceneDialog) scene.getRoot().lookup(".scene-dialog");
            assertEquals("Update", dialog.getDialogPane().getHeaderText(), "not an empty alert");
            var types = dialog.getDialogPane().getButtonTypes();
            ((Button) dialog.getDialogPane().lookupButton(types.get(0))).fire();
            assertEquals(1, runs.get());
        });
    }

    @FxTest
    public void actionsFollowTheList() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var share = new Action("Share", () -> {
            });
            var sheet = new ActionSheet("Title", null).addAction("Delete", () -> {
            }, ActionStyle.DESTRUCTIVE);
            sheet.getActions().add(0, share);
            layOut(MobileOs.IOS, sheet);
            assertEquals(List.of("Share", "Delete"), texts(sheet));
            assertNotNull(sheet.lookup(".header"), "above the actions");
            sheet.getActions().remove(share);
            assertEquals(List.of("Delete"), texts(sheet));
            assertTrue(sheet.lookup(".action").getStyleClass().contains("destructive"));
        });
    }

    // as a disabled UIAlertAction: grayed out, and neither a tap nor a screen reader's FIRE runs it or closes the sheet
    @FxTest
    public void disabledActionIgnoresTaps() throws Exception {
        var runs = new AtomicInteger();
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var page = FxTestToolkit.runAndWait(() -> new Page("Page", new StackPane()));
        FxTestToolkit.showScene(() -> {
            shell.addTab("Page", Icons.CHECK, page);
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 700);
        var sheet = FxTestToolkit.runAndWait(() -> new ActionSheet(null, null)
                .addAction("Share", runs::incrementAndGet, ActionStyle.DISABLED));
        FxTestToolkit.runAndWait(() -> {
            sheet.setCentered(true);
            sheet.show(shell);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var action = sheet.lookup(".action");
            assertTrue(action.getPseudoClassStates().contains(PseudoClass.getPseudoClass("disabled")));
            action.fireEvent(mouse(action, MouseEvent.MOUSE_PRESSED));
            action.fireEvent(mouse(action, MouseEvent.MOUSE_RELEASED));
            action.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(0, runs.get());
            assertTrue(shell.isSheetShowing());
        });
    }

    @FxTest
    public void clearOfTheShellsSafeArea() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = new Shell();
                shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
                var scene = new Scene(new MobileRoot(shell), 393, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                MobileRoot.of(shell).applyCss();
                MobileRoot.of(shell).layout();
                var sheet = new ActionSheet(null, null).addAction("Share", () -> {
                });
                sheet.setCentered(true);
                sheet.show(shell);
                MobileRoot.of(shell).applyCss();
                assertEquals(16, sheet.snappedBottomInset(), platform.name());
                shell.safeAreaProperty().set(new Insets(59, 0, 34, 0));
                MobileRoot.of(shell).applyCss();
                assertEquals(34, sheet.snappedBottomInset(), platform.name());
            });
        }
    }

    // UIAlertController's action sheet with a sourceView on iOS 27: a popover 240 pt wide
    // pointing at the source, without Cancel and without a dim
    @FxTest
    public void iosFromASourceIsAPopoverAtIt() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, MobileTheme.Animations.OFF);
            var source = source(shell, 300, 120);
            var runs = new AtomicInteger();
            var sheet = new ActionSheet("Title", "Message").addAction("Share", runs::incrementAndGet);
            sheet.show(source);
            layOut(shell);
            assertFalse(shell.isSheetShowing(), "no sheet");
            var popover = popover(shell);
            assertSame(sheet, popover.getContent());
            assertEquals(Side.TOP, popover.getArrowSide());
            assertEquals(240, popover.getBubble().getWidth());
            assertEquals(Nodes.getSceneBounds(source).getMaxY() + 13, Nodes.getSceneBounds(popover.getBubble()).getMinY(), 0.5, "below the source");
            var cancel = sheet.lookup(".cancel");
            assertFalse(cancel.isVisible(), "no Cancel");
            assertFalse(cancel.isManaged(), "no Cancel");

            var action = sheet.lookup(".action");
            FakeTouch.tap(action);
            assertEquals(1, runs.get());
            assertNull(popover.getParent(), "closed");

            sheet.show(source);
            layOut(shell);
            assertTrue(MobileRoot.of(shell).back());
            assertNull(popover(shell), "back closes it");
            assertEquals(1, runs.get());
        });
    }

    // the popover as measured on iOS 27: alpha and scale on spring(0.345, 0.80) out of the arrow's tip at the source,
    // back into it on spring(0.373, 0.85)
    @FxTest
    public void iosFromASourceGrowsOutOfItsArrow() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, MobileTheme.Animations.FULL);
            var source = source(shell, 300, 120);
            new ActionSheet("Title", "Message").addAction("Share", () -> {
            }).show(source);
            // placed by the pulse's layout
            FxTestToolkit.runLayoutPulse(shell.getScene());
            var popover = popover(shell);
            var bubble = popover.getBubble();
            double tipX = Nodes.getSceneBounds(source).getCenterX();
            double tipY = Nodes.getSceneBounds(source).getMaxY();
            var in = (SpringTransition) popover.current;
            assertEquals(0, popover.getOpacity());
            SpringTransitions.interpolate(in, 1);
            var shownAt = Nodes.getSceneBounds(bubble);
            assertEquals(240, shownAt.getWidth());

            double shown = 1 + new Spring(0.345, 0.80).computeDisplacement(-1, 0, 0.1);
            SpringTransitions.interpolate(in, 0.1 / in.getCycleDuration().toSeconds());
            assertEquals(shown, popover.getOpacity(), 1E-9, "the alpha");
            assertGrown(shownAt, tipX, tipY, shown, Nodes.getSceneBounds(bubble));
            SpringTransitions.interpolate(in, 1);

            popover.hide();
            var out = (SpringTransition) popover.current;
            double left = new Spring(0.373, 0.85).computeDisplacement(1, 0, 0.1);
            SpringTransitions.interpolate(out, 0.1 / out.getCycleDuration().toSeconds());
            assertEquals(left, popover.getOpacity(), 1E-9, "the alpha leaves");
            assertGrown(shownAt, tipX, tipY, left, Nodes.getSceneBounds(bubble));
            assertNotNull(popover.getParent(), "until it has shrunk");
        });
    }

    // UIAlertController's action sheet without a source on iOS 27: the alert's spring(0.275, 1.0) for the dim, the
    // alpha and the zoom from 1.2, no slide, and the dim and the alpha on the way out
    @FxTest
    public void iosWithoutASourceZoomsAsTheAlert() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.IOS, MobileTheme.Animations.FULL);
            var sheet = new ActionSheet("Title", "Message").addAction("Share", () -> {
            });
            sheet.setCentered(true);
            sheet.show(shell);
            var modal = ModalSheet.of(sheet);
            var card = modal.lookup(".sheet-scroll");
            var scrim = modal.lookup(".scrim");
            double shown = 1 + new Spring(0.275, 1.0).computeDisplacement(-1, 0, 0.1);

            var in = (SpringTransition) modal.motion;
            assertEquals(1.2, card.getScaleX());
            assertEquals(0, card.getOpacity());
            assertEquals(0, scrim.getOpacity());
            SpringTransitions.interpolate(in, 0.1 / in.getCycleDuration().toSeconds());
            assertEquals(shown, card.getOpacity(), 1E-9, "the alpha");
            assertEquals(shown, scrim.getOpacity(), 1E-9, "the dim");
            assertEquals(1.2 - 0.2 * shown, card.getScaleX(), 1E-9, "the zoom");
            assertEquals(card.getScaleX(), card.getScaleY());
            assertEquals(0, card.getTranslateY(), "no slide");
            SpringTransitions.interpolate(in, 1);
            assertEquals(1, card.getScaleX());

            shell.hideSheets();
            var out = (SpringTransition) modal.motion;
            SpringTransitions.interpolate(out, 0.1 / out.getCycleDuration().toSeconds());
            assertEquals(1 - shown, card.getOpacity(), 1E-9, "the alpha leaves");
            assertEquals(1 - shown, scrim.getOpacity(), 1E-9, "the dim leaves");
            assertEquals(1, card.getScaleX(), "no zoom on the way out");
            assertEquals(0, card.getTranslateY(), "no slide on the way out");
        });
    }

    // Reduce Motion on iOS 27 left the alpha alone on the same springs, also with Prefer Cross-Fade Transitions
    @FxTest
    public void iosReducedOnlyFades() {
        for (var level : new MobileTheme.Animations[]{MobileTheme.Animations.REDUCED, MobileTheme.Animations.CROSS_FADE}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(MobileOs.IOS, level);
                var source = source(shell, 300, 120);
                new ActionSheet("Title", null).addAction("Share", () -> {
                }).show(source);
                FxTestToolkit.runLayoutPulse(shell.getScene());
                var popover = popover(shell);
                var in = (SpringTransition) popover.current;
                SpringTransitions.interpolate(in, 0.1 / in.getCycleDuration().toSeconds());
                assertEquals(1 + new Spring(0.345, 0.80).computeDisplacement(-1, 0, 0.1), popover.getOpacity(), 1E-9, level + " the alpha");
                assertEquals(240, Nodes.getSceneBounds(popover.getBubble()).getWidth(), level + " at its size");
                popover.hide();
                var out = (SpringTransition) popover.current;
                SpringTransitions.interpolate(out, 0.1 / out.getCycleDuration().toSeconds());
                assertEquals(240, Nodes.getSceneBounds(popover.getBubble()).getWidth(), level + " at its size on the way out");

                var sheet = new ActionSheet("Title", null).addAction("Share", () -> {
                });
                sheet.setCentered(true);
                sheet.show(shell);
                var modal = ModalSheet.of(sheet);
                var card = modal.lookup(".sheet-scroll");
                var fade = (SpringTransition) modal.motion;
                SpringTransitions.interpolate(fade, 0.1 / fade.getCycleDuration().toSeconds());
                assertEquals(1 + new Spring(0.275, 1.0).computeDisplacement(-1, 0, 0.1), card.getOpacity(), 1E-9, level + " the alpha");
                assertEquals(1, card.getScaleX(), level + " no zoom");
                assertEquals(0, card.getTranslateY(), level + " no slide");
            });
        }
    }

    // Compose's modal bottom sheet from a source and without one alike, coming up from the bottom
    @FxTest
    public void androidBottomSheetEitherWay() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID, MobileTheme.Animations.FULL);
            var source = source(shell, 300, 120);
            for (boolean fromSource : new boolean[]{true, false}) {
                var sheet = new ActionSheet("Title", null).addAction("Share", () -> {
                });
                if (fromSource) {
                    sheet.show(source);
                } else {
                    sheet.setCentered(true);
                    sheet.show(shell);
                }
                String how = fromSource ? "from a source" : "without one";
                assertTrue(shell.isSheetShowing(), how);
                assertNull(popover(shell), how);
                var modal = ModalSheet.of(sheet);
                assertTrue(modal.motion instanceof SpringTransition, how + " Compose's spring with the default scheme");
                assertTrue(modal.lookup(".sheet-scroll").getTranslateY() > 0, how + " comes up");
                FxTestToolkit.waitForIdle();
                layOut(shell);
                assertEquals(852, sceneY(sheet) + sheet.getHeight(), how + " at the bottom");
                assertEquals(393, sheet.lookup(".body").getLayoutBounds().getWidth(), how);
                shell.hideSheets();
                FxTestToolkit.waitForIdle();
            }
        });
    }

    // out of the tip: each edge of the shown bubble moved toward the tip by the scale
    private static void assertGrown(Bounds shownAt, double tipX, double tipY, double scale, Bounds at) {
        assertEquals(240 * scale, at.getWidth(), 1E-4, "the scale");
        assertEquals(shownAt.getHeight() * scale, at.getHeight(), 1E-4, "the scale");
        assertEquals(tipX + (shownAt.getMinX() - tipX) * scale, at.getMinX(), 1.5, "out of the arrow's tip");
        assertEquals(tipY + (shownAt.getMinY() - tipY) * scale, at.getMinY(), 1.5, "out of the arrow's tip");
    }

    private static Shell shell(MobileOs platform, MobileTheme.Animations animations) {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, new Page("Page", new StackPane()));
        var scene = new Scene(new MobileRoot(shell), 393, 852);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        MotionScenes.setAnimations(scene, animations);
        layOut(shell);
        return shell;
    }

    private static void layOut(Shell shell) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
    }

    // a 40 x 40 button centered at x, y
    private static Region source(Shell shell, double x, double y) {
        var source = new Region();
        source.setManaged(false);
        source.resizeRelocate(x - 20, y - 20, 40, 40);
        shell.getChildren().add(source);
        layOut(shell);
        return source;
    }

    private static Popover popover(Shell shell) {
        return (Popover) MobileRoot.of(shell).lookup(".scene-popover");
    }

    private static List<String> texts(ActionSheet sheet) {
        return sheet.lookupAll(".action").stream().map(node -> ((Label) node).getText()).toList();
    }


    private static double sceneX(Node node) {
        return Nodes.getSceneBounds(node).getMinX();
    }

    private static double sceneY(Node node) {
        return Nodes.getSceneBounds(node).getMinY();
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

package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.function.Executable;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The overlays of the library on the layers of the root. Each one is on the layer for its type, and none are in the
 * shell. Covers closing with back, Escape, and navigation, the focus and the keyboard before and after an overlay,
 * lists inside a sheet, how Android sheets slide and dismiss, stacked sheets, and the error if there is no root.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class RootOverlaysTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void eachOverlayOnItsLayer() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell();
                var root = root(platform, shell);
                var anchor = shell.getCurrentPage().getTopAppBar();

                shell.showSheet(new BottomSheet("Sheet"));
                var side = new SideSheet("Filters", new Label("Content"));
                side.show(shell);
                var dialog = new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL);
                dialog.show(shell, result -> {
                });
                var popover = new Popover(new Label("Content"));
                popover.show(anchor);
                var snackbar = new Snackbar("Deleted");
                snackbar.show(shell);
                layOut(root);

                assertEquals(1, shell.getChildrenUnmodifiable().size(), platform + " only the frame in the shell");
                var sheets = overlays(root, Layer.SHEET);
                assertEquals(2, sheets.size(), platform + " " + sheets);
                assertInstanceOf(ModalSheet.class, sheets.get(0), platform.name());
                assertSame(side, sheets.get(1), platform.name());
                assertEquals(List.of(dialog), overlays(root, Layer.DIALOG), platform.name());
                assertEquals(List.of(popover), overlays(root, Layer.POPOVER), platform.name());
                assertEquals(List.of(snackbar), overlays(root, Layer.SNACKBAR), platform.name());
                assertTrue(overlays(root, Layer.MENU).isEmpty() && overlays(root, Layer.TOOLTIP).isEmpty(), platform.name());
                for (Node overlay : root.getOverlays()) {
                    assertEquals(WIDTH, ((Region) overlay).getWidth(), platform + " fills the root: " + overlay);
                    assertEquals(HEIGHT, ((Region) overlay).getHeight(), platform + " fills the root: " + overlay);
                }
            });
        }
    }

    // Overlays close in the reverse order of showing, whatever their layer is. A dialog that was opened from a popover
    // closes before the popover.
    @FxTest
    public void backClosesWhatWasShownLast() {
        for (boolean dialogLast : new boolean[]{true, false}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell();
                var root = root(MobileOs.ANDROID, shell);
                var results = new ArrayList<ButtonType>();
                var popover = new Popover(new Label("Content"));
                var dialog = new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL);
                String order = dialogLast ? "the dialog after the popover" : "the popover after the dialog";
                if (dialogLast) {
                    popover.show(shell.getCurrentPage().getTopAppBar());
                    dialog.show(shell, results::add);
                } else {
                    dialog.show(shell, results::add);
                    popover.show(shell.getCurrentPage().getTopAppBar());
                }
                layOut(root);
                assertEquals(List.of(popover), overlays(root, Layer.POPOVER), order + ": a bubble on its layer, drawn above the dialog's");
                assertEquals(List.of(dialog), overlays(root, Layer.DIALOG), order);

                assertTrue(root.back(), order);
                assertEquals(dialogLast, popover.isShowing(), order + ": the popover after the first back");
                assertEquals(dialogLast ? List.of(ButtonType.CANCEL) : List.of(), results, order + ": the dialog after the first back");
                assertTrue(root.back(), order);
                assertFalse(popover.isShowing(), order);
                assertEquals(List.of(ButtonType.CANCEL), results, order);
                assertFalse(root.back(), order + ": none left");
            });
        }
    }

    @FxTest
    public void backClosesFromTheTopDown() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            var root = root(MobileOs.ANDROID, shell);
            var results = new ArrayList<ButtonType>();
            shell.showSheet(new BottomSheet("Sheet"));
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL).show(shell, results::add);
            var popover = new Popover(new Label("Content"));
            popover.show(shell.getCurrentPage().getTopAppBar());
            var snackbar = new Snackbar("Deleted");
            snackbar.show(shell);
            layOut(root);

            assertTrue(shell.back());
            assertFalse(popover.isShowing(), "the popover first");
            assertEquals(List.of(), results);
            assertTrue(root.back(), "the root's own back");
            assertEquals(List.of(ButtonType.CANCEL), results, "then the dialog");
            assertTrue(side.isShowing());
            assertTrue(shell.back());
            assertFalse(side.isShowing(), "then the side sheet, which came after the sheet");
            assertTrue(shell.isSheetShowing());
            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing(), "then the sheet");
            assertFalse(root.back(), "the snackbar takes no back");
            assertNotNull(snackbar.getParent());
            assertFalse(shell.back(), "nor a page to pop");
        });
    }

    @FxTest
    public void sheetsShowAndCloseThemselves() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            root(MobileOs.ANDROID, shell);
            var sheet = new BottomSheet("Sheet");
            assertFalse(sheet.isShowing());
            sheet.show(shell);
            assertTrue(sheet.isShowing());
            assertTrue(shell.isSheetShowing(), "through the shell");
            sheet.hide();
            assertFalse(sheet.isShowing());
            assertFalse(shell.isSheetShowing());

            var actions = new ActionSheet("Arm", null).addAction("Share", () -> {
            });
            actions.setCentered(true);
            actions.show(shell);
            assertTrue(actions.isShowing());
            actions.hide();
            assertFalse(actions.isShowing());
        });
    }

    @FxTest
    public void navigationLeavesTheDialog() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            var root = root(MobileOs.ANDROID, shell);
            shell.showSheet(new BottomSheet("Sheet"));
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(shell);
            var dialog = new SceneDialog("Delete?", null, ButtonType.OK);
            dialog.show(shell, result -> {
            });
            var popover = new Popover(new Label("Content"));
            popover.show(shell.getCurrentPage().getTopAppBar());
            var snackbar = new Snackbar("Deleted");
            snackbar.show(shell);

            shell.push(page("Pushed"));
            assertFalse(shell.isSheetShowing());
            assertFalse(side.isShowing());
            assertFalse(popover.isShowing());
            assertEquals(List.of(dialog), overlays(root, Layer.DIALOG), "stays through a navigation");
            assertEquals(List.of(snackbar), overlays(root, Layer.SNACKBAR));
        });
    }

    // A drawer without a shell takes the Android rows from its stylesheet. They are as wide as their icon and label,
    // like in the modal rail, and the badge is at the icon.
    @FxTest
    public void androidDrawerWithoutAShell() {
        FxTestToolkit.runAndWait(() -> {
            var root = root(MobileOs.ANDROID, new StackPane());
            var drawer = new NavigationDrawer("App");
            drawer.addItem("First", Icons.CHECK, () -> {
            });
            drawer.addItem("Second", Icons.REFRESH, () -> {
            }).setBadge("3");
            drawer.show(root.getContent());
            layOut(root);
            var first = (Region) drawer.lookup("#drawer-first");
            assertEquals(first.prefWidth(-1), first.getWidth(), "hugs its icon and label");
            assertTrue(Nodes.getSceneBounds(first).getMaxX() < Nodes.getSceneBounds(drawer.getPanel()).getMaxX(), "short of the panel's edge");
            var second = drawer.lookup("#drawer-second");
            var count = Nodes.getSceneBounds(second.lookup(".badge-count"));
            assertEquals(Nodes.getSceneBounds(second.lookup(".icon")).getMaxX() - 12, count.getMinX(), 0.01, "the badge at the icon");
        });
    }

    @FxTest
    public void escapeClosesWithoutAShell() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            var passed = new ArrayList<KeyEvent>();
            root.getScene().addEventHandler(KeyEvent.KEY_RELEASED, passed::add);
            var actions = new ActionSheet("Arm", null).addAction("Share", () -> {
            });
            actions.setCentered(true);
            actions.show(content);
            new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL).show(content, result -> {
            });
            assertEquals(1, overlays(root, Layer.SHEET).size());
            assertEquals(1, overlays(root, Layer.DIALOG).size());

            escape(root.getScene());
            assertTrue(overlays(root, Layer.DIALOG).isEmpty(), "the dialog first");
            assertEquals(1, overlays(root, Layer.SHEET).size());
            escape(root.getScene());
            assertTrue(overlays(root, Layer.SHEET).isEmpty(), "then the sheet");
            assertEquals(0, passed.size(), "an Escape that closed an overlay is used up");
            escape(root.getScene());
            assertEquals(1, passed.size(), "one that closed nothing goes on");
        });
    }

    @FxTest
    public void sheetsTakeTheFocusAndGiveItBack() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var first = new TextField("First");
                var field = new TextField("Name");
                var content = new VBox(first, field);
                var root = root(platform, content);
                var scene = root.getScene();

                field.requestFocus();
                var sheet = ModalSheet.show(content, new BottomSheet("Sheet"), null);
                assertSame(sheet, scene.getFocusOwner(), platform + " off the field, whose keyboard would stay up");
                sheet.hide();
                assertNull(sheet.getParent(), platform.name());
                assertSame(field, scene.getFocusOwner(), platform + " back after the sheet");

                // a sheet over another gives it back to the one below
                var below = ModalSheet.show(content, new BottomSheet("First"), null);
                var second = ModalSheet.show(content, new BottomSheet("Second"), null);
                assertNotNull(below.getParent(), platform.name());
                assertSame(second, scene.getFocusOwner(), platform.name());
                second.hide();
                assertSame(below, scene.getFocusOwner(), platform + " back to the sheet below");
                below.hide();
                assertSame(field, scene.getFocusOwner(), platform + " back after the second of two");

                // A sheet over one that is still closing gets the focus from it directly. The field must not get the
                // focus in between, since that would open the keyboard.
                var leaving = ModalSheet.show(content, new BottomSheet("First"), null);
                scene.getPreferences().setReducedMotion(false);
                leaving.hide();
                assertNotNull(leaving.getParent(), platform + " still closing");
                var owners = new ArrayList<Node>();
                ChangeListener<Node> watch = (obs, old, owner) -> owners.add(owner);
                scene.focusOwnerProperty().addListener(watch);
                var following = ModalSheet.show(content, new BottomSheet("Second"), null);
                assertNotNull(leaving.getParent(), platform + " keeps leaving underneath");
                leaving.finishMotion();
                following.finishMotion();
                scene.focusOwnerProperty().removeListener(watch);
                scene.getPreferences().setReducedMotion(true);
                assertNull(leaving.getParent(), platform.name());
                assertFalse(owners.contains(field), platform + " " + owners);
                assertSame(following, scene.getFocusOwner(), platform.name());
                following.hide();
                assertSame(field, scene.getFocusOwner(), platform + " back after the one that followed a closing one");

                var side = new SideSheet("Filters", new Label("Content"));
                side.show(content);
                assertSame(side, scene.getFocusOwner(), platform + " off the field");
                side.hide();
                assertNull(side.getParent(), platform.name());
                assertSame(field, scene.getFocusOwner(), platform + " back after the side sheet");

                // Without a default button the pane of the dialog takes the focus. On Android the field keeps it under
                // an alert.
                var dialog = new SceneDialog("Saved", null, ButtonType.CLOSE);
                dialog.show(content, result -> {
                });
                assertSame(platform.isAndroid() ? field : dialog.getDialogPane(), scene.getFocusOwner(), platform.name());
                dialog.hide();
                assertSame(field, scene.getFocusOwner(), platform + " back after the dialog");

                // if nothing had the focus before, the root takes it
                root.requestFocus();
                var unfocused = ModalSheet.show(content, new BottomSheet("Sheet"), null);
                unfocused.hide();
                assertSame(root, scene.getFocusOwner(), platform + " not the scene's first field");
            });
        }
    }

    // On Android the keyboard stays closed after a sheet until the next tap on the field, so only the focus comes back.
    // On iOS a field that had the keyboard gets it back as well, through the hook that the app sets for the platform
    // library.
    @FxTest
    public void androidGivesTheFocusBackWithoutTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Name");
                var content = new VBox(new TextField("First"), field);
                var root = root(platform, content);
                var scene = root.getScene();
                var withKeyboard = new ArrayList<Node>();
                SystemServices.setOnShowKeyboard(node -> {
                    withKeyboard.add(node);
                    node.requestFocus();
                });
                try {
                    field.requestFocus();
                    ModalSheet.show(content, new BottomSheet("Sheet"), null).hide();
                    assertSame(field, scene.getFocusOwner(), platform + " back after the sheet");
                    var side = new SideSheet("Filters", new Label("Content"));
                    side.show(content);
                    side.hide();
                    assertSame(field, scene.getFocusOwner(), platform + " back after the side sheet");
                    var dialog = new SceneDialog("Saved", null, ButtonType.CLOSE);
                    dialog.show(content, result -> {
                    });
                    dialog.hide();
                    assertSame(field, scene.getFocusOwner(), platform + " back after the dialog");
                    assertEquals(platform.isAndroid() ? List.of() : List.of(field, field, field), withKeyboard,
                            platform + " sheet, side sheet and alert, Android's alert left it with the field");

                    // a field that had the focus without the keyboard only gets the focus back
                    withKeyboard.clear();
                    SystemServices.setSystemKeyboardOwner(new SimpleObjectProperty<>());
                    ModalSheet.show(content, new BottomSheet("Sheet"), null).hide();
                    assertSame(field, scene.getFocusOwner(), platform + " back after the sheet without the keyboard");
                    assertEquals(List.of(), withKeyboard, platform + " without the keyboard");
                } finally {
                    SystemServices.setOnShowKeyboard(null);
                    SystemServices.setSystemKeyboardOwner(null);
                }
            });
        }
    }

    // A MaterialAlertDialog without a field leaves the IME open over a focused field before, while, and after it shows
    // (seen on Android 13), so the focus never leaves the field. A dialog with a field takes the focus, and so
    // does every alert in UIKit, where the field has the keyboard again after OK.
    @FxTest
    public void androidAlertWithoutAFieldLeavesTheKeyboard() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean android = platform.isAndroid();
                var field = new TextField("Ada Lovelace");
                var content = new VBox(new TextField("First"), field);
                var root = root(platform, content);
                var scene = root.getScene();
                var withKeyboard = new ArrayList<Node>();
                SystemServices.setOnShowKeyboard(node -> {
                    withKeyboard.add(node);
                    node.requestFocus();
                });
                var owners = new ArrayList<Node>();
                ChangeListener<Node> watch = (obs, old, owner) -> owners.add(owner);
                try {
                    field.requestFocus();
                    field.positionCaret(3);
                    root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                    scene.focusOwnerProperty().addListener(watch);

                    var results = new ArrayList<ButtonType>();
                    var alert = new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL);
                    alert.show(content, results::add);
                    layOut(root);
                    var ok = alert.getDialogPane().lookupButton(ButtonType.OK);
                    assertSame(android ? field : ok, scene.getFocusOwner(), platform + " while the alert shows");
                    assertTrue(Nodes.getSceneBounds(alert.getDialogPane()).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard");
                    press(scene, ok);
                    assertEquals(List.of(ButtonType.OK), results, platform.name());
                    assertNull(alert.getParent(), platform.name());
                    assertSame(field, scene.getFocusOwner(), platform + " after OK");
                    assertEquals(3, field.getCaretPosition(), platform + " caret after OK");
                    assertEquals(android ? List.of() : List.of(ok, root, field), owners, platform + " focus owners");
                    assertEquals(android ? List.of() : List.of(field), withKeyboard, platform + " hook after an alert");
                    assertFalse(ok.isFocusTraversable(), platform + " button as the theme has it");

                    // a tap on the scrim and back leave the focus there as well
                    if (android) {
                        alert.show(content, results::add);
                        layOut(root);
                        press(scene, alert.getChildren().getFirst(), 10);
                        assertNull(alert.getParent(), "canceled from the scrim");
                        alert.show(content, results::add);
                        assertTrue(root.back());
                        assertEquals(List.of(ButtonType.OK, ButtonType.CANCEL, ButtonType.CANCEL), results);
                        assertEquals(List.of(), owners, "focus owners");
                    }

                    // A dialog with a field always takes the focus. On iOS it goes to the field, as in
                    // UIAlertController.
                    owners.clear();
                    var pane = new DialogPane();
                    var dialogField = new TextField();
                    pane.setContent(dialogField);
                    pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                    var dialog = new SceneDialog(pane);
                    dialog.show(content, results::add);
                    layOut(root);
                    var dialogOk = pane.lookupButton(ButtonType.OK);
                    assertSame(android ? dialogOk : dialogField, scene.getFocusOwner(), platform + " while the dialog with a field shows");
                    assertSame(field, dialog.focusReturn.getFocusBefore(), platform.name());
                    press(scene, dialogOk);
                    assertSame(field, scene.getFocusOwner(), platform + " back after the dialog with a field");
                    assertEquals(android ? List.of() : List.of(field, dialogField, field), withKeyboard,
                            platform + " hook after a dialog with a field");
                } finally {
                    scene.focusOwnerProperty().removeListener(watch);
                    SystemServices.setOnShowKeyboard(null);
                }
            });
        }
    }

    // A text field that gets the focus other than by a touch selects all of its text (seen on Android 13). If a sheet,
    // a side sheet, or a dialog gives the focus back, the caret stays where it was.
    @FxTest
    public void returnedFocusKeepsTheCaret() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada Lovelace");
                var content = new VBox(new TextField("First"), field);
                var root = root(platform, content);
                var scene = root.getScene();
                field.requestFocus();
                field.positionCaret(3);
                ModalSheet.show(content, new BottomSheet("Sheet"), null).hide();
                assertSame(field, scene.getFocusOwner(), platform + " back after the sheet");
                assertEquals(3, field.getCaretPosition(), platform + " caret after the sheet");
                assertEquals(0, field.getSelection().getLength(), platform + " nothing selected after the sheet");
                var side = new SideSheet("Filters", new Label("Content"));
                side.show(content);
                side.hide();
                assertEquals(3, field.getCaretPosition(), platform + " caret after the side sheet");
                assertEquals(0, field.getSelection().getLength(), platform + " nothing selected after the side sheet");
                var dialog = new SceneDialog("Saved", null, ButtonType.CLOSE);
                dialog.show(content, result -> {
                });
                dialog.hide();
                assertEquals(3, field.getCaretPosition(), platform + " caret after the dialog");
                assertEquals(0, field.getSelection().getLength(), platform + " nothing selected after the dialog");
            });
        }
    }

    // the list of a sheet, which is not below the shell, bounces past the end and back
    @FxTest
    public void sheetsListBouncesBackToItsEnd() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            var root = root(MobileOs.IOS, shell);
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            shell.showSheet(rows);
            layOut(root);
            var scroll = (ScrollPane) root.lookup(".sheet-scroll");
            scroll.setVvalue(1);
            layOut(root);
            var rest = Nodes.getSceneBounds(rows);
            assertTrue(rest.getHeight() > scroll.getHeight(), "the sheet scrolls");

            root.getScene().getPreferences().setReducedMotion(false);
            var row = rows.getChildren().get(35);
            double y = Nodes.getSceneBounds(row).getCenterY();
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            for (int i = 1; i <= 10; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y - 10 * i);
            }
            fire(row, MouseEvent.MOUSE_RELEASED, y - 100);
            var bounce = ((FingerScroller) scroll.getProperties().get(Scrolling.class)).bounce;
            assertEquals(Animation.Status.RUNNING, bounce.getStatus(), "past its end");
            assertTrue(Nodes.getSceneBounds(rows).getMinY() < rest.getMinY(), "past its end at " + Nodes.getSceneBounds(rows));

            FxTestToolkit.waitForIdle();
            assertEquals(Animation.Status.STOPPED, bounce.getStatus());
            assertEquals(rest, Nodes.getSceneBounds(rows), "back at its end");
        });
    }

    // e.g. an app that keeps the BottomSheet and shows it inline later
    @FxTest
    public void keptBottomSheetsListBouncesInline() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            var bottomSheet = new BottomSheet("Sheet").addScrollArea(rows);
            var list = bottomSheet.getScrollArea();
            ModalSheet.show(content, bottomSheet, null).hide();
            content.getChildren().add(bottomSheet);
            layOut(root);
            var rest = Nodes.getSceneBounds(rows);

            root.getScene().getPreferences().setReducedMotion(false);
            var row = rows.getChildren().get(2);
            double y = Nodes.getSceneBounds(row).getCenterY();
            fire(row, MouseEvent.MOUSE_PRESSED, y);
            for (int i = 1; i <= 10; i++) {
                fire(row, MouseEvent.MOUSE_DRAGGED, y + 10 * i);
            }
            assertTrue(Nodes.getSceneBounds(rows).getMinY() > rest.getMinY(), "past its top at " + Nodes.getSceneBounds(rows));
            fire(row, MouseEvent.MOUSE_RELEASED, y + 100);
            ((FingerScroller) list.getProperties().get(Scrolling.class)).bounce.stop();
        });
    }

    // The sheet used to count wrapped lines as a single line, so it was too short and the end of the list was below it
    // (sampler intros on the phones).
    @FxTest
    public void sheetsListOfWrappedLinesFitsTheSheet() {
        FxTestToolkit.runAndWait(() -> {
            var content = new StackPane();
            var root = root(MobileOs.IOS, content);
            var text = new Label("A wrapped line ".repeat(60));
            text.setWrapText(true);
            var bottomSheet = new BottomSheet("Sheet").addScrollArea(new VBox(text));
            ModalSheet.show(content, bottomSheet, null);
            layOut(root);
            var list = bottomSheet.getScrollArea();
            assertTrue(text.getHeight() > 3 * text.getFont().getSize(), "wrapped");
            assertTrue(text.getHeight() <= list.getViewportBounds().getHeight(), "all of it in the sheet: " + text.getHeight()
                    + " in " + list.getViewportBounds().getHeight());
        });
    }

    @FxTest
    public void sheetStaysAboveTheKeyboardWithoutAShell() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var sheet = ModalSheet.show(content, new BottomSheet("Sheet").addMessage("Message"), null);
                layOut(root);
                var scroll = sheet.lookup(".sheet-scroll");
                // a form sheet's card in the middle on iOS
                double bottom = platform.isIos() ? (HEIGHT + scroll.getLayoutBounds().getHeight()) / 2 : HEIGHT;
                assertEquals(bottom, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, platform + " in its place");

                root.setKeyboardOverlap(KEYBOARD, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                layOut(root);
                assertTrue(Nodes.getSceneBounds(scroll).getMaxY() <= HEIGHT - KEYBOARD, platform + " above the keyboard at " + Nodes.getSceneBounds(scroll));
                assertEquals(HEIGHT, sheet.getHeight(), platform + " the scrim's node keeps the root's height");

                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(root.getScene());
                layOut(root);
                assertEquals(bottom, Nodes.getSceneBounds(scroll).getMaxY(), 0.5, platform + " back down");
            });
        }
    }

    @FxTest
    public void snackbarFillsItsLayerAndOnlyItsBarTakesAPress() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var snackbar = new Snackbar("Deleted");
                snackbar.show(content);
                layOut(root);
                var bar = snackbar.getBar();
                assertEquals(HEIGHT, snackbar.getHeight(), platform.name());
                assertTrue(bar.getHeight() > 0 && bar.getHeight() < 100, platform + " the bar at its own height: " + bar.getHeight());
                if (platform.isAndroid()) {
                    assertTrue(Nodes.getSceneBounds(bar).getMinY() > HEIGHT / 2, platform + " at the bottom");
                } else {
                    assertTrue(Nodes.getSceneBounds(bar).getMaxY() < HEIGHT / 2, platform + " at the top");
                }
                assertFalse(snackbar.contains(WIDTH / 2, HEIGHT / 2), platform + " a press beside the bar goes through");
                assertTrue(bar.contains(bar.getWidth() / 2, bar.getHeight() / 2), platform.name());
            });
        }
    }

    // an overlay in the scene can't fall back to a window like a menu can, also not from a StackPane or a shell
    @FxTest
    public void eachThrowsWithoutARoot() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            shell.setDrawer(new NavigationDrawer("App"));
            var button = new Button("Open");
            var host = new StackPane(shell, button);
            var scene = new Scene(host, WIDTH, HEIGHT);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);

            var shows = new LinkedHashMap<String, Executable>();
            shows.put("sheet", () -> ModalSheet.show(host, new BottomSheet("Sheet"), null));
            shows.put("the shell's sheet", () -> shell.showSheet(new BottomSheet("Sheet")));
            shows.put("action sheet", () -> {
                var actions = new ActionSheet("Arm", null);
                actions.setCentered(true);
                actions.show(shell);
            });
            shows.put("side sheet", () -> new SideSheet("Filters", new Label("Content")).show(host));
            shows.put("the shell's drawer", shell::showDrawer);
            shows.put("dialog", () -> new SceneDialog("Delete?", null, ButtonType.OK).show(host, result -> {
            }));
            shows.put("an app's Alert", () -> SceneDialog.show(shell, new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), null));
            shows.put("popover", () -> new Popover(new Label("Content")).show(button));
            shows.put("snackbar", () -> new Snackbar("Deleted").show(button));
            shows.forEach((kind, show) -> {
                var thrown = assertThrows(IllegalStateException.class, show, kind);
                assertTrue(thrown.getMessage().startsWith("No MobileRoot above"), kind + ": " + thrown.getMessage());
                assertTrue(thrown.getMessage().contains("new Scene(new MobileRoot("), kind + " says what to do: " + thrown.getMessage());
            });
            assertEquals(List.of(shell, button), host.getChildren(), "none was shown");
            assertEquals(1, shell.getChildrenUnmodifiable().size(), "nor in the shell");
            assertFalse(shell.isSheetShowing());
        });
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for a
    // view outside of the window.
    @FxTest
    public void sideSheetFromANodeInNoSceneShowsNothing() {
        FxTestToolkit.runAndWait(() -> {
            var side = new SideSheet("Filters", new Label("Content"));
            side.show(new StackPane());
            assertFalse(side.isShowing());
            assertFalse(side.showingProperty().get());
            assertNull(side.getParent());
        });
    }

    // An Android sheet of 400 px that is dragged down. With the spring schemes it closes like ModalBottomSheet in
    // Compose, and with the Views scheme like BottomSheetBehavior.
    @FxTest
    public void androidSheetClosesAfterADragAsTheScheme() {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            assertTrue(dismisses(scheme, 10, 125, 400), scheme + ": a fling");
            assertFalse(dismisses(scheme, 390, -125, 400), scheme + ": a fling back up");
            assertTrue(dismisses(scheme, 56, 100, 400), scheme + ": a slow finger past 56 dp");
            assertFalse(dismisses(scheme, 55, 100, 400), scheme + ": short of it");
            assertTrue(dismisses(scheme, 350, -100, 400), scheme + ": a slow finger back up within 56 dp of the end");
            assertFalse(dismisses(scheme, 340, -100, 400), scheme + ": farther up");
            assertTrue(dismisses(scheme, 201, 0, 400), scheme + ": at rest, the nearer end");
            assertFalse(dismisses(scheme, 199, 0, 400), scheme.name());
        }
        var views = MobileTheme.AndroidMotion.VIEWS;
        assertTrue(dismisses(views, 201, 0, 400), "half of it");
        assertFalse(dismisses(views, 199, 400, 400), "short of half, too slow");
        assertTrue(dismisses(views, 101, 1000, 400), "a fast finger half of it 0.1 s ahead");
        assertFalse(dismisses(views, 99, 1000, 400), "short of it");
        assertFalse(dismisses(views, 300, -50, 400), "on its way up");
    }

    // With the spring schemes the sheet slides like ModalBottomSheet in Compose. It comes in from the bottom edge on
    // DefaultSpatial without a fade, and leaves on FastEffects, or on DefaultSpatial after a drag. The Views scheme
    // keeps the window animation of BottomSheetDialog.
    @FxTest
    public void androidSheetSlidesAsTheScheme() {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            FxTestToolkit.runAndWait(() -> {
                var content = new StackPane();
                var root = root(MobileOs.ANDROID, content);
                MotionScenes.setAndroidMotion(root.getScene(), scheme);
                root.getScene().getPreferences().setReducedMotion(false);
                var sheet = ModalSheet.show(content, new BottomSheet("Sheet").addMessage("Message"), null);
                var scroll = sheet.lookup(".sheet-scroll");
                boolean compose = scheme != MobileTheme.AndroidMotion.VIEWS;
                assertEquals(compose, sheet.motion instanceof SpringTransition, scheme + " in on a spring");
                assertEquals(compose ? 1 : 0, scroll.getOpacity(), scheme + " fades in only with the Views scheme");
                assertEquals(0, sheet.lookup(".scrim").getOpacity(), scheme.name());
                if (compose) {
                    assertTrue(scroll.getTranslateY() >= scroll.prefHeight(-1) - 1, scheme + " from below the screen: " + scroll.getTranslateY());
                }
                sheet.finishMotion();
                layOut(root);

                sheet.hide();
                assertEquals(compose, sheet.motion instanceof SpringTransition, scheme + " out on a spring");
                assertEquals(1, scroll.getOpacity(), scheme.name());
                sheet.finishMotion();
                assertNull(sheet.getParent(), scheme + " gone");

                var dragged = ModalSheet.show(content, new BottomSheet("Sheet").addMessage("Message"), null);
                dragged.finishMotion();
                layOut(root);
                var pane = (ScrollPane) dragged.lookup(".sheet-scroll");
                var nanos = new long[]{1};
                ((FingerScroller) pane.getProperties().get(Scrolling.class)).nanoTime = () -> nanos[0];
                double y = Nodes.getSceneBounds(pane).getMinY() + 20;
                fire(pane, MouseEvent.MOUSE_PRESSED, y);
                for (int i = 1; i <= 6; i++) {
                    nanos[0] += 16_000_000;
                    fire(pane, MouseEvent.MOUSE_DRAGGED, y + 30 * i);
                }
                fire(pane, MouseEvent.MOUSE_RELEASED, y + 180);
                assertFalse(dragged.isShowing(), scheme + " flung away");
                assertEquals(compose, dragged.motion instanceof SpringTransition, scheme + " flung on a spring");
                dragged.finishMotion();
            });
        }
    }

    // As in UIKit and Compose, a sheet that is shown from a sheet comes up on top with a separate scrim. The lower
    // sheet stays as it is, and back or a tap on the scrim only closes the top one.
    @FxTest
    public void sheetOverAShownOneStacks() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell();
                shell.safeAreaProperty().set(new Insets(59, 0, 0, 0));
                var root = root(platform, shell);
                var scene = root.getScene();
                scene.getPreferences().setReducedMotion(false);
                var closed = new ArrayList<String>();
                var first = new BottomSheet("Settings").addMessage("Message")
                        .addAction(Icons.CHECK, "One", () -> closed.add("One"))
                        .addAction(Icons.CHECK, "Two", () -> closed.add("Two"))
                        .addAction(Icons.CHECK, "Three", () -> closed.add("Three"));
                shell.showSheet(first, () -> closed.add("Settings"));
                var lower = ModalSheet.of(first);
                lower.finishMotion();
                layOut(root);
                var lowerScroll = (Region) lower.lookup(".sheet-scroll");
                double translate = lowerScroll.getTranslateY();
                double height = lowerScroll.getHeight();

                var second = new BottomSheet("Rate").addMessage("Message").setDetents(BottomSheet.Detent.MEDIUM);
                shell.showSheet(second, () -> closed.add("Rate"));
                var upper = ModalSheet.of(second);
                assertNotNull(upper.motion, platform + " comes up as it does alone");
                assertEquals(0, upper.lookup(".scrim").getOpacity(), platform + " its own scrim from nothing");
                upper.finishMotion();
                layOut(root);
                assertEquals(List.of(lower, upper), overlays(root, Layer.SHEET), platform + " on top");
                assertEquals(List.of(), closed, platform + " the lower one stays");
                assertTrue(lower.isShowing() && shell.isSheetShowing(), platform.name());
                assertNull(lower.motion, platform + " unmoved");
                assertEquals(translate, lowerScroll.getTranslateY(), platform.name());
                assertEquals(height, lowerScroll.getHeight(), platform.name());
                assertEquals(1, upper.lookup(".scrim").getOpacity(), platform + " dims the lower one");
                assertSame(upper, scene.getFocusOwner(), platform.name());
                double lowerTop = Nodes.getSceneBounds(lowerScroll).getMinY();
                assertTrue(Nodes.getSceneBounds(upper.lookup(".sheet-scroll")).getMinY() > lowerTop + 20, platform + " shorter than the lower one");

                // the top scrim takes the press on the lower sheet
                press(scene, lowerScroll, lowerTop + 10);
                assertFalse(upper.isShowing(), platform + " the scrim's tap closes the top one");
                upper.finishMotion();
                assertEquals(List.of("Rate"), closed, platform + " only its onClose");
                assertEquals(List.of(lower), overlays(root, Layer.SHEET), platform.name());
                assertTrue(lower.isShowing() && shell.isSheetShowing(), platform.name());
                assertNull(lower.motion, platform + " no entrance");
                assertEquals(translate, lowerScroll.getTranslateY(), platform.name());
                assertSame(lower, scene.getFocusOwner(), platform + " the focus back where it was");

                // back also closes only the top one
                var third = new BottomSheet("Rate").addMessage("Message");
                shell.showSheet(third, () -> closed.add("Rate again"));
                ModalSheet.of(third).finishMotion();
                assertTrue(shell.back(), platform.name());
                assertFalse(third.isShowing(), platform + " back closes the top one");
                ModalSheet.of(third).finishMotion();
                assertTrue(lower.isShowing(), platform.name());
                assertNull(lower.motion, platform + " no entrance after back");

                // the lower one takes presses again
                layOut(root);
                press(scene, lower.lookup(".scrim"), 10);
                assertFalse(lower.isShowing(), platform + " its own scrim's tap");
                lower.finishMotion();
                assertEquals(List.of("Rate", "Rate again", "Settings"), closed, platform + " onClose per sheet");
                assertFalse(shell.isSheetShowing(), platform.name());
                assertTrue(overlays(root, Layer.SHEET).isEmpty(), platform.name());
            });
        }
    }

    @FxTest
    public void navigationClosesStackedSheets() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell();
                var root = root(platform, shell);
                var closed = new ArrayList<String>();
                shell.showSheet(new BottomSheet("Settings"), () -> closed.add("Settings"));
                shell.showSheet(new BottomSheet("Rate"), () -> closed.add("Rate"));
                assertEquals(2, overlays(root, Layer.SHEET).size(), platform.name());

                shell.push(page("Pushed"));
                assertEquals(List.of("Settings", "Rate"), closed, platform + " both");
                assertFalse(shell.isSheetShowing(), platform.name());
                assertTrue(overlays(root, Layer.SHEET).isEmpty(), platform.name());

                shell.showSheet(new BottomSheet("Settings"), () -> closed.add("Settings"));
                shell.showSheet(new BottomSheet("Rate"), () -> closed.add("Rate"));
                shell.hideSheets();
                assertEquals(List.of("Settings", "Rate", "Rate", "Settings"), closed, platform + " the shell's hide, from the top");
                assertFalse(shell.isSheetShowing(), platform.name());
                assertTrue(overlays(root, Layer.SHEET).isEmpty(), platform.name());
            });
        }
    }

    @FxTest
    public void androidSheetsFlingSlowsDownAboveHidden() {
        assertEquals(1000, ModalSheet.dampenFling(1000, 125), "outside the zone");
        assertEquals(-1000, ModalSheet.dampenFling(-1000, 10), "up");
        assertEquals(250, ModalSheet.dampenFling(1000, 62.5), 1e-9, "a quarter at half the zone");
        assertEquals(125, ModalSheet.dampenFling(1000, 10), 1e-9, "a fling stays one");
        assertEquals(25, ModalSheet.dampenFling(100, 62.5), 1e-9, "a slow finger");
    }

    // a sheet that rests only at its whole height
    private static boolean dismisses(MobileTheme.AndroidMotion scheme, double down, double pixelsPerSecond, double height) {
        return ModalSheet.computeSettleOffset(scheme, new double[]{0}, height, down, pixelsPerSecond) == height;
    }

    private static List<Node> overlays(MobileRoot root, Layer layer) {
        return List.copyOf(root.getLayer(layer).getChildrenUnmodifiable());
    }

    private static Shell shell() {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page("First"));
        return shell;
    }

    private static Page page(String title) {
        var content = new StackPane();
        return new Page(title, content);
    }

    // under reduced motion, so an overlay is there and gone at once
    private static MobileRoot root(MobileOs platform, Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        layOut(root);
        return root;
    }

    private static void layOut(MobileRoot root) {
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        // the chrome that changed with the width class
        root.applyCss();
        root.layout();
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static void press(Scene scene, Node node) {
        press(scene, node, Nodes.getSceneBounds(node).getCenterY());
    }

    // a tap on the node at y in the scene, which picks the node as from a touch
    private static void press(Scene scene, Node node, double y) {
        FakeTouch.tap(scene, Nodes.getSceneBounds(node).getCenterX(), y);
    }

    // as the keyboard sends it, to the focus owner or the scene
    private static void escape(Scene scene) {
        var target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

    // a tablet, where a popover is a bubble
    private static final double WIDTH = 700;
    private static final double HEIGHT = 800;
    private static final double KEYBOARD = 300;

}

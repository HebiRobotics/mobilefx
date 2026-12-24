package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A Dialog or Alert that SceneDialog shows in the scene still behaves like one in a window. It closes with its
 * converted result, and back and the scrim on Android use its cancel button. It stays open if a filter or the close
 * request of the app refuses, and afterwards its pane can be shown in a window again.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SceneDialogAdapterTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // the windows of the dialogs that were shown the stock way
    @AfterEach
    public void hideDialogs() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow
                        || window instanceof Stage stage && (stage.getOwner() != null || stage.getModality() != Modality.NONE))
                .forEach(Window::hide));
    }

    @FxTest
    public void buttonsGiveTheConvertedResult() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<String>();
            var hidden = new ArrayList<DialogEvent>();
            var dialog = new Dialog<String>();
            dialog.setHeaderText("Rename");
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialog.setResultConverter(type -> type == ButtonType.OK ? "renamed" : null);
            dialog.setOnHidden(hidden::add);

            var shown = SceneDialog.show(shell, dialog, results::add);
            assertNotNull(shown.getParent());
            assertSame(dialog.getDialogPane(), shown.getDialogPane());
            assertSame(shown, dialog.getDialogPane().getParent());
            assertFalse(dialog.isShowing(), "no window");
            fire(dialog, ButtonType.OK);
            assertEquals(List.of("renamed"), results);
            assertEquals("renamed", dialog.getResult());
            assertEquals(1, hidden.size());
            assertNull(shown.getParent());

            // the same Dialog again
            var again = SceneDialog.show(shell, dialog, results::add);
            assertSame(again, dialog.getDialogPane().getParent());
            fire(dialog, ButtonType.CANCEL);
            assertEquals(Arrays.asList("renamed", null), results);
            assertEquals(2, hidden.size());
            assertNull(again.getParent());
        });
    }

    // the handlers of the app run before and after the show, same as with a stock Dialog
    @FxTest
    public void showingAndShownHandlersRun() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var events = new ArrayList<String>();
            var dialog = new Dialog<ButtonType>();
            dialog.getDialogPane().getButtonTypes().add(ButtonType.OK);
            // the SceneDialog around the pane on its layer
            Supplier<Boolean> inScene = () -> dialog.getDialogPane().getParent().getParent() != null;
            dialog.setOnShowing(event -> events.add("showing " + inScene.get()));
            dialog.setOnShown(event -> events.add("shown " + inScene.get()));

            SceneDialog.show(shell, dialog, null);
            assertEquals(List.of("showing false", "shown true"), events);
            fire(dialog, ButtonType.OK);
            assertEquals(2, events.size(), "not again on the close");
        });
    }

    @FxTest
    public void noShowingOrShownWithoutARoot() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var events = new ArrayList<String>();
            var dialog = new Dialog<ButtonType>();
            dialog.getDialogPane().getButtonTypes().add(ButtonType.OK);
            dialog.setOnShowing(event -> events.add("showing"));
            dialog.setOnShown(event -> events.add("shown"));

            SceneDialog.show(new StackPane(), dialog, null);
            assertEquals(List.of(), events);
        });
    }

    @FxTest
    public void backAndScrimTakeTheCancelButton() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var shell = shell(platform);
                var results = new ArrayList<ButtonType>();
                var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);

                var shown = SceneDialog.show(shell, dialog, results::add);
                assertTrue(shell.back());
                assertEquals(List.of(ButtonType.CANCEL), results);
                assertEquals(ButtonType.CANCEL, dialog.getResult());
                assertNull(shown.getParent());

                shown = SceneDialog.show(shell, dialog, results::add);
                tapScrim(shell, shown);
                assertEquals(platform.isAndroid(), shown.getParent() == null, platform.name());
                assertEquals(platform.isAndroid() ? 2 : 1, results.size(), platform.name());
                assertEquals(ButtonType.CANCEL, results.get(results.size() - 1));
            });
        }
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            // JavaFX counts No as a cancel button
            SceneDialog.show(shell, new Alert(Alert.AlertType.CONFIRMATION, "Save?", ButtonType.YES, ButtonType.NO), results::add);
            assertTrue(shell.back());
            assertEquals(List.of(ButtonType.NO), results);
        });
    }

    @FxTest
    public void backAfterAnEarlierResult() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            SceneDialog.show(shell, dialog, results::add);
            fire(dialog, ButtonType.OK);
            SceneDialog.show(shell, dialog, results::add);
            assertTrue(shell.back());
            assertEquals(List.of(ButtonType.OK, ButtonType.CANCEL), results, "not the result of before");

            // a dialog without a cancel button still stays open
            var apply = dialog(ButtonType.YES, ButtonType.APPLY);
            SceneDialog.show(shell, apply, results::add);
            fire(apply, ButtonType.APPLY);
            var shown = SceneDialog.show(shell, apply, results::add);
            assertTrue(shell.back(), "consumed");
            assertNotNull(shown.getParent(), "stays");
            fire(apply, ButtonType.YES);
            assertEquals(List.of(ButtonType.OK, ButtonType.CANCEL, ButtonType.APPLY, ButtonType.YES), results);
        });
    }

    @FxTest
    public void staysWithoutCancelButton() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            var dialog = dialog(ButtonType.YES, ButtonType.APPLY);

            var shown = SceneDialog.show(shell, dialog, results::add);
            assertTrue(shell.back(), "consumed");
            tapScrim(shell, shown);
            shown.hide();
            assertNotNull(shown.getParent(), "stays");
            assertNull(dialog.getResult());
            assertEquals(List.of(), results);
            fire(dialog, ButtonType.APPLY);
            assertEquals(List.of(ButtonType.APPLY), results);
            assertNull(shown.getParent());

            // a dialog with a cancel button that the app made not cancelable
            var kept = dialog(ButtonType.OK, ButtonType.CANCEL);
            shown = SceneDialog.show(shell, kept, results::add);
            shown.setCancelable(false);
            assertTrue(shell.back(), "consumed");
            tapScrim(shell, shown);
            assertNotNull(shown.getParent(), "stays");
            assertNull(kept.getResult());
            fire(kept, ButtonType.OK);
            assertEquals(List.of(ButtonType.APPLY, ButtonType.OK), results);

            // a dialog with a single button closes without a result, as it does in a window
            var single = dialog(ButtonType.OK);
            shown = SceneDialog.show(shell, single, results::add);
            assertTrue(shell.back());
            assertNull(shown.getParent());
            assertEquals(Arrays.asList(ButtonType.APPLY, ButtonType.OK, null), results);
        });
    }

    @FxTest
    public void staysWhereTheAppRefuses() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            var hidden = new ArrayList<DialogEvent>();
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            dialog.setOnHidden(hidden::add);
            var valid = new boolean[1];
            // validates the input the same way as in a stock Dialog
            dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, event -> {
                if (!valid[0]) {
                    event.consume();
                }
            });

            var shown = SceneDialog.show(shell, dialog, results::add);
            fire(dialog, ButtonType.OK);
            assertNotNull(shown.getParent(), "stays");
            assertNull(dialog.getResult());
            valid[0] = true;

            dialog.setOnCloseRequest(Event::consume);
            fire(dialog, ButtonType.OK);
            assertNotNull(shown.getParent(), "stays");
            assertTrue(shell.back(), "consumed");
            tapScrim(shell, shown);
            assertNotNull(shown.getParent(), "stays");
            assertSame(shown, dialog.getDialogPane().getParent());
            assertEquals(List.of(), results);
            assertEquals(List.of(), hidden);

            dialog.setOnCloseRequest(null);
            fire(dialog, ButtonType.OK);
            assertNull(shown.getParent());
            assertEquals(List.of(ButtonType.OK), results);
            assertEquals(1, hidden.size());
        });
    }

    @FxTest
    public void givesThePaneBack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            var pane = dialog.getDialogPane();
            var cancel = (Button) pane.lookupButton(ButtonType.CANCEL);
            var own = pane.getScene();

            SceneDialog.show(shell, dialog, results::add);
            assertNotSame(pane, own.getRoot(), "out of the Dialog's scene");
            assertSame(shell.getScene(), pane.getScene());
            assertFalse(cancel.isCancelButton(), "Escape comes through back");
            fire(dialog, ButtonType.OK);
            assertNull(pane.getParent());
            assertNull(pane.getScene());
            assertTrue(cancel.isCancelButton());

            // shown in a window again, as before
            dialog.show();
            assertTrue(dialog.isShowing());
            assertSame(pane, pane.getScene().getRoot());
            assertNotSame(shell.getScene(), pane.getScene());
            fire(dialog, ButtonType.CANCEL);
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertEquals(List.of(ButtonType.OK), results, "the window's result is the Dialog's");

            // shown in the scene again after the window
            var shown = SceneDialog.show(shell, dialog, results::add);
            assertSame(shown, pane.getParent());
            fire(dialog, ButtonType.OK);
            assertEquals(List.of(ButtonType.OK, ButtonType.OK), results);
            assertNull(pane.getParent());
        });
    }

    @FxTest
    public void givesThePaneBackAfterTheFade() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new MobileRoot(shell));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 700);
        var results = new ArrayList<ButtonType>();
        var dialog = FxTestToolkit.runAndWait(() -> dialog(ButtonType.OK, ButtonType.CANCEL));
        var pane = FxTestToolkit.runAndWait(dialog::getDialogPane);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(Motion.isAnimated(shell));
            var shown = SceneDialog.show(shell, dialog, results::add);
            fire(dialog, ButtonType.OK);
            assertNotNull(shown.getParent(), "fades out");
            assertSame(shown, pane.getParent());
            assertSame(shell.getScene(), pane.getScene(), "the Dialog's close left it in the scene");
            assertEquals(List.of(), results);
            assertTrue(shell.back(), "back still reaches it");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !results.isEmpty()));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of(ButtonType.OK), results);
            assertNull(pane.getParent());
            assertEquals(1, pane.getOpacity(), "as it came");
            assertEquals(1, pane.getScaleX());
        });
    }

    @FxTest
    public void nodeInNoSceneGivesThePaneBack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            var pane = dialog.getDialogPane();
            var shown = SceneDialog.show(new Shell(), dialog, results::add);
            assertNull(shown.getParent());
            assertNull(pane.getParent());
            assertEquals(Arrays.asList((ButtonType) null), results);
        });
    }

    @FxTest
    public void anotherDialogReplacesIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell(MobileOs.ANDROID);
            var results = new ArrayList<ButtonType>();
            var hidden = new ArrayList<DialogEvent>();
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            dialog.setOnHidden(hidden::add);
            var pane = dialog.getDialogPane();

            var shown = SceneDialog.show(shell, dialog, results::add);
            new SceneDialog(null, "Saved", ButtonType.OK).show(shell, result -> {
            });
            assertNull(shown.getParent());
            assertEquals(Arrays.asList((ButtonType) null), results);
            assertNull(pane.getParent());
            assertEquals(List.of(), hidden, "the Dialog did not close");
        });
    }

    private static Shell shell(MobileOs platform) {
        var shell = new Shell();
        var scene = new Scene(new MobileRoot(shell), 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // closes at once
        scene.getPreferences().setReducedMotion(true);
        return shell;
    }

    private static Dialog<ButtonType> dialog(ButtonType... buttons) {
        var dialog = new Dialog<ButtonType>();
        dialog.setHeaderText("A dialog");
        dialog.setContentText("Its content, with the buttons below.");
        dialog.getDialogPane().getButtonTypes().addAll(buttons);
        return dialog;
    }

    private static void fire(Dialog<?> dialog, ButtonType type) {
        ((Button) dialog.getDialogPane().lookupButton(type)).fire();
    }

    private static void tapScrim(Shell shell, SceneDialog dialog) {
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
        var scrim = dialog.lookup(".scrim");
        scrim.fireEvent(SceneDialogTest.mouse(scrim, MouseEvent.MOUSE_PRESSED));
        scrim.fireEvent(SceneDialogTest.mouse(scrim, MouseEvent.MOUSE_RELEASED));
    }

}

package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.layout.StackPane;
import javafx.stage.Modality;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Back closes the window of a stock Dialog or Alert with its cancel button, also one that was shown
 * before, after what is open inside it and the topmost first, stays in the app with one that has no
 * cancel button, and leaves the popups of the window and its other stages as they were
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class DialogBackTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    // all but the stage the scenes are shown on
    @AfterEach
    public void hideDialogs() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow
                        || window instanceof Stage stage && (stage.getOwner() != null || stage.getModality() != Modality.NONE))
                .forEach(Window::hide));
    }

    @Test
    public void closesADialogWithItsCancelButton() throws Exception {
        var window = show(new StackPane());
        FxPlatform.runAndWait(() -> {
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            dialog.initOwner(window);
            dialog.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertFalse(MobileTheme.hidePopup(window), "nothing left, the app leaves");
        });
    }

    @Test
    public void closesADialogShownAgainWithItsCancelButton() throws Exception {
        var window = show(new StackPane());
        FxPlatform.runAndWait(() -> {
            // its close button would close it with the result that it still has from before
            var dialog = dialog(ButtonType.YES, ButtonType.NO, ButtonType.CANCEL);
            dialog.initOwner(window);
            dialog.show();
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.YES)).fire();
            assertEquals(ButtonType.YES, dialog.getResult());
            dialog.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult(), "not the earlier Yes, and Cancel before No");
            dialog.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(dialog.isShowing(), "after a Cancel");
            assertEquals(ButtonType.CANCEL, dialog.getResult());

            // the result of its converter
            var renamed = new Dialog<String>();
            renamed.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            renamed.setResultConverter(type -> type == ButtonType.OK ? "renamed" : null);
            renamed.initOwner(window);
            renamed.show();
            ((Button) renamed.getDialogPane().lookupButton(ButtonType.OK)).fire();
            assertEquals("renamed", renamed.getResult());
            renamed.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(renamed.isShowing());
            assertNull(renamed.getResult());

            // one without a cancel button stays as before, also with a result
            var applied = dialog(ButtonType.YES, ButtonType.APPLY);
            applied.initOwner(window);
            applied.show();
            ((Button) applied.getDialogPane().lookupButton(ButtonType.APPLY)).fire();
            applied.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertTrue(applied.isShowing());
            assertEquals(ButtonType.APPLY, applied.getResult());

            // and one whose close request the app refuses
            var refused = dialog(ButtonType.OK, ButtonType.CANCEL);
            refused.initOwner(applied.getDialogPane().getScene().getWindow());
            refused.setOnCloseRequest(Event::consume);
            refused.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertTrue(refused.isShowing());
        });
    }

    @Test
    public void staysWithADialogWithoutCancelButton() throws Exception {
        var window = show(new StackPane());
        FxPlatform.runAndWait(() -> {
            // ButtonType.NO would count as a cancel button
            var dialog = dialog(ButtonType.YES, ButtonType.APPLY);
            dialog.initOwner(window);
            dialog.show();
            assertTrue(MobileTheme.hidePopup(window), "the app stays in front");
            assertTrue(dialog.isShowing());
            assertNull(dialog.getResult());
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.APPLY)).fire();
            assertFalse(dialog.isShowing());
            assertFalse(MobileTheme.hidePopup(window));
        });
    }

    @Test
    public void closesWhatIsOpenInsideTheDialogFirst() throws Exception {
        var window = show(new StackPane());
        var combo = FxPlatform.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var dialog = FxPlatform.runAndWait(() -> {
            var created = dialog(ButtonType.OK, ButtonType.CANCEL);
            created.getDialogPane().setContent(combo);
            created.initOwner(window);
            created.show();
            return created;
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(combo::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(combo.isShowing());
            assertTrue(dialog.isShowing(), "its list went first");
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
        });
    }

    @Test
    public void closesAlertsWithoutOwnerTheTopmostFirst() throws Exception {
        var window = show(new StackPane());
        FxPlatform.runAndWait(() -> {
            var first = new Alert(Alert.AlertType.CONFIRMATION, "First");
            var second = new Alert(Alert.AlertType.CONFIRMATION, "Second");
            first.show();
            second.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(second.isShowing());
            assertTrue(first.isShowing());
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(first.isShowing());
            assertEquals(ButtonType.CANCEL, first.getResult());
            assertFalse(MobileTheme.hidePopup(window));
        });
    }

    @Test
    public void closesADialogOverADialogFirst() throws Exception {
        var window = show(new StackPane());
        FxPlatform.runAndWait(() -> {
            var outer = dialog(ButtonType.OK, ButtonType.CANCEL);
            outer.initOwner(window);
            outer.show();
            var inner = dialog(ButtonType.OK, ButtonType.CANCEL);
            inner.initOwner(outer.getDialogPane().getScene().getWindow());
            inner.show();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(inner.isShowing());
            assertTrue(outer.isShowing());
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(outer.isShowing());
        });
    }

    @Test
    public void leavesPopupsOfTheWindowAndOtherStagesAsBefore() throws Exception {
        var combo = FxPlatform.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var window = show(new StackPane(combo));
        FxPlatform.runAndWait(combo::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(combo.isShowing());
            assertFalse(MobileTheme.hidePopup(window));

            // a window of the app's own that blocks nothing
            var tool = new Stage();
            tool.initOwner(window);
            tool.setScene(new Scene(new StackPane(), 100, 100));
            tool.show();
            assertFalse(MobileTheme.hidePopup(window));
            assertTrue(tool.isShowing());
            // and none for a window that is not there
            var alert = new Alert(Alert.AlertType.CONFIRMATION, "Alert");
            alert.show();
            assertFalse(MobileTheme.hidePopup(null));
            assertTrue(alert.isShowing());
        });
    }

    @Test
    public void shellClosesTheDialogBeforeThePage() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        var page = FxPlatform.runAndWait(() -> page(new StackPane()));
        FxPlatform.runAndWait(() -> shell.addTab("Root", Icons.CHECK, page(new StackPane())));
        var window = show(shell);
        FxPlatform.runAndWait(() -> shell.push(page));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var dialog = dialog(ButtonType.OK, ButtonType.CANCEL);
            dialog.initOwner(window);
            dialog.show();
            assertTrue(shell.back());
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertSame(page, shell.getCurrentPage(), "the dialog went first");
            assertTrue(shell.back());
            assertNotSame(page, shell.getCurrentPage());
        });
    }

    private static Dialog<ButtonType> dialog(ButtonType... buttons) {
        var dialog = new Dialog<ButtonType>();
        dialog.setHeaderText("A dialog");
        dialog.setContentText("Its content, with the buttons below.");
        dialog.getDialogPane().getButtonTypes().addAll(buttons);
        return dialog;
    }

    private static Window show(Parent root) throws Exception {
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(root);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setReducedMotion(true);
            return created;
        }, 393, 700);
        FxPlatform.waitForEvents();
        return scene.getWindow();
    }

    private static Page page(Node content) {
        return new Page("Page") {
            @Override
            public Node getContent() {
                return content;
            }
        };
    }

}

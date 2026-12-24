package us.hebi.mobilefx.testing;

import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.Menus;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.SceneDialog;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Closes a menu over a dialog, including their exit motions
 *
 * @author Florian Enner
 * @since 15 Dec 2026
 */
public class FxTestToolkitCloseOverlaysTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void closesADialogAndAMenu() throws Exception {
        var button = new Button("Open");
        var content = new StackPane(button);
        var root = new MobileRoot(content);
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 400, 800);
        FxTestToolkit.waitForEvents();
        new SceneDialog("Delete?", null, ButtonType.OK, ButtonType.CANCEL).show(content, result -> {
        });
        Menus.show(new ContextMenu(new MenuItem("Copy")), button, 100, 100);
        FxTestToolkit.waitForEvents();
        assertTrue(root.isOverlayShowing());
        FxTestToolkit.closeOverlays(root);
        assertFalse(root.isOverlayShowing());
        assertEquals(List.of(), Find.allByText(root, "Copy"));
        assertEquals(List.of(), Find.allByText(root, "Delete?"));
    }

    // a progress dialog, a Dialog with several buttons and no cancel button, and one whose close request is consumed.
    // JavaFX keeps the Dialog without a cancel button open.
    @FxTest
    public void closesADialogThatStaysOpenOnBack() throws Exception {
        var content = new StackPane();
        var root = new MobileRoot(content);
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 400, 800);
        FxTestToolkit.waitForEvents();
        var noCancel = new Dialog<ButtonType>();
        noCancel.getDialogPane().getButtonTypes().addAll(ButtonType.YES, ButtonType.APPLY);
        var consumed = new Dialog<ButtonType>();
        consumed.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        consumed.setOnCloseRequest(Event::consume);
        var dialogs = List.<Supplier<SceneDialog>>of(
                () -> SceneDialog.showProgress(content, "Updating"),
                () -> SceneDialog.show(content, noCancel, result -> assertNull(result)),
                () -> SceneDialog.show(content, consumed, result -> assertNull(result)));
        for (int i = 0; i < dialogs.size(); i++) {
            var dialog = dialogs.get(i).get();
            FxTestToolkit.waitForEvents();
            root.back();
            assertTrue(dialog.isShowing(), "stays open on back " + i);
            FxTestToolkit.closeOverlays(root);
            assertFalse(dialog.isShowing(), "dialog " + i);
            assertFalse(root.isOverlayShowing(), "dialog " + i);
        }
    }

}

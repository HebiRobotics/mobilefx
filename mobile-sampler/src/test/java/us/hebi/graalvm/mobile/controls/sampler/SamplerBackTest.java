package us.hebi.graalvm.mobile.controls.sampler;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.Icons;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.Page;
import us.hebi.graalvm.mobile.controls.SceneDialog;
import us.hebi.graalvm.mobile.controls.Shell;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's back in the phone sampler: a page's shell goes back, a page without one closes an open
 * popup or dialog, also one in the scene, and with nothing open the app leaves
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SamplerBackTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @Test
    public void closesThePopupOfAPageWithoutShell() throws Exception {
        var combo = FxPlatform.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var page = FxPlatform.runAndWait(() -> new StackPane(new VBox(combo)));
        show(page);
        FxPlatform.runAndWait(combo::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertTrue(Sampler.back(page));
            assertFalse(combo.isShowing(), "told by its onAutoHide");
            assertFalse(Sampler.back(page), "nothing left, the app leaves");
        });
    }

    // the phone sampler's area is the root of its pages, where a ChoiceBox's menu shows in the scene
    @Test
    public void closesTheSceneMenuOfAPageWithoutShell() throws Exception {
        var choice = FxPlatform.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var area = FxPlatform.runAndWait(() -> new MobileRoot(new VBox(choice)));
        show(new StackPane(area));
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(choice.isShowing());
            assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), "in the scene");
            assertTrue(Sampler.back(area));
            assertFalse(choice.isShowing());
            assertFalse(Sampler.back(area), "nothing left, the app leaves");
        });
    }

    @Test
    public void closesTheDialogOfAPageWithoutShell() throws Exception {
        var page = FxPlatform.runAndWait(() -> new StackPane());
        show(page);
        FxPlatform.runAndWait(() -> {
            var dialog = new Dialog<ButtonType>();
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialog.initOwner(page.getScene().getWindow());
            dialog.show();
            assertTrue(Sampler.back(page));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertFalse(Sampler.back(page), "nothing left, the app leaves");
        });
    }

    @Test
    public void cancelsTheAlertInTheSceneOfAPageWithoutShell() throws Exception {
        // a root of its own, as the Overlays page's sample
        var host = FxPlatform.runAndWait(() -> new MobileRoot());
        var first = FxPlatform.runAndWait(() -> new TextField());
        var opener = FxPlatform.runAndWait(() -> new Button("Delete"));
        var page = FxPlatform.runAndWait(() -> new StackPane(new VBox(first, opener, host)));
        show(page);
        FxPlatform.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            opener.requestFocus();
            SceneDialog.show(new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), host, results::add);
            assertNotSame(opener, page.getScene().getFocusOwner(), "in the alert");
            assertTrue(Sampler.back(page));
            assertEquals(List.of(ButtonType.CANCEL), results);
            assertNull(host.lookup(".scene-dialog"));
            assertFalse(Sampler.back(page), "nothing left, the app leaves");
        });
        FxPlatform.waitForEvents();
        assertSame(opener, FxPlatform.runAndWait(() -> page.getScene().getFocusOwner()), "the focus is back, not on the page's first field");
    }

    @Test
    public void shellGoesBack() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        var detail = FxPlatform.runAndWait(() -> page(new Label("Detail")));
        var page = FxPlatform.runAndWait(() -> {
            shell.addTab("Root", Icons.CHECK, page(new Label("Root")));
            return new StackPane(shell);
        });
        show(page);
        FxPlatform.runAndWait(() -> {
            shell.push(detail);
            assertTrue(Sampler.back(page));
            assertNotSame(detail, shell.getCurrentPage(), "popped");
            assertFalse(Sampler.back(page), "at the first tab's root");
        });
    }

    // the phone sampler's bar is on the area's root, above a page whose shell has a root of its own
    @Test
    public void closesTheBarsMenuBeforeTheShellGoesBack() throws Exception {
        var choice = FxPlatform.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var shell = FxPlatform.runAndWait(Shell::new);
        var detail = FxPlatform.runAndWait(() -> page(new Label("Detail")));
        var area = FxPlatform.runAndWait(() -> {
            shell.addTab("Root", Icons.CHECK, page(new Label("Root")));
            return new MobileRoot(new VBox(choice, new MobileRoot(shell)));
        });
        show(new StackPane(area));
        FxPlatform.runAndWait(() -> shell.push(detail));
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(choice.isShowing());
            assertTrue(Sampler.back(area));
            assertFalse(choice.isShowing(), "the bar's menu first");
            assertSame(detail, shell.getCurrentPage());
            assertTrue(Sampler.back(area));
            assertNotSame(detail, shell.getCurrentPage(), "then the shell");
        });
    }

    private static void show(StackPane page) throws Exception {
        FxPlatform.showScene(() -> {
            var scene = new Scene(page);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return scene;
        }, 393, 700);
        // after the show, a theme that another test class installed sets the scene's preference when it shows
        FxPlatform.runAndWait(() -> page.getScene().getPreferences().setReducedMotion(true));
        FxPlatform.waitForEvents();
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

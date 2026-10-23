package us.hebi.mobile.ui.sampler;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.Icons;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.Page;
import us.hebi.mobile.ui.controls.SceneDialog;
import us.hebi.mobile.ui.controls.Shell;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's back in the phone sampler: an open popup or dialog closes, also one in the scene, then the
 * sampler's shell takes the page off, and with nothing left the app leaves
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
            assertTrue(Sampler.systemBack(page));
            assertFalse(combo.isShowing(), "told by its onAutoHide");
            assertFalse(Sampler.systemBack(page), "nothing left, the app leaves");
        });
    }

    // the sampler's root is the root of its pages, where a ChoiceBox's menu shows in the scene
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
            assertTrue(Sampler.systemBack(area));
            assertFalse(choice.isShowing());
            assertFalse(Sampler.systemBack(area), "nothing left, the app leaves");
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
            assertTrue(Sampler.systemBack(page));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertFalse(Sampler.systemBack(page), "nothing left, the app leaves");
        });
    }

    // on the sampler's root, as the Overlays page's button opens it
    @Test
    public void cancelsTheAlertInTheSceneOfAPageWithoutShell() throws Exception {
        var first = FxPlatform.runAndWait(() -> new TextField());
        var opener = FxPlatform.runAndWait(() -> new Button("Delete"));
        var area = FxPlatform.runAndWait(() -> new MobileRoot(new VBox(first, opener)));
        show(new StackPane(area));
        FxPlatform.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            opener.requestFocus();
            SceneDialog.show(new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), opener, results::add);
            assertNotSame(opener, area.getScene().getFocusOwner(), "in the alert");
            assertTrue(Sampler.systemBack(area));
            assertEquals(List.of(ButtonType.CANCEL), results);
            assertNull(area.lookup(".scene-dialog"));
            assertFalse(Sampler.systemBack(area), "nothing left, the app leaves");
        });
        FxPlatform.waitForEvents();
        assertSame(opener, FxPlatform.runAndWait(() -> area.getScene().getFocusOwner()), "the focus is back, not on the page's first field");
    }

    // its dialogs on roots of their own are samples on the page, which back leaves as they are (S20 round df1d783)
    @Test
    public void leavesTheOverlaysPagesSamples() throws Exception {
        var root = CatalogTest.startSampler(393, 700);
        var split = CatalogTest.split(root);
        CatalogTest.open(split, "Overlays");
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var page = split.getDetail().getContent();
            int samples = page.lookupAll(".scene-dialog").size();
            assertTrue(samples > 0, "with its samples");
            assertTrue(Sampler.systemBack(root));
            assertSame(split, ((Shell) root.getContent()).getCurrentPage(), "the page goes");
            assertEquals(samples, page.lookupAll(".scene-dialog").size(), "the samples stay");
            assertFalse(Sampler.systemBack(root), "then the app leaves");
        });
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
            assertTrue(Sampler.systemBack(page));
            assertNotSame(detail, shell.getCurrentPage(), "popped");
            assertFalse(Sampler.systemBack(page), "at the first tab's root");
        });
    }

    // a page's menu shows on the sampler's root, above the page that the sampler's shell pushed
    @Test
    public void closesThePagesMenuBeforeTheShellGoesBack() throws Exception {
        var root = CatalogTest.startSampler(393, 700);
        var split = CatalogTest.split(root);
        var shell = (Shell) root.getContent();
        CatalogTest.open(split, "Menus");
        FxPlatform.waitForEvents();
        var menu = FxPlatform.runAndWait(() -> (MenuButton) split.getDetail().getContent().lookup(".menu-button"));
        FxPlatform.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
        FxPlatform.runAndWait(menu::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var detail = split.getDetail();
            assertTrue(menu.isShowing());
            assertTrue(Sampler.systemBack(root));
            assertFalse(menu.isShowing(), "the page's menu first");
            assertSame(detail, shell.getCurrentPage());
            assertTrue(Sampler.systemBack(root));
            assertSame(split, shell.getCurrentPage(), "then the shell");
            assertFalse(Sampler.systemBack(root), "then the app leaves");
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

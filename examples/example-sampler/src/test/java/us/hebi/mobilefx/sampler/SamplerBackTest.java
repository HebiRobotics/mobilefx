package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android back in the phone sampler. It first closes an open popup or dialog, including one in the scene, and then pops
 * the page of the sampler shell. The app leaves once nothing is left.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SamplerBackTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
        FxTestToolkit.resetTheme();
    }

    @AfterEach
    public void hidePopups() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @Test
    public void closesThePopupOfAPageWithoutShell() throws Exception {
        var combo = FxTestToolkit.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var page = FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(combo)));
        show(new StackPane(page));
        FxTestToolkit.runAndWait(combo::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertTrue(new Sampler().back(page));
            assertFalse(combo.isShowing(), "told by its onAutoHide");
            assertFalse(new Sampler().back(page), "nothing left, the app leaves");
        });
    }

    // The root of the sampler is also the root of its pages. The menu of a ChoiceBox opens there in the scene.
    @Test
    public void closesTheSceneMenuOfAPageWithoutShell() throws Exception {
        var choice = FxTestToolkit.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var area = FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(choice)));
        show(new StackPane(area));
        FxTestToolkit.runAndWait(choice::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(choice.isShowing());
            assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), "in the scene");
            assertTrue(new Sampler().back(area));
            assertFalse(choice.isShowing());
            assertFalse(new Sampler().back(area), "nothing left, the app leaves");
        });
    }

    @Test
    public void closesTheDialogOfAPageWithoutShell() throws Exception {
        var page = FxTestToolkit.runAndWait(() -> new MobileRoot());
        show(new StackPane(page));
        FxTestToolkit.runAndWait(() -> {
            var dialog = new Dialog<ButtonType>();
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialog.initOwner(page.getScene().getWindow());
            dialog.show();
            assertTrue(new Sampler().back(page));
            assertFalse(dialog.isShowing());
            assertEquals(ButtonType.CANCEL, dialog.getResult());
            assertFalse(new Sampler().back(page), "nothing left, the app leaves");
        });
    }

    // on the root of the sampler, as opened by the button on the "Dialogs and snackbars" page
    @Test
    public void cancelsTheAlertInTheSceneOfAPageWithoutShell() throws Exception {
        var first = FxTestToolkit.runAndWait(() -> new TextField());
        var opener = FxTestToolkit.runAndWait(() -> new Button("Delete"));
        var area = FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(first, opener)));
        show(new StackPane(area));
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            opener.requestFocus();
            SceneDialog.show(opener, new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), results::add);
            assertNotSame(opener, area.getScene().getFocusOwner(), "in the alert");
            assertTrue(new Sampler().back(area));
            assertEquals(List.of(ButtonType.CANCEL), results);
            assertNull(area.lookup(".scene-dialog"));
            assertFalse(new Sampler().back(area), "nothing left, the app leaves");
        });
        FxTestToolkit.waitForEvents();
        assertSame(opener, FxTestToolkit.runAndWait(() -> area.getScene().getFocusOwner()), "the focus is back, not on the page's first field");
    }

    // the dialogs on the "Dialog layouts" page are samples with separate roots, and back leaves them as they are
    @Test
    public void leavesTheOverlaysPagesSamples() throws Exception {
        var root = CatalogPageTest.startSampler(393, 700);
        CatalogPageTest.openCheck(root, "Dialog layouts");
        FxTestToolkit.runAndWait(() -> {
            var shell = (Shell) root.getContent();
            var opened = shell.getCurrentPage();
            var page = opened.getContent();
            int samples = page.lookupAll(".scene-dialog").size();
            assertTrue(samples > 0, "with its samples");
            assertTrue(new Sampler().back(root));
            assertNotSame(opened, shell.getCurrentPage(), "the page goes");
            assertEquals(samples, page.lookupAll(".scene-dialog").size(), "the samples stay");
        });
    }

    @Test
    public void shellGoesBack() throws Exception {
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var detail = FxTestToolkit.runAndWait(() -> page(new Label("Detail")));
        var page = FxTestToolkit.runAndWait(() -> {
            shell.addTab("Root", Icons.CHECK, page(new Label("Root")));
            return new MobileRoot(shell);
        });
        show(new StackPane(page));
        FxTestToolkit.runAndWait(() -> {
            shell.push(detail);
            assertTrue(new Sampler().back(page));
            assertNotSame(detail, shell.getCurrentPage(), "popped");
            assertFalse(new Sampler().back(page), "at the first tab's root");
        });
    }

    // Like hidesBottomBarWhenPushed in UIKit. A detail beside the list keeps the bar of the shell.
    @Test
    public void hidesTheTabBarOfAPushedPage() throws Exception {
        var root = CatalogPageTest.startSampler(393, 700);
        var split = CatalogPageTest.components(root);
        var shell = (Shell) root.getContent();
        FxTestToolkit.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
        assertTrue(FxTestToolkit.runAndWait(() -> shell.getCurrentPage().isTabBarVisible()));
        CatalogPageTest.open(split, "Buttons");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertNotSame(split, shell.getCurrentPage());
            assertFalse(shell.getCurrentPage().isTabBarVisible());
            assertFalse(shell.lookup(".tab-bar").isVisible(), "the pushed page hides the bar");
            assertTrue(new Sampler().back(root));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertTrue(shell.lookup(".tab-bar").isVisible(), "back shows it again"));
    }

    @Test
    public void keepsTheTabBarBesideTheDetail() throws Exception {
        var root = CatalogPageTest.startSampler(1024, 700);
        var split = CatalogPageTest.components(root);
        var shell = (Shell) root.getContent();
        CatalogPageTest.open(split, "Buttons");
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertSame(split, shell.getCurrentPage(), "the detail is in the pane");
            assertTrue(split.isTabBarVisible());
            assertTrue(shell.lookup(".tab-bar").isVisible() || shell.lookup(".rail").isVisible(), "the bar or the rail stays");
        });
    }

    // the menu of a page is on the root of the sampler, above the page that the shell of the sampler pushed
    @Test
    public void closesThePagesMenuBeforeTheShellGoesBack() throws Exception {
        var root = CatalogPageTest.startSampler(393, 700);
        var split = CatalogPageTest.components(root);
        var shell = (Shell) root.getContent();
        CatalogPageTest.open(split, "Dialogs and snackbars");
        FxTestToolkit.waitForEvents();
        var menu = FxTestToolkit.runAndWait(() -> (MenuButton) split.getDetail().getContent().lookup(".list-item .menu-button"));
        FxTestToolkit.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
        FxTestToolkit.runAndWait(menu::show);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var detail = split.getDetail();
            assertTrue(menu.isShowing());
            assertTrue(new Sampler().back(root));
            assertFalse(menu.isShowing(), "the page's menu first");
            assertSame(detail, shell.getCurrentPage());
            assertTrue(new Sampler().back(root));
            assertSame(split, shell.getCurrentPage(), "then the shell");
            assertTrue(new Sampler().back(root), "then the first tab");
            assertFalse(new Sampler().back(root), "then the app leaves");
        });
    }

    private static void show(StackPane page) throws Exception {
        FxTestToolkit.showScene(() -> new Scene(page), 393, 700);
        // after the show, because a theme from another test class sets the scene preference when the scene shows
        FxTestToolkit.runAndWait(() -> page.getScene().getPreferences().setReducedMotion(true));
        FxTestToolkit.waitForEvents();
    }

    private static Page page(Node content) {
        return new Page("Page", content);
    }

}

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
import us.hebi.mobilefx.testing.FxTester;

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
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> List.copyOf(Window.getWindows()).forEach(Window::hide));
        FxTester.resetTheme();
    }

    @AfterEach
    public void hidePopups() {
        FxTester.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @Test
    public void closesThePopupOfAPageWithoutShell() throws Exception {
        var combo = FxTester.runAndWait(() -> {
            var created = new ComboBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var page = FxTester.runAndWait(() -> new MobileRoot(new VBox(combo)));
        show(new StackPane(page));
        FxTester.runAndWait(combo::show);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(combo.isShowing());
            assertTrue(new Sampler().back(page));
            assertFalse(combo.isShowing(), "told by its onAutoHide");
            assertFalse(new Sampler().back(page), "nothing left, the app leaves");
        });
    }

    // the sampler's root is the root of its pages, where a ChoiceBox's menu shows in the scene
    @Test
    public void closesTheSceneMenuOfAPageWithoutShell() throws Exception {
        var choice = FxTester.runAndWait(() -> {
            var created = new ChoiceBox<String>();
            created.getItems().addAll("One", "Two");
            return created;
        });
        var area = FxTester.runAndWait(() -> new MobileRoot(new VBox(choice)));
        show(new StackPane(area));
        FxTester.runAndWait(choice::show);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertTrue(choice.isShowing());
            assertTrue(Window.getWindows().stream().noneMatch(window -> window instanceof PopupWindow), "in the scene");
            assertTrue(new Sampler().back(area));
            assertFalse(choice.isShowing());
            assertFalse(new Sampler().back(area), "nothing left, the app leaves");
        });
    }

    @Test
    public void closesTheDialogOfAPageWithoutShell() throws Exception {
        var page = FxTester.runAndWait(() -> new MobileRoot());
        show(new StackPane(page));
        FxTester.runAndWait(() -> {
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

    // on the sampler's root, as the Overlays page's button opens it
    @Test
    public void cancelsTheAlertInTheSceneOfAPageWithoutShell() throws Exception {
        var first = FxTester.runAndWait(() -> new TextField());
        var opener = FxTester.runAndWait(() -> new Button("Delete"));
        var area = FxTester.runAndWait(() -> new MobileRoot(new VBox(first, opener)));
        show(new StackPane(area));
        FxTester.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            opener.requestFocus();
            SceneDialog.show(new Alert(Alert.AlertType.CONFIRMATION, "Delete?"), opener, results::add);
            assertNotSame(opener, area.getScene().getFocusOwner(), "in the alert");
            assertTrue(new Sampler().back(area));
            assertEquals(List.of(ButtonType.CANCEL), results);
            assertNull(area.lookup(".scene-dialog"));
            assertFalse(new Sampler().back(area), "nothing left, the app leaves");
        });
        FxTester.waitForEvents();
        assertSame(opener, FxTester.runAndWait(() -> area.getScene().getFocusOwner()), "the focus is back, not on the page's first field");
    }

    // its dialogs on roots of their own are samples on the page, which back leaves as they are (S20 round df1d783)
    @Test
    public void leavesTheOverlaysPagesSamples() throws Exception {
        var root = CatalogTest.startSampler(393, 700);
        CatalogTest.openCheck(root, "Dialog layouts");
        FxTester.runAndWait(() -> {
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
        var shell = FxTester.runAndWait(() -> new Shell());
        var detail = FxTester.runAndWait(() -> page(new Label("Detail")));
        var page = FxTester.runAndWait(() -> {
            shell.addTab("Root", Icons.CHECK, page(new Label("Root")));
            return new MobileRoot(shell);
        });
        show(new StackPane(page));
        FxTester.runAndWait(() -> {
            shell.push(detail);
            assertTrue(new Sampler().back(page));
            assertNotSame(detail, shell.getCurrentPage(), "popped");
            assertFalse(new Sampler().back(page), "at the first tab's root");
        });
    }

    // UIKit's hidesBottomBarWhenPushed, while the detail beside the list keeps the shell's bar
    @Test
    public void hidesTheTabBarOfAPushedPage() throws Exception {
        var root = CatalogTest.startSampler(393, 700);
        var split = CatalogTest.split(root);
        var shell = (Shell) root.getContent();
        FxTester.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
        assertTrue(FxTester.runAndWait(() -> shell.getCurrentPage().isTabBarVisible()));
        CatalogTest.open(split, "Buttons");
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertNotSame(split, shell.getCurrentPage());
            assertFalse(shell.getCurrentPage().isTabBarVisible());
            assertFalse(shell.lookup(".tab-bar").isVisible(), "the pushed page hides the bar");
            assertTrue(new Sampler().back(root));
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertTrue(shell.lookup(".tab-bar").isVisible(), "back shows it again"));
    }

    @Test
    public void keepsTheTabBarBesideTheDetail() throws Exception {
        var root = CatalogTest.startSampler(1024, 700);
        var split = CatalogTest.split(root);
        var shell = (Shell) root.getContent();
        CatalogTest.open(split, "Buttons");
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertSame(split, shell.getCurrentPage(), "the detail is in the pane");
            assertTrue(split.isTabBarVisible());
            assertTrue(shell.lookup(".tab-bar").isVisible() || shell.lookup(".rail").isVisible(), "the bar or the rail stays");
        });
    }

    // a page's menu shows on the sampler's root, above the page that the sampler's shell pushed
    @Test
    public void closesThePagesMenuBeforeTheShellGoesBack() throws Exception {
        var root = CatalogTest.startSampler(393, 700);
        var split = CatalogTest.split(root);
        var shell = (Shell) root.getContent();
        CatalogTest.open(split, "Dialogs and snackbars");
        FxTester.waitForEvents();
        var menu = FxTester.runAndWait(() -> (MenuButton) split.getDetail().getContent().lookup(".list-item .menu-button"));
        FxTester.runAndWait(() -> root.getScene().getPreferences().setReducedMotion(true));
        FxTester.runAndWait(menu::show);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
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
        FxTester.showScene(() -> new Scene(page), 393, 700);
        // after the show, a theme that another test class installed sets the scene's preference when it shows
        FxTester.runAndWait(() -> page.getScene().getPreferences().setReducedMotion(true));
        FxTester.waitForEvents();
    }

    private static Page page(Node content) {
        return new Page("Page", content);
    }

}

package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Back and Escape hide an open popup of a stock control before they pop the page, the innermost
 * first, close an action sheet before the page, and leave a snackbar alone
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ShellBackTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void popupsBeforeThePage() throws Exception {
        var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
        var choice = FxPlatform.runAndWait(() -> new ChoiceBox<String>());
        var menuButton = FxPlatform.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
        var date = FxPlatform.runAndWait(() -> new DatePicker());
        var target = FxPlatform.runAndWait(() -> new StackPane());
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var page = FxPlatform.runAndWait(() -> page(new VBox(combo, choice, menuButton, date, target)));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            combo.getItems().addAll("One", "Two");
            choice.getItems().addAll("One", "Two");
        });
        for (boolean escape : new boolean[]{false, true}) {
            check(shell, page, "ComboBox", combo::show, combo::isShowing, escape);
            check(shell, page, "ChoiceBox", choice::show, choice::isShowing, escape);
            check(shell, page, "MenuButton", menuButton::show, menuButton::isShowing, escape);
            check(shell, page, "DatePicker", date::show, date::isShowing, escape);
            check(shell, page, "ContextMenu", () -> menu.show(target, 10, 10), menu::isShowing, escape);
        }
    }

    @Test
    public void innermostPopupFirst() throws Exception {
        var target = FxPlatform.runAndWait(() -> new StackPane());
        var page = FxPlatform.runAndWait(() -> page(target));
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var inner = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("Two")));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            menu.show(target, 10, 10);
        });
        FxPlatform.waitForEvents();
        // owned by the menu's popup, as a submenu is
        FxPlatform.runAndWait(() -> inner.show(menu.getScene().getRoot(), 20, 20));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(2, showingPopups());
            escape(shell.getScene());
            assertFalse(inner.isShowing());
            assertTrue(menu.isShowing());
            assertTrue(shell.back());
            assertFalse(menu.isShowing());
            assertSame(page, shell.getCurrentPage());
        });
    }

    @Test
    public void shellOutOfTheSceneLeavesPopupsAlone() throws Exception {
        var page = FxPlatform.runAndWait(() -> page(new StackPane()));
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            menu.show(shell.getScene().getWindow(), 10, 10);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            shell.getScene().setRoot(new StackPane());
            assertTrue(menu.isShowing(), "owned by the window");
            Event.fireEvent(menu.getScene(), new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertSame(page, shell.getCurrentPage());
            menu.hide();
        });
    }

    @Test
    public void actionSheetBeforeThePageSnackbarStays() throws Exception {
        var page = FxPlatform.runAndWait(() -> page(new StackPane()));
        var shell = show();
        FxPlatform.runAndWait(() -> {
            shell.push(page);
            var snackbar = new Snackbar("Saved");
            snackbar.show(shell);
            new ActionSheet(null, null).action("Share", () -> {
            }).show(shell);
            assertTrue(shell.isSheetShowing());

            assertTrue(shell.back());
            assertFalse(shell.isSheetShowing());
            assertSame(page, shell.getCurrentPage(), "the sheet went first");
            assertTrue(shell.back());
            assertNotSame(page, shell.getCurrentPage());
            assertTrue(shell.getChildren().contains(snackbar), "Android's snackbar takes no back");
        });
    }

    // back hides the popup and keeps the page, the next back pops it
    private static void check(Shell shell, Page page, String name, Runnable show, BooleanSupplier showing, boolean escape) {
        String what = name + (escape ? " escape" : " back");
        FxPlatform.runAndWait(() -> shell.push(page));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(showing.getAsBoolean(), what);
            assertEquals(1, showingPopups(), what);
            back(shell, escape);
            assertFalse(showing.getAsBoolean(), what);
            assertEquals(0, showingPopups(), what);
            assertSame(page, shell.getCurrentPage(), what + " keeps the page");
            back(shell, escape);
            assertNotSame(page, shell.getCurrentPage(), what + " pops the page");
        });
        FxPlatform.waitForEvents();
    }

    private static Shell show() throws Exception {
        var shell = FxPlatform.runAndWait(Shell::new);
        FxPlatform.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            var scene = new Scene(shell);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 393, 700);
        FxPlatform.waitForEvents();
        return shell;
    }

    private static Page page(Node content) {
        return new Page("Page") {
            @Override
            public Node getContent() {
                return content;
            }
        };
    }

    private static void back(Shell shell, boolean escape) {
        if (escape) {
            escape(shell.getScene());
        } else {
            assertTrue(shell.back());
        }
    }

    private static long showingPopups() {
        return Window.getWindows().stream().filter(window -> window instanceof PopupWindow).count();
    }

    // as the keyboard sends it, to the focus owner or the scene
    private static void escape(Scene scene) {
        EventTarget target = scene.getFocusOwner() != null ? scene.getFocusOwner() : scene;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
    }

}

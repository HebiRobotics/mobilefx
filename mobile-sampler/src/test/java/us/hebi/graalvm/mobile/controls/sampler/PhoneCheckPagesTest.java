package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.ListRow;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.Shell;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages for what only a phone shows, each in its theme on its phone's screen below the phone sampler's bar:
 * the Shell page pushes a page for iOS's swipe back and opens an action sheet over the page, and the menus at
 * the bottom sit in the lower half of the screen, where they open upward, and the stacked overlays open from
 * rows that fit without scrolling, each on its layer of the page's root, where back closes the topmost first
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class PhoneCheckPagesTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            // end states, a push and a sheet are there at once
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.setSystemSafeArea(null);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
            // in the middle again at every show, where the snapshots after this class open their popups
            if (stage != null) {
                stage.centerOnScreen();
            }
        });
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @Test
    public void shellPushesAPageToGoBackFrom() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell");
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                var first = shell.getCurrentPage();
                assertEquals(phone.height - phone.safeArea.getBottom(), shell.localToScene(shell.getLayoutBounds()).getMaxY(),
                        phone + " with the row the shell still ends at the system's bar");
                tap(row(content, "Push a page"));
                shell.finishTransitions();
                var pushed = shell.getCurrentPage();
                assertNotSame(first, pushed, phone.name());
                assertTrue(pushed.getTopBar().lookupAll(".label").stream()
                        .anyMatch(label -> "Pushed".equals(((Label) label).getText())), phone + " title");
                assertNotNull(pushed.getTopBar().lookup(".back-button"), phone + " back button");
                assertEquals(4, pushed.getContent().lookupAll(".list-row").size(), phone + " rows");
                assertTrue(shell.back(), phone.name());
                assertSame(first, shell.getCurrentPage(), phone.name());
            });
        }
    }

    @Test
    public void shellOpensAnActionSheetOverThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Shell");
            FxPlatform.runAndWait(() -> actions(content).fire());
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                shell.finishTransitions();
                assertTrue(shell.isSheetShowing(), phone.name());
                var sheet = (Region) MobileRoot.of(shell).lookup(".overlay .action-sheet");
                assertNotNull(sheet, phone + " over the page");
                assertEquals(2, sheet.lookupAll(".action").size(), phone.name());
                var body = sheet.lookup(".body");
                var shown = body.localToScene(body.getLayoutBounds());
                assertTrue(shown.getMinY() >= phone.pageTop && shown.getMaxY() <= phone.height - phone.safeArea.getBottom(),
                        phone + " whole below the sampler's bar " + shown);
                assertNotNull(row(content, "Push a page").getScene(), phone + " the page stays under it");
                assertTrue(shell.back(), phone.name());
                assertFalse(shell.isSheetShowing(), phone.name());
            });
        }
    }

    @Test
    public void menusSitInTheLowerHalfAndOpenUpward() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Menus at the bottom");
            var controls = FxPlatform.runAndWait(() -> List.of((Control) content.lookup(".menu-button"),
                    (Control) content.lookup(".choice-box"), (Control) content.lookup(".combo-box")));
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) content.getScene().lookup(".scroll-pane");
                assertTrue(content.getHeight() <= scroll.getViewportBounds().getHeight(), phone + " without scrolling");
                for (Control control : controls) {
                    double middle = control.localToScene(control.getLayoutBounds()).getCenterY();
                    assertTrue(middle > phone.height / 2, phone + " in the lower half " + control);
                    if (phone == Phone.IPHONE_14_PRO) {
                        // one row: the page's 480 pt less its padding of 16 and half a control
                        assertEquals(phone.pageTop + 480 - 16 - 23, middle, 1, control.toString());
                    }
                }
            });
            for (Control control : controls) {
                FxPlatform.runAndWait(() -> open(control));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var what = phone + " " + control.getClass().getSimpleName();
                    var box = control.localToScreen(control.getLayoutBounds());
                    var menu = menuOnScreen(control);
                    assertTrue(menu.getHeight() > box.getHeight(), what + " open " + menu);
                    assertTrue(menu.getMinY() < box.getMinY() && menu.getMaxY() <= box.getMaxY() + 1, what + " upward " + menu + " from " + box);
                    assertEquals(control instanceof ComboBox, Window.getWindows().stream().anyMatch(window -> window instanceof PopupWindow),
                            what + ": in the scene under the sampler's root, a ComboBox's list still in a window");
                    close(control);
                });
                hidePopups();
                FxPlatform.waitForEvents();
            }
        }
    }

    // at 560 px it ended below the S20's screen, 73 dp of it and of its indicator out of reach
    @Test
    public void longListFillsThePage() throws Exception {
        for (Phone phone : Phone.values()) {
            var list = showInThePhoneSampler(phone, "Long list");
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var frame = sceneBounds(MobileRoot.of(list));
                assertEquals(phone.height - phone.safeArea.getBottom(), frame.getMaxY(), phone + " the page's area");
                assertEquals(frame.getMinY(), sceneBounds(list).getMinY(), phone + " from the top of the page");
                assertEquals(frame.getMaxY(), sceneBounds(list).getMaxY(), phone + " to its end");
                var scroll = (ScrollPane) MobileRoot.of(list).getContent();
                assertEquals(scroll.getViewportBounds().getHeight(), scroll.getContent().getLayoutBounds().getHeight(),
                        phone + " the page has nothing to scroll");
            });
        }
    }

    @Test
    public void stackedOverlaysRowsFitWithoutScrolling() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                assertEquals(Shell.WidthClass.COMPACT, shell.widthClassProperty().get(), phone.name());
                assertFalse(shell.getCurrentPage().getContent() instanceof ScrollPane, phone + " nothing to scroll");
                var top = shell.getCurrentPage().getTopBar();
                double from = top.localToScene(top.getLayoutBounds()).getMaxY();
                double to = sceneBounds(shell.lookup(".tab-bar")).getMinY();
                for (String title : STACKED_ROWS) {
                    var row = sceneBounds(row(content, title));
                    assertTrue(row.getMinY() >= from && row.getMaxY() <= to,
                            phone + " " + title + " whole between the bars " + row + " in " + from + " to " + to);
                    from = row.getMaxY();
                }
            });
        }
    }

    @Test
    public void stackedOverlaysRowsOpenOnTheirLayers() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = (MobileRoot) content;
            // within one runnable, the snackbar leaves by itself after its time
            FxPlatform.runAndWait(() -> {
                tap(row(content, "Snackbar"));
                var snackbar = root.lookup(".snackbar");
                assertEquals(SNACKBARS, layer(root, snackbar), phone.name());
                assertFalse(back(content), phone + " back leaves a snackbar alone");
                assertSame(snackbar, root.lookup(".snackbar"), phone.name());
                tap(snackbar.lookup(".action"));
                assertNull(root.lookup(".snackbar"), phone + " gone with its action");
            });
            String[][] rows = {{"Sheet with field", ".overlay .bottom-sheet"}, {"Dialog with field", ".scene-dialog"},
                    // UIKit's adaptation of a popover on a phone
                    {"Popover", ".overlay .popover-sheet"}, {"Side sheet", ".side-sheet"}};
            for (String[] row : rows) {
                String at = phone + " " + row[0];
                FxPlatform.runAndWait(() -> tap(row(content, row[0])));
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var shell = (Shell) content.lookup(".shell");
                    shell.finishTransitions();
                    var overlay = root.lookup(row[1]);
                    assertNotNull(overlay, at);
                    assertEquals(row[0].startsWith("Dialog") ? DIALOGS : SHEETS, layer(root, overlay), at);
                    assertNull(shell.lookup(row[1]), at + " not in the shell");
                    if (!row[0].equals("Popover")) {
                        assertEquals("Name", ((TextField) overlay.lookup(".text-field")).getPromptText(), at);
                    }
                    assertTrue(back(content), at);
                    shell.finishTransitions();
                    assertNull(root.lookup(row[1]), at + " closed by back");
                    assertFalse(back(content), at + " nothing else was open");
                });
            }
        }
    }

    @Test
    public void stackedOverlaysSheetIsBelowItsSnackbarAndItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = (MobileRoot) content;
            FxPlatform.runAndWait(() -> tap(row(content, "Sheet with field")));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                shell.finishTransitions();
                var sheet = root.lookup(".overlay .bottom-sheet");
                button(sheet, "Snackbar").fire();
                var snackbar = root.lookup(".snackbar");
                assertTrue(layer(root, snackbar) > layer(root, sheet), phone + " the snackbar above the sheet");
                assertTrue(shell.isSheetShowing(), phone + " the sheet stays under its snackbar");
                tap(snackbar.lookup(".action"));

                button(sheet, "Alert").fire();
                var dialog = root.lookup(".scene-dialog");
                assertEquals(DIALOGS, layer(root, dialog), phone.name());
                assertTrue(layer(root, dialog) > layer(root, sheet), phone + " the alert above the sheet");
                assertTrue(shell.isSheetShowing(), phone + " the sheet stays under its alert");

                assertTrue(back(content), phone.name());
                assertNull(root.lookup(".scene-dialog"), phone + " back closes the alert first");
                assertTrue(shell.isSheetShowing(), phone + " and leaves the sheet");
                assertTrue(back(content), phone.name());
                shell.finishTransitions();
                assertFalse(shell.isSheetShowing(), phone + " then the sheet");
                assertFalse(back(content), phone.name());
            });
        }
    }

    @Test
    public void stackedOverlaysPopoverIsBelowItsAlert() throws Exception {
        for (Phone phone : Phone.values()) {
            var content = showInThePhoneSampler(phone, "Stacked overlays");
            var root = (MobileRoot) content;
            FxPlatform.runAndWait(() -> tap(row(content, "Popover")));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var shell = (Shell) content.lookup(".shell");
                shell.finishTransitions();
                var popover = root.lookup(".overlay .popover-sheet");
                button(popover, "Alert").fire();
                assertTrue(layer(root, root.lookup(".scene-dialog")) > layer(root, popover), phone + " the alert above the popover");
                assertTrue(back(content), phone.name());
                assertNull(root.lookup(".scene-dialog"), phone + " back closes the alert first");
                assertNotNull(root.lookup(".overlay .popover-sheet"), phone + " and leaves the popover");
                assertTrue(back(content), phone.name());
                shell.finishTransitions();
                assertNull(root.lookup(".overlay .popover-sheet"), phone + " then the popover");
                assertFalse(back(content), phone.name());
            });
        }
    }

    // The page in the phone's theme below the phone sampler's bar, at the bottom of the headless screen: a shell
    // fills the area, another page lies at the top of the scroll pane
    private static Region showInThePhoneSampler(Phone phone, String name) throws Exception {
        var content = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(phone.platform);
            MobileTheme.setSystemSafeArea(new SimpleObjectProperty<>(phone.safeArea));
            return SamplerPages.all().stream().filter(page -> page.getName().equals(name)).findFirst().orElseThrow().create();
        });
        var scene = FxPlatform.showScene(() -> {
            var bar = new Region();
            bar.setMinHeight(phone.pageTop - phone.safeArea.getTop());
            Region area;
            if (content.lookup(".shell") instanceof Shell shell) {
                shell.setPrefSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
                shell.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
                area = content;
            } else {
                var page = new StackPane(content);
                page.setAlignment(Pos.TOP_CENTER);
                var scroll = new ScrollPane(page);
                scroll.setFitToWidth(true);
                area = scroll;
            }
            // the phone sampler's area is the page's root
            var frame = new MobileRoot(area);
            VBox.setVgrow(frame, Priority.ALWAYS);
            var root = new VBox(bar, frame);
            root.setPadding(phone.safeArea);
            return new Scene(root);
        }, phone.width, phone.height);
        FxPlatform.runAndWait(() -> {
            stage = scene.getWindow();
            // the phone's screen ends where the headless one does, which is all the stock fix of a menu knows
            stage.setY(Screen.getPrimary().getVisualBounds().getMaxY() - phone.height);
        });
        FxPlatform.waitForEvents();
        return content;
    }

    private static ListRow row(Node content, String title) {
        return content.lookupAll(".list-row").stream().map(ListRow.class::cast)
                .filter(row -> title.equals(row.getTitle().getText())).findFirst().orElseThrow();
    }

    // the button in the first page's bar that opens the action sheet
    private static Button actions(Node content) {
        return content.lookupAll(".top-bar .button").stream().map(Button.class::cast)
                .filter(button -> "Actions".equals(button.getText())).findFirst().orElseThrow();
    }

    private static Button button(Node content, String text) {
        return content.lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    // the phone sampler's back, from its area
    private static boolean back(Node content) {
        return Sampler.back(content.getScene().getRoot());
    }

    // the index of the root's child that shows the node, its layers lie above its content
    private static int layer(MobileRoot root, Node node) {
        Node child = node;
        while (child.getParent() != root) {
            child = child.getParent();
        }
        return root.getChildrenUnmodifiable().indexOf(child);
    }

    private static Bounds sceneBounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static void tap(Node node) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED));
    }

    // synthesized, as JavaFX makes them from touch
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null);
    }

    private static void open(Control control) {
        if (control instanceof MenuButton button) {
            button.show();
        } else if (control instanceof ChoiceBox<?> box) {
            box.show();
        } else {
            ((ComboBox<?>) control).show();
        }
    }

    private static void close(Control control) {
        if (control instanceof MenuButton button) {
            button.hide();
        } else if (control instanceof ChoiceBox<?> box) {
            box.hide();
        } else {
            ((ComboBox<?>) control).hide();
        }
    }

    // the menu or the list itself on the screen, without the shadow around it
    private static Bounds menuOnScreen(Control control) {
        if (control.getSkin() instanceof ComboBoxListViewSkin<?> skin) {
            return skin.getPopupContent().localToScreen(skin.getPopupContent().getLayoutBounds());
        }
        // in the scene, on the layer of the root above the control
        if (MobileRoot.of(control).lookup(".scene-menu .context-menu") instanceof Region card) {
            return card.localToScreen(card.getLayoutBounds());
        }
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == control) {
                Node shown = menu.getSkin().getNode();
                return shown.localToScreen(shown.getLayoutBounds());
            }
        }
        throw new AssertionError("no menu showing");
    }

    // the tests' one stage, once a test moved it
    private static Window stage;

    private static final List<String> STACKED_ROWS = List.of("Snackbar", "Sheet with field", "Dialog with field", "Popover", "Side sheet");
    // the root's layers of sheets, dialogs and snackbars among its children, its content is the first
    private static final int SHEETS = 1;
    private static final int DIALOGS = 2;
    private static final int SNACKBARS = 4;

    // A phone in points or dp: its screen, what the system bars cover of it and where the phone sampler's page
    // begins below its bar
    private enum Phone {

        // the page picker and two rows of switches of 44 pt, 8 pt apart and around
        IPHONE_14_PRO(MobileOs.IOS, 393, 852, 59, 34, 59 + 4 * 8 + 3 * 44),
        // with the navigation bar of three buttons, the page as read off a shot of the sampler
        GALAXY_S20(MobileOs.ANDROID, 360, 800, 24, 48, 258);

        Phone(MobileOs platform, double width, double height, double statusBar, double navigationBar, double pageTop) {
            this.platform = platform;
            this.width = width;
            this.height = height;
            this.safeArea = new Insets(statusBar, 0, navigationBar, 0);
            this.pageTop = pageTop;
        }

        final MobileOs platform;
        final double width;
        final double height;
        final Insets safeArea;
        final double pageTop;

    }

}

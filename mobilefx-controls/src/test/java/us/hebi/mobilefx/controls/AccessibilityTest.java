package us.hebi.mobilefx.controls;

import javafx.geometry.Side;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The role and text of every control and of the parts that act as buttons. FIRE does the same as a tap, and so does
 * INCREMENT for the wheel.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class AccessibilityTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void iconButton() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var icon = new IconButton(Icons.BACK, taps::incrementAndGet);
            layOut(new VBox(icon));
            assertButton(icon, "Back");
            fire(icon);
            assertEquals(1, taps.get());

            icon.setAccessibleText("Previous page");
            assertEquals("Previous page", text(icon));

            icon.setDisable(true);
            fire(icon);
            assertEquals(1, taps.get(), "disabled");
        });
    }

    @FxTest
    public void listItems() {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var row = new ListItem();
            row.setTitle("Arm");
            row.setSubtitle("3 modules");
            row.useGestures().onTap(taps::incrementAndGet);
            var state = new ListItem();
            state.setTitle("Battery");
            layOut(new VBox(row, state));
            assertButton(row, "Arm, 3 modules");
            fire(row);
            assertEquals(1, taps.get());
            row.setSubtitle("");
            assertEquals("Arm", text(row));
            assertEquals(AccessibleRole.PARENT, role(state), "only its labels speak");
        });
    }

    @FxTest
    public void settingRowsReadAsTheirSwitch() {
        FxTestToolkit.runAndWait(() -> {
            var wifi = new ListItem();
            wifi.setTitle("Wi-Fi");
            wifi.setSubtitle("Home");
            var on = new Switch();
            on.setSelected(true);
            wifi.setTrailing(on);
            var sync = new ListItem();
            sync.setTitle("Sync");
            sync.setLeading(new CheckBox());
            var two = new ListItem();
            two.setTitle("Two");
            two.setTrailing(new HBox(new Switch(), new Switch()));
            layOut(new VBox(wifi, sync, two));

            assertEquals(AccessibleRole.TOGGLE_BUTTON, role(wifi));
            assertEquals("switch", wifi.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION));
            assertEquals("Wi-Fi, Home", text(wifi));
            assertEquals(true, wifi.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(List.of(), wifi.queryAccessibleAttribute(AccessibleAttribute.CHILDREN), "the switch is not read again");
            fire(wifi);
            assertFalse(on.isSelected(), "a double tap on the row flips its switch");
            assertEquals(false, wifi.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            on.setDisable(true);
            assertEquals(true, wifi.queryAccessibleAttribute(AccessibleAttribute.DISABLED));

            assertEquals(AccessibleRole.CHECK_BOX, role(sync));
            assertEquals("Sync", text(sync));
            assertEquals(AccessibleRole.PARENT, role(two), "two switches stay apart");
        });
    }

    @FxTest
    public void menuButtonText() {
        FxTestToolkit.runAndWait(() -> {
            var menu = new MenuButton("_Menu");
            var settings = new MenuButton(null, Icons.SETTINGS.create());
            settings.setAccessibleText("Settings");
            var split = new SplitMenuButton();
            split.setText("Run");
            layOut(new VBox(menu, settings, split));
            assertInstanceOf(TouchMenuButtonSkin.class, menu.getSkin());
            assertEquals("Menu", text(menu));
            assertEquals("Settings", text(settings));
            assertEquals("Run", text(split));
        });
    }

    @FxTest
    public void formFieldNamedByItsLabel() {
        FxTestToolkit.runAndWait(() -> {
            var address = new FormField("Address", "10.0.0.");
            address.setProblem("Not an IP address");
            layOut(new VBox(address));
            assertSame(address.lookup(".name"), address.getEditor().queryAccessibleAttribute(AccessibleAttribute.LABELED_BY));
            assertEquals("Address", text(address.lookup(".name")));
        });
    }

    @FxTest
    public void tabsBeforeTheirContent() {
        FxTestToolkit.runAndWait(() -> {
            var tabs = new TabPane(new Tab("First", new Label("The first tab")), new Tab("Second", new Label("The second")));
            layOut(new VBox(tabs));
            assertInstanceOf(IndicatorTabPaneSkin.class, tabs.getSkin());
            var children = children(tabs);
            assertTrue(children.getFirst().getStyleClass().contains("tab-header-area"), "the tabs first: " + children);
            assertEquals(tabs.getChildrenUnmodifiable().size(), children.size(), "and all the rest");
            tabs.setSide(Side.BOTTOM);
            assertFalse(children(tabs).getFirst().getStyleClass().contains("tab-header-area"), "tabs below come after");
        });
    }

    @FxTest
    public void barTitlesAreHeadings() {
        FxTestToolkit.runAndWait(() -> {
            var bar = new TopAppBar();
            bar.setTitle("Modules");
            bar.setTitleSize(TopAppBar.TitleSize.LARGE);
            layOut(new VBox(bar));
            var titles = bar.lookupAll(".label").stream().filter(node -> "Modules".equals(text(node))).toList();
            assertFalse(titles.isEmpty());
            for (Node title : titles) {
                assertEquals(AccessibleRole.TEXT, role(title));
                assertEquals("heading", title.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION));
            }
        });
    }

    @FxTest
    public void actionSheet() {
        FxTestToolkit.runAndWait(() -> {
            var runs = new AtomicInteger();
            var shell = shell();
            layOut(shell);
            var sheet = new ActionSheet("Title", null).addAction("Share", runs::incrementAndGet);
            sheet.setCentered(true);
            sheet.show(shell);
            layOut(shell);
            var action = sheet.lookup(".action");
            assertButton(action, "Share");
            fire(action);
            assertEquals(1, runs.get());
            assertFalse(shell.isSheetShowing());

            sheet.setCentered(true);

            sheet.show(shell);
            layOut(shell);
            var cancel = sheet.lookup(".cancel");
            assertButton(cancel, "Cancel");
            fire(cancel);
            assertFalse(shell.isSheetShowing());
            assertEquals(1, runs.get());
            assertEquals(AccessibleRole.TEXT, role(sheet.lookup(".title")));
        });
    }

    @FxTest
    public void snackbarAction() {
        FxTestToolkit.runAndWait(() -> {
            var runs = new AtomicInteger();
            var host = new StackPane();
            layOut(host);
            var snackbar = new Snackbar("Deleted").setAction("Undo", runs::incrementAndGet);
            snackbar.show(host);
            layOut(host);
            assertEquals("Deleted", text(snackbar.lookup(".message")));
            assertEquals("live", snackbar.lookup(".message").queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION),
                    "announced as it appears");
            var action = snackbar.lookup(".action");
            assertButton(action, "Undo");
            fire(action);
            assertEquals(1, runs.get());
            assertNull(snackbar.getParent());
        });
    }

    @FxTest
    public void searchBarClearAndCancel() {
        FxTestToolkit.runAndWait(() -> {
            var search = new SearchBar();
            layOut(new StackPane(search));
            search.setText("arm");
            var clear = search.lookup(".clear");
            assertButton(clear, "Clear text");
            fire(clear);
            assertEquals("", search.getText());

            search.setText("arm");
            var cancel = search.lookup(".cancel");
            assertInstanceOf(IconButton.class, cancel);
            assertButton(cancel, "Close");
            fire(cancel);
            assertEquals("", search.getText());
        });
    }

    @FxTest
    public void swipeRowActions() {
        FxTestToolkit.runAndWait(() -> {
            var runs = new AtomicInteger();
            var swipe = new SwipeRow(new ListItem()).addAction(Icons.CLOSE, "Delete", runs::incrementAndGet, ActionStyle.DESTRUCTIVE);
            layOut(new StackPane(swipe));
            var action = swipe.lookup(".swipe-action");
            assertButton(action, "Delete");
            fire(action);
            assertEquals(1, runs.get());
        });
    }

    @FxTest
    public void bottomSheet() {
        FxTestToolkit.runAndWait(() -> {
            var runs = new AtomicInteger();
            var shell = shell();
            var sheet = new BottomSheet("Robot")
                    .addAction(Icons.REFRESH, "Reboot", runs::incrementAndGet)
                    .addAction(Icons.CLOSE, "Remove", "Not connected", runs::incrementAndGet, ActionStyle.DISABLED)
                    .addChoice("Fast", true, runs::incrementAndGet)
                    .addChoice("Slow", false, runs::incrementAndGet);
            layOut(shell);
            shell.showSheet(sheet);
            layOut(shell);
            var actions = sheet.lookupAll(".action").toArray(Node[]::new);
            assertButton(actions[0], "Reboot");
            fire(actions[0]);
            assertEquals(1, runs.get());

            assertButton(actions[1], "Remove");
            assertEquals("Not connected", actions[1].queryAccessibleAttribute(AccessibleAttribute.HELP));
            fire(actions[1]);
            assertEquals(1, runs.get(), "disabled");

            assertEquals(AccessibleRole.RADIO_BUTTON, role(actions[2]));
            assertEquals("Fast", text(actions[2]));
            assertEquals(true, actions[2].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, actions[3].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            fire(actions[3]);
            assertEquals(2, runs.get());
            assertEquals(false, actions[2].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(true, actions[3].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertFalse(shell.isSheetShowing(), "a choice closes it");
            shell.showSheet(sheet);
            layOut(shell);

            var grab = shell.getScene().getRoot().lookup(".grab");
            assertButton(grab, "Sheet grabber");
            assertEquals("Full screen", grab.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            assertTrue(shell.isSheetShowing());
            fire(grab);
            assertFalse(shell.isSheetShowing());
        });
    }

    @FxTest
    public void shellTabsAndBack() {
        FxTestToolkit.runAndWait(() -> {
            var shell = new Shell();
            shell.addTab("Devices", Icons.CHECK, page("Devices"));
            shell.addTab("Logs", Icons.REFRESH, page("Logs"));
            layOut(shell);
            var devices = shell.lookup("#tab-devices");
            var logs = shell.lookup("#tab-logs");
            assertEquals(AccessibleRole.TAB_ITEM, role(devices));
            assertEquals("Logs", text(logs));
            assertEquals(true, devices.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            fire(logs);
            assertEquals("Logs", shell.getSelectedTab().getText());
            assertEquals(true, logs.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(false, devices.queryAccessibleAttribute(AccessibleAttribute.SELECTED));

            var pushed = page("Detail");
            shell.push(pushed);
            var back = shell.createBackButton();
            layOut(new StackPane(back));
            assertButton(back, "Back");
            fire(back);
            assertNotSame(pushed, shell.getCurrentPage());
        });
    }

    @FxTest
    public void segmentsChipAndSwitch() {
        FxTestToolkit.runAndWait(() -> {
            var segments = new SegmentedControl("Day", "Week");
            segments.setSelectedIndex(0);
            var chip = new FilterChip("Arms");
            var toggle = new Switch();
            toggle.setAccessibleText("Wi-Fi");
            layOut(new VBox(segments, chip, toggle));

            ToggleButton week = segments.getSegments().get(1);
            assertEquals(AccessibleRole.RADIO_BUTTON, role(week), "one of a group");
            assertEquals("Week", text(week));
            assertEquals(false, week.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            fire(week);
            assertEquals(1, segments.getSelectedIndex());
            assertEquals(true, week.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            fire(week);
            assertEquals(1, segments.getSelectedIndex(), "stays selected");

            assertEquals(AccessibleRole.TOGGLE_BUTTON, role(chip));
            assertEquals("Arms", text(chip));
            fire(chip);
            assertTrue(chip.isSelected());

            assertEquals(AccessibleRole.TOGGLE_BUTTON, role(toggle));
            assertEquals("switch", toggle.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION));
            assertEquals("Wi-Fi", text(toggle));
            fire(toggle);
            assertTrue(toggle.isSelected());
            assertEquals(true, toggle.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
        });
    }

    @FxTest
    public void wheelPicker() {
        FxTestToolkit.runAndWait(() -> {
            var wheel = new WheelPicker<>(List.of("one", "two", "three"));
            wheel.setAccessibleText("Count");
            layOut(new StackPane(wheel));
            assertEquals(AccessibleRole.SPINNER, role(wheel));
            assertEquals("Count", text(wheel));
            assertEquals("one", wheel.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            wheel.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(1, wheel.getSelectedIndex());
            assertEquals("two", wheel.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            wheel.executeAccessibleAction(AccessibleAction.INCREMENT);
            wheel.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(2, wheel.getSelectedIndex(), "stops at the last row");
            wheel.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(1, wheel.getSelectedIndex());
        });
    }

    @FxTest
    public void carousel() {
        FxTestToolkit.runAndWait(() -> {
            var cards = new ArrayList<Node>();
            for (int i = 1; i <= 6; i++) {
                var card = new StackPane();
                card.setAccessibleText("Card " + i);
                cards.add(card);
            }
            var carousel = new Carousel(cards);
            layOut(new StackPane(carousel));
            assertEquals(AccessibleRole.LIST_VIEW, role(carousel));
            assertEquals(6, carousel.queryAccessibleAttribute(AccessibleAttribute.ITEM_COUNT));
            var second = (Node) carousel.queryAccessibleAttribute(AccessibleAttribute.ITEM_AT_INDEX, 1);
            assertEquals(AccessibleRole.LIST_ITEM, role(second));
            assertEquals(1, second.queryAccessibleAttribute(AccessibleAttribute.INDEX));
            assertEquals("Card 2", text(second));

            carousel.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(1, carousel.getSelectedIndex());
            assertEquals(second, carousel.queryAccessibleAttribute(AccessibleAttribute.FOCUS_ITEM));
            carousel.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(0, carousel.getSelectedIndex());
            // three slots at 393 px, so the fourth of the six cards is the last one that can be at the start
            var last = (Node) carousel.queryAccessibleAttribute(AccessibleAttribute.ITEM_AT_INDEX, 5);
            carousel.executeAccessibleAction(AccessibleAction.SHOW_ITEM, last);
            assertEquals(3, carousel.getSelectedIndex());
            assertTrue(last.isVisible());
            carousel.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(3, carousel.getSelectedIndex(), "stops at the end");
        });
    }

    @FxTest
    public void colorGridSwatches() {
        FxTestToolkit.runAndWait(() -> {
            var grid = new ColorGridPicker();
            layOut(new StackPane(grid));
            var swatches = grid.lookupAll(".swatch").toArray(Node[]::new);
            assertEquals(ColorGridPicker.SWATCHES.size(), swatches.length);
            assertEquals(ColorGridPicker.SWATCHES.size(), new HashSet<>(ColorGridPicker.SWATCH_NAMES).size(), "unique names");
            assertEquals(AccessibleRole.RADIO_BUTTON, role(swatches[0]));
            assertEquals("white", text(swatches[0]));
            assertEquals("black", text(swatches[ColorGridPicker.COLUMNS - 1]));
            assertEquals("red 10 %", text(swatches[ColorGridPicker.COLUMNS]));
            assertEquals(false, swatches[ColorGridPicker.COLUMNS].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            fire(swatches[ColorGridPicker.COLUMNS]);
            assertEquals(ColorGridPicker.SWATCHES.get(ColorGridPicker.COLUMNS), grid.getValue());
            assertEquals(true, swatches[ColorGridPicker.COLUMNS].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            grid.setValue(Color.WHITE);
            assertEquals(false, swatches[ColorGridPicker.COLUMNS].queryAccessibleAttribute(AccessibleAttribute.SELECTED));
        });
    }

    @FxTest
    public void textOnlyParts() {
        FxTestToolkit.runAndWait(() -> {
            var tag = new Tag(Tag.Kind.WARNING, "Hot");
            var empty = new EmptyState(Icons.SEARCH, "No robots", "Connect one to see it here");
            layOut(new VBox(tag, empty));
            assertEquals(AccessibleRole.TEXT, role(tag));
            assertEquals("Hot", text(tag));
            var texts = new ArrayList<String>();
            for (Node node : empty.getChildrenUnmodifiable()) {
                if (role(node) == AccessibleRole.TEXT) {
                    texts.add(text(node));
                }
            }
            assertEquals(List.of("No robots", "Connect one to see it here"), texts);
        });
    }

    @FxTest
    public void sceneDialog() {
        FxTestToolkit.runAndWait(() -> {
            var results = new ArrayList<ButtonType>();
            var shell = shell();
            layOut(shell);
            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(shell, results::add);
            layOut(shell);
            assertEquals(AccessibleRole.DIALOG, role(dialog.getDialogPane()));
            var ok = dialog.getDialogPane().lookupButton(ButtonType.OK);
            assertButton(ok, "OK");
            fire(ok);
            assertEquals(List.of(ButtonType.OK), results);
        });
    }

    @FxTest
    public void modalOverlaysHideWhatIsBelow() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            layOut(shell);
            var root = MobileRoot.of(shell);
            assertTrue(children(root).contains(shell), "the page without an overlay");

            new Snackbar("Saved").show(shell);
            layOut(shell);
            assertTrue(children(root).contains(shell), "a snackbar is not modal");

            var sheet = new BottomSheet("Robot").addAction(Icons.REFRESH, "Reboot", () -> {
            });
            shell.showSheet(sheet);
            layOut(shell);
            var shown = children(root);
            assertFalse(shown.contains(shell), "the page under a sheet");
            assertTrue(shown.stream().anyMatch(node -> node.lookup(".bottom-sheet") != null), "the sheet");
            assertTrue(shown.stream().anyMatch(node -> node.lookup(".snackbar") != null), "and the snackbar above it");

            var dialog = new SceneDialog("Delete?", "The arm", ButtonType.OK, ButtonType.CANCEL);
            dialog.show(shell, result -> {
            });
            layOut(shell);
            assertSame(dialog, children(root).getFirst(), "a dialog over the sheet");

            fire(dialog.getDialogPane().lookupButton(ButtonType.OK));
            shell.hideSheets();
            layOut(shell);
            assertTrue(children(root).contains(shell), "the page again");
        });
    }

    // what TalkBack says when a pane appears, which is its title or otherwise the pane title in Compose
    @FxTest
    public void panesAndTheirTitles() {
        FxTestToolkit.runAndWait(() -> {
            var shell = shell();
            layOut(shell);
            assertPane(shell.lookup(".page"), "Page");

            var sheet = new BottomSheet("Robot");
            shell.showSheet(sheet);
            layOut(shell);
            assertPane(ModalSheet.of(sheet), "Robot");
            shell.hideSheets();
            var untitled = new VBox(new Label("Robot"));
            shell.showSheet(untitled);
            layOut(shell);
            assertPane(ModalSheet.of(untitled), "Bottom Sheet");
            shell.hideSheets();

            assertPane(new SceneDialog("Delete?", "The arm", ButtonType.OK), "Delete?");
            assertPane(new SceneDialog(null, "The arm", ButtonType.OK), "Dialog");
            assertPane(new SideSheet("Filters", new VBox()), "Filters");
            assertPane(new NavigationDrawer(), "Navigation menu");
            assertPane(new Popover(), "Pop-Up Window");
            assertPane(new SceneMenu(new Button("Open"), true, () -> {
            }), "Pop-Up Window");
        });
    }

    private static void assertPane(Node node, String title) {
        assertEquals("pane", node.queryAccessibleAttribute(AccessibleAttribute.ROLE_DESCRIPTION), title);
        assertEquals(title, text(node));
    }

    @SuppressWarnings("unchecked")
    private static List<Node> children(Node node) {
        return (List<Node>) node.queryAccessibleAttribute(AccessibleAttribute.CHILDREN);
    }

    private static Shell shell() {
        var shell = new Shell();
        shell.addTab("Page", Icons.CHECK, page("Page"));
        return shell;
    }

    private static Page page(String title) {
        return new Page(title, new StackPane());
    }

    // reduced motion, so sheets and snackbars go at once
    private static void layOut(Parent node) {
        var root = node.getScene() == null ? new MobileRoot(node) : node.getScene().getRoot();
        if (root.getScene() == null) {
            var scene = new Scene(root, 393, 700);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(true);
        }
        root.applyCss();
        root.layout();
    }

    private static void assertButton(Node node, String text) {
        assertEquals(AccessibleRole.BUTTON, role(node), text);
        assertEquals(text, text(node));
    }

    private static AccessibleRole role(Node node) {
        return (AccessibleRole) node.queryAccessibleAttribute(AccessibleAttribute.ROLE);
    }

    private static String text(Node node) {
        return (String) node.queryAccessibleAttribute(AccessibleAttribute.TEXT);
    }

    private static void fire(Node node) {
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

}

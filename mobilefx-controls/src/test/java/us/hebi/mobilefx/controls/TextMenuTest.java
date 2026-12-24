package us.hebi.mobilefx.controls;

import javafx.application.Application;
import javafx.geometry.NodeOrientation;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Items of the edit menu that do not fit go to more pages. iOS shows the next page in place, with the chevrons of UIKit
 * to go forward and back. Android opens a column in place of the row, with the overflow button and the back arrow of
 * FloatingToolbar in AOSP.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
@Tag("theme-install")
public class TextMenuTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void itemsThatDoNotFitGoToTheNextPage() throws Exception {
        var fired = new ArrayList<String>();
        var shown = show(MobileOs.IOS, 300, fired);
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            assertTrue(Nodes.getSceneBounds(bar).getMinX() >= TextMenu.MARGIN && Nodes.getSceneBounds(bar).getMaxX() <= 300 - TextMenu.MARGIN,
                    "inside the margins: " + Nodes.getSceneBounds(bar));
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar));
            var next = (Label) bar.lookup(".pager.next");
            assertEquals("More", next.getAccessibleText());
            assertEquals(bar.getHeight(), next.getHeight(), 0, "as tall as the bar");
            next.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            assertEquals(List.of("previous", "Select All Text"), items(bar));
            assertEquals("Previous", bar.lookup(".pager.previous").getAccessibleText());
            assertTrue(Nodes.getSceneBounds(bar).getMinX() >= TextMenu.MARGIN && Nodes.getSceneBounds(bar).getMaxX() <= 300 - TextMenu.MARGIN, "placed again");
            bar.lookup(".pager.previous").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar));
            assertEquals(List.of(), fired, "a chevron chooses nothing");
            bar.lookup(".pager.next").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        // a new show starts at the first page
        FxTestToolkit.runAndWait(() -> shown.menu.show(shown.field, shown.field.getLayoutBounds(), shown.field.getLayoutBounds(), shown.items, true));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar(shown.root)));
            shown.menu.hide();
        });
    }

    @FxTest
    public void allItemsWhereTheyFit() throws Exception {
        var wide = show(MobileOs.IOS, 400, new ArrayList<>());
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(wide.root);
            assertEquals(List.of("Cut", "Copy", "Paste", "Select All Text"), items(bar));
            // UIKit's 18 pt lines in the middle of the bar
            var hairline = bar.lookupAll(".hairline").stream().filter(Node::isVisible).findFirst().orElseThrow();
            assertEquals(18, Nodes.getSceneBounds(hairline).getHeight(), 0);
            assertEquals(Nodes.getSceneBounds(bar).getCenterY(), Nodes.getSceneBounds(hairline).getCenterY(), 0.5);
            wide.menu.hide();
        });
        var android = show(MobileOs.ANDROID, 500, new ArrayList<>());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of("Cut", "Copy", "Paste", "Select All Text"), items(bar(android.root)));
            android.menu.hide();
        });
    }

    @FxTest
    public void itemsThatDoNotFitGoToTheOverflowOnAndroid() throws Exception {
        var fired = new ArrayList<String>();
        var shown = show(MobileOs.ANDROID, 300, fired);
        var row = new ArrayList<String>();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            row.addAll(items(bar));
            assertTrue(row.size() > 1 && row.size() < 5 && row.get(row.size() - 1).equals("more"), "leading items and the overflow: " + row);
            assertEquals(ITEMS.subList(0, row.size() - 1), row.subList(0, row.size() - 1));
            for (var node : bar.getChildrenUnmodifiable()) {
                if (node.isVisible()) {
                    assertTrue(Nodes.getSceneBounds(node).getMinX() >= 16 && Nodes.getSceneBounds(node).getMaxX() <= 300 - 16, "inside the margins: " + Nodes.getSceneBounds(node));
                }
            }
            var more = (Label) bar.lookup(".more");
            assertEquals("More options", more.getAccessibleText());
            more.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            var column = (Parent) bar.lookup(".overflow");
            var rest = new ArrayList<>(ITEMS.subList(row.size() - 1, 4));
            // above the selection, so the back arrow is at the bottom
            rest.add("back");
            assertEquals(rest, items(column));
            assertEquals(List.of(column), bar.getChildrenUnmodifiable(), "in place of the row");
            double y = Double.NEGATIVE_INFINITY;
            for (var node : column.getChildrenUnmodifiable()) {
                assertTrue(Nodes.getSceneBounds(node).getMinY() >= y, "one below the other");
                y = Nodes.getSceneBounds(node).getMaxY();
            }
            assertTrue(Nodes.getSceneBounds(bar).getMinX() >= 16 && Nodes.getSceneBounds(bar).getMaxX() <= 300 - 16, "inside the margins: " + Nodes.getSceneBounds(bar));
            var back = (Label) column.lookup(".back");
            assertEquals("Close overflow", back.getAccessibleText());
            back.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            assertEquals(row, items(bar), "the row again");
            assertEquals(List.of(), fired, "the overflow chooses nothing");
            bar.lookup(".more").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var column = (Parent) bar(shown.root).lookup(".overflow");
            ((Label) column.getChildrenUnmodifiable().get(0)).executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(List.of(ITEMS.get(row.size() - 1)), fired, "as from the row");
            assertFalse(shown.menu.isShowing());
        });
    }

    @FxTest
    public void theOverflowOpensFromTheRowsEdgeAtItsEnd() throws Exception {
        // a row above the field with room above it for the column, which opens up from its bottom edge
        assertOpensFromTheRow(250, true);
        // one near the top, whose column opens down from its top edge over the field
        assertOpensFromTheRow(70, false);
    }

    private static void assertOpensFromTheRow(double fieldY, boolean upwards) throws Exception {
        var shown = show(MobileOs.ANDROID, 200, fieldY, new ArrayList<>());
        var row = FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            assertTrue(Nodes.getSceneBounds(bar).getMaxY() <= fieldY, "the row above the field: " + Nodes.getSceneBounds(bar));
            bar.lookup(".more").executeAccessibleAction(AccessibleAction.FIRE);
            return Nodes.getSceneBounds(bar);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            var column = (Parent) bar.lookup(".overflow");
            var open = Nodes.getSceneBounds(bar);
            var items = items(column);
            assertTrue(open.getHeight() > row.getHeight() && items.size() > 2, "a column: " + items);
            assertEquals(row.getMaxX(), open.getMaxX(), 1e-6, "at the row's end");
            if (upwards) {
                assertEquals(row.getMaxY(), open.getMaxY(), 1e-6, "up from the row's bottom edge");
                assertEquals("back", items.get(items.size() - 1), "the arrow at the bottom");
            } else {
                assertEquals(row.getMinY(), open.getMinY(), 1e-6, "down from the row's top edge");
                assertEquals("back", items.get(0), "the arrow at the top");
            }
            column.lookup(".back").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(row, Nodes.getSceneBounds(bar(shown.root)), "the row where it was");
            shown.menu.hide();
        });
    }

    @FxTest
    public void theOverflowStaysInsideTheWindowWithoutARoot() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return new TextField("Ada Lovelace");
        });
        var scene = FxTestToolkit.showScene(() -> {
            field.relocate(10, 120);
            field.setPrefWidth(280);
            return new Scene(new Pane(field));
        }, 300, 300);
        FxTestToolkit.waitForEvents();
        var menu = new TextMenu();
        FxTestToolkit.runAndWait(() -> menu.show(field, field.getLayoutBounds(), field.getLayoutBounds(), items(new ArrayList<>()), false));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = popupBar();
            assertEquals("more", items(bar).get(items(bar).size() - 1));
            assertInside(bar, scene);
            bar.lookup(".more").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = popupBar();
            assertNotNull(bar.lookup(".overflow"), "the column");
            assertInside(bar, scene);
            menu.hide();
        });
    }

    @FxTest
    public void theOverflowStaysInsideTheBand() throws Exception {
        // the row is below the field near the bottom. The column fits neither way and moves up into the band.
        assertInsideTheBand(260, false);
        // one in a scene shorter than the column, which is capped at the band from its top
        assertInsideTheBand(150, true);
    }

    private static void assertInsideTheBand(double height, boolean capped) throws Exception {
        var shown = show(MobileOs.ANDROID, 200, height, 20, NodeOrientation.LEFT_TO_RIGHT, new ArrayList<>());
        var row = FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            bar.lookup(".more").executeAccessibleAction(AccessibleAction.FIRE);
            return Nodes.getSceneBounds(bar);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            var column = (Parent) bar.lookup(".overflow");
            var open = Nodes.getSceneBounds(bar);
            assertTrue(open.getMinY() >= TextMenu.MARGIN && open.getMaxY() <= height - TextMenu.MARGIN, "inside the band: " + open);
            if (capped) {
                assertEquals(height - 2 * TextMenu.MARGIN, open.getHeight(), 1e-6, "as tall as the band");
                assertEquals("back", items(column).get(0), "the arrow at the top");
                assertTrue(bar.prefHeight(-1) > open.getHeight(), "the rest cut");
            } else {
                assertTrue(open.getMinY() < row.getMinY(), "moved up: " + open);
            }
            column.lookup(".back").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(row, Nodes.getSceneBounds(bar(shown.root)), "the row where it was");
            shown.menu.hide();
        });
    }

    @FxTest
    public void theOverflowKeepsTheRowsLeftEdgeRightToLeft() throws Exception {
        var shown = show(MobileOs.ANDROID, 300, 300, 250, NodeOrientation.RIGHT_TO_LEFT, new ArrayList<>());
        var row = FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            var more = bar.lookup(".more");
            assertEquals(Nodes.getSceneBounds(bar).getMinX() + bar.snappedLeftInset(), Nodes.getSceneBounds(more).getMinX(), 1e-6, "the overflow button on the left");
            more.executeAccessibleAction(AccessibleAction.FIRE);
            return Nodes.getSceneBounds(bar);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = bar(shown.root);
            var open = Nodes.getSceneBounds(bar);
            assertTrue(open.getWidth() < row.getWidth(), "a narrower column: " + open);
            assertEquals(row.getMinX(), open.getMinX(), 1e-6, "at the row's left edge");
            var back = bar.lookup(".overflow").lookup(".back");
            assertEquals(open.getMaxX() - bar.snappedRightInset(), Nodes.getSceneBounds(back).getMaxX(), 1e-6, "the arrow back on the right");
            back.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(row, Nodes.getSceneBounds(bar(shown.root)), "the row where it was");
            shown.menu.hide();
        });
    }

    @FxTest
    public void theOverflowKeepsTheRowsLeftEdgeRightToLeftWithoutARoot() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(MobileOs.ANDROID);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            return new TextField("Ada Lovelace");
        });
        var scene = FxTestToolkit.showScene(() -> {
            field.relocate(10, 250);
            field.setPrefWidth(280);
            var rtl = new Scene(new Pane(field));
            rtl.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            return rtl;
        }, 300, 300);
        FxTestToolkit.waitForEvents();
        var menu = new TextMenu();
        FxTestToolkit.runAndWait(() -> menu.show(field, field.getLayoutBounds(), field.getLayoutBounds(), items(new ArrayList<>()), false));
        FxTestToolkit.waitForEvents();
        var row = FxTestToolkit.runAndWait(() -> {
            var bar = popupBar();
            assertInside(bar, scene);
            var shown = bar.localToScreen(bar.getLayoutBounds());
            bar.lookup(".more").executeAccessibleAction(AccessibleAction.FIRE);
            return shown;
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bar = popupBar();
            var open = bar.localToScreen(bar.getLayoutBounds());
            assertTrue(open.getWidth() < row.getWidth(), "a narrower column: " + open);
            assertEquals(row.getMinX(), open.getMinX(), 1e-6, "at the row's left edge");
            assertInside(bar, scene);
            menu.hide();
        });
    }

    // a field in a scene of the given width, with the menu for the whole text
    private static Shown show(MobileOs platform, double width, List<String> fired) throws Exception {
        return show(platform, width, 120, fired);
    }

    private static Shown show(MobileOs platform, double width, double fieldY, List<String> fired) throws Exception {
        return show(platform, width, 300, fieldY, NodeOrientation.LEFT_TO_RIGHT, fired);
    }

    private static Shown show(MobileOs platform, double width, double height, double fieldY, NodeOrientation orientation, List<String> fired) throws Exception {
        var field = FxTestToolkit.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return new TextField("Ada Lovelace");
        });
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Pane(field)));
        FxTestToolkit.showScene(() -> {
            field.relocate(10, fieldY);
            field.setPrefWidth(width - 20);
            var scene = new Scene(root);
            scene.setNodeOrientation(orientation);
            return scene;
        }, width, height);
        FxTestToolkit.waitForEvents();
        var items = items(fired);
        var menu = new TextMenu();
        FxTestToolkit.runAndWait(() -> menu.show(field, field.getLayoutBounds(), field.getLayoutBounds(), items, platform.isIos()));
        FxTestToolkit.waitForEvents();
        return new Shown(root, field, menu, items);
    }

    private static Map<String, Runnable> items(List<String> fired) {
        Map<String, Runnable> items = new LinkedHashMap<>();
        for (String item : ITEMS) {
            items.put(item, () -> fired.add(item));
        }
        return items;
    }

    private static Region bar(MobileRoot root) {
        return (Region) root.lookup(".text-menu");
    }

    // the visible items: their text, the direction of a chevron, or the class of an overflow button
    private static List<String> items(Parent bar) {
        return bar.getChildrenUnmodifiable().stream()
                .filter(node -> node.isVisible() && node.getStyleClass().contains("item"))
                .map(TextMenuTest::item)
                .toList();
    }

    private static String item(Node node) {
        var styles = node.getStyleClass();
        if (styles.contains("pager")) {
            return styles.contains("next") ? "next" : "previous";
        }
        return styles.contains("more") ? "more" : styles.contains("back") ? "back" : ((Label) node).getText();
    }

    private static Region popupBar() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(window -> (Region) window.getScene().getRoot().lookup(".text-menu"))
                .filter(Objects::nonNull)
                .findFirst().orElseThrow();
    }

    // the bar is inside the side margins of Android, in screen coordinates
    private static void assertInside(Region bar, Scene scene) {
        var shown = bar.localToScreen(bar.getLayoutBounds());
        double left = scene.getWindow().getX() + scene.getX();
        assertTrue(shown.getMinX() >= left + 16 && shown.getMaxX() <= left + scene.getWidth() - 16, "inside the margins: " + shown);
    }

    private static final List<String> ITEMS = List.of("Cut", "Copy", "Paste", "Select All Text");

    private static final class Shown {

        Shown(MobileRoot root, TextField field, TextMenu menu, Map<String, Runnable> items) {
            this.root = root;
            this.field = field;
            this.menu = menu;
            this.items = items;
        }

        final MobileRoot root;
        final TextField field;
        final TextMenu menu;
        final Map<String, Runnable> items;

    }

}

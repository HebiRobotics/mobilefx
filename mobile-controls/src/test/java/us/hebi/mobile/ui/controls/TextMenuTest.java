package us.hebi.mobile.ui.controls;

import javafx.application.Application;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The edit menu's pages on iOS: items that do not fit the width go behind UIKit's chevron, which replaces them in
 * place with the next ones behind a chevron back. Material's toolbar never pages.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class TextMenuTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void itemsThatDoNotFitGoToTheNextPage() throws Exception {
        var fired = new ArrayList<String>();
        var shown = show(MobileOs.IOS, 300, fired);
        FxPlatform.runAndWait(() -> {
            var bar = bar(shown.root);
            assertTrue(bounds(bar).getMinX() >= TextMenu.MARGIN && bounds(bar).getMaxX() <= 300 - TextMenu.MARGIN,
                    "inside the margins: " + bounds(bar));
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar));
            var next = (Label) bar.lookup(".pager.next");
            assertEquals("More", next.getAccessibleText());
            assertEquals(bar.getHeight(), next.getHeight(), 0, "as tall as the bar");
            next.executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var bar = bar(shown.root);
            assertEquals(List.of("previous", "Select All Text"), items(bar));
            assertEquals("Previous", bar.lookup(".pager.previous").getAccessibleText());
            assertTrue(bounds(bar).getMinX() >= TextMenu.MARGIN && bounds(bar).getMaxX() <= 300 - TextMenu.MARGIN, "placed again");
            bar.lookup(".pager.previous").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var bar = bar(shown.root);
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar));
            assertEquals(List.of(), fired, "a chevron chooses nothing");
            bar.lookup(".pager.next").executeAccessibleAction(AccessibleAction.FIRE);
        });
        FxPlatform.waitForEvents();
        // a new show starts at the first page
        FxPlatform.runAndWait(() -> shown.menu.show(shown.field, shown.field.getLayoutBounds(), shown.field.getLayoutBounds(), shown.items, true));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of("Cut", "Copy", "Paste", "next"), items(bar(shown.root)));
            shown.menu.hide();
        });
    }

    @Test
    public void allItemsWhereTheyFitAndNeverOnAndroid() throws Exception {
        var wide = show(MobileOs.IOS, 400, new ArrayList<>());
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of("Cut", "Copy", "Paste", "Select All Text"), items(bar(wide.root)));
            wide.menu.hide();
        });
        var android = show(MobileOs.ANDROID, 300, new ArrayList<>());
        FxPlatform.runAndWait(() -> {
            assertEquals(List.of("Cut", "Copy", "Paste", "Select All Text"), items(bar(android.root)));
            android.menu.hide();
        });
    }

    // a field across a scene of the width, the menu for its whole text
    private static Shown show(MobileOs platform, double width, List<String> fired) throws Exception {
        var field = FxPlatform.runAndWait(() -> {
            MobileTheme.setPlatform(platform);
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return new TextField("Ada Lovelace");
        });
        var root = FxPlatform.runAndWait(() -> new MobileRoot(new Pane(field)));
        FxPlatform.showScene(() -> {
            field.relocate(10, 120);
            field.setPrefWidth(width - 20);
            return new Scene(root);
        }, width, 300);
        FxPlatform.waitForEvents();
        Map<String, Runnable> items = new LinkedHashMap<>();
        for (String item : List.of("Cut", "Copy", "Paste", "Select All Text")) {
            items.put(item, () -> fired.add(item));
        }
        var menu = new TextMenu();
        FxPlatform.runAndWait(() -> menu.show(field, field.getLayoutBounds(), field.getLayoutBounds(), items, platform == MobileOs.IOS));
        FxPlatform.waitForEvents();
        return new Shown(root, field, menu, items);
    }

    private static Region bar(MobileRoot root) {
        return (Region) root.lookup(".text-menu");
    }

    // the shown items' text, a chevron by its direction
    private static List<String> items(Parent bar) {
        return bar.getChildrenUnmodifiable().stream()
                .filter(node -> node.isVisible() && node.getStyleClass().contains("item"))
                .map(node -> node.getStyleClass().contains("pager") ? node.getStyleClass().contains("next") ? "next" : "previous" : ((Label) node).getText())
                .toList();
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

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

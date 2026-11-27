package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Top app bars page opened from the catalog: the bars' buttons named in the row below each, the selection's count,
 * the pushed pages under a transparent bar and under the system bars, and the menu and the sheet of its dark area. The
 * pushed pages with a contextual bar and a subtitle from the Bars, rows and fields test page.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarsPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    // the bars' buttons did nothing
    @Test
    public void theBarsButtonsShowWhatTheyDid() throws Exception {
        var root = CatalogTest.startSampler(393, 852);
        CatalogTest.open(CatalogTest.split(root), "Top app bars");
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var content = ((Shell) root.getContent()).getCurrentPage().getContent();
            var bars = content.lookupAll(".top-app-bar").stream().map(TopAppBar.class::cast).toList();
            var lasts = content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                    .filter(row -> "Last action".equals(row.getTitle())).toList();
            assertEquals(3, bars.size());
            assertEquals(List.of("None", "None", "None"), lasts.stream().map(ListItem::getValue).toList());
            ((IconButton) bars.get(0).getNavigation()).fire();
            assertEquals("Back", lasts.get(0).getValue());
            ((IconButton) bars.get(0).getActions().getFirst()).fire();
            assertEquals("Action", lasts.get(0).getValue());
            bars.get(0).getOverflowItems().getFirst().fire();
            assertEquals("Rename", lasts.get(0).getValue());
            assertEquals("Subtitle", bars.get(1).getSubtitle());
            ((IconButton) bars.get(1).getNavigation()).fire();
            assertEquals("Back", lasts.get(1).getValue());

            var selection = bars.get(2);
            assertEquals("2 selected", selection.getTitle());
            var third = content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                    .filter(row -> "Item 3".equals(row.getTitle())).findFirst().orElseThrow();
            third.fireEvent(new ActionEvent());
            assertEquals("3 selected", selection.getTitle());
            ((Button) selection.getActions().getFirst()).fire();
            assertEquals("Delete 3", lasts.get(2).getValue());
            ((Button) selection.getNavigation()).fire();
            assertEquals("0 selected", selection.getTitle());
            assertTrue(selection.getActions().getFirst().isDisabled(), "nothing to delete");
            assertEquals("Cancel", lasts.get(2).getValue());
            root.getScene().getWindow().hide();
        });
    }

    @Test
    public void sectionsOpenWithoutErrors() throws Exception {
        var errors = new CopyOnWriteArrayList<Throwable>();
        var handler = FxTester.runAndWait(() -> Thread.currentThread().getUncaughtExceptionHandler());
        FxTester.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> errors.add(error)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
                var checks = CatalogTest.startSampler(393, 852);
                CatalogTest.openCheck(checks, "Bars, rows and fields");
                var shell = (Shell) checks.getContent();
                Node content = FxTester.runAndWait(() -> shell.getCurrentPage().getContent());

                fire(content, "Selection mode");
                FxTester.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    var bar = page.getTopAppBar();
                    assertEquals("Modules", bar.getTitle(), platform + " pushed");
                    ((Switch) page.getContent().lookup(".switch")).setSelected(true);
                    assertTrue(bar.isContextual(), platform + " contextual");
                    assertEquals("2 selected", bar.getTitle(), platform.name());
                });
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertTrue(shell.back(), platform + " back ends the selection");
                    assertSame(page, shell.getCurrentPage(), platform + " on the page");
                    assertFalse(page.getTopAppBar().isContextual(), platform + " not contextual");
                    assertFalse(((Switch) page.getContent().lookup(".switch")).isSelected(), platform + " the switch off");
                    assertTrue(shell.back(), platform + " back to the bars");
                });
                FxTester.waitForEvents();

                fire(content, "Subtitle");
                FxTester.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertEquals("20 online", page.getTopAppBar().getSubtitle(), platform + " pushed");
                    var below = (Label) page.getContent().lookup(".large-title > .subtitle");
                    assertEquals("20 online", below.getText(), platform + " below the large title");
                    assertTrue(below.getParent().isVisible(), platform + " at rest");
                    assertTrue(shell.back(), platform + " back to the bars");
                    checks.getScene().getWindow().hide();
                });
                FxTester.waitForEvents();

                var root = CatalogTest.startSampler(393, 852);
                CatalogTest.open(CatalogTest.split(root), "Top app bars");
                FxTester.waitForEvents();
                var bars = (Shell) root.getContent();
                Node onPage = FxTester.runAndWait(() -> bars.getCurrentPage().getContent());
                fire(onPage, "Transparent bar");
                FxTester.runAndWait(() -> {
                    var page = bars.getCurrentPage();
                    assertTrue(page.isTopAppBarTransparent(), platform.name());
                    assertTrue(page.getTopContentInset() > 0, platform + " inset " + page.getTopContentInset());
                    var first = page.getContent().lookup(".label");
                    var bar = page.getTopAppBar();
                    assertTrue(sceneMinY(first) >= Nodes.sceneBounds(bar).getMaxY() - 0.5,
                            platform + " the first row below the bar");
                    assertTrue(bars.back(), platform + " back to the bars");
                });
                FxTester.waitForEvents();
                fire(onPage, "Under the system bars");
                FxTester.runAndWait(() -> {
                    var page = bars.getCurrentPage();
                    assertTrue(page.isExtendsUnderSystemBars(), platform.name());
                    assertTrue(page.getContent().lookup(".image-region") != null, platform + " the photos");
                    assertTrue(bars.back(), platform + " back to the bars");
                });
                FxTester.waitForEvents();

                Node dark = FxTester.runAndWait(() -> onPage.lookup(".dark-scheme"));
                var menu = FxTester.runAndWait(() -> (MenuButton) dark.lookup(".menu-button"));
                FxTester.runAndWait(menu::show);
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    assertTrue(menu.isShowing(), platform + " the menu");
                    menu.hide();
                });
                FxTester.waitForEvents();
                fire(dark, "Sheet");
                FxTester.runAndWait(() -> {
                    var sheet = shownSheet(root);
                    assertTrue(inDarkScheme(sheet), platform + " the sheet in the dark scheme");
                    sheet.hide();
                    root.getScene().getWindow().hide();
                });
                FxTester.waitForEvents();
            }
        } finally {
            FxTester.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler(handler));
        }
        assertEquals(List.of(), errors);
    }

    private static void fire(Node content, String text) {
        FxTester.runAndWait(() -> content.lookupAll(".button").stream()
                .filter(button -> button instanceof Button && text.equals(((Button) button).getText()))
                .map(Button.class::cast).findFirst().orElseThrow().fire());
        FxTester.waitForEvents();
    }

    private static BottomSheet shownSheet(MobileRoot root) {
        return root.lookupAll(".bottom-sheet").stream()
                .filter(sheet -> sheet instanceof BottomSheet bottom && bottom.isShowing())
                .map(BottomSheet.class::cast).findFirst().orElseThrow();
    }

    // the modal sheet that holds it takes the class
    private static boolean inDarkScheme(Node overlay) {
        for (Node node = overlay; node != null; node = node.getParent()) {
            if (node.getStyleClass().contains("dark-scheme")) {
                return true;
            }
        }
        return false;
    }

    private static double sceneMinY(Node node) {
        return Nodes.sceneBounds(node).getMinY();
    }

}

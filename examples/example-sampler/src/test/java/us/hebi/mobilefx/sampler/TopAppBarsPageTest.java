package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TopAppBar;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Top app bars page opened from the catalog: the bars' buttons named in the row below each, the selection's count,
 * the pushed page under a transparent bar, and the menu and the sheet of its dark area. The pushed pages with a
 * contextual bar and a subtitle from the Bars, rows and fields test page.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarsPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    // the bars' buttons did nothing
    @Test
    public void theBarsButtonsShowWhatTheyDid() throws Exception {
        var root = CatalogTest.startSampler(393, 852);
        CatalogTest.open(CatalogTest.split(root), "Top app bars");
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var content = ((Shell) root.getContent()).getCurrentPage().getContent();
            var bars = content.lookupAll(".top-app-bar").stream().map(TopAppBar.class::cast).toList();
            var lasts = content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                    .filter(row -> "Last action".equals(row.getTitle())).map(row -> (Label) row.getTrailing()).toList();
            assertEquals(3, bars.size());
            assertEquals(List.of("None", "None", "None"), lasts.stream().map(Label::getText).toList());
            ((IconButton) bars.get(0).getNavigation()).fire();
            assertEquals("Back to Robots", lasts.get(0).getText());
            ((IconButton) bars.get(0).getActions().getFirst()).fire();
            assertEquals("Add module", lasts.get(0).getText());
            bars.get(0).getOverflowItems().getFirst().fire();
            assertEquals("Rename", lasts.get(0).getText());
            assertEquals("3 modules, connected", bars.get(1).getSubtitle());
            ((IconButton) bars.get(1).getNavigation()).fire();
            assertEquals("Back to Robots", lasts.get(1).getText());

            var selection = bars.get(2);
            assertEquals("2 Selected", selection.getTitle());
            var elbow = content.lookupAll(".list-item").stream().map(ListItem.class::cast)
                    .filter(row -> "Elbow".equals(row.getTitle())).findFirst().orElseThrow();
            elbow.fireEvent(new ActionEvent());
            assertEquals("3 Selected", selection.getTitle());
            ((Button) selection.getActions().getFirst()).fire();
            assertEquals("Delete 3", lasts.get(2).getText());
            ((Button) selection.getNavigation()).fire();
            assertEquals("0 Selected", selection.getTitle());
            assertTrue(selection.getActions().getFirst().isDisabled(), "nothing to delete");
            assertEquals("Cancel", lasts.get(2).getText());
            root.getScene().getWindow().hide();
        });
    }

    @Test
    public void sectionsOpenWithoutErrors() throws Exception {
        var errors = new CopyOnWriteArrayList<Throwable>();
        var handler = FxPlatform.runAndWait(() -> Thread.currentThread().getUncaughtExceptionHandler());
        FxPlatform.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> errors.add(error)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                var checks = CatalogTest.startSampler(393, 852);
                CatalogTest.openCheck(checks, "Bars, rows and fields");
                var shell = (Shell) checks.getContent();
                var content = FxPlatform.runAndWait(() -> shell.getCurrentPage().getContent());

                fire(content, "Selection mode");
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    var bar = page.getTopAppBar();
                    assertEquals("Modules", bar.getTitle(), platform + " pushed");
                    ((Switch) page.getContent().lookup(".switch")).setSelected(true);
                    assertTrue(bar.isContextual(), platform + " contextual");
                    assertEquals("2 selected", bar.getTitle(), platform.name());
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertTrue(shell.back(), platform + " back ends the selection");
                    assertSame(page, shell.getCurrentPage(), platform + " on the page");
                    assertFalse(page.getTopAppBar().isContextual(), platform + " not contextual");
                    assertFalse(((Switch) page.getContent().lookup(".switch")).isSelected(), platform + " the switch off");
                    assertTrue(shell.back(), platform + " back to the bars");
                });
                FxPlatform.waitForEvents();

                fire(content, "Subtitle");
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertEquals("20 online", page.getTopAppBar().getSubtitle(), platform + " pushed");
                    var below = (Label) page.getContent().lookup(".large-title > .subtitle");
                    assertEquals("20 online", below.getText(), platform + " below the large title");
                    assertTrue(below.getParent().isVisible(), platform + " at rest");
                    assertTrue(shell.back(), platform + " back to the bars");
                    checks.getScene().getWindow().hide();
                });
                FxPlatform.waitForEvents();

                var root = CatalogTest.startSampler(393, 852);
                CatalogTest.open(CatalogTest.split(root), "Top app bars");
                FxPlatform.waitForEvents();
                var bars = (Shell) root.getContent();
                var onPage = FxPlatform.runAndWait(() -> bars.getCurrentPage().getContent());
                fire(onPage, "Open the arm");
                FxPlatform.runAndWait(() -> {
                    var page = bars.getCurrentPage();
                    assertTrue(page.isTopAppBarTransparent(), platform.name());
                    assertTrue(page.getTopContentInset() > 0, platform + " inset " + page.getTopContentInset());
                    var first = page.getContent().lookup(".label");
                    var bar = page.getTopAppBar();
                    assertTrue(sceneMinY(first) >= bar.localToScene(bar.getLayoutBounds()).getMaxY() - 0.5,
                            platform + " the first row below the bar");
                    assertTrue(bars.back(), platform + " back to the bars");
                });
                FxPlatform.waitForEvents();

                var dark = FxPlatform.runAndWait(() -> onPage.lookup(".dark-scheme"));
                var menu = FxPlatform.runAndWait(() -> (MenuButton) dark.lookup(".menu-button"));
                FxPlatform.runAndWait(menu::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertTrue(menu.isShowing(), platform + " the menu");
                    menu.hide();
                });
                FxPlatform.waitForEvents();
                fire(dark, "Details");
                FxPlatform.runAndWait(() -> {
                    var sheet = shownSheet(root);
                    assertTrue(inDarkScheme(sheet), platform + " the sheet in the dark scheme");
                    sheet.hide();
                    root.getScene().getWindow().hide();
                });
                FxPlatform.waitForEvents();
            }
        } finally {
            FxPlatform.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler(handler));
        }
        assertEquals(List.of(), errors);
    }

    private static void fire(Node content, String text) {
        FxPlatform.runAndWait(() -> content.lookupAll(".button").stream()
                .filter(button -> button instanceof Button && text.equals(((Button) button).getText()))
                .map(Button.class::cast).findFirst().orElseThrow().fire());
        FxPlatform.waitForEvents();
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
        return node.localToScene(node.getLayoutBounds()).getMinY();
    }

}

package us.hebi.mobile.ui.sampler;

import javafx.application.Application;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.BottomSheet;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;
import us.hebi.mobile.ui.controls.MobileTheme.Animations;
import us.hebi.mobile.ui.controls.Shell;
import us.hebi.mobile.ui.controls.Switch;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 0.1 checks page opened from Settings: its sheet with content, the contextual bar of a pushed page, the pushed
 * page with a subtitle, the one under a transparent bar, and the menu and the sheet of its dark-scheme container
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class ReleaseChecksPageTest {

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

    @Test
    public void sectionsOpenWithoutErrors() throws Exception {
        var errors = new CopyOnWriteArrayList<Throwable>();
        var handler = FxPlatform.runAndWait(() -> Thread.currentThread().getUncaughtExceptionHandler());
        FxPlatform.runAndWait(() -> Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> errors.add(error)));
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
                var root = CatalogTest.startSampler(393, 852);
                CatalogTest.openCheck(root, "0.1 checks");
                var shell = (Shell) root.getContent();
                var content = FxPlatform.runAndWait(() -> shell.getCurrentPage().getContent());

                fire(content, "Tags in a sheet");
                FxPlatform.runAndWait(() -> {
                    var sheet = shownSheet(root);
                    assertNotNull(sheet.lookup(".chip"), platform + " the chips in the sheet");
                    sheet.hide();
                });
                FxPlatform.waitForEvents();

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
                    assertTrue(shell.back(), platform + " back to the checks");
                });
                FxPlatform.waitForEvents();

                fire(content, "Subtitle");
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertEquals("20 online", page.getTopAppBar().getSubtitle(), platform + " pushed");
                    var below = (Label) page.getContent().lookup(".large-title > .subtitle");
                    assertEquals("20 online", below.getText(), platform + " below the large title");
                    assertTrue(below.getParent().isVisible(), platform + " at rest");
                    assertTrue(shell.back(), platform + " back to the checks");
                });
                FxPlatform.waitForEvents();

                fire(content, "Transparent bar");
                FxPlatform.runAndWait(() -> {
                    var page = shell.getCurrentPage();
                    assertTrue(page.isTopAppBarTransparent(), platform.name());
                    assertTrue(page.getTopContentInset() > 0, platform + " inset " + page.getTopContentInset());
                    var first = page.getContent().lookup(".label");
                    var bar = page.getTopAppBar();
                    assertTrue(sceneMinY(first) >= bar.localToScene(bar.getLayoutBounds()).getMaxY() - 0.5,
                            platform + " the first row below the bar");
                    assertTrue(shell.back(), platform + " back to the checks");
                });
                FxPlatform.waitForEvents();

                var dark = FxPlatform.runAndWait(() -> content.lookup(".dark-scheme"));
                var menu = FxPlatform.runAndWait(() -> (MenuButton) dark.lookup(".menu-button"));
                FxPlatform.runAndWait(menu::show);
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertTrue(menu.isShowing(), platform + " the menu");
                    menu.hide();
                });
                FxPlatform.waitForEvents();
                fire(dark, "Sheet");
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

package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.testing.FxTester;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler as the store build starts it, without the test pages, the CSS reload, the logs and the mark of dev mode
 * in the catalog's bar, which the tests' dev mode shows
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class DevModeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> Application.setUserAgentStylesheet(null));
    }

    @Test
    public void storeBuildHasNoDeveloperTools() throws Exception {
        long reloads = reloadThreads();
        var out = System.out;
        var printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        MobileRoot root;
        try {
            var safeArea = FxTester.runAndWait(() -> new SimpleObjectProperty<>(MobileTheme.getSystemSafeArea()));
            root = CatalogTest.startSampler(393, 852, new Sampler(MobileOs.current(), () -> safeArea, false));
        } finally {
            System.setOut(out);
        }
        assertFalse(printed.toString(StandardCharsets.UTF_8).contains("sampler"), printed.toString(StandardCharsets.UTF_8));
        assertEquals(reloads, reloadThreads(), "no CSS reload");
        FxTester.runAndWait(() -> assertNull(mark(root)));

        FxTester.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var titles = root.lookupAll(".list-item").stream().map(row -> ((ListItem) row).getTitle()).toList();
            assertTrue(titles.contains("Frame counter"), titles.toString());
            assertTrue(titles.contains("Outline slow paths"), titles.toString());
            assertTrue(titles.contains("Export pages..."), titles.toString());
            assertFalse(titles.contains("Test pages"), titles.toString());
        });
    }

    @Test
    public void devModeMarksTheCatalog() throws Exception {
        assertTrue(DevMode.ON, "the pom's surefire setting");
        var root = CatalogTest.startSampler(393, 852);
        FxTester.runAndWait(() -> assertNotNull(mark(root)));
    }

    private static Node mark(MobileRoot root) {
        return root.lookupAll(".icon").stream()
                .filter(node -> "Development mode".equals(node.getAccessibleText()))
                .findFirst().orElse(null);
    }

    private static long reloadThreads() {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().equals("css-reload")).count();
    }

}

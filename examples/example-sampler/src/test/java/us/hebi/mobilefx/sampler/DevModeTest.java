package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.scene.AccessibleAction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The store build of the sampler starts without the test pages, the CSS reload, and the logs. The tests run in dev
 * mode, which has the test pages.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class DevModeTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @Test
    public void storeBuildHasNoDeveloperTools() throws Exception {
        long reloads = reloadThreads();
        var out = System.out;
        var printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        MobileRoot root;
        try {
            root = CatalogPageTest.startSampler(393, 852, new Sampler(MobileOs.current(), false));
        } finally {
            System.setOut(out);
        }
        assertFalse(printed.toString(StandardCharsets.UTF_8).contains("sampler"), printed.toString(StandardCharsets.UTF_8));
        assertEquals(reloads, reloadThreads(), "no CSS reload");

        FxTestToolkit.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var titles = root.lookupAll(".list-item").stream().map(row -> ((ListItem) row).getTitle()).toList();
            assertTrue(titles.contains("Frame counter"), titles.toString());
            assertTrue(titles.contains("Outline slow paths"), titles.toString());
            assertTrue(titles.contains("Export pages..."), titles.toString());
            assertFalse(titles.contains("Test pages"), titles.toString());
        });
    }

    @Test
    public void devModeHasTheTestPages() throws Exception {
        assertTrue(DevMode.ON, "the pom's surefire setting");
        var root = CatalogPageTest.startSampler(393, 852);
        FxTestToolkit.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var titles = root.lookupAll(".list-item").stream().map(row -> ((ListItem) row).getTitle()).toList();
            assertTrue(titles.contains("Test pages"), titles.toString());
        });
    }

    private static long reloadThreads() {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().equals("css-reload")).count();
    }

}

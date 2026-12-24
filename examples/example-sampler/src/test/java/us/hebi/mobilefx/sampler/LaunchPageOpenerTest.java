package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The page set in sampler-launch.properties opens at the start like after a tap on its row. The file has the catalog
 * name or the file name of the export. A demo opens in full screen, and a test page on the Settings tab. An unknown
 * name or an empty file leaves the Showcase open.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class LaunchPageOpenerTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterEach
    public void restoreOut() {
        System.setOut(out);
    }

    @AfterAll
    public static void reset() {
        SamplerExport.directory = null;
        FxTestToolkit.resetTheme();
    }

    @Test
    public void opensThePageByItsCatalogName() throws Exception {
        var root = start("page=Dialogs and snackbars\n");
        waitForLog("sampler: launch page Dialogs and snackbars");
        FxTestToolkit.runAndWait(() -> assertEquals("Dialogs and snackbars", title(root)));
        assertNull(FxTestToolkit.runAndWait(() -> root.lookup(".full-screen-cover .shell")), "no demo");
    }

    @FxTest
    public void opensTheDemoByItsFileName() throws Exception {
        var root = start("page=native-maps\n");
        waitForLog("sampler: launch page Native Maps");
        assertNotNull(CatalogPageTest.openDemo(root));
    }

    @FxTest
    public void opensTheDemoByItsExportName() throws Exception {
        var root = start("page=native-maps-demo\n");
        waitForLog("sampler: launch page Native Maps");
        assertNotNull(CatalogPageTest.openDemo(root));
    }

    @Test
    public void opensAPatternOnTheShowcase() throws Exception {
        var root = start("page=product-catalog\n");
        waitForLog("sampler: launch page Product Catalog");
        FxTestToolkit.runAndWait(() -> {
            assertEquals("Showcase", shell(root).getSelectedTab().getText());
            assertEquals("Product Catalog", title(root));
        });
        assertNull(FxTestToolkit.runAndWait(() -> root.lookup(".full-screen-cover .shell")), "no demo");
    }

    @Test
    public void opensATestPageOnTheSettingsTab() throws Exception {
        var root = start("page=long-list\n");
        waitForLog("sampler: launch page Long list");
        FxTestToolkit.runAndWait(() -> {
            assertEquals("Settings", shell(root).getSelectedTab().getText());
            assertEquals("Long list", title(root));
        });
    }

    @Test
    public void unknownNameLeavesTheShowcase() throws Exception {
        var root = start("page=Teapot\n");
        assertTrue(printed().contains("sampler: launch page Teapot not found\n"), printed());
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertInstanceOf(ShowcasePage.class, ((ListDetailPage) shell(root).getCurrentPage()).getList()));
    }

    @Test
    public void emptyFileCountsAsNone() throws Exception {
        var root = start("");
        FxTestToolkit.waitForEvents();
        assertFalse(printed().contains("launch page"), printed());
        FxTestToolkit.runAndWait(() -> assertInstanceOf(ShowcasePage.class, ((ListDetailPage) shell(root).getCurrentPage()).getList()));
    }

    // the sampler on a phone started with the file in its support directory, its log kept until the test ends
    private MobileRoot start(String properties) throws Exception {
        SamplerExport.directory = directory;
        Files.writeString(directory.resolve("sampler-launch.properties"), properties);
        System.setOut(new PrintStream(log, true, StandardCharsets.UTF_8));
        return CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
    }

    // the line once the page shows, after the first layout
    private void waitForLog(String line) throws Exception {
        FxTestToolkit.waitFor(() -> printed().contains(line + "\n"));
    }

    private String printed() {
        return log.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static String title(MobileRoot root) {
        return shell(root).getCurrentPage().getTopAppBar().getTitle();
    }

    private static Shell shell(MobileRoot root) {
        return (Shell) root.getContent();
    }

    private final PrintStream out = System.out;
    private final ByteArrayOutputStream log = new ByteArrayOutputStream();

    @TempDir
    Path directory;

}

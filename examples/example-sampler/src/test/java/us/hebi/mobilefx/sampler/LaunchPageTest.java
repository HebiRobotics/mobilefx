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
import us.hebi.mobilefx.testing.FxTester;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The page that sampler-launch.properties names opens at the start as a tap on its row would, by its catalog name or
 * its export's file name, a demo over the catalog and a test page on the Settings tab, and an unknown name or an empty
 * file leave the catalog
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class LaunchPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterEach
    public void restoreOut() {
        System.setOut(out);
    }

    @AfterAll
    public static void reset() {
        SamplerExport.directory = null;
        FxTester.resetTheme();
    }

    @Test
    public void opensThePageByItsCatalogName() throws Exception {
        var root = start("page=Dialogs and snackbars\n");
        waitForLog("sampler: launch page Dialogs and snackbars");
        FxTester.runAndWait(() -> assertEquals("Dialogs and snackbars", title(root)));
        assertNull(FxTester.runAndWait(() -> root.lookup(".full-screen-cover .shell")), "no demo");
    }

    @Test
    public void opensTheDemoByItsFileName() throws Exception {
        var root = start("page=native-maps\n");
        waitForLog("sampler: launch page Native Maps");
        assertNotNull(CatalogTest.openDemo(root));
    }

    @Test
    public void opensTheDemoByItsExportName() throws Exception {
        var root = start("page=native-maps-demo\n");
        waitForLog("sampler: launch page Native Maps");
        assertNotNull(CatalogTest.openDemo(root));
    }

    @Test
    public void opensAPatternOnTheShowcase() throws Exception {
        var root = start("page=product-catalog\n");
        waitForLog("sampler: launch page Product Catalog");
        FxTester.runAndWait(() -> {
            assertEquals("Showcase", shell(root).getSelectedTab().getText());
            assertEquals("Product Catalog", title(root));
        });
        assertNull(FxTester.runAndWait(() -> root.lookup(".full-screen-cover .shell")), "no demo");
    }

    @Test
    public void opensATestPageOnTheSettingsTab() throws Exception {
        var root = start("page=long-list\n");
        waitForLog("sampler: launch page Long list");
        FxTester.runAndWait(() -> {
            assertEquals("Settings", shell(root).getSelectedTab().getText());
            assertEquals("Long list", title(root));
        });
    }

    @Test
    public void unknownNameLeavesTheShowcase() throws Exception {
        var root = start("page=Teapot\n");
        assertTrue(printed().contains("sampler: launch page Teapot not found\n"), printed());
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertInstanceOf(Showcase.class, ((ListDetailPage) shell(root).getCurrentPage()).getList()));
    }

    @Test
    public void emptyFileCountsAsNone() throws Exception {
        var root = start("");
        FxTester.waitForEvents();
        assertFalse(printed().contains("launch page"), printed());
        FxTester.runAndWait(() -> assertInstanceOf(Showcase.class, ((ListDetailPage) shell(root).getCurrentPage()).getList()));
    }

    // the sampler on a phone started with the file in its support directory, its log kept until the test ends
    private MobileRoot start(String properties) throws Exception {
        SamplerExport.directory = directory;
        Files.writeString(directory.resolve("sampler-launch.properties"), properties);
        System.setOut(new PrintStream(log, true, StandardCharsets.UTF_8));
        return CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
    }

    // the line once the page shows, after the first layout
    private void waitForLog(String line) throws Exception {
        FxTester.waitFor(10, TimeUnit.SECONDS, () -> printed().contains(line + "\n"));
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

package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The licenses of the library and the app in rows that open the license text, and the texts that the library includes
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class LicensesPageTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void rowsFollowTheLicenses() {
        FxTestToolkit.runAndWait(() -> {
            var page = new LicensesPage("Sampler", "1.0", null);
            page.getLicenses().add(new LicensesPage.License("Android robot", "Creative Commons Attribution 3.0", "Google", null));
            shell(page, 400);

            var rows = new ArrayList<>(rows(page));
            if (LicensesPage.createGraalVmLicense(System.getProperty("java.vendor.version", "")) != null) {
                assertTrue(rows.remove(3).getTitle().contains("GraalVM"), "the GraalVM that runs the tests after OpenJDK");
            }
            assertEquals(List.of("MobileFX", "OpenJFX", "OpenJDK", "AtlantaFX", "Roboto", "Material Color Utilities", "Android robot"),
                    rows.stream().map(ListItem::getTitle).toList());
            assertEquals(List.of("Apache License 2.0", "GPLv2 with Classpath Exception", "GPLv2 with Classpath Exception",
                            "MIT License", "SIL Open Font License 1.1", "Apache License 2.0", "Creative Commons Attribution 3.0"),
                    rows.stream().map(ListItem::getSubtitle).toList());
            assertEquals("Open source licenses", page.getTopAppBar().getTitle());

            var header = page.getList().getContent().lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
            assertTrue(header.containsAll(List.of("Sampler", "1.0", "Powered by MobileFX")), header.toString());
        });
    }

    @FxTest
    public void rowOpensItsText() {
        FxTestToolkit.runAndWait(() -> {
            var page = new LicensesPage("Sampler", null, null);
            shell(page, 400);
            rows(page).getFirst().getOnAction().handle(new ActionEvent());

            var detail = page.getDetail();
            assertNotNull(detail);
            assertEquals("MobileFX", detail.getTopAppBar().getTitle());
            var texts = ((ScrollPane) detail.getContent()).getContent().lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
            assertEquals("Copyright 2026 HEBI Robotics", texts.getFirst());
            assertTrue(texts.getLast().contains("Apache License"));
            assertFalse(texts.getLast().contains("\r"), "line ends of the jar's text");
            assertTrue(texts.getLast().contains("\"License\" shall mean the terms and conditions for use, reproduction, and distribution"),
                    "a paragraph in one line");
        });
    }

    @FxTest
    public void reTapKeepsTheShownText() {
        FxTestToolkit.runAndWait(() -> {
            var page = new LicensesPage("Sampler", null, null);
            shell(page, 1000);
            assertTrue(page.isTiled());
            var rows = rows(page);
            rows.getFirst().getOnAction().handle(new ActionEvent());
            var shown = page.getDetail();

            rows.getFirst().getOnAction().handle(new ActionEvent());
            assertSame(shown, page.getDetail(), "the shown row keeps its page");

            rows.get(1).getOnAction().handle(new ActionEvent());
            assertEquals("OpenJFX", page.getDetail().getTopAppBar().getTitle());
            rows.getFirst().getOnAction().handle(new ActionEvent());
            assertNotSame(shown, page.getDetail(), "a row shown earlier opens anew");
        });
    }

    @FxTest
    public void libraryTextsLoad() {
        FxTestToolkit.runAndWait(() -> {
            for (LicensesPage.License license : new LicensesPage("Sampler", null, null).getLicenses()) {
                assertFalse(license.getText().isBlank(), license.getName());
            }
        });
    }

    @Test
    public void graalVmRowFollowsTheBuilder() {
        var oracle = LicensesPage.createGraalVmLicense("Oracle GraalVM 25.5.5.0.3+1.1");
        assertEquals("GraalVM Free Terms and Conditions", oracle.getLicenseName());
        assertTrue(oracle.getText().contains("GraalVM Free Terms and Conditions (GFTC)"));
        assertEquals("GPLv2 with Classpath Exception", LicensesPage.createGraalVmLicense("GraalVM CE 25.0.1+8.1").getLicenseName());
        assertNull(LicensesPage.createGraalVmLicense("Temurin-25.0.1+8"));
        assertNull(LicensesPage.createGraalVmLicense(""));
    }

    @Test
    public void textsAreReadOnce() {
        var licenses = new LicensesPage.License[]{
                LicensesPage.License.fromResource("OpenJFX", "", null, LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt"),
                LicensesPage.License.fromResource("OpenJDK", "", null, LicensesPage.class, "licenses/gpl-2.0-classpath-exception.txt")};
        assertSame(licenses[0].getText(), licenses[1].getText());
        assertThrows(UncheckedIOException.class, () -> LicensesPage.License.fromResource("", "", null, LicensesPage.class, "licenses/missing.txt"));
    }

    @Test
    public void reflowKeepsHeadersAndBlocks() {
        assertTrue(reflow("licenses/apache-2.0.txt").startsWith("Apache License\nVersion 2.0, January 2004\nhttp://www.apache.org/licenses/\n\n"));
        assertTrue(reflow("licenses/gpl-2.0-classpath-exception.txt").contains("Foundation, Inc.\n51 Franklin Street"));
        var ofl = reflow("theme/fonts/OFL.txt");
        assertTrue(ofl.contains("\n\nSIL OPEN FONT LICENSE Version 1.1 - 26 February 2007\n\nPREAMBLE\n\n"
                + "The goals of the Open Font License (OFL) are to stimulate worldwide development"), ofl);
        assertFalse(ofl.contains("---"));
    }

    private static List<ListItem> rows(LicensesPage page) {
        return page.getList().getContent().lookupAll(".list-item").stream().map(ListItem.class::cast).toList();
    }

    private static String reflow(String resource) {
        return LicensesPage.reflow(LicensesPage.License.fromResource("", "", null, LicensesPage.class, resource).getText());
    }

    private static Shell shell(Page page, double width) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var scene = new Scene(new MobileRoot(shell), width, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        scene.getPreferences().setReducedMotion(true);
        MobileRoot.of(shell).applyCss();
        MobileRoot.of(shell).layout();
        return shell;
    }

}

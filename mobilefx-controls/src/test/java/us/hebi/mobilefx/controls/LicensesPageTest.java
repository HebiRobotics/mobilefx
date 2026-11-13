package us.hebi.mobilefx.controls;

import javafx.event.ActionEvent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The library's licenses and the app's in rows that open their text, and the texts the library carries
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class LicensesPageTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void rowsFollowTheLicenses() {
        FxPlatform.runAndWait(() -> {
            var page = new LicensesPage("Sampler", "1.0", null);
            page.getLicenses().add(new LicensesPage.License("Android robot", "Creative Commons Attribution 3.0", "Google", null));
            shell(page, 400);

            var rows = rows(page);
            assertEquals(List.of("MobileFX", "OpenJFX", "OpenJDK", "material-color-utilities", "AtlantaFX", "Roboto", "Android robot"),
                    rows.stream().map(ListItem::getTitle).toList());
            assertEquals(List.of("Apache License 2.0", "GPLv2 with Classpath Exception", "GPLv2 with Classpath Exception",
                            "Apache License 2.0", "MIT License", "SIL Open Font License 1.1", "Creative Commons Attribution 3.0"),
                    rows.stream().map(ListItem::getSubtitle).toList());
            assertEquals("Open source licenses", page.getTopAppBar().getTitle());

            var header = page.getList().getContent().lookupAll(".label").stream().map(node -> ((Label) node).getText()).toList();
            assertTrue(header.containsAll(List.of("Sampler", "1.0", "Powered by MobileFX")), header.toString());
        });
    }

    @TestFx
    public void rowOpensItsText() {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void libraryTextsLoad() {
        FxPlatform.runAndWait(() -> {
            for (LicensesPage.License license : new LicensesPage("Sampler", null, null).getLicenses()) {
                assertFalse(license.getText().isBlank(), license.getName());
            }
        });
    }

    private static List<ListItem> rows(LicensesPage page) {
        return page.getList().getContent().lookupAll(".list-item").stream().map(ListItem.class::cast).toList();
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

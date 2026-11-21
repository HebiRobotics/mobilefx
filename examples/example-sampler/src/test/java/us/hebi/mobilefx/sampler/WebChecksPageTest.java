package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.Scene;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.sampler.WebChecksPage.Check;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The web checks on the desktop, which has no web view: every row pushes its check with the view open and the
 * fixture's failed load shown, and going back closes the view
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebChecksPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void everyRowOpensAndBackClosesItsView() throws Exception {
        var shell = FxTester.runAndWait(WebChecksPage::create);
        var root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> new Scene(root), 393, 852);
        FxTester.waitForEvents();
        var rows = FxTester.runAndWait(() -> shell.getCurrentPage().getContent().lookupAll(".list-item").stream()
                .map(ListItem.class::cast).toList());
        assertEquals(21, rows.size());
        for (var row : rows) {
            var check = FxTester.runAndWait(() -> {
                row.getOnAction().handle(new ActionEvent());
                FxTester.finishTransitions();
                return (Check) shell.getCurrentPage();
            });
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertEquals(row.getTitle(), check.getTopAppBar().getTitle());
                assertFalse(check.getWebView().isClosed(), row.getTitle() + " open");
                if (!row.getTitle().startsWith("Cookies") && !row.getTitle().startsWith("Open native")
                        && !row.getTitle().startsWith("Loads that never")
                        && !row.getTitle().startsWith("Bad certificates")) {
                    assertEquals("load FAILED no web view on the desktop", check.getResult().getText(), row.getTitle());
                }
                assertTrue(shell.back());
                FxTester.finishTransitions();
            });
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> assertTrue(check.getWebView().isClosed(),
                    row.getTitle() + " closed"));
        }
    }

}

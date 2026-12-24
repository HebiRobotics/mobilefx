package us.hebi.mobilefx.sampler;

import javafx.event.ActionEvent;
import javafx.scene.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.sampler.WebChecksPage.Check;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The web checks on the desktop, which has no web view: every row pushes its check with the view open and the
 * fixture's failed load shown, and going back closes the view
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class WebChecksPageTest {

    @Test
    public void everyRowOpensAndBackClosesItsView() throws Exception {
        var shell = FxTestToolkit.runAndWait(WebChecksPage::create);
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        FxTestToolkit.waitForEvents();
        var rows = FxTestToolkit.runAndWait(() -> shell.getCurrentPage().getContent().lookupAll(".list-item").stream()
                .map(ListItem.class::cast).toList());
        assertEquals(22, rows.size());
        for (var row : rows) {
            var check = FxTestToolkit.runAndWait(() -> {
                row.getOnAction().handle(new ActionEvent());
                FxTestToolkit.waitForIdle();
                return (Check) shell.getCurrentPage();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(row.getTitle(), check.getTopAppBar().getTitle());
                assertFalse(check.getWebView().isClosed(), row.getTitle() + " open");
                if (!row.getTitle().startsWith("Cookies") && !row.getTitle().startsWith("Open native")
                        && !row.getTitle().startsWith("Loads that never")
                        && !row.getTitle().startsWith("Bad certificates")) {
                    assertEquals("load FAILED no web view on the desktop", check.getResult().getText(), row.getTitle());
                }
                assertTrue(shell.back());
                FxTestToolkit.waitForIdle();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> assertTrue(check.getWebView().isClosed(),
                    row.getTitle() + " closed"));
        }
    }

}

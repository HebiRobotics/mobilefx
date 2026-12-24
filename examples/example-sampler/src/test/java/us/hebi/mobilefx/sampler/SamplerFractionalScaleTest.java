package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The page of each component beside the catalog at a fractional desktop scale. A page that lays out again on every
 * pulse would redraw the pane at rest.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class SamplerFractionalScaleTest {

    @BeforeAll
    public static void start() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        var root = FxTestToolkit.runAndWait(() -> {
            var sampler = new MobileRoot();
            stage = new Stage();
            stage.setScene(new Scene(sampler, 1536, 960));
            new Sampler(MobileOs.current()).start(sampler);
            stage.show();
            // a 14" 1920x1200 panel at -Dglass.gtk.uiScale=1.25
            stage.setRenderScaleX(1.25);
            stage.setRenderScaleY(1.25);
            return sampler;
        });
        split = CatalogPageTest.components(root);
        FxTestToolkit.waitForEvents();
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.runAndWait(() -> stage.hide());
        FxTestToolkit.resetTheme();
    }

    @Test
    public void pagesSettle() {
        var unsettled = new ArrayList<String>();
        for (var page : Samples.getAll()) {
            if (page.isDemo() || page.getGroup().equals(Samples.CHECKS)) {
                continue;
            }
            CatalogPageTest.open(split, page.getName());
            // a page that loads late lays out once more, one that never comes to rest after every pulse
            int pending = 0;
            for (int i = 0; i < 3; i++) {
                FxTestToolkit.waitForEvents();
                if (FxTestToolkit.runAndWait(() -> stage.getScene().getRoot().isNeedsLayout())) {
                    pending++;
                }
            }
            if (pending == 3) {
                unsettled.add(page.getName());
            }
        }
        assertEquals(new ArrayList<String>(), unsettled, "pages laid out again after the pulses settled");
    }

    private static Stage stage;
    private static ListDetailPage split;

}

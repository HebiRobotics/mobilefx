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
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The catalog beside each component's page at a desktop's fractional scale, where a page that lays out again on every
 * pulse redraws its pane at rest
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class SamplerFractionalScaleTest {

    @BeforeAll
    public static void start() throws Exception {
        FxTester.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> {
            var root = new MobileRoot();
            stage = new Stage();
            stage.setScene(new Scene(root, 1536, 960));
            new Sampler(MobileOs.current()).start(root);
            stage.show();
            // a 14" 1920x1200 panel at -Dglass.gtk.uiScale=1.25
            stage.setRenderScaleX(1.25);
            stage.setRenderScaleY(1.25);
            split = (ListDetailPage) ((Shell) root.getContent()).getCurrentPage();
        });
        FxTester.waitForEvents();
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> stage.hide());
        FxTester.resetTheme();
    }

    @Test
    public void pagesSettle() {
        var unsettled = new ArrayList<String>();
        for (var page : SamplerPages.all()) {
            if (page.isDemo() || page.getGroup().equals(SamplerPages.CHECKS)) {
                continue;
            }
            CatalogTest.open(split, page.getName());
            // a page that loads late lays out once more, one that never settles after every pulse
            int pending = 0;
            for (int i = 0; i < 3; i++) {
                FxTester.waitForEvents();
                if (FxTester.runAndWait(() -> stage.getScene().getRoot().isNeedsLayout())) {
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

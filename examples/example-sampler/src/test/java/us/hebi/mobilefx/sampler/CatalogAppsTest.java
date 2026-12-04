package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.CardGrid;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The catalog's demo cards in two columns from a 360 dp phone to landscape, and in one at the largest text size, where two columns
 * cut their titles short, and section titles that wrap at that size
 *
 * @author Florian Enner
 * @since 29 Nov 2026
 */
@Tag("theme-install")
public class CatalogAppsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void oneColumnAtTheLargestTextSize() throws Exception {
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.useTheme(platform, ColorScheme.LIGHT);
                assertEquals(2, columns(host, 1, 360), platform + " at 1.0");
                assertEquals(2, columns(host, 1.3, 360), platform + " at 1.3");
                assertEquals(1, columns(host, 2, 360), platform + " at 2.0");
                assertEquals(2, columns(host, 1, 412), platform + " on a wider phone");
                assertEquals(2, columns(host, 1, 800), platform + " in landscape");
            }
        } finally {
            FxTester.runAndWait(host::close);
            FxTester.resetTheme();
        }
    }

    @Test
    public void theCardsFitANarrowWindowAtTheLargestTextSize() throws Exception {
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
            var apps = show(host, 3.12, 360);
            FxTester.runAndWait(() -> {
                assertEquals(1, ((CardGrid) apps.lookup(".app-grid")).getColumns());
                assertTrue(apps.getWidth() <= 360, "within the window, not as wide as a column: " + apps.getWidth());
            });
        } finally {
            FxTester.runAndWait(host::close);
            FxTester.resetTheme();
        }
    }

    @Test
    public void sectionTitlesWrapAtTheLargestTextSize() throws Exception {
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
            FxTester.runAndWait(() -> host.setFontScale(3.12));
            var title = FxTester.runAndWait(() -> CatalogApps.title("Platform & Navigation"));
            FxTester.showScene(() -> new Scene(new MobileRoot(new StackPane(new VBox(title)))), 360, 800);
            FxTester.waitForEvents();
            assertEquals("Platform & Navigation", FxTester.runAndWait(() -> ((Text) title.lookup(".text")).getText()),
                    "the whole title, not cut short");
        } finally {
            FxTester.runAndWait(host::close);
            FxTester.resetTheme();
        }
    }

    @Test
    public void previewsGrowWithTheirCards() throws Exception {
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
            assertEquals(96, previewHeight(host, 360), 0.5, "a phone's two columns");
            assertEquals(144, previewHeight(host, 600), 1, "a small tablet's, 0.55 of its width");
            assertEquals(160, previewHeight(host, 1180), 0.5, "a desktop's, at most");
        } finally {
            FxTester.runAndWait(host::close);
            FxTester.resetTheme();
        }
    }

    @Test
    public void rowsAreEquallyTallWhenOneDescriptionWraps() throws Exception {
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            // widths where some descriptions fit one line and another wraps
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.useTheme(platform, ColorScheme.LIGHT);
                var apps = show(host, 1, platform == MobileOs.IOS ? 430 : 412);
                FxTester.runAndWait(() -> {
                    var cards = ((CardGrid) apps.lookup(".app-grid")).getChildren();
                    var heights = cards.stream().map(CatalogAppsTest::textHeight).toList();
                    assertTrue(heights.stream().distinct().count() > 1, platform + ": one description wraps, another does not");
                    for (var card : cards) {
                        assertEquals(cards.get(0).getLayoutBounds().getHeight(), card.getLayoutBounds().getHeight(), 0.5,
                                platform + ": the cards with one-line descriptions as tall as the one that wraps");
                    }
                });
            }
        } finally {
            FxTester.runAndWait(host::close);
            FxTester.resetTheme();
        }
    }

    // the card's last label, its description
    private static double textHeight(Node card) {
        return ((Parent) card).getChildrenUnmodifiable().getLast().lookup(".text").getLayoutBounds().getHeight();
    }

    private static double previewHeight(FakeHost host, double width) throws Exception {
        var apps = show(host, 1, width);
        return FxTester.runAndWait(() -> ((Region) apps.lookup(".app-preview")).getHeight());
    }

    private static int columns(FakeHost host, double scale, double width) throws Exception {
        var apps = show(host, scale, width);
        return FxTester.runAndWait(() -> ((CardGrid) apps.lookup(".app-grid")).getColumns());
    }

    private static CatalogApps show(FakeHost host, double scale, double width) throws Exception {
        FxTester.runAndWait(() -> host.setFontScale(scale));
        var apps = FxTester.runAndWait(() -> new CatalogApps(SamplerPages.all().stream()
                .filter(page -> page.getGroup().equals(SamplerPages.DEMOS)).toList(), page -> {}));
        FxTester.showScene(() -> new Scene(new MobileRoot(new StackPane(apps))), width, 800);
        FxTester.waitForEvents();
        return apps;
    }

}

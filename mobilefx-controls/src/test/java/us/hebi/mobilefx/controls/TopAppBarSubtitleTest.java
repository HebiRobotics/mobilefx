package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The subtitle below the title of the bar and below the medium or large title, similar to the subtitle of
 * UINavigationItem (measured on iOS 27). On Android it follows the top app bars with a subtitle in Compose (material3
 * 1.4.0).
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarSubtitleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // The 54 pt of UINavigationBar. The line of the title ends 24 pt below the top of the bar, and the line of the
    // subtitle starts at 23.67.
    @FxTest
    public void belowTheTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertEquals(54, bar.getHeight(), "UIKit's bar");
            assertEquals(15, title(bar).getFont().getSize());
            assertEquals(12, subtitle(bar).getFont().getSize());
            assertTrue(subtitle(bar).isVisible());
            assertEquals(24, text(title(bar)).getMaxY(), 0.5, "title");
            assertEquals(23.67, text(subtitle(bar)).getMinY(), 0.5, "subtitle");
            assertEquals(bar.getWidth() / 2, centerX(subtitle(bar)), 0.5, "centered");
            assertEquals(bar.getWidth() / 2, centerX(title(bar)), 0.5, "centered");
        });
    }

    // the 28 dp line of Title Large on the 16 dp line of Label Medium, without a gap, centered in the 64 dp row
    @FxTest
    public void belowTheTitleOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.ANDROID, page);
            var bar = page.getTopAppBar();
            assertEquals(64, bar.getHeight(), "the row keeps its height");
            assertEquals(22, title(bar).getFont().getSize());
            assertEquals(12, subtitle(bar).getFont().getSize());
            assertEquals(10 + 28 / 2.0, text(title(bar)).getCenterY(), 0.5, "title's line");
            assertEquals(10 + 28 + 16 / 2.0, text(subtitle(bar)).getCenterY(), 0.5, "subtitle's line");
            assertEquals(text(title(bar)).getMinX(), text(subtitle(bar)).getMinX(), 0.5, "at the title's start");
        });
    }

    // The bar is 125.33 pt high. The 34 pt title has its baseline 39.09 below the top of the band, and the 11 pt
    // subtitle 55.58 below, both at x 16. Once it is collapsed, the bar shows its small title and subtitle instead.
    @FxTest
    public void belowTheLargeTitleOnIos() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : List.of(TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE)) {
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.IOS, page);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var largeTitle = (Label) large.getChildrenUnmodifiable().get(0);
                var largeSubtitle = (Label) large.getChildrenUnmodifiable().get(1);
                double top = large.localToScene(0, 0).getY();
                assertEquals(125.33, bar.getHeight() + large.getHeight(), 0.01, size + " bar at rest");
                assertEquals(71.33, large.getHeight(), 0.01, size + " band");
                assertEquals(34, largeTitle.getFont().getSize(), size.name());
                assertEquals(11, largeSubtitle.getFont().getSize(), size.name());
                assertEquals(top + 39.09 - SF_CENTER * 34, text(largeTitle).getCenterY(), 0.5, size + " title");
                assertEquals(top + 55.58 - SF_CENTER * 11, text(largeSubtitle).getCenterY(), 0.5, size + " subtitle");
                assertEquals(16, text(largeTitle).getMinX(), 0.5, size.name());
                assertEquals(16, text(largeSubtitle).getMinX(), 0.5, size.name());
                assertFalse(title(bar).isVisible() || subtitle(bar).isVisible(), size + " the bar's at rest");

                scrollTo(shell, page.scroll, large.getHeight() + 1);
                assertEquals(1, subtitle(bar).getOpacity(), size.name());
                assertTrue(title(bar).isVisible() && subtitle(bar).isVisible(), size + " scrolled");
                assertEquals(15, title(bar).getFont().getSize(), size.name());
                assertEquals(23.67, text(subtitle(bar)).getMinY(), 0.5, size + " scrolled");
            }
        });
    }

    // The flexible bars of Compose are 136 and 152 dp high. The line of the title is 36 and 44 dp high at the top of
    // the band, since Compose clamps the baseline padding of the subtitle of 24 and 28 dp there. The line of the
    // subtitle is 20 and 24 dp high below it. Once collapsed, the 64 dp row shows the title and subtitle of the small
    // bar.
    @FxTest
    public void belowTheLargeTitleOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            for (var size : List.of(TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE)) {
                boolean medium = size == TopAppBar.TitleSize.MEDIUM;
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.ANDROID, page);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var largeTitle = (Label) large.getChildrenUnmodifiable().get(0);
                var largeSubtitle = (Label) large.getChildrenUnmodifiable().get(1);
                double top = large.localToScene(0, 0).getY();
                double titleLine = medium ? 36 : 44;
                assertEquals(medium ? 136 : 152, bar.getHeight() + large.getHeight(), size + " expanded");
                assertEquals(medium ? 28 : 36, largeTitle.getFont().getSize(), size.name());
                assertEquals(medium ? 14 : 16, largeSubtitle.getFont().getSize(), size.name());
                assertEquals(top + titleLine / 2, text(largeTitle).getCenterY(), 0.5, size + " title's line");
                assertEquals(top + titleLine + (medium ? 20 : 24) / 2.0, text(largeSubtitle).getCenterY(), 0.5, size + " subtitle's line");
                assertEquals(16, text(largeSubtitle).getMinX(), 0.5, size.name());

                scrollTo(shell, page.scroll, large.getHeight() + 1);
                assertEquals(64, bar.getHeight(), size + " collapsed");
                assertTrue(title(bar).isVisible() && subtitle(bar).isVisible(), size + " collapsed");
                assertEquals(12, subtitle(bar).getFont().getSize(), size.name());
                assertEquals(10 + 28 + 16 / 2.0, text(subtitle(bar)).getCenterY(), 0.5, size + " collapsed");
            }
        });
    }

    // UINavigationBar stays 54 pt high at every text size. The line of the title ends 24 pt below its top and the
    // subtitle starts at 23.67. Both keep the XXL size from XXXL on (iOS 27 at Large, XXXL, and AX5).
    @FxTest
    public void barKeepsItsHeightAtLargerTextOnIos() {
        FxTestToolkit.runAndWait(() -> {
            for (double body : new double[]{17, 23, 53}) {
                var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
                shell(MobileOs.IOS, body / 17, page);
                var bar = page.getTopAppBar();
                String size = "Body " + body;
                double top = bar.localToScene(0, bar.snappedTopInset()).getY();
                assertEquals(54, bar.getHeight(), size);
                assertEquals(body == 17 ? 15 : 19, title(bar).getFont().getSize(), size);
                assertEquals(body == 17 ? 12 : 16, subtitle(bar).getFont().getSize(), size);
                assertTrue(text(subtitle(bar)).getMinY() >= text(title(bar)).getMaxY() - 0.01, size + " apart");
                assertEquals(top + 24, text(title(bar)).getMaxY(), 0.5, size + " title's line");
                assertEquals(top + 23.67, text(subtitle(bar)).getMinY(), 0.5, size + " subtitle's line");
            }
        });
    }

    // As a Column in Compose, both lines are centered in the 64 dp row. At a font scale of 2.0 the fonts are 35 and
    // 24 sp, which is larger than the line heights of Title Large and Label Medium.
    @FxTest
    public void linesStayCenteredAtLargerTextOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            for (double scale : new double[]{1, 2}) {
                var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
                shell(MobileOs.ANDROID, scale, page);
                var bar = page.getTopAppBar();
                double top = bar.localToScene(0, bar.snappedTopInset()).getY();
                assertEquals(64, bar.getHeight(), scale + " the row keeps its height");
                assertTrue(text(subtitle(bar)).getMinY() >= text(title(bar)).getMaxY() - 0.01, scale + " apart");
                assertEquals(top + 32, (text(title(bar)).getMinY() + text(subtitle(bar)).getMaxY()) / 2, 0.5, scale + " centered");
            }
        });
    }

    // the height of the band at Large, XXXL, AX2, and AX5, and the baselines of the title and the subtitle as measured
    // below its top
    @FxTest
    public void largeTitleGrowsOnIos() {
        double[][] sizes = {
                // Body, band, title, its baseline, subtitle, its baseline
                {17, 71.33, 34, 39.09, 11, 55.58},
                {23, 80.17, 40, 42.05, 17, 64.21},
                {33, 96.17, 48, 51.23, 24, 80.03},
                {53, 127.00, 60, 67.16, 40, 111.22}
        };
        FxTestToolkit.runAndWait(() -> {
            for (double[] size : sizes) {
                var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
                shell(MobileOs.IOS, size[0] / 17, page);
                var large = page.getTopAppBar().getLargeTitle();
                var largeTitle = (Label) large.getChildrenUnmodifiable().get(0);
                var largeSubtitle = (Label) large.getChildrenUnmodifiable().get(1);
                double top = large.localToScene(0, 0).getY();
                String body = "Body " + size[0];
                assertEquals(size[1], large.getHeight(), 1, body + " band");
                assertEquals(size[2], largeTitle.getFont().getSize(), body);
                assertEquals(size[4], largeSubtitle.getFont().getSize(), body);
                assertEquals(top + size[3] - SF_CENTER * size[2], text(largeTitle).getCenterY(), 0.5, body + " title");
                assertEquals(top + size[5] - SF_CENTER * size[4], text(largeSubtitle).getCenterY(), 0.5, body + " subtitle");
            }
        });
    }

    // the subtitle of a chat ("Online") used to be below the avatar and the title together instead of below the text of
    // the title
    @FxTest
    public void belowTheTitlesTextPastItsGraphic() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
                page.getTopAppBar().setTitleGraphic(new Rectangle(32, 32));
                shell(platform, page);
                var bar = page.getTopAppBar();
                if (platform.isIos()) {
                    assertEquals(centerX(title(bar)), centerX(subtitle(bar)), 0.5, "centered under the text");
                } else {
                    assertEquals(text(title(bar)).getMinX(), text(subtitle(bar)).getMinX(), 0.5, "at the text's start");
                }
            }
        });
    }

    // The select mode of the Files app only shows the count. With a titleView over a large title, UIKit leaves out the
    // subtitle.
    @FxTest
    public void leftOutOfTheContextualBarAndTheTitleView() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
                var shell = shell(platform, page);
                var bar = page.getTopAppBar();
                bar.setContextual(true);
                bar.setTitle("3 selected");
                applyCssAndLayOutTwice(shell);
                assertFalse(subtitle(bar).isVisible(), platform + " contextual");
                assertEquals(platform.isIos() ? 17 : 22, title(bar).getFont().getSize(), platform + " contextual");
                assertEquals(platform.isIos() ? 44 : 64, bar.getHeight(), platform + " contextual");
                bar.setContextual(false);
                applyCssAndLayOutTwice(shell);
                assertTrue(subtitle(bar).isVisible(), platform + " back");

                var graphic = new ScrollPage(TopAppBar.TitleSize.LARGE);
                graphic.getTopAppBar().setTitleGraphic(new Rectangle(60, 20));
                var graphicShell = shell(platform, graphic);
                for (double pixels : new double[]{0, 200}) {
                    scrollTo(graphicShell, graphic.scroll, pixels);
                    assertFalse(subtitle(graphic.getTopAppBar()).isVisible(), platform + " title view at " + pixels);
                }
                assertEquals("Arm 1", ((Label) graphic.getTopAppBar().getLargeTitle().getChildrenUnmodifiable().get(1)).getText(),
                        platform + " in the large title");
            }
        });
    }

    @FxTest
    public void noneWhenEmpty() {
        FxTestToolkit.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            page.getTopAppBar().setSubtitle("");
            var shell = shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertEquals(52, bar.getLargeTitle().getHeight());
            scrollTo(shell, page.scroll, 200);
            assertFalse(subtitle(bar).isVisible());
            assertEquals(17, title(bar).getFont().getSize());
            bar.setSubtitle(null);
            applyCssAndLayOutTwice(shell);
            assertFalse(subtitle(bar).isVisible());
        });
    }

    private static Label title(TopAppBar bar) {
        return (Label) bar.lookup(".title");
    }

    private static Label subtitle(TopAppBar bar) {
        return (Label) bar.lookup(".subtitle");
    }

    private static Bounds text(Label label) {
        var text = label.lookup(".text");
        return Nodes.getSceneBounds(text);
    }

    private static double centerX(Label label) {
        return text(label).getCenterX();
    }

    // In a window at the 3x scale of the iPhone, since the layout snaps to its pixels. The window is not shown, so an
    // installed MobileTheme leaves it alone.
    private Shell shell(MobileOs platform, Page page) {
        return shell(platform, 1, page);
    }

    // at the text size of the system, which on iOS is the size of Body divided by 17
    private Shell shell(MobileOs platform, double scale, Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(scale == 1 ? MobileTheme.getStylesheet(platform) : FontScaleStylesheet.of(platform, scale));
        scene.getPreferences().setReducedMotion(true);
        var window = new Stage();
        window.setScene(scene);
        window.setRenderScaleX(3);
        window.setRenderScaleY(3);
        applyCssAndLayOutTwice(shell);
        return shell;
    }

    // the next pulse styles what a layout set
    private static void applyCssAndLayOutTwice(Shell shell) {
        var root = MobileRoot.of(shell);
        for (int pass = 0; pass < 2; pass++) {
            root.applyCss();
            root.layout();
        }
    }

    private static void scrollTo(Shell shell, ScrollPane scroll, double pixels) {
        double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
        scroll.setVvalue(pixels / range);
        shell.layout();
    }

    private static class ScrollPage extends Page {

        ScrollPage(TopAppBar.TitleSize size) {
            super("Modules");
            getTopAppBar().setTitleSize(size);
            getTopAppBar().setSubtitle("Arm 1");
            for (int i = 0; i < 30; i++) {
                var row = new Region();
                row.setPrefHeight(60);
                rows.getChildren().add(row);
            }
            scroll.setFitToWidth(true);
            setContent(scroll);
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

    // [em] from the baseline to the middle of a text, which is half of its ascent minus its descent. The values for SF
    // are not measured.
    private static final double SF_CENTER = (0.953 - 0.241) / 2;

}

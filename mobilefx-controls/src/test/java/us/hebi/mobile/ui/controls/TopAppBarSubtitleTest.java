package us.hebi.mobile.ui.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The subtitle below the bar's title and below the medium or large title, as UINavigationItem's subtitle (measured on
 * iOS 27) and Compose's top app bars with a subtitle (material3 1.4.0)
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarSubtitleTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    // UINavigationBar's 54 pt, the title's baseline 20.17 pt below its top and the subtitle's 15.1 below that, which
    // the themes turn into lines for SF that the texts are centered in
    @TestFx
    public void belowTheTitleOnIos() {
        FxPlatform.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
            shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertEquals(54, bar.getHeight(), "UIKit's bar");
            assertEquals(15, title(bar).getFont().getSize());
            assertEquals(12, subtitle(bar).getFont().getSize());
            assertTrue(subtitle(bar).isVisible());
            assertEquals(20.17 - SF_CENTER * 15, text(title(bar)).getCenterY(), 0.5, "title");
            assertEquals(35.27 - SF_CENTER * 12, text(subtitle(bar)).getCenterY(), 0.5, "subtitle");
            assertEquals(bar.getWidth() / 2, centerX(subtitle(bar)), 0.5, "centered");
            assertEquals(bar.getWidth() / 2, centerX(title(bar)), 0.5, "centered");
        });
    }

    // Title Large's 28 dp line on Label Medium's 16 dp, no gap, centered in the 64 dp row
    @TestFx
    public void belowTheTitleOnAndroid() {
        FxPlatform.runAndWait(() -> {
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

    // the bar 125.33 pt, the title 34 pt with its baseline 39.09 below the band's top, the subtitle 11 pt with its
    // 55.58 below, both at x 16; the bar's own pair once it collapsed
    @TestFx
    public void belowTheLargeTitleOnIos() {
        FxPlatform.runAndWait(() -> {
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
                assertEquals(35.27 - SF_CENTER * 12, text(subtitle(bar)).getCenterY(), 0.5, size + " scrolled");
            }
        });
    }

    // Compose's flexible bars: 136 and 152 dp, the subtitle's baseline 24 and 28 dp above the bottom, its line of 20 and
    // 24 dp below the title's of 32 and 36; collapsed the small bar's pair in the 64 dp row
    @TestFx
    public void belowTheLargeTitleOnAndroid() {
        FxPlatform.runAndWait(() -> {
            for (var size : List.of(TopAppBar.TitleSize.MEDIUM, TopAppBar.TitleSize.LARGE)) {
                boolean medium = size == TopAppBar.TitleSize.MEDIUM;
                var page = new ScrollPage(size);
                var shell = shell(MobileOs.ANDROID, page);
                var bar = page.getTopAppBar();
                var large = bar.getLargeTitle();
                var largeTitle = (Label) large.getChildrenUnmodifiable().get(0);
                var largeSubtitle = (Label) large.getChildrenUnmodifiable().get(1);
                double bottom = large.localToScene(0, large.getHeight()).getY();
                assertEquals(medium ? 136 : 152, bar.getHeight() + large.getHeight(), size + " expanded");
                assertEquals(medium ? 14 : 16, largeSubtitle.getFont().getSize(), size.name());
                double line = bottom - (medium ? 24 : 28) - ROBOTO_CENTER * (medium ? 14 : 16);
                assertEquals(line, text(largeSubtitle).getCenterY(), 0.5, size + " subtitle's line");
                assertEquals(line - (medium ? 20 + 32 : 24 + 36) / 2.0, text(largeTitle).getCenterY(), 0.5, size + " title's line");
                assertEquals(16, text(largeSubtitle).getMinX(), 0.5, size.name());

                scrollTo(shell, page.scroll, large.getHeight() + 1);
                assertEquals(64, bar.getHeight(), size + " collapsed");
                assertTrue(title(bar).isVisible() && subtitle(bar).isVisible(), size + " collapsed");
                assertEquals(12, subtitle(bar).getFont().getSize(), size.name());
                assertEquals(10 + 28 + 16 / 2.0, text(subtitle(bar)).getCenterY(), 0.5, size + " collapsed");
            }
        });
    }

    // the Files app's select mode shows the count alone, UIKit's titleView over a large title leaves the subtitle out
    @TestFx
    public void leftOutOfTheContextualBarAndTheTitleView() {
        FxPlatform.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var page = new ScrollPage(TopAppBar.TitleSize.SMALL);
                var shell = shell(platform, page);
                var bar = page.getTopAppBar();
                bar.setContextual(true);
                bar.setTitle("3 selected");
                settle(shell);
                assertFalse(subtitle(bar).isVisible(), platform + " contextual");
                assertEquals(platform == MobileOs.IOS ? 17 : 22, title(bar).getFont().getSize(), platform + " contextual");
                assertEquals(platform == MobileOs.IOS ? 44 : 64, bar.getHeight(), platform + " contextual");
                bar.setContextual(false);
                settle(shell);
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

    @TestFx
    public void noneWhenEmpty() {
        FxPlatform.runAndWait(() -> {
            var page = new ScrollPage(TopAppBar.TitleSize.LARGE);
            page.getTopAppBar().setSubtitle("");
            var shell = shell(MobileOs.IOS, page);
            var bar = page.getTopAppBar();
            assertEquals(52, bar.getLargeTitle().getHeight());
            scrollTo(shell, page.scroll, 200);
            assertFalse(subtitle(bar).isVisible());
            assertEquals(17, title(bar).getFont().getSize());
            bar.setSubtitle(null);
            settle(shell);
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
        return text.localToScene(text.getLayoutBounds());
    }

    private static double centerX(Label label) {
        return text(label).getCenterX();
    }

    // in a window at the iPhone's 3x, whose pixels the layout snaps to, not shown so an installed MobileTheme leaves it alone
    private Shell shell(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        var window = new Stage();
        window.setScene(scene);
        window.setRenderScaleX(3);
        window.setRenderScaleY(3);
        settle(shell);
        return shell;
    }

    // the next pulse styles what a layout set
    private static void settle(Shell shell) {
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
        }

        @Override
        public Node getContent() {
            return scroll;
        }

        final VBox rows = new VBox();
        final ScrollPane scroll = new ScrollPane(rows);

    }

    // [em] of a text's middle above its baseline, half of its ascent less its descent, SF's not measured
    private static final double SF_CENTER = (0.953 - 0.241) / 2;
    private static final double ROBOTO_CENTER = (0.928 - 0.244) / 2;

}

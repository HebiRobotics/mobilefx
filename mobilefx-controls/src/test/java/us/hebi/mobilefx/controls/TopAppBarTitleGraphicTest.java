package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The title graphic replaces an empty title, centered on iOS like the titleView in UIKit. If there is a title, the
 * graphic goes before the text. Over a medium or large title it is alone in the bar.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarTitleGraphicTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void graphicInPlaceOfAnEmptyTitle() {
        FxTestToolkit.runAndWait(() -> {
            var bar = new TopAppBar();
            var graphic = new Rectangle(60, 20);
            bar.setTitleGraphic(graphic);
            bar.setNavigationIcon(new IconButton(Icons.CHECK, () -> {
            }));
            bar.getActions().setAll(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }));
            layOut(bar, MobileOs.IOS);
            assertSame(graphic, bar.getTitleGraphic());
            assertEquals(393 / 2.0, boundsInBar(bar, graphic).getCenterX(), 0.5, "on the bar's center");
            assertTrue(graphic.isVisible() && bar.lookup(".title").isVisible(), "shown");
        });
    }

    @FxTest
    public void graphicBeforeTheTitle() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var bar = new TopAppBar("Modules");
                var graphic = new Rectangle(20, 20);
                bar.setTitleGraphic(graphic);
                layOut(bar, platform);
                var title = (Region) bar.lookup(".title");
                var text = title.lookup(".text");
                var graphicBounds = boundsInBar(bar, graphic);
                var textBounds = boundsInBar(bar, text);
                assertEquals("Modules", bar.getTitle(), platform.toString());
                assertTrue(graphicBounds.getMaxX() <= textBounds.getMinX(), platform + " before the text");
                assertTrue(graphicBounds.getMinX() >= title.getBoundsInParent().getMinX() - 0.5
                        && textBounds.getMaxX() <= title.getBoundsInParent().getMaxX() + 0.5, platform + " within the title");
            }
        });
    }

    // the select mode of the Files app only shows the close button, the count, and the actions
    @FxTest
    public void hiddenWhileContextual() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var bar = new TopAppBar("Modules");
                var graphic = new Rectangle(20, 20);
                bar.setTitleGraphic(graphic);
                layOut(bar, platform);
                assertTrue(isShown(graphic, bar), platform.toString());

                bar.setContextual(true);
                bar.setTitle("3 selected");
                layOut(bar, platform);
                assertFalse(isShown(graphic, bar), platform + " contextual");

                bar.setContextual(false);
                bar.setTitle("Modules");
                layOut(bar, platform);
                assertTrue(isShown(graphic, bar), platform + " back with the title");
                assertSame(graphic, bar.getTitleGraphic(), platform.toString());
            }
        });
    }

    // As with the titleView in UIKit, the graphic is alone in the bar at every offset. The large title below shows the
    // text or a blank band.
    @FxTest
    public void aloneInTheBarOverALargeTitle() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (var text : List.of("", "Modules")) {
                    var page = new ScrollPage(text);
                    var graphic = new Rectangle(60, 20);
                    page.getTopAppBar().setTitleGraphic(graphic);
                    var shell = shell(platform, page);
                    var bar = page.getTopAppBar();
                    var title = (Label) bar.lookup(".title");
                    var large = bar.getLargeTitle();
                    String of = platform + " \"" + text + "\"";
                    assertEquals(platform.isIos() ? 52 : 56, large.getHeight(), of + " band kept");
                    assertEquals(text, ((Label) large.lookup(".label")).getText(), of);
                    for (double pixels : new double[]{0, large.getHeight() / 2, large.getHeight() + 1}) {
                        page.scroll.setVvalue(pixels / (page.scroll.getContent().getLayoutBounds().getHeight()
                                - page.scroll.getViewportBounds().getHeight()));
                        shell.layout();
                        String at = of + " at " + pixels;
                        assertTrue(isShown(graphic, bar) && title.isVisible(), at + " graphic shown");
                        assertEquals(1, title.getOpacity(), at);
                        assertEquals(ContentDisplay.GRAPHIC_ONLY, title.getContentDisplay(), at + " without the text");
                        assertEquals(pixels < large.getHeight(), large.isVisible(), at + " large title");
                    }
                }
            }
        });
    }

    private static boolean isShown(Node node, TopAppBar bar) {
        for (Node at = node; at != bar; at = at.getParent()) {
            if (at == null || !at.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static void layOut(TopAppBar bar, MobileOs platform) {
        var root = new VBox(bar);
        new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    private static Bounds boundsInBar(TopAppBar bar, Node node) {
        return bar.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
    }

    private static Shell shell(MobileOs platform, Page page) {
        var shell = new Shell();
        shell.addTab("First", Icons.CHECK, page);
        var root = new MobileRoot(shell);
        var scene = new Scene(root, 393, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        // the next pulse styles what the first layout set
        root.applyCss();
        root.layout();
        return shell;
    }

    private static class ScrollPage extends Page {

        ScrollPage(String title) {
            super(title);
            getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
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

}

package us.hebi.mobile.ui.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The title graphic in the title's place while the title is empty, centered on iOS as UIKit's titleView, and before
 * the title's text otherwise
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class TopAppBarTitleGraphicTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void graphicInPlaceOfAnEmptyTitle() {
        FxPlatform.runAndWait(() -> {
            var bar = new TopAppBar();
            var graphic = new Rectangle(60, 20);
            bar.setTitleGraphic(graphic);
            bar.setNavigation(new IconButton(Icons.CHECK, () -> {
            }));
            bar.getActions().setAll(new IconButton(Icons.SEARCH, () -> {
            }), new IconButton(Icons.REFRESH, () -> {
            }));
            layout(bar, MobileOs.IOS);
            assertSame(graphic, bar.getTitleGraphic());
            assertEquals(393 / 2.0, boundsInBar(bar, graphic).getCenterX(), 0.5, "on the bar's center");
            assertTrue(graphic.isVisible() && bar.lookup(".title").isVisible(), "shown");
        });
    }

    @TestFx
    public void graphicBeforeTheTitle() {
        FxPlatform.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var bar = new TopAppBar("Modules");
                var graphic = new Rectangle(20, 20);
                bar.setTitleGraphic(graphic);
                layout(bar, platform);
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

    // the Files app's select mode shows the close, the count and the actions only
    @TestFx
    public void hiddenWhileContextual() {
        FxPlatform.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var bar = new TopAppBar("Modules");
                var graphic = new Rectangle(20, 20);
                bar.setTitleGraphic(graphic);
                layout(bar, platform);
                assertTrue(isShown(graphic, bar), platform.toString());

                bar.setContextual(true);
                bar.setTitle("3 selected");
                layout(bar, platform);
                assertFalse(isShown(graphic, bar), platform + " contextual");

                bar.setContextual(false);
                bar.setTitle("Modules");
                layout(bar, platform);
                assertTrue(isShown(graphic, bar), platform + " back with the title");
                assertSame(graphic, bar.getTitleGraphic(), platform.toString());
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

    private static void layout(TopAppBar bar, MobileOs platform) {
        var root = new VBox(bar);
        new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    private static Bounds boundsInBar(TopAppBar bar, Node node) {
        return bar.sceneToLocal(node.localToScene(node.getBoundsInLocal()));
    }

}

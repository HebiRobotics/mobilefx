package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.testing.FxTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The rows in the ScrollPane of a page are as wide as its viewport, even when the desktop shows a scroll bar. There is
 * no horizontal scroll bar.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class PageScrollPaneTest {

    @FxTest
    public void rowsAtThePageWidth() {
        var rows = new VBox();
        for (int i = 1; i <= 20; i++) {
            rows.getChildren().add(new ListItem("Module " + i));
        }
        var scroll = Page.createScrollPane(rows);
        assertSame(rows, scroll.getContent());
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());

        var root = new StackPane(scroll);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        root.applyCss();
        root.layout();
        assertEquals(scroll.getViewportBounds().getWidth(), rows.getWidth(), 0.5);
        assertTrue(rows.getHeight() > scroll.getViewportBounds().getHeight(), "scrolls up and down");
    }

    @FxTest
    public void barOverTheRowsOnTheDesktop() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                rows.getChildren().add(new ListItem("Module " + i));
            }
            var scroll = Page.createScrollPane(rows);
            var root = new StackPane(scroll);
            var scene = new Scene(root, 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            root.applyCss();
            root.layout();
            var bar = (ScrollBar) scroll.lookup(".scroll-bar:vertical");
            assertTrue(bar.isVisible(), platform.toString());
            assertEquals(393, rows.getWidth(), platform + " as wide as on a phone");
            assertEquals(393, scroll.getViewportBounds().getWidth(), platform.toString());
            assertEquals(393, bar.getBoundsInParent().getMaxX(), 0.5, platform + " over the rows' end");
        }
    }

    @FxTest
    public void groupedScrollPaneMakesAGroupedPage() {
        var scroll = Page.createGroupedScrollPane(new VBox(new ListGroup("Group", new ListItem("Row"))));
        assertTrue(scroll.getStyleClass().contains("grouped"));
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());
        assertTrue(new Page("Grouped", scroll).isGrouped());
        assertFalse(new Page("Plain", Page.createScrollPane(new VBox())).isGrouped());
    }

}

package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Pagination;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * On iOS the Pagination only shows page dots of 8 px. This depends on PaginationSkin, which sizes the buttons from the
 * font of the arrow.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class PageDotsTest {

    @FxTest
    public void dotsWithoutArrowsOrNumbers() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var pagination = new Pagination(5, 1);
            pagination.setPageFactory(index -> new Label("Page " + index));
            var root = new StackPane(pagination);
            var scene = new Scene(root, 300, 200);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            root.layout();
            var dots = pagination.lookupAll(".number-button");
            assertEquals(5, dots.size());
            for (var dot : dots) {
                assertEquals(8, ((Region) dot).getWidth());
                assertEquals(8, ((Region) dot).getHeight());
            }
            assertFalse(pagination.lookup(".left-arrow-button").isVisible());
            assertFalse(pagination.lookup(".page-information").isVisible());
        });
    }

}

package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The trailing node of a header sits at the end inside the padding, on the baseline of the title. A long title wraps or
 * truncates before the node, and the header is at rest after one pulse.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
public class ListSectionTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void trailingNodeSitsAtTheEndAndTheTitleStopsBeforeIt() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var title = "A title long enough to run past the tag at the end of a narrow header";
                var tag = new Label("ListView");
                var header = new ListSection(title);
                header.setTrailing(tag);
                var root = new VBox(header);
                var scene = new Scene(root, 240, 200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();

                var end = tag.getBoundsInParent();
                assertSame(header, tag.getParent(), platform.name());
                assertEquals(header.getWidth() - header.snappedRightInset(), end.getMaxX(), 0.5, platform.name());
                var text = (Text) header.lookup(".text");
                assertTrue(text.getBoundsInParent().getMaxX() <= end.getMinX(), platform + " title before the tag");
                assertTrue(text.getBoundsInParent().getMaxY() <= header.getHeight() - header.snappedBottomInset() + 0.5,
                        platform + " wrapped title inside the header");
                assertEquals(text.getLayoutY() + text.getLayoutBounds().getMinY() + text.getBaselineOffset(),
                        tag.getLayoutY() + tag.getBaselineOffset(), 0.5, platform + " baseline");

                header.setText("Short");
                root.layout();
                assertEquals(root.getWidth() - header.snappedRightInset(), tag.getBoundsInParent().getMaxX(), 0.5,
                        platform + " a short title's tag at the row's end");

                FxTestToolkit.runLayoutPulse(scene);
                assertFalse(header.isNeedsLayout(), platform + " after a pulse");

                header.setTrailing(null);
                assertNull(tag.getParent(), platform.name());
                assertFalse(header.getChildrenUnmodifiable().contains(tag), platform.name());
            });
        }
    }

}

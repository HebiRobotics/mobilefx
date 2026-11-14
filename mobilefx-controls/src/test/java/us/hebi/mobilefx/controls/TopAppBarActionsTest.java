package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The actions centered in the bar's height, also where the bar is taller than its buttons
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class TopAppBarActionsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    // Material's 64 dp bar around its 48 dp icon buttons, which sat 8 px high
    @FxTest
    public void actionsCenteredInTheBar() {
        FxTester.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                var bar = new TopAppBar("Modules");
                var action = new IconButton(Icons.SEARCH, () -> {
                });
                bar.getActions().add(action);
                var root = new VBox(bar);
                new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                double top = bar.snappedTopInset();
                double center = top + (bar.getHeight() - top - bar.snappedBottomInset()) / 2;
                assertEquals(center, centerInBar(bar, action), 0.5, platform.toString());
            }
        });
    }

    private static double centerInBar(TopAppBar bar, Node node) {
        return bar.sceneToLocal(node.localToScene(node.getLayoutBounds())).getCenterY();
    }

}

package us.hebi.mobile.ui.controls;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The style class center-aligned as Compose's CenterAlignedTopAppBar: the title and its text in the middle of the bar, not of the
 * room between a navigation button and two actions; iOS centers it anyway
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class TopAppBarCenteredTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void titleOnTheBarsCenter() {
        FxPlatform.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (boolean centered : new boolean[]{false, true}) {
                    var bar = new TopAppBar("Modules");
                    var navigation = new IconButton(Icons.CHECK, () -> {
                    });
                    bar.setNavigation(navigation);
                    bar.getActions().setAll(new IconButton(Icons.SEARCH, () -> {
                    }), new IconButton(Icons.REFRESH, () -> {
                    }));
                    if (centered) {
                        bar.getStyleClass().add("center-aligned");
                    }
                    var root = new VBox(bar);
                    new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    root.applyCss();
                    root.layout();
                    var title = (Region) bar.lookup(".title");
                    var bounds = title.getBoundsInParent();
                    String name = platform + (centered ? " centered" : "");
                    if (centered || platform == MobileOs.IOS) {
                        assertEquals(393 / 2.0, bounds.getCenterX(), 0.5, name);
                    } else {
                        assertEquals(0, title.getTranslateX(), name);
                        assertTrue(bounds.getMinX() >= navigation.getBoundsInParent().getMaxX(), name + " after the navigation");
                        assertTrue(bounds.getCenterX() < 393 / 2.0 - 1, name + " at the start");
                    }
                }
            }
        });
    }

    @TestFx
    public void titleOnTheBarsCenterWithOneAction() {
        FxPlatform.runAndWait(() -> {
            var bar = new TopAppBar("Centered");
            bar.getStyleClass().add("center-aligned");
            bar.setNavigation(new IconButton(Icons.CLOSE, () -> {
            }));
            bar.getActions().setAll(new IconButton(Icons.CHECK, () -> {
            }));
            var root = new VBox(bar);
            new Scene(root, 360, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            root.layout();
            var title = (Region) bar.lookup(".title");
            assertEquals(360 / 2.0, title.getBoundsInParent().getCenterX(), 0.5, "the title");
            var text = title.lookup(".text");
            assertEquals(360 / 2.0, bar.sceneToLocal(text.localToScene(text.getBoundsInLocal())).getCenterX(), 0.5, "its text");
        });
    }

}

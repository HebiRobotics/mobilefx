package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The style class center-aligned works like CenterAlignedTopAppBar in Compose. The title and its text are in the middle
 * of the bar, even if the navigation button and the two actions leave uneven room. iOS always centers the title. If the
 * buttons would cover it, it is centered between them.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class TopAppBarCenteredTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void titleOnTheBarsCenter() {
        FxTestToolkit.runAndWait(() -> {
            for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
                for (boolean centered : new boolean[]{false, true}) {
                    var bar = new TopAppBar("Modules");
                    var navigation = new IconButton(Icons.CHECK, () -> {
                    });
                    bar.setNavigationIcon(navigation);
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
                    if (centered || platform.isIos()) {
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

    @FxTest
    public void titleBetweenTheButtonsWhereTheyWouldCoverIt() {
        FxTestToolkit.runAndWait(() -> {
            for (var text : List.of("Browse", "Recently Deleted Items")) {
                var bar = new TopAppBar(text);
                bar.setNavigationIcon(new IconButton(Icons.CHECK, () -> {
                }));
                bar.getActions().setAll(new IconButton(Icons.SEARCH, () -> {
                }), new IconButton(Icons.REFRESH, () -> {
                }), new IconButton(Icons.CLOSE, () -> {
                }), new IconButton(Icons.CHECK, () -> {
                }));
                var root = new VBox(bar);
                new Scene(root, 393, 700).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                root.applyCss();
                root.layout();
                var title = (Region) bar.lookup(".title");
                var bounds = title.getBoundsInParent();
                double left = ((Region) bar.lookup(".navigation")).getBoundsInParent().getMaxX();
                double right = ((Region) bar.lookup(".actions")).getBoundsInParent().getMinX();
                assertTrue(393 / 2.0 + title.prefWidth(-1) / 2 > right, text + " would be covered on the bar's center");
                assertEquals((left + right) / 2, bounds.getCenterX(), 0.5, text);
                assertTrue(bounds.getMinX() >= left - 0.5 && bounds.getMaxX() <= right + 0.5, text + " between the buttons");
            }
        });
    }

    @FxTest
    public void titleOnTheBarsCenterWithOneAction() {
        FxTestToolkit.runAndWait(() -> {
            var bar = new TopAppBar("Centered");
            bar.getStyleClass().add("center-aligned");
            bar.setNavigationIcon(new IconButton(Icons.CLOSE, () -> {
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

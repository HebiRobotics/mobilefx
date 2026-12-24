package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The actions are centered in the height of the bar, also where the bar is taller than its buttons
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class TopAppBarActionsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    // the 64 dp bar in Material is taller than its 48 dp icon buttons, which must not sit 8 px too high
    @FxTest
    public void actionsCenteredInTheBar() {
        FxTestToolkit.runAndWait(() -> {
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

    // text buttons in UINavigationBar grow to at most 21 pt like its title, and without this limit they would have the
    // 34 pt of Body
    @FxTest
    public void textButtonsCappedOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var bar = new TopAppBar("Modules");
            var cancel = new Button("Cancel");
            var delete = new Button("Delete");
            bar.setNavigationIcon(cancel);
            bar.getActions().add(delete);
            var root = new VBox(bar);
            new Scene(root, 393, 700).setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 2));
            root.applyCss();
            assertEquals(21, cancel.getFont().getSize(), "navigation");
            assertEquals(21, delete.getFont().getSize(), "action");
        });
    }

    // a pull-down button in the bar has the same limit, and the items of its menu stay at Body
    @FxTest
    public void menuButtonsCappedOnIos() throws Exception {
        var menu = FxTestToolkit.runAndWait(() -> new MenuButton("Edit", null, new MenuItem("Copy")));
        FxTestToolkit.showScene(() -> {
            var bar = new TopAppBar("Modules");
            bar.getActions().add(menu);
            var scene = new Scene(new VBox(bar), 393, 700);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 2));
            return scene;
        }, 393, 700);
        FxTestToolkit.waitForEvents();
        try {
            FxTestToolkit.runAndWait(() -> assertEquals(21, menu.getFont().getSize(), "button"));
            FxTestToolkit.runAndWait(menu::show);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var popup = Window.getWindows().stream()
                        .filter(window -> window instanceof ContextMenu context && context.getOwnerNode() == menu)
                        .findFirst().orElseThrow();
                var label = (Label) popup.getScene().getRoot().lookup(".menu-item .label");
                assertEquals(34, label.getFont().getSize(), "item");
            });
        } finally {
            FxTestToolkit.runAndWait(menu::hide);
        }
    }

    private static double centerInBar(TopAppBar bar, Node node) {
        return bar.sceneToLocal(Nodes.getSceneBounds(node)).getCenterY();
    }

}

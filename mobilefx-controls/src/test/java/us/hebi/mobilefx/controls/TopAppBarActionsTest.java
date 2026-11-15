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

    // UINavigationBar's text buttons grow to 21 pt as its title, the bar's Cancel and Delete sat at Body's 34
    @FxTest
    public void textButtonsCappedOnIos() {
        FxTester.runAndWait(() -> {
            var bar = new TopAppBar("Modules");
            var cancel = new Button("Cancel");
            var delete = new Button("Delete");
            bar.setNavigation(cancel);
            bar.getActions().add(delete);
            var root = new VBox(bar);
            new Scene(root, 393, 700).setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, 2));
            root.applyCss();
            assertEquals(21, cancel.getFont().getSize(), "navigation");
            assertEquals(21, delete.getFont().getSize(), "action");
        });
    }

    // a pull-down in the bar is a bar button item, its menu's items stay at Body
    @FxTest
    public void menuButtonsCappedOnIos() throws Exception {
        var menu = FxTester.runAndWait(() -> new MenuButton("Edit", null, new MenuItem("Copy")));
        FxTester.showScene(() -> {
            var bar = new TopAppBar("Modules");
            bar.getActions().add(menu);
            var scene = new Scene(new VBox(bar), 393, 700);
            scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, 2));
            return scene;
        }, 393, 700);
        FxTester.waitForEvents();
        try {
            FxTester.runAndWait(() -> assertEquals(21, menu.getFont().getSize(), "button"));
            FxTester.runAndWait(menu::show);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                var popup = Window.getWindows().stream()
                        .filter(window -> window instanceof ContextMenu context && context.getOwnerNode() == menu)
                        .findFirst().orElseThrow();
                var label = (Label) popup.getScene().getRoot().lookup(".menu-item .label");
                assertEquals(34, label.getFont().getSize(), "item");
            });
        } finally {
            FxTester.runAndWait(menu::hide);
        }
    }

    private static double centerInBar(TopAppBar bar, Node node) {
        return bar.sceneToLocal(node.localToScene(node.getLayoutBounds())).getCenterY();
    }

}

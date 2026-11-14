package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A BottomSheet's own content: below what came before, edge to edge across the sheet, and scrolling with the sheet
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
public class SheetContentTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void belowWhatCameBeforeEdgeToEdge() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                // six cells of 80 px that do not fit one row of the 400 px sheet
                var cells = new FlowPane();
                for (int i = 0; i < 6; i++) {
                    cells.getChildren().add(cell(80, 56));
                }
                var bottomSheet = new BottomSheet("Reaction").message("Pick one").content(cells);
                assertSame(cells, bottomSheet.getChildren().getLast(), platform.name());
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var message = bottomSheet.lookup(".message");
                assertTrue(bounds(cells).getMinY() >= bounds(message).getMaxY() - 0.5, platform + " below the message");
                assertEquals(bounds(scroll(sheet)).getWidth(), cells.getWidth(), 0.5, platform + " edge to edge");
                assertEquals(112, cells.getHeight(), 0.5, platform + " wraps to a second row");
            });
        }
    }

    @FxTest
    public void scrollsWithTheSheet() {
        for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var content = new StackPane();
                var root = root(platform, content);
                var bottomSheet = new BottomSheet("Tall").content(cell(100, 2000));
                var sheet = ModalSheet.show(content, bottomSheet, null);
                layOut(root);
                var scroll = scroll(sheet);
                assertEquals(HEIGHT * 0.92, scroll.getHeight(), 0.5, platform + " up to most of the screen");
                assertTrue(scroll.getContent().getLayoutBounds().getHeight() > scroll.getViewportBounds().getHeight(),
                        platform + " scrolls in the sheet");
            });
        }
    }

    private static Region cell(double width, double height) {
        var cell = new Region();
        cell.setMinSize(width, height);
        cell.setPrefSize(width, height);
        return cell;
    }

    private static MobileRoot root(MobileOs platform, Node content) {
        var root = new MobileRoot(content);
        var scene = new Scene(root, WIDTH, HEIGHT);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        layOut(root);
        return root;
    }

    private static void layOut(MobileRoot root) {
        root.applyCss();
        root.resize(WIDTH, HEIGHT);
        root.layout();
        root.applyCss();
        root.layout();
    }

    private static ScrollPane scroll(ModalSheet sheet) {
        return (ScrollPane) sheet.lookup(".sheet-scroll");
    }

    private static Bounds bounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    private static final double WIDTH = 400;
    private static final double HEIGHT = 800;

}

package us.hebi.mobilefx.host;

import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.NativeViewHandle;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.host.internal.NativeViewHole;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A touch belongs to the native view whose hole JavaFX picks where it goes down: an interactive one that no node
 * covers there
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeViewPickTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void installHole() {
        FxTester.runAndWait(() -> MobileTheme.Host.setSystemHole(NativeViewHole::new, null));
    }

    @AfterEach
    public void removeHole() {
        FxTester.runAndWait(() -> {
            // FxTester's shared stage would show the view and the field to later classes' screen readers
            if (scene != null) {
                TextInputTest.hide(scene.getRoot());
            }
            MobileTheme.Host.setSystemHole(null, null);
        });
    }

    @Test
    public void interactiveViewClaims() throws Exception {
        show();
        FxTester.runAndWait(() -> {
            assertEquals(7, pick(100, 120));
            assertEquals(0, pick(20, 120), "outside");
            assertEquals(0, pick(100, 300), "outside");
        });
    }

    @Test
    public void viewThatIsNotInteractiveLeavesItToJavaFx() throws Exception {
        show();
        FxTester.runAndWait(() -> {
            view.setInteractive(false);
            assertEquals(0, pick(100, 120));
            view.setInteractive(true);
            assertEquals(7, pick(100, 120));
        });
    }

    @Test
    public void nodeOverTheViewKeepsIt() throws Exception {
        var root = show();
        FxTester.runAndWait(() -> {
            var cover = new Rectangle(80, 110, 40, 20);
            root.getChildren().add(cover);
            FxTester.layoutPulse(scene);
            assertEquals(0, pick(100, 120));
            assertEquals(7, pick(150, 120), "beside the node");
            cover.setMouseTransparent(true);
            assertEquals(7, pick(100, 120));
        });
    }

    @Test
    public void touchOnTheViewTakesTheFocusFromAText() throws Exception {
        var root = show();
        FxTester.runAndWait(() -> {
            var field = new TextField();
            field.relocate(50, 20);
            root.getChildren().add(field);
            FxTester.layoutPulse(scene);
            field.requestFocus();
            assertEquals(0, touch(20, 120), "outside");
            assertTrue(field.isFocused(), "outside");
            assertEquals(7, touch(100, 120));
            assertFalse(field.isFocused());
            assertEquals(7, touch(100, 120), "hit tested again");
            assertSame(root, scene.getFocusOwner());
        });
    }

    private Pane show() throws Exception {
        view = FxTester.runAndWait(() -> MobileFx.nativeView(NativeViewHandle.of(7)));
        view.setLayoutX(50);
        view.setLayoutY(100);
        view.setPrefSize(200, 100);
        var root = new Pane(view);
        scene = FxTester.showScene(() -> new Scene(root, 300, 400), 300, 400);
        FxTester.runAndWait(() -> FxTester.layoutPulse(scene));
        return root;
    }

    // a point of the scene on the screen
    private int pick(double x, double y) {
        return HostBridge.pickNativeView(scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + y);
    }

    private int touch(double x, double y) {
        return HostBridge.touchNativeView(scene.getWindow().getX() + scene.getX() + x, scene.getWindow().getY() + scene.getY() + y);
    }

    private NativeView view;
    private Scene scene;

}

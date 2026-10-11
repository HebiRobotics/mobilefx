package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Both themes select SwitchSkin for ToggleButtons with the class switch, the thumb crosses the
 * track and a tap toggles
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SwitchSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void themesSelectTheSkin() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var plain = new ToggleButton("plain");
                plain.getStyleClass().add("switch");
                var library = new Switch();
                layOut(platform, plain, library);
                assertInstanceOf(SwitchSkin.class, plain.getSkin(), platform.name());
                assertInstanceOf(SwitchSkin.class, library.getSkin(), platform.name());
                assertEquals(platform == MobileOs.IOS ? 51 : 52, track(library).getWidth(), platform.name());
                assertEquals(platform == MobileOs.IOS ? 44 : 48, library.getHeight(), platform.name() + " touch target");
            });
        }
    }

    @Test
    public void thumbCrossesTheTrack() throws Exception {
        FxPlatform.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            assertEquals(0, thumb(off).getTranslateX());
            // 51 wide, 2 padding on each side, 27 thumb
            assertEquals(20, thumb(on).getTranslateX());
            on.setSelected(false);
            assertEquals(0, thumb(on).getTranslateX());
        });
    }

    @Test
    public void tapToggles() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            assertTrue(control.isArmed());
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
            assertTrue(control.isSelected());
            assertEquals(20, thumb(control).getTranslateX());
            // released somewhere else
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 200));
            assertTrue(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    private static void layOut(MobileOs platform, Node... nodes) {
        var root = new StackPane();
        for (Node node : nodes) {
            root.getChildren().add(new StackPane(node));
        }
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        // the thumb jumps
        scene.getPreferences().setReducedMotion(true);
        // the first pass creates the skin
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static StackPane track(ToggleButton control) {
        return (StackPane) control.lookup(".track");
    }

    private static Node thumb(ToggleButton control) {
        return control.lookup(".thumb");
    }

    // at x in the control, vertically in its middle, as the event carries scene coordinates
    private static MouseEvent mouse(Node control, EventType<MouseEvent> type, double x) {
        var scene = control.localToScene(x, control.getLayoutBounds().getHeight() / 2);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Both themes select SwitchSkin for ToggleButtons with the class switch, the thumb crosses the
 * track, a tap toggles, a drag toggles past the middle, the iOS knob stretches while held and Material's
 * thumb grows in its state layer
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

    @Test
    public void dragTogglesPastTheMiddle() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var control = new Switch();
                layOut(platform, control);
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 15));
                assertEquals(0, thumb(control).getTranslateX(), platform + " within the slop");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
                assertTrue(thumb(control).getTranslateX() > 0, platform + " follows the finger");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
                assertTrue(control.isSelected(), platform.name());
                // not far enough back, stays on and returns to its end
                double end = thumb(control).getTranslateX();
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 40));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 30));
                assertTrue(thumb(control).getTranslateX() < end, platform.name());
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 30));
                assertTrue(control.isSelected(), platform.name());
                assertEquals(end, thumb(control).getTranslateX(), platform.name());
                // released off the switch after a drag still counts
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 40));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, -100));
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, -100));
                assertFalse(control.isSelected(), platform.name());
                assertEquals(0, thumb(control).getTranslateX(), platform.name());
            });
        }
    }

    @Test
    public void verticalMoveDoesNotDrag() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 22, 60));
            assertEquals(0, thumb(control).getTranslateX(), "more down than across");
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40, 60));
            assertEquals(0, thumb(control).getTranslateX(), "still more down than across");
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40, 200));
            assertFalse(control.isSelected());
        });
    }

    @Test
    public void scrollEndingOnTheSwitchDoesNotToggle() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 10, 60));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 12, 22));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 12, 22));
            assertFalse(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    @Test
    public void canceledDragGoesBack() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertTrue(thumb(control).getTranslateX() > 0);
            Event.fireEvent(thumb(control), new Event(Gestures.CANCELED));
            assertFalse(control.isArmed());
            assertEquals(0, thumb(control).getTranslateX());
            // the release goes to the gesture that took over, a stray one does nothing
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertFalse(control.isSelected());
        });
    }

    // a scroller disarms the buttons under the finger before it cancels them, a carousel only disarms them
    @Test
    public void disarmedDragGoesBack() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertTrue(thumb(control).getTranslateX() > 0);
            control.disarm();
            assertEquals(0, thumb(control).getTranslateX(), "the knob where the track is");
            Event.fireEvent(thumb(control), new Event(Gestures.CANCELED));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertFalse(control.isSelected(), "the rest of the touch is not the switch's");
            assertEquals(0, thumb(control).getTranslateX());

            // the next drag commits
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertTrue(control.isSelected());
            assertEquals(20, thumb(control).getTranslateX());
        });
    }

    // the knob's drag is the switch's, a scroller around it hears of it once and the switch does not cancel itself
    @Test
    public void knobDragCancelsTheOthers() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new Switch();
            layOut(MobileOs.IOS, control);
            var canceled = new int[1];
            control.getParent().addEventHandler(Gestures.CANCELED, event -> canceled[0]++);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10, 20));
            // a vertical scroll that starts on the switch is not the knob's
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 12, 40));
            assertEquals(0, canceled[0]);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 25));
            control.fireEvent(mouse(control, MouseEvent.MOUSE_DRAGGED, 40));
            assertEquals(1, canceled[0]);
            assertTrue(control.isArmed());
            assertTrue(thumb(control).getTranslateX() > 0);
            control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 40));
            assertTrue(control.isSelected());
        });
    }

    @Test
    public void iosKnobStretchesWhileHeld() throws Exception {
        FxPlatform.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.IOS, off, on);
            for (Switch control : new Switch[]{off, on}) {
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.getScene().getRoot().applyCss();
                control.getScene().getRoot().layout();
                assertEquals(34, ((Region) thumb(control)).getWidth());
            }
            // towards the other end, 47 px of content
            assertEquals(0, thumb(off).getTranslateX());
            assertEquals(13, thumb(on).getTranslateX());
            off.fireEvent(mouse(off, MouseEvent.MOUSE_RELEASED, 10));
            off.getScene().getRoot().applyCss();
            off.getScene().getRoot().layout();
            assertEquals(27, ((Region) thumb(off)).getWidth());
            assertEquals(20, thumb(off).getTranslateX());
        });
    }

    @Test
    public void androidThumbGrowsInItsStateLayerWhileHeld() throws Exception {
        FxPlatform.runAndWait(() -> {
            var off = new Switch();
            var on = new Switch();
            on.setSelected(true);
            layOut(MobileOs.ANDROID, off, on);
            for (Switch control : new Switch[]{off, on}) {
                var thumb = (Region) thumb(control);
                String name = control.isSelected() ? "on" : "off";
                assertTrue(thumb.getScaleX() < 1, name);
                assertEquals(0, thumb.getBackground().getOutsets().getLeft(), name);
                control.fireEvent(mouse(control, MouseEvent.MOUSE_PRESSED, 10));
                control.getScene().getRoot().applyCss();
                assertEquals(1, thumb.getScaleX(), name);
                assertEquals(1, thumb.getScaleY(), name);
                var outsets = thumb.getBackground().getOutsets();
                assertEquals(40, thumb.getWidth() + outsets.getLeft() + outsets.getRight(), name + " state layer");
                assertEquals(40, thumb.getHeight() + outsets.getTop() + outsets.getBottom(), name + " state layer");
                control.fireEvent(mouse(control, MouseEvent.MOUSE_RELEASED, 10));
                control.getScene().getRoot().applyCss();
                assertTrue(thumb.getScaleX() < 1, name + " released");
                assertEquals(0, thumb.getBackground().getOutsets().getLeft(), name + " released");
            }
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
        return mouse(control, type, x, control.getLayoutBounds().getHeight() / 2);
    }

    private static MouseEvent mouse(Node control, EventType<MouseEvent> type, double x, double y) {
        var scene = control.localToScene(x, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

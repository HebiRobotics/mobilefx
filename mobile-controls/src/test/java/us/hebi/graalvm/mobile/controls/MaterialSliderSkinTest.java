package us.hebi.graalvm.mobile.controls;

import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's sliders get Material 3's tracks with a gap around the handle and the stop dot, and
 * over the handle a bubble with the value while a snapping one is pressed
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MaterialSliderSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void onlyAndroid() throws Exception {
        FxPlatform.runAndWait(() -> {
            var android = new Slider();
            layOut(android, MobileOs.ANDROID);
            assertInstanceOf(MaterialSliderSkin.class, android.getSkin());
            var ios = new Slider();
            layOut(ios, MobileOs.IOS);
            assertEquals(CupertinoSliderSkin.class, ios.getSkin().getClass());
        });
    }

    @Test
    public void tracksAroundTheHandle() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, MobileOs.ANDROID);
            var thumb = part(slider, "thumb");
            var active = part(slider, "active-track");
            var inactive = part(slider, "inactive-track");
            var stop = part(slider, "stop");
            assertEquals(4, thumb.getWidth());
            assertEquals(44, thumb.getHeight());
            assertEquals(16, active.getHeight());
            double handle = thumb.getLayoutX() + 2;
            assertEquals(handle - 8, active.getLayoutX() + active.getWidth(), 1);
            assertEquals(handle + 8, inactive.getLayoutX(), 1);
            // the dot in the middle of the track's rounded end
            double end = inactive.getLayoutX() + inactive.getWidth();
            assertEquals(end - 8, stop.getLayoutX() + 2, 1);
            assertEquals(active.getLayoutY() + 8, stop.getLayoutY() + 2, 1);
            assertTrue(stop.isVisible());
            // follows the thumb without a layout pass
            slider.setValue(100);
            assertFalse(stop.isVisible(), "covered by the handle at the end");
            assertFalse(inactive.isVisible());
        });
    }

    @Test
    public void tapJumps() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, MobileOs.ANDROID);
            var track = part(slider, "track");
            var scene = track.localToScene(0.75 * track.getWidth(), track.getHeight() / 2);
            track.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, scene.getX(), scene.getY(), scene.getX(), scene.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
            assertEquals(75, slider.getValue(), 0.5);
            var thumb = part(slider, "thumb");
            assertEquals(track.getLayoutX() + 0.75 * track.getWidth(), thumb.getLayoutX() + 2, 1, "there at once");
            assertEquals(thumb.getLayoutX() - 6, part(slider, "active-track").getLayoutX() + part(slider, "active-track").getWidth(), 1);
        });
    }

    @Test
    public void verticalFillsFromTheBottom() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 25);
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(200);
            layOut(slider, MobileOs.ANDROID);
            var thumb = part(slider, "thumb");
            var active = part(slider, "active-track");
            var inactive = part(slider, "inactive-track");
            double handle = thumb.getLayoutY() + 2;
            assertEquals(handle + 8, active.getLayoutY(), 1);
            assertEquals(handle - 8, inactive.getLayoutY() + inactive.getHeight(), 1);
            assertTrue(active.getHeight() < inactive.getHeight());
        });
    }

    @Test
    public void partsSurviveTickMarks() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, MobileOs.ANDROID);
            slider.setShowTickMarks(true);
            slider.applyCss();
            slider.layout();
            assertNotNull(part(slider, "active-track"));
            var children = slider.getChildrenUnmodifiable();
            assertTrue(children.indexOf(part(slider, "active-track")) < children.indexOf(part(slider, "thumb")));
        });
    }

    @Test
    public void bubbleWhilePressed() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new PressableSlider(0, 100, 40);
            slider.setMajorTickUnit(25);
            slider.setMinorTickCount(0);
            slider.setSnapToTicks(true);
            layOut(slider, MobileOs.ANDROID);
            var bubble = part(slider, "value-indicator");
            assertFalse(bubble.isVisible());
            slider.press(true);
            assertTrue(bubble.isVisible());
            assertEquals("50", ((Label) bubble.getChildrenUnmodifiable().getFirst()).getText(), "where the release will snap to");
            slider.layout();
            var thumb = part(slider, "thumb");
            assertTrue(bubble.getWidth() >= 48, "at least 48 wide");
            assertEquals(44, bubble.getHeight());
            assertEquals(thumb.getLayoutX() + thumb.getWidth() / 2, bubble.getLayoutX() + bubble.getWidth() / 2, 1);
            assertEquals(thumb.getLayoutY() - 4, bubble.getLayoutY() + 44, 1);
            assertSame(bubble, slider.getChildrenUnmodifiable().getLast(), "above the handle");
            slider.setValue(90);
            assertEquals("100", ((Label) bubble.getChildrenUnmodifiable().getFirst()).getText());
            assertEquals(thumb.getLayoutX() + thumb.getWidth() / 2, bubble.getLayoutX() + bubble.getWidth() / 2, 1, "follows the handle");
            slider.press(false);
            assertFalse(bubble.isVisible());
            // continuous sliders show none
            slider.setSnapToTicks(false);
            slider.press(true);
            assertFalse(bubble.isVisible());
        });
    }

    private static class PressableSlider extends Slider {

        PressableSlider(double min, double max, double value) {
            super(min, max, value);
        }

        // pressed comes from the scene's mouse handling, which a fired event skips
        void press(boolean pressed) {
            setPressed(pressed);
        }

    }

    private static void layOut(Slider slider, MobileOs platform) {
        var root = new StackPane(slider);
        var scene = new Scene(root, 300, 300);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Region part(Slider slider, String styleClass) {
        return (Region) slider.getChildrenUnmodifiable().stream()
                .filter(child -> child.getStyleClass().contains(styleClass))
                .findFirst().orElse(null);
    }

}

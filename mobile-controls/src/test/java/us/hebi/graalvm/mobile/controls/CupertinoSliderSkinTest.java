package us.hebi.graalvm.mobile.controls;

import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * iOS's sliders move only with the thumb, also when grabbed just beside it on the track, and spring
 * to a value set by code
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CupertinoSliderSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void tapOnTheTrackDoesNothing() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            assertInstanceOf(CupertinoSliderSkin.class, slider.getSkin());
            var track = part(slider, "track");
            track.fireEvent(mouse(track, MouseEvent.MOUSE_PRESSED, 0.9 * track.getWidth()));
            track.fireEvent(mouse(track, MouseEvent.MOUSE_DRAGGED, 0.8 * track.getWidth()));
            track.fireEvent(mouse(track, MouseEvent.MOUSE_RELEASED, 0.8 * track.getWidth()));
            assertEquals(40, slider.getValue());
        });
    }

    @Test
    public void grabBesideTheThumbDragsFromThere() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var track = part(slider, "track");
            var thumb = part(slider, "thumb");
            // 15 px right of the thumb's middle, outside its 26 px but inside the 44 px target
            double grab = thumb.getLayoutX() + thumb.getWidth() / 2 + 15 - track.getLayoutX();
            track.fireEvent(mouse(track, MouseEvent.MOUSE_PRESSED, grab));
            assertEquals(40, slider.getValue(), "no jump to the finger");
            assertTrue(slider.isValueChanging());
            double layoutBefore = thumb.getLayoutX();
            track.fireEvent(mouse(track, MouseEvent.MOUSE_DRAGGED, grab + 30));
            assertEquals(layoutBefore + 30, thumb.getLayoutX(), 0.5, "follows the finger 1:1");
            assertEquals(0, thumb.getTranslateX(), "without a spring");
            track.fireEvent(mouse(track, MouseEvent.MOUSE_RELEASED, grab + 30));
            assertFalse(slider.isValueChanging());
            assertTrue(slider.getValue() > 40);
        });
    }

    @Test
    public void sceneFiltersSeeAGrabOnce() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var track = part(slider, "track");
            var thumb = part(slider, "thumb");
            var presses = new AtomicInteger();
            slider.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, event -> presses.incrementAndGet());
            double grab = thumb.getLayoutX() + thumb.getWidth() / 2 + 15 - track.getLayoutX();
            track.fireEvent(mouse(track, MouseEvent.MOUSE_PRESSED, grab));
            assertTrue(slider.isValueChanging(), "grabbed");
            assertEquals(1, presses.get());
            track.fireEvent(mouse(track, MouseEvent.MOUSE_RELEASED, grab));
        });
    }

    @Test
    public void valueByCodeSprings() throws Exception {
        var slider = FxPlatform.runAndWait(() -> {
            var created = new Slider(0, 100, 40);
            layOut(created, false);
            return created;
        });
        var thumb = FxPlatform.runAndWait(() -> part(slider, "thumb"));
        double start = FxPlatform.runAndWait(thumb::getLayoutX);
        FxPlatform.runAndWait(() -> {
            slider.setValue(80);
            assertTrue(thumb.getLayoutX() > start);
            assertEquals(start, thumb.getLayoutX() + thumb.getTranslateX(), 0.5, "still where it was");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> thumb.getTranslateX() == 0));
    }

    @Test
    public void reducedMotionJumps() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var thumb = part(slider, "thumb");
            slider.setValue(80);
            assertEquals(0, thumb.getTranslateX());
        });
    }

    @Test
    public void trackIsTintedUpToTheThumb() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var track = part(slider, "track");
            var thumb = part(slider, "thumb");
            var active = part(slider, "active-track");
            assertNotNull(active, "the minimum side of the track");
            assertEquals(8, active.getHeight(), "from the theme");
            assertEquals(track.getLayoutX(), active.getLayoutX(), 0.5);
            assertEquals(thumb.getLayoutX() + thumb.getWidth() / 2, active.getLayoutX() + active.getWidth(), 0.5);
            slider.setValue(80);
            assertEquals(thumb.getLayoutX() + thumb.getWidth() / 2, active.getLayoutX() + active.getWidth(), 0.5);
            // SliderSkin replaces its children for the ticks
            slider.setShowTickMarks(true);
            slider.getParent().layout();
            var children = slider.getChildrenUnmodifiable();
            assertEquals(children.indexOf(track) + 1, children.indexOf(active), "over the track");
            assertTrue(children.indexOf(active) < children.indexOf(thumb), "under the thumb");
        });
    }

    @Test
    public void tintFollowsTheSpringingThumb() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, false);
            var thumb = part(slider, "thumb");
            var active = part(slider, "active-track");
            double end = active.getLayoutX() + active.getWidth();
            slider.setValue(80);
            assertTrue(thumb.getTranslateX() < 0, "still where it was");
            assertEquals(end, active.getLayoutX() + active.getWidth(), 0.5);
        });
    }

    private static void layOut(Slider slider, boolean reducedMotion) {
        var root = new StackPane(slider);
        var scene = new Scene(root, 300, 300);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
        scene.getPreferences().setReducedMotion(reducedMotion);
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Region part(Slider slider, String styleClass) {
        return (Region) slider.getChildrenUnmodifiable().stream()
                .filter(child -> child.getStyleClass().contains(styleClass))
                .findFirst().orElse(null);
    }

    // at x in the node, vertically in its middle, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x) {
        var scene = node.localToScene(x, node.getLayoutBounds().getHeight() / 2);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

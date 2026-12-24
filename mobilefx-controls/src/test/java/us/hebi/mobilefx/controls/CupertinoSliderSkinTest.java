package us.hebi.mobilefx.controls;

import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sliders on iOS only move with the thumb, which can also be grabbed just beside it on the track. They spring to a
 * value set by code, and dragging the thumb does not scroll the page.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CupertinoSliderSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void tapOnTheTrackDoesNothing() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void grabBesideTheThumbDragsFromThere() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var track = part(slider, "track");
            var thumb = part(slider, "thumb");
            // 15 px right of the thumb center, outside of the 26 px thumb but inside the 44 px target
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

    @FxTest
    public void sceneFiltersSeeAGrabOnce() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void valueByCodeSprings() throws Exception {
        var slider = FxTestToolkit.runAndWait(() -> {
            var created = new Slider(0, 100, 40);
            layOut(created, false);
            return created;
        });
        var thumb = FxTestToolkit.runAndWait(() -> part(slider, "thumb"));
        double start = FxTestToolkit.runAndWait(thumb::getLayoutX);
        FxTestToolkit.runAndWait(() -> {
            slider.setValue(80);
            assertTrue(thumb.getLayoutX() > start);
            assertEquals(start, thumb.getLayoutX() + thumb.getTranslateX(), 0.5, "still where it was");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> thumb.getTranslateX() == 0));
    }

    @FxTest
    public void reducedMotionJumps() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var thumb = part(slider, "thumb");
            slider.setValue(80);
            assertEquals(0, thumb.getTranslateX());
        });
    }

    @FxTest
    public void trackIsTintedUpToTheThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void tintFollowsTheSpringingThumb() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void draggedThumbKeepsThePageStill() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 20);
            var scroll = inAPage(slider, MobileOs.IOS);
            var thumb = part(slider, "thumb");
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 20)));
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 35)));
            // 200 px below and above the slider
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 40), 200));
            assertEquals(40, slider.getValue(), 1, "with the finger below");
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 25), -200));
            assertEquals(25, slider.getValue(), 1, "with the finger above");
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");

            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 25), -200));
            assertEquals(25, slider.getValue(), 1, "stays at the release");
            assertFalse(slider.isValueChanging());

            // a drag up from the thumb scrolls the page
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 25)));
            for (double dy = -10; dy >= -60; dy -= 10) {
                thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 25), dy));
            }
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 25), -60));
            assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "the page scrolls");
            assertEquals(25, slider.getValue(), 1, "under a scroll");
        });
    }

    // a UISlider keeps a touch that began on the thumb, and a touch beside it scrolls the page
    @FxTest
    public void verticalDragKeepsThePageStill() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 50);
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(200);
            var scroll = inAPage(slider, MobileOs.IOS);
            var thumb = part(slider, "thumb");
            double x = thumb.getBoundsInParent().getCenterX();
            double y = thumb.getBoundsInParent().getCenterY() - slider.getHeight() / 2;
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, x, y));
            for (double dy = -10; dy >= -60; dy -= 10) {
                thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, x, y + dy));
            }
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, x, y - 60));
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");
            double value = slider.getValue();
            assertTrue(value > 65, "the thumb went up");

            // 80 px below the thumb
            var track = part(slider, "track");
            double below = thumb.getBoundsInParent().getCenterY() - slider.getHeight() / 2 + 80;
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, x, below));
            for (double dy = -10; dy >= -60; dy -= 10) {
                track.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, x, below + dy));
            }
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, x, below - 60));
            assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "the page scrolls");
            assertEquals(value, slider.getValue(), "under a scroll");
        });
    }

    @FxTest
    public void snapsToTicksWhileDragged() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 0);
            slider.setMajorTickUnit(25);
            slider.setMinorTickCount(0);
            slider.setSnapToTicks(true);
            layOut(slider, true);
            var values = new ArrayList<Double>();
            slider.valueProperty().addListener((obs, old, value) -> values.add(value.doubleValue()));
            var thumb = part(slider, "thumb");
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 0)));
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 40)));
            assertEquals(50, slider.getValue(), "the nearest tick while pressed");
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 60)));
            assertEquals(50, slider.getValue());
            assertTrue(slider.isValueChanging(), "still pressed");
            assertEquals(List.of(50.0), values, "never between ticks");
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 60)));
            assertEquals(50, slider.getValue());
        });
    }

    @FxTest
    public void emptyRangeRestsAtTheStart() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 0, 0);
            layOut(slider, true);
            slider.getParent().layout();
            var thumb = part(slider, "thumb");
            assertEquals(slider.snappedLeftInset(), thumb.getLayoutX() + thumb.getTranslateX(), 0.5, "at the minimum");
            assertFalse(slider.isNeedsLayout(), "no further pass");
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

    // in a page that is longer than the screen and scrolls with the scroller of the theme, below a gap
    private static ScrollPane inAPage(Slider slider, MobileOs platform) {
        var above = new Region();
        above.setMinHeight(250);
        var below = new Region();
        below.setMinHeight(2000);
        var scroll = new ScrollPane(new VBox(above, slider, below));
        scroll.setFitToWidth(true);
        var scene = new Scene(scroll, 300, 700);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        FingerScroller.install(scroll);
        // the first pass creates the skins
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    // the x of the thumb center at the value, which is half a thumb inside at either end
    private static double xOf(Slider slider, double value) {
        double reach = part(slider, "thumb").getWidth() / 2;
        double left = slider.snappedLeftInset() + reach;
        return left + value / 100 * (slider.getWidth() - slider.snappedRightInset() - reach - left);
    }

    private static Region part(Slider slider, String styleClass) {
        return (Region) slider.getChildrenUnmodifiable().stream()
                .filter(child -> child.getStyleClass().contains(styleClass))
                .findFirst().orElse(null);
    }

    // at x in the node, vertically in its middle, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x) {
        return mouse(node, type, x, 0);
    }

    // dy below the middle of the node
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x, double dy) {
        var scene = node.localToScene(x, node.getLayoutBounds().getHeight() / 2 + dy);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

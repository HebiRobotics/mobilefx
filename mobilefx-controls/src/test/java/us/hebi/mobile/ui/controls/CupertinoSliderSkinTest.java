package us.hebi.mobile.ui.controls;

import javafx.event.EventType;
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

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * iOS's sliders move only with the thumb, also when grabbed just beside it on the track, spring
 * to a value set by code, and keep a scrolling page still under a dragged thumb
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CupertinoSliderSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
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

    @TestFx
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

    @TestFx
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

    @TestFx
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

    @TestFx
    public void reducedMotionJumps() throws Exception {
        FxPlatform.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            layOut(slider, true);
            var thumb = part(slider, "thumb");
            slider.setValue(80);
            assertEquals(0, thumb.getTranslateX());
        });
    }

    @TestFx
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

    @TestFx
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

    @TestFx
    public void draggedThumbKeepsThePageStill() throws Exception {
        FxPlatform.runAndWait(() -> {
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
            assertEquals(0, Scrolling.getOffset(scroll), "the page stays");

            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 25), -200));
            assertEquals(25, slider.getValue(), 1, "stays at the release");
            assertFalse(slider.isValueChanging());

            // a drag up from the thumb is still the page's
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 25)));
            for (double dy = -10; dy >= -60; dy -= 10) {
                thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 25), dy));
            }
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 25), -60));
            assertTrue(Scrolling.getOffset(scroll) > 0, "the page scrolls");
            assertEquals(25, slider.getValue(), 1, "under a scroll");
        });
    }

    @TestFx
    public void imagesBesideTheTrack() throws Exception {
        FxPlatform.runAndWait(() -> {
            var plain = new Slider(0, 100, 0);
            var slider = new Slider(0, 100, 0);
            SliderImages.setMinimumValueImage(slider, Icons.CLOSE.create());
            SliderImages.setMaximumValueImage(slider, Icons.ADD.create());
            var root = new VBox(plain, slider);
            var scene = new Scene(root, 300, 300);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            root.applyCss();
            root.applyCss();
            root.layout();
            var track = part(slider, "track");
            var minimum = part(slider, "minimum-value-image");
            var maximum = part(slider, "maximum-value-image");
            assertEquals(24 + 8, minimum.getWidth(), "the icon and the gap");
            assertEquals(slider.snappedLeftInset(), minimum.getLayoutX());
            assertTrue(minimum.getLayoutX() + minimum.getWidth() <= track.getLayoutX());
            assertTrue(maximum.getLayoutX() >= track.getLayoutX() + track.getWidth());
            assertEquals(slider.getWidth() - slider.snappedRightInset(), maximum.getLayoutX() + maximum.getWidth(), 0.5);
            assertEquals(track.getLayoutY() + track.getHeight() / 2, minimum.getLayoutY() + minimum.getHeight() / 2, 0.5);
            assertEquals(part(plain, "track").getWidth() - 2 * (24 + 8), track.getWidth(), 0.5);
            var thumb = part(slider, "thumb");
            assertTrue(thumb.getLayoutX() >= minimum.getLayoutX() + minimum.getWidth(), "the thumb stays on the track");

            slider.setShowTickMarks(true);
            root.applyCss();
            root.layout();
            assertNotNull(part(slider, "minimum-value-image"), "back after SliderSkin's rebuild");

            SliderImages.setMinimumValueImage(slider, null);
            SliderImages.setMaximumValueImage(slider, null);
            root.layout();
            assertNull(part(slider, "minimum-value-image"));
            assertNull(part(slider, "maximum-value-image"));
            assertEquals(part(plain, "track").getWidth(), part(slider, "track").getWidth(), 0.5);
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

    // under a gap in a page of the theme's scroller that is longer than the screen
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
        Scrolling.install(scroll);
        // the first pass creates the skins
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    // where the thumb's middle is at the value, half a thumb inside either end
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

    // below the node's middle by dy
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x, double dy) {
        var scene = node.localToScene(x, node.getLayoutBounds().getHeight() / 2 + dy);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

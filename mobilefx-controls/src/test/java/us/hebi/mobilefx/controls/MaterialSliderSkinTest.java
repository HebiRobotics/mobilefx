package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.skin.SliderSkin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sliders on Android get the tracks of Material 3 with a gap around the handle and the stop dot. With the Views
 * scheme, a pressed slider that snaps shows the value in a bubble above the handle, like the Slider of Views. The
 * schemes of Compose have no bubble. Dragging the handle does not scroll the page.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class MaterialSliderSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void onlyAndroid() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var android = new Slider();
            layOut(android, MobileOs.ANDROID);
            assertInstanceOf(MaterialSliderSkin.class, android.getSkin());
            var ios = new Slider();
            layOut(ios, MobileOs.IOS);
            assertEquals(CupertinoSliderSkin.class, ios.getSkin().getClass());
        });
    }

    // The platform switches at runtime, like in the sampler, and the new skin comes before the old one goes. The slider
    // still follows a finger itself, so the edge swipe back leaves it alone.
    @FxTest
    public void swappedSkinsKeepTheDragMark() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider();
            layOut(slider, MobileOs.ANDROID);
            var scene = slider.getScene();
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertEquals(platform.isIos() ? CupertinoSliderSkin.class : MaterialSliderSkin.class, slider.getSkin().getClass());
                assertTrue(Drag.isInDraggable(slider), platform.name());
            }
            slider.setSkin(new SliderSkin(slider));
            assertFalse(Drag.isInDraggable(slider), "gone with the last of them");
        });
    }

    @FxTest
    public void tracksAroundTheHandle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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
            // the dot in the middle of the rounded track end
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

    @FxTest
    public void sharesTheRangeSlidersTrack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            var range = new RangeSlider(0, 100, 20, 80);
            var root = new VBox(slider, range);
            root.setStyle("-color-slider-track: #123456;");
            var scene = new Scene(root, 300, 300);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            root.applyCss();
            root.layout();
            var rangeTrack = (Region) range.getChildrenUnmodifiable().stream()
                    .filter(child -> child.getStyleClass().contains("inactive-track"))
                    .findFirst().orElseThrow();
            assertEquals(Color.web("#123456"), rangeTrack.getBackground().getFills().get(0).getFill());
            assertEquals(Color.web("#123456"), part(slider, "inactive-track").getBackground().getFills().get(0).getFill());
        });
    }

    @FxTest
    public void tapJumps() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void verticalFillsFromTheBottom() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void partsSurviveTickMarks() throws Exception {
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void bubbleWhilePressed() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new PressableSlider(0, 100, 40);
            slider.setMajorTickUnit(25);
            slider.setMinorTickCount(0);
            slider.setSnapToTicks(true);
            layOut(slider, MobileOs.ANDROID);
            MotionScenes.setAndroidMotion(slider.getScene(), MobileTheme.AndroidMotion.VIEWS);
            slider.getScene().getRoot().applyCss();
            var bubble = part(slider, "value-indicator");
            assertFalse(bubble.isVisible());
            slider.press(true);
            slider.applyCss();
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
            slider.applyCss();
            assertFalse(bubble.isVisible());
            // continuous sliders show none
            slider.setSnapToTicks(false);
            slider.press(true);
            slider.applyCss();
            assertFalse(bubble.isVisible());
        });
    }

    // Compose's Slider and RangeSlider: SliderDefaults.Thumb without a label
    @FxTest
    public void noBubbleWithComposesSchemes() throws Exception {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            FxTestToolkit.runAndWait(() -> {
                var slider = new PressableSlider(0, 100, 40);
                slider.setMajorTickUnit(25);
                slider.setMinorTickCount(0);
                slider.setSnapToTicks(true);
                var range = new RangeSlider(0, 100, 20, 60);
                range.setMajorTickUnit(25);
                range.setSnapToTicks(true);
                layOut(slider, MobileOs.ANDROID);
                ((StackPane) slider.getParent()).getChildren().add(range);
                MotionScenes.setAndroidMotion(slider.getScene(), scheme);
                slider.getScene().getRoot().applyCss();
                slider.press(true);
                slider.applyCss();
                assertFalse(part(slider, "value-indicator").isVisible(), scheme.name());
                // the same state that RangeSliderSkin sets for a grabbed thumb
                for (var bubble : range.lookupAll(".value-indicator")) {
                    bubble.pseudoClassStateChanged(PseudoClass.getPseudoClass("showing"), true);
                    range.applyCss();
                    assertFalse(bubble.isVisible(), scheme + " range");
                }
            });
        }
    }

    @FxTest
    public void draggedHandleKeepsThePageStill() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 20);
            var scroll = inAPage(slider, MobileOs.ANDROID);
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

            // a drag up from the handle scrolls the page
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 25)));
            for (double dy = -10; dy >= -60; dy -= 10) {
                thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 25), dy));
            }
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 25), -60));
            assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "the page scrolls");
            assertEquals(25, slider.getValue(), 1, "under a scroll");
        });
    }

    @FxTest
    public void dragFromTheTrackKeepsThePageStill() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 20);
            var scroll = inAPage(slider, MobileOs.ANDROID);
            var track = part(slider, "track");
            // 60 px and more beside the handle
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, xOf(slider, 45)));
            assertEquals(45, slider.getValue(), 1, "jumps to the press");
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 55)));
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 60), 200));
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 65), -200));
            assertEquals(65, slider.getValue(), 1, "with the finger above");
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");
            track.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 65), -200));
            assertEquals(65, slider.getValue(), 1, "stays at the release");
        });
    }

    // The handle of Material is a bar of 4 x 44 dp across the 16 dp track. A finger can also grab it at the top, beside
    // the bar.
    @FxTest
    public void pressAtTheHandlesTopTakesIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 40);
            var scroll = inAPage(slider, MobileOs.ANDROID);
            var thumb = part(slider, "thumb");
            var track = part(slider, "track");
            assertEquals(48, slider.getHeight());
            double dy = thumb.getLayoutY() + 2 - slider.getHeight() / 2;
            double x = xOf(slider, 40) + 6;
            var at = slider.localToScene(x, slider.getHeight() / 2 + dy);
            assertFalse(thumb.contains(thumb.sceneToLocal(at)) || track.contains(track.sceneToLocal(at)), "only the slider there");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, x, dy));
            assertEquals(40, slider.getValue(), 3, "the handle where it was");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 60), dy));
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, xOf(slider, 70), dy - 100));
            assertEquals(70, slider.getValue(), 1, "follows the finger");
            slider.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, xOf(slider, 70), dy - 100));
            assertEquals(70, slider.getValue(), 1);
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");
        });
    }

    // as Compose's VerticalSlider, which gets the touch before the page around it
    @FxTest
    public void verticalDragKeepsThePageStill() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 50);
            slider.setOrientation(Orientation.VERTICAL);
            slider.setPrefHeight(200);
            var scroll = inAPage(slider, MobileOs.ANDROID);
            var thumb = part(slider, "thumb");
            double x = thumb.getBoundsInParent().getCenterX();
            double y = thumb.getBoundsInParent().getCenterY() - slider.getHeight() / 2;
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_PRESSED, x, y));
            for (double dy = -10; dy >= -60; dy -= 10) {
                thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_DRAGGED, x, y + dy));
            }
            thumb.fireEvent(mouse(slider, MouseEvent.MOUSE_RELEASED, x, y - 60));
            assertEquals(0, Scrolling.getVerticalOffset(scroll), "the page stays");
            assertTrue(slider.getValue() > 65, "the handle went up");
        });
    }

    @FxTest
    public void snapsToTicksWhileDragged() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var slider = new Slider(0, 100, 0);
            slider.setMajorTickUnit(25);
            slider.setMinorTickCount(0);
            slider.setSnapToTicks(true);
            layOut(slider, MobileOs.ANDROID);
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
            layOut(slider, MobileOs.ANDROID);
            slider.getParent().layout();
            assertEquals(slider.snappedLeftInset(), part(slider, "thumb").getLayoutX(), 0.5, "at the minimum");
            assertFalse(slider.isNeedsLayout(), "no further pass");
        });
    }

    private static class PressableSlider extends Slider {

        PressableSlider(double min, double max, double value) {
            super(min, max, value);
        }

        // the scene sets pressed in the mouse handling, which a fired event skips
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

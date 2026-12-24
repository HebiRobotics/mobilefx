package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleObjectProperty;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.input.ZoomEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A photo viewer of 393 x 852 px with a landscape, a portrait, and a landscape photo. Without motion everything jumps
 * to the final position. The tests set the clock for the finger.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class PhotoViewerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @AfterEach
    public void hideViewers() throws Exception {
        // an Android viewer that stays open would keep the system bars dark for the following tests
        FxTestToolkit.runAndWait(() -> {
            opened.forEach(PhotoViewer::hide);
            opened.clear();
        });
    }

    // the limits of UIScrollView: the fit, and three times the fit for photos that have fewer pixels
    @FxTest
    public void pinchPastTheLimitsSpringsBack() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var viewer = shown(platform);
            FxTestToolkit.runAndWait(() -> {
                zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
                zoom(viewer, ZoomEvent.ZOOM, 5, 196.5, 426);
                assertTrue(viewer.getScale() > 3.3 && viewer.getScale() < 4, platform + " past the maximum with a band: " + viewer.getScale());
                zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getScale() == 3));
            FxTestToolkit.runAndWait(() -> {
                zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
                zoom(viewer, ZoomEvent.ZOOM, 0.2, 196.5, 426);
                assertTrue(viewer.getScale() > 0.6 && viewer.getScale() < 0.95, platform + " below the fit with a band: " + viewer.getScale());
                zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getScale() == 1));
            FxTestToolkit.runAndWait(() -> assertEquals(0, viewer.getPanX(), platform.name()));
        }
    }

    @FxTest
    public void pinchKeepsThePointUnderTheFingers() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 96.5, 426);
            zoom(viewer, ZoomEvent.ZOOM, 2, 96.5, 426);
            assertEquals(2, viewer.getCurrentView().getScaleX(), 1E-9);
            assertEquals(100, viewer.getCurrentView().getTranslateX(), 1E-9, "100 px left of the middle stays there");
            // both fingers move 10 px right and down
            zoom(viewer, ZoomEvent.ZOOM, 1, 106.5, 436);
            assertEquals(110, viewer.getPanX(), 1E-9);
            assertEquals(10, viewer.getPanY(), 1E-9);
            zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 106.5, 436);
            assertEquals(110, viewer.getPanX(), 1E-9, "inside the edges");
            assertEquals(0, viewer.getPanY(), 1E-9, "the landscape photo still fits the height");
        });
    }

    @FxTest
    public void pinchFollowsTheFingersAsTheyMoveAndSpread() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            press(viewer, 96.5, 426, 50);
            // apart to twice the spread while their middle moves 10 px right and down
            move(viewer, 106.5, 436, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            assertEquals(110, viewer.getPanX(), 1E-9, "100 px left of the middle stays under the fingers");
            assertEquals(10, viewer.getPanY(), 1E-9);
            lift(viewer, 106.5, 436, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            assertEquals(110, viewer.getPanX(), 1E-9, "inside the edges");
            assertEquals(0, viewer.getPanY(), 1E-9, "the landscape photo still fits the height");
        });
    }

    // through the scene, with the mouse events of the first finger and the direct zoom events of JavaFX beside the
    // touches
    @FxTest
    public void pinchThroughTheSceneZooms() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            FakeTouch.pinch(viewer, 50, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            assertEquals(0, viewer.getPanX(), 1E-9, "around the middle");
            FakeTouch.pinch(viewer.getScene(), new Point2D(196.5, 426), new Point2D(156.5, 426), 100, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            assertEquals(-40, viewer.getPanX(), 1E-9, "with the fingers' middle");
        });
    }

    // a sharper picture replaces a thumbnail, like in an app that swaps them once they are loaded
    @FxTest
    public void replacedPhotoKeepsTheZoom() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            FakeTouch.pinch(viewer, 50, 100);
            FakeTouch.pinch(viewer.getScene(), new Point2D(196.5, 426), new Point2D(156.5, 426), 100, 100);
            var showing = viewer.getCurrentView().getImage();
            viewer.getImages().set(1, new WritableImage(600, 800));
            viewer.getImages().set(2, new WritableImage(800, 600));
            assertSame(showing, viewer.getCurrentView().getImage());
            assertEquals(2, viewer.getScale(), 1E-9, "the others");
            assertEquals(-40, viewer.getPanX(), 1E-9);

            var sharper = new WritableImage(800, 600);
            viewer.getImages().set(0, sharper);
            assertSame(sharper, viewer.getCurrentView().getImage());
            assertEquals(2, viewer.getScale(), 1E-9, "the showing photo");
            assertEquals(-40, viewer.getPanX(), 1E-9);

            viewer.getImages().add(new WritableImage(400, 300));
            assertEquals(1, viewer.getScale(), 1E-9, "an added photo starts over");
            assertEquals(0, viewer.getPanX(), 1E-9);
        });
    }

    // A 4:3 picture replaces a square thumbnail that is zoomed to 3x and panned to the bottom edge at 163.5 px. The pan
    // goes back to 16.125 px, which is the bottom edge of the new picture. Both fit the width, so only the heights
    // differ.
    @FxTest
    public void replacedPhotoOfAnotherShapeStaysInsideItsEdges() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            viewer.getImages().set(0, new WritableImage(500, 500));
            zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
            zoom(viewer, ZoomEvent.ZOOM, 3, 196.5, 426);
            zoom(viewer, ZoomEvent.ZOOM, 1, 296.5, 589.5);
            zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 296.5, 589.5);
            assertEquals(100, viewer.getPanX(), 1E-9);
            assertEquals(163.5, viewer.getPanY(), 1E-9, "at the square's bottom edge");

            viewer.getImages().set(0, new WritableImage(800, 600));
            assertEquals(3, viewer.getScale(), 1E-9);
            assertEquals(100, viewer.getPanX(), 1E-9);
            assertEquals(16.125, viewer.getPanY(), 1E-9, "at the picture's bottom edge");
        });
    }

    // The same with pictures that load in the background. The pan waits until the size of the picture is known, and a
    // square does not change it.
    @Test
    public void replacedPhotoThatLoadsLaterStaysInsideItsEdges() throws Exception {
        var viewer = FxTestToolkit.runAndWait(() -> {
            var shown = still(MobileOs.IOS);
            shown.getImages().set(0, new WritableImage(500, 500));
            zoom(shown, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
            zoom(shown, ZoomEvent.ZOOM, 3, 196.5, 426);
            zoom(shown, ZoomEvent.ZOOM, 1, 296.5, 589.5);
            zoom(shown, ZoomEvent.ZOOM_FINISHED, 1, 296.5, 589.5);
            return shown;
        });
        var square = loading("checker-4x4.png");
        FxTestToolkit.runAndWait(() -> {
            viewer.getImages().set(0, square);
            assertEquals(163.5, viewer.getPanY(), 1E-9, "while it loads");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> square.getWidth() > 0));
        FxTestToolkit.runAndWait(() -> {
            viewer.layout();
            assertEquals(163.5, viewer.getPanY(), 1E-9, "a square");
        });

        var wide = loading("picture-300x200.png");
        FxTestToolkit.runAndWait(() -> viewer.getImages().set(0, wide));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> wide.getWidth() > 0));
        FxTestToolkit.runAndWait(() -> {
            viewer.layout();
            assertEquals(3, viewer.getScale(), 1E-9);
            assertEquals(100, viewer.getPanX(), 1E-9);
            assertEquals(0, viewer.getPanY(), 1E-9, "a 3:2 picture is 786 px high at three times, less than the viewer");
        });
    }

    // A 4:3 picture replaces a square during the zoom of a double tap near the bottom. The square would end 65.25 px
    // down at 2.5x, but the picture is less high than the viewer and ends in the middle.
    @FxTest
    public void replacedPhotoDuringAZoomStaysInsideItsEdges() throws Exception {
        var viewer = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> {
            viewer.getImages().set(0, new WritableImage(500, 500));
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            doubleTap(viewer, nanos, 196.5, 600);
            FxTestToolkit.advance(Duration.millis(50));
            assertTrue(viewer.getScale() < 2.4, "on its way: " + viewer.getScale());

            viewer.getImages().set(0, new WritableImage(800, 600));
            FxTestToolkit.waitForIdle();
            assertEquals(2.5, viewer.getScale(), 1E-9);
            assertEquals(0, viewer.getPanY(), 1E-9, "736.875 px high, less than the viewer");
        });
    }

    // as in iOS Photos, also at the fit, where the photo springs back at the lift
    @FxTest
    public void twoFingersPanWithoutSpreading() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            press(viewer, 196.5, 426, 100);
            move(viewer, 226.5, 466, 100);
            assertEquals(1, viewer.getScale(), 1E-9);
            assertEquals(30, viewer.getPanX(), 1E-9, "at the fit");
            assertEquals(40, viewer.getPanY(), 1E-9, "at the fit");
            lift(viewer, 226.5, 466, 100);
            assertEquals(0, viewer.getPanX(), 1E-9, "back at the fit");
            assertEquals(0, viewer.getPanY(), 1E-9, "back at the fit");

            press(viewer, 196.5, 426, 50);
            move(viewer, 196.5, 426, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            move(viewer, 156.5, 446, 100);
            assertEquals(2, viewer.getScale(), 1E-9);
            assertEquals(-40, viewer.getPanX(), 1E-9, "zoomed");
            assertEquals(20, viewer.getPanY(), 1E-9, "zoomed");
            lift(viewer, 156.5, 446, 100);
            assertEquals(-40, viewer.getPanX(), 1E-9, "inside the edges");
            assertEquals(0, viewer.getPanY(), 1E-9, "the landscape photo still fits the height");
        });
    }

    // Either finger can pan, like in a UIScrollView. On iOS the JavaFX mouse follows the first finger that went down.
    // That finger either stays and goes on dragging, or it lifts and the other finger is left without a mouse.
    @FxTest
    public void fingerThatStaysAfterAPinchPans() {
        FxTestToolkit.runAndWait(() -> {
            for (int lifted = 1; lifted <= 2; lifted++) {
                var viewer = still(MobileOs.IOS);
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                touch(viewer, TouchEvent.TOUCH_PRESSED, point(viewer, 1, TouchPoint.State.PRESSED, 171.5, 426));
                fire(viewer, MouseEvent.MOUSE_PRESSED, 171.5, 426);
                touch(viewer, TouchEvent.TOUCH_PRESSED, point(viewer, 1, TouchPoint.State.STATIONARY, 171.5, 426),
                        point(viewer, 2, TouchPoint.State.PRESSED, 221.5, 426));
                touch(viewer, TouchEvent.TOUCH_MOVED, point(viewer, 1, TouchPoint.State.MOVED, 121.5, 426),
                        point(viewer, 2, TouchPoint.State.MOVED, 271.5, 426));
                fire(viewer, MouseEvent.MOUSE_DRAGGED, 121.5, 426);
                assertEquals(3, viewer.getScale(), 1E-9);
                assertEquals(0, viewer.getPanX(), 1E-9);

                boolean mouse = lifted == 2;
                int staying = mouse ? 1 : 2;
                double x = mouse ? 121.5 : 271.5;
                touch(viewer, TouchEvent.TOUCH_RELEASED, point(viewer, 1, mouse ? TouchPoint.State.STATIONARY : TouchPoint.State.RELEASED, 121.5, 426),
                        point(viewer, 2, mouse ? TouchPoint.State.RELEASED : TouchPoint.State.STATIONARY, 271.5, 426));
                if (!mouse) {
                    fire(viewer, MouseEvent.MOUSE_RELEASED, 121.5, 426);
                }
                assertEquals(0, viewer.getPanX(), 1E-9, "finger " + lifted + " lifted, without a jump");
                for (int i = 1; i <= 10; i++) {
                    nanos[0] += 8_000_000;
                    touch(viewer, TouchEvent.TOUCH_MOVED, point(viewer, staying, TouchPoint.State.MOVED, x + 8 * i, 426));
                    if (mouse) {
                        fire(viewer, MouseEvent.MOUSE_DRAGGED, x + 8 * i, 426);
                    }
                    assertEquals(8 * i, viewer.getPanX(), 1E-9, "finger " + lifted + " lifted");
                }
                nanos[0] += 200_000_000;
                touch(viewer, TouchEvent.TOUCH_RELEASED, point(viewer, staying, TouchPoint.State.RELEASED, x + 80, 426));
                if (mouse) {
                    fire(viewer, MouseEvent.MOUSE_RELEASED, x + 80, 426);
                }
                assertEquals(3, viewer.getScale(), 1E-9);
                assertEquals(80, viewer.getPanX(), 1E-9, "finger " + lifted + " lifted, held still");
                assertEquals(0, viewer.getSelectedIndex());
            }
        });
    }

    // fills the height for the landscape photo, 852 / 294.75 = 2.89 times, more than 2.5
    @FxTest
    public void doubleTapZoomsIntoThePointAndBack() throws Exception {
        var viewer = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> {
            MotionScenes.setAnimations(viewer.getScene(), MobileTheme.Animations.OFF);
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            tap(viewer, 96.5, 400);
            nanos[0] += 100_000_000;
            tap(viewer, 98.5, 402);
            double fill = 852 / (300 * 393 / 400.0);
            assertEquals(fill, viewer.getScale(), 1E-9);
            assertEquals(-98 * (1 - fill), viewer.getPanX(), 1E-9, "the tapped point stays");
            assertEquals(0, viewer.getPanY(), 0.5);
            nanos[0] += 400_000_000;
            tap(viewer, 300, 400);
            nanos[0] += 100_000_000;
            tap(viewer, 300, 400);
            assertEquals(1, viewer.getScale());
            assertEquals(0, viewer.getPanX());
        });
        FxTestToolkit.waitFor(Duration.millis(400));
        FxTestToolkit.runAndWait(() -> assertTrue(viewer.isChromeShowing(), "no single tap"));
    }

    @FxTest
    public void tapShowsAndHidesTheTopBar() throws Exception {
        var viewer = shown(MobileOs.ANDROID);
        FxTestToolkit.runAndWait(() -> viewer.setCaptionFactory(index -> "Photo " + index));
        Pulses.waitUntilNoPulses(viewer.getScene());
        var bar = FxTestToolkit.runAndWait(() -> (Region) viewer.lookup(".top-bar"));
        FxTestToolkit.runAndWait(() -> {
            tap(viewer, 196.5, 426);
            assertTrue(viewer.isChromeShowing(), "waits for a second tap");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !viewer.isChromeShowing()));
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            assertTrue(viewer.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("immersive")));
            assertFalse(bar.isVisible());
            assertFalse(viewer.getCaptionLabel().isVisible(), "the caption with the bar");
            assertEquals(bar.getOpacity(), viewer.getCaptionLabel().getOpacity());
            tap(viewer, 196.5, 426);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(viewer::isChromeShowing));
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, bar.getOpacity());
            assertEquals(1, viewer.getCaptionLabel().getOpacity());
            assertTrue(viewer.getCaptionLabel().isVisible());
        });
    }

    @Test
    public void closeButtonIsTheDefaultTopBar() throws Exception {
        var viewer = shown(MobileOs.ANDROID);
        var button = FxTestToolkit.runAndWait(() -> (IconButton) viewer.lookup(".top-bar .icon-button"));
        FxTestToolkit.runAndWait(() -> {
            assertSame(button, ((HBox) viewer.getTopBar()).getChildren().get(0));
            assertTrue(viewer.isShowing());
            button.fire();
            assertFalse(viewer.isShowing());
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getParent() == null));
    }

    // Shown from a page that has already left. Compose shows nothing if the scope is gone, and UIKit shows nothing for a
    // view outside of the window.
    @FxTest
    public void nodeInNoSceneShowsNothing() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = new PhotoViewer(photos());
            viewer.show(new StackPane());
            assertFalse(viewer.isShowing());
            assertFalse(viewer.showingProperty().get());
            assertNull(viewer.getParent());
        });
    }

    @FxTest
    public void nullTopBarLeavesNone() {
        var viewer = new PhotoViewer(photos());
        assertNotNull(viewer.getTopBar());
        viewer.setTopBar(null);
        assertNull(viewer.getTopBar());
        assertTrue(viewer.lookupAll(".icon-button").isEmpty());
    }

    @FxTest
    public void tapShowsAndHidesTheBottomBar() throws Exception {
        var viewer = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> viewer.setBottomBar(new HBox(new IconButton(Icons.DELETE, () -> {
        }))));
        Pulses.waitUntilNoPulses(viewer.getScene());
        var bar = FxTestToolkit.runAndWait(() -> (Region) viewer.lookup(".bottom-bar"));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(bar.isVisible());
            tap(viewer, 196.5, 426);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !viewer.isChromeShowing()));
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            assertFalse(bar.isVisible());
            assertTrue(bar.isMouseTransparent());
            assertEquals(viewer.lookup(".top-bar").getOpacity(), bar.getOpacity(), "with the top bar");
            tap(viewer, 196.5, 426);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(viewer::isChromeShowing));
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(1, bar.getOpacity());
            assertFalse(bar.isMouseTransparent());
        });
    }

    @FxTest
    public void noBottomBarByDefault() {
        var viewer = new PhotoViewer(photos());
        assertNull(viewer.getBottomBar());
        var share = new IconButton(Icons.SHARE, () -> {
        });
        viewer.setBottomBar(share);
        assertSame(share, viewer.lookup(".bottom-bar .icon-button"));
        viewer.setBottomBar(null);
        assertNull(viewer.lookup(".bottom-bar .icon-button"));
    }

    // a press on the bottom bar goes to the bar and is not a tap on the photo
    @FxTest
    public void bottomBarTakesItsTaps() throws Exception {
        var viewer = shown(MobileOs.IOS);
        var button = FxTestToolkit.runAndWait(() -> {
            var share = new IconButton(Icons.SHARE, () -> {
            });
            viewer.setBottomBar(new HBox(share));
            return share;
        });
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            var at = button.localToScene(button.getWidth() / 2, button.getHeight() / 2);
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                Event.fireEvent(button, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                        false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                        new PickResult(button, at.getX(), at.getY())));
            }
        });
        FxTestToolkit.waitFor(Duration.millis(400));
        FxTestToolkit.runAndWait(() -> assertTrue(viewer.isChromeShowing(), "no tap on the photo"));
    }

    @FxTest
    public void bottomBarStaysOutOfTheSafeAreaUnderTheCaption() {
        FxTestToolkit.runAndWait(() -> {
            try {
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(59, 0, 34, 0)));
                for (MobileOs platform : PLATFORMS) {
                    var viewer = still(platform);
                    viewer.setCaptionFactory(index -> "Photo " + index);
                    viewer.setBottomBar(new HBox(new IconButton(Icons.SHARE, () -> {
                    })));
                    viewer.applyCss();
                    viewer.layout();
                    var bar = (Region) viewer.lookup(".bottom-bar");
                    var caption = viewer.getCaptionLabel();
                    assertTrue(bar.getPadding().getBottom() >= 34, platform + ": " + bar.getPadding());
                    assertEquals(852, bar.getLayoutY() + bar.getHeight(), 1E-9, platform + " at the bottom edge");
                    assertEquals(bar.getLayoutY(), caption.getLayoutY() + caption.getHeight(), 1E-9, platform + " the caption above it");
                    assertTrue(caption.getPadding().getBottom() < 34, platform + ": " + caption.getPadding());
                }
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
        });
    }

    @FxTest
    public void captionOfTheSelectedPhoto() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var viewer = still(platform);
                var caption = viewer.getCaptionLabel();
                assertFalse(caption.isVisible(), platform + " without a factory");
                viewer.setCaptionFactory(index -> "Photo " + index);
                assertEquals("Photo 0", caption.getText(), platform.name());
                assertTrue(caption.isVisible(), platform.name());
                viewer.setSelectedIndex(2);
                assertEquals("Photo 2", caption.getText(), platform.name());
                viewer.setCaptionFactory(index -> "Robot " + index);
                assertEquals("Robot 2", caption.getText(), platform + " a new factory");

                viewer.setCaptionFactory(index -> index == 1 ? null : "");
                assertFalse(caption.isVisible(), platform + " an empty text");
                viewer.setSelectedIndex(1);
                assertFalse(caption.isVisible(), platform + " no text");
                viewer.setCaptionFactory(null);
                assertFalse(caption.isVisible(), platform + " no factory");
            }
        });
    }

    // the text swaps halfway to the next photo, before the pager comes to rest on it
    @FxTest
    public void captionFollowsThePagerPastHalfway() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            viewer.setCaptionFactory(index -> "Photo " + index);
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            // a stride of 409 px from where the finger left the slop at 290
            drag(viewer, nanos, 300, 426, -150, 0);
            assertEquals("Photo 0", viewer.getCaptionLabel().getText(), "short of halfway");
            nanos[0] += 8_000_000;
            fire(viewer, MouseEvent.MOUSE_DRAGGED, 40, 426);
            assertEquals(0, viewer.getSelectedIndex());
            assertEquals("Photo 1", viewer.getCaptionLabel().getText(), "past halfway");
            nanos[0] += 8_000_000;
            fire(viewer, MouseEvent.MOUSE_DRAGGED, 240, 426);
            assertEquals("Photo 0", viewer.getCaptionLabel().getText(), "back");
            lastX = 240;
            release(viewer, nanos);
            assertEquals("Photo 0", viewer.getCaptionLabel().getText());
        });
    }

    // a tap on the caption counts as a tap on the photo
    @FxTest
    public void captionTakesNoTaps() throws Exception {
        var viewer = shown(MobileOs.IOS);
        FxTestToolkit.runAndWait(() -> viewer.setCaptionFactory(index -> "Photo " + index));
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            var caption = viewer.getCaptionLabel();
            assertTrue(caption.isMouseTransparent());
            var at = caption.localToScene(caption.getWidth() / 2, caption.getHeight() / 2);
            for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                Event.fireEvent(caption, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                        false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                        new PickResult(caption, at.getX(), at.getY())));
            }
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !viewer.isChromeShowing()));
    }

    // e.g. a play button on the poster of a video, which only shows on that page and in the middle of the photo
    @FxTest
    public void overlayOfAnIndexMovesWithItsPhoto() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            var asked = new ArrayList<Integer>();
            var play = new Region();
            play.setPrefSize(56, 56);
            viewer.setOverlayFactory(index -> {
                asked.add(index);
                return index == 1 ? play : null;
            });
            viewer.layout();
            assertEquals(List.of(0, 1), asked, "the photos around the first");
            assertSame(viewer, play.getParent());
            assertFalse(play.isVisible(), "on the next page");

            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            drag(viewer, nanos, 300, 426, -150, 0);
            assertTrue(play.isVisible(), "pages in with its photo");
            // iOS's 20 px between the photos
            double stride = 393 + 20;
            assertEquals(196.5 + (1 - viewer.getPosition()) * stride, play.getBoundsInParent().getCenterX(), 0.51);
            release(viewer, nanos);

            viewer.setSelectedIndex(1);
            assertEquals(List.of(0, 1, 2), asked, "the next photo's once");
            assertTrue(play.isVisible());
            var photo = viewer.getCurrentView().getBoundsInParent();
            assertEquals(photo.getCenterX(), play.getBoundsInParent().getCenterX(), 0.51, "in the middle, snapped to the pixel");
            assertEquals(photo.getCenterY(), play.getBoundsInParent().getCenterY(), 0.51);
            viewer.setSelectedIndex(2);
            assertEquals(List.of(0, 1, 2), asked, "none past the last");
            assertFalse(play.isVisible(), "on the page before");

            viewer.getImages().set(0, new WritableImage(400, 300));
            assertEquals(List.of(0, 1, 2, 1, 2), asked, "again for new photos");
            viewer.setOverlayFactory(index -> null);
            assertEquals(List.of(0, 1, 2, 1, 2), asked);
            assertNull(play.getParent(), "gone with its factory");
        });
    }

    @FxTest
    public void overlayHidesWhileZoomed() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            var play = new Region();
            play.setPrefSize(56, 56);
            viewer.setOverlayFactory(index -> index == 0 ? play : null);
            viewer.layout();
            assertTrue(play.isVisible());
            zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
            zoom(viewer, ZoomEvent.ZOOM, 2, 196.5, 426);
            assertFalse(play.isVisible(), "zoomed in");
            zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 196.5, 426);
            assertFalse(play.isVisible(), "stays zoomed");
            zoom(viewer, ZoomEvent.ZOOM_STARTED, 1, 196.5, 426);
            zoom(viewer, ZoomEvent.ZOOM, 0.5, 196.5, 426);
            zoom(viewer, ZoomEvent.ZOOM_FINISHED, 1, 196.5, 426);
            assertEquals(1, viewer.getScale(), 1E-9);
            assertTrue(play.isVisible(), "back at the fit");
        });
    }

    // a tap on the overlay neither toggles the bars nor starts a double tap with the next tap on the photo
    @FxTest
    public void overlayTakesItsOwnTap() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            var played = new AtomicInteger();
            var play = new IconButton(Icons.PLAY, () -> played.incrementAndGet());
            viewer.setOverlayFactory(index -> index == 0 ? play : null);
            // as the pulse styles it in a shown scene
            viewer.applyCss();
            viewer.layout();
            var at = play.localToScene(play.getWidth() / 2, play.getHeight() / 2);
            fireAt(play, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            fireAt(play, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
            assertEquals(1, played.get());
            assertTrue(viewer.isChromeShowing());
            tap(viewer, at.getX(), at.getY() + 60);
            assertEquals(1, viewer.getScale(), 1E-9, "no double tap");
        });
    }

    // like a button in a pager, the drag goes to the viewer and the button does not fire at the release
    @FxTest
    public void dragFromTheOverlayMovesThePager() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.IOS);
            var played = new AtomicInteger();
            var play = new IconButton(Icons.PLAY, () -> played.incrementAndGet());
            viewer.setOverlayFactory(index -> index == 0 ? play : null);
            // as the pulse styles it in a shown scene
            viewer.applyCss();
            viewer.layout();
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            var at = play.localToScene(play.getWidth() / 2, play.getHeight() / 2);
            fireAt(play, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            for (int i = 1; i <= 10; i++) {
                nanos[0] += 8_000_000;
                fireAt(play, MouseEvent.MOUSE_DRAGGED, at.getX() - 30 * i, at.getY());
            }
            assertTrue(viewer.getPosition() > 0.5, "paged: " + viewer.getPosition());
            assertFalse(play.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("active")), "let go of the press");
            nanos[0] += 200_000_000;
            fireAt(play, MouseEvent.MOUSE_RELEASED, at.getX() - 300, at.getY());
            assertEquals(1, viewer.getSelectedIndex());
            assertEquals(0, played.get());
        });
    }

    @FxTest
    public void captionStaysOutOfTheSafeArea() {
        FxTestToolkit.runAndWait(() -> {
            try {
                SystemServices.setSystemSafeArea(new SimpleObjectProperty<>(new Insets(59, 0, 34, 0)));
                for (MobileOs platform : PLATFORMS) {
                    var viewer = still(platform);
                    viewer.setCaptionFactory(index -> "Photo " + index);
                    viewer.applyCss();
                    viewer.layout();
                    var caption = viewer.getCaptionLabel();
                    assertTrue(caption.getPadding().getBottom() >= 34, platform + ": " + caption.getPadding());
                    assertEquals(852, caption.getLayoutY() + caption.getHeight(), 1E-9, platform + " at the bottom edge");
                }
            } finally {
                SystemServices.setSystemSafeArea(null);
            }
        });
    }

    @FxTest
    public void longCaptionKeepsToAThird() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            viewer.setCaptionFactory(index -> "A line of a long caption\n".repeat(60));
            viewer.applyCss();
            viewer.layout();
            var caption = viewer.getCaptionLabel();
            assertTrue(caption.prefHeight(393) > 852 / 3.0, "longer than a third");
            assertTrue(caption.getHeight() <= 852 / 3.0, "height " + caption.getHeight());
            assertEquals(852, caption.getLayoutY() + caption.getHeight(), 1E-9);
        });
    }

    // The portrait photo is 982.5 x 1310 px at 2.5x, so the middle can move 294.75 px sideways and 229 px up or down.
    // On iOS the photo goes further with the rubber band of UIScrollView while the finger holds it.
    @FxTest
    public void panStaysInsideTheEdges() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var viewer = still(platform);
                viewer.setSelectedIndex(1);
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                doubleTap(viewer, nanos, 196.5, 426);
                assertEquals(2.5, viewer.getScale(), 1E-9, platform.name());
                drag(viewer, nanos, 196.5, 426, -100, -500);
                assertEquals(-100, viewer.getPanX(), 1E-9, platform.name());
                if (platform.isIos()) {
                    assertTrue(viewer.getPanY() < -229, platform + " banded: " + viewer.getPanY());
                } else {
                    assertEquals(-229, viewer.getPanY(), 1E-9, platform.name());
                }
                release(viewer, nanos);
                assertEquals(-229, viewer.getPanY(), 1E-9, platform + " back at the edge");
                assertEquals(1, viewer.getSelectedIndex(), platform.name());
            }
        });
    }

    // the 400 dp/s of Compose's pager, a slower release short of the middle goes back
    @FxTest
    public void slowReleaseIsNoFling() {
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            // 200 px/s
            fire(viewer, MouseEvent.MOUSE_PRESSED, 300, 426);
            for (int i = 1; i <= 10; i++) {
                nanos[0] += 30_000_000;
                fire(viewer, MouseEvent.MOUSE_DRAGGED, 300 - 6 * i, 426);
            }
            nanos[0] += 8_000_000;
            fire(viewer, MouseEvent.MOUSE_RELEASED, 240, 426);
            assertEquals(0, viewer.getSelectedIndex());
        });
    }

    @FxTest
    public void panHandsOverToThePager() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                double stride = 393 + (platform.isIos() ? 20 : 16);
                var viewer = still(platform);
                viewer.setSelectedIndex(1);
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                doubleTap(viewer, nanos, 196.5, 426);
                // to the right edge of the photo and 100 px further
                drag(viewer, nanos, 300, 426, -394.75, 0);
                assertEquals(-294.75, viewer.getPanX(), 1E-9, platform.name());
                assertEquals(1 + 100 / stride, viewer.getPosition(), 1E-9, platform.name());
                release(viewer, nanos);
                assertEquals(1, viewer.getPosition(), platform + " back, held still before the middle");
                assertEquals(2.5, viewer.getScale(), 1E-9, platform + " still zoomed");

                // From the edge the pager takes the whole drag. Past the middle it goes to the next photo, which is at
                // the fit.
                drag(viewer, nanos, 300, 426, -250, 0);
                assertEquals(-294.75, viewer.getPanX(), 1E-9, platform.name());
                release(viewer, nanos);
                assertEquals(2, viewer.getSelectedIndex(), platform.name());
                assertEquals(1, viewer.getScale(), platform.name());
                assertEquals(0, viewer.getPanX(), platform.name());

                // past the last photo only iOS's rubber band
                drag(viewer, nanos, 300, 426, -200, 0);
                if (platform.isIos()) {
                    assertTrue(viewer.getPosition() > 2.1, platform + " banded: " + viewer.getPosition());
                } else {
                    assertEquals(2, viewer.getPosition(), platform.name());
                }
                release(viewer, nanos);
                assertEquals(2, viewer.getPosition(), platform.name());
            }
        });
    }

    // a second swipe that catches the pager on its way to the next photo goes on to the one after
    @Test
    public void swipeThatCatchesThePagerGoesOn() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var viewer = shown(platform);
            FxTestToolkit.runAndWait(() -> {
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                drag(viewer, nanos, 300, 426, -250, 0);
                release(viewer, nanos);
                drag(viewer, nanos, 380, 426, -500, 0);
                release(viewer, nanos);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getSelectedIndex() == viewer.getPosition()));
            FxTestToolkit.runAndWait(() -> assertEquals(2, viewer.getSelectedIndex(), platform + " at " + viewer.getPosition()));
        }
    }

    // a zoomed photo that the pager leaves stays zoomed when a press catches the pager past the middle
    @Test
    public void catchKeepsAZoomedPhotoZoomed() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var viewer = shown(platform);
            long[] nanos = {0};
            FxTestToolkit.runAndWait(() -> {
                viewer.nanoTime = () -> nanos[0];
                doubleTap(viewer, nanos, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getScale() > 2.8));
            FxTestToolkit.runAndWait(() -> {
                drag(viewer, nanos, 300, 426, -650, 0);
                release(viewer, nanos);
                assertTrue(viewer.getPosition() > 0.5, platform + " past the middle: " + viewer.getPosition());
                fire(viewer, MouseEvent.MOUSE_PRESSED, 300, 426);
                assertTrue(viewer.getScale() > 2, platform + " still zoomed: " + viewer.getScale());
                fire(viewer, MouseEvent.MOUSE_RELEASED, 300, 426);
            });
        }
    }

    // a tap that stops the pager or the spring back after a drag down lets the motion finish afterwards
    @Test
    public void tapThatStopsTheSettlingMotionLetsItFinish() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var paged = shown(platform);
            FxTestToolkit.runAndWait(() -> {
                long[] nanos = {0};
                paged.nanoTime = () -> nanos[0];
                drag(paged, nanos, 300, 426, -250, 0);
                release(paged, nanos);
                tap(paged, 300, 426);
                assertNotEquals(Math.rint(paged.getPosition()), paged.getPosition(), platform + " caught between two photos");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> paged.getPosition() == Math.rint(paged.getPosition())));
            var dragged = shown(platform);
            FxTestToolkit.runAndWait(() -> {
                long[] nanos = {0};
                dragged.nanoTime = () -> nanos[0];
                drag(dragged, nanos, 196.5, 300, 0, 60);
                release(dragged, nanos);
                tap(dragged, 196.5, 300);
                assertEquals(60, dragged.getDragY(), 1E-9, platform + " caught on its way back");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> dragged.getDragY() == 0));
        }
    }

    @FxTest
    public void dragDownClosesOrSpringsBack() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var closed = new AtomicInteger();
                var viewer = still(platform);
                viewer.setCaptionFactory(index -> "Photo " + index);
                viewer.setOnHidden(() -> closed.incrementAndGet());
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                drag(viewer, nanos, 196.5, 300, 0, 80);
                assertEquals(80, viewer.getDragY(), 1E-9, platform.name());
                assertTrue(viewer.getCurrentView().getScaleX() < 1, platform + " shrinks");
                assertEquals(1 - 80 / 426.0, viewer.lookup(".backdrop").getOpacity(), 1E-9, platform + " fades");
                assertEquals(viewer.lookup(".top-bar").getOpacity(), viewer.getCaptionLabel().getOpacity(), platform + " the caption with the bar");
                assertTrue(viewer.getCaptionLabel().getOpacity() < 1, platform.name());
                // held still before an eighth of the height
                release(viewer, nanos);
                assertEquals(0, viewer.getDragY(), platform.name());
                assertTrue(viewer.isShowing(), platform.name());

                drag(viewer, nanos, 196.5, 300, 0, 120);
                release(viewer, nanos);
                assertNull(viewer.getParent(), platform + " closed");
                assertEquals(1, closed.get(), platform.name());

                // a flick of 40 px at 1250 px/s
                var flicked = still(platform);
                flicked.nanoTime = () -> nanos[0];
                fire(flicked, MouseEvent.MOUSE_PRESSED, 196.5, 300);
                for (int i = 1; i <= 5; i++) {
                    nanos[0] += 8_000_000;
                    fire(flicked, MouseEvent.MOUSE_DRAGGED, 196.5, 300 + 10 * i);
                }
                fire(flicked, MouseEvent.MOUSE_RELEASED, 196.5, 350);
                assertNull(flicked.getParent(), platform + " flicked away");
            }
        });
    }

    @FxTest
    public void backAndEscapeClose() throws Exception {
        var closed = new AtomicInteger();
        FxTestToolkit.runAndWait(() -> {
            var viewer = still(MobileOs.ANDROID);
            viewer.setOnHidden(() -> closed.incrementAndGet());
            var root = MobileRoot.of(viewer.getParent());
            assertTrue(root.back());
            assertNull(viewer.getParent());
            assertEquals(1, closed.get());
            assertFalse(root.back(), "nothing left to close");

            viewer.show(root);
            root.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(viewer.getParent(), "Escape");
            assertEquals(2, closed.get());
        });
        var viewer = shown(MobileOs.IOS);
        Pulses.waitUntilNoPulses(viewer.getScene());
        FxTestToolkit.runAndWait(() -> {
            assertTrue(MobileRoot.of(viewer.getParent()).back());
            assertFalse(viewer.isShowing(), "leaving");
            assertNotNull(viewer.getParent(), "on its way out");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.getParent() == null));
    }

    // On Android the icons of the navigation bar have to be light over the black viewer until it closes. On iOS the
    // appearance of the status bar stays the one of the app. The status bar hides with the black of :immersive, like in
    // Photos, and comes back when the viewer closes.
    @FxTest
    public void systemBarsTurnLightOverTheBlack() throws Exception {
        var app = FxTestToolkit.runAndWait(MobileTheme::getAppearance);
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        var told = host.getSystemAppearances();
        var hidden = host.getStatusBarHiddenStates();
        try {
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of(false), hidden, "the state when set");
                hidden.clear();
                var viewer = still(MobileOs.ANDROID);
                assertEquals(List.of(app, MobileTheme.Appearance.DARK), told, "shown");
                assertTrue(MobileRoot.of(viewer.getParent()).back());
                assertEquals(List.of(app, MobileTheme.Appearance.DARK, app), told, "closed");
                assertEquals(List.of(), hidden, "Android keeps its status bar");
                told.clear();
            });
            var viewer = shown(MobileOs.IOS);
            Pulses.waitUntilNoPulses(viewer.getScene());
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of(), told, "on the system background");
                assertEquals(List.of(), hidden, "with the top bar");
                tap(viewer, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !viewer.isChromeShowing()));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of(), told, "immersive");
                assertEquals(List.of(true), hidden, "immersive");
                tap(viewer, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(viewer::isChromeShowing));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(List.of(true, false), hidden, "the top bar again");
                tap(viewer, 196.5, 426);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !viewer.isChromeShowing()));
            FxTestToolkit.runAndWait(() -> {
                viewer.hide();
                assertEquals(List.of(true, false, true, false), hidden, "leaving");
                assertEquals(List.of(), told, "leaving");
            });
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    // A viewer whose root left the scene gives Android's bars back
    @Test
    public void systemBarsFollowTheAppOnceThePageLeaves() throws Exception {
        var app = FxTestToolkit.runAndWait(MobileTheme::getAppearance);
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        var told = host.getSystemAppearances();
        try {
            FxTestToolkit.runAndWait(() -> {
                var viewer = still(MobileOs.ANDROID);
                assertEquals(List.of(app, MobileTheme.Appearance.DARK), told, "shown");
                viewer.getScene().setRoot(new Region());
                assertTrue(viewer.isShowing(), "still in its root");
                assertEquals(List.of(app, MobileTheme.Appearance.DARK, app), told, "the page gone");
            });
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    // a viewer embedded in a page, like in the sampler, has the bar of the app above it and must not change the system
    // bars of Android
    @Test
    public void embeddedViewerLeavesTheSystemBars() throws Exception {
        var app = FxTestToolkit.runAndWait(MobileTheme::getAppearance);
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        try {
            FxTestToolkit.runAndWait(() -> {
                var page = new MobileRoot(new Region());
                var window = new MobileRoot(new StackPane(page));
                scene(MobileOs.ANDROID, window);
                window.applyCss();
                window.layout();
                var viewer = new PhotoViewer(photos());
                viewer.show(page);
                opened.add(viewer);
                assertTrue(viewer.isShowing());
                assertEquals(List.of(app), host.getSystemAppearances());
            });
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    // A viewer at rest asks for no pulse, also after a zoom and a page
    @FxTest
    public void asksForNoPulseAtRest() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var viewer = shown(platform);
            var scene = viewer.getScene();
            Pulses.waitUntilNoPulses(scene);
            FxTestToolkit.runAndWait(() -> {
                long[] nanos = {0};
                viewer.nanoTime = () -> nanos[0];
                doubleTap(viewer, nanos, 196.5, 426);
            });
            Pulses.waitUntilNoPulses(scene);
            FxTestToolkit.runAndWait(() -> assertTrue(viewer.getScale() > 2, platform.name()));
            assertEquals(0, Pulses.countPulses(scene, Duration.millis(300)), platform.name());
        }
    }

    // iOS's Reduce Motion fades the viewer in place, full motion also grows it a little
    @FxTest
    public void reducedMotionFadesInPlace() throws Exception {
        for (MobileTheme.Animations level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED}) {
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Region()));
            FxTestToolkit.showScene(() -> scene(MobileOs.IOS, root), 393, 852);
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(root.getScene(), level);
                var viewer = new PhotoViewer(photos());
                viewer.show(root);
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertEquals(0, viewer.getCurrentView().getOpacity(), level.name());
                assertEquals(level == MobileTheme.Animations.FULL ? 0.92 : 1, viewer.getCurrentView().getScaleX(), 1E-9, level.name());
            });
            Pulses.waitUntilNoPulses(root.getScene());
            FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(root.getScene(), MobileTheme.Animations.FULL));
        }
    }

    // The viewer opens from the square crop of the tapped thumbnail to the fit, and closes into the thumbnail of the
    // current photo. The thumbnail is hidden during the motion.
    @Test
    public void flightFromTheThumbnailAndBackIntoTheCurrentOne() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var thumbnails = thumbnails();
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Pane(thumbnails.toArray(Node[]::new))));
            FxTestToolkit.showScene(() -> scene(platform, root), 393, 852);
            FxTestToolkit.runAndWait(() -> {
                var viewer = new PhotoViewer(photos());
                opened.add(viewer);
                viewer.setThumbnailLookup(thumbnails::get);
                viewer.show(thumbnails.getFirst());
                FxTestToolkit.runLayoutPulse(root.getScene());
                assertBounds(new BoundingBox(20, 100, 86, 86), viewer.getCurrentView().getBoundsInParent(), platform + " the crop");
                assertEquals(86 * 4 / 3.0, viewer.getCurrentView().getFitWidth() * viewer.getCurrentView().getScaleX(), 1E-9, platform + " covers it");
                assertEquals(1, viewer.getCurrentView().getOpacity(), platform.name());
                assertEquals(0, viewer.lookup(".backdrop").getOpacity(), platform.name());
                assertFalse(thumbnails.getFirst().isVisible(), platform + " hidden while it flies");

                viewer.finishMotion();
                assertBounds(new BoundingBox(0, (852 - 294.75) / 2, 393, 294.75), viewer.getCurrentView().getBoundsInParent(), platform + " the fit");
                assertNull(viewer.getCurrentView().getClip(), platform.name());
                assertTrue(thumbnails.getFirst().isVisible(), platform + " back once it landed");

                viewer.setSelectedIndex(2);
                viewer.hide();
                assertFalse(thumbnails.get(2).isVisible(), platform.name());
                assertTrue(thumbnails.getFirst().isVisible(), platform.name());
                viewer.finishMotion();
                assertNull(viewer.getParent(), platform.name());
                assertBounds(new BoundingBox(200, 100, 86, 86), viewer.getCurrentView().getBoundsInParent(), platform + " into the current one");
                assertTrue(thumbnails.get(2).isVisible(), platform.name());
            });
        }
    }

    // a flick down shrinks it into the thumbnail from where the finger left it
    @Test
    public void dragDownShrinksIntoTheThumbnailFromTheFingerPosition() throws Exception {
        var thumbnails = thumbnails();
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Pane(thumbnails.toArray(Node[]::new))));
        FxTestToolkit.showScene(() -> scene(MobileOs.IOS, root), 393, 852);
        FxTestToolkit.runAndWait(() -> {
            var viewer = new PhotoViewer(photos());
            opened.add(viewer);
            viewer.setThumbnailLookup(thumbnails::get);
            viewer.setSelectedIndex(1);
            viewer.show(thumbnails.get(1));
            FxTestToolkit.runLayoutPulse(root.getScene());
            viewer.finishMotion();
            long[] nanos = {0};
            viewer.nanoTime = () -> nanos[0];
            drag(viewer, nanos, 196.5, 300, 0, 120);
            var dragged = viewer.getCurrentView().getBoundsInParent();
            assertTrue(dragged.getHeight() < 524, "shrunk by the drag");
            release(viewer, nanos);
            assertFalse(viewer.isShowing());
            assertFalse(thumbnails.get(1).isVisible());
            viewer.requestLayout();
            FxTestToolkit.runLayoutPulse(root.getScene());
            assertBounds(dragged, viewer.getCurrentView().getBoundsInParent(), "from the dragged place and scale");
            viewer.finishMotion();
            assertBounds(new BoundingBox(110, 100, 86, 86), viewer.getCurrentView().getBoundsInParent(), "into the thumbnail");
            assertTrue(thumbnails.get(1).isVisible());
        });
    }

    // if there is no thumbnail or it is scrolled away, the viewer fades like without a lookup, and so it does with
    // reduced motion
    @Test
    public void flightFallsBackToTheFade() throws Exception {
        for (MobileTheme.Animations level : new MobileTheme.Animations[]{MobileTheme.Animations.FULL, MobileTheme.Animations.REDUCED}) {
            var thumbnails = thumbnails();
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Pane(thumbnails.toArray(Node[]::new))));
            FxTestToolkit.showScene(() -> scene(MobileOs.IOS, root), 393, 852);
            FxTestToolkit.runAndWait(() -> {
                MotionScenes.setAnimations(root.getScene(), level);
                thumbnails.get(1).setTranslateY(-400);
                boolean full = level == MobileTheme.Animations.FULL;
                for (int index = 0; index < 3; index++) {
                    var viewer = new PhotoViewer(photos());
                    opened.add(viewer);
                    int shown = index;
                    viewer.setThumbnailLookup(i -> i == 2 ? null : thumbnails.get(i));
                    viewer.setSelectedIndex(index);
                    viewer.show(root);
                    FxTestToolkit.runLayoutPulse(root.getScene());
                    boolean flies = full && index == 0;
                    String what = level + " " + index;
                    assertEquals(flies ? 1 : 0, viewer.getCurrentView().getOpacity(), what);
                    assertEquals(flies ? 86 * 4 / 3.0 / 393 : full ? 0.92 : 1, viewer.getCurrentView().getScaleX(), 1E-9, what);
                    assertEquals(!flies, thumbnails.get(shown).isVisible(), what);
                    viewer.finishMotion();
                    viewer.hide();
                    viewer.finishMotion();
                    assertTrue(thumbnails.get(shown).isVisible(), what);
                }
                MotionScenes.setAnimations(root.getScene(), MobileTheme.Animations.FULL);
            });
        }
    }

    // photos that outlive the viewer, e.g., static ones in an app
    @FxTest
    public void sharedPhotosDoNotKeepTheViewerAlive() throws Exception {
        var shared = photos();
        var viewer = FxTestToolkit.runAndWait(() -> {
            var root = new MobileRoot(new Region());
            var scene = scene(MobileOs.IOS, root);
            scene.getPreferences().setReducedMotion(true);
            root.applyCss();
            root.layout();
            var shown = new PhotoViewer(shared);
            shown.show(root);
            root.layout();
            shown.hide();
            return new WeakReference<>(shown);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> viewer.get() == null || viewer.get().getParent() == null));
        FxTestToolkit.runAndWait(() -> {
            for (int i = 0; i < 20 && viewer.get() != null; i++) {
                System.gc();
            }
            assertNull(viewer.get(), "the photos keep no viewer");
        });
        assertEquals(400, shared.getFirst().getWidth());
    }

    // without motion in a scene that is not shown, so everything jumps to the final position
    private static PhotoViewer still(MobileOs platform) {
        var root = new MobileRoot(new Region());
        var scene = scene(platform, root);
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        var viewer = new PhotoViewer(photos());
        viewer.show(root);
        root.layout();
        opened.add(viewer);
        return viewer;
    }

    private static PhotoViewer shown(MobileOs platform) throws Exception {
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new Region()));
        FxTestToolkit.showScene(() -> scene(platform, root), 393, 852);
        FxTestToolkit.waitForEvents();
        var shown = FxTestToolkit.runAndWait(() -> {
            var viewer = new PhotoViewer(photos());
            viewer.show(root);
            opened.add(viewer);
            return viewer;
        });
        // laid out by the pulse
        FxTestToolkit.waitForEvents();
        return shown;
    }

    private static Scene scene(MobileOs platform, MobileRoot root) {
        var scene = new Scene(root, 393, 852);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        return scene;
    }

    // 86 px squares in a row from 20, 100, same as in a grid
    private static List<Region> thumbnails() {
        var thumbnails = new ArrayList<Region>();
        for (int i = 0; i < 3; i++) {
            var thumbnail = new Region();
            thumbnail.setPrefSize(86, 86);
            thumbnail.relocate(20 + 90 * i, 100);
            thumbnails.add(thumbnail);
        }
        return thumbnails;
    }

    private static void assertBounds(Bounds expected, Bounds actual, String message) {
        assertEquals(expected.getMinX(), actual.getMinX(), 1E-3, message);
        assertEquals(expected.getMinY(), actual.getMinY(), 1E-3, message);
        assertEquals(expected.getWidth(), actual.getWidth(), 1E-3, message);
        assertEquals(expected.getHeight(), actual.getHeight(), 1E-3, message);
    }

    // with fewer pixels than three times their fit
    private static List<Image> photos() {
        return List.of(new WritableImage(400, 300), new WritableImage(300, 400), new WritableImage(400, 300));
    }

    // a test resource that loads in the background
    private static Image loading(String name) {
        return new Image(PhotoViewerTest.class.getResource(name).toExternalForm(), true);
    }

    private static void tap(PhotoViewer viewer, double x, double y) {
        fire(viewer, MouseEvent.MOUSE_PRESSED, x, y);
        fire(viewer, MouseEvent.MOUSE_RELEASED, x, y);
    }

    private static void doubleTap(PhotoViewer viewer, long[] nanos, double x, double y) {
        tap(viewer, x, y);
        nanos[0] += 100_000_000;
        tap(viewer, x, y);
        nanos[0] += 400_000_000;
    }

    // drags past the touch slop and then by the distance in steps of 8 ms, without a release
    private static void drag(PhotoViewer viewer, long[] nanos, double x, double y, double dx, double dy) {
        fire(viewer, MouseEvent.MOUSE_PRESSED, x, y);
        double slop = 10;
        double sx = dx == 0 ? 0 : Math.signum(dx) * slop;
        double sy = dy == 0 ? 0 : Math.signum(dy) * slop;
        fire(viewer, MouseEvent.MOUSE_DRAGGED, x + sx, y + sy);
        for (int i = 1; i <= 10; i++) {
            nanos[0] += 8_000_000;
            fire(viewer, MouseEvent.MOUSE_DRAGGED, x + sx + dx * i / 10, y + sy + dy * i / 10);
        }
        lastX = x + sx + dx;
        lastY = y + sy + dy;
    }

    // held still for a fifth of a second, so the finger has no speed
    private static void release(PhotoViewer viewer, long[] nanos) {
        nanos[0] += 200_000_000;
        fire(viewer, MouseEvent.MOUSE_RELEASED, lastX, lastY);
        nanos[0] += 400_000_000;
    }

    // the zoom of a trackpad, while the pinch on a touch screen comes from the touches
    private static void zoom(PhotoViewer viewer, EventType<ZoomEvent> type, double factor, double x, double y) {
        Event.fireEvent(viewer, new ZoomEvent(type, x, y, x, y, false, false, false, false, false, false, factor, factor, null));
    }

    // Two fingers side by side around the middle at x and y. The first one goes down first and lifts last.
    private static void press(PhotoViewer viewer, double x, double y, double spread) {
        touch(viewer, TouchEvent.TOUCH_PRESSED, point(viewer, 1, TouchPoint.State.PRESSED, x - spread / 2, y));
        touch(viewer, TouchEvent.TOUCH_PRESSED, point(viewer, 1, TouchPoint.State.STATIONARY, x - spread / 2, y),
                point(viewer, 2, TouchPoint.State.PRESSED, x + spread / 2, y));
    }

    private static void move(PhotoViewer viewer, double x, double y, double spread) {
        touch(viewer, TouchEvent.TOUCH_MOVED, point(viewer, 1, TouchPoint.State.MOVED, x - spread / 2, y),
                point(viewer, 2, TouchPoint.State.MOVED, x + spread / 2, y));
    }

    private static void lift(PhotoViewer viewer, double x, double y, double spread) {
        touch(viewer, TouchEvent.TOUCH_RELEASED, point(viewer, 1, TouchPoint.State.STATIONARY, x - spread / 2, y),
                point(viewer, 2, TouchPoint.State.RELEASED, x + spread / 2, y));
        touch(viewer, TouchEvent.TOUCH_RELEASED, point(viewer, 1, TouchPoint.State.RELEASED, x - spread / 2, y));
    }

    // for the last of the points
    private static void touch(PhotoViewer viewer, EventType<TouchEvent> type, TouchPoint... points) {
        var point = points[points.length - 1];
        Event.fireEvent(viewer, new TouchEvent(type, point, List.of(points), 1, false, false, false, false));
    }

    private static TouchPoint point(PhotoViewer viewer, int id, TouchPoint.State state, double x, double y) {
        return new TouchPoint(id, state, x, y, x, y, viewer, new PickResult(viewer, x, y));
    }

    private static void fire(PhotoViewer viewer, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(viewer, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // at a node in the viewer, where the scene also sends the drag and the release
    private static void fireAt(Node node, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(node, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false,
                new PickResult(node, sceneX, sceneY)));
    }

    private static double lastX;
    private static double lastY;
    // the viewers opened by still() and shown(), only used on the FX thread
    private static final List<PhotoViewer> opened = new ArrayList<>();

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}

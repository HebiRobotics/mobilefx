package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests a carousel that is 393 px wide with the 186 px items of the theme, 56 px small items, and 8 px between them
 * (multi-browse: 186, 135, 56). A release snaps by the speed of the touch samples, and uncontained items glide as far
 * as a page of the platform. The tests set the clock of the skin.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CarouselTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void multiBrowseKeylines() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, carousel);
                assertEquals(List.of(186.0, 135.0, 56.0), widths(carousel), platform.name());
                assertEquals(List.of(0.0, 194.0, 337.0), lefts(carousel), platform.name());

                // the small and medium slots move to the start one at a time toward the end
                carousel.setSelectedIndex(4);
                assertEquals(List.of(56.0, 186.0, 135.0), widths(carousel), platform.name());
                carousel.setSelectedIndex(7);
                assertEquals(5, carousel.getSelectedIndex(), "as far as the end lets it");
                assertEquals(List.of(56.0, 135.0, 186.0), widths(carousel), platform.name());
                assertEquals(List.of(0.0, 64.0, 207.0), lefts(carousel), platform.name());
            });
        }
    }

    @FxTest
    public void widthsBetweenKeylines() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            layOut(MobileOs.ANDROID, carousel);
            // held after half an item, so each item is halfway to the next keyline, and the first one halfway to the
            // small one past the start
            fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 280, 50);
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 280 - 97, 50);
            assertEquals(List.of(121.0, 160.5, 95.5, 56.0), widths(carousel));
            var first = items(carousel).get(0);
            // the content is cut around the middle of an item as wide as a large one, not scaled
            assertEquals(186, first.getWidth());
            assertEquals((186 - 121) / 2.0, ((Rectangle) first.getClip()).getX(), 1E-9);
            assertEquals(1, first.getScaleX());
        });
    }

    // a picture is as wide as a large item, however much of it the keylines show, on the color of the item
    @FxTest
    public void imageRegionTakesTheItemsWidth() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var carousel = new Carousel();
            for (int i = 0; i < 8; i++) {
                var picture = new ImageRegion(new WritableImage(1200, 800));
                carousel.getItems().add(picture);
            }
            layOut(MobileOs.IOS, carousel);
            for (int index : new int[]{0, 3, 5}) {
                carousel.setSelectedIndex(index);
                carousel.layout();
                for (Region item : items(carousel)) {
                    if (item.isVisible()) {
                        var picture = (ImageRegion) item.getChildrenUnmodifiable().get(0);
                        assertEquals(186, picture.getWidth(), "at " + index);
                        assertNull(picture.getBackground(), "the item's color behind it");
                    }
                }
            }
        });
    }

    @FxTest
    public void heroAndUncontained() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var hero = carousel(Carousel.Layout.HERO);
            layOut(MobileOs.ANDROID, hero);
            assertEquals(List.of(329.0, 56.0), widths(hero));

            var uncontained = carousel(Carousel.Layout.UNCONTAINED);
            layOut(MobileOs.ANDROID, uncontained);
            assertEquals(List.of(186.0, 186.0, 186.0), widths(uncontained));
            assertEquals(List.of(0.0, 194.0, 388.0), lefts(uncontained));
        });
    }

    @FxTest
    public void snapsAfterRelease() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var carousel = FxTestToolkit.runAndWait(() -> {
                var created = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, created);
                // a third of an item from where the drag started, held still: back to the first
                fire(created, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(created, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(created, MouseEvent.MOUSE_DRAGGED, 225, 50);
                return created;
            });
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
                fire(carousel, MouseEvent.MOUSE_RELEASED, 225, 50);
                assertEquals(0, carousel.getSelectedIndex(), platform.name());
                assertEquals(0, left(carousel, 0), platform.name());
                // two thirds, held still: on to the next one
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 160, 50);
            });
            FxTestToolkit.advance(Duration.millis(150));
            FxTestToolkit.runAndWait(() -> {
                fire(carousel, MouseEvent.MOUSE_RELEASED, 160, 50);
                assertEquals(1, carousel.getSelectedIndex(), platform.name());
                assertEquals(0, left(carousel, 1), platform.name());
                // a quick flick past the middle goes on by exactly one item, even without a speed
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 170, 50);
                fire(carousel, MouseEvent.MOUSE_RELEASED, 170, 50);
                assertEquals(2, carousel.getSelectedIndex(), platform.name());
                assertEquals(List.of(186.0, 135.0, 56.0), widths(carousel), platform.name());
            });
        }
    }

    @FxTest
    public void buttonInAnItemTapsButNotAfterADrag() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var taps = new AtomicInteger();
            var button = new Button("Open");
            button.setOnAction(event -> taps.incrementAndGet());
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            carousel.getItems().set(0, new StackPane(button));
            layOut(MobileOs.ANDROID, carousel);
            var at = button.localToScene(button.getWidth() / 2, button.getHeight() / 2);
            fire(button, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            fire(button, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
            assertEquals(1, taps.get(), "a tap");

            fire(button, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 20, at.getY());
            fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 60, at.getY());
            fire(button, MouseEvent.MOUSE_RELEASED, at.getX() - 60, at.getY());
            assertEquals(1, taps.get(), "no tap after a drag");
            assertFalse(button.isArmed());
        });
    }

    @FxTest
    public void panInAnItemKeepsTheDrag() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var plot = new Region();
            plot.setPrefSize(100, 100);
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(plot).onPan(pans::add);
            var item = new StackPane(plot);
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            carousel.getItems().set(0, item);
            layOut(MobileOs.ANDROID, carousel);
            var before = widths(carousel);
            var at = plot.localToScene(plot.getWidth() / 2, plot.getHeight() / 2);
            drag(plot, at);
            carousel.layout();
            assertEquals(before, widths(carousel), "the carousel stayed");
            fire(plot, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
            assertTrue(pans.getLast().isEnd(), pans.toString());

            drag(item, at);
            carousel.layout();
            assertNotEquals(before, widths(carousel), "beside the pan the carousel's");
            fire(item, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
        });
    }

    @FxTest
    public void pressOnAPanCatchesAMovingCarousel() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var plot = new Region();
            plot.setPrefSize(100, 100);
            Gestures.installUnstyled(plot).onPan(pan -> {});
            var item = new StackPane(plot);
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            carousel.getItems().set(0, item);
            layOut(MobileOs.ANDROID, carousel, true);
            var at = plot.localToScene(plot.getWidth() / 2, plot.getHeight() / 2);
            drag(item, at);
            fire(item, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
            fire(plot, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            carousel.layout();
            var caught = widths(carousel);
            FxTestToolkit.advance(Duration.millis(50));
            carousel.layout();
            assertEquals(caught, widths(carousel), "held where the press caught it");
            fire(plot, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
        });
    }

    // as in a UIScrollView, see ScrollingTest
    @FxTest
    public void restedPressStaysWithAButtonOnIos() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (long restMillis : new long[]{50, 120}) {
                    String name = platform + " after " + restMillis + " ms";
                    boolean kept = platform.isIos() && restMillis == 120;
                    var taps = new AtomicInteger();
                    var button = new Button("Open");
                    button.setOnAction(event -> taps.incrementAndGet());
                    var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                    carousel.getItems().set(0, new StackPane(button));
                    layOut(platform, carousel);
                    // the second pass sets the motion of the skin
                    carousel.applyCss();
                    long[] nanos = new long[1];
                    ((CarouselSkin) carousel.getSkin()).nanoTime = () -> nanos[0];
                    var before = lefts(carousel);
                    var at = button.localToScene(button.getWidth() / 2, button.getHeight() / 2);
                    fire(button, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
                    nanos[0] += restMillis * 1_000_000;
                    fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 20, at.getY());
                    fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 60, at.getY());
                    assertEquals(kept, before.equals(lefts(carousel)), name + " the carousel stays");
                    assertEquals(kept, button.isArmed(), name + " armed");
                    fire(button, MouseEvent.MOUSE_RELEASED, at.getX() - 60, at.getY());
                    assertEquals(kept ? 1 : 0, taps.get(), name + " fires at the lift");
                }
            }
        });
    }

    @FxTest
    public void springsOntoTheItem() throws Exception {
        var carousel = FxTestToolkit.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxTestToolkit.showScene(() -> scene(MobileOs.IOS, new StackPane(carousel)), 393, 400);
        FxTestToolkit.runAndWait(() -> {
            fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
            FxTestToolkit.advance(Duration.millis(16));
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
            FxTestToolkit.advance(Duration.millis(16));
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 270, 50);
            FxTestToolkit.advance(Duration.millis(16));
            fire(carousel, MouseEvent.MOUSE_RELEASED, 270, 50);
            assertEquals(0, carousel.getSelectedIndex(), "still moving");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> carousel.getSelectedIndex() == 1));
        FxTestToolkit.runAndWait(() -> assertEquals(0, left(carousel, 1), 0.5));
    }

    @FxTest
    public void reducedMotionJumps() throws Exception {
        var carousel = FxTestToolkit.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxTestToolkit.showScene(() -> scene(MobileOs.ANDROID, new StackPane(carousel)), 393, 400);
        FxTestToolkit.runAndWait(() -> {
            carousel.setSelectedIndex(2);
            assertEquals(337, left(carousel, 2), 0.5, "on its way");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> left(carousel, 2) == 0));
        FxTestToolkit.runAndWait(() -> {
            carousel.getScene().getPreferences().setReducedMotion(true);
            carousel.setSelectedIndex(4);
            assertEquals(List.of(56.0, 186.0, 135.0), widths(carousel));
        });
    }

    // cached at rest, not while a finger, a spring or a glide moves them, as each frame would rebuild the caches
    @FxTest
    public void cachedAtRest() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, carousel, true);
                assertEquals(List.of(true), cached(carousel), platform + " at rest");
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 160, 50);
                assertEquals(List.of(false), cached(carousel), platform + " under the finger");
                FxTestToolkit.advance(Duration.millis(150));
                fire(carousel, MouseEvent.MOUSE_RELEASED, 160, 50);
                FxTestToolkit.advance(Duration.millis(32));
                assertEquals(0, carousel.getSelectedIndex(), platform + " still moving");
                assertEquals(List.of(false), cached(carousel), platform + " on its way");
                FxTestToolkit.advance(Duration.seconds(2));
                assertEquals(1, carousel.getSelectedIndex(), platform.name());
                assertEquals(List.of(true), cached(carousel), platform + " come to rest");

                // reduced motion jumps to rest on the release
                var jumping = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, jumping);
                fire(jumping, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(jumping, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(jumping, MouseEvent.MOUSE_DRAGGED, 160, 50);
                assertEquals(List.of(false), cached(jumping), platform + " under the finger");
                fire(jumping, MouseEvent.MOUSE_RELEASED, 160, 50);
                FxTestToolkit.advance(Duration.millis(100));
                assertEquals(List.of(true), cached(jumping), platform + " jumped");

                // a glide that the end stops
                var atTheEnd = carousel(Carousel.Layout.UNCONTAINED);
                layOut(platform, atTheEnd, true);
                atTheEnd.applyCss();
                var glide = ((CarouselSkin) atTheEnd.getSkin()).glide;
                flick(atTheEnd, 3000, 40, 1, 0);
                assertEquals(Animation.Status.RUNNING, glide.getStatus(), platform.name());
                assertEquals(List.of(false), cached(atTheEnd), platform + " gliding");
                glide.interpolate(0.5);
                assertEquals(Animation.Status.STOPPED, glide.getStatus(), platform + " is over at the end");
                FxTestToolkit.advance(Duration.millis(100));
                assertEquals(List.of(true), cached(atTheEnd), platform + " at the end");
            }
        });
    }

    // at rest the item in view caches at once and the others on screen one per frame, so that no frame builds them all
    @FxTest
    public void cachesOneItemPerFrameAtRest() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, carousel);
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 160, 50);
                fire(carousel, MouseEvent.MOUSE_RELEASED, 160, 50);
                assertEquals(1, carousel.getSelectedIndex(), platform.name());
                var onScreen = items(carousel).stream().filter(Node::isVisible).toList();
                assertTrue(onScreen.size() > 2, platform + " shows " + onScreen.size());
                assertTrue(items(carousel).get(1).isCache(), platform + " in view");
                int waiting = onScreen.size() - 1;
                assertEquals(waiting, uncached(onScreen), platform + " at rest");
                FxTestToolkit.advance(FRAME);
                assertEquals(waiting, uncached(onScreen), platform + " in the frame that draws the item in view");
                while (waiting > 0) {
                    FxTestToolkit.advance(FRAME);
                    assertEquals(--waiting, uncached(onScreen), platform + " a frame later");
                }
                assertEquals(List.of(true), cached(carousel), platform.name());
            }
        });
    }

    @FxTest
    public void keysAndASidewaysWheelStepAnItem() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            layOut(MobileOs.ANDROID, carousel);
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.LEFT);
            assertEquals(1, carousel.getSelectedIndex());
            assertEquals(0, left(carousel, 1));
            key(carousel, KeyCode.LEFT);
            key(carousel, KeyCode.LEFT);
            assertEquals(0, carousel.getSelectedIndex(), "stops at the start");

            assertTrue(scroll(carousel, -40, 0, false), "sideways");
            assertEquals(1, carousel.getSelectedIndex());
            assertFalse(scroll(carousel, 0, -40, false), "a vertical wheel is the page's");
            assertFalse(scroll(carousel, -40, 0, true), "a touch screen's scroll is a drag's");
            assertEquals(1, carousel.getSelectedIndex());
            assertTrue(scroll(carousel, 40, 0, false));
            assertEquals(0, carousel.getSelectedIndex());
        });
    }

    @FxTest
    public void keysStepFromWhereItIsHeading() throws Exception {
        var carousel = FxTestToolkit.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxTestToolkit.showScene(() -> scene(MobileOs.IOS, new StackPane(carousel)), 393, 400);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.RIGHT);
            assertEquals(0, carousel.getSelectedIndex(), "still moving");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> carousel.getSelectedIndex() == 2));
        FxTestToolkit.runAndWait(() -> assertEquals(0, left(carousel, 2), 0.5));
    }

    @FxTest
    public void verticalDragsGoToThePage() throws Exception {
        var carousel = FxTestToolkit.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        var scroll = FxTestToolkit.runAndWait(() -> {
            var filler = new Region();
            filler.setPrefHeight(2000);
            var created = new ScrollPane(new VBox(carousel, filler));
            created.setFitToWidth(true);
            layOut(MobileOs.IOS, created);
            FingerScroller.install(created);
            return created;
        });
        var item = FxTestToolkit.runAndWait(() -> items(carousel).get(1));
        var before = FxTestToolkit.runAndWait(() -> widths(carousel));
        FxTestToolkit.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_PRESSED, 250, 100);
            for (double y = 95; y >= 20; y -= 5) {
                fire(item, MouseEvent.MOUSE_DRAGGED, 252, y);
            }
        });
        // held still, so neither flings
        FxTestToolkit.advance(Duration.millis(150));
        FxTestToolkit.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_RELEASED, 252, 20);
            assertTrue(Scrolling.getVerticalOffset(scroll) > 50, "the page scrolled");
            assertEquals(0, carousel.getSelectedIndex());
            assertEquals(before, widths(carousel), "the carousel stayed");

            // a sideways drag belongs to the carousel, and the page forgets the press
            scroll.setVvalue(0);
            fire(item, MouseEvent.MOUSE_PRESSED, 250, 100);
            for (double x = 240; x >= 40; x -= 10) {
                fire(item, MouseEvent.MOUSE_DRAGGED, x, 103);
            }
        });
        FxTestToolkit.advance(Duration.millis(150));
        FxTestToolkit.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_RELEASED, 40, 103);
            assertEquals(0, scroll.getVvalue());
            assertEquals(1, carousel.getSelectedIndex());
        });
    }

    // A paged scroll view goes to the page that it would reach in 0.099 s at the speed of the release.
    // CarouselSnapHelper goes on in the direction of a fling of 50 dp/s or more.
    @FxTest
    public void snapsByTheSpeedOfTheRelease() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (double[] release : releases(platform)) {
                    var carousel = snapping(platform);
                    flick(carousel, release[0], (int) release[1], 1, 0);
                    assertEquals(release[2], carousel.getSelectedIndex(), platform + " at " + release[0] + " px/s");
                }
            }
        });
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void snapsTheSameWhenThreeDragsArriveInOneFrame() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (double[] release : releases(platform)) {
                    for (long gapNanos : new long[]{0, 20_000}) {
                        var carousel = snapping(platform);
                        flick(carousel, release[0], (int) release[1], 3, gapNanos);
                        assertEquals(release[2], carousel.getSelectedIndex(),
                                platform + " at " + release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
                    }
                }
            }
        });
    }

    @FxTest
    public void snapsAtTheSpeedOfTheSystemsSamples() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                double[] slow = releases(platform)[0];
                double[] fast = releases(platform)[1];
                // a quick release whose drags are all handled with the last one tells the handlers no speed
                var bunched = snapping(platform);
                flick(bunched, fast[0], (int) fast[1], (int) fast[1], 0);
                assertEquals(0, bunched.getSelectedIndex(), platform + " by the handlers' times");

                var touch = new TouchSamples[1];
                try {
                    SystemServices.setSystemTouchSamples(() -> touch[0]);
                    var carousel = snapping(platform);
                    touch[0] = sampled(fast[0], (int) fast[1], 0);
                    flick(carousel, fast[0], (int) fast[1], (int) fast[1], 0);
                    assertEquals(1, carousel.getSelectedIndex(), platform + " by the system's samples");

                    // drags handled 20 us apart look like a flick, the system saw a slow finger
                    var queued = snapping(platform);
                    touch[0] = sampled(slow[0], (int) slow[1], 0);
                    flick(queued, slow[0], (int) slow[1], 3, 20_000);
                    assertEquals(0, queued.getSelectedIndex(), platform + " a slow finger by the system's samples");

                    // the handlers see the quick release, the system a finger that rested for 50 ms before it lifted
                    var rested = snapping(platform);
                    touch[0] = sampled(fast[0], (int) fast[1], 50_000_000);
                    flick(rested, fast[0], (int) fast[1], 1, 0);
                    assertEquals(0, rested.getSelectedIndex(), platform + " after a rest");

                    // another finger went down since, so its samples are not from this release and the times of the
                    // handlers count
                    var pressedAgain = snapping(platform);
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    flick(pressedAgain, fast[0], (int) fast[1], 1, 0);
                    assertEquals(1, pressedAgain.getSelectedIndex(), platform + " with another finger down");
                } finally {
                    SystemServices.setSystemTouchSamples(null);
                }
            }
        });
    }

    // The same distance as a page of the platform, see ScrollingTest. From 1000 px/s the decay of UIScrollView goes
    // 494.5 px in 2.30 s, and the spline of OverScroller 194.3 px in 0.555 s. The test steps the glide by hand.
    @FxTest
    public void uncontainedGlidesAsFarAsAPage() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                Fling page = platform.isIos() ? Motion.SCROLL_DECAY : Motion.SCROLL_SPLINE;
                var carousel = carousel(Carousel.Layout.UNCONTAINED);
                layOut(platform, carousel, true);
                carousel.applyCss();
                var glide = ((CarouselSkin) carousel.getSkin()).glide;
                flick(carousel, 1000, 18, 1, 0);
                assertEquals(Animation.Status.RUNNING, glide.getStatus(), platform.name());
                assertEquals(page.computeDuration(page.computeDistance(1000)), glide.getCycleDuration().toSeconds(), 0.001, platform.name());
                double released = scrolled(carousel);
                assertTrue(released > 100, platform + " scrolled under the finger: " + released);
                glide.interpolate(1);
                // the items lie on whole pixels
                assertEquals(released + page.computeDistance(1000), scrolled(carousel), 1, platform.name());
                glide.stop();

                // A release at 3000 px/s, 215 px before the end. It would go on for 1494 px on iOS and 1309 px on
                // Android, but the end stops it.
                var atTheEnd = carousel(Carousel.Layout.UNCONTAINED);
                layOut(platform, atTheEnd, true);
                atTheEnd.applyCss();
                var stopped = ((CarouselSkin) atTheEnd.getSkin()).glide;
                flick(atTheEnd, 3000, 40, 1, 0);
                assertEquals(936, scrolled(atTheEnd), 1, platform + " under the finger");
                assertEquals(Animation.Status.RUNNING, stopped.getStatus(), platform.name());
                stopped.interpolate(0.5);
                assertEquals(8 * 194 - 8 - 393, scrolled(atTheEnd), 1, platform + " at the end");
                assertEquals(Animation.Status.STOPPED, stopped.getStatus(), platform + " is over at the end");
                assertEquals(6, atTheEnd.getSelectedIndex(), platform.name());
            }
        });
    }

    // An uncontained UICollectionView is a UIScrollView, which flings from 100 pt/s (from Flutter,
    // Motion.SCROLL_DECAY_MIN). A RecyclerView flings from 50 dp/s (ViewConfiguration).
    @FxTest
    public void uncontainedGlidesFromThePagesSpeed() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                double[] speeds = platform.isIos() ? new double[]{80, 350} : new double[]{45, 60};
                for (double speed : speeds) {
                    var carousel = carousel(Carousel.Layout.UNCONTAINED);
                    layOut(platform, carousel, true);
                    carousel.applyCss();
                    var glide = ((CarouselSkin) carousel.getSkin()).glide;
                    flick(carousel, speed, 60, 1, 0);
                    assertTrue(scrolled(carousel) > 0, platform + " scrolled under the finger");
                    assertEquals(speed == speeds[1], glide.getStatus() == Animation.Status.RUNNING,
                            platform + " glides at " + speed + " px/s");
                    glide.stop();
                }
            }
        });
    }

    /**
     * Releases about 0.3 of an item from the first one on iOS, where a speed of 400 px/s takes the projection past the
     * middle, and about a tenth of an item from it on Android
     *
     * @return [px/s, drags of 8 ms, the item it comes to rest on] below and above the speed for the next item
     */
    private static double[][] releases(MobileOs platform) {
        return platform.isIos()
                ? new double[][]{{300, 28, 0}, {520, 16, 1}}
                : new double[][]{{45, 60, 0}, {120, 30, 1}};
    }

    // multi-browse under reduced motion, so a release shows at once where it comes to rest
    private static Carousel snapping(MobileOs platform) {
        var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
        layOut(platform, carousel);
        // the second pass sets the motion of the skin
        carousel.applyCss();
        return carousel;
    }

    /**
     * Presses the carousel and drags it at a steady speed, which the screen reports every 8 ms, then lifts
     * with the last drag
     *
     * @param pixelsPerSecond speed of the finger to the left, which moves the items toward the end
     * @param batch           number of drags that the skin handles together, at the time of the last one
     * @param gapNanos        between the drags of a batch
     */
    private static void flick(Carousel carousel, double pixelsPerSecond, int drags, int batch, long gapNanos) {
        long[] nanos = {0};
        ((CarouselSkin) carousel.getSkin()).nanoTime = () -> nanos[0];
        fire(carousel, MouseEvent.MOUSE_PRESSED, finger(pixelsPerSecond, 0), 50);
        for (int i = 1; i <= drags; i++) {
            int last = Math.min(drags, (i + batch - 1) / batch * batch);
            nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
            fire(carousel, MouseEvent.MOUSE_DRAGGED, finger(pixelsPerSecond, i), 50);
        }
        nanos[0] += gapNanos;
        fire(carousel, MouseEvent.MOUSE_RELEASED, finger(pixelsPerSecond, drags), 50);
    }

    // [scene px] where the finger of a flick is after a number of drags
    private static double finger(double pixelsPerSecond, int drags) {
        return FINGER - pixelsPerSecond * drags * TOUCH_NANOS * 1E-9;
    }

    /**
     * The samples that the system reports for the finger of {@link #flick}, on a separate clock
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(double pixelsPerSecond, int drags, long restNanos) {
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = finger(pixelsPerSecond, i);
            y[i] = 50;
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // [px] how far uncontained items of 186 px with gaps of 8 px are scrolled, from the first visible item
    private static double scrolled(Carousel carousel) {
        var items = items(carousel);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).isVisible()) {
                return i * 194 - left(carousel, i);
            }
        }
        throw new AssertionError("no item shows");
    }

    private static Carousel carousel(Carousel.Layout layout) {
        var carousel = new Carousel();
        carousel.setLayout(layout);
        for (int i = 0; i < 8; i++) {
            var card = new Region();
            card.setPrefHeight(160);
            carousel.getItems().add(card);
        }
        return carousel;
    }

    // reduced motion, so the carousel jumps to rest
    private static void layOut(MobileOs platform, Node node) {
        layOut(platform, node, false);
    }

    private static void layOut(MobileOs platform, Node node, boolean animated) {
        var root = new StackPane(node);
        var scene = scene(platform, root);
        scene.getPreferences().setReducedMotion(!animated);
        root.applyCss();
        root.layout();
    }

    private static Scene scene(MobileOs platform, StackPane root) {
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        return scene;
    }

    private static List<Region> items(Carousel carousel) {
        return carousel.lookupAll(".item").stream().map(Region.class::cast).toList();
    }

    private static long uncached(List<Region> items) {
        return items.stream().filter(item -> !item.isCache()).count();
    }

    // whether the items are cached, once for each state among them
    private static List<Boolean> cached(Carousel carousel) {
        return items(carousel).stream().map(Node::isCache).distinct().toList();
    }

    // of the visible part of each visible item, in order
    private static List<Double> widths(Carousel carousel) {
        var widths = new ArrayList<Double>();
        for (Region item : items(carousel)) {
            if (item.isVisible()) {
                widths.add(Math.round(((Rectangle) item.getClip()).getWidth() * 10) / 10.0);
            }
        }
        return widths;
    }

    private static double left(Carousel carousel, int index) {
        var item = items(carousel).get(index);
        return item.getLayoutX() + ((Rectangle) item.getClip()).getX();
    }

    private static List<Double> lefts(Carousel carousel) {
        var lefts = new ArrayList<Double>();
        for (Region item : items(carousel)) {
            if (item.isVisible()) {
                lefts.add(Math.round((item.getLayoutX() + ((Rectangle) item.getClip()).getX()) * 10) / 10.0);
            }
        }
        return lefts;
    }

    private static void key(Carousel carousel, KeyCode code) {
        carousel.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    // whether the carousel took it
    private static boolean scroll(Carousel carousel, double deltaX, double deltaY, boolean direct) {
        var event = new ScrollEvent(ScrollEvent.SCROLL, 200, 50, 200, 50, false, false, false, false, direct, false,
                deltaX, deltaY, deltaX, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
        var consumed = new boolean[]{true};
        EventHandler<ScrollEvent> passed = up -> consumed[0] = false;
        carousel.getParent().addEventHandler(ScrollEvent.SCROLL, passed);
        Event.fireEvent(carousel, event);
        carousel.getParent().removeEventHandler(ScrollEvent.SCROLL, passed);
        return consumed[0];
    }

    // a finger 150 px to the left in steps of 10 px, still down
    private static void drag(Node target, Point2D from) {
        fire(target, MouseEvent.MOUSE_PRESSED, from.getX(), from.getY());
        for (double x = from.getX() - 10; x >= from.getX() - 150; x -= 10) {
            fire(target, MouseEvent.MOUSE_DRAGGED, x, from.getY());
        }
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    // one pulse of a @FxTest
    private static final Duration FRAME = Duration.millis(16);
    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // [scene px] where a flick starts
    private static final double FINGER = 350;
    // [ns] when the finger went down, on the touch clock of the system, which is not the clock of the skin
    private static final long UPTIME_NANOS = 123_456_789_000_000L;

}

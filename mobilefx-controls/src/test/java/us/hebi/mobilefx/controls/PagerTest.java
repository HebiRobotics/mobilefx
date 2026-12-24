package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A pager with three pages of 393 px. A release held still comes to rest on the nearer page, and a flick of a fifth of
 * a page goes on to the next one. A page set by code slides in, cross-fades in place with CROSS_FADE, and jumps with
 * animations OFF. Pages out of sight keep the full size. The tests set the clock of the skin.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class PagerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void dragPastHalfSnapsToTheNext() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, 0.4 * WIDTH, 30, REST_NANOS);
            assertEquals(0, pager.getSelectedIndex(), platform + " back from less than half");
            FxTestToolkit.waitForIdle();
            assertEquals(0, left(pager, 0), platform.name());

            drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(1, pager.getSelectedIndex(), platform + " on from more than half, at the release");
            assertTrue(left(pager, 1) > 0, platform + " still on its way");
            FxTestToolkit.waitForIdle();
            assertEquals(0, left(pager, 1), platform.name());
            assertFalse(pager.getPages().get(0).isVisible(), platform + " out of sight");
        }
    }

    @FxTest
    public void flingGoesOnAPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            show(platform, pager, MobileTheme.Animations.FULL);
            // about 2500 px/s, past the projection of a paged UIScrollView and Compose's 400 dp/s
            drag(pager, 0.2 * WIDTH, 4, 0);
            assertEquals(1, pager.getSelectedIndex(), platform.name());
            FxTestToolkit.waitForIdle();
            assertEquals(0, left(pager, 1), platform.name());

            drag(pager, 0.9 * WIDTH, 6, 0);
            assertEquals(2, pager.getSelectedIndex(), platform.name());
            FxTestToolkit.waitForIdle();
            assertEquals(0, left(pager, 2), platform.name());
        }
    }

    // like in Compose, a slow release goes by the travel of the finger since the press, including the slop, and not by
    // the position
    @FxTest
    public void slowAndroidReleaseGoesByTheTravel() throws Exception {
        var pager = pager();
        show(MobileOs.ANDROID, pager, MobileTheme.Animations.FULL);
        drag(pager, 0.51 * WIDTH, 30, REST_NANOS);
        assertEquals(1, pager.getSelectedIndex(), "on past half a page of travel, short of half a page of position");
        FxTestToolkit.waitForIdle();

        pager.setSelectedIndex(0);
        FxTestToolkit.waitForIdle();
        drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
        drag(pager, 0.15 * WIDTH, 10, REST_NANOS);
        assertEquals(0, pager.getSelectedIndex(), "caught on its way, back to the page behind from 56 dp");
        FxTestToolkit.waitForIdle();

        drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
        drag(pager, 0.1 * WIDTH, 10, REST_NANOS);
        assertEquals(1, pager.getSelectedIndex(), "caught on its way, the nearer page below 56 dp");
    }

    @FxTest
    public void setPageSlidesToThePage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            show(platform, pager, MobileTheme.Animations.FULL);
            pager.setSelectedIndex(2);
            assertEquals(2, pager.getSelectedIndex(), platform.name());
            FxTestToolkit.advance(Duration.millis(50));
            double on = left(pager, 2);
            assertTrue(on > 0 && on < 2 * WIDTH, platform + " on its way " + on);
            FxTestToolkit.waitForIdle();
            assertEquals(0, left(pager, 2), platform.name());
            for (Node page : pager.getPages()) {
                assertEquals(WIDTH, ((Region) page).getWidth(), platform + " every page at the full size");
            }
            assertFalse(pager.getPages().get(0).isVisible(), platform.name());

            pager.setSelectedIndex(7);
            assertEquals(2, pager.getSelectedIndex(), platform + " as far as there are pages");
        }
    }

    // A listener never sees a page out of range, also without a skin and as pages go
    @FxTest
    public void currentPageClamps() {
        var seen = new ArrayList<Integer>();
        var pager = new Pager();
        pager.selectedIndexProperty().addListener((obs, old, page) -> seen.add(page.intValue()));
        pager.setSelectedIndex(2);
        pager.getPages().addAll(new Region(), new Region());
        assertEquals(1, pager.getSelectedIndex(), "set before the pages");
        pager.setSelectedIndex(pager.getSelectedIndex() + 1);
        pager.setSelectedIndex(-1);
        assertEquals(0, pager.getSelectedIndex());
        pager.setSelectedIndex(1);
        pager.getPages().remove(1);
        assertEquals(List.of(2, 1, 0, 1, 0), seen);
    }

    @FxTest
    public void animationsOffJumps() throws Exception {
        var pager = pager();
        show(MobileOs.IOS, pager, MobileTheme.Animations.OFF);
        pager.setSelectedIndex(1);
        assertEquals(0, left(pager, 1), "at once");
        assertFalse(pager.getPages().get(0).isVisible());

        drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
        assertEquals(2, pager.getSelectedIndex());
        assertEquals(0, left(pager, 2), "at rest at the release");
    }

    @FxTest
    public void crossFadeInPlaceOfTheSlide() throws Exception {
        var pager = pager();
        show(MobileOs.IOS, pager, MobileTheme.Animations.CROSS_FADE);
        var first = pager.getPages().get(0);
        var last = pager.getPages().get(2);
        pager.setSelectedIndex(2);
        assertEquals(0, left(pager, 2), "in place");
        assertTrue(first.isVisible(), "the old page fades out");
        FxTestToolkit.advance(Duration.millis(200));
        assertTrue(last.getOpacity() > 0 && last.getOpacity() < 1, "fades in " + last.getOpacity());
        assertTrue(first.getOpacity() > 0 && first.getOpacity() < 1, "fades out " + first.getOpacity());
        FxTestToolkit.waitForIdle();
        assertEquals(1, last.getOpacity());
        assertEquals(1, first.getOpacity());
        assertFalse(first.isVisible());
    }

    @FxTest
    public void notPannableLeavesDragsAlone() throws Exception {
        var pager = pager();
        pager.setPannable(false);
        show(MobileOs.ANDROID, pager, MobileTheme.Animations.FULL);
        drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
        FxTestToolkit.waitForIdle();
        assertEquals(0, pager.getSelectedIndex());
        assertEquals(0, left(pager, 0));
    }

    @FxTest
    public void panOnAPageKeepsTheDrag() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var plot = new Region();
            var pans = new ArrayList<Gestures.Pan>();
            Gestures.installUnstyled(plot).onPan(pans::add);
            var page = new StackPane(plot);
            pager.getPages().set(0, page);
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, plot, 0.6 * WIDTH, 30, REST_NANOS);
            FxTestToolkit.waitForIdle();
            assertEquals(0, pager.getSelectedIndex(), platform + " as Compose's HorizontalPager");
            assertEquals(0, left(pager, 0), platform.name());
            assertTrue(pans.getLast().isEnd(), platform + " " + pans);

            drag(pager, page, 0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(1, pager.getSelectedIndex(), platform + " beside the pan");
        }
    }

    // a press on a pan area stops a pager still on its way, as a press anywhere on a scroller does (see ScrollingTest)
    @FxTest
    public void pressOnAPanCatchesASettlingPager() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var plot = new Region();
            Gestures.installUnstyled(plot).onPan(pan -> {});
            pager.getPages().set(1, new StackPane(plot));
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, 0.6 * WIDTH, 30, REST_NANOS);
            double caught = left(pager, 1);
            assertTrue(caught > 0, platform + " still on its way");
            fire(plot, MouseEvent.MOUSE_PRESSED, FINGER);
            FxTestToolkit.advance(Duration.millis(50));
            assertEquals(caught, left(pager, 1), platform + " held where the press caught it");
            fire(plot, MouseEvent.MOUSE_RELEASED, FINGER);
        }
    }

    // as with Compose's nested scroll, the LazyRow on a page scrolls as far as it goes before the HorizontalPager moves
    @FxTest
    public void listOnAPageHandsTheDragOnAtItsEnd() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var wide = new Region();
            wide.setMinSize(4 * WIDTH, 100);
            var list = new ScrollPane(wide);
            FingerScroller.installHorizontal(list);
            pager.getPages().set(0, new StackPane(list));
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, wide, 0.6 * WIDTH, 30, REST_NANOS);
            FxTestToolkit.waitForIdle();
            assertTrue(list.getHvalue() > 0, platform + " the list scrolled");
            assertEquals(0, pager.getSelectedIndex(), platform + " the pager stayed");
            assertEquals(0, left(pager, 0), platform.name());

            list.setHvalue(1);
            list.layout();
            drag(pager, wide, 0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(1, pager.getSelectedIndex(), platform + " on from the list's end");
            assertEquals(1, list.getHvalue(), platform.name());
        }
    }

    // the same way back. At its start, the list on page 1 passes a drag toward the start to the pager. Away from its
    // start, the list scrolls
    @FxTest
    public void listOnAPageHandsTheDragBackAtItsStart() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var wide = new Region();
            wide.setMinSize(4 * WIDTH, 100);
            var list = new ScrollPane(wide);
            FingerScroller.installHorizontal(list);
            pager.getPages().set(1, new StackPane(list));
            pager.setSelectedIndex(1);
            show(platform, pager, MobileTheme.Animations.FULL);
            FxTestToolkit.waitForIdle();
            drag(pager, wide, -0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(0, pager.getSelectedIndex(), platform + " back from the list's start");
            assertEquals(0, list.getHvalue(), platform.name());

            pager.setSelectedIndex(1);
            FxTestToolkit.waitForIdle();
            list.setHvalue(1);
            list.layout();
            drag(pager, wide, -0.6 * WIDTH, 30, REST_NANOS);
            FxTestToolkit.waitForIdle();
            assertTrue(list.getHvalue() < 1, platform + " the list scrolled");
            assertEquals(1, pager.getSelectedIndex(), platform + " the pager stayed");
        }
    }

    // a photo pager on a tab pager. The inner one moves to its last page before Compose's nested scroll moves the outer
    // one
    @FxTest
    public void pagerOnAPageHandsTheDragOnAtItsLast() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var inner = pager();
            pager.getPages().set(0, inner);
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, inner.getPages().get(0), 0.6 * WIDTH, 30, REST_NANOS);
            FxTestToolkit.waitForIdle();
            assertEquals(1, inner.getSelectedIndex(), platform + " the inner pager moved");
            assertEquals(0, pager.getSelectedIndex(), platform + " the outer pager stayed");
            assertEquals(0, left(pager, 0), platform.name());

            inner.setSelectedIndex(2);
            FxTestToolkit.waitForIdle();
            drag(pager, inner.getPages().get(2), 0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(1, pager.getSelectedIndex(), platform + " on from the inner pager's last page");
            assertEquals(2, inner.getSelectedIndex(), platform.name());
        }
    }

    @FxTest
    public void carouselOnAPageHandsTheDragOnAtItsEnd() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var pager = pager();
            var carousel = new Carousel();
            for (int i = 0; i < 4; i++) {
                var card = new Region();
                card.setPrefHeight(160);
                carousel.getItems().add(card);
            }
            pager.getPages().set(0, carousel);
            show(platform, pager, MobileTheme.Animations.FULL);
            drag(pager, carousel.getItems().get(0), 0.6 * WIDTH, 30, REST_NANOS);
            FxTestToolkit.waitForIdle();
            assertTrue(carousel.getSelectedIndex() > 0, platform + " the carousel moved");
            assertEquals(0, pager.getSelectedIndex(), platform + " the pager stayed");
            assertEquals(0, left(pager, 0), platform.name());

            int last = carousel.getItems().size() - 1;
            carousel.setSelectedIndex(last);
            FxTestToolkit.waitForIdle();
            drag(pager, carousel.getItems().get(last), 0.6 * WIDTH, 30, REST_NANOS);
            assertEquals(1, pager.getSelectedIndex(), platform + " on from the carousel's end");
        }
    }

    // a press that stops the inner pager while it moves back from past its last page keeps the drag, even at the edge
    @FxTest
    public void pagerCaughtPastItsLastKeepsTheDrag() throws Exception {
        var pager = pager();
        var inner = pager();
        pager.getPages().set(0, inner);
        show(MobileOs.IOS, pager, MobileTheme.Animations.FULL);
        inner.setSelectedIndex(1);
        FxTestToolkit.waitForIdle();
        drag(pager, inner.getPages().get(1), 1.3 * WIDTH, 30, REST_NANOS);
        FxTestToolkit.advance(Duration.millis(50));
        assertTrue(left(inner, 2) < 0, "still on its way back");

        drag(pager, inner.getPages().get(2), 0.3 * WIDTH, 30, REST_NANOS);
        assertEquals(0, pager.getSelectedIndex(), "the outer pager stayed");
        FxTestToolkit.waitForIdle();
        assertEquals(2, inner.getSelectedIndex());
        assertEquals(0, left(inner, 2), "back on its last page");
        assertEquals(0, left(pager, 0));
    }

    @FxTest
    public void carouselCaughtPastItsEndKeepsTheDrag() throws Exception {
        var pager = pager();
        var carousel = new Carousel();
        for (int i = 0; i < 4; i++) {
            var card = new Region();
            card.setPrefHeight(160);
            carousel.getItems().add(card);
        }
        pager.getPages().set(0, carousel);
        show(MobileOs.IOS, pager, MobileTheme.Animations.FULL);
        var last = carousel.getItems().get(carousel.getItems().size() - 1);
        carousel.setSelectedIndex(carousel.getItems().size() - 1);
        FxTestToolkit.waitForIdle();
        double end = left(last);
        carousel.setSelectedIndex(0);
        FxTestToolkit.waitForIdle();
        drag(pager, carousel.getItems().get(0), 3 * WIDTH, 30, REST_NANOS);
        FxTestToolkit.advance(Duration.millis(50));
        assertTrue(left(last) < end, "still on its way back");

        drag(pager, last, 0.3 * WIDTH, 30, REST_NANOS);
        assertEquals(0, pager.getSelectedIndex(), "the pager stayed");
        FxTestToolkit.waitForIdle();
        assertEquals(end, left(last), 1e-6, "back at its end");
        assertEquals(0, left(pager, 0));
    }

    @FxTest
    public void pageIndicatorAndScreenReader() throws Exception {
        var pager = pager();
        var indicator = new PageIndicator(pager);
        assertEquals(3, indicator.getPageCount());
        indicator.setSelectedIndex(1);
        assertEquals(1, pager.getSelectedIndex(), "the dots move the pager");
        pager.setSelectedIndex(2);
        assertEquals(2, indicator.getSelectedIndex(), "and follow it");

        assertEquals(Messages.format("page.position", 3, 3), pager.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
        pager.executeAccessibleAction(AccessibleAction.INCREMENT);
        assertEquals(2, pager.getSelectedIndex(), "not past the last");
        pager.executeAccessibleAction(AccessibleAction.DECREMENT);
        assertEquals(1, pager.getSelectedIndex());
    }

    private static Pager pager() {
        var pager = new Pager();
        for (int i = 0; i < 3; i++) {
            var page = new Region();
            page.setPrefHeight(200);
            pager.getPages().add(page);
        }
        return pager;
    }

    private static Scene show(MobileOs platform, Pager pager, MobileTheme.Animations level) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new StackPane(pager), WIDTH, 400);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, WIDTH, 400);
        // after the show, because an installed MobileTheme sets the motion of the scene there
        MotionScenes.setAnimations(scene, level);
        FxTestToolkit.waitForEvents();
        return scene;
    }

    /**
     * Presses the pager and drags the finger to the left by the distance, a drag every 8 ms, then lifts
     *
     * @param restNanos between the last drag and the lift, past 100 ms the finger is still
     */
    private static void drag(Pager pager, double distance, int drags, long restNanos) {
        drag(pager, pager, distance, drags, restNanos);
    }

    private static void drag(Pager pager, Node target, double distance, int drags, long restNanos) {
        long[] nanos = {0};
        ((PagerSkin) pager.getSkin()).nanoTime = () -> nanos[0];
        fire(target, MouseEvent.MOUSE_PRESSED, FINGER);
        for (int i = 1; i <= drags; i++) {
            nanos[0] = i * TOUCH_NANOS;
            fire(target, MouseEvent.MOUSE_DRAGGED, FINGER - distance * i / drags);
        }
        nanos[0] += restNanos;
        fire(target, MouseEvent.MOUSE_RELEASED, FINGER - distance);
    }

    // [px] from the left edge of the pager to the page
    private static double left(Pager pager, int index) {
        return pager.getPages().get(index).getLayoutX();
    }

    // [px] from the left edge of the carousel to the item that holds the card
    private static double left(Node card) {
        var item = card.getParent();
        return item.getLayoutX() + ((Rectangle) item.getClip()).getX();
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneX) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, 100, sceneX, 100, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double WIDTH = 393;
    // [scene px] where a drag starts
    private static final double FINGER = 380;
    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    private static final long REST_NANOS = 150_000_000;

}

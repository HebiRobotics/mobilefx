package us.hebi.graalvm.mobile.controls;

import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Item widths on the keylines of a 393 px wide carousel with the theme's 186 px items, 56 px small
 * ones and 8 px between them (multi-browse: 186, 135, 56), the snap after a release, vertical drags
 * left to the page, a button in an item that a drag cancels, keys and a sideways wheel that step an item,
 * and jumps under reduced motion
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CarouselTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void multiBrowseKeylines() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, carousel);
                assertEquals(List.of(186.0, 135.0, 56.0), widths(carousel), platform.name());
                assertEquals(List.of(0.0, 194.0, 337.0), lefts(carousel), platform.name());

                // the small and medium slots move to the start one at a time toward the end
                carousel.setIndex(4);
                assertEquals(List.of(56.0, 186.0, 135.0), widths(carousel), platform.name());
                carousel.setIndex(7);
                assertEquals(5, carousel.getIndex(), "as far as the end lets it");
                assertEquals(List.of(56.0, 135.0, 186.0), widths(carousel), platform.name());
                assertEquals(List.of(0.0, 64.0, 207.0), lefts(carousel), platform.name());
            });
        }
    }

    @Test
    public void widthsBetweenKeylines() throws Exception {
        FxPlatform.runAndWait(() -> {
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            layOut(MobileOs.ANDROID, carousel);
            // half an item, held: each item halfway to the next keyline, the first one toward the small one past the start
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

    @Test
    public void heroAndUncontained() throws Exception {
        FxPlatform.runAndWait(() -> {
            var hero = carousel(Carousel.Layout.HERO);
            layOut(MobileOs.ANDROID, hero);
            assertEquals(List.of(329.0, 56.0), widths(hero));

            var uncontained = carousel(Carousel.Layout.UNCONTAINED);
            layOut(MobileOs.ANDROID, uncontained);
            assertEquals(List.of(186.0, 186.0, 186.0), widths(uncontained));
            assertEquals(List.of(0.0, 194.0, 388.0), lefts(uncontained));
        });
    }

    @Test
    public void snapsAfterRelease() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var carousel = FxPlatform.runAndWait(() -> {
                var created = carousel(Carousel.Layout.MULTI_BROWSE);
                layOut(platform, created);
                // a third of an item from where the drag started, held still: back to the first
                fire(created, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(created, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(created, MouseEvent.MOUSE_DRAGGED, 225, 50);
                return created;
            });
            Thread.sleep(150);
            FxPlatform.runAndWait(() -> {
                fire(carousel, MouseEvent.MOUSE_RELEASED, 225, 50);
                assertEquals(0, carousel.getIndex(), platform.name());
                assertEquals(0, left(carousel, 0), platform.name());
                // two thirds, held still: on to the next one
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 160, 50);
            });
            Thread.sleep(150);
            FxPlatform.runAndWait(() -> {
                fire(carousel, MouseEvent.MOUSE_RELEASED, 160, 50);
                assertEquals(1, carousel.getIndex(), platform.name());
                assertEquals(0, left(carousel, 1), platform.name());
                // a quick flick past the middle goes on to the next one, and only that one, also without a speed
                fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
                fire(carousel, MouseEvent.MOUSE_DRAGGED, 170, 50);
                fire(carousel, MouseEvent.MOUSE_RELEASED, 170, 50);
                assertEquals(2, carousel.getIndex(), platform.name());
                assertEquals(List.of(186.0, 135.0, 56.0), widths(carousel), platform.name());
            });
        }
    }

    @Test
    public void buttonInAnItemLetsGo() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    // as in a UIScrollView, see ScrollingTest
    @Test
    public void restedPressStaysWithAButtonOnIos() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (long restMillis : new long[]{50, 120}) {
                    String name = platform + " after " + restMillis + " ms";
                    boolean kept = platform == MobileOs.IOS && restMillis == 120;
                    var taps = new AtomicInteger();
                    var button = new Button("Open");
                    button.setOnAction(event -> taps.incrementAndGet());
                    var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
                    carousel.getItems().set(0, new StackPane(button));
                    layOut(platform, carousel);
                    // the skin's motion comes with the second pass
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

    @Test
    public void springsOntoTheItem() throws Exception {
        var carousel = FxPlatform.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxPlatform.showScene(() -> scene(MobileOs.IOS, new StackPane(carousel)), 393, 400);
        FxPlatform.runAndWait(() -> {
            fire(carousel, MouseEvent.MOUSE_PRESSED, 300, 50);
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 290, 50);
            fire(carousel, MouseEvent.MOUSE_DRAGGED, 270, 50);
            fire(carousel, MouseEvent.MOUSE_RELEASED, 270, 50);
            assertEquals(0, carousel.getIndex(), "still moving");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> carousel.getIndex() == 1));
        FxPlatform.runAndWait(() -> assertEquals(0, left(carousel, 1), 0.5));
    }

    @Test
    public void reducedMotionJumps() throws Exception {
        var carousel = FxPlatform.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxPlatform.showScene(() -> scene(MobileOs.ANDROID, new StackPane(carousel)), 393, 400);
        FxPlatform.runAndWait(() -> {
            carousel.setIndex(2);
            assertEquals(337, left(carousel, 2), 0.5, "on its way");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> left(carousel, 2) == 0));
        FxPlatform.runAndWait(() -> {
            carousel.getScene().getPreferences().setReducedMotion(true);
            carousel.setIndex(4);
            assertEquals(List.of(56.0, 186.0, 135.0), widths(carousel));
        });
    }

    @Test
    public void keysAndASidewaysWheelStepAnItem() throws Exception {
        FxPlatform.runAndWait(() -> {
            var carousel = carousel(Carousel.Layout.MULTI_BROWSE);
            layOut(MobileOs.ANDROID, carousel);
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.LEFT);
            assertEquals(1, carousel.getIndex());
            assertEquals(0, left(carousel, 1));
            key(carousel, KeyCode.LEFT);
            key(carousel, KeyCode.LEFT);
            assertEquals(0, carousel.getIndex(), "stops at the start");

            assertTrue(scroll(carousel, -40, 0, false), "sideways");
            assertEquals(1, carousel.getIndex());
            assertFalse(scroll(carousel, 0, -40, false), "a vertical wheel is the page's");
            assertFalse(scroll(carousel, -40, 0, true), "a touch screen's scroll is a drag's");
            assertEquals(1, carousel.getIndex());
            assertTrue(scroll(carousel, 40, 0, false));
            assertEquals(0, carousel.getIndex());
        });
    }

    @Test
    public void keysStepFromWhereItIsHeading() throws Exception {
        var carousel = FxPlatform.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        FxPlatform.showScene(() -> scene(MobileOs.IOS, new StackPane(carousel)), 393, 400);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            key(carousel, KeyCode.RIGHT);
            key(carousel, KeyCode.RIGHT);
            assertEquals(0, carousel.getIndex(), "still moving");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> carousel.getIndex() == 2));
        FxPlatform.runAndWait(() -> assertEquals(0, left(carousel, 2), 0.5));
    }

    @Test
    public void verticalDragsGoToThePage() throws Exception {
        var carousel = FxPlatform.runAndWait(() -> carousel(Carousel.Layout.MULTI_BROWSE));
        var scroll = FxPlatform.runAndWait(() -> {
            var filler = new Region();
            filler.setPrefHeight(2000);
            var created = new ScrollPane(new VBox(carousel, filler));
            created.setFitToWidth(true);
            layOut(MobileOs.IOS, created);
            Scrolling.install(created);
            return created;
        });
        var item = FxPlatform.runAndWait(() -> items(carousel).get(1));
        var before = FxPlatform.runAndWait(() -> widths(carousel));
        FxPlatform.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_PRESSED, 250, 100);
            for (double y = 95; y >= 20; y -= 5) {
                fire(item, MouseEvent.MOUSE_DRAGGED, 252, y);
            }
        });
        // held still, so neither flings
        Thread.sleep(150);
        FxPlatform.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_RELEASED, 252, 20);
            assertTrue(Scrolling.getOffset(scroll) > 50, "the page scrolled");
            assertEquals(0, carousel.getIndex());
            assertEquals(before, widths(carousel), "the carousel stayed");

            // sideways it is the carousel's, and the page forgets the press
            scroll.setVvalue(0);
            fire(item, MouseEvent.MOUSE_PRESSED, 250, 100);
            for (double x = 240; x >= 40; x -= 10) {
                fire(item, MouseEvent.MOUSE_DRAGGED, x, 103);
            }
        });
        Thread.sleep(150);
        FxPlatform.runAndWait(() -> {
            fire(item, MouseEvent.MOUSE_RELEASED, 40, 103);
            assertEquals(0, scroll.getVvalue());
            assertEquals(1, carousel.getIndex());
        });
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
        var root = new StackPane(node);
        var scene = scene(platform, root);
        scene.getPreferences().setReducedMotion(true);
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

    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

}

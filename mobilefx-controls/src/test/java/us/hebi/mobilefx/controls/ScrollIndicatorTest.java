package us.hebi.mobilefx.controls;

import javafx.event.Event;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator of a themed ScrollPane and ListView shows with its thumb while a finger drags the content, in a
 * showing scene that nothing lays out but its pulses. With JavaFX's touch input (-Ptouch) the stock skins hide
 * and place their bars by rules of their own, which is where the phones lost the indicator or its thumb.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class ScrollIndicatorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    // the bar's hide after the last taps and the stock skins' 1 s timelines, which pulse until they end
    @AfterAll
    public static void comeToRest() {
        FxTester.waitOut(Duration.seconds(1));
    }

    @FxTest
    public void scrollPaneShowsItDuringADrag() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            assertShowsDuringADrag(platform, scroll);
        }
    }

    @FxTest
    public void listViewShowsItDuringADrag() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var list = new ListView<String>();
            for (int i = 1; i <= 200; i++) {
                list.getItems().add("Row " + i);
            }
            assertShowsDuringADrag(platform, list);
        }
    }

    // a pane that scrolls sideways, e.g. a row of chips: its bar lies along the bottom edge, the finger goes left
    @FxTest
    public void horizontalScrollPaneShowsItDuringADrag() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            String what = platform + " sideways";
            var row = new HBox();
            for (int i = 0; i < 40; i++) {
                var item = new Region();
                item.setPrefSize(50, 100);
                row.getChildren().add(item);
            }
            var scroll = new ScrollPane(row);
            scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            var scene = FxTester.showScene(() -> {
                var created = new Scene(scroll);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, WIDTH, HEIGHT);
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
            FxTester.waitForEvents();
            var finger = FxTester.runAndWait(() -> new TouchHoldTest.Finger(scene));
            FxTester.runAndWait(() -> finger.down(new Point2D(X + 100, 50)));
            FxTester.waitForEvents();
            double[] thumbAt = new double[2];
            for (int i = 1; i <= 20; i++) {
                int step = i;
                FxTester.runAndWait(() -> finger.move(new Point2D(X + 100 - 10 * step, 50)));
                FxTester.waitForEvents();
                if (i % 10 == 0) {
                    String at = what + " after " + 10 * i + " px";
                    thumbAt[i / 10 - 1] = FxTester.runAndWait(() -> {
                        var bar = scroll.lookupAll(".scroll-bar").stream().map(ScrollBar.class::cast)
                                .filter(each -> each.getOrientation() == Orientation.HORIZONTAL && each.getParent() != null)
                                .findFirst().orElseThrow();
                        assertTrue(scroll.getHvalue() > 0, at + ", scrolled");
                        assertTrue(bar.isVisible(), at + ", the bar is visible");
                        assertEquals(1, bar.getOpacity(), at + ", and opaque");
                        var inScroller = bar.localToScene(bar.getLayoutBounds());
                        assertEquals(scroll.getHeight() - scroll.snappedBottomInset(), inScroller.getMaxY(), at + ", at the scroller's edge");
                        assertEquals(platform == MobileOs.IOS ? 6 : 8, inScroller.getHeight(), at + ", the theme's breadth");
                        assertEquals(scroll.getWidth() - scroll.snappedLeftInset() - scroll.snappedRightInset(), inScroller.getWidth(),
                                at + ", over the scroller's width");
                        var thumb = (Region) bar.lookup(".thumb");
                        assertTrue(thumb.isVisible(), at + ", the thumb is visible");
                        var inBar = thumb.getBoundsInParent();
                        assertTrue(inBar.getMinX() >= 0 && inBar.getMaxX() <= bar.getWidth(), at + ", the thumb in the bar at " + inBar);
                        return inBar.getMinX();
                    });
                }
            }
            FxTester.runAndWait(finger::lift);
            FxTester.waitForEvents();
            stopFling(finger, new Point2D(X + 100, 50));
            assertTrue(thumbAt[1] > thumbAt[0], what + ", the thumb follows the content: " + Arrays.toString(thumbAt));
        }
    }

    // The 600 ms before the bar fades were a PauseTransition, which pulsed in every frame after each scroll. A wheel
    // scrolls here, a finger's drag also starts the stock skin's 1 s timeline (see comeToRest).
    @Test
    public void barRestsUntilItFades() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = FxTester.showScene(() -> {
                var created = new Scene(scroll);
                created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return created;
            }, WIDTH, HEIGHT);
            FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
            Pulses.waitForRest(scene);
            FxTester.runAndWait(() -> Event.fireEvent(scroll, new ScrollEvent(ScrollEvent.SCROLL, X, Y, X, Y,
                    false, false, false, false, false, false, 0, -40, 0, -40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                    ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null)));
            FxTester.waitForEvents();
            int pulses = Pulses.countPulses(scene, Duration.millis(300));
            assertEquals(1, FxTester.runAndWait(() -> bar(scroll).getOpacity()), platform + " shown");
            assertTrue(pulses <= 1, platform + " " + pulses + " pulses until the bar fades");
            FxTester.waitFor(2, TimeUnit.SECONDS, () -> FxTester.runAndWait(() -> bar(scroll).getOpacity() == 0));
        }
    }

    // A finger through glass, 200 px up in 20 moves with the pulses of each, and still down at the end
    private static void assertShowsDuringADrag(MobileOs platform, Control scroller) throws Exception {
        String what = platform + " " + scroller.getClass().getSimpleName();
        var scene = FxTester.showScene(() -> {
            var created = new Scene(scroller);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, WIDTH, HEIGHT);
        // after the show, a theme that another test class installed sets the scene's preference when it shows.
        // Without motion the bar shows at once instead of fading in over time.
        FxTester.runAndWait(() -> scene.getPreferences().setReducedMotion(true));
        FxTester.waitForEvents();
        var finger = FxTester.runAndWait(() -> new TouchHoldTest.Finger(scene));
        FxTester.runAndWait(() -> finger.down(new Point2D(X, Y)));
        FxTester.waitForEvents();
        double[] thumbAt = new double[4];
        for (int i = 1; i <= 20; i++) {
            int step = i;
            FxTester.runAndWait(() -> finger.move(new Point2D(X, Y - 10 * step)));
            FxTester.waitForEvents();
            if (i % 5 == 0) {
                String at = what + " after " + 10 * i + " px";
                thumbAt[i / 5 - 1] = FxTester.runAndWait(() -> {
                    var bar = bar(scroller);
                    assertTrue(bar.isVisible(), at + ", the bar is visible");
                    assertEquals(1, bar.getOpacity(), at + ", and opaque");
                    var inScroller = bar.localToScene(bar.getLayoutBounds());
                    assertEquals(scroller.getWidth() - scroller.snappedRightInset(), inScroller.getMaxX(), at + ", at the scroller's edge");
                    assertEquals(platform == MobileOs.IOS ? 6 : 8, inScroller.getWidth(), at + ", the theme's breadth");
                    assertEquals(scroller.getHeight() - scroller.snappedTopInset() - scroller.snappedBottomInset(), inScroller.getHeight(),
                            at + ", over the scroller's height");
                    var thumb = (Region) bar.lookup(".thumb");
                    assertTrue(thumb.isVisible(), at + ", the thumb is visible");
                    var inBar = thumb.getBoundsInParent();
                    assertEquals(platform == MobileOs.IOS ? 3 : 8, inBar.getWidth(), at + ", the thumb's breadth");
                    assertTrue(inBar.getHeight() >= 12 && inBar.getHeight() < bar.getHeight() / 2, at + ", the thumb's length " + inBar.getHeight());
                    assertTrue(inBar.getMinY() >= 0 && inBar.getMaxY() <= bar.getHeight(), at + ", the thumb in the bar at " + inBar);
                    return inBar.getMinY();
                });
            }
        }
        FxTester.runAndWait(finger::lift);
        FxTester.waitForEvents();
        stopFling(finger, new Point2D(X, Y));
        for (int i = 1; i < thumbAt.length; i++) {
            assertTrue(thumbAt[i] > thumbAt[i - 1], what + ", the thumb follows the content: " + Arrays.toString(thumbAt));
        }
    }

    // A tap stops the fling of the lift, which went on pulsing into the next test class for 2 s
    private static void stopFling(TouchHoldTest.Finger finger, Point2D at) {
        FxTester.runAndWait(() -> {
            finger.down(at);
            finger.lift();
        });
        FxTester.waitForEvents();
    }

    private static ScrollBar bar(Control scroller) {
        return scroller.lookupAll(".scroll-bar").stream()
                .map(ScrollBar.class::cast)
                .filter(bar -> bar.getOrientation() == Orientation.VERTICAL && bar.getParent() != null)
                .findFirst().orElseThrow();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    private static final double WIDTH = 393;
    private static final double HEIGHT = 500;
    private static final double X = 150;
    private static final double Y = 300;

}

package us.hebi.graalvm.mobile.controls;

import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A swiped row settles by the theme and not by the system: Material's 200 ms curve in the Android theme
 * and the sheet's spring, which takes about twice as long, in the iOS one, also after the theme of a
 * showing scene changed
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SwipeRowTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void settlesByTheTheme() throws Exception {
        var row = FxPlatform.runAndWait(() -> {
            var created = new ListRow();
            created.getTitle().setText("Row");
            return created;
        });
        var swipe = FxPlatform.runAndWait(() -> new SwipeRow(row).action(Icons.CLOSE, "Delete", "delete", () -> {
        }));
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(new VBox(swipe), 393, 600);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            created.getPreferences().setReducedMotion(false);
            return created;
        }, 393, 600);
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform)));
            FxPlatform.waitForEvents();
            double width = FxPlatform.runAndWait(() -> ((Region) swipe.lookup(".swipe-actions")).getWidth());
            assertTrue(width > 40, platform + " actions " + width + " px wide");

            // a flick to the left opens it
            FxPlatform.runAndWait(() -> {
                fire(row, MouseEvent.MOUSE_PRESSED, 300);
                for (double x = 290; x >= 270; x -= 10) {
                    fire(row, MouseEvent.MOUSE_DRAGGED, x);
                }
                fire(row, MouseEvent.MOUSE_RELEASED, 270);
                assertTrue(swipe.isOpen(), platform + " open after the flick");
            });
            FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> row.getTranslateX() == -width));

            double left = closeAndSample(swipe, row);
            if (platform == MobileOs.ANDROID) {
                assertEquals(0, left, 0, "closed by Material's timeline after " + SAMPLE_MILLIS + " ms");
            } else {
                assertTrue(left < -1, "the spring is still " + left + " px out after " + SAMPLE_MILLIS + " ms");
            }
            FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> row.getTranslateX() == 0));
        }
    }

    // UIKit closes the open row from the touch down anywhere else and that touch does nothing more. Android has no
    // such modal touch outside of a scrim, so there the touch also taps, scrolls or swipes what it hit.
    @Test
    public void touchElsewhereCloses() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform == MobileOs.IOS;
            var taps = new AtomicInteger();
            var actions = new AtomicInteger();
            var first = FxPlatform.runAndWait(() -> new ListRow());
            var second = FxPlatform.runAndWait(() -> new ListRow());
            var other = FxPlatform.runAndWait(() -> new ListRow());
            var swipe = FxPlatform.runAndWait(() -> new SwipeRow(first).action(Icons.CLOSE, "Delete", "delete", actions::incrementAndGet));
            var next = FxPlatform.runAndWait(() -> new SwipeRow(second).action(Icons.CLOSE, "Delete", "delete", () -> {
            }));
            var shown = FxPlatform.showScene(() -> {
                other.gestures().onTap(taps::incrementAndGet);
                var scene = new Scene(new VBox(swipe, next, other), 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // after the show, where an installed MobileTheme sets the scene's preferences
            FxPlatform.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                // a tap on another row
                flick(first);
                assertTrue(swipe.isOpen(), platform + " open");
                fire(other, MouseEvent.MOUSE_PRESSED, 200);
                assertFalse(swipe.isOpen(), platform + " closed from the touch down");
                assertEquals(0, first.getTranslateX(), platform.name());
                fire(other, MouseEvent.MOUSE_RELEASED, 200);
                assertEquals(ios ? 0 : 1, taps.get(), platform + " taps of that touch");
                fire(other, MouseEvent.MOUSE_PRESSED, 200);
                fire(other, MouseEvent.MOUSE_RELEASED, 200);
                assertEquals(ios ? 1 : 2, taps.get(), platform + " the next touch is its own");

                // a swipe on another row
                flick(first);
                flick(second);
                assertFalse(swipe.isOpen(), platform + " closed by the swipe");
                assertEquals(!ios, next.isOpen(), platform + " the swipe opened the other row");
                if (ios) {
                    flick(second);
                    assertTrue(next.isOpen(), platform + " the next swipe is its own");
                }

                // its own actions are not elsewhere
                next.close();
                flick(first);
                assertTrue(swipe.isOpen(), platform.name());
                var delete = (Region) swipe.lookup(".swipe-action");
                fire(delete, MouseEvent.MOUSE_PRESSED, delete.localToScene(delete.getWidth() / 2, 0).getX());
                fire(delete, MouseEvent.MOUSE_RELEASED, delete.localToScene(delete.getWidth() / 2, 0).getX());
                assertEquals(1, actions.get(), platform + " action");
                assertFalse(swipe.isOpen(), platform.name());
            });
        }
    }

    // UIKit's full swipe: the row goes on with the finger, past 0.53 of its width the action at the edge takes the
    // place of the others and runs at the release. Material's row holds back past its actions and only opens.
    @Test
    public void fullSwipeRunsTheEdgeActionOnIos() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            boolean ios = platform == MobileOs.IOS;
            var deletes = new AtomicInteger();
            var others = new AtomicInteger();
            var row = FxPlatform.runAndWait(() -> new ListRow());
            var swipe = FxPlatform.runAndWait(() -> new SwipeRow(row)
                    .action(Icons.CLOSE, "Delete", "delete", deletes::incrementAndGet)
                    .action(Icons.REFRESH, "Again", "again", others::incrementAndGet));
            var shown = FxPlatform.showScene(() -> {
                var scene = new Scene(new VBox(swipe), 393, 600);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // after the show, where an installed MobileTheme sets the scene's preferences
            FxPlatform.runAndWait(() -> shown.getPreferences().setReducedMotion(true));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var actions = (Region) swipe.lookup(".swipe-actions");
                var delete = (Region) swipe.lookup(".swipe-action.delete");
                var again = (Region) swipe.lookup(".swipe-action.again");
                double width = actions.getWidth();
                assertEquals(actions.getWidth(), delete.getBoundsInParent().getMaxX(), 0.5, platform + " the first action at the edge");

                // short of the threshold, 0.53 x 393 = 208 px
                drag(row, 380, 180);
                swipe.layout();
                if (ios) {
                    assertEquals(-200, row.getTranslateX(), platform + " with the finger");
                    assertEquals(200, actions.getWidth(), 0.5, platform + " the actions fill what the row uncovers");
                    assertEquals(200 - again.getWidth(), delete.getWidth(), 0.5, platform + " the edge action stretches");
                    assertEquals(width / 2, again.getWidth(), 0.5, platform + " the other one keeps its width");
                    assertTrue(again.isVisible(), platform.name());
                } else {
                    assertEquals(-(width + (200 - width) * 0.3), row.getTranslateX(), 0.5, platform + " held back");
                    assertEquals(width, actions.getWidth(), 0.5, platform.name());
                }
                fire(row, MouseEvent.MOUSE_RELEASED, 180);
                assertTrue(swipe.isOpen(), platform + " open");
                assertEquals(-width, row.getTranslateX(), platform.name());
                assertEquals(0, deletes.get(), platform.name());
                swipe.close();

                // past it
                drag(row, 380, 160);
                swipe.layout();
                assertEquals(!ios, again.isVisible(), platform + " the edge action alone");
                if (ios) {
                    assertEquals(220, delete.getWidth(), 0.5, platform + " over all that the row uncovers");
                }
                // back and out again
                fire(row, MouseEvent.MOUSE_DRAGGED, 200);
                assertTrue(again.isVisible(), platform.name());
                fire(row, MouseEvent.MOUSE_DRAGGED, 160);
                fire(row, MouseEvent.MOUSE_RELEASED, 160);
                assertEquals(ios ? 1 : 0, deletes.get(), platform + " runs the first action");
                assertEquals(0, others.get(), platform.name());
                assertEquals(!ios, swipe.isOpen(), platform.name());
                assertTrue(again.isVisible() && again.isManaged(), platform.name());
                swipe.layout();
                assertEquals(ios ? 0 : -width, row.getTranslateX(), platform.name());
                swipe.close();

                // a scroll that takes the finger leaves the row as it was
                drag(row, 380, 160);
                row.fireEvent(new Event(Gestures.CANCELED));
                assertEquals(ios ? 1 : 0, deletes.get(), platform.name());
                assertFalse(swipe.isOpen(), platform.name());
                assertTrue(again.isVisible(), platform.name());
                fire(row, MouseEvent.MOUSE_RELEASED, 160);
                assertEquals(ios ? 1 : 0, deletes.get(), platform.name());
            });
        }
    }

    // a finger from one scene x to the other in steps of 20 px, still down
    private static void drag(Region row, double fromX, double toX) {
        fire(row, MouseEvent.MOUSE_PRESSED, fromX);
        for (double x = fromX - 20; x >= toX; x -= 20) {
            fire(row, MouseEvent.MOUSE_DRAGGED, x);
        }
    }

    // a flick to the left, which opens the row
    private static void flick(Region row) {
        fire(row, MouseEvent.MOUSE_PRESSED, 300);
        for (double x = 290; x >= 270; x -= 10) {
            fire(row, MouseEvent.MOUSE_DRAGGED, x);
        }
        fire(row, MouseEvent.MOUSE_RELEASED, 270);
    }

    // where the row is a little after Material's timeline has ended, by the clock of the pulses that the animations run on
    private static double closeAndSample(SwipeRow swipe, Region row) throws Exception {
        var sampled = new CompletableFuture<Double>();
        FxPlatform.runAndWait(() -> {
            swipe.close();
            new AnimationTimer() {

                @Override
                public void handle(long now) {
                    if (start == 0) {
                        start = now;
                    } else if (now - start >= SAMPLE_MILLIS * 1_000_000L) {
                        stop();
                        sampled.complete(row.getTranslateX());
                    }
                }

                private long start;

            }.start();
        });
        return sampled.get(10, TimeUnit.SECONDS);
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Region target, EventType<MouseEvent> type, double sceneX) {
        double y = target.localToScene(0, target.getHeight() / 2).getY();
        Event.fireEvent(target, new MouseEvent(type, sceneX, y, sceneX, y, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // Motion.MEDIUM and a few pulses
    private static final int SAMPLE_MILLIS = 260;

}

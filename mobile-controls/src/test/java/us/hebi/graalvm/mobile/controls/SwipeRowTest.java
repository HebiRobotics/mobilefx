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

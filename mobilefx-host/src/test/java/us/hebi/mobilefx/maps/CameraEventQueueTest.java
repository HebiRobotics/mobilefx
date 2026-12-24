package us.hebi.mobilefx.maps;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cameras posted off the FX thread arrive there in order. Of a burst of moves only the last frame arrives, but a start,
 * an idle, and an applied move always do. The corners stay intact, and a full queue drops its oldest move or grows.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class CameraEventQueueTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void burstArrivesAsItsLastFrame() throws Exception {
        var received = new ArrayList<String>();
        var queue = new CameraEventQueue(record(received));
        whileFxBlocked(() -> {
            post(queue, 0, 0);
            for (int i = 1; i <= 50; i++) {
                post(queue, 1, i);
                if (i == 20) {
                    post(queue, 3, i);
                }
            }
            post(queue, 2, 50);
        });
        assertEquals(List.of("0 0", "1 20", "3 20", "1 50", "2 50"), received);
    }

    @Test
    public void fullQueueDropsItsOldestMoveOrGrows() throws Exception {
        var received = new ArrayList<String>();
        var queue = new CameraEventQueue(record(received));
        whileFxBlocked(() -> {
            for (int i = 0; i < 5; i++) {
                post(queue, 1, i);
                post(queue, 3, i);
            }
            post(queue, 3, 5);
            post(queue, 3, 6);
        });
        assertEquals(List.of("3 0", "3 1", "3 2", "3 3", "1 4", "3 4", "3 5", "3 6"), received);

        received.clear();
        whileFxBlocked(() -> {
            for (int i = 0; i < 20; i++) {
                post(queue, 3, i);
            }
        });
        var expected = new ArrayList<String>();
        for (int i = 0; i < 20; i++) {
            expected.add("3 " + i);
        }
        assertEquals(expected, received);
    }

    @Test
    public void postsOnTheFxThreadArriveInline() {
        var received = new ArrayList<String>();
        var queue = new CameraEventQueue(record(received));
        FxTestToolkit.runAndWait(() -> {
            post(queue, 1, 1);
            assertEquals(List.of("1 1"), received);
            post(queue, 1, 2);
            assertEquals(List.of("1 1", "1 2"), received);
        });
    }

    // posts a camera with values and corners based on the sequence, so the receiver can check them
    private static void post(CameraEventQueue queue, int type, int sequence) {
        synchronized (queue) {
            queue.post(type, sequence, 2 * sequence, 3, 4, 5, type == 0, sequence, 16);
            for (int i = 0; i < 16; i++) {
                queue.setCorner(i, 100 * sequence + i);
            }
        }
        queue.send();
    }

    private static CameraEventQueue.Receiver record(List<String> received) {
        return (type, latitude, longitude, zoom, bearing, tilt, gesture, sequence, corners) -> {
            assertTrue(Platform.isFxApplicationThread());
            assertEquals(sequence, latitude);
            assertEquals(2 * sequence, longitude);
            assertEquals(type == 0, gesture);
            assertEquals(16, corners.length);
            for (int i = 0; i < 16; i++) {
                assertEquals(100 * sequence + i, corners[i]);
            }
            received.add(type + " " + sequence);
        };
    }

    // posts while the FX thread waits, then lets the drain run
    private static void whileFxBlocked(Runnable posts) throws Exception {
        var release = new CountDownLatch(1);
        var blocked = new CountDownLatch(1);
        Platform.runLater(() -> {
            blocked.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });
        blocked.await();
        try {
            posts.run();
        } finally {
            release.countDown();
        }
        FxTestToolkit.runAndWait(() -> {
        });
    }

}

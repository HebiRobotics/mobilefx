package us.hebi.mobilefx.maps;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cameras posted off the FX thread arrive on it in order, a burst of moves as its last frame, a move applied and the
 * start and idle always, the corners intact, and a full mailbox drops its oldest move or grows
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class CameraMailboxTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @Test
    public void burstArrivesAsItsLastFrame() throws Exception {
        var received = new ArrayList<String>();
        var mailbox = new CameraMailbox(record(received));
        whileFxBlocked(() -> {
            post(mailbox, 0, 0);
            for (int i = 1; i <= 50; i++) {
                post(mailbox, 1, i);
                if (i == 20) {
                    post(mailbox, 3, i);
                }
            }
            post(mailbox, 2, 50);
        });
        assertEquals(List.of("0 0", "1 20", "3 20", "1 50", "2 50"), received);
    }

    @Test
    public void fullMailboxDropsItsOldestMoveOrGrows() throws Exception {
        var received = new ArrayList<String>();
        var mailbox = new CameraMailbox(record(received));
        whileFxBlocked(() -> {
            for (int i = 0; i < 5; i++) {
                post(mailbox, 1, i);
                post(mailbox, 3, i);
            }
            post(mailbox, 3, 5);
            post(mailbox, 3, 6);
        });
        assertEquals(List.of("3 0", "3 1", "3 2", "3 3", "1 4", "3 4", "3 5", "3 6"), received);

        received.clear();
        whileFxBlocked(() -> {
            for (int i = 0; i < 20; i++) {
                post(mailbox, 3, i);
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
        var mailbox = new CameraMailbox(record(received));
        FxTester.runAndWait(() -> {
            post(mailbox, 1, 1);
            assertEquals(List.of("1 1"), received);
            post(mailbox, 1, 2);
            assertEquals(List.of("1 1", "1 2"), received);
        });
    }

    // the camera with sequence and latitude, the corners from it, checked on arrival
    private static void post(CameraMailbox mailbox, int type, int sequence) {
        synchronized (mailbox) {
            mailbox.post(type, sequence, 2 * sequence, 3, 4, 5, type == 0, sequence, 16);
            for (int i = 0; i < 16; i++) {
                mailbox.corner(i, 100 * sequence + i);
            }
        }
        mailbox.send();
    }

    private static CameraMailbox.Receiver record(List<String> received) {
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
        FxTester.runAndWait(() -> {
        });
    }

}

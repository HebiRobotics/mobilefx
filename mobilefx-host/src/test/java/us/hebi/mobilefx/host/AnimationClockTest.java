package us.hebi.mobilefx.host;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.AppState;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The clock leaves out the time in the background and continues where it stopped
 *
 * @author Florian Enner
 * @since 23 Dec 2026
 */
public class AnimationClockTest {

    @Test
    public void standsStillInTheBackground() {
        clock.setAppState(AppState.ACTIVE);
        assertEquals(1_000, clock.nanos(), "the system's time at first");
        clock.setAppState(AppState.INACTIVE);
        system += 10;
        assertEquals(1_010, clock.nanos(), "runs while visible without input");

        clock.setAppState(AppState.BACKGROUND);
        system += 600;
        assertEquals(1_010, clock.nanos(), "stands still");
        clock.setAppState(AppState.ACTIVE);
        assertEquals(1_010, clock.nanos(), "goes on from there");
        system += 5;
        assertEquals(1_015, clock.nanos());
    }

    @Test
    public void repeatedStatesCountOnce() {
        clock.suspend();
        system += 100;
        clock.suspend();
        system += 100;
        clock.resume();
        system += 7;
        clock.resume();
        assertEquals(1_007, clock.nanos());

        clock.suspend();
        system += 50;
        clock.resume();
        assertEquals(1_007, clock.nanos(), "a second time away");
    }

    private long system = 1_000;
    private final AnimationClock clock = new AnimationClock(() -> system);

}

package us.hebi.mobile.incubator.notifications;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.incubator.notifications.MobileNotifications.TapListener;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.PermissionStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileNotificationsTest {

    @Test
    public void builderNeedsIdAndTime() {
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().time(Instant.EPOCH).build());
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().id("").time(Instant.EPOCH).build());
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().id("a").build());

        LocalNotification plain = LocalNotification.builder().id("a").time(Instant.ofEpochSecond(10, 123_456_789)).build();
        assertEquals("", plain.getTitle());
        assertEquals("", plain.getBody());
        assertNull(plain.getPayload());
        assertNull(plain.getChannel());
        assertFalse(plain.isExact());
        assertEquals(Instant.ofEpochMilli(10_123), plain.getTime());
    }

    @Test
    public void notificationsAreValues() {
        LocalNotification.Builder builder = LocalNotification.builder().id("a").title("Title").body("Body")
                .time(Instant.ofEpochMilli(1000)).payload("p").channel("c").exact(true);
        LocalNotification first = builder.build();
        LocalNotification second = builder.build();
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, builder.exact(false).build());
        assertNotEquals(first, builder.exact(true).payload(null).build());
        assertTrue(first.toString().contains("id=a"));
        assertEquals("p", first.getPayload());
        assertEquals("c", first.getChannel());
        assertTrue(first.isExact());
    }

    @Test
    public void recordsRoundTrip() {
        LocalNotification full = LocalNotification.builder().id("later").title("Ti:tle -1:").body("Bö😀dy").time(Instant.ofEpochMilli(2000))
                .payload("").channel("alerts").exact(true).build();
        LocalNotification sooner = LocalNotification.builder().id("sooner").time(Instant.ofEpochMilli(1000)).build();
        String records = MobileNotifications.encode(List.of(full, sooner));
        assertEquals(List.of(sooner, full), MobileNotifications.decode(records));
        assertEquals(List.of(), MobileNotifications.decode(""));
        assertEquals("1:a0:0:1:5-1:-1:1:0", MobileNotifications.encode(List.of(
                LocalNotification.builder().id("a").time(Instant.ofEpochMilli(5)).build())));
        assertThrows(IllegalArgumentException.class, () -> MobileNotifications.decode("1:a0"));
    }

    @Test
    public void tapsWaitForTheFirstListenerOrTheLaunchTap() {
        List<String> taps = new ArrayList<>();
        TapListener listener = (id, payload) -> taps.add(id + "=" + payload);
        try {
            assertNull(MobileNotifications.getLaunchTap());
            MobileNotifications.tapped("first", "one");
            MobileNotifications.tapped("second", "two");
            assertEquals(new NotificationTap("second", "two"), MobileNotifications.getLaunchTap());
            assertNull(MobileNotifications.getLaunchTap());

            MobileNotifications.tapped("third", "three");
            MobileNotifications.addTapListener(listener, Runnable::run);
            assertEquals(List.of("third=three"), taps);
            MobileNotifications.tapped("fourth", null);
            assertEquals(List.of("third=three", "fourth=null"), taps);
            assertNull(MobileNotifications.getLaunchTap());
        } finally {
            MobileNotifications.removeTapListener(listener);
        }

        MobileNotifications.tapped("fifth", "five");
        assertEquals(2, taps.size());
        assertEquals(new NotificationTap("fifth", "five"), MobileNotifications.getLaunchTap());
        assertNull(MobileNotifications.getLaunchTap());
    }

    @Test
    public void launchTapWithoutPayload() {
        MobileNotifications.tapped("plain", null);
        assertEquals(new NotificationTap("plain", null), MobileNotifications.getLaunchTap());
        assertNull(MobileNotifications.getLaunchTap());
    }

    @Test
    public void desktopHasNoNotifications() throws Exception {
        assertFalse(MobileNotifications.isAvailable());
        assertFalse(MobileNotifications.isEnabled());
        assertFalse(MobileNotifications.canScheduleExact());
        assertEquals(PermissionStatus.DENIED, MobileNotifications.checkPermission());
        assertEquals(PermissionStatus.DENIED, MobileNotifications.requestPermission().get());

        CompletableFuture<Void> scheduled = MobileNotifications.schedule(LocalNotification.builder().id("a").time(Instant.now()).build());
        ExecutionException error = assertThrows(ExecutionException.class, scheduled::get);
        MobileServiceException failure = assertInstanceOf(MobileServiceException.class, error.getCause());
        assertEquals(MobileServiceException.Reason.UNAVAILABLE, failure.getReason());

        assertEquals(List.of(), MobileNotifications.getPending().get());
        assertDoesNotThrow(() -> MobileNotifications.cancel("a"));
        assertDoesNotThrow(MobileNotifications::cancelAll);
        assertDoesNotThrow(() -> MobileNotifications.createChannel("alerts", "Alerts", MobileNotifications.Importance.HIGH));
        assertDoesNotThrow(MobileNotifications::openExactAlarmSettings);
    }

}

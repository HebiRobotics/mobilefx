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
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().setTime(Instant.EPOCH).build());
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().setId("").setTime(Instant.EPOCH).build());
        assertThrows(IllegalArgumentException.class, () -> LocalNotification.builder().setId("a").build());

        LocalNotification plain = LocalNotification.builder().setId("a").setTime(Instant.ofEpochSecond(10, 123_456_789)).build();
        assertEquals("", plain.getTitle());
        assertEquals("", plain.getBody());
        assertNull(plain.getPayload());
        assertNull(plain.getChannel());
        assertFalse(plain.isExact());
        assertEquals(Instant.ofEpochMilli(10_123), plain.getTime());
    }

    @Test
    public void notificationsAreValues() {
        LocalNotification.Builder builder = LocalNotification.builder().setId("a").setTitle("Title").setBody("Body")
                .setTime(Instant.ofEpochMilli(1000)).setPayload("p").setChannel("c").setExact(true);
        LocalNotification first = builder.build();
        LocalNotification second = builder.build();
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, builder.setExact(false).build());
        assertNotEquals(first, builder.setExact(true).setPayload(null).build());
        assertTrue(first.toString().contains("id=a"));
        assertEquals("p", first.getPayload());
        assertEquals("c", first.getChannel());
        assertTrue(first.isExact());
    }

    @Test
    public void recordsRoundTrip() {
        LocalNotification full = LocalNotification.builder().setId("later").setTitle("Ti:tle -1:").setBody("Bö😀dy").setTime(Instant.ofEpochMilli(2000))
                .setPayload("").setChannel("alerts").setExact(true).build();
        LocalNotification sooner = LocalNotification.builder().setId("sooner").setTime(Instant.ofEpochMilli(1000)).build();
        String records = MobileNotifications.encode(List.of(full, sooner));
        assertEquals(List.of(sooner, full), MobileNotifications.decode(records));
        assertEquals(List.of(), MobileNotifications.decode(""));
        assertEquals("1:a0:0:1:5-1:-1:1:0", MobileNotifications.encode(List.of(
                LocalNotification.builder().setId("a").setTime(Instant.ofEpochMilli(5)).build())));
        assertThrows(IllegalArgumentException.class, () -> MobileNotifications.decode("1:a0"));
    }

    @Test
    public void tapsWaitForTheFirstListenerOrTheLaunchTap() {
        List<String> taps = new ArrayList<>();
        TapListener listener = (id, payload) -> taps.add(id + "=" + payload);
        try {
            assertNull(MobileNotifications.getAndClearLaunchTap());
            MobileNotifications.deliverTap("first", "one");
            MobileNotifications.deliverTap("second", "two");
            assertEquals(new NotificationTap("second", "two"), MobileNotifications.getAndClearLaunchTap());
            assertNull(MobileNotifications.getAndClearLaunchTap());

            MobileNotifications.deliverTap("third", "three");
            MobileNotifications.addTapListener(listener, Runnable::run);
            assertEquals(List.of("third=three"), taps);
            MobileNotifications.deliverTap("fourth", null);
            assertEquals(List.of("third=three", "fourth=null"), taps);
            assertNull(MobileNotifications.getAndClearLaunchTap());
        } finally {
            MobileNotifications.removeTapListener(listener);
        }

        MobileNotifications.deliverTap("fifth", "five");
        assertEquals(2, taps.size());
        assertEquals(new NotificationTap("fifth", "five"), MobileNotifications.getAndClearLaunchTap());
        assertNull(MobileNotifications.getAndClearLaunchTap());
    }

    @Test
    public void launchTapWithoutPayload() {
        MobileNotifications.deliverTap("plain", null);
        assertEquals(new NotificationTap("plain", null), MobileNotifications.getAndClearLaunchTap());
        assertNull(MobileNotifications.getAndClearLaunchTap());
    }

    @Test
    public void desktopHasNoNotifications() throws Exception {
        assertFalse(MobileNotifications.isAvailable());
        assertFalse(MobileNotifications.isEnabled());
        assertFalse(MobileNotifications.canScheduleExact());
        assertEquals(PermissionStatus.DENIED, MobileNotifications.checkPermission());
        assertEquals(PermissionStatus.DENIED, MobileNotifications.requestPermission().get());

        CompletableFuture<Void> scheduled = MobileNotifications.schedule(LocalNotification.builder().setId("a").setTime(Instant.now()).build());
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

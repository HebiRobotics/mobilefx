package us.hebi.mobile.incubator.notifications;

import org.junit.jupiter.api.Test;
import us.hebi.mobile.incubator.notifications.MobilePush.MessageListener;
import us.hebi.mobile.incubator.notifications.MobilePush.TokenListener;
import us.hebi.mobile.platform.MobileServiceException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobilePushTest {

    @Test
    public void tokensAreValues() {
        PushToken token = new PushToken(PushToken.FCM, "abc");
        assertEquals(new PushToken("fcm", "abc"), token);
        assertEquals(new PushToken("fcm", "abc").hashCode(), token.hashCode());
        assertNotEquals(new PushToken(PushToken.APNS, "abc"), token);
        assertNotEquals(new PushToken(PushToken.FCM, "abd"), token);
        assertEquals("fcm", token.getProvider());
        assertEquals("abc", token.getToken());
        assertTrue(token.toString().contains("provider=fcm"));
        assertThrows(NullPointerException.class, () -> new PushToken(null, "abc"));
        assertThrows(NullPointerException.class, () -> new PushToken("fcm", null));
    }

    @Test
    public void messagesRoundTrip() {
        PushMessage message = MobilePush.decode(record("Title", "Bö😀dy", "a", "1", "b:", ""), true, false);
        assertEquals("Title", message.getTitle());
        assertEquals("Bö😀dy", message.getBody());
        assertEquals(Map.of("a", "1", "b:", ""), message.getData());
        assertTrue(message.isForeground());
        assertFalse(message.isTapped());
        assertThrows(UnsupportedOperationException.class, () -> message.getData().put("c", "2"));

        PushMessage plain = MobilePush.decode(record(null, null), false, true);
        assertNull(plain.getTitle());
        assertNull(plain.getBody());
        assertEquals(Map.of(), plain.getData());
        assertTrue(plain.isTapped());

        assertEquals(MobilePush.decode(record("T", null, "k", "v"), false, true), MobilePush.decode(record("T", null, "k", "v"), false, true));
        assertNotEquals(message, MobilePush.decode(record("Title", "Bö😀dy", "a", "1", "b:", ""), false, false));
        assertThrows(IllegalArgumentException.class, () -> MobilePush.decode("5", false, false));
    }

    @Test
    public void launchMessageIsTakenOnce() {
        List<PushMessage> received = new ArrayList<>();
        MessageListener listener = received::add;
        PushMessage data = message("data", false);
        PushMessage first = message("first", true);
        PushMessage second = message("second", true);
        try {
            assertNull(MobilePush.getAndClearLaunchMessage());
            MobilePush.deliverMessage(first);
            MobilePush.deliverMessage(data);
            MobilePush.deliverMessage(second);
            assertEquals(second, MobilePush.getAndClearLaunchMessage());
            assertNull(MobilePush.getAndClearLaunchMessage());

            // the data message waits for the first listener, the taps before the launch message are gone
            MobilePush.addMessageListener(listener, Runnable::run);
            assertEquals(List.of(data), received);
        } finally {
            MobilePush.removeMessageListener(listener);
        }
    }

    @Test
    public void messagesWaitForTheFirstListener() {
        List<PushMessage> received = new ArrayList<>();
        MessageListener listener = received::add;
        PushMessage early = message("early", false);
        PushMessage tapped = message("tapped", true);
        PushMessage late = message("late", false);
        try {
            MobilePush.deliverMessage(early);
            MobilePush.deliverMessage(tapped);
            MobilePush.addMessageListener(listener, Runnable::run);
            assertEquals(List.of(early, tapped), received);
            MobilePush.deliverMessage(late);
            assertEquals(List.of(early, tapped, late), received);
            assertNull(MobilePush.getAndClearLaunchMessage());
        } finally {
            MobilePush.removeMessageListener(listener);
        }

        MobilePush.deliverMessage(tapped);
        assertEquals(3, received.size());
        assertEquals(tapped, MobilePush.getAndClearLaunchMessage());
        assertNull(MobilePush.getAndClearLaunchMessage());
    }

    @Test
    public void messagesSayWhetherTheyArrivedInFront() {
        List<PushMessage> received = new ArrayList<>();
        MessageListener listener = received::add;
        try {
            MobilePush.addMessageListener(listener, Runnable::run);
            // kept while the image did not listen, handed over while the app is in front
            MobilePush.deliverRecord(record(null, null, "kept", "1"), false, false);
            MobilePush.deliverRecord(record(null, null, "live", "1"), false, true);
            MobilePush.deliverRecord(record(null, null, "tapped", "1"), true, true);
            assertFalse(received.get(0).isForeground());
            assertTrue(received.get(1).isForeground());
            assertFalse(received.get(2).isForeground());
            assertTrue(received.get(2).isTapped());

            MobilePush.deliverRecord("5", false, true);
            assertEquals(3, received.size());
        } finally {
            MobilePush.removeMessageListener(listener);
        }
    }

    @Test
    public void unreadMessagesAreLimited() {
        List<PushMessage> received = new ArrayList<>();
        MessageListener listener = received::add;
        for (int i = 0; i <= MobilePush.KEPT; i++) {
            MobilePush.deliverMessage(message(Integer.toString(i), false));
        }
        try {
            MobilePush.addMessageListener(listener, Runnable::run);
            assertEquals(MobilePush.KEPT, received.size());
            assertEquals(Map.of("1", "value"), received.get(0).getData());
        } finally {
            MobilePush.removeMessageListener(listener);
        }
    }

    @Test
    public void listenersGetNewTokensOnly() {
        List<PushToken> tokens = new ArrayList<>();
        TokenListener listener = tokens::add;
        try {
            MobilePush.addTokenListener(listener, Runnable::run);
            MobilePush.deliverToken("one", null);
            MobilePush.deliverToken("one", null);
            MobilePush.deliverToken(null, "no token");
            MobilePush.deliverToken("two", null);
            assertEquals(List.of(new PushToken(PushToken.FCM, "one"), new PushToken(PushToken.FCM, "two")), tokens);
        } finally {
            MobilePush.removeTokenListener(listener);
        }
    }

    @Test
    public void firebaseNeedsAllFourProperties() {
        String[] names = {MobilePush.FIREBASE_APPLICATION_ID, MobilePush.FIREBASE_API_KEY, MobilePush.FIREBASE_PROJECT_ID,
                MobilePush.FIREBASE_SENDER_ID};
        try {
            assertNull(MobilePush.getFirebaseOptions());
            for (String name : names) {
                System.setProperty(name, name + " value");
            }
            assertArrayEquals(new String[]{names[0] + " value", names[1] + " value", names[2] + " value", names[3] + " value"},
                    MobilePush.getFirebaseOptions());
            System.setProperty(MobilePush.FIREBASE_SENDER_ID, " ");
            assertNull(MobilePush.getFirebaseOptions());
        } finally {
            for (String name : names) {
                System.clearProperty(name);
            }
        }
    }

    @Test
    public void desktopHasNoPush() {
        assertFalse(MobilePush.isAvailable());
        ExecutionException error = assertThrows(ExecutionException.class, () -> MobilePush.register().get());
        MobileServiceException failure = assertInstanceOf(MobileServiceException.class, error.getCause());
        assertEquals(MobileServiceException.Reason.UNAVAILABLE, failure.getReason());
        assertDoesNotThrow(MobilePush::unregister);
    }

    private static PushMessage message(String key, boolean tapped) {
        return MobilePush.decode(record(null, null, key, "value"), false, tapped);
    }

    // A record as the natives hand it over, title and body first
    private static String record(String... fields) {
        StringBuilder record = new StringBuilder();
        for (String field : fields) {
            FieldCodec.appendField(record, field);
        }
        return record.toString();
    }

}

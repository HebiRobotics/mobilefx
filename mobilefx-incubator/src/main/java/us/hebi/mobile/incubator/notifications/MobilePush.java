package us.hebi.mobile.incubator.notifications;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.internal.Listeners;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Push messages sent to the app by a server: Firebase Cloud Messaging on Android, and the Apple Push Notification
 * service directly on iOS, so the server talks to both. register() returns the token the server sends to, tagged
 * with its provider. Neither the token nor data messages need a permission. A notification shown by the system
 * for a message needs the permission of MobileNotifications.
 * <p>
 * Servers send data messages. Android passes them to the app also in the background. A message that arrives while
 * the image is not running (the app killed but not force stopped) is kept and delivered to the first message
 * listener at the next start of the app. On iOS a data message is a background push (content-available 1,
 * apns-push-type background), which reaches the app while it runs. In the background it arrives only with
 * "remote-notification" in the app's UIBackgroundModes, and iOS throttles them. A message with a notification is
 * shown by the system while the app is not in front, and reaches the app only when the user taps it. In front it
 * goes to the message listeners and shows nothing.
 * <p>
 * On Android, set the app's Firebase project as four build properties of the image:
 * mobile.push.firebase.applicationId (the mobilesdk_app_id of google-services.json), apiKey, projectId, and
 * senderId (the project number). The google-services plugin is not needed. Firebase starts with them at the first
 * register, and the token refreshes on its own only after that. iOS needs the aps-environment entitlement in the
 * app's project and its Push Notifications capability, which the build does not write. A host with an app delegate
 * of its own passes on the delegate's remote notification calls, see mobile_platform.h.
 * <p>
 * Not in this version: topics, iOS notification service extensions, and running Java for a message while the app
 * is not running.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobilePush {

    public interface TokenListener {

        void onToken(PushToken token);

    }

    public interface MessageListener {

        void onMessage(PushMessage message);

    }

    // The build properties of the Firebase project on Android
    static final String FIREBASE_APPLICATION_ID = "mobile.push.firebase.applicationId";
    static final String FIREBASE_API_KEY = "mobile.push.firebase.apiKey";
    static final String FIREBASE_PROJECT_ID = "mobile.push.firebase.projectId";
    static final String FIREBASE_SENDER_ID = "mobile.push.firebase.senderId";

    // The messages kept for the first listener. Beyond this, the oldest are dropped. DalvikPush keeps as many while the
    // image does not run
    static final int KEPT = 100;

    /**
     * @return whether the app can get push messages: on Android with Google Play services, always on iOS, and never
     * on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * Registers the app for push messages, from any thread. Call it at every start, since the token can change while
     * the app is not running.
     *
     * @return the token, on a thread of the system. Fails with a MobileServiceException of reason UNAVAILABLE at once
     * while isAvailable() is false, and FAILED when the system could not register, also on Android without the
     * Firebase build properties and on iOS without the aps-environment entitlement. Does not complete while iOS cannot
     * reach APNs, and never in a host whose app delegate does not pass on its remote notification calls
     */
    public static CompletableFuture<PushToken> register() {
        if (!isAvailable()) {
            return createFailedFuture(MobileServiceException.Reason.UNAVAILABLE, "push messages are unavailable");
        }
        String[] firebase = null;
        if (MobilePlatform.isAndroid()) {
            firebase = getFirebaseOptions();
            if (firebase == null) {
                return createFailedFuture(MobileServiceException.Reason.FAILED, "the image has no " + FIREBASE_APPLICATION_ID
                        + ", " + FIREBASE_API_KEY + ", " + FIREBASE_PROJECT_ID + " and " + FIREBASE_SENDER_ID);
            }
        }
        CompletableFuture<PushToken> result = new CompletableFuture<>();
        synchronized (lock) {
            registrations.add(result);
        }
        listen();
        try {
            if (firebase != null) {
                registerFirebase(firebase);
            } else {
                registerApns0();
            }
        } catch (Throwable t) {
            synchronized (lock) {
                registrations.remove(result);
            }
            throw t;
        }
        return result;
    }

    /**
     * Stops the push messages to the app, from any thread. On Android it deletes the token and turns off its refresh
     * until the next register. On iOS it unregisters from APNs. Does nothing on the desktop
     */
    public static void unregister() {
        if (!isAvailable()) {
            return;
        }
        synchronized (lock) {
            lastToken = null;
        }
        unregister0();
    }

    /**
     * @param listener called with a new token that replaces the one returned by register, since Firebase refreshes
     *                 them. Not called with the one that completes register's future
     * @param executor runs the listener, Platform::runLater for the JavaFX thread or Runnable::run for the system's
     *                 thread
     */
    public static void addTokenListener(TokenListener listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        listen();
        tokenListeners.add(listener, executor);
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeTokenListener(TokenListener listener) {
        tokenListeners.remove(listener);
    }

    /**
     * @param listener called with each message that reaches the app. The first listener also gets the earlier messages
     *                 that were not taken by getAndClearLaunchMessage, as soon as it is added. This includes messages that
     *                 Android kept while the app was not running
     * @param executor runs the listener, also for the messages that arrived before. Platform::runLater for the JavaFX
     *                 thread or Runnable::run for the system's thread
     */
    public static void addMessageListener(MessageListener listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        listen();
        List<PushMessage> waiting;
        synchronized (lock) {
            messageListeners.add(listener, executor);
            waiting = List.copyOf(messagesBefore);
            messagesBefore.clear();
        }
        for (PushMessage message : waiting) {
            executor.execute(() -> listener.onMessage(message));
        }
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeMessageListener(MessageListener listener) {
        messageListeners.remove(listener);
    }

    /**
     * Returns the latest tapped message that opened the app, and removes it, like MobileNotifications.getAndClearLaunchTap.
     * The message listeners then get neither this message nor any earlier tapped messages that are still waiting for a
     * listener. Data messages stay for the first listener.
     *
     * @return the message whose notification the user tapped, null for none
     */
    public static PushMessage getAndClearLaunchMessage() {
        listen();
        synchronized (lock) {
            PushMessage launch = null;
            for (Iterator<PushMessage> waiting = messagesBefore.iterator(); waiting.hasNext(); ) {
                PushMessage message = waiting.next();
                if (message.isTapped()) {
                    launch = message;
                    waiting.remove();
                }
            }
            return launch;
        }
    }

    // The natives pass on tokens and messages from the first call, including the kept ones
    private static void listen() {
        synchronized (lock) {
            if (listening || !isAvailable()) {
                return;
            }
            listening = true;
        }
        listen0();
    }

    // The four build properties, or null if one is missing
    static String[] getFirebaseOptions() {
        String[] options = {System.getProperty(FIREBASE_APPLICATION_ID), System.getProperty(FIREBASE_API_KEY),
                System.getProperty(FIREBASE_PROJECT_ID), System.getProperty(FIREBASE_SENDER_ID)};
        for (String option : options) {
            if (option == null || option.isBlank()) {
                return null;
            }
        }
        return options;
    }

    private static void registerFirebase(String[] options) {
        try (CTypeConversion.CCharPointerHolder applicationId = MobileNatives.toCString(options[0]);
             CTypeConversion.CCharPointerHolder apiKey = MobileNatives.toCString(options[1]);
             CTypeConversion.CCharPointerHolder projectId = MobileNatives.toCString(options[2]);
             CTypeConversion.CCharPointerHolder senderId = MobileNatives.toCString(options[3])) {
            registerFirebase0(applicationId.get(), apiKey.get(), projectId.get(), senderId.get());
        }
    }

    // A token completes the waiting registrations, or goes to the listeners when it is new and none is waiting
    static void deliverToken(String token, String error) {
        PushToken pushToken = token == null ? null
                : new PushToken(MobilePlatform.isIos() ? PushToken.APNS : PushToken.FCM, token);
        List<CompletableFuture<PushToken>> waiting;
        boolean changed;
        synchronized (lock) {
            waiting = List.copyOf(registrations);
            registrations.clear();
            changed = pushToken != null && !pushToken.equals(lastToken);
            if (pushToken != null) {
                lastToken = pushToken;
            }
        }
        for (CompletableFuture<PushToken> registration : waiting) {
            if (pushToken == null) {
                registration.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.FAILED,
                        error == null ? "the system did not register for push messages" : error));
            } else {
                registration.complete(pushToken);
            }
        }
        if (changed && waiting.isEmpty()) {
            tokenListeners.deliver(listener -> listener.onToken(pushToken));
        }
    }

    static void deliverMessage(PushMessage message) {
        synchronized (lock) {
            if (messageListeners.isEmpty()) {
                if (messagesBefore.size() >= KEPT) {
                    messagesBefore.remove(0);
                    System.getLogger("mobile-push").log(System.Logger.Level.WARNING,
                            "dropped the oldest push message that no listener took, the class keeps " + KEPT);
                }
                messagesBefore.add(message);
                return;
            }
        }
        messageListeners.deliver(listener -> listener.onMessage(message));
    }

    // A message as passed by the natives: its title and body, then its keys and values, in the fields of FieldCodec
    static PushMessage decode(String record, boolean foreground, boolean tapped) {
        int[] at = {0};
        String title = FieldCodec.readField(record, at);
        String body = FieldCodec.readField(record, at);
        Map<String, String> data = new LinkedHashMap<>();
        while (at[0] < record.length()) {
            String key = FieldCodec.readField(record, at);
            String value = FieldCodec.readField(record, at);
            data.put(key, value == null ? "" : value);
        }
        return new PushMessage(data, title, body, foreground, tapped);
    }

    private static <T> CompletableFuture<T> createFailedFuture(MobileServiceException.Reason reason, String message) {
        return CompletableFuture.failedFuture(new MobileServiceException(reason, message));
    }

    // Upcall per token or failure to get one, on a thread of the system
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onToken(IsolateThread thread, CCharPointer token, CCharPointer error) {
        deliverToken(token.isNull() ? null : CTypeConversion.toJavaString(token),
                error.isNull() ? null : CTypeConversion.toJavaString(error));
    }

    // Upcall per message on a thread of the system, or on the thread of listen0 for the kept ones. foreground is 1
    // when the app was visible at the arrival, as recorded by the natives
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onMessage(IsolateThread thread, CCharPointer record, int tapped, int foreground) {
        deliverRecord(CTypeConversion.toJavaString(record), tapped != 0, foreground != 0);
    }

    static void deliverRecord(String record, boolean tapped, boolean foreground) {
        PushMessage message;
        try {
            message = decode(record, foreground && !tapped, tapped);
        } catch (RuntimeException e) {
            System.getLogger("mobile-push").log(System.Logger.Level.ERROR, "a push message could not be read", e);
            return;
        }
        deliverMessage(message);
    }

    private MobilePush() {
    }

    private static final Object lock = new Object();
    private static final List<CompletableFuture<PushToken>> registrations = new ArrayList<>(); // waiting for a token
    private static final List<PushMessage> messagesBefore = new ArrayList<>(); // not handed out yet
    private static final Listeners<TokenListener> tokenListeners = new Listeners<>();
    private static final Listeners<MessageListener> messageListeners = new Listeners<>();
    private static PushToken lastToken; // handed out last
    private static boolean listening; // the natives pass on tokens and messages

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void unregister0() {
        MobileNatives.requireLinked();
    }

    private static void listen0() {
        MobileNatives.requireLinked();
    }

    // Android only: onToken follows
    private static void registerFirebase0(CCharPointer applicationId, CCharPointer apiKey, CCharPointer projectId,
                                          CCharPointer senderId) {
        MobileNatives.requireLinked();
    }

    // iOS only: onToken follows
    private static void registerApns0() {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobile_push.c and ios/mobile_push.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobilePush.class)
final class MobilePushSubstitutions {

    @Substitute
    @CFunction("mobile_push_unregister")
    private static native void unregister0();

    @Substitute
    private static void listen0() {
        MobilePushUpcalls.listen();
    }

}

// see META-INF/mobile/native/android/mobile_push.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobilePush.class)
final class MobilePushAndroid {

    @Substitute
    @CFunction("mobile_push_is_available")
    private static native int isAvailable0();

    @Substitute
    @CFunction("mobile_push_register_firebase")
    private static native void registerFirebase0(CCharPointer applicationId, CCharPointer apiKey, CCharPointer projectId,
                                                 CCharPointer senderId);

}

// see META-INF/mobile/native/ios/mobile_push.m
@Platforms(Platform.IOS.class)
@TargetClass(MobilePush.class)
final class MobilePushIos {

    @Substitute
    private static int isAvailable0() {
        return 1;
    }

    @Substitute
    @CFunction("mobile_push_register_apns")
    private static native void registerApns0();

}

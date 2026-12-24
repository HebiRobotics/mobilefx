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
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobile.platform.internal.Listeners;
import us.hebi.mobile.platform.internal.PendingRequests;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Schedules local notifications. The system shows them at the given time, also while the app is not running. A tap
 * opens the app and passes the payload of the notification to it, see getAndClearLaunchTap and addTapListener. Push messages
 * are handled by MobilePush.
 * <p>
 * Android: the small icon is the drawable mobile_notification_icon in the res/drawable of the app, which has to be
 * monochrome. Without it Android shows the app icon as a white square, and this gets logged once. Pending notifications
 * are stored and scheduled again after a restart, an update of the app, or a change of the clock or the time zone. This
 * does not start the app.
 * <p>
 * iOS: notifications also show as a banner while the app is in front.
 * <p>
 * Repeats, actions, badges, images, and grouping are not supported yet.
 * <p>
 * This uses AlarmManager and NotificationManager on Android, and UNUserNotificationCenter on iOS.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileNotifications {

    public interface TapListener {

        /** @param payload the payload of the notification, null if there is none */
        void onTap(String id, String payload);

    }

    /** How much an Android channel interrupts the user. The values match the importance in NotificationManager. */
    public enum Importance {
        /** Only in the notification shade, without an icon in the status bar */
        MIN,
        /** Without a sound */
        LOW,
        /** With a sound */
        DEFAULT,
        /** With a sound, and shown over the app in front */
        HIGH
    }

    /**
     * @return whether the device supports notifications. Always true on the phones and false on the desktop.
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * @return whether the user allows notifications of the app in the system settings, from any thread. Android 12 and
     * older have no permission for notifications, so this is the only way to tell whether they are shown. On iOS this
     * is the permission, and the call waits up to two seconds for the answer of the system.
     */
    public static boolean isEnabled() {
        return isEnabled0() != 0;
    }

    /**
     * Whether the app may show notifications, from any thread:
     * <ul>
     * <li>Android 13 and later: the permission POST_NOTIFICATIONS</li>
     * <li>Android 12 and older: always GRANTED, because there is no permission</li>
     * <li>iOS: the authorization for notifications. The call waits up to two seconds for the answer of the system.</li>
     * <li>Desktop: always DENIED</li>
     * </ul>
     */
    public static PermissionStatus checkPermission() {
        if (MobilePlatform.isAndroid()) {
            return needsPermission0() != 0 ? ANDROID_PERMISSION.check() : PermissionStatus.GRANTED;
        }
        return IOS_PERMISSION.check();
    }

    /**
     * Asks the user whether the app may show notifications. On iOS this includes sounds, but not badges. The system
     * no longer asks once the permission is granted or blocked. On iOS the call first waits up to two seconds for the
     * current authorization.
     *
     * @return GRANTED, or the result of checkPermission() after the user answered. The future may already be completed,
     * e.g., if the permission is granted, on Android 12 and older, or on the desktop (DENIED). Otherwise it completes
     * on the main thread of the host.
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (MobilePlatform.isAndroid()) {
            return needsPermission0() != 0 ? ANDROID_PERMISSION.request() : CompletableFuture.completedFuture(PermissionStatus.GRANTED);
        }
        return IOS_PERMISSION.request();
    }

    /**
     * Creates an Android channel for one kind of notification. Users can switch each channel on and off in the system
     * settings. The importance can't be changed later, and a second call with the same id only changes the name. Does
     * nothing on iOS and on the desktop.
     * <p>
     * Notifications without a channel go to a default channel with the name "Notifications". It is created when the
     * first of them is scheduled.
     *
     * @param name the name in the system settings, in the language of the user
     */
    public static void createChannel(String id, String name, Importance importance) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(importance, "importance");
        if (!MobilePlatform.isAndroid()) {
            return;
        }
        try (CTypeConversion.CCharPointerHolder idChars = MobileNatives.toCString(id);
             CTypeConversion.CCharPointerHolder nameChars = MobileNatives.toCString(name)) {
            createChannel0(idChars.get(), nameChars.get(), importance.ordinal() + 1);
        }
    }

    /**
     * Schedules a notification, from any thread. It replaces a pending notification with the same id.
     * <ul>
     * <li>Android: shows it within some minutes of the given time, also in Doze (setAndAllowWhileIdle). A notification
     * marked as exact shows on time (setExactAndAllowWhileIdle) if canScheduleExact() is true at this call. A channel
     * that does not exist is a failure.</li>
     * <li>iOS: shows it on time. iOS only keeps the 64 soonest notifications of an app, so this fails while 64 others
     * are pending.</li>
     * </ul>
     * This never asks for the permission. The future fails with a MobileServiceException:
     * <ul>
     * <li>UNAVAILABLE on the desktop</li>
     * <li>NOT_PERMITTED if the permission is missing</li>
     * <li>DISABLED if the user switched off the notifications of the app. Android only, because iOS has no separate
     * switch and fails with NOT_PERMITTED.</li>
     * <li>FAILED if the system refused the notification</li>
     * </ul>
     *
     * @return completes once the system has accepted the notification. On iOS this happens on a thread of the system.
     * On Android the future is already completed when this method returns.
     */
    public static CompletableFuture<Void> schedule(LocalNotification notification) {
        Objects.requireNonNull(notification, "notification");
        if (!isAvailable()) {
            return createFailedFuture(MobileServiceException.Reason.UNAVAILABLE, "notifications are unavailable");
        }
        if (!checkPermission().isGranted()) {
            return createFailedFuture(MobileServiceException.Reason.NOT_PERMITTED, "notifications are not permitted");
        }
        // iOS has no switch besides the permission
        if (MobilePlatform.isAndroid() && !isEnabled()) {
            return createFailedFuture(MobileServiceException.Reason.DISABLED, "notifications are switched off");
        }
        CompletableFuture<Void> result = new CompletableFuture<>();
        long request = scheduling.add(result);
        try (CTypeConversion.CCharPointerHolder record = MobileNatives.toCString(encode(List.of(notification)))) {
            schedule0(request, record.get());
        } catch (Throwable t) {
            scheduling.remove(request);
            throw t;
        }
        return result;
    }

    /**
     * Cancels the pending notification with this id and removes it if it is already shown, from any thread. Does
     * nothing for an unknown id and on the desktop.
     */
    public static void cancel(String id) {
        Objects.requireNonNull(id, "id");
        if (!isAvailable()) {
            return;
        }
        try (CTypeConversion.CCharPointerHolder idChars = MobileNatives.toCString(id)) {
            cancel0(idChars.get());
        }
    }

    /**
     * Cancels all pending notifications that were scheduled with this class and removes the ones that are already
     * shown, from any thread. Other notifications of the app stay.
     */
    public static void cancelAll() {
        if (isAvailable()) {
            cancelAll0();
        }
    }

    /**
     * @return the notifications that have not been shown yet, soonest first. Empty on the desktop. On iOS the future
     * completes on a thread of the system. On Android and the desktop it is already completed when this method returns.
     */
    public static CompletableFuture<List<LocalNotification>> getPending() {
        if (!isAvailable()) {
            return CompletableFuture.completedFuture(List.of());
        }
        CompletableFuture<List<LocalNotification>> result = new CompletableFuture<>();
        long request = reading.add(result);
        try {
            pending0(request);
        } catch (Throwable t) {
            reading.remove(request);
            throw t;
        }
        return result;
    }

    /**
     * @return whether the app may show notifications at the exact time. Always true on iOS and on Android 11 and older,
     * and false on the desktop. Newer Android versions need the permission SCHEDULE_EXACT_ALARM, which users can grant
     * on the page of openExactAlarmSettings(). Android 12 and 13 grant it when the app is installed, and Android 14
     * denies it for new installs by default. Revoking the permission drops the exact alarms of the app.
     */
    public static boolean canScheduleExact() {
        return canScheduleExact0() != 0;
    }

    /**
     * Opens the system settings where users can allow exact alarms for the app. Only does something on Android 12 and
     * later.
     */
    public static void openExactAlarmSettings() {
        if (MobilePlatform.isAndroid()) {
            openExactAlarmSettings0();
        }
    }

    /**
     * Returns the latest tap that opened the app, and removes it. An app typically calls this in main to find the tap
     * that started it. The tap listeners then get neither this tap nor any earlier taps that are still waiting for a
     * listener.
     * <p>
     * If the app is already running, the tap may arrive before or after an app state listener reports that the app is
     * active again.
     *
     * @return the tap, or null if no tap opened the app
     */
    public static NotificationTap getAndClearLaunchTap() {
        listenForTaps();
        synchronized (lock) {
            if (tapsBefore.isEmpty()) {
                return null;
            }
            NotificationTap tap = tapsBefore.get(tapsBefore.size() - 1);
            tapsBefore.clear();
            return tap;
        }
    }

    /**
     * @param listener called with each tap on a notification of this class that opened the app. The first listener also
     *                 gets the earlier taps that were not taken by getAndClearLaunchTap, as soon as it is added
     * @param executor runs the listener, also for the taps that arrived before. Platform::runLater for the JavaFX
     *                 thread or Runnable::run for the main thread of the host
     */
    public static void addTapListener(TapListener listener, Executor executor) {
        Objects.requireNonNull(executor, "executor");
        listenForTaps();
        List<NotificationTap> waiting;
        synchronized (lock) {
            tapListeners.add(listener, executor);
            waiting = List.copyOf(tapsBefore);
            tapsBefore.clear();
        }
        for (NotificationTap tap : waiting) {
            executor.execute(() -> listener.onTap(tap.getId(), tap.getPayload()));
        }
    }

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated. */
    public static void removeTapListener(TapListener listener) {
        tapListeners.remove(listener);
    }

    // The host passes on the taps after the first call, including the earlier ones
    private static void listenForTaps() {
        synchronized (lock) {
            if (listening || !isAvailable()) {
                return;
            }
            listening = true;
        }
        listenForTaps0();
    }

    static void deliverTap(String id, String payload) {
        synchronized (lock) {
            if (tapListeners.isEmpty()) {
                tapsBefore.add(new NotificationTap(id, payload));
                return;
            }
        }
        tapListeners.deliver(listener -> listener.onTap(id, payload));
    }

    // The records for the native code. Each notification has the id, title, body, epoch milliseconds, payload, channel,
    // and 1 or 0 for exact. Each value is a field of FieldCodec
    static String encode(List<LocalNotification> notifications) {
        StringBuilder records = new StringBuilder();
        for (LocalNotification notification : notifications) {
            FieldCodec.appendField(records, notification.getId());
            FieldCodec.appendField(records, notification.getTitle());
            FieldCodec.appendField(records, notification.getBody());
            FieldCodec.appendField(records, Long.toString(notification.getTime().toEpochMilli()));
            FieldCodec.appendField(records, notification.getPayload());
            FieldCodec.appendField(records, notification.getChannel());
            FieldCodec.appendField(records, notification.isExact() ? "1" : "0");
        }
        return records.toString();
    }

    // Reads the records of encode, soonest first
    static List<LocalNotification> decode(String records) {
        List<LocalNotification> notifications = new ArrayList<>();
        int[] at = {0};
        while (at[0] < records.length()) {
            String id = FieldCodec.readField(records, at);
            String title = FieldCodec.readField(records, at);
            String body = FieldCodec.readField(records, at);
            Instant time = Instant.ofEpochMilli(Long.parseLong(FieldCodec.readField(records, at)));
            String payload = FieldCodec.readField(records, at);
            String channel = FieldCodec.readField(records, at);
            notifications.add(new LocalNotification(id, title, body, time, payload, channel, "1".equals(FieldCodec.readField(records, at))));
        }
        notifications.sort(Comparator.comparing(LocalNotification::getTime));
        return notifications;
    }

    private static <T> CompletableFuture<T> createFailedFuture(MobileServiceException.Reason reason, String message) {
        return CompletableFuture.failedFuture(new MobileServiceException(reason, message));
    }

    // Upcall once per schedule0. The error is null if the notification was scheduled
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onScheduled(IsolateThread thread, long request, CCharPointer error) {
        CompletableFuture<Void> result = scheduling.remove(request);
        if (result == null) {
            return;
        }
        if (error.isNull()) {
            result.complete(null);
        } else {
            result.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.FAILED,
                    CTypeConversion.toJavaString(error)));
        }
    }

    // Upcall once per pending0 with the records of encode, NULL if the system failed
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPending(IsolateThread thread, long request, CCharPointer records) {
        CompletableFuture<List<LocalNotification>> result = reading.remove(request);
        if (result == null) {
            return;
        }
        if (records.isNull()) {
            result.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.FAILED,
                    "the system did not hand out the pending notifications"));
            return;
        }
        try {
            result.complete(decode(CTypeConversion.toJavaString(records)));
        } catch (RuntimeException e) {
            result.completeExceptionally(new MobileServiceException(MobileServiceException.Reason.FAILED,
                    "the pending notifications could not be read", e));
        }
    }

    // Upcall on the main thread of the host. Taps that arrived before listenForTaps0 come on the thread of that call
    @Platforms({Platform.ANDROID.class, Platform.IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onTap(IsolateThread thread, CCharPointer id, CCharPointer payload) {
        deliverTap(CTypeConversion.toJavaString(id), payload.isNull() ? null : CTypeConversion.toJavaString(payload));
    }

    private MobileNotifications() {
    }

    private static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";
    private static final MobilePermission ANDROID_PERMISSION = MobilePermission.ofAndroid(POST_NOTIFICATIONS);
    private static final MobilePermission IOS_PERMISSION = MobilePermission.of(() -> permission0(), request -> request0(request));
    private static final PendingRequests<Void> scheduling = new PendingRequests<>();
    private static final PendingRequests<List<LocalNotification>> reading = new PendingRequests<>();

    private static final Object lock = new Object();
    private static final List<NotificationTap> tapsBefore = new ArrayList<>(); // not handed out yet
    private static final Listeners<TapListener> tapListeners = new Listeners<>();
    private static boolean listening; // the host passes the taps on

    // ================== NATIVE SECTION ==================

    private static int isAvailable0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static int isEnabled0() {
        MobileNatives.requireLinked();
        return 0;
    }

    private static int canScheduleExact0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // onScheduled follows with the result
    private static void schedule0(long request, CCharPointer record) {
        MobileNatives.requireLinked();
    }

    // onPending follows with the records
    private static void pending0(long request) {
        MobileNatives.requireLinked();
    }

    private static void cancel0(CCharPointer id) {
        MobileNatives.requireLinked();
    }

    private static void cancelAll0() {
        MobileNatives.requireLinked();
    }

    private static void listenForTaps0() {
        MobileNatives.requireLinked();
    }

    // Android only: whether POST_NOTIFICATIONS exists, from Android 13
    private static int needsPermission0() {
        MobileNatives.requireLinked();
        return 0;
    }

    // Android only: takes the importance value of NotificationManager
    private static void createChannel0(CCharPointer id, CCharPointer name, int importance) {
        MobileNatives.requireLinked();
    }

    // Android only
    private static void openExactAlarmSettings0() {
        MobileNatives.requireLinked();
    }

    // iOS only: the ordinal of PermissionStatus
    private static int permission0() {
        MobileNatives.requireLinked();
        return PermissionStatus.DENIED.ordinal();
    }

    // iOS only: the earlier answer, otherwise -1 and mobile_platform_permission_result follows
    private static int request0(long request) {
        MobileNatives.requireLinked();
        return 0;
    }

}

// see META-INF/mobile/native/android/mobile_notifications.c and ios/mobile_notifications.m
@Platforms({Platform.ANDROID.class, Platform.IOS.class})
@TargetClass(MobileNotifications.class)
final class MobileNotificationsSubstitutions {

    @Substitute
    private static int isAvailable0() {
        return 1;
    }

    @Substitute
    @CFunction("mobile_notifications_is_enabled")
    private static native int isEnabled0();

    @Substitute
    @CFunction("mobile_notifications_can_schedule_exact")
    private static native int canScheduleExact0();

    @Substitute
    private static void schedule0(long request, CCharPointer record) {
        MobileNotificationsUpcalls.schedule(request, record);
    }

    @Substitute
    private static void pending0(long request) {
        MobileNotificationsUpcalls.requestPending(request);
    }

    @Substitute
    @CFunction("mobile_notifications_cancel")
    private static native void cancel0(CCharPointer id);

    @Substitute
    @CFunction("mobile_notifications_cancel_all")
    private static native void cancelAll0();

    @Substitute
    private static void listenForTaps0() {
        MobileNotificationsUpcalls.listenForTaps();
    }

}

// see META-INF/mobile/native/android/mobile_notifications.c
@Platforms(Platform.ANDROID.class)
@TargetClass(MobileNotifications.class)
final class MobileNotificationsAndroid {

    @Substitute
    @CFunction("mobile_notifications_needs_permission")
    private static native int needsPermission0();

    @Substitute
    @CFunction("mobile_notifications_create_channel")
    private static native void createChannel0(CCharPointer id, CCharPointer name, int importance);

    @Substitute
    @CFunction("mobile_notifications_open_exact_alarm_settings")
    private static native void openExactAlarmSettings0();

}

// see META-INF/mobile/native/ios/mobile_notifications.m
@Platforms(Platform.IOS.class)
@TargetClass(MobileNotifications.class)
final class MobileNotificationsIos {

    @Substitute
    @CFunction("mobile_notifications_permission")
    private static native int permission0();

    @Substitute
    @CFunction("mobile_notifications_request_permission")
    private static native int request0(long request);

}

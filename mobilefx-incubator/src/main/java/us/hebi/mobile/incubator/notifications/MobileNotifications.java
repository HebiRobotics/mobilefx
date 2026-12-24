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
 * Android shows a notification with the app's monochrome drawable mobile_notification_icon as its small icon,
 * which the app puts into its res/drawable. Without one it uses the app's icon, which Android draws as a white
 * square, and logs that once. Android keeps the scheduled notifications itself and schedules them again after a
 * restart, an update of the app, and a change of the clock or the time zone, without starting the app. iOS also
 * shows a notification while the app is in front, as a banner.
 * <p>
 * Not in this version: repeats, actions, badges, images, and grouping.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class MobileNotifications {

    public interface TapListener {

        /** @param payload the notification's, null for none */
        void onTap(String id, String payload);

    }

    /** How an Android channel interrupts, NotificationManager's importance of the same name */
    public enum Importance {
        /** in the shade only, without an icon in the status bar */
        MIN,
        /** without a sound */
        LOW,
        /** with a sound */
        DEFAULT,
        /** with a sound and over the app in front */
        HIGH
    }

    /**
     * @return whether the system shows notifications for the app: always on the phones, never on the desktop
     */
    public static boolean isAvailable() {
        return isAvailable0() != 0;
    }

    /**
     * @return whether the user allows the app to show notifications in the system's settings, from any thread.
     * Below Android 13, which has no permission for them, it is the only sign that they show. On iOS it is the
     * permission, which this queries from the system, waiting up to two seconds
     */
    public static boolean isEnabled() {
        return isEnabled0() != 0;
    }

    /**
     * Whether the app may show notifications, from any thread: Android 13's POST_NOTIFICATIONS, GRANTED below
     * Android 13, which does not ask, and iOS's authorization, which this queries from the system, waiting up to
     * two seconds. DENIED on the desktop
     */
    public static PermissionStatus checkPermission() {
        if (MobilePlatform.isAndroid()) {
            return needsPermission0() != 0 ? ANDROID_PERMISSION.check() : PermissionStatus.GRANTED;
        }
        return IOS_PERMISSION.check();
    }

    /**
     * Asks the user whether the app may show notifications, on iOS with sounds and without badges. The system
     * shows its question only the first time, on iOS only once. On iOS this first queries the authorization from
     * the system, waiting up to two seconds.
     *
     * @return GRANTED, otherwise what checkPermission() returns after the question. Already completed when the
     * user is not asked, below Android 13, and on the desktop (DENIED), otherwise completed on the host's main thread
     */
    public static CompletableFuture<PermissionStatus> requestPermission() {
        if (MobilePlatform.isAndroid()) {
            return needsPermission0() != 0 ? ANDROID_PERMISSION.request() : CompletableFuture.completedFuture(PermissionStatus.GRANTED);
        }
        return IOS_PERMISSION.request();
    }

    /**
     * Creates an Android channel, where the user switches the app's notifications of one kind on and off.
     * Android fixes the importance at the creation, and a second call with the same id only renames it.
     * Notifications without a channel go to one named "Notifications", created by the first schedule. Does
     * nothing on iOS and the desktop
     *
     * @param name what the system's settings show, in the user's language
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
     * Shows the notification at its time, from any thread, and replaces a pending one with the same id. Android
     * shows it within some minutes of the time, also in Doze (setAndAllowWhileIdle). One marked exact shows on time
     * (setExactAndAllowWhileIdle) only if canScheduleExact() is true at this call, and like the others otherwise.
     * A notification under a channel that does not exist fails. iOS keeps only the 64 soonest notifications of an
     * app, so a schedule fails while 64 others are pending.
     *
     * @return completed once the system accepted the notification, on a thread of the system. Fails with a
     * MobileServiceException of reason NOT_PERMITTED without the permission, which this never asks for, DISABLED
     * while isEnabled() is false, FAILED when the system refused it, and UNAVAILABLE at once on the desktop
     */
    public static CompletableFuture<Void> schedule(LocalNotification notification) {
        Objects.requireNonNull(notification, "notification");
        if (!isAvailable()) {
            return createFailedFuture(MobileServiceException.Reason.UNAVAILABLE, "notifications are unavailable");
        }
        if (!checkPermission().isGranted()) {
            return createFailedFuture(MobileServiceException.Reason.NOT_PERMITTED, "notifications are not permitted");
        }
        // iOS's switch is the permission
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
     * Cancels the pending notification with this id and removes the shown one, from any thread. Does nothing for an
     * unknown id and on the desktop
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
     * Cancels all pending notifications of the class and removes the shown ones, from any thread. Other
     * notifications of the app are left alone
     */
    public static void cancelAll() {
        if (isAvailable()) {
            cancelAll0();
        }
    }

    /**
     * @return the notifications that have not shown yet, soonest first. Completed on a thread of the system, at once
     * with none on the desktop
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
     * @return whether Android allows the app to show a notification at its exact time. That is the permission
     * SCHEDULE_EXACT_ALARM, granted by the user on the page opened by openExactAlarmSettings(). Android 14 denies it
     * to a new install by default, and Android 12 to 13 grant it at the install. Revoking it drops the app's exact
     * alarms. True on iOS, where every notification is exact, false on the desktop
     */
    public static boolean canScheduleExact() {
        return canScheduleExact0() != 0;
    }

    /**
     * Opens Android's page for the app's alarms and reminders, from Android 12, where the user grants exact
     * notifications. Does nothing below Android 12, on iOS and the desktop
     */
    public static void openExactAlarmSettings() {
        if (MobilePlatform.isAndroid()) {
            openExactAlarmSettings0();
        }
    }

    /**
     * Takes the latest tap that started or resumed the app, once, so a call in main finds the tap that started it.
     * This tap and the earlier taps that no listener got are no longer passed to the tap listeners. Taps arrive
     * while the app comes to the front, before or after a resume listener runs.
     *
     * @return the tap, null when no tap opened the app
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
     *                 thread or Runnable::run for the host's main thread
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

    /** Needs the same object that was added. A method reference usually creates a new one each time it is evaluated */
    public static void removeTapListener(TapListener listener) {
        tapListeners.remove(listener);
    }

    // The host passes the taps on from the first call, including the earlier ones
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

    // The notifications as the natives keep them: per notification its id, title, body, epoch milliseconds,
    // payload, channel and 1 or 0 for exact, each a field of FieldCodec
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

    // encode's notifications, soonest first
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

    // Upcall once per schedule0. A null error means the notification is scheduled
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

    // Upcall once per pending0 with encode's records, NULL when the system failed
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

    // Upcall on the host's main thread, or on the thread of listenForTaps0 for the taps before it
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

    // onScheduled follows with the outcome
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

    // Android only: importance is NotificationManager's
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

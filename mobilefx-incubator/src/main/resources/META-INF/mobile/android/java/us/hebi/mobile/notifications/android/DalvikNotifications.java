package us.hebi.mobile.notifications.android;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Android API calls of MobileNotifications, called by the image through JNI (mobile_notifications.c).
 * <p>
 * This class also has the alarms and the store with the notifications that have not been shown yet, in the record
 * format of the image. DalvikNotificationReceiver uses both without the image.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikNotifications {

    static boolean needsPermission() {
        return Build.VERSION.SDK_INT >= 33;
    }

    static boolean isEnabled(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        return manager != null && manager.areNotificationsEnabled();
    }

    static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    static void openExactAlarmSettings(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            return;
        }
        Intent settings = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.getPackageName()));
        Activity activity = MobileHost.getCurrentActivity();
        try {
            if (activity != null) {
                activity.startActivity(settings);
            } else {
                context.startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (ActivityNotFoundException e) {
            Log.e(TAG, "no page for exact alarms", e);
        }
    }

    // Android keeps the importance of an existing channel and updates only the name
    static void createChannel(Context context, String id, String name, int importance) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(new NotificationChannel(id, name, importance));
        }
    }

    // Takes a record of the image. Returns null if it was scheduled, otherwise the reason why not
    static String schedule(Context context, String record) {
        restoreAlarmsOnce(context);
        String[] fields = splitFields(record);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return "Android has no notification manager";
        }
        String channel = fields[CHANNEL];
        if (channel == null) {
            if (manager.getNotificationChannel(DEFAULT_CHANNEL) == null) {
                createChannel(context, DEFAULT_CHANNEL, DEFAULT_CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT);
            }
        } else if (manager.getNotificationChannel(channel) == null) {
            return "the app has no notification channel " + channel;
        }
        // stored before the alarm, since an alarm in the past goes off immediately. Undone if there is no alarm
        SharedPreferences store = getStore(context);
        String before = store.getString(fields[ID], null);
        if (!store.edit().putString(fields[ID], record).commit()) {
            return "the notification could not be stored";
        }
        String error = setAlarm(context, fields);
        if (error != null) {
            if (before != null) {
                store.edit().putString(fields[ID], before).commit();
            } else {
                store.edit().remove(fields[ID]).commit();
            }
        }
        return error;
    }

    // The records of the notifications that have not been shown yet
    static String getPendingRecords(Context context) {
        restoreAlarmsOnce(context);
        StringBuilder records = new StringBuilder();
        for (Object record : getStore(context).getAll().values()) {
            records.append(record);
        }
        return records.toString();
    }

    static void cancel(Context context, String id) {
        restoreAlarmsOnce(context);
        cancelAlarm(context, id);
        getStore(context).edit().remove(id).commit();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(id, NOTIFICATION);
        }
    }

    static void cancelAll(Context context) {
        restoreAlarmsOnce(context);
        SharedPreferences store = getStore(context);
        for (String id : store.getAll().keySet()) {
            cancelAlarm(context, id);
        }
        store.edit().clear().commit();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            for (StatusBarNotification shown : manager.getActiveNotifications()) {
                if (shown.getId() == NOTIFICATION && shown.getTag() != null) {
                    manager.cancel(shown.getTag(), NOTIFICATION);
                }
            }
        }
    }

    // Called once per process. MobileHost passes each tap to the image
    static void listenForTaps(Context context) {
        restoreAlarmsOnce(context);
        MobileHost.setNotificationTapListener(new MobileHost.NotificationTapListener() {
            @Override
            public void onTap(Bundle extras) {
                nativeTapped(extras.getString(MobileHost.NOTIFICATION_ID), extras.getString(MobileHost.NOTIFICATION_PAYLOAD));
            }
        });
    }

    // Called by DalvikNotificationReceiver on the main thread. Shows the notification of an alarm and removes it from
    // the store
    static void show(Context context, String id) {
        SharedPreferences store = getStore(context);
        String record = store.getString(id, null);
        if (record == null) {
            return;
        }
        store.edit().remove(id).apply();
        String[] fields = splitFields(record);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        String channel = fields[CHANNEL] != null ? fields[CHANNEL] : DEFAULT_CHANNEL;
        Notification.Builder builder = new Notification.Builder(context, channel)
                .setSmallIcon(findSmallIcon(context))
                .setContentTitle(fields[TITLE])
                .setContentText(fields[BODY])
                .setStyle(new Notification.BigTextStyle().bigText(fields[BODY]))
                .setWhen(Long.parseLong(fields[TIME]))
                .setShowWhen(true)
                .setAutoCancel(true);
        PendingIntent tap = createTapIntent(context, id, fields[PAYLOAD]);
        if (tap != null) {
            builder.setContentIntent(tap);
        }
        manager.notify(id, NOTIFICATION, builder.build());
    }

    // Called by DalvikNotificationReceiver on the main thread after a restart, an update, a changed clock, or a grant
    // of exact alarms. Alarms that are in the past by then go off immediately
    static void rescheduleAll(Context context) {
        for (Map.Entry<String, ?> record : getStore(context).getAll().entrySet()) {
            try {
                String error = setAlarm(context, splitFields((String) record.getValue()));
                if (error != null) {
                    Log.e(TAG, "could not schedule notification " + record.getKey() + " again: " + error);
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "could not schedule notification " + record.getKey() + " again", e);
            }
        }
    }

    // Sets the alarms of the store again, since a force stop or a revoked exact permission drops them
    private static void restoreAlarmsOnce(Context context) {
        synchronized (DalvikNotifications.class) {
            if (armed) {
                return;
            }
            armed = true;
        }
        rescheduleAll(context);
    }

    // Returns null if the alarm is set, otherwise the reason why not, e.g., the limit of 500 alarms per app
    private static String setAlarm(Context context, String[] fields) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) {
            return "Android has no alarm manager";
        }
        long time = Long.parseLong(fields[TIME]);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, createAlarmIntent(context, fields[ID]),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if ("1".equals(fields[EXACT]) && canScheduleExact(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm);
                return null;
            } catch (SecurityException e) {
                // revoked since the check
            } catch (RuntimeException e) {
                return "Android did not set the alarm: " + e.getMessage();
            }
        }
        try {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm);
            return null;
        } catch (RuntimeException e) {
            return "Android did not set the alarm: " + e.getMessage();
        }
    }

    private static void cancelAlarm(Context context, String id) {
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0, createAlarmIntent(context, id),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarm != null && alarms != null) {
            alarms.cancel(alarm);
            alarm.cancel();
        }
    }

    // The id is part of the data, so every notification has a separate alarm
    private static Intent createAlarmIntent(Context context, String id) {
        return new Intent(context, DalvikNotificationReceiver.class)
                .setAction(DalvikNotificationReceiver.ALARM)
                .setData(Uri.fromParts(SCHEME, id, null));
    }

    static String getId(Intent alarm) {
        Uri data = alarm.getData();
        return data != null && SCHEME.equals(data.getScheme()) ? data.getSchemeSpecificPart() : null;
    }

    // Opens the launch activity of the app directly, since Android 12 and later don't start an activity from a
    // receiver. CLEAR_TOP with SINGLE_TOP passes the intent to a running activity in onNewIntent. A plain launch intent
    // would only bring it to the front. The id is part of the data like for the alarms, and the explicit component
    // still resolves it
    private static PendingIntent createTapIntent(Context context, String id, String payload) {
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch == null) {
            return null;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.fromParts(SCHEME, id, null))
                .putExtra(MobileHost.NOTIFICATION_ID, id);
        if (payload != null) {
            launch.putExtra(MobileHost.NOTIFICATION_PAYLOAD, payload);
        }
        return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static int findSmallIcon(Context context) {
        int icon = context.getResources().getIdentifier(ICON, "drawable", context.getPackageName());
        if (icon != 0) {
            return icon;
        }
        if (!iconLogged) {
            iconLogged = true;
            Log.w(TAG, "the app has no monochrome drawable " + ICON + ", so its notifications show the app's icon, which Android draws as a white square");
        }
        return context.getApplicationInfo().icon;
    }

    private static SharedPreferences getStore(Context context) {
        return context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }

    // Splits the record of a single notification, see MobileNotifications.encode in the image
    private static String[] splitFields(String record) {
        String[] fields = new String[FIELDS];
        int at = 0;
        for (int i = 0; i < FIELDS; i++) {
            int colon = record.indexOf(':', at);
            int length = Integer.parseInt(record.substring(at, colon));
            if (length < 0) {
                at = colon + 1;
            } else {
                at = colon + 1 + length;
                fields[i] = record.substring(colon + 1, at);
            }
        }
        return fields;
    }

    private static native void nativeTapped(String id, String payload);

    private DalvikNotifications() {
    }

    // The fields of a record in their order
    private static final int ID = 0;
    private static final int TITLE = 1;
    private static final int BODY = 2;
    private static final int TIME = 3;
    private static final int PAYLOAD = 4;
    private static final int CHANNEL = 5;
    private static final int EXACT = 6;
    private static final int FIELDS = 7;

    private static final String TAG = "mobile-notifications";
    private static final String STORE = "us.hebi.mobile.notifications"; // preferences with the records by id
    private static final String SCHEME = "mobile-notification";
    private static final String DEFAULT_CHANNEL = "mobile_notifications";
    private static final String DEFAULT_CHANNEL_NAME = "Notifications";
    private static final String ICON = "mobile_notification_icon";
    private static final int NOTIFICATION = 1; // with the id as the tag
    private static boolean iconLogged; // main thread
    private static boolean armed; // the alarms of the store are set in this process, guarded by the class

}

package us.hebi.mobile.notifications.android;

import android.app.AlarmManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Shows the notification when an alarm of DalvikNotifications goes off. It also schedules the alarms again after a
 * restart, an update of the app, a change of the clock or the time zone, and a grant of exact alarms. After such a
 * grant the pending exact notifications show on time again. All of this works without the image. Declared in
 * notifications.xml.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikNotificationReceiver extends BroadcastReceiver {

    static final String ALARM = "us.hebi.mobile.notifications.ALARM";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ALARM.equals(action)) {
            String id = DalvikNotifications.getId(intent);
            if (id != null) {
                DalvikNotifications.show(context, id);
            }
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
            DalvikNotifications.rescheduleAll(context);
        }
    }

}

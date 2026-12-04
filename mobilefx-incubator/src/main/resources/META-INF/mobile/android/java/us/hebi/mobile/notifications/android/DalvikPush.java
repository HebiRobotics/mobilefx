package us.hebi.mobile.notifications.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailabilityLight;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.RemoteMessage;
import us.hebi.mobile.platform.android.MobileHost;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Firebase Cloud Messaging calls of MobilePush, called by the image through JNI (mobile_push.c). Also the file of
 * the messages that arrive while the image does not listen, filled by DalvikPushService. The file is in the
 * no-backup directory, so a restore on another phone does not deliver them again. Only an app that registers for push
 * messages has this class and firebase-messaging, which the module's metadata adds with it.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikPush {

    static boolean isAvailable(Context context) {
        return GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS;
    }

    // Answers with nativeToken on a thread of Firebase. The options are stored for a start of DalvikPushService
    // without the image
    static void register(Context context, String applicationId, String apiKey, String projectId, String senderId) {
        store(context).edit()
                .putString(APPLICATION_ID, applicationId)
                .putString(API_KEY, apiKey)
                .putString(PROJECT_ID, projectId)
                .putString(SENDER_ID, senderId)
                .apply();
        FirebaseMessaging messaging;
        try {
            initialize(context, applicationId, apiKey, projectId, senderId);
            messaging = FirebaseMessaging.getInstance();
            messaging.setAutoInitEnabled(true);
        } catch (RuntimeException e) {
            nativeToken(null, "Firebase did not start: " + e);
            return;
        }
        messaging.getToken().addOnCompleteListener(new OnCompleteListener<String>() {
            @Override
            public void onComplete(Task<String> token) {
                if (token.isSuccessful() && token.getResult() != null) {
                    nativeToken(token.getResult(), null);
                } else {
                    nativeToken(null, "Firebase did not hand out a token: " + token.getException());
                }
            }
        });
    }

    // Nothing before the first register, which starts Firebase
    static void unregister(Context context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            return;
        }
        FirebaseMessaging messaging = FirebaseMessaging.getInstance();
        messaging.setAutoInitEnabled(false);
        messaging.deleteToken();
    }

    // Kept for the process. The kept messages and the taps go to the image on this thread before this returns, and
    // later ones on Firebase's thread and the main thread
    static void listen(Context context) {
        List<String> records;
        synchronized (DalvikPush.class) {
            listening = true;
            records = recordsOf(readKept(context));
            deleteKept(context);
        }
        for (String record : records) {
            nativeMessage(record, false, false);
        }
        MobileHost.takePushTaps(new MobileHost.PushTaps() {
            @Override
            public void tapped(Bundle extras) {
                nativeMessage(recordOf(new RemoteMessage(extras)), true, false);
            }
        });
    }

    // Called by DalvikPushService on a thread of Firebase
    static void received(Context context, RemoteMessage message) {
        String record = recordOf(message);
        synchronized (DalvikPush.class) {
            if (!listening) {
                keep(context, record);
                return;
            }
        }
        nativeMessage(record, false, MobileHost.isVisible());
    }

    // Called by DalvikPushService on a thread of Firebase
    static void newToken(String token) {
        synchronized (DalvikPush.class) {
            if (!listening) {
                return;
            }
        }
        nativeToken(token, null);
    }

    // Called by DalvikPushService before Firebase passes it anything, in a process where the image may not have started
    static void initialize(Context context) {
        SharedPreferences store = store(context);
        String applicationId = store.getString(APPLICATION_ID, null);
        if (applicationId != null) {
            initialize(context, applicationId, store.getString(API_KEY, null), store.getString(PROJECT_ID, null),
                    store.getString(SENDER_ID, null));
        }
    }

    // The app's own default Firebase app, if it has one, stays
    private static void initialize(Context context, String applicationId, String apiKey, String projectId, String senderId) {
        synchronized (DalvikPush.class) {
            if (!FirebaseApp.getApps(context).isEmpty()) {
                return;
            }
            FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                    .setApplicationId(applicationId)
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                    .setGcmSenderId(senderId)
                    .build());
        }
    }

    // Under the class's lock. Beyond the limit, MobilePush.KEPT in the image, the oldest are dropped
    private static void keep(Context context, String record) {
        List<String> records = recordsOf(readKept(context));
        while (records.size() >= KEPT) {
            records.remove(0);
            Log.w(TAG, "dropped the oldest kept push message, the app keeps " + KEPT);
        }
        records.add(record);
        StringBuilder messages = new StringBuilder();
        for (String kept : records) {
            field(messages, kept);
        }
        // Staged next to the file and moved over it, so a process that dies while writing leaves the old file
        File file = keptFile(context);
        File staged = new File(file.getPath() + ".part");
        try (OutputStream out = new FileOutputStream(staged)) {
            out.write(messages.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.e(TAG, "could not keep a push message", e);
            return;
        }
        if (!staged.renameTo(file)) {
            Log.e(TAG, "could not keep a push message in " + file);
        }
    }

    // Under the class's lock: the kept records, each as a field, "" for none
    private static String readKept(Context context) {
        File file = keptFile(context);
        if (!file.exists()) {
            return "";
        }
        byte[] bytes = new byte[(int) file.length()];
        try (InputStream in = new FileInputStream(file)) {
            int read = 0;
            while (read < bytes.length) {
                int count = in.read(bytes, read, bytes.length - read);
                if (count < 0) {
                    break;
                }
                read += count;
            }
            return new String(bytes, 0, read, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.e(TAG, "could not read the kept push messages", e);
            return "";
        }
    }

    // Under the class's lock: the kept file's records, none for a file that cannot be read. keep then replaces it and
    // listen deletes it
    private static List<String> recordsOf(String kept) {
        List<String> records = new ArrayList<>();
        int[] at = {0};
        try {
            while (at[0] < kept.length()) {
                records.add(field(kept, at));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "dropped the kept push messages, which could not be read", e);
            records.clear();
        }
        return records;
    }

    private static void deleteKept(Context context) {
        File file = keptFile(context);
        if (file.exists() && !file.delete()) {
            Log.e(TAG, "could not delete " + file);
        }
    }

    private static File keptFile(Context context) {
        return new File(context.getNoBackupFilesDir(), KEPT_FILE);
    }

    // The image's record of a message, MobilePush.decode's: title, body, then the keys and values
    static String recordOf(RemoteMessage message) {
        StringBuilder record = new StringBuilder();
        RemoteMessage.Notification notification = message.getNotification();
        field(record, notification == null ? null : notification.getTitle());
        field(record, notification == null ? null : notification.getBody());
        for (Map.Entry<String, String> data : message.getData().entrySet()) {
            field(record, data.getKey());
            field(record, data.getValue());
        }
        return record.toString();
    }

    // The fields of MobileNotifications.encode in the image: the length in chars, a colon, and the chars, null as -1:
    private static void field(StringBuilder record, String value) {
        if (value == null) {
            record.append("-1:");
        } else {
            record.append(value.length()).append(':').append(value);
        }
    }

    private static String field(String record, int[] at) {
        int colon = record.indexOf(':', at[0]);
        int length = Integer.parseInt(record.substring(at[0], colon));
        if (length < 0) {
            at[0] = colon + 1;
            return null;
        }
        at[0] = colon + 1 + length;
        return record.substring(colon + 1, at[0]);
    }

    private static SharedPreferences store(Context context) {
        return context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }

    private static native void nativeToken(String token, String error);

    private static native void nativeMessage(String record, boolean tapped, boolean foreground);

    private DalvikPush() {
    }

    private static final String TAG = "mobile-push";
    private static final String STORE = "us.hebi.mobile.push"; // preferences with the options
    private static final String APPLICATION_ID = "applicationId";
    private static final String API_KEY = "apiKey";
    private static final String PROJECT_ID = "projectId";
    private static final String SENDER_ID = "senderId";
    private static final String KEPT_FILE = "us.hebi.mobile.push.messages"; // the records, each as a field
    private static final int KEPT = 100;
    private static boolean listening; // the image takes the messages, guarded by the class, for the process

}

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
 * The Firebase Cloud Messaging calls of MobilePush, called by the image through JNI (mobile_push.c).
 * <p>
 * This class also has the file with the messages that arrive in DalvikPushService while the image does not listen. The
 * file is in the no-backup directory, so a restore on another phone does not deliver the messages again.
 * <p>
 * Only apps that register for push messages include this class and firebase-messaging. The metadata of the module adds
 * both.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikPush {

    static boolean isAvailable(Context context) {
        return GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS;
    }

    // Answers with nativeToken on a thread of Firebase. The options are stored for the case that DalvikPushService
    // starts without the image
    static void register(Context context, String applicationId, String apiKey, String projectId, String senderId) {
        getStore(context).edit()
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

    // Does nothing before the first register, which starts Firebase
    static void unregister(Context context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            return;
        }
        FirebaseMessaging messaging = FirebaseMessaging.getInstance();
        messaging.setAutoInitEnabled(false);
        messaging.deleteToken();
    }

    // Called once per process. The kept messages and taps go to the image on this thread before this returns. Later
    // messages arrive on a thread of Firebase, and later taps on the main thread
    static void listen(Context context) {
        List<String> records;
        synchronized (DalvikPush.class) {
            listening = true;
            records = splitRecords(readKept(context));
            deleteKept(context);
        }
        for (String record : records) {
            nativeMessage(record, false, false);
        }
        MobileHost.setPushTapListener(new MobileHost.PushTapListener() {
            @Override
            public void onTap(Bundle extras) {
                nativeMessage(encodeRecord(new RemoteMessage(extras)), true, false);
            }
        });
    }

    // Called by DalvikPushService on a thread of Firebase
    static void deliverMessage(Context context, RemoteMessage message) {
        String record = encodeRecord(message);
        synchronized (DalvikPush.class) {
            if (!listening) {
                keep(context, record);
                return;
            }
        }
        nativeMessage(record, false, MobileHost.isVisible());
    }

    // Called by DalvikPushService on a thread of Firebase
    static void deliverToken(String token) {
        synchronized (DalvikPush.class) {
            if (!listening) {
                return;
            }
        }
        nativeToken(token, null);
    }

    // Called by DalvikPushService before Firebase passes anything to the service. The image may not have started in this
    // process
    static void initialize(Context context) {
        SharedPreferences store = getStore(context);
        String applicationId = store.getString(APPLICATION_ID, null);
        if (applicationId != null) {
            initialize(context, applicationId, store.getString(API_KEY, null), store.getString(PROJECT_ID, null),
                    store.getString(SENDER_ID, null));
        }
    }

    // Keeps the default Firebase app if the app already has one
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

    // Under the lock of the class. Drops the oldest messages beyond the limit, which matches MobilePush.KEPT in the
    // image
    private static void keep(Context context, String record) {
        List<String> records = splitRecords(readKept(context));
        while (records.size() >= KEPT) {
            records.remove(0);
            Log.w(TAG, "dropped the oldest kept push message, the app keeps " + KEPT);
        }
        records.add(record);
        StringBuilder messages = new StringBuilder();
        for (String kept : records) {
            appendField(messages, kept);
        }
        // written to a separate file and then moved, so the old file stays if the process dies while writing
        File file = getKeptFile(context);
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

    // Under the lock of the class. Returns the kept records as one field each, or "" if there are none
    private static String readKept(Context context) {
        File file = getKeptFile(context);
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

    // Under the lock of the class. Splits the content of the file into records. Returns none if it can't be read, and
    // the file then gets replaced by keep or deleted by listen
    private static List<String> splitRecords(String kept) {
        List<String> records = new ArrayList<>();
        int[] at = {0};
        try {
            while (at[0] < kept.length()) {
                records.add(readField(kept, at));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "dropped the kept push messages, which could not be read", e);
            records.clear();
        }
        return records;
    }

    private static void deleteKept(Context context) {
        File file = getKeptFile(context);
        if (file.exists() && !file.delete()) {
            Log.e(TAG, "could not delete " + file);
        }
    }

    private static File getKeptFile(Context context) {
        return new File(context.getNoBackupFilesDir(), KEPT_FILE);
    }

    // The record for MobilePush.decode in the image: the title, the body, and then the keys and values
    static String encodeRecord(RemoteMessage message) {
        StringBuilder record = new StringBuilder();
        RemoteMessage.Notification notification = message.getNotification();
        appendField(record, notification == null ? null : notification.getTitle());
        appendField(record, notification == null ? null : notification.getBody());
        for (Map.Entry<String, String> data : message.getData().entrySet()) {
            appendField(record, data.getKey());
            appendField(record, data.getValue());
        }
        return record.toString();
    }

    // The field format of FieldCodec in the image: the length in chars, a colon, and the chars. Null is -1:
    private static void appendField(StringBuilder record, String value) {
        if (value == null) {
            record.append("-1:");
        } else {
            record.append(value.length()).append(':').append(value);
        }
    }

    private static String readField(String record, int[] at) {
        int colon = record.indexOf(':', at[0]);
        int length = Integer.parseInt(record.substring(at[0], colon));
        if (length < 0) {
            at[0] = colon + 1;
            return null;
        }
        at[0] = colon + 1 + length;
        return record.substring(colon + 1, at[0]);
    }

    private static SharedPreferences getStore(Context context) {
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
    private static boolean listening; // whether the image takes the messages of this process, guarded by the class

}

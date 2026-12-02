package us.hebi.mobile.notifications.android;

import android.util.Log;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Gets MobilePush's messages and new tokens from Firebase, also in a process that Firebase started for a message
 * without the image, where DalvikPush keeps the messages until the image listens. Declared by push.xml
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikPushService extends FirebaseMessagingService {

    // Firebase needs its app before it hands over a new token, and the app's start did not make one without the
    // image. Damaged options would end the process for every message, so they are only logged
    @Override
    public void onCreate() {
        try {
            DalvikPush.initialize(this);
        } catch (RuntimeException e) {
            Log.e("mobile-push", "Firebase did not start", e);
        }
        super.onCreate();
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        DalvikPush.received(this, message);
    }

    @Override
    public void onNewToken(String token) {
        DalvikPush.newToken(token);
    }

}

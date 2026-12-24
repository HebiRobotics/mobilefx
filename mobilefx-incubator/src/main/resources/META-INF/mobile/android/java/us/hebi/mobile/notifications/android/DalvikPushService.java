package us.hebi.mobile.notifications.android;

import android.util.Log;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * Receives the messages and new tokens for MobilePush from Firebase. Firebase may start the process for a message
 * without the image. In that case DalvikPush keeps the message until the image listens. Declared in push.xml.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class DalvikPushService extends FirebaseMessagingService {

    // Firebase has to be initialized before it can pass on a new token, and without the image nothing else does it.
    // Exceptions are only logged, because damaged options would otherwise end the process on every message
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
        DalvikPush.deliverMessage(this, message);
    }

    @Override
    public void onNewToken(String token) {
        DalvikPush.deliverToken(token);
    }

}

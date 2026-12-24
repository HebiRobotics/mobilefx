package us.hebi.mobile.incubator.notifications;

import java.util.Objects;

/**
 * The address that a server needs to send push messages to the app on this phone
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class PushToken {

    /** Firebase Cloud Messaging, used on Android */
    public static final String FCM = "fcm";

    /** Apple Push Notification service, used on iOS */
    public static final String APNS = "apns";

    /**
     * @param provider the service that delivers the messages: FCM, APNS, or the name of another service
     * @param token    the address from the provider. For APNs this is the device token in lowercase hex.
     */
    public PushToken(String provider, String token) {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.token = Objects.requireNonNull(token, "token");
    }

    public String getProvider() {
        return provider;
    }

    public String getToken() {
        return token;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof PushToken)) {
            return false;
        }
        PushToken other = (PushToken) obj;
        return provider.equals(other.provider) && token.equals(other.token);
    }

    @Override
    public int hashCode() {
        return Objects.hash(provider, token);
    }

    @Override
    public String toString() {
        return "PushToken{provider=" + provider + ", token=" + token + "}";
    }

    private final String provider;
    private final String token;

}

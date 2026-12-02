package us.hebi.mobile.incubator.notifications;

import java.util.Objects;

/**
 * The address of the app on this phone that a server sends push messages to, through the service the provider names
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class PushToken {

    /** Firebase Cloud Messaging, Android's */
    public static final String FCM = "fcm";

    /** Apple Push Notification service, iOS's */
    public static final String APNS = "apns";

    /**
     * @param provider the service that delivers to the token, FCM, APNS or another one's name
     * @param token    the address as the provider hands it out, an APNs device token in lowercase hex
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

package us.hebi.mobile.incubator.notifications;

import java.util.Objects;

/**
 * A tap on one of the app's notifications that opened the app, see MobileNotifications.getLaunchTap
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class NotificationTap {

    /** The id of the tapped notification */
    public String getId() {
        return id;
    }

    /** The payload of the tapped notification, null for none */
    public String getPayload() {
        return payload;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof NotificationTap)) {
            return false;
        }
        NotificationTap other = (NotificationTap) obj;
        return Objects.equals(id, other.id) && Objects.equals(payload, other.payload);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, payload);
    }

    @Override
    public String toString() {
        return "NotificationTap{id=" + id + ", payload=" + payload + "}";
    }

    NotificationTap(String id, String payload) {
        this.id = id;
        this.payload = payload;
    }

    private final String id;
    private final String payload;

}

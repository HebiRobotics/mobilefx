package us.hebi.mobile.incubator.notifications;

import java.util.Map;
import java.util.Objects;

/**
 * A push message that reached the app, see MobilePush
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class PushMessage {

    /**
     * The key value pairs of the message. On iOS these are the top level keys of the payload except for aps, with all
     * values converted to strings.
     */
    public Map<String, String> getData() {
        return data;
    }

    /** The title of the notification in the message, null if there is none */
    public String getTitle() {
        return title;
    }

    /** The text of the notification in the message, null if there is none */
    public String getBody() {
        return body;
    }

    /** Whether the message arrived while the app was visible. Always false for a tapped message. */
    public boolean isForeground() {
        return foreground;
    }

    /** Whether the user opened the app by tapping on the notification that the system showed for the message */
    public boolean isTapped() {
        return tapped;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof PushMessage)) {
            return false;
        }
        PushMessage other = (PushMessage) obj;
        return data.equals(other.data) && Objects.equals(title, other.title) && Objects.equals(body, other.body)
                && foreground == other.foreground && tapped == other.tapped;
    }

    @Override
    public int hashCode() {
        return Objects.hash(data, title, body, foreground, tapped);
    }

    @Override
    public String toString() {
        return "PushMessage{data=" + data + ", title=" + title + ", body=" + body + ", foreground=" + foreground
                + ", tapped=" + tapped + "}";
    }

    PushMessage(Map<String, String> data, String title, String body, boolean foreground, boolean tapped) {
        this.data = Map.copyOf(data);
        this.title = title;
        this.body = body;
        this.foreground = foreground;
        this.tapped = tapped;
    }

    private final Map<String, String> data;
    private final String title;
    private final String body;
    private final boolean foreground;
    private final boolean tapped;

}

package us.hebi.mobile.incubator.notifications;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * A local notification shown by MobileNotifications at its time, made with {@link #builder()}
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public final class LocalNotification {

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        /**
         * Required. Identifies the notification for cancel and getPending. Scheduling another notification with the
         * same id replaces this one.
         */
        public Builder setId(String id) {
            this.id = id;
            return this;
        }

        public Builder setTitle(String title) {
            this.title = title;
            return this;
        }

        public Builder setBody(String body) {
            this.body = body;
            return this;
        }

        /**
         * When it shows, to the millisecond. A time in the past shows it at once. iOS shows it at the start of its
         * second, so up to a second early, and a notification less than a second ahead at once. Required
         */
        public Builder setTime(Instant time) {
            this.time = time;
            return this;
        }

        /** Optional text that a tap passes to the app. The default is null. */
        public Builder setPayload(String payload) {
            this.payload = payload;
            return this;
        }

        /**
         * The id of an Android channel from MobileNotifications.createChannel. Null uses the default channel. Ignored
         * on iOS.
         */
        public Builder setChannel(String channel) {
            this.channel = channel;
            return this;
        }

        /**
         * Shows it at its time also in Doze, if MobileNotifications.canScheduleExact() is true when it is scheduled.
         * Otherwise, and by default, Android may show it some minutes late. iOS always shows it on time
         */
        public Builder setExact(boolean exact) {
            this.exact = exact;
            return this;
        }

        /**
         * @throws IllegalArgumentException without an id or a time
         */
        public LocalNotification build() {
            if (id == null || id.isEmpty()) {
                throw new IllegalArgumentException("a notification needs an id");
            }
            if (time == null) {
                throw new IllegalArgumentException("notification " + id + " needs a time");
            }
            return new LocalNotification(id, title, body, time.truncatedTo(ChronoUnit.MILLIS), payload, channel, exact);
        }

        private Builder() {
        }

        private String id;
        private String title = "";
        private String body = "";
        private Instant time;
        private String payload;
        private String channel;
        private boolean exact;

    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public Instant getTime() {
        return time;
    }

    /** null for none */
    public String getPayload() {
        return payload;
    }

    /** null for the default channel */
    public String getChannel() {
        return channel;
    }

    public boolean isExact() {
        return exact;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof LocalNotification)) {
            return false;
        }
        LocalNotification other = (LocalNotification) obj;
        return id.equals(other.id) && title.equals(other.title) && body.equals(other.body) && time.equals(other.time)
                && Objects.equals(payload, other.payload) && Objects.equals(channel, other.channel) && exact == other.exact;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, title, body, time, payload, channel, exact);
    }

    @Override
    public String toString() {
        return "LocalNotification{id=" + id + ", title=" + title + ", body=" + body + ", time=" + time + ", payload=" + payload
                + ", channel=" + channel + ", exact=" + exact + "}";
    }

    // Also used by MobileNotifications.decode, which must not call Builder.setExact. The build adds the permission
    // SCHEDULE_EXACT_ALARM to every app that reaches Builder.setExact
    LocalNotification(String id, String title, String body, Instant time, String payload, String channel, boolean exact) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.body = body == null ? "" : body;
        this.time = time;
        this.payload = payload;
        this.channel = channel;
        this.exact = exact;
    }

    private final String id;
    private final String title;
    private final String body;
    private final Instant time;
    private final String payload;
    private final String channel;
    private final boolean exact;

}

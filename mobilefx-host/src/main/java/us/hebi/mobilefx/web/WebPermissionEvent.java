package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * A page asks for the camera, microphone, or location. The app answers with grant() or deny(), now or later.
 * <p>
 * Similar to android.webkit.PermissionRequest on Android and to the media capture decision of WKUIDelegate on iOS.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebPermissionEvent extends Event {

    /** The supertype of all web permission events */
    public static final EventType<WebPermissionEvent> ANY = new EventType<>(Event.ANY, "WEB_PERMISSION");

    /** The page asks for the permissions */
    public static final EventType<WebPermissionEvent> PERMISSION_REQUEST = new EventType<>(ANY, "PERMISSION_REQUEST");

    // the answer gets true for grant. Copies of the event share it
    WebPermissionEvent(Object source, EventType<WebPermissionEvent> type, String origin, Set<WebPermission> permissions, Consumer<Boolean> answer) {
        super(source, null, type);
        this.origin = origin;
        this.permissions = permissions;
        this.answer = answer;
    }

    /** The origin of the frame that asks, as scheme://host[:port] */
    public String getOrigin() {
        return origin;
    }

    /** What the page asks for, never empty */
    public Set<WebPermission> getPermissions() {
        return permissions;
    }

    /**
     * Grants all requested permissions. The user is first asked for the ones that the app does not have yet, and
     * refusing one of them denies the whole request. For the location, the approximate location is enough. Only the
     * first answer counts. FX thread only.
     */
    public void grant() {
        answer(true);
    }

    /** Denies the request. Only the first answer counts. FX thread only. */
    public void deny() {
        answer(false);
    }

    private void answer(boolean grant) {
        FxThread.checkThread();
        if (answered.compareAndSet(false, true)) {
            answer.accept(grant);
        }
    }

    @Override
    public String toString() {
        return String.format("WebPermissionEvent [source = %s, eventType = %s, origin = %s, permissions = %s]",
                getSource(), getEventType(), getOrigin(), getPermissions());
    }

    private final String origin;
    private final Set<WebPermission> permissions;
    private final transient Consumer<Boolean> answer;
    private final AtomicBoolean answered = new AtomicBoolean();

}

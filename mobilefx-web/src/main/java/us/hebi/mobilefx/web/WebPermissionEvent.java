package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;
import us.hebi.mobilefx.host.internal.FxThread;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * WebPermissionEvent: a page's request for the camera, microphone or location, after Android's
 * android.webkit.PermissionRequest and WKUIDelegate's media capture decision. The app answers it with grant() or
 * deny(), now or later
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebPermissionEvent extends Event {

    /** The supertype of all web permission events */
    public static final EventType<WebPermissionEvent> ANY = new EventType<>(Event.ANY, "WEB_PERMISSION");

    /** The page asks for the permissions */
    public static final EventType<WebPermissionEvent> PERMISSION_REQUEST = new EventType<>(ANY, "PERMISSION_REQUEST");

    // the answer gets true for grant, shared with copies of the event
    WebPermissionEvent(Object source, EventType<WebPermissionEvent> type, String origin, Set<WebPermission> permissions, Consumer<Boolean> answer) {
        super(source, null, type);
        this.origin = origin;
        this.permissions = permissions;
        this.answer = answer;
    }

    /** The scheme://host[:port] of the asking frame */
    public String getOrigin() {
        return origin;
    }

    /** What the page asks for, never empty */
    public Set<WebPermission> getPermissions() {
        return permissions;
    }

    /**
     * Grants all of them, after the user allowed what the app does not hold yet. A refusal of any denies the whole
     * request. FX thread only, the second answer does nothing
     */
    public void grant() {
        answer(true);
    }

    /** Denies the request, FX thread only, the second answer does nothing */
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

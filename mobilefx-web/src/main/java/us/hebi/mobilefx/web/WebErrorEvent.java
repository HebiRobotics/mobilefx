package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * WebErrorEvent: an error of a WebView, after JavaFX's WebErrorEvent. Departure from JavaFX: the types are
 * LOAD_FAILED, HTTP_ERROR and PROCESS_TERMINATED, and there is a url and a status code but no exception.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebErrorEvent extends Event {

    /** The supertype of all web error events */
    public static final EventType<WebErrorEvent> ANY = new EventType<>(Event.ANY, "WEB_ERROR");

    /** The main frame's load failed, the message is the platform's */
    public static final EventType<WebErrorEvent> LOAD_FAILED = new EventType<>(ANY, "LOAD_FAILED");

    /** The main frame's document came with an HTTP status of 400 or more */
    public static final EventType<WebErrorEvent> HTTP_ERROR = new EventType<>(ANY, "HTTP_ERROR");

    /** The web content process went away and took the page with it */
    public static final EventType<WebErrorEvent> PROCESS_TERMINATED = new EventType<>(ANY, "PROCESS_TERMINATED");

    public WebErrorEvent(Object source, EventType<WebErrorEvent> type, String message, String url, int statusCode) {
        super(source, null, type);
        this.message = message;
        this.url = url;
        this.statusCode = statusCode;
    }

    public String getMessage() {
        return message;
    }

    /** The document's url, the view's url for PROCESS_TERMINATED */
    public String getUrl() {
        return url;
    }

    /** The HTTP status, 0 unless HTTP_ERROR */
    public int getStatusCode() {
        return statusCode;
    }

    @Override
    public String toString() {
        return String.format("WebErrorEvent [source = %s, eventType = %s, message = %s, url = %s, statusCode = %d]",
                getSource(), getEventType(), getMessage(), getUrl(), getStatusCode());
    }

    private final String message;
    private final String url;
    private final int statusCode;

}

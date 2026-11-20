package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * WebEvent: an event of a WebEngine carrying a data item, after JavaFX's WebEvent. Departure from JavaFX: there is
 * only the ALERT type for now.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebEvent<T> extends Event {

    /** The supertype of all web events */
    public static final EventType<WebEvent> ANY = new EventType<>(Event.ANY, "WEB");

    /** The page called alert, the data is its message */
    public static final EventType<WebEvent> ALERT = new EventType<>(ANY, "WEB_ALERT");

    public WebEvent(Object source, EventType<WebEvent> type, T data) {
        super(source, null, type);
        this.data = data;
    }

    public T getData() {
        return data;
    }

    @Override
    public String toString() {
        return String.format("WebEvent [source = %s, eventType = %s, data = %s]", getSource(), getEventType(), getData());
    }

    private final T data;

}

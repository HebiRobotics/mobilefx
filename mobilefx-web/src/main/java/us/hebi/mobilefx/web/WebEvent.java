package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * WebEvent: an event of a WebView carrying a data item, after JavaFX's WebEvent. Departure from JavaFX: the types
 * are PAGE_STARTED, PAGE_FINISHED and the CONSOLE ones.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebEvent<T> extends Event {

    /** The supertype of all web events */
    public static final EventType<WebEvent> ANY = new EventType<>(Event.ANY, "WEB");

    /** A page started to load, the data is its url */
    public static final EventType<WebEvent> PAGE_STARTED = new EventType<>(ANY, "WEB_PAGE_STARTED");

    /** A page has loaded, the data is its url */
    public static final EventType<WebEvent> PAGE_FINISHED = new EventType<>(ANY, "WEB_PAGE_FINISHED");

    /** The page wrote to its console, one type per level, the data is the message */
    public static final EventType<WebEvent> CONSOLE = new EventType<>(ANY, "WEB_CONSOLE");
    public static final EventType<WebEvent> CONSOLE_LOG = new EventType<>(CONSOLE, "WEB_CONSOLE_LOG");
    public static final EventType<WebEvent> CONSOLE_DEBUG = new EventType<>(CONSOLE, "WEB_CONSOLE_DEBUG");
    public static final EventType<WebEvent> CONSOLE_INFO = new EventType<>(CONSOLE, "WEB_CONSOLE_INFO");
    public static final EventType<WebEvent> CONSOLE_WARNING = new EventType<>(CONSOLE, "WEB_CONSOLE_WARNING");
    public static final EventType<WebEvent> CONSOLE_ERROR = new EventType<>(CONSOLE, "WEB_CONSOLE_ERROR");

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

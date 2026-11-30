package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * WebConsoleEvent: a message the page of a WebView wrote to its console, one type per level.
 *
 * @author Florian Enner
 * @since 21 Nov 2026
 */
public final class WebConsoleEvent extends Event {

    /** The supertype of all web console events */
    public static final EventType<WebConsoleEvent> ANY = new EventType<>(Event.ANY, "WEB_CONSOLE");

    /** console.log, and console.info on Android */
    public static final EventType<WebConsoleEvent> LOG = new EventType<>(ANY, "LOG");

    /** console.debug */
    public static final EventType<WebConsoleEvent> DEBUG = new EventType<>(ANY, "DEBUG");

    /** console.info, on iOS only as Android reports it as LOG */
    public static final EventType<WebConsoleEvent> INFO = new EventType<>(ANY, "INFO");

    /** console.warn */
    public static final EventType<WebConsoleEvent> WARNING = new EventType<>(ANY, "WARNING");

    /** console.error and the page's uncaught errors */
    public static final EventType<WebConsoleEvent> ERROR = new EventType<>(ANY, "ERROR");

    WebConsoleEvent(Object source, EventType<WebConsoleEvent> type, String message) {
        super(source, null, type);
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return String.format("WebConsoleEvent [source = %s, eventType = %s, message = %s]",
                getSource(), getEventType(), getMessage());
    }

    private final String message;

}

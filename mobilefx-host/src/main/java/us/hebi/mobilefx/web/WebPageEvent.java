package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * A page of a WebView started to load (PAGE_STARTED) or has loaded (PAGE_FINISHED)
 *
 * @author Florian Enner
 * @since 21 Nov 2026
 */
public final class WebPageEvent extends Event {

    /** The supertype of all web page events */
    public static final EventType<WebPageEvent> ANY = new EventType<>(Event.ANY, "WEB_PAGE");

    /** A page started to load */
    public static final EventType<WebPageEvent> PAGE_STARTED = new EventType<>(ANY, "PAGE_STARTED");

    /** A page has loaded */
    public static final EventType<WebPageEvent> PAGE_FINISHED = new EventType<>(ANY, "PAGE_FINISHED");

    WebPageEvent(Object source, EventType<WebPageEvent> type, String url) {
        super(source, null, type);
        this.url = url;
    }

    public String getUrl() {
        return url;
    }

    @Override
    public String toString() {
        return String.format("WebPageEvent [source = %s, eventType = %s, url = %s]",
                getSource(), getEventType(), getUrl());
    }

    private final String url;

}

package us.hebi.mobilefx.web;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * WebScrollEvent: the page of a WebView scrolled, with its scroll offset in CSS pixels as the page's window.scrollX
 * and window.scrollY.
 *
 * @author Florian Enner
 * @since 21 Nov 2026
 */
public final class WebScrollEvent extends Event {

    /** The supertype of all web scroll events */
    public static final EventType<WebScrollEvent> ANY = new EventType<>(Event.ANY, "WEB_SCROLL");

    /** The page's scroll offset changed */
    public static final EventType<WebScrollEvent> SCROLL_CHANGED = new EventType<>(ANY, "SCROLL_CHANGED");

    WebScrollEvent(Object source, EventType<WebScrollEvent> type, double scrollX, double scrollY) {
        super(source, null, type);
        this.scrollX = scrollX;
        this.scrollY = scrollY;
    }

    /** The page's window.scrollX in CSS pixels */
    public double getScrollX() {
        return scrollX;
    }

    /** The page's window.scrollY in CSS pixels */
    public double getScrollY() {
        return scrollY;
    }

    @Override
    public String toString() {
        return String.format("WebScrollEvent [source = %s, eventType = %s, scrollX = %s, scrollY = %s]",
                getSource(), getEventType(), getScrollX(), getScrollY());
    }

    private final double scrollX;
    private final double scrollY;

}

package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * MapMarkerEvent: a tap on one of a MapView's markers or a step of its drag, after the drag moved its coordinate.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapMarkerEvent extends Event {

    /** The supertype of all marker events */
    public static final EventType<MapMarkerEvent> ANY = new EventType<>(Event.ANY, "MAP_MARKER");

    /** The user tapped the marker, which shows its info window or callout if it has a title */
    public static final EventType<MapMarkerEvent> MARKER_CLICKED = new EventType<>(ANY, "MARKER_CLICKED");

    /** The user picked the marker up for a drag */
    public static final EventType<MapMarkerEvent> MARKER_DRAG_STARTED = new EventType<>(ANY, "MARKER_DRAG_STARTED");

    /** The user dragged the marker, per frame while it moves */
    public static final EventType<MapMarkerEvent> MARKER_DRAG = new EventType<>(ANY, "MARKER_DRAG");

    /** The user put the marker down */
    public static final EventType<MapMarkerEvent> MARKER_DRAG_ENDED = new EventType<>(ANY, "MARKER_DRAG_ENDED");

    MapMarkerEvent(Object source, EventType<MapMarkerEvent> type, MapMarker marker) {
        super(source, null, type);
        this.marker = marker;
    }

    /** The marker the user tapped or dragged */
    public MapMarker getMarker() {
        return marker;
    }

    @Override
    public String toString() {
        return String.format("MapMarkerEvent [source = %s, eventType = %s, marker = %s]",
                getSource(), getEventType(), getMarker());
    }

    private final MapMarker marker;

}

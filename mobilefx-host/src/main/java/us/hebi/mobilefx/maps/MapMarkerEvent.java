package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * A tap on a marker of a MapView or a step of a marker drag. Drag events are fired after the coordinate of the marker
 * has changed.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapMarkerEvent extends Event {

    /** The supertype of all marker events */
    public static final EventType<MapMarkerEvent> ANY = new EventType<>(Event.ANY, "MAP_MARKER");

    /** The user tapped the marker. This opens the info window or callout if the marker has a title. */
    public static final EventType<MapMarkerEvent> MARKER_CLICKED = new EventType<>(ANY, "MARKER_CLICKED");

    /** The user picked up the marker to drag it */
    public static final EventType<MapMarkerEvent> MARKER_DRAG_STARTED = new EventType<>(ANY, "MARKER_DRAG_STARTED");

    /** The user dragged the marker. This is fired on every frame while the marker moves. */
    public static final EventType<MapMarkerEvent> MARKER_DRAG = new EventType<>(ANY, "MARKER_DRAG");

    /** The user dropped the marker */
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

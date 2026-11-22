package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * MapEvent: a tap or a long press on a MapView, with the point of the map under the finger.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapEvent extends Event {

    /** The supertype of all map events */
    public static final EventType<MapEvent> ANY = new EventType<>(Event.ANY, "MAP");

    /** The user tapped the map */
    public static final EventType<MapEvent> MAP_CLICKED = new EventType<>(ANY, "MAP_CLICKED");

    /** The user pressed the map for long, once as the press is recognized */
    public static final EventType<MapEvent> MAP_LONG_PRESSED = new EventType<>(ANY, "MAP_LONG_PRESSED");

    MapEvent(Object source, EventType<MapEvent> type, LatLng latLng) {
        super(source, null, type);
        this.latLng = latLng;
    }

    /** The point of the map under the finger */
    public LatLng getLatLng() {
        return latLng;
    }

    @Override
    public String toString() {
        return String.format("MapEvent [source = %s, eventType = %s, latLng = %s]",
                getSource(), getEventType(), getLatLng());
    }

    private final LatLng latLng;

}

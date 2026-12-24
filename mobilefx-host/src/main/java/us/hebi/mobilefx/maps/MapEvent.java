package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * A tap or a long press on a MapView. The event contains the point of the map under the finger.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapEvent extends Event {

    /** The supertype of all map events */
    public static final EventType<MapEvent> ANY = new EventType<>(Event.ANY, "MAP");

    /** The user tapped the map */
    public static final EventType<MapEvent> MAP_CLICKED = new EventType<>(ANY, "MAP_CLICKED");

    /** The user long-pressed the map. This is fired once when the press is recognized. */
    public static final EventType<MapEvent> MAP_LONG_PRESSED = new EventType<>(ANY, "MAP_LONG_PRESSED");

    MapEvent(Object source, EventType<MapEvent> type, LatLng coordinate) {
        super(source, null, type);
        this.coordinate = coordinate;
    }

    /** The point of the map under the finger */
    public LatLng getCoordinate() {
        return coordinate;
    }

    @Override
    public String toString() {
        return String.format("MapEvent [source = %s, eventType = %s, coordinate = %s]",
                getSource(), getEventType(), getCoordinate());
    }

    private final LatLng coordinate;

}

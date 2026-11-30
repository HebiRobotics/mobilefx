package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * MapCameraEvent: a move of a MapView's camera, one CAMERA_MOVE_STARTED, any number of CAMERA_MOVE and one
 * CAMERA_IDLE, with the camera the map shows.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapCameraEvent extends Event {

    /** The supertype of all camera events */
    public static final EventType<MapCameraEvent> ANY = new EventType<>(Event.ANY, "MAP_CAMERA");

    /** The camera started to move, by the user's gesture or by the app */
    public static final EventType<MapCameraEvent> CAMERA_MOVE_STARTED = new EventType<>(ANY, "CAMERA_MOVE_STARTED");

    /** The camera moved, per frame while it moves */
    public static final EventType<MapCameraEvent> CAMERA_MOVE = new EventType<>(ANY, "CAMERA_MOVE");

    /** The camera stopped */
    public static final EventType<MapCameraEvent> CAMERA_IDLE = new EventType<>(ANY, "CAMERA_IDLE");

    MapCameraEvent(Object source, EventType<MapCameraEvent> type, MapCamera camera, boolean gesture) {
        super(source, null, type);
        this.camera = camera;
        this.gesture = gesture;
    }

    /** The camera the map shows */
    public MapCamera getCamera() {
        return camera;
    }

    /** True for a move started by the user's gesture, false for one by the app and for the other types */
    public boolean isGesture() {
        return gesture;
    }

    @Override
    public String toString() {
        return String.format("MapCameraEvent [source = %s, eventType = %s, camera = %s, gesture = %s]",
                getSource(), getEventType(), getCamera(), isGesture());
    }

    private final MapCamera camera;
    private final boolean gesture;

}

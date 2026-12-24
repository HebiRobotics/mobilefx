package us.hebi.mobilefx.maps;

import javafx.event.Event;
import javafx.event.EventType;

/**
 * A movement of the camera of a MapView. Each movement fires one CAMERA_MOVE_STARTED, any number of CAMERA_MOVE, and
 * one CAMERA_IDLE. The events contain the camera that the map shows.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public final class MapCameraEvent extends Event {

    /** The supertype of all camera events */
    public static final EventType<MapCameraEvent> ANY = new EventType<>(Event.ANY, "MAP_CAMERA");

    /** The camera started to move, either by a gesture of the user or by the app */
    public static final EventType<MapCameraEvent> CAMERA_MOVE_STARTED = new EventType<>(ANY, "CAMERA_MOVE_STARTED");

    /** The camera moved. This is fired on every frame during a movement. */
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

    /** True if the user started the movement with a gesture. Always false for CAMERA_MOVE and CAMERA_IDLE. */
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

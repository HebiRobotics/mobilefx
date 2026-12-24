package us.hebi.mobilefx.maps;

import javafx.application.Platform;

import java.util.ArrayList;
import java.util.List;

/**
 * UnsentWrites holds a map's marker and shape changes on the FX thread and sends them once per burst.
 * An immediate write (icon, selection, snapshot) flushes the pending ones first.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
final class UnsentWrites {

    /** MapView's sends to the platform's view */
    interface Sender {
        boolean hasView();

        void sendMarker(MapMarker marker, int property);

        void sendShape(MapShape shape, boolean geometry, boolean style);
    }

    UnsentWrites(MapView map, Sender sender) {
        this.map = map;
        this.sender = sender;
    }

    void addMarkerChange(MapMarker marker, int property) {
        if (marker.unsent == 0) {
            markers.add(marker);
            schedule();
        }
        marker.unsent |= 1 << property;
    }

    void addShapeChange(MapShape shape, boolean geometry) {
        if (shape.unsent == 0) {
            shapes.add(shape);
            schedule();
        }
        shape.unsent |= geometry ? GEOMETRY : STYLE;
    }

    /** Sends the unsent changes now, or drops them without the platform's view */
    void flush() {
        boolean send = sender.hasView();
        try {
            for (int i = 0; i < markers.size(); i++) {
                MapMarker marker = markers.get(i);
                int unsent = marker.map == map ? marker.unsent : 0;
                if (unsent != 0) {
                    marker.unsent = 0;
                    for (int property = 0; send && unsent >>> property != 0; property++) {
                        if ((unsent & 1 << property) != 0) {
                            sender.sendMarker(marker, property);
                        }
                    }
                }
            }
            for (int i = 0; i < shapes.size(); i++) {
                MapShape shape = shapes.get(i);
                int unsent = shape.map == map ? shape.unsent : 0;
                if (unsent != 0) {
                    shape.unsent = 0;
                    if (send) {
                        sender.sendShape(shape, (unsent & GEOMETRY) != 0, (unsent & STYLE) != 0);
                    }
                }
            }
        } finally {
            for (int i = 0; i < markers.size(); i++) {
                if (markers.get(i).map == map) {
                    markers.get(i).unsent = 0;
                }
            }
            for (int i = 0; i < shapes.size(); i++) {
                if (shapes.get(i).map == map) {
                    shapes.get(i).unsent = 0;
                }
            }
            markers.clear();
            shapes.clear();
        }
    }

    private void schedule() {
        if (!scheduled) {
            scheduled = true;
            Platform.runLater(() -> {
                scheduled = false;
                flush();
            });
        }
    }

    static final int GEOMETRY = 1;
    static final int STYLE = 2;

    private final MapView map;
    private final Sender sender;
    private final List<MapMarker> markers = new ArrayList<>(); // by their first unsent change
    private final List<MapShape> shapes = new ArrayList<>();
    private boolean scheduled;

}

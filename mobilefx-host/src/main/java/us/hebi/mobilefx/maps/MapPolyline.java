package us.hebi.mobilefx.maps;

import javafx.beans.InvalidationListener;
import javafx.collections.ObservableList;

import java.util.Objects;

/**
 * A line through points of the map.
 * <p>
 * Similar to Polyline in Google Maps and MKPolyline in MapKit.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapPolyline extends MapShape {

    public MapPolyline() {
        super(MapView.SHAPE_POLYLINE, "map-polyline");
        points.addListener((InvalidationListener) observable -> notifyGeometryChanged());
    }

    /** The points of the line in order, like in the Polyline of JavaFX. Adding null throws a NullPointerException. */
    public final ObservableList<LatLng> getPoints() {
        return points;
    }

    private final ObservableList<LatLng> points = new CheckedList<>(point -> Objects.requireNonNull(point, "point"));

}

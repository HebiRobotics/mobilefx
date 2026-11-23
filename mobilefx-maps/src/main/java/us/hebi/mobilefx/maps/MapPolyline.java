package us.hebi.mobilefx.maps;

import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * MapPolyline as Google's Polyline and MapKit's MKPolyline: a line through points of the map.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapPolyline extends MapShape {

    public MapPolyline() {
        super(MapView.SHAPE_POLYLINE, "map-polyline");
        points.addListener((InvalidationListener) observable -> changed(true));
    }

    /** The points the line runs through in order, as JavaFX Polyline's */
    public final ObservableList<LatLng> getPoints() {
        return points;
    }

    private final ObservableList<LatLng> points = FXCollections.observableArrayList();

}

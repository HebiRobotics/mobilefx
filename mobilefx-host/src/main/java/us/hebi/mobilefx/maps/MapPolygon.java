package us.hebi.mobilefx.maps;

import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ObservableList;
import javafx.css.CssMetaData;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.Objects;

/**
 * A filled area of the map inside an outline, without its holes, Google's Polygon and MapKit's MKPolygon.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapPolygon extends MapShape {

    public MapPolygon() {
        super(MapView.SHAPE_POLYGON, "map-polygon");
        points.addListener((InvalidationListener) observable -> notifyGeometryChanged());
        holes.addListener((InvalidationListener) observable -> notifyGeometryChanged());
    }

    /** The points of the outline in order, closed from the last to the first. Adding null throws NullPointerException */
    public final ObservableList<LatLng> getPoints() {
        return points;
    }

    /**
     * The outlines of the holes, read when the list changes: a changed hole is set again. Adding null or a hole with a
     * null point throws NullPointerException
     */
    public final ObservableList<List<LatLng>> getHoles() {
        return holes;
    }

    public final Color getFill() {
        return fill.get();
    }

    public final void setFill(Color value) {
        fill.set(value);
    }

    /** The color of the area, -map-fill, transparent without a stylesheet, null for none */
    public final ObjectProperty<Color> fillProperty() {
        return fill;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return List.of(STROKE, STROKE_WIDTH, FILL);
    }

    private static final CssMetaData<Styleable, Color> FILL = createCssMetaData("-map-fill",
            StyleConverter.getColorConverter(), Color.TRANSPARENT, shape -> ((MapPolygon) shape).fill);

    private final ObservableList<LatLng> points = new CheckedList<>(point -> Objects.requireNonNull(point, "point"));
    private final ObservableList<List<LatLng>> holes = new CheckedList<>(hole -> {
        for (LatLng point : Objects.requireNonNull(hole, "hole")) {
            Objects.requireNonNull(point, "point");
        }
    });
    private final StyleableObjectProperty<Color> fill = createColorProperty("fill", FILL);

}

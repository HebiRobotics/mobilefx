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
 * A filled area of the map inside an outline, which can have holes.
 * <p>
 * Similar to Polygon in Google Maps and MKPolygon in MapKit.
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

    /**
     * The points of the outline in order. The last point connects to the first. Adding null throws a
     * NullPointerException.
     */
    public final ObservableList<LatLng> getPoints() {
        return points;
    }

    /**
     * The outlines of the holes. They are only read when this list changes, so a modified hole has to be set again.
     * Adding null or a hole with a null point throws a NullPointerException.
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

    /** The fill color (-map-fill), or null for no fill. The default without a stylesheet is transparent. */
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

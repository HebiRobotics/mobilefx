package us.hebi.mobilefx.maps;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.CssMetaData;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.Objects;

/**
 * A filled circle on the map.
 * <p>
 * Similar to Circle in Google Maps and MKCircle in MapKit.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapCircle extends MapShape {

    public MapCircle(LatLng center, double radius) {
        super(MapView.SHAPE_CIRCLE, "map-circle");
        this.center.set(Objects.requireNonNull(center, "center"));
        this.radius.set(radius);
    }

    public final LatLng getCenter() {
        return center.get();
    }

    public final void setCenter(LatLng value) {
        center.set(value);
    }

    /** The center of the circle. The value is required, so null leaves the native circle where it was. */
    public final ObjectProperty<LatLng> centerProperty() {
        return center;
    }

    public final double getRadius() {
        return radius.get();
    }

    public final void setRadius(double value) {
        radius.set(value);
    }

    /** The radius of the circle [m]. Negative and non-finite values are drawn as 0. */
    public final DoubleProperty radiusProperty() {
        return radius;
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
            StyleConverter.getColorConverter(), Color.TRANSPARENT, shape -> ((MapCircle) shape).fill);

    private final ObjectProperty<LatLng> center = new SimpleObjectProperty<>(this, "center") {
        @Override
        protected void invalidated() {
            if (get() != null) {
                notifyGeometryChanged();
            }
        }
    };
    private final DoubleProperty radius = new SimpleDoubleProperty(this, "radius") {
        @Override
        protected void invalidated() {
            notifyGeometryChanged();
        }
    };
    private final StyleableObjectProperty<Color> fill = createColorProperty("fill", FILL);

}

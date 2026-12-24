package us.hebi.mobilefx.maps;

import javafx.beans.binding.Bindings;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.Property;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.ObservableSet;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.function.Function;

/**
 * An outline on the map, Google's shapes and MapKit's overlays, drawn in the order of the shapes of one MapView at a
 * time. Its changes reach the platform's shape together, one runLater after the first change. CSS styles it as a child
 * of its map with -map-stroke, -map-stroke-width, and the polygon's and circle's -map-fill. By default it uses the
 * theme's primary color, with a translucent fill.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public abstract class MapShape implements Styleable {

    MapShape(int kind, String styleClass) {
        this.kind = kind;
        this.styleClass.add(styleClass);
        styleNode.idProperty().bind(cssId);
        styleNode.styleProperty().bind(style);
        Bindings.bindContent(styleNode.getStyleClass(), this.styleClass);
    }

    public final Color getStroke() {
        return stroke.get();
    }

    public final void setStroke(Color value) {
        stroke.set(value);
    }

    /** The color of the outline, -map-stroke, black without a stylesheet, null for none */
    public final ObjectProperty<Color> strokeProperty() {
        return stroke;
    }

    public final double getStrokeWidth() {
        return strokeWidth.get();
    }

    public final void setStrokeWidth(double value) {
        strokeWidth.set(value);
    }

    /**
     * The width of the outline [scene px], -map-stroke-width, 4 by default, a negative or non-finite value draws as 0
     */
    public final DoubleProperty strokeWidthProperty() {
        return strokeWidth;
    }

    @Override
    public final String getId() {
        return cssId.get();
    }

    public final void setId(String value) {
        cssId.set(value);
    }

    /** The id of the shape for CSS, as Node's */
    public final StringProperty idProperty() {
        return cssId;
    }

    @Override
    public final String getStyle() {
        return style.get();
    }

    public final void setStyle(String value) {
        style.set(value);
    }

    /** The inline CSS style of the shape, as Node's */
    public final StringProperty styleProperty() {
        return style;
    }

    /** The style classes of the shape, map-polyline, map-polygon or map-circle and the app's own */
    @Override
    public final ObservableList<String> getStyleClass() {
        return styleClass;
    }

    @Override
    public String getTypeSelector() {
        return getClass().getSimpleName();
    }

    @Override
    public Styleable getStyleableParent() {
        return map;
    }

    @Override
    public ObservableSet<PseudoClass> getPseudoClassStates() {
        return FXCollections.emptyObservableSet();
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return List.of(STROKE, STROKE_WIDTH);
    }

    // the map's change of the points while the shape is on it
    void notifyGeometryChanged() {
        if (map != null) {
            map.handleShapeChanged(this, true);
        }
    }

    // the map's change of the style while the shape is on it
    void notifyStyleChanged() {
        if (map != null) {
            map.handleShapeChanged(this, false);
        }
    }

    // the CSS metadata of a styleable property, which works for the shape and for its style node
    static <V> CssMetaData<Styleable, V> createCssMetaData(String property, StyleConverter<?, V> converter, V initialValue,
                                                      Function<MapShape, StyleableProperty<V>> styleableProperty) {
        return new CssMetaData<>(property, converter, initialValue) {
            @Override
            public boolean isSettable(Styleable styleable) {
                return !((Property<?>) getStyleableProperty(styleable)).isBound();
            }

            @Override
            public StyleableProperty<V> getStyleableProperty(Styleable styleable) {
                return styleableProperty.apply(styleable instanceof StyleNode node ? node.shape : (MapShape) styleable);
            }
        };
    }

    // A color that CSS can set unless the app did. Changes are sent to the native shape.
    final StyleableObjectProperty<Color> createColorProperty(String name, CssMetaData<Styleable, Color> cssMetaData) {
        return new StyleableObjectProperty<>(cssMetaData.getInitialValue(this)) {
            @Override
            protected void invalidated() {
                notifyStyleChanged();
            }

            @Override
            public Object getBean() {
                return MapShape.this;
            }

            @Override
            public String getName() {
                return name;
            }

            @Override
            public CssMetaData<? extends Styleable, Color> getCssMetaData() {
                return cssMetaData;
            }
        };
    }

    // the invisible node that CSS styles in the map's children in place of the shape, as TableColumn's and MenuItem's
    private static final class StyleNode extends Region {

        StyleNode(MapShape shape) {
            this.shape = shape;
            setVisible(false);
            setManaged(false);
            setMouseTransparent(true);
        }

        @Override
        public String getTypeSelector() {
            return shape.getTypeSelector();
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            return shape.getCssMetaData();
        }

        final MapShape shape;

    }

    static final CssMetaData<Styleable, Color> STROKE = createCssMetaData("-map-stroke",
            StyleConverter.getColorConverter(), Color.BLACK, shape -> shape.stroke);
    static final CssMetaData<Styleable, Number> STROKE_WIDTH = createCssMetaData("-map-stroke-width",
            StyleConverter.getSizeConverter(), 4, shape -> shape.strokeWidth);

    private final StyleableObjectProperty<Color> stroke = createColorProperty("stroke", STROKE);
    private final StyleableDoubleProperty strokeWidth = new StyleableDoubleProperty(4) {
        @Override
        protected void invalidated() {
            notifyStyleChanged();
        }

        @Override
        public Object getBean() {
            return MapShape.this;
        }

        @Override
        public String getName() {
            return "strokeWidth";
        }

        @Override
        public CssMetaData<? extends Styleable, Number> getCssMetaData() {
            return STROKE_WIDTH;
        }
    };
    private final StringProperty cssId = new SimpleStringProperty(this, "id");
    private final StringProperty style = new SimpleStringProperty(this, "style", "");
    private final ObservableList<String> styleClass = FXCollections.observableArrayList();

    final int kind; // MapView's SHAPE_POLYLINE to SHAPE_CIRCLE
    final Region styleNode = new StyleNode(this);

    // set by the map the shape is on, null and 0 off a map
    MapView map;
    int id;
    int unsent; // UnsentWrites' GEOMETRY and STYLE

}

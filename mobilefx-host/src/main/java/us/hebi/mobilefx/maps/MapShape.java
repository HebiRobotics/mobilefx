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
 * Base class for the lines and areas on a map. They are drawn in the order of {@link MapView#getShapes()}, and a shape
 * can only be on one MapView at a time. Changes are sent to the native shape together, in a runLater after the first
 * change.
 * <p>
 * In CSS, a shape is a child of the map with the properties -map-stroke and -map-stroke-width. Polygons and circles
 * also have -map-fill. The default style uses the primary color of the theme with a translucent fill.
 * <p>
 * Similar to the shapes in Google Maps and the overlays in MapKit.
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

    /** The color of the outline (-map-stroke), or null for no outline. The default without a stylesheet is black. */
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
     * The width of the outline [scene px] (-map-stroke-width), 4 by default. Negative and non-finite values are drawn
     * as 0.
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

    /** The CSS id of the shape, same as for a Node */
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

    /** The inline CSS style of the shape, same as for a Node */
    public final StringProperty styleProperty() {
        return style;
    }

    /** The style classes of the shape, by default map-polyline, map-polygon, or map-circle */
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

    // tells the map about changed points while the shape is on a map
    void notifyGeometryChanged() {
        if (map != null) {
            map.handleShapeChanged(this, true);
        }
    }

    // tells the map about a changed style while the shape is on a map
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

    // the invisible child of the map that CSS styles in place of the shape, similar to TableColumn and MenuItem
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

    final int kind; // SHAPE_POLYLINE to SHAPE_CIRCLE of MapView
    final Region styleNode = new StyleNode(this);

    // set by the map the shape is on, null and 0 off a map
    MapView map;
    int id;
    int unsent; // GEOMETRY and STYLE of UnsentWrites

}

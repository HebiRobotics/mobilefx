package us.hebi.mobilefx.maps;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Point2D;
import javafx.scene.image.Image;

import java.util.Objects;

/**
 * A pin at a point of the map that moves with the map, Google's Marker and MapKit's annotation. It is in the markers
 * of one MapView at a time. Its changes reach the platform's marker together, one runLater after the first change,
 * and a new icon at once.
 *
 * @author Florian Enner
 * @since 23 Nov 2026
 */
public class MapMarker {

    public MapMarker(LatLng coordinate) {
        this.coordinate.set(Objects.requireNonNull(coordinate, "coordinate"));
    }

    public final LatLng getCoordinate() {
        return coordinate.get();
    }

    public final void setCoordinate(LatLng value) {
        coordinate.set(value);
    }

    /** The point of the map the anchor sits on, required: a null leaves the platform's marker where it was */
    public final ObjectProperty<LatLng> coordinateProperty() {
        return coordinate;
    }

    public final String getTitle() {
        return title.get();
    }

    public final void setTitle(String value) {
        title.set(value);
    }

    /** The title of the marker's info window or callout, null by default for none */
    public final StringProperty titleProperty() {
        return title;
    }

    public final String getSnippet() {
        return snippet.get();
    }

    public final void setSnippet(String value) {
        snippet.set(value);
    }

    /** The text below the title, null by default for none */
    public final StringProperty snippetProperty() {
        return snippet;
    }

    public final Image getIcon() {
        return icon.get();
    }

    public final void setIcon(Image value) {
        icon.set(value);
    }

    /**
     * The image drawn instead of the platform's pin, iconScale image pixels per scene px, null by default for the pin.
     * An image that is not loaded yet shows the pin and keeps it: set the icon again once it has loaded
     */
    public final ObjectProperty<Image> iconProperty() {
        return icon;
    }

    public final double getIconScale() {
        return iconScale.get();
    }

    public final void setIconScale(double value) {
        iconScale.set(value);
    }

    /**
     * The icon's image pixels per scene px, 1 by default, a value not above 0 as 1: an image snapshotted at the
     * window's output scale shows at its size in scene px with every pixel
     */
    public final DoubleProperty iconScaleProperty() {
        return iconScale;
    }

    public final Point2D getAnchor() {
        return anchor.get();
    }

    public final void setAnchor(Point2D value) {
        anchor.set(value);
    }

    /**
     * The point of the icon on the coordinate, as fractions of its width and height, (0.5, 1) by default. Without an
     * icon, Google's pin moves by it, and MapKit's pin keeps its own
     */
    public final ObjectProperty<Point2D> anchorProperty() {
        return anchor;
    }

    public final boolean isDraggable() {
        return draggable.get();
    }

    public final void setDraggable(boolean value) {
        draggable.set(value);
    }

    /** Whether the user's long press picks the marker up to drag it, false by default */
    public final BooleanProperty draggableProperty() {
        return draggable;
    }

    public final boolean isVisible() {
        return visible.get();
    }

    public final void setVisible(boolean value) {
        visible.set(value);
    }

    /** Whether the map shows the marker, true by default */
    public final BooleanProperty visibleProperty() {
        return visible;
    }

    // tells the map about a changed property while the marker is on a map
    private void notifyMap(int property) {
        if (map != null) {
            map.handleMarkerChanged(this, property);
        }
    }

    private final ObjectProperty<LatLng> coordinate = new SimpleObjectProperty<>(this, "coordinate") {
        @Override
        protected void invalidated() {
            if (get() != null) {
                notifyMap(MapView.MARKER_COORDINATE);
            }
        }
    };
    private final StringProperty title = new SimpleStringProperty(this, "title") {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_TITLE);
        }
    };
    private final StringProperty snippet = new SimpleStringProperty(this, "snippet") {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_SNIPPET);
        }
    };
    private final ObjectProperty<Image> icon = new SimpleObjectProperty<>(this, "icon") {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_ICON);
        }
    };
    private final DoubleProperty iconScale = new SimpleDoubleProperty(this, "iconScale", 1) {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_ICON);
        }
    };
    private final ObjectProperty<Point2D> anchor = new SimpleObjectProperty<>(this, "anchor", BOTTOM_CENTER) {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_ANCHOR);
        }
    };
    private final BooleanProperty draggable = new SimpleBooleanProperty(this, "draggable") {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_DRAGGABLE);
        }
    };
    private final BooleanProperty visible = new SimpleBooleanProperty(this, "visible", true) {
        @Override
        protected void invalidated() {
            notifyMap(MapView.MARKER_VISIBLE);
        }
    };

    static final Point2D BOTTOM_CENTER = new Point2D(0.5, 1);

    // set by the map the marker is on, null and 0 off a map
    MapView map;
    int id;
    MapView.Icon nativeIcon; // null for the platform's pin
    int unsent; // the properties UnsentWrites holds, a bit each

}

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
 * A pin at a point of the map that moves with the map. A marker can only be on one MapView at a time.
 * <p>
 * Changes are sent to the native marker together, in a runLater after the first change. Only a new icon is sent right
 * away.
 * <p>
 * Similar to Marker in Google Maps and the annotations in MapKit.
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

    /**
     * The point of the map where the anchor is placed. The value is required, so null leaves the native marker where it
     * was.
     */
    public final ObjectProperty<LatLng> coordinateProperty() {
        return coordinate;
    }

    public final String getTitle() {
        return title.get();
    }

    public final void setTitle(String value) {
        title.set(value);
    }

    /** The title of the info window (Android) or callout (iOS). The default is null for no title. */
    public final StringProperty titleProperty() {
        return title;
    }

    public final String getSnippet() {
        return snippet.get();
    }

    public final void setSnippet(String value) {
        snippet.set(value);
    }

    /** The text below the title. The default is null for no text. */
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
     * The image that is drawn instead of the default pin. The default is null, which shows the pin. The size of the
     * image depends on {@link #iconScaleProperty()}.
     * <p>
     * The image has to be loaded already. Otherwise, the marker shows the pin until the icon is set again.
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
     * The number of image pixels per scene px, 1 by default. Values that are not above 0 count as 1. For example, an
     * image that was snapshotted at the output scale of the window keeps the original size and all pixels if this is
     * set to the same scale.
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
     * The point of the icon that is placed on the coordinate, as fractions of the width and height. The default is
     * (0.5, 1), which is the center of the bottom edge. Without an icon the anchor also applies to the default pin on
     * Android, but not on iOS.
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

    /** Whether the user can pick up the marker with a long press and drag it, false by default */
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
    MapView.Icon nativeIcon; // null for the default pin of the platform
    int unsent; // the changed properties that UnsentWrites still has to send, one bit each

}

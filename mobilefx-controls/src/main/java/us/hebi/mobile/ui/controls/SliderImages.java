package us.hebi.mobile.ui.controls;

import javafx.collections.MapChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Images at a Slider's ends as UISlider's minimumValueImage and maximumValueImage: a graphic before the track's
 * minimum end and one after its maximum end, e.g. a quiet and a loud speaker, with the track between them. They
 * sit in the style classes minimum-value-image and maximum-value-image, a tap on them does nothing. Compose's
 * Slider has none, Android shows the same graphics beside the track as a borrowed idiom.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class SliderImages {

    /**
     * The graphic before the minimum end of the track, the left or the bottom, e.g. an {@link Icon}'s node; null,
     * the default, for none
     */
    public static void setMinimumValueImage(Slider slider, Node image) {
        set(slider, MINIMUM, image);
    }

    public static Node getMinimumValueImage(Slider slider) {
        return get(slider, MINIMUM);
    }

    /**
     * The graphic after the maximum end of the track, the right or the top; null, the default, for none
     */
    public static void setMaximumValueImage(Slider slider, Node image) {
        set(slider, MAXIMUM, image);
    }

    public static Node getMaximumValueImage(Slider slider) {
        return get(slider, MAXIMUM);
    }

    private static void set(Slider slider, Object key, Node image) {
        if (image == null) {
            slider.getProperties().remove(key);
        } else {
            slider.getProperties().put(key, image);
        }
    }

    private static Node get(Slider slider, Object key) {
        return slider.getProperties().get(key) instanceof Node image ? image : null;
    }

    // the skin's, which hands over its children and lays the track out between the two
    SliderImages(Slider slider, ObservableList<Node> children) {
        this.slider = slider;
        this.children = children;
        minimum.getStyleClass().add("minimum-value-image");
        maximum.getStyleClass().add("maximum-value-image");
        for (StackPane holder : new StackPane[]{minimum, maximum}) {
            holder.setManaged(false);
        }
        update();
        slider.getProperties().addListener(onProperties);
    }

    void dispose() {
        slider.getProperties().removeListener(onProperties);
        minimum.getChildren().clear();
        maximum.getChildren().clear();
        children.removeAll(minimum, maximum);
    }

    // SliderSkin replaces its children when the tick marks come or go
    void addTo() {
        for (StackPane holder : new StackPane[]{minimum, maximum}) {
            if (!holder.getChildren().isEmpty() && !children.contains(holder)) {
                children.add(holder);
            }
        }
    }

    /**
     * Along the slider, before the track's minimum end and after its maximum end, with the theme's gap
     */
    double before() {
        return length(minimum);
    }

    double after() {
        return length(maximum);
    }

    // a size of SliderSkin's with the images along the slider or, across it, as large as the larger one
    double width(double width, double leftInset, double rightInset) {
        return horizontal() ? width + before() + after() : Math.max(width, leftInset + across() + rightInset);
    }

    double height(double height, double topInset, double bottomInset) {
        return horizontal() ? Math.max(height, topInset + across() + bottomInset) : height + before() + after();
    }

    private double across() {
        return Math.max(size(minimum, false), size(maximum, false));
    }

    // beside the track that SliderSkin placed, centered across it on its middle
    void place(Region track, double x, double y, double width, double height) {
        boolean horizontal = horizontal();
        double middle = horizontal ? track.getLayoutY() + track.getHeight() / 2 : track.getLayoutX() + track.getWidth() / 2;
        if (horizontal) {
            place(minimum, x, middle);
            place(maximum, x + width - length(maximum), middle);
        } else {
            place(minimum, y + height - length(minimum), middle);
            place(maximum, y, middle);
        }
    }

    private void place(StackPane holder, double along, double middle) {
        if (holder.getChildren().isEmpty()) {
            return;
        }
        boolean horizontal = horizontal();
        double length = length(holder);
        double across = size(holder, false);
        if (horizontal) {
            holder.resizeRelocate(holder.snapPositionX(along), holder.snapPositionY(middle - across / 2), length, across);
        } else {
            holder.resizeRelocate(holder.snapPositionX(middle - across / 2), holder.snapPositionY(along), across, length);
        }
    }

    private double length(StackPane holder) {
        return holder.getChildren().isEmpty() ? 0 : size(holder, true);
    }

    private double size(StackPane holder, boolean along) {
        if (holder.getChildren().isEmpty()) {
            return 0;
        }
        return along == horizontal() ? holder.snapSizeX(holder.prefWidth(-1)) : holder.snapSizeY(holder.prefHeight(-1));
    }

    private boolean horizontal() {
        return slider.getOrientation() == Orientation.HORIZONTAL;
    }

    private void update() {
        show(minimum, getMinimumValueImage(slider));
        show(maximum, getMaximumValueImage(slider));
        addTo();
        slider.requestLayout();
    }

    private void show(StackPane holder, Node image) {
        if (image == null) {
            holder.getChildren().clear();
            children.remove(holder);
        } else if (holder.getChildren().isEmpty() || holder.getChildren().get(0) != image) {
            holder.getChildren().setAll(image);
        }
    }

    private final Slider slider;
    private final ObservableList<Node> children;
    private final StackPane minimum = new StackPane();
    private final StackPane maximum = new StackPane();
    private final MapChangeListener<Object, Object> onProperties = change -> {
        if (change.getKey() == MINIMUM || change.getKey() == MAXIMUM) {
            update();
        }
    };

    private static final Object MINIMUM = new Object(); // in a slider's properties
    private static final Object MAXIMUM = new Object();

}

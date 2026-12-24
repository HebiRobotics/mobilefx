package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.chart.Axis;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.control.Slider;
import javafx.scene.layout.Region;

import java.util.List;

/**
 * Sizes and parts that several skins look up the same way
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class Skins {

    // The themes size the parts with min and max. The pref size alone would ignore both
    static double computeWidth(Region part) {
        return Math.max(part.minWidth(-1), Math.min(part.prefWidth(-1), part.maxWidth(-1)));
    }

    static double computeHeight(Region part) {
        return computeHeight(part, -1);
    }

    static double computeHeight(Region part, double width) {
        return Math.max(part.minHeight(width), Math.min(part.prefHeight(width), part.maxHeight(width)));
    }

    /**
     * The part with the style class, created by the stock skin that the skin extends
     */
    static Region findPart(SkinBase<?> skin, String styleClass) {
        for (Node child : skin.getChildren()) {
            if (child instanceof Region region && region.getStyleClass().contains(styleClass)) {
                return region;
            }
        }
        throw new IllegalStateException(skin.getClass().getSuperclass().getSimpleName() + " has no ." + styleClass);
    }

    /**
     * The bounds of the first background fill of the control. The themes can draw the fill smaller than the control,
     * such as the capsule of a UIButton inside the touch target. A control without a background returns its layout
     * bounds.
     *
     * @return in the local coordinates of the control
     */
    static Bounds getDrawnBounds(Region control) {
        var bounds = control.getLayoutBounds();
        var background = control.getBackground();
        if (background != null && !background.getFills().isEmpty()) {
            var insets = background.getFills().get(0).getInsets();
            bounds = new BoundingBox(bounds.getMinX() + insets.getLeft(), bounds.getMinY() + insets.getTop(),
                    bounds.getWidth() - insets.getLeft() - insets.getRight(), bounds.getHeight() - insets.getTop() - insets.getBottom());
        }
        return bounds;
    }

    /**
     * A placeholder for the CSS metadata of a skin property once the control has another skin. After a stylesheet
     * change JavaFX uses it to reset what the old skin got from CSS. The placeholder has no style origin, so nothing is
     * reset.
     */
    static <T> StyleableProperty<T> createDetachedProperty(CssMetaData<? extends Styleable, T> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData);
    }

    // the content is as wide as the viewport and only scrolls up and down
    static void setVerticalOnly(ScrollPane scroll) {
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    }

    /**
     * Caches the part while the theme gives it an effect, such as the shadows on iOS. Prism would otherwise render the
     * effect offscreen on every frame. Moving the part is a translation, which keeps the cache.
     */
    static void cacheWhileEffect(Node part) {
        part.effectProperty().subscribe(effect -> part.setCache(effect != null));
    }

    /**
     * Caches the tick mark axis of SliderSkin. On a phone the Paths of the tick marks are too large for the mask cache
     * of Prism, so they would be rasterized on every frame. Any change to the axis rebuilds the cache.
     */
    static void cacheTickAxis(List<Node> children) {
        for (Node child : children) {
            if (child instanceof Axis<?>) {
                child.setCache(true);
            }
        }
    }

    /**
     * Makes a drag of the thumb set the nearest tick on a slider that snaps to ticks. SliderSkin only snaps on the
     * release. A press snaps as well, and the drag follows the finger from the press as in SliderSkin.
     * <p>
     * Similar to Slider with steps in Compose and to Slider with a stepSize in Views.
     */
    static void snapDragsToTicks(Slider slider, Region thumb) {
        var press = thumb.getOnMousePressed();
        var drag = thumb.getOnMouseDragged();
        var grab = new ThumbGrab();
        thumb.setOnMousePressed(event -> {
            press.handle(event);
            grab.at = thumb.localToParent(event.getX(), event.getY());
            grab.fraction = (slider.getValue() - slider.getMin()) / (slider.getMax() - slider.getMin());
            if (slider.isSnapToTicks()) {
                slider.adjustValue(slider.getValue());
            }
        });
        thumb.setOnMouseDragged(event -> {
            if (!slider.isSnapToTicks() || grab.at == null) {
                drag.handle(event);
                return;
            }
            // the length of the track in SliderSkin, which is the content without the thumb
            var now = thumb.localToParent(event.getX(), event.getY());
            boolean horizontal = slider.getOrientation() == Orientation.HORIZONTAL;
            double moved = horizontal ? now.getX() - grab.at.getX() : grab.at.getY() - now.getY();
            double length = horizontal
                    ? slider.snapSizeX(slider.getWidth() - slider.snappedLeftInset() - slider.snappedRightInset()
                    - thumb.getWidth())
                    : slider.snapSizeY(slider.getHeight() - slider.snappedTopInset() - slider.snappedBottomInset()
                    - thumb.getHeight());
            if (length <= 0) {
                return;
            }
            double range = slider.getMax() - slider.getMin();
            slider.adjustValue(slider.getMin() + (grab.fraction + moved / length) * range);
        });
    }

    /**
     * Runs the layout of SliderSkin and puts the thumb at the minimum if the slider has no range. SliderSkin would put
     * the thumb at NaN. NaN is never equal to itself, so every layout pass would request another one. The thumb is
     * unmanaged in that case, so it does not take part in the layout of the slider.
     */
    static void layOutSlider(Slider slider, Region thumb, double x, double y, double height, Runnable layout) {
        boolean empty = !(slider.getMax() > slider.getMin());
        thumb.setManaged(!empty);
        layout.run();
        if (!empty) {
            return;
        }
        if (slider.getOrientation() == Orientation.HORIZONTAL) {
            thumb.setLayoutX(x);
        } else {
            thumb.setLayoutY(y + slider.snapSizeY(height - thumb.getHeight()));
        }
    }

    private static final class ThumbGrab {
        // where the press was in the slider, and the value at the press as a fraction of the range
        Point2D at;
        double fraction;
    }

    private Skins() {
    }

}

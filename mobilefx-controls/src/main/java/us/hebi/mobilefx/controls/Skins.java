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

    // the themes size the parts with min and max, which a pref size alone would ignore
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
     * The control's first background fill, drawn by the themes inside its bounds by the fill's insets, such as
     * UIButton's capsule in the touch target. The bounds of a control without a background.
     *
     * @return in the control's own coordinates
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
     * For the CSS metadata of a skin's property once the control has another skin. A stylesheet change still resets
     * through it what the old skin had from CSS. Without a style origin it resets nothing.
     */
    static <T> StyleableProperty<T> createDetachedProperty(CssMetaData<? extends Styleable, T> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData);
    }

    // at the width of its viewport, scrolling only up and down
    static void setVerticalOnly(ScrollPane scroll) {
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    }

    /**
     * Caches the part while the theme gives it an effect, such as iOS's shadows, which Prism would otherwise render
     * offscreen on every frame. Moving the part is a translation, which keeps the cache.
     */
    static void cacheWhileEffect(Node part) {
        part.effectProperty().subscribe(effect -> part.setCache(effect != null));
    }

    /**
     * Caches SliderSkin's tick mark axis, whose tick Paths outgrow Prism's mask cache on a phone's screen and would be
     * rasterized on every frame. Any change to the axis rebuilds the cache.
     */
    static void cacheTickAxis(List<Node> children) {
        for (Node child : children) {
            if (child instanceof Axis<?>) {
                child.setCache(true);
            }
        }
    }

    /**
     * Makes a drag of SliderSkin's thumb, on a slider that snaps to its ticks, set the nearest tick, as Compose's
     * Slider(steps) and Views' Slider with a stepSize do. SliderSkin's drag snaps only on the release. A press snaps as
     * well, and the drag follows the finger from the press as in SliderSkin.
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
            // SliderSkin's track length, the content less the thumb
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
     * Runs SliderSkin's layout and puts the thumb at the minimum of a slider without a range. SliderSkin puts it at
     * NaN, which differs from itself and asks the slider for another pass every pass. Such a thumb ignores the
     * slider's layout requests.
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
        // in the slider, and the value's fraction of the range there
        Point2D at;
        double fraction;
    }

    private Skins() {
    }

}

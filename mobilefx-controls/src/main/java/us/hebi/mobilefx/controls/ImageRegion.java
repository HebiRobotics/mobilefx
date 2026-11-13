package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.AccessibleRole;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ImageRegion as a UIImageView and Compose's Image: an image scaled to fill the region and cut around its middle, or
 * to fit inside it in the middle with the background around it ({@link ContentScale}), with the corners of the
 * region's background radius. It has no size of its own and takes the one its parent or its pref size gives it, e.g.
 * as an item of a Carousel or Pager. Until the image is loaded the background shows (-color-image-region-bg).
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ImageRegion extends Region {

    /**
     * Compose's ContentScale.Crop and ContentScale.Fit, UIKit's scaleAspectFill and scaleAspectFit
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ContentScale {CROP, FIT}

    public ImageRegion() {
        getStyleClass().add("image-region");
        setAccessibleRole(AccessibleRole.IMAGE_VIEW);
        fill.setManaged(false);
        fill.setVisible(false);
        getChildren().add(fill);
    }

    public ImageRegion(Image image) {
        this();
        setImage(image);
    }

    /**
     * The picture that fills the region, the background while it has no size, e.g. as it loads
     */
    public final ObjectProperty<Image> imageProperty() {
        return image;
    }

    public final Image getImage() {
        return image.get();
    }

    public final void setImage(Image value) {
        image.set(value);
    }

    /**
     * Whether the image fills the region and is cut or fits inside it, CROP by default
     */
    public final ObjectProperty<ContentScale> contentScaleProperty() {
        return contentScale;
    }

    public final ContentScale getContentScale() {
        return contentScale.get();
    }

    public final void setContentScale(ContentScale value) {
        contentScale.set(value);
    }

    // the rectangle that draws the image
    Rectangle fill() {
        return fill;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth() - snappedLeftInset() - snappedRightInset();
        double height = getHeight() - snappedTopInset() - snappedBottomInset();
        var picture = getImage();
        boolean shown = picture != null && picture.getWidth() > 0 && picture.getHeight() > 0 && width > 0 && height > 0;
        fill.setVisible(shown);
        if (!shown) {
            return;
        }
        boolean fit = getContentScale() == ContentScale.FIT;
        double scale = fit
                ? Math.min(width / picture.getWidth(), height / picture.getHeight())
                : Math.max(width / picture.getWidth(), height / picture.getHeight());
        double scaledWidth = picture.getWidth() * scale;
        double scaledHeight = picture.getHeight() * scale;
        // the image's own rectangle where it fits, as the pattern would repeat around it
        double fillWidth = fit ? scaledWidth : width;
        double fillHeight = fit ? scaledHeight : height;
        // around the middle, an alignment of type Pos would go here
        fill.relocate(snappedLeftInset() + (width - fillWidth) / 2, snappedTopInset() + (height - fillHeight) / 2);
        fill.setWidth(fillWidth);
        fill.setHeight(fillHeight);
        if (pattern == null || pattern.getImage() != picture || patternWidth != width || patternHeight != height) {
            pattern = new ImagePattern(picture, (fillWidth - scaledWidth) / 2, (fillHeight - scaledHeight) / 2, scaledWidth, scaledHeight, false);
            patternWidth = width;
            patternHeight = height;
            fill.setFill(pattern);
        }
        double radius = 0;
        var background = getBackground();
        if (background != null && !background.getFills().isEmpty()) {
            radius = background.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
        }
        double arc = 2 * Math.min(radius, Math.min(fillWidth, fillHeight) / 2);
        fill.setArcWidth(arc);
        fill.setArcHeight(arc);
    }

    private final Rectangle fill = new Rectangle();
    private ImagePattern pattern;
    private double patternWidth;
    private double patternHeight;
    private final InvalidationListener onSized = obs -> {
        pattern = null;
        requestLayout();
    };
    private final ObjectProperty<ContentScale> contentScale = new SimpleObjectProperty<>(this, "contentScale", ContentScale.CROP) {
        @Override
        protected void invalidated() {
            pattern = null;
            requestLayout();
        }
    };
    private final ObjectProperty<Image> image = new SimpleObjectProperty<>(this, "image") {
        private Image old;

        @Override
        protected void invalidated() {
            if (old != null) {
                old.widthProperty().removeListener(onSized);
            }
            old = get();
            if (old != null) {
                // an image that loads in the background has no size yet
                old.widthProperty().addListener(onSized);
            }
            requestLayout();
        }
    };

}

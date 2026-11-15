package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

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
        renderScale.addListener(onSized);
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
        double renderScale = this.renderScale.getValue().doubleValue();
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
        if (pattern == null || patternWidth != width || patternHeight != height) {
            pattern = new ImagePattern(scaled(picture, scaledWidth, scaledHeight, renderScale), (fillWidth - scaledWidth) / 2, (fillHeight - scaledHeight) / 2, scaledWidth, scaledHeight, false);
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

    // the picture at the pixels it is drawn with, which the pattern's texture would only sample, not average
    private static Image scaled(Image picture, double width, double height, double scale) {
        int pixelWidth = (int) Math.round(width * scale);
        int pixelHeight = (int) Math.round(height * scale);
        var reader = picture.getPixelReader();
        if (pixelWidth < 1 || pixelHeight < 1 || reader == null
                || pixelWidth >= picture.getWidth() || pixelHeight >= picture.getHeight()) {
            return picture;
        }
        var sizes = SCALED.computeIfAbsent(picture, key -> new LinkedHashMap<>(4, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Image> eldest) {
                return size() > 4;
            }
        });
        return sizes.computeIfAbsent((long) pixelWidth << 32 | pixelHeight, key -> {
            int sourceWidth = (int) picture.getWidth();
            int sourceHeight = (int) picture.getHeight();
            var format = PixelFormat.getIntArgbPreInstance();
            int[] source = new int[sourceWidth * sourceHeight];
            reader.getPixels(0, 0, sourceWidth, sourceHeight, format, source, 0, sourceWidth);
            int[] target = new int[pixelWidth * pixelHeight];
            for (int y = 0; y < pixelHeight; y++) {
                int y0 = y * sourceHeight / pixelHeight;
                int y1 = Math.max(y0 + 1, (y + 1) * sourceHeight / pixelHeight);
                for (int x = 0; x < pixelWidth; x++) {
                    int x0 = x * sourceWidth / pixelWidth;
                    int x1 = Math.max(x0 + 1, (x + 1) * sourceWidth / pixelWidth);
                    long a = 0, r = 0, g = 0, b = 0;
                    for (int sy = y0; sy < y1; sy++) {
                        for (int sx = x0; sx < x1; sx++) {
                            int argb = source[sy * sourceWidth + sx];
                            a += argb >>> 24;
                            r += (argb >> 16) & 0xFF;
                            g += (argb >> 8) & 0xFF;
                            b += argb & 0xFF;
                        }
                    }
                    int n = (x1 - x0) * (y1 - y0);
                    target[y * pixelWidth + x] = (int) (a / n) << 24 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                }
            }
            var image = new WritableImage(pixelWidth, pixelHeight);
            image.getPixelWriter().setPixels(0, 0, pixelWidth, pixelHeight, format, target, 0, pixelWidth);
            return image;
        });
    }

    // scaled pictures by their source and pixel size, shared by the regions that show one, kept while the source is
    private static final Map<Image, Map<Long, Image>> SCALED = new WeakHashMap<>();

    private final Rectangle fill = new Rectangle();
    private ImagePattern pattern;
    private double patternWidth;
    private double patternHeight;
    private final ObservableValue<Number> renderScale = sceneProperty().flatMap(Scene::windowProperty)
            .flatMap(Window::renderScaleXProperty).orElse(0);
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
            pattern = null;
            requestLayout();
        }
    };

}

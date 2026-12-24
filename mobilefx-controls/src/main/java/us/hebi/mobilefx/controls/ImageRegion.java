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

/**
 * Shows an image that either fills the region and gets cropped around the middle, or that fits inside with the
 * background around it ({@link ContentMode}). The corners follow the background radius of the region.
 * <p>
 * The region has no size by default, so the size has to come from the parent or from the pref size, e.g., as an item of
 * a Carousel or Pager. The background (-color-image-region-bg) shows until the image is loaded.
 * <p>
 * A larger image is averaged down to the device pixels, and the region keeps the last copy. An animation that changes
 * the size therefore computes a new copy for each size.
 * <p>
 * Similar to UIImageView in UIKit and Image in Compose.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ImageRegion extends Region {

    /**
     * How the image is scaled. CROP fills the region like scaleAspectFill in UIKit, and FIT shows the whole image like
     * scaleAspectFit. The name comes from contentMode in UIKit. Compose has ContentScale.
     */
    @Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
    public enum ContentMode {CROP, FIT}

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
     * The image to show. The background shows as long as the image has no size, e.g., while it is loading.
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
     * Whether the image fills the region and gets cropped, or fits inside. The default is CROP.
     */
    public final ObjectProperty<ContentMode> contentModeProperty() {
        return contentMode;
    }

    public final ContentMode getContentMode() {
        return contentMode.get();
    }

    public final void setContentMode(ContentMode value) {
        contentMode.set(value);
    }

    // the rectangle that draws the image
    Rectangle getFillRectangle() {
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
        boolean fit = getContentMode() == ContentMode.FIT;
        double scale = fit
                ? Math.min(width / picture.getWidth(), height / picture.getHeight())
                : Math.max(width / picture.getWidth(), height / picture.getHeight());
        double scaledWidth = picture.getWidth() * scale;
        double scaledHeight = picture.getHeight() * scale;
        if (fit) {
            // whole device pixels, so the image is not resampled along the side with the background around it
            scaledWidth = snapSizeX(scaledWidth);
            scaledHeight = snapSizeY(scaledHeight);
        }
        // the rectangle has the size of the image if it fits, because the pattern would otherwise repeat
        double fillWidth = fit ? scaledWidth : width;
        double fillHeight = fit ? scaledHeight : height;
        // Center the image
        fill.relocate(snapPositionX(snappedLeftInset() + (width - fillWidth) / 2),
                snapPositionY(snappedTopInset() + (height - fillHeight) / 2));
        fill.setWidth(fillWidth);
        fill.setHeight(fillHeight);
        if (pattern == null || patternWidth != width || patternHeight != height) {
            int pixelWidth = (int) Math.round(fillWidth * renderScale);
            int pixelHeight = (int) Math.round(fillHeight * renderScale);
            var copy = scaleImage(picture, fit ? picture.getWidth() : width / scale, fit ? picture.getHeight() : height / scale, pixelWidth, pixelHeight);
            pattern = copy == picture
                    ? new ImagePattern(picture, (fillWidth - scaledWidth) / 2, (fillHeight - scaledHeight) / 2, scaledWidth, scaledHeight, false)
                    : new ImagePattern(copy, 0, 0, fillWidth, fillHeight, false);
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

    // Scales the visible part of the image to the pixels of the fill. The texture of the pattern would only sample, not
    // average.
    private Image scaleImage(Image picture, double cropWidth, double cropHeight, int pixelWidth, int pixelHeight) {
        var reader = picture.getPixelReader();
        // a writable image may still change, and a copy would miss that
        if (pixelWidth < 1 || pixelHeight < 1 || reader == null || picture instanceof WritableImage
                || pixelWidth >= cropWidth || pixelHeight >= cropHeight) {
            return picture;
        }
        var crop = new Crop(cropWidth, cropHeight, pixelWidth, pixelHeight);
        if (!crop.equals(copyCrop)) {
            int sourceWidth = (int) picture.getWidth();
            int sourceHeight = (int) picture.getHeight();
            double cropX = (sourceWidth - cropWidth) / 2;
            double cropY = (sourceHeight - cropHeight) / 2;
            double rx = cropWidth / pixelWidth;
            double ry = cropHeight / pixelHeight;
            int left = Math.max(0, (int) Math.floor(cropX));
            int top = Math.max(0, (int) Math.floor(cropY));
            int right = Math.min(sourceWidth, (int) Math.ceil(cropX + cropWidth));
            int bottom = Math.min(sourceHeight, (int) Math.ceil(cropY + cropHeight));
            var format = PixelFormat.getIntArgbPreInstance();
            // the source rows of one target row at a time
            int[] band = new int[((int) Math.ceil(ry) + 2) * (right - left)];
            int[] target = new int[pixelWidth * pixelHeight];
            for (int y = 0; y < pixelHeight; y++) {
                double y0 = cropY + y * ry;
                double y1 = cropY + (y + 1) * ry;
                int bandTop = Math.max(top, (int) Math.floor(y0));
                int bandBottom = Math.min(bottom, (int) Math.ceil(y1));
                reader.getPixels(left, bandTop, right - left, bandBottom - bandTop, format, band, 0, right - left);
                for (int x = 0; x < pixelWidth; x++) {
                    double x0 = cropX + x * rx;
                    double x1 = cropX + (x + 1) * rx;
                    // the source pixels below the target pixel, where the ones at the edges are weighted by the covered
                    // part
                    double a = 0, r = 0, g = 0, b = 0, n = 0;
                    for (int sy = bandTop; sy < bandBottom; sy++) {
                        double wy = Math.min(sy + 1, y1) - Math.max(sy, y0);
                        for (int sx = Math.max(left, (int) Math.floor(x0)); sx < Math.min(right, Math.ceil(x1)); sx++) {
                            double w = wy * (Math.min(sx + 1, x1) - Math.max(sx, x0));
                            int argb = band[(sy - bandTop) * (right - left) + sx - left];
                            a += w * (argb >>> 24);
                            r += w * ((argb >> 16) & 0xFF);
                            g += w * ((argb >> 8) & 0xFF);
                            b += w * (argb & 0xFF);
                            n += w;
                        }
                    }
                    target[y * pixelWidth + x] = toChannel(a / n) << 24 | toChannel(r / n) << 16 | toChannel(g / n) << 8 | toChannel(b / n);
                }
            }
            copy = new WritableImage(pixelWidth, pixelHeight);
            copy.getPixelWriter().setPixels(0, 0, pixelWidth, pixelHeight, format, target, 0, pixelWidth);
            copyCrop = crop;
        }
        return copy;
    }

    private static int toChannel(double value) {
        return Math.clamp(Math.round(value), 0, 255);
    }

    // Whether the image has the final size or failed to load. The listeners can then be removed, so a shared image does
    // not keep the region in memory.
    private static boolean isLoaded(Image image) {
        return image.getWidth() > 0 || image.isError();
    }

    private void removeSizeListeners(Image image) {
        image.widthProperty().removeListener(onSized);
        image.errorProperty().removeListener(onSized);
    }

    // a centered crop of an image, scaled to a size in pixels
    private record Crop(double width, double height, int pixelWidth, int pixelHeight) {
    }

    private final Rectangle fill = new Rectangle();
    // The last copy of the image. It is kept while the region is removed and added again, e.g., on a page that the
    // Shell shows again.
    private WritableImage copy;
    private Crop copyCrop;
    private ImagePattern pattern;
    private double patternWidth;
    private double patternHeight;
    private final ObservableValue<Number> renderScale = sceneProperty().flatMap(Scene::windowProperty)
            .flatMap(Window::renderScaleXProperty).orElse(0);
    private final InvalidationListener onSized = obs -> {
        if (getImage() != null && isLoaded(getImage())) {
            removeSizeListeners(getImage());
        }
        pattern = null;
        requestLayout();
    };
    private final ObjectProperty<ContentMode> contentMode = new SimpleObjectProperty<>(this, "contentMode", ContentMode.CROP) {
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
                removeSizeListeners(old);
            }
            old = get();
            if (old != null && !isLoaded(old)) {
                // an image that loads in the background has no size yet
                old.widthProperty().addListener(onSized);
                old.errorProperty().addListener(onSized);
            }
            copy = null;
            copyCrop = null;
            pattern = null;
            requestLayout();
        }
    };

}

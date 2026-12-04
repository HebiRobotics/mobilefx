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
 * ImageRegion as a UIImageView. Compose has Image for the same purpose. An image is scaled to fill the region and cut
 * around its middle, or to fit inside it in the middle with the background around it ({@link ContentScale}). Its
 * corners follow the region's background radius. It has no size of its own and takes the one given by its parent or its
 * pref size, such as an item of a Carousel or Pager. Until the image is loaded the background shows
 * (-color-image-region-bg). A larger picture is averaged down to the device pixels it is drawn at, and the region keeps
 * its last copy. So a region whose size changes, such as in an animation, computes a new copy for each size.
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
     * The picture that fills the region. The background shows while it has no size, such as while it loads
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
     * Whether the image fills the region and is cut, or fits inside it. CROP by default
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
        if (fit) {
            // whole device pixels, so the side with the background around it is not resampled
            scaledWidth = snapSizeX(scaledWidth);
            scaledHeight = snapSizeY(scaledHeight);
        }
        // the image's own rectangle where it fits, since the pattern would repeat around it
        double fillWidth = fit ? scaledWidth : width;
        double fillHeight = fit ? scaledHeight : height;
        // around the middle, an alignment of type Pos would go here
        fill.relocate(snapPositionX(snappedLeftInset() + (width - fillWidth) / 2),
                snapPositionY(snappedTopInset() + (height - fillHeight) / 2));
        fill.setWidth(fillWidth);
        fill.setHeight(fillHeight);
        if (pattern == null || patternWidth != width || patternHeight != height) {
            int pixelWidth = (int) Math.round(fillWidth * renderScale);
            int pixelHeight = (int) Math.round(fillHeight * renderScale);
            var copy = scaled(picture, fit ? picture.getWidth() : width / scale, fit ? picture.getHeight() : height / scale, pixelWidth, pixelHeight);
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

    // the visible part of the picture at the fill's pixels. The pattern's texture would only sample, not average
    private Image scaled(Image picture, double cropWidth, double cropHeight, int pixelWidth, int pixelHeight) {
        var reader = picture.getPixelReader();
        // a writable one may still change, and a copy would miss that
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
                    // the source pixels the target pixel covers, those at its edges weighted by the part it covers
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
                    target[y * pixelWidth + x] = channel(a / n) << 24 | channel(r / n) << 16 | channel(g / n) << 8 | channel(b / n);
                }
            }
            copy = new WritableImage(pixelWidth, pixelHeight);
            copy.getPixelWriter().setPixels(0, 0, pixelWidth, pixelHeight, format, target, 0, pixelWidth);
            copyCrop = crop;
        }
        return copy;
    }

    private static int channel(double value) {
        return Math.clamp(Math.round(value), 0, 255);
    }

    // a loaded image keeps its size, so a shared one holds no reference to the region
    private static boolean isLoaded(Image image) {
        return image.getWidth() > 0 || image.isError();
    }

    private void unlisten(Image image) {
        image.widthProperty().removeListener(onSized);
        image.errorProperty().removeListener(onSized);
    }

    // a centered crop of a source at a pixel size
    private record Crop(double width, double height, int pixelWidth, int pixelHeight) {
    }

    private final Rectangle fill = new Rectangle();
    // the last copy of the image, kept while the region is taken out and put back, such as on a page the Shell shows
    // again
    private WritableImage copy;
    private Crop copyCrop;
    private ImagePattern pattern;
    private double patternWidth;
    private double patternHeight;
    private final ObservableValue<Number> renderScale = sceneProperty().flatMap(Scene::windowProperty)
            .flatMap(Window::renderScaleXProperty).orElse(0);
    private final InvalidationListener onSized = obs -> {
        if (getImage() != null && isLoaded(getImage())) {
            unlisten(getImage());
        }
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
                unlisten(old);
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

package us.hebi.mobile.ui.sampler;

import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.util.List;

/**
 * Photos for the photo viewer's page, painted in code so that the sampler carries no image files: a landscape, a
 * portrait, a panorama and a square, each a gradient of its own hue with a grid every 100 px and rings around its
 * middle, which show a zoom and a pan. Made once, on the FX thread.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class SamplePhotos {

    static List<Image> all() {
        if (photos == null) {
            photos = List.of(photo(1200, 900, 210), photo(900, 1200, 30), photo(1800, 600, 140), photo(1000, 1000, 300));
        }
        return photos;
    }

    private static Image photo(int width, int height, double hue) {
        int[] gradient = new int[SHADES];
        for (int i = 0; i < SHADES; i++) {
            double t = i / (SHADES - 1.0);
            gradient[i] = argb(Color.hsb(hue + 40 * t, 0.55, 0.35 + 0.5 * t));
        }
        int[] pixels = new int[width * height];
        double cx = width / 2.0;
        double cy = height / 2.0;
        double rings = Math.min(cx, cy);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int shade = (int) ((x + y) * (SHADES - 1L) / (width + height - 2));
                int pixel = gradient[shade];
                double distance = Math.hypot(x - cx, y - cy);
                if (x % GRID < LINE || y % GRID < LINE) {
                    pixel = gradient[Math.min(SHADES - 1, shade + SHADES / 3)];
                } else if (distance < rings && (int) (distance / RING) % 2 == 0) {
                    pixel = gradient[Math.max(0, shade - SHADES / 5)];
                }
                pixels[y * width + x] = pixel;
            }
        }
        var image = new WritableImage(width, height);
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        return image;
    }

    private static int argb(Color color) {
        return 0xFF000000 | (int) Math.round(color.getRed() * 255) << 16 | (int) Math.round(color.getGreen() * 255) << 8
                | (int) Math.round(color.getBlue() * 255);
    }

    private SamplePhotos() {
    }

    private static List<Image> photos;

    private static final int SHADES = 256;
    // [px] the grid's pitch and lines, the rings' width
    private static final int GRID = 100;
    private static final int LINE = 3;
    private static final double RING = 40;

}

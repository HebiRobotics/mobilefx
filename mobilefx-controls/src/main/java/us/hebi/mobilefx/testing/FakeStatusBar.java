package us.hebi.mobilefx.testing;

import javafx.application.ColorScheme;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.Circle;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Transform;
import us.hebi.mobilefx.controls.MobileOs;

/**
 * A status bar drawn into screenshots, which cannot capture the system's own: full signal and full Wi-Fi, on iOS 9:41
 * and a full battery around the Dynamic Island as on the iPhone 14 Pro, on Android 9:30 and a battery at 83 % as on a
 * Pixel with icons drawn after the Pixel's and Google Sans Flex. iOS's layout is the island iPhone's at any width,
 * moved up to the band's middle when the band is lower than the island's. The glyphs are paths, not the OS's font and
 * icons, so they look the same on every platform. FX thread.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public final class FakeStatusBar {

    /**
     * [pt] a transparent image of width x height points at the scale with only the bar's glyphs, dark on LIGHT and
     * white on DARK, for IOS and ANDROID
     */
    public static Image render(MobileOs os, ColorScheme scheme, double width, double height, double scale) {
        var glyphs = new Group();
        if (os == MobileOs.IOS) {
            addIos(glyphs, width, height, scheme == ColorScheme.DARK ? Color.WHITE : Color.BLACK);
        } else if (os == MobileOs.ANDROID) {
            addAndroid(glyphs, width, height, scheme);
        } else {
            throw new IllegalArgumentException("no status bar for " + os);
        }
        return snapshot(glyphs, width, height, scale);
    }

    /**
     * A copy of the shot with the bar drawn over its top points, e.g. the safe area's top
     */
    public static WritableImage drawOver(Image shot, MobileOs os, ColorScheme scheme, double top, double scale) {
        int width = (int) shot.getWidth();
        int height = (int) shot.getHeight();
        var result = new WritableImage(shot.getPixelReader(), width, height);
        if (Math.round(top * scale) < 1) {
            return result;
        }
        drawOver(result, render(os, scheme, width / scale, top, scale), 0);
        return result;
    }

    // [pt] the transparent snapshot of width x height points at the scale
    static Image snapshot(Group glyphs, double width, double height, double scale) {
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        params.setTransform(Transform.scale(scale, scale));
        params.setViewport(new Rectangle2D(0, 0, Math.round(width * scale), Math.round(height * scale)));
        return glyphs.snapshot(params, null);
    }

    // the glyphs over the image from its row top down
    static void drawOver(WritableImage image, Image glyphs, int top) {
        var pixels = glyphs.getPixelReader();
        var below = image.getPixelReader();
        var writer = image.getPixelWriter();
        int rows = Math.min((int) image.getHeight() - top, (int) glyphs.getHeight());
        int columns = Math.min((int) image.getWidth(), (int) glyphs.getWidth());
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                int argb = pixels.getArgb(x, y);
                if (argb >>> 24 != 0) {
                    writer.setArgb(x, top + y, sourceOver(argb, below.getArgb(x, top + y)));
                }
            }
        }
    }

    // non-premultiplied ARGB
    private static int sourceOver(int src, int dst) {
        double srcAlpha = (src >>> 24) / 255.0;
        double dstAlpha = (dst >>> 24) / 255.0;
        double alpha = srcAlpha + dstAlpha * (1 - srcAlpha);
        int argb = (int) Math.round(alpha * 255) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            double s = (src >> shift & 0xFF) * srcAlpha;
            double d = (dst >> shift & 0xFF) * dstAlpha * (1 - srcAlpha);
            argb |= (int) Math.round((s + d) / alpha) << shift;
        }
        return argb;
    }

    // [pt] measured on the iPhone 14 Pro simulator, iOS 27, demo mode, the island width from platform knowledge. A lower
    // band centers the row on the battery's middle at 28.67
    private static void addIos(Group bar, double width, double height, Color color) {
        var glyphs = new Group();
        glyphs.getTransforms().add(Transform.translate(0, Math.min(0, height / 2 - 28.67)));
        bar.getChildren().add(glyphs);
        double ear = (width - IOS_ISLAND_WIDTH) / 2;
        glyphs.getChildren().add(clock(ear / 2 + 4.33, 35.17, color));
        double icons = width - ear / 2 - 5.58;
        double[] heights = {6.33, 8.67, 11, 13.67};
        for (int i = 0; i < heights.length; i++) {
            var signal = new Rectangle(icons - 42.5 + i * 5.67, 36.17 - heights[i], 3.33, heights[i]);
            signal.setArcWidth(2.33);
            signal.setArcHeight(2.33);
            glyphs.getChildren().add(fill(signal, color));
        }
        double wifi = icons - 4.5;
        glyphs.getChildren().addAll(
                fan(wifi, 36.33, 0, 4.4, color),
                fan(wifi, 36.33, 6.5, 9.33, color),
                fan(wifi, 36.33, 11.5, 14.33, color));
        var body = new Rectangle(icons + 13.5, 21.83, 26.67, 13.67);
        body.setArcWidth(8.67);
        body.setArcHeight(8.67);
        var terminal = new SVGPath();
        terminal.setContent("M0,0 H0.5 A1.5,1.5 0 0,1 2,1.5 V3.17 A1.5,1.5 0 0,1 0.5,4.67 H0 Z");
        terminal.setLayoutX(icons + 40.5);
        terminal.setLayoutY(26.33);
        terminal.setOpacity(0.4);
        glyphs.getChildren().addAll(fill(body, color), fill(terminal, color));
    }

    // [dp] the sizes and gaps of AOSP's SystemUI at android-16.0.0_r4 with the Pixel's new icons, everything centered
    // in the band, the gaps as status_bar.xml and system_icons.xml, sp as dp. The clock's ink height and the insets
    // from the edges are measured on Google's Pixel images
    private static void addAndroid(Group glyphs, double width, double height, ColorScheme scheme) {
        var color = scheme == ColorScheme.DARK ? Color.WHITE : ANDROID_DARK_ICONS;
        double center = height / 2;
        double battery = width - 35 - 20.6;
        double wifi = battery - 3 - 3 - 16.21;
        double mobile = wifi - 3 - 3 - 17;
        var clock = fill(new SVGPath(), color);
        clock.setContent(ANDROID_CLOCK);
        clock.getTransforms().add(Transform.translate(34, center - 10.8 / 2));
        glyphs.getChildren().add(clock);
        // 17 x 12, four bars 2.66 wide at a 4.78 pitch
        double[] heights = {5, 7.5, 10, 12};
        for (int i = 0; i < heights.length; i++) {
            var signal = new Rectangle(mobile + i * 4.5 * 17 / 16, center + 6 - heights[i], 2.5 * 17 / 16, heights[i]);
            signal.setArcWidth(2.5 * 17 / 16);
            signal.setArcHeight(2.5);
            glyphs.getChildren().add(fill(signal, color));
        }
        // 16.21 x 12, a dot and two arcs around an apex 0.5 below the icon
        double apex = center + 5.5;
        glyphs.getChildren().addAll(
                fan(wifi + 16.21 / 2, apex, 0, 2.5, color),
                fan(wifi + 16.21 / 2, apex, 4.5, 7, color),
                fan(wifi + 16.21 / 2, apex, 9, 11.5, color),
                androidBattery(battery, center - 6, color));
    }

    // 24 x 14 scaled to 20.6 x 12 without the percent, the cap on the right as on the Pixel, the pill solid to the
    // level as AOSP's BatteryFillDrawable clips it, the rest of the pill and the cap dimmed
    private static Group androidBattery(double x, double y, Color color) {
        var pill = new Rectangle(22, 14);
        pill.setArcWidth(7);
        pill.setArcHeight(7);
        var cap = new SVGPath();
        cap.setContent("M22.5,3 H23 A1,1 0 0,1 24,4 V10 A1,1 0 0,1 23,11 H22.5 Z");
        var level = new Rectangle(1.5 + 19 * ANDROID_BATTERY_LEVEL, 14);
        var empty = fill(Shape.union(Shape.subtract(pill, level), cap), color);
        empty.setOpacity(0.45);
        var battery = new Group(fill(Shape.intersect(pill, level), color), empty);
        battery.getTransforms().addAll(Transform.translate(x, y), Transform.scale(20.6 / 24, 12 / 14.0));
        return battery;
    }

    // "9:41" in our own digits at SF Pro's size and stroke as measured on the simulator, the ink centered on x and
    // standing on the baseline: thinner horizontals than stems as in SF
    private static Group clock(double x, double baseline, Color color) {
        var bowl = new SVGPath();
        bowl.setContent("M-16.48,-8.67 A4.67,4.33 0 1,1 -7.14,-8.67 A4.67,4.33 0 1,1 -16.48,-8.67 Z"
                + " M-14.23,-8.57 A2.42,2.58 0 1,1 -9.39,-8.57 A2.42,2.58 0 1,1 -14.23,-8.57 Z");
        bowl.setFillRule(FillRule.EVEN_ODD);
        var tail = new SVGPath();
        tail.setContent("M-8.14,-8.67 L-8.14,-5.17 C-8.14,-2.17 -9.64,-0.67 -11.97,-0.67"
                + " C-13.47,-0.67 -14.64,-1.34 -15.14,-2.51");
        tail.setFill(null);
        tail.setStroke(color);
        tail.setStrokeWidth(2);
        tail.setStrokeLineCap(StrokeLineCap.BUTT);
        var four = new SVGPath();
        four.setContent("M5.1,-12.67 L8.1,-12.67 L8.1,-4.2 L9.76,-4.2 L9.76,-2.35 L8.1,-2.35 L8.1,0 L5.97,0"
                + " L5.97,-2.35 L-0.07,-2.35 L-0.07,-4.2 Z M5.97,-11.27 L5.97,-4.2 L2.03,-4.2 Z");
        four.setFillRule(FillRule.EVEN_ODD);
        var one = new SVGPath();
        one.setContent("M13.97,-12.67 L16.47,-12.67 L16.47,0 L14.21,0 L14.21,-10.33 L11.14,-8.17 L11.14,-10.33 Z");
        var clock = new Group(fill(bowl, color), tail, fill(new Circle(-3.77, -9.62, 1.37), color),
                fill(new Circle(-3.77, -3.07, 1.37), color), fill(four, color), fill(one, color));
        clock.getTransforms().add(Transform.translate(x, baseline));
        return clock;
    }

    // a 90 degree slice of a ring around the apex, a pie slice without an inner radius, its corners rounded
    private static Path fan(double x, double apex, double inner, double outer, Color color) {
        double round = 0.5;
        double half = Math.toRadians(45);
        double r = outer - round;
        double angle = half - Math.asin(round / r);
        var path = new Path(new MoveTo(x - r * Math.sin(angle), apex - r * Math.cos(angle)),
                new ArcTo(r, r, 0, x + r * Math.sin(angle), apex - r * Math.cos(angle), false, true));
        if (inner == 0) {
            path.getElements().add(new LineTo(x, apex - round * Math.sqrt(2)));
        } else {
            r = inner + round;
            angle = half - Math.asin(round / r);
            path.getElements().addAll(new LineTo(x + r * Math.sin(angle), apex - r * Math.cos(angle)),
                    new ArcTo(r, r, 0, x - r * Math.sin(angle), apex - r * Math.cos(angle), false, false));
        }
        path.getElements().add(new ClosePath());
        path.setStroke(color);
        path.setStrokeWidth(2 * round);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        return fill(path, color);
    }

    private static <T extends Shape> T fill(T shape, Color color) {
        shape.setFill(color);
        return shape;
    }

    private static final double IOS_ISLAND_WIDTH = 126;
    // measured on Google's Pixel 9 Pro images
    private static final double ANDROID_BATTERY_LEVEL = 0.83;
    // black with the new status bar icons, as DarkIconDispatcherImpl tints them
    private static final Color ANDROID_DARK_ICONS = Color.BLACK;

    // "9:30" as the Pixel draws it, 29.35 x 10.8, traced from Google Sans Flex at wght 600, wdth 100 and opsz 14
    private static final String ANDROID_CLOCK = "M3.79,0.01Q5.48,0.01 6.53,1.02Q7.57,2.02 7.57,3.61Q7.57,4.51 7.15,5.4"
            + "Q6.74,6.29 5.79,7.44L3.11,10.8L1.63,9.68L3.97,6.83L3.95,6.8Q3.76,6.87 3.52,6.91Q3.28,6.96 3.02,6.96"
            + "Q1.72,6.96 0.86,6.04Q0,5.13 0,3.66Q0,2.09 1.06,1.05Q2.13,0.01 3.79,0.01ZM3.78,1.74Q2.97,1.74 2.46,2.25"
            + "Q1.95,2.77 1.95,3.6Q1.95,4.42 2.46,4.93Q2.97,5.44 3.78,5.44Q4.6,5.44 5.11,4.94Q5.63,4.43 5.63,3.6"
            + "Q5.63,2.77 5.11,2.26Q4.58,1.74 3.78,1.74Z"
            + " M10.11,4Q9.59,4 9.22,3.64Q8.86,3.28 8.86,2.75Q8.86,2.23 9.22,1.87Q9.59,1.51 10.11,1.51"
            + "Q10.64,1.51 11.01,1.87Q11.37,2.23 11.37,2.75Q11.37,3.28 11.01,3.64Q10.64,4 10.11,4ZM10.11,9.13"
            + "Q9.59,9.13 9.22,8.77Q8.86,8.41 8.86,7.88Q8.86,7.36 9.22,7Q9.59,6.64 10.11,6.64Q10.64,6.64 11.01,7.01"
            + "Q11.37,7.37 11.37,7.88Q11.37,8.41 11.01,8.77Q10.64,9.13 10.11,9.13Z"
            + " M16.1,10.65Q15.14,10.65 14.48,10.37Q13.81,10.09 13.34,9.58Q12.87,9.07 12.46,7.98L14.13,7.38"
            + "Q14.4,8.04 14.65,8.33Q14.9,8.63 15.23,8.79Q15.57,8.95 16.07,8.95Q16.85,8.95 17.34,8.51"
            + "Q17.82,8.07 17.82,7.41Q17.82,6.7 17.35,6.3Q16.87,5.9 16.04,5.9H15.11V4.39H15.94Q16.65,4.39 17.07,4.03"
            + "Q17.5,3.67 17.5,3Q17.5,2.41 17.09,2.05Q16.69,1.69 16.01,1.69Q15.6,1.69 15.31,1.82Q15.02,1.95 14.8,2.18"
            + "Q14.58,2.41 14.29,2.97L12.74,2.23Q13.23,1.29 13.69,0.87Q14.15,0.45 14.74,0.23Q15.33,0 16.15,0"
            + "Q17.69,0 18.55,0.77Q19.41,1.54 19.41,2.73Q19.41,3.58 18.99,4.14Q18.58,4.71 17.82,4.97V5.02"
            + "Q18.75,5.26 19.27,5.91Q19.79,6.56 19.79,7.55Q19.79,8.88 18.79,9.77Q17.8,10.65 16.1,10.65Z"
            + " M25.17,10.65Q23.28,10.65 22.15,9.19Q21.01,7.72 21.01,5.32Q21.01,2.92 22.15,1.46Q23.28,0 25.17,0"
            + "Q27.07,0 28.21,1.46Q29.35,2.92 29.35,5.32Q29.35,7.72 28.21,9.19Q27.07,10.65 25.17,10.65ZM25.18,8.82"
            + "Q26.26,8.82 26.82,7.88Q27.38,6.94 27.38,5.32Q27.38,3.7 26.82,2.77Q26.26,1.83 25.18,1.83"
            + "Q24.1,1.83 23.54,2.77Q22.98,3.7 22.98,5.32Q22.98,6.94 23.54,7.88Q24.1,8.82 25.18,8.82Z";

    private FakeStatusBar() {
    }

}

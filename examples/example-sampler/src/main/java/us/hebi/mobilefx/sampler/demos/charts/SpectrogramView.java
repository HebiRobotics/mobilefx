package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.ui.geometry.Side;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Callback;
import javafx.util.StringConverter;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.DoubleFunction;

/**
 * Scrolling spectrogram image behind a chart's plot, as spectrogram apps draw it: a fixed image of {@link #ROWS} log
 * frequency rows by {@link #COLUMNS} hops, the same on every device, scaled into the plot without smoothing. The image
 * is a ring of columns in a {@link PixelBuffer} that the FX thread fills from a {@link SpectrogramAnalysis} each frame,
 * uploading only the new columns, and shows as two copies side by side, shifted so the newest column sits at the right
 * edge.
 */
final class SpectrogramView extends Region {

    static final int WINDOW = 5 * 48_000; // samples, 5 s at 48 kHz
    static final int COLUMNS = 469; // 5 s of hops at 48 kHz
    static final int ROWS = 512;
    static final int HOP = 512;

    SpectrogramView() {
        fillFloor();
        for (ImageView view : views) {
            view.setManaged(false);
            view.setSmooth(false);
        }
        getChildren().setAll(views);
        setClip(clip);
    }

    /** A chart with time and log frequency axes that shows this view behind its plot. */
    XYChart createChart() {
        xAxis = new DefaultNumericAxis("Time", "s");
        xAxis.setAutoRanging(false);
        // 5 s rather than the image's 469 hops, 2.7 ms longer, whose range rounded the tick unit to 2.5 s
        xAxis.set(-(double) WINDOW / NativeAudioInput.TARGET_SAMPLE_RATE, 0);
        xAxis.setTickLabelFormatter(labels(SpectrogramView::formatSeconds));
        var yAxis = new DefaultNumericAxis("Frequency", "Hz");
        yAxis.setLogAxis(true);
        yAxis.setAutoRanging(false);
        yAxis.set(SpectrogramAnalysis.MIN_HZ, SpectrogramAnalysis.MAX_HZ);
        yAxis.setTickLabelFormatter(labels(SpectrogramView::formatHz));
        var chart = new XYChart(xAxis, yAxis);
        chart.getRenderers().clear();
        chart.setLegendVisible(false);
        chart.getPlotBackground().getChildren().add(this);
        chart.getAxesAndCanvasPane().addSide(Side.RIGHT, colorBar);
        return chart;
    }

    /** The dBFS scale right of the chart's plot. */
    Region getColorBar() {
        return colorBar;
    }

    // 100, 1k, 10k
    static String formatHz(double hz) {
        long rounded = Math.round(hz);
        return rounded >= 1000 && rounded % 1000 == 0 ? rounded / 1000 + "k" : Long.toString(rounded);
    }

    // -2.5 rather than the axis' default -3
    static String formatSeconds(double seconds) {
        var format = NumberFormat.getNumberInstance(Locale.ROOT);
        format.setMaximumFractionDigits(2);
        return format.format(seconds + 0.0);
    }

    private static StringConverter<Number> labels(DoubleFunction<String> format) {
        return new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return format.apply(value.doubleValue());
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException();
            }
        };
    }

    /** Starts a new analysis thread for samples at this rate. */
    void start(int sampleRate) {
        stop();
        if (xAxis != null) {
            xAxis.set(-(double) WINDOW / sampleRate, 0);
        }
        analysis = new SpectrogramAnalysis(sampleRate, COLORS, HOP, ROWS);
        analysis.start();
    }

    void stop() {
        if (analysis != null) {
            analysis.stop();
            analysis = null;
        }
    }

    boolean isRunning() {
        return analysis != null;
    }

    SpectrogramAnalysis getAnalysis() {
        return analysis;
    }

    /** Hands drained samples to the analysis thread, wait-free. */
    void append(float[] samples, int count) {
        if (analysis != null && count > 0) {
            analysis.append(samples, count);
        }
    }

    /** Copies the new columns into the image and scrolls, once per frame. */
    void update() {
        if (analysis == null) {
            return;
        }
        int before = head;
        pixelBuffer.updateBuffer(columnCopier);
        if (head != before) {
            scroll();
        }
    }

    /** Shows the columns of these samples, oldest first, at once on the FX thread, the preview before a run. */
    void showPreview(float[] samples, int sampleRate) {
        stop();
        if (xAxis != null) {
            xAxis.set(-(double) WINDOW / sampleRate, 0);
        }
        fillFloor();
        head = 0;
        var preview = new SpectrogramAnalysis(sampleRate, COLORS, HOP, ROWS);
        preview.prime(samples);
        float[] hop = new float[HOP];
        for (int from = 0; from + HOP <= samples.length; from += HOP) {
            System.arraycopy(samples, from, hop, 0, HOP);
            preview.append(hop, HOP);
            preview.computeColumn();
            head = (head + preview.drainColumns(pixels, COLUMNS, head)) % COLUMNS;
        }
        pixelBuffer.updateBuffer(buffer -> null);
        scroll();
    }

    private void fillFloor() {
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            pixels.put(i, COLORS[0]);
        }
    }

    int getHead() {
        return head;
    }

    WritableImage getImage() {
        return image;
    }

    // only the new columns, one strip that stops at the right edge: Prism uploads a dirty rectangle on its own only when
    // it is the image's single change since the last upload, else the whole image (BaseResourceFactory.getCachedTexture),
    // spectrogram-upload-2026-11-27.md in the notes
    private Rectangle2D copyColumns(PixelBuffer<ByteBuffer> buffer) {
        int x = head;
        int count = analysis.drainColumns(pixels, COLUMNS, x);
        if (count == 0) {
            return Rectangle2D.EMPTY;
        }
        head = (x + count) % COLUMNS;
        return strip(x, count);
    }

    // one rectangle per start column and count, made on first use
    private Rectangle2D strip(int x, int count) {
        int index = (count - 1) * COLUMNS + x;
        var strip = strips[index];
        if (strip == null) {
            strip = new Rectangle2D(x, 0, count, ROWS);
            strips[index] = strip;
        }
        return strip;
    }

    @Override
    protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        for (ImageView view : views) {
            view.setFitWidth(snapSizeX(width));
            view.setFitHeight(height);
        }
        clip.setWidth(width);
        clip.setHeight(height);
        scroll();
    }

    // by whole device pixels, so the columns do not shimmer between frames, the second copy a fit width after the
    // first so no device pixel opens between them
    private void scroll() {
        double width = snapSizeX(getWidth());
        var window = getScene() == null ? null : getScene().getWindow();
        double scale = window == null ? 1 : window.getRenderScaleX();
        double offset = Math.round(-head * width / COLUMNS * scale) / scale;
        views[0].setTranslateX(offset);
        views[1].setTranslateX(offset + width);
    }

    private static int[] viridis() {
        // matplotlib's viridis at 9 even stops
        int[] stops = {0x440154, 0x472D7B, 0x3B528B, 0x2C728E, 0x21908C, 0x27AD81, 0x5DC863, 0xAADC32, 0xFDE725};
        int[] colors = new int[256];
        for (int i = 0; i < colors.length; i++) {
            double t = i * (stops.length - 1) / (colors.length - 1.0);
            int lo = Math.min((int) t, stops.length - 2);
            double f = t - lo;
            int r = mix(stops[lo] >> 16, stops[lo + 1] >> 16, f);
            int g = mix(stops[lo] >> 8, stops[lo + 1] >> 8, f);
            int b = mix(stops[lo], stops[lo + 1], f);
            colors[i] = 0xFF000000 | r << 16 | g << 8 | b;
        }
        return colors;
    }

    private static int mix(int a, int b, double f) {
        return (int) Math.round((a & 0xFF) + f * ((b & 0xFF) - (a & 0xFF)));
    }

    static final int[] COLORS = viridis();

    // native-order ints in a direct buffer are BGRA bytes, which Prism uploads as they are
    private final ByteBuffer bytes = ByteBuffer.allocateDirect(COLUMNS * ROWS * 4).order(ByteOrder.nativeOrder());
    private final IntBuffer pixels = bytes.asIntBuffer();
    private final PixelBuffer<ByteBuffer> pixelBuffer = new PixelBuffer<>(COLUMNS, ROWS, bytes, PixelFormat.getByteBgraPreInstance());
    private final WritableImage image = new WritableImage(pixelBuffer);
    private final ImageView[] views = {new ImageView(image), new ImageView(image)};
    private final Callback<PixelBuffer<ByteBuffer>, Rectangle2D> columnCopier = this::copyColumns;
    private final Rectangle2D[] strips = new Rectangle2D[SpectrogramAnalysis.RING_COLUMNS * COLUMNS];
    private final Rectangle clip = new Rectangle();
    private final ColorBar colorBar = new ColorBar();

    private DefaultNumericAxis xAxis;
    private SpectrogramAnalysis analysis;
    private int head;

    /** The colors' dBFS scale beside the plot, drawn once from the color table. */
    static final class ColorBar extends Region {

        ColorBar() {
            getStyleClass().add("color-bar");
            // the loudest color at the top
            var colors = new WritableImage(1, COLORS.length);
            for (int i = 0; i < COLORS.length; i++) {
                colors.getPixelWriter().setArgb(0, COLORS.length - 1 - i, COLORS[i]);
            }
            bar.setImage(colors);
            bar.setPreserveRatio(false);
            for (int i = 0; i < ticks.length; i++) {
                ticks[i] = new Text(Integer.toString(TICK_DB[i]));
                ticks[i].getStyleClass().add("axis-tick-label");
                ticks[i].setTextOrigin(VPos.CENTER);
            }
            unit.getStyleClass().add("axis-label");
            unit.setTextOrigin(VPos.CENTER);
            unit.setRotate(-90);
            getChildren().add(bar);
            getChildren().addAll(ticks);
            getChildren().add(unit);
        }

        @Override
        protected double computePrefWidth(double height) {
            double labels = 0;
            for (Text tick : ticks) {
                labels = Math.max(labels, tick.getLayoutBounds().getWidth());
            }
            return GAP + BAR_WIDTH + GAP + labels + GAP + unit.getLayoutBounds().getHeight();
        }

        @Override
        protected void layoutChildren() {
            double height = getHeight();
            bar.setLayoutX(GAP);
            bar.setFitWidth(BAR_WIDTH);
            bar.setFitHeight(height);
            double labels = 0;
            for (int i = 0; i < ticks.length; i++) {
                double fromTop = (SpectrogramAnalysis.MAX_DB - TICK_DB[i]) / (SpectrogramAnalysis.MAX_DB - SpectrogramAnalysis.MIN_DB);
                double half = ticks[i].getLayoutBounds().getHeight() / 2;
                ticks[i].setLayoutX(GAP + BAR_WIDTH + GAP);
                ticks[i].setLayoutY(Math.clamp(fromTop * height, half, Math.max(half, height - half)));
                labels = Math.max(labels, ticks[i].getLayoutBounds().getWidth());
            }
            // rotated about its center, as the axes' names
            var bounds = unit.getLayoutBounds();
            unit.setLayoutX(GAP + BAR_WIDTH + GAP + labels + GAP + bounds.getHeight() / 2 - bounds.getWidth() / 2);
            unit.setLayoutY(height / 2);
        }

        private static final int[] TICK_DB = {-20, -60, -100};
        private static final double BAR_WIDTH = 8;
        private static final double GAP = 4;

        private final ImageView bar = new ImageView();
        private final Text[] ticks = new Text[TICK_DB.length];
        private final Text unit = new Text("dBFS");

    }

}

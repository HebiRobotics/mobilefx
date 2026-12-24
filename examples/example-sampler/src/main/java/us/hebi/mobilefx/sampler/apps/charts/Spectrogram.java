package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.renderer.spi.AbstractRendererXY;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.chartfx.ui.geometry.Side;
import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.util.Callback;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.text.NumberFormat;
import java.util.Locale;

import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.createLabelFormatter;

/**
 * Draws a scrolling spectrogram in the plot of a chart. The image always has {@link #ROWS} rows on a log frequency
 * scale and {@link #COLUMNS} columns with one hop each, so it is the same on every device. It is drawn on the canvas of
 * the chart without smoothing.
 * <p>
 * The image is a ring of columns in a {@link PixelBuffer}. On each frame the FX thread copies the new columns from a
 * {@link SpectrogramAnalysis} and only uploads these. The ring is drawn in two parts that are split at the head, so the
 * newest column is at the right edge.
 */
final class Spectrogram {

    static final int WINDOW = 5 * 48_000; // samples, 5 s at 48 kHz
    static final int COLUMNS = 469; // 5 s of hops at 48 kHz
    static final int ROWS = 512;
    static final int HOP = 512;

    Spectrogram() {
        fillFloor();
    }

    /** Creates a chart with time and log frequency axes that draws this view in its plot. */
    XYChart createChart() {
        xAxis = new DefaultNumericAxis("Time", "s");
        xAxis.setAutoRanging(false);
        xAxis.set(-window, 0);
        xAxis.setTickLabelFormatter(createLabelFormatter(Spectrogram::formatSeconds));
        yAxis = new DefaultNumericAxis("Frequency", "Hz");
        yAxis.setLogAxis(true);
        yAxis.setAutoRanging(false);
        yAxis.set(SpectrogramAnalysis.MIN_HZ, SpectrogramAnalysis.MAX_HZ);
        yAxis.setTickLabelFormatter(createLabelFormatter(Spectrogram::formatHz));
        chart = new XYChart(xAxis, yAxis);
        chart.getRenderers().setAll(new ImageRenderer());
        chart.setLegendVisible(false);
        chart.getAxesAndCanvasPane().addSide(Side.RIGHT, colorBar);
        return chart;
    }

    /** The dBFS scale to the right of the plot. */
    Region getColorBar() {
        return colorBar;
    }

    // 100, 1k, 10k
    static String formatHz(double hz) {
        long rounded = Math.round(hz);
        return rounded >= 1000 && rounded % 1000 == 0 ? rounded / 1000 + "k" : Long.toString(rounded);
    }

    // -2.5 instead of -3, which the axis shows by default
    static String formatSeconds(double seconds) {
        var format = NumberFormat.getNumberInstance(Locale.ROOT);
        format.setMaximumFractionDigits(2);
        return format.format(seconds + 0.0);
    }

    /** Starts a new analysis thread for samples at this rate. A shown preview gets replaced by an empty image. */
    void start(int sampleRate) {
        stop();
        setWindow(sampleRate);
        if (showsPreview) {
            showsPreview = false;
            fillFloor();
            head = 0;
            pixelBuffer.updateBuffer(buffer -> null);
            redraw();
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

    /** Copies the new columns into the image and redraws the chart if there were any. Called once per frame. */
    void update() {
        if (analysis == null) {
            return;
        }
        int before = head;
        pixelBuffer.updateBuffer(columnCopier);
        if (head != before) {
            redraw();
        }
    }

    /**
     * Shows these samples as the preview before a run, oldest first. The columns are computed right away on the FX
     * thread.
     */
    void showPreview(float[] samples, int sampleRate) {
        stop();
        setWindow(sampleRate);
        fillFloor();
        head = 0;
        showsPreview = true;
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
        redraw();
    }

    /** Shows the whole window and frequency range again. Returns true if one of the axes was zoomed. */
    boolean zoomOut() {
        return xAxis.set(-window, 0) | yAxis.set(SpectrogramAnalysis.MIN_HZ, SpectrogramAnalysis.MAX_HZ);
    }

    // keeps a zoom unless the duration of the window changes
    private void setWindow(int sampleRate) {
        double seconds = (double) WINDOW / sampleRate;
        if (seconds != window) {
            window = seconds;
            if (xAxis != null) {
                xAxis.set(-window, 0);
            }
        }
    }

    private void redraw() {
        if (chart != null) {
            chart.fireInvalidated(ChartBits.ChartCanvas);
        }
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

    // Copies only the new columns, as one strip that stops at the right edge. Prism uploads only the dirty rectangle if
    // it is the only change since the last upload. Otherwise, it uploads the whole image
    // (BaseResourceFactory.getCachedTexture).
    private Rectangle2D copyColumns(PixelBuffer<ByteBuffer> buffer) {
        int x = head;
        int count = analysis.drainColumns(pixels, COLUMNS, x);
        if (count == 0) {
            return Rectangle2D.EMPTY;
        }
        head = (x + count) % COLUMNS;
        return getStrip(x, count);
    }

    // one rectangle per start column and count, made on first use
    private Rectangle2D getStrip(int x, int count) {
        int index = (count - 1) * COLUMNS + x;
        var strip = strips[index];
        if (strip == null) {
            strip = new Rectangle2D(x, 0, count, ROWS);
            strips[index] = strip;
        }
        return strip;
    }

    /**
     * Draws the ring from the start of the window to 0 s, with the oldest columns first and all rows of the frequency
     * range.
     */
    final class ImageRenderer extends AbstractRendererXY<ImageRenderer> {

        ImageRenderer() {
            setShowInLegend(false);
        }

        @Override
        public void render() {
            var gc = getChart().getCanvas().getGraphicsContext2D();
            double left = xAxis.getDisplayPosition(-window);
            double width = xAxis.getDisplayPosition(0) - left;
            double top = yAxis.getDisplayPosition(SpectrogramAnalysis.MAX_HZ);
            double height = yAxis.getDisplayPosition(SpectrogramAnalysis.MIN_HZ) - top;
            // the two parts meet at a whole device pixel, so the columns do not shimmer between frames
            var scene = gc.getCanvas().getScene();
            var stage = scene == null ? null : scene.getWindow();
            double scale = stage == null ? 1 : stage.getRenderScaleX();
            double oldest = (COLUMNS - head) * width / COLUMNS;
            double split = Math.round((left + oldest) * scale) / scale;
            boolean smooth = gc.isImageSmoothing();
            gc.setImageSmoothing(false);
            gc.drawImage(image, head, 0, COLUMNS - head, ROWS, split - oldest, top, oldest, height);
            if (head > 0) {
                gc.drawImage(image, 0, 0, head, ROWS, split, top, width - oldest, height);
            }
            gc.setImageSmoothing(smooth);
        }

        @Override
        protected void render(GraphicsContext gc, DataSet dataSet, DataSetNode style) {
        }

        @Override
        protected ImageRenderer getThis() {
            return this;
        }

    }

    private static int[] createViridis() {
        // viridis from matplotlib at 9 even stops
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

    static final int[] COLORS = createViridis();

    // native-order ints in a direct buffer are BGRA bytes, which Prism uploads as they are
    private final ByteBuffer bytes = ByteBuffer.allocateDirect(COLUMNS * ROWS * 4).order(ByteOrder.nativeOrder());
    private final IntBuffer pixels = bytes.asIntBuffer();
    private final PixelBuffer<ByteBuffer> pixelBuffer = new PixelBuffer<>(COLUMNS, ROWS, bytes, PixelFormat.getByteBgraPreInstance());
    private final WritableImage image = new WritableImage(pixelBuffer);
    private final Callback<PixelBuffer<ByteBuffer>, Rectangle2D> columnCopier = this::copyColumns;
    private final Rectangle2D[] strips = new Rectangle2D[SpectrogramAnalysis.RING_COLUMNS * COLUMNS];
    private final ColorBar colorBar = new ColorBar();

    private XYChart chart;
    private DefaultNumericAxis xAxis;
    private DefaultNumericAxis yAxis;
    // 5 s instead of the 469 hops of the image. The hops are 2.7 ms longer, and with that range the tick unit got
    // rounded to 2.5 s.
    private double window = (double) WINDOW / AudioMode.TARGET_SAMPLE_RATE;
    private SpectrogramAnalysis analysis;
    private int head;
    private boolean showsPreview;

    /** The dBFS scale of the colors beside the plot. The bar is an image that is created once from the color table. */
    static final class ColorBar extends Region {

        ColorBar() {
            getStyleClass().add("color-bar");
            // the loudest color is at the top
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
            // rotated around the center, like the names of the axes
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

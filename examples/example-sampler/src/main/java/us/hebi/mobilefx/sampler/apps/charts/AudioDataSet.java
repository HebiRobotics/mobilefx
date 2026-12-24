package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import io.fair_acc.dataset.spi.AbstractDataSet;
import javafx.scene.canvas.GraphicsContext;
import us.hebi.mobilefx.sampler.Sampler;

/**
 * Two and a half seconds of 48 kHz mono audio with a 64-sample min/max mipmap, so {@link AudioWaveRenderer} draws it in
 * O(plot width). During a run the drawn "now" follows the frame clock from the newest sample, with a blank edge until
 * the next chunk arrives. So the wave scrolls every frame even though the microphone delivers its samples in chunks. It
 * allocates nothing per frame.
 */
final class AudioDataSet extends AbstractDataSet<AudioDataSet> {

    static final int CAPACITY = 48_000 * 5 / 2;
    static final int BLOCK_SIZE = 64;
    static final double MIN_HALF_RANGE = 0.01; // -40 dBFS, above a phone's raw room noise
    // samples kept behind the window for at most a chunk of lag, two maximum drains
    private static final int SLACK = 2 * AudioMode.MAX_DRAIN;
    private static final int RING = CAPACITY + SLACK;
    private static final int BLOCK_COUNT = RING / BLOCK_SIZE;
    private static final long STALL_NANOS = 50_000_000;

    AudioDataSet(String name) {
        super(name, 2);
        this.samples = new float[RING];
        this.blockMin = new float[BLOCK_COUNT];
        this.blockMax = new float[BLOCK_COUNT];
        addStyleClasses("audio");
        loadPreview();
    }

    /** Starts the frame clock of a run at this sample rate, with an empty window in place of the preview. */
    void start(int rate) {
        sampleRate = Math.max(8_000, rate);
        running = true;
        lastNanos = 0;
        batch = 0;
        chunk = 0;
        synced = false;
        if (oldest == -RING) {
            head = 0;
            written = 0;
            oldest = 0;
            now = -1;
            publishRanges();
        }
    }

    /** Stops the frame clock and shows every received sample. */
    void stop() {
        if (running) {
            running = false;
            now = written - 1;
            publishRanges();
        }
    }

    int getSampleRate() {
        return sampleRate;
    }

    /** Fills a fixed 48 kHz preview waveform, two voice-like bursts a second. */
    void loadPreview() {
        sampleRate = AudioMode.TARGET_SAMPLE_RATE;
        running = false;
        for (int b = 0; b < BLOCK_COUNT; b++) {
            int start = b * BLOCK_SIZE;
            float bMin = Float.POSITIVE_INFINITY;
            float bMax = Float.NEGATIVE_INFINITY;
            for (int i = start; i < start + BLOCK_SIZE; i++) {
                float v = computePreviewSample((i - RING) / (double) sampleRate);
                samples[i] = v;
                if (v < bMin) bMin = v;
                if (v > bMax) bMax = v;
            }
            blockMin[b] = bMin;
            blockMax[b] = bMax;
        }
        head = 0;
        written = 0;
        oldest = -RING;
        now = -1;
        publishRanges();
    }

    /**
     * Returns the last {@code count} samples of the preview at 48 kHz, oldest first. The spectrogram needs a longer
     * preview.
     */
    static float[] createPreview(int count) {
        float[] samples = new float[count];
        for (int i = 0; i < count; i++) {
            samples[i] = computePreviewSample((i - count) / (double) AudioMode.TARGET_SAMPLE_RATE);
        }
        return samples;
    }

    // repeats one second of the preview, so both previews end in the same phase. t is in seconds, with 0 at the end.
    private static float computePreviewSample(double t) {
        double second = t - Math.floor(t);
        // a voice-like burst with harmonics
        double burst1 = Math.exp(-Math.pow((second - 0.28) / 0.11, 2));
        double burst2 = 0.85 * Math.exp(-Math.pow((second - 0.68) / 0.14, 2));
        double env = 0.04 + 0.82 * (burst1 + burst2);
        double carrier = 0.6 * Math.sin(2.0 * Math.PI * 196.0 * t)
                + 0.25 * Math.sin(2.0 * Math.PI * 392.0 * t + 0.5)
                + 0.15 * Math.sin(2.0 * Math.PI * 784.0 * t + 1.1);
        return (float) Math.clamp(env * carrier, -1.0, 1.0);
    }

    /** Appends a drained batch of mono float samples on the FX thread and updates affected mipmap blocks. */
    void append(float[] src, int count) {
        if (count <= 0) {
            return;
        }
        int h = head;
        int lastBlock = h / BLOCK_SIZE;
        for (int i = 0; i < count; i++) {
            float v = src[i];
            samples[h] = v;
            int b = h / BLOCK_SIZE;
            if (b != lastBlock) {
                recomputeBlock(lastBlock);
                lastBlock = b;
            }
            h++;
            if (h == RING) {
                h = 0;
            }
        }
        recomputeBlock(lastBlock);
        head = h;
        written += count;
        batch += count;
        if (!running) {
            now = written - 1;
            publishRanges();
        }
    }

    /**
     * Moves the drawn now by the frame's time, once per frame of a run, kept between a chunk behind and a chunk and a
     * quarter past the newest sample.
     */
    void advance(long nanos) {
        boolean steady = lastNanos != 0 && nanos - lastNanos < STALL_NANOS;
        if (steady && batch > chunk) {
            chunk = Math.min(batch, AudioMode.MAX_DRAIN);
            Sampler.log("charts: waveform chunk " + chunk + " samples, "
                    + Math.round(1000.0 * chunk / sampleRate) + " ms");
        }
        double step = lastNanos == 0 ? 0 : (nanos - lastNanos) * (sampleRate / 1e9);
        lastNanos = nanos;
        batch = 0;
        if (chunk > 0) {
            double newest = written - 1;
            now = Math.min(now + step, newest + 1.25 * chunk);
            if (!synced || now < newest - chunk) {
                now = newest;
                synced = true;
            }
        }
        publishRanges();
    }

    /** The drawn now as a sample index, fractional during a run, counted from the preview's end or a clearing start. */
    double getNow() {
        return now;
    }

    /** Samples appended since the preview or the start that cleared it. */
    long getWritten() {
        return written;
    }

    private void recomputeBlock(int block) {
        int start = block * BLOCK_SIZE;
        float bMin = Float.POSITIVE_INFINITY;
        float bMax = Float.NEGATIVE_INFINITY;
        for (int i = start; i < start + BLOCK_SIZE; i++) {
            float v = samples[i];
            if (v < bMin) bMin = v;
            if (v > bMax) bMax = v;
        }
        blockMin[block] = bMin;
        blockMax[block] = bMax;
    }

    private void publishRanges() {
        double windowSec = (double) CAPACITY / sampleRate;
        getAxisDescription(DIM_X).set(-windowSec, 0.0);
        // symmetric around 0, up to the loudest sample in the window. The minimum keeps room noise from filling the
        // plot.
        computeMinMax(0, CAPACITY, rangeScratch);
        double peak = Math.max(-rangeScratch[0], rangeScratch[1]);
        double half = Math.clamp(peak, MIN_HALF_RANGE, 1.0);
        getAxisDescription(DIM_Y).set(-half, half);
        fireInvalidated(ChartBits.DataSetData);
    }

    // publishRanges sets both ranges together with the samples. Otherwise chart-fx scans every sample per axis each
    // frame, on the common pool.
    @Override
    public DataSet recomputeLimits(int dimIndex) {
        return this;
    }

    // the index of the oldest sample in the window, which has CAPACITY samples up to "now"
    private long getWindowStart() {
        return (long) Math.floor(now) - (CAPACITY - 1);
    }

    /** The window's samples up to the newest one, fewer than the window while the drawn now runs past it. */
    int getEndIndex() {
        return (int) Math.clamp(written - getWindowStart(), 0, CAPACITY);
    }

    /** The window's samples before the oldest one it holds, those before the preview or the run's start. */
    int getFirstIndex() {
        return (int) Math.clamp(Math.max(oldest, written - RING) - getWindowStart(), 0, CAPACITY);
    }

    float getSampleAtLogical(int index) {
        return samples[Math.floorMod(getWindowStart() + index, RING)];
    }

    double getTimeAtLogical(int index) {
        return (getWindowStart() + index - now) / sampleRate;
    }

    void computeMinMax(int from, int to, double[] outMinMax) {
        long base = getWindowStart();
        computeMinMaxAt(base + from, base + to, outMinMax);
    }

    // The min and max of the samples [from, to), as indices that count like getWritten(). Samples that are no longer in
    // the ring, or older than the preview or the run, are left out.
    private void computeMinMaxAt(long from, long to, double[] outMinMax) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        long i = Math.max(from, Math.max(oldest, written - RING));
        long end = Math.min(to, written);
        int phys = Math.floorMod(i, RING);
        while (i < end) {
            if ((phys % BLOCK_SIZE) == 0 && i + BLOCK_SIZE <= end) {
                int b = phys / BLOCK_SIZE;
                if (blockMin[b] < min) min = blockMin[b];
                if (blockMax[b] > max) max = blockMax[b];
                i += BLOCK_SIZE;
                phys += BLOCK_SIZE;
            } else {
                float v = samples[phys];
                if (v < min) min = v;
                if (v > max) max = v;
                i++;
                phys++;
            }
            if (phys == RING) {
                phys = 0;
            }
        }
        outMinMax[0] = min;
        outMinMax[1] = max;
    }

    /**
     * Fills one min/max column per {@code samplesPerColumn} samples between these times, with column bounds at whole
     * samples counted from the end of the preview or the start that cleared it, so a column keeps its samples while
     * the window moves. Columns get their center time and stop at the newest sample. An empty column has a min above
     * its max.
     *
     * @return the number of columns
     */
    int fillColumns(double fromTime, double toTime, double samplesPerColumn, double[] centers, float[] mins, float[] maxs) {
        long first = (long) Math.floor((now + fromTime * sampleRate) / samplesPerColumn);
        long last = (long) Math.floor((now + toTime * sampleRate) / samplesPerColumn);
        int count = (int) Math.clamp(last - first + 1, 0, centers.length);
        for (int c = 0; c < count; c++) {
            long column = first + c;
            long from = (long) Math.floor(column * samplesPerColumn);
            long to = (long) Math.floor((column + 1) * samplesPerColumn);
            computeMinMaxAt(from, to, rangeScratch);
            centers[c] = ((column + 0.5) * samplesPerColumn - now) / sampleRate;
            mins[c] = (float) rangeScratch[0];
            maxs[c] = (float) rangeScratch[1];
        }
        return count;
    }

    @Override
    public double get(int dimIndex, int index) {
        return dimIndex == DIM_X ? getTimeAtLogical(index) : getSampleAtLogical(index);
    }

    @Override
    public int getIndex(int dimIndex, double... value) {
        if (dimIndex == DIM_X && value.length > 0) {
            long idx = (long) Math.floor(value[0] * sampleRate + now) - getWindowStart();
            return Math.clamp(idx, 0, CAPACITY - 1);
        }
        return super.getIndex(dimIndex, value);
    }

    @Override
    public int getDataCount() {
        return CAPACITY;
    }

    @Override
    public DataSet set(DataSet other, boolean copy) {
        throw new UnsupportedOperationException();
    }

    /** Waveform renderer that uses the min/max mipmap when zoomed out and the raw samples when zoomed in. */
    static final class AudioWaveRenderer extends DotLegendRenderer {

        AudioWaveRenderer(DataSet... dataSets) {
            super(dataSets);
            setDrawMarker(false);
        }

        @Override
        protected void render(GraphicsContext gc, DataSet dataSet, DataSetNode style) {
            if (!(dataSet instanceof AudioDataSet audio)) {
                super.render(gc, dataSet, style);
                return;
            }
            int indexMin = Math.max(0, audio.getIndex(DIM_X, xMin) - 1);
            int indexMax = Math.min(audio.getDataCount(), audio.getIndex(DIM_X, xMax) + 2);
            int count = indexMax - indexMin;
            if (count <= 1) {
                return;
            }

            double plotWidth = Math.max(1.0, xAxis.getLength());
            // the scroll by whole device pixels, so the columns keep their place in a device pixel between frames
            var scene = gc.getCanvas().getScene();
            var window = scene == null ? null : scene.getWindow();
            double scale = window == null ? 1 : window.getRenderScaleX();
            double scroll = audio.now / audio.sampleRate * plotWidth / (xMax - xMin);
            double snap = scroll - Math.round(scroll * scale) / scale;
            gc.save();
            style.applyLineStrokeStyle(gc);

            if (count <= (int) (plotWidth * 2.0)) {
                int first = Math.max(indexMin, audio.getFirstIndex());
                double prevX = xAxis.getDisplayPosition(audio.getTimeAtLogical(first)) + snap;
                double prevY = yAxis.getDisplayPosition(audio.getSampleAtLogical(first));
                int end = Math.min(indexMax, audio.getEndIndex());
                for (int i = first + 1; i < end; i++) {
                    double px = xAxis.getDisplayPosition(audio.getTimeAtLogical(i)) + snap;
                    double py = yAxis.getDisplayPosition(audio.getSampleAtLogical(i));
                    gc.strokeLine(prevX, prevY, px, py);
                    prevX = px;
                    prevY = py;
                }
                gc.restore();
                return;
            }

            int buckets = Math.max(2, (int) Math.ceil(plotWidth));
            if (centers.length < buckets + 2) {
                centers = new double[buckets + 2];
                mins = new float[buckets + 2];
                maxs = new float[buckets + 2];
            }
            double samplesPerColumn = (xMax - xMin) * audio.sampleRate / buckets;
            int columns = audio.fillColumns(xMin, xMax, samplesPerColumn, centers, mins, maxs);
            double prevX = Double.NaN;
            double prevMidY = Double.NaN;
            for (int col = 0; col < columns; col++) {
                if (mins[col] > maxs[col]) {
                    continue;
                }
                double px = xAxis.getDisplayPosition(centers[col]) + snap;
                double yTop = yAxis.getDisplayPosition(maxs[col]);
                double yBot = yAxis.getDisplayPosition(mins[col]);
                double midY = (yTop + yBot) * 0.5;
                if (!Double.isNaN(prevX)) {
                    gc.strokeLine(prevX, prevMidY, px, midY);
                }
                if (Math.abs(yBot - yTop) >= 0.5) {
                    gc.strokeLine(px, yTop, px, yBot);
                }
                prevX = px;
                prevMidY = midY;
            }
            gc.restore();
        }

        private double[] centers = new double[0];
        private float[] mins = new float[0];
        private float[] maxs = new float[0];

    }

    private final float[] samples;
    private final float[] blockMin;
    private final float[] blockMax;
    private final double[] rangeScratch = new double[2];
    private int head;
    private long written;
    private long oldest = -RING;
    private double now = -1;
    private int sampleRate = AudioMode.TARGET_SAMPLE_RATE;
    private boolean running;
    private long lastNanos;
    private int batch;
    private int chunk;
    private boolean synced;

}

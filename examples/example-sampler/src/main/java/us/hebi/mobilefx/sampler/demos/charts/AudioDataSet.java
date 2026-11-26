package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import io.fair_acc.dataset.spi.AbstractDataSet;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;

/**
 * One second of 48 kHz mono audio with a 64-sample min/max mipmap, so {@link AudioWaveRenderer} draws it in O(plot
 * width). It allocates nothing per frame.
 */
final class AudioDataSet extends AbstractDataSet<AudioDataSet> {

    static final int CAPACITY = 48_000;
    static final int BLOCK_SIZE = 64;
    private static final int BLOCK_COUNT = (CAPACITY + BLOCK_SIZE - 1) / BLOCK_SIZE;

    AudioDataSet(String name) {
        super(name, 2);
        this.samples = new float[CAPACITY];
        this.blockMin = new float[BLOCK_COUNT];
        this.blockMax = new float[BLOCK_COUNT];
        addStyleClasses("audio");
        loadPreview();
    }

    void setSampleRate(int rate) {
        this.sampleRate = Math.max(8_000, rate);
    }

    int getSampleRate() {
        return sampleRate;
    }

    /** Fills a fixed 48 kHz preview waveform. */
    void loadPreview() {
        sampleRate = NativeAudioInput.TARGET_SAMPLE_RATE;
        for (int b = 0; b < BLOCK_COUNT; b++) {
            int start = b * BLOCK_SIZE;
            int end = Math.min(CAPACITY, start + BLOCK_SIZE);
            float bMin = Float.POSITIVE_INFINITY;
            float bMax = Float.NEGATIVE_INFINITY;
            for (int i = start; i < end; i++) {
                double t = i / (double) sampleRate;
                // a voice-like burst with harmonics
                double burst1 = Math.exp(-Math.pow((t - 0.28) / 0.11, 2));
                double burst2 = 0.85 * Math.exp(-Math.pow((t - 0.68) / 0.14, 2));
                double env = 0.04 + 0.82 * (burst1 + burst2);
                double carrier = 0.6 * Math.sin(2.0 * Math.PI * 196.0 * t)
                        + 0.25 * Math.sin(2.0 * Math.PI * 392.0 * t + 0.5)
                        + 0.15 * Math.sin(2.0 * Math.PI * 784.0 * t + 1.1);
                float v = (float) Math.clamp(env * carrier, -1.0, 1.0);
                samples[i] = v;
                if (v < bMin) bMin = v;
                if (v > bMax) bMax = v;
            }
            blockMin[b] = bMin;
            blockMax[b] = bMax;
        }
        head = 0;
        publishRanges();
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
            if (h == CAPACITY) {
                h = 0;
            }
        }
        recomputeBlock(lastBlock);
        head = h;
        publishRanges();
    }

    private void recomputeBlock(int block) {
        int start = block * BLOCK_SIZE;
        int end = Math.min(CAPACITY, start + BLOCK_SIZE);
        float bMin = Float.POSITIVE_INFINITY;
        float bMax = Float.NEGATIVE_INFINITY;
        for (int i = start; i < end; i++) {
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
        getAxisDescription(DIM_Y).set(-1.0, 1.0);
        fireInvalidated(ChartBits.DataSetData);
    }

    float sampleAtLogical(int index) {
        int phys = head + index;
        if (phys >= CAPACITY) {
            phys -= CAPACITY;
        }
        return samples[phys];
    }

    double timeAtLogical(int index) {
        return (index - (CAPACITY - 1)) / (double) sampleRate;
    }

    void minMaxRange(int from, int to, double[] outMinMax) {
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        int i = from;
        while (i < to) {
            int phys = head + i;
            if (phys >= CAPACITY) {
                phys -= CAPACITY;
            }
            if ((phys % BLOCK_SIZE) == 0 && phys + BLOCK_SIZE <= CAPACITY && i + BLOCK_SIZE <= to) {
                int b = phys / BLOCK_SIZE;
                if (blockMin[b] < min) min = blockMin[b];
                if (blockMax[b] > max) max = blockMax[b];
                i += BLOCK_SIZE;
            } else {
                float v = samples[phys];
                if (v < min) min = v;
                if (v > max) max = v;
                i++;
            }
        }
        outMinMax[0] = min;
        outMinMax[1] = max;
    }

    @Override
    public double get(int dimIndex, int index) {
        return dimIndex == DIM_X ? timeAtLogical(index) : sampleAtLogical(index);
    }

    @Override
    public int getIndex(int dimIndex, double... value) {
        if (dimIndex == DIM_X && value.length > 0) {
            int idx = (int) Math.floor(value[0] * sampleRate) + (CAPACITY - 1);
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
    static final class AudioWaveRenderer extends BasicDataSetRenderer {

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
            gc.save();
            style.applyLineStrokeStyle(gc);

            if (count <= (int) (plotWidth * 2.0)) {
                double prevX = xAxis.getDisplayPosition(audio.timeAtLogical(indexMin));
                double prevY = yAxis.getDisplayPosition(audio.sampleAtLogical(indexMin));
                for (int i = indexMin + 1; i < indexMax; i++) {
                    double px = xAxis.getDisplayPosition(audio.timeAtLogical(i));
                    double py = yAxis.getDisplayPosition(audio.sampleAtLogical(i));
                    gc.strokeLine(prevX, prevY, px, py);
                    prevX = px;
                    prevY = py;
                }
                gc.restore();
                return;
            }

            int buckets = Math.max(2, (int) Math.ceil(plotWidth));
            double samplesPerBucket = (double) count / buckets;
            double prevX = Double.NaN;
            double prevMidY = Double.NaN;

            for (int col = 0; col < buckets; col++) {
                int from = indexMin + (int) Math.floor(col * samplesPerBucket);
                int to = Math.min(indexMax, indexMin + (int) Math.ceil((col + 1) * samplesPerBucket));
                if (from >= to) {
                    continue;
                }
                audio.minMaxRange(from, to, minMaxScratch);
                double px = xAxis.getDisplayPosition(audio.timeAtLogical((from + to) / 2));
                double yTop = yAxis.getDisplayPosition(minMaxScratch[1]);
                double yBot = yAxis.getDisplayPosition(minMaxScratch[0]);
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

        @Override
        public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
            var gc = canvas.getGraphicsContext2D();
            gc.setFill(style.getLineColor());
            gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
            return true;
        }

        private final double[] minMaxScratch = new double[2];

    }

    private final float[] samples;
    private final float[] blockMin;
    private final float[] blockMax;
    private int head;
    private int sampleRate = NativeAudioInput.TARGET_SAMPLE_RATE;

}

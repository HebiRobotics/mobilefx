package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import io.fair_acc.dataset.spi.AbstractDataSet;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;

import java.util.concurrent.locks.LockSupport;

/**
 * A 1,000,000-point random walk in one flat {@code double[]} ring buffer (8 MB) with a 256-sample min/max mipmap
 * (3,907 blocks, 62 KB).
 * <p>
 * When running, a daemon thread generates samples at the configured rate (10 to 500 kHz) into a {@link PhasedBuffer}.
 * Once per frame the FX thread swaps the buffers, appends the batch to the ring and updates the touched mipmap blocks.
 * {@link MinMaxLineRenderer} draws a view of all 1M points with O(plot width) {@code gc.strokeLine} calls.
 */
final class RandomWalkDataSet extends AbstractDataSet<RandomWalkDataSet> {

    static final int CAPACITY = 1_000_000;
    static final int BLOCK_SIZE = 256;
    private static final int BLOCK_COUNT = (CAPACITY + BLOCK_SIZE - 1) / BLOCK_SIZE;
    private static final int BATCH_CAPACITY = 65_536;
    private static final long WORKER_PERIOD_NANOS = 4_000_000L; // ~250 Hz producer wakeups

    RandomWalkDataSet(String name) {
        super(name, 2);
        this.values = new double[CAPACITY];
        this.blockMin = new double[BLOCK_COUNT];
        this.blockMax = new double[BLOCK_COUNT];
        addStyleClasses("walk");
        fillInitial();
    }

    void setRateHz(int rateHz) {
        this.rateHz = Math.max(1_000, rateHz);
    }

    int getRateHz() {
        return rateHz;
    }

    boolean isWorkerRunning() {
        return worker != null;
    }

    /** Starts the background generator thread feeding {@link PhasedBuffer}. */
    void startWorker() {
        if (worker != null) {
            return;
        }
        workerY = lastY;
        workerRng = rng;
        running = true;
        var thread = new Thread(this::workerLoop, "mobilefx-random-walk");
        thread.setDaemon(true);
        worker = thread;
        thread.start();
    }

    /** Stops the generator thread, so a paused or hidden page uses no CPU. */
    void stopWorker() {
        running = false;
        var thread = worker;
        worker = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /**
     * Swaps the {@link PhasedBuffer} on the FX thread and appends all generated samples into the 1M-point ring.
     *
     * @return {@code true} if any samples were drained
     */
    boolean drainToChart() {
        Batch ready = staging.swap();
        int count = ready.count;
        if (count == 0) {
            return false;
        }
        appendValues(ready.values, count);
        ready.count = 0;
        return true;
    }

    /** Generates 1,000,000 deterministic random-walk samples, a running worker restarts from them. */
    void fillInitial() {
        boolean restart = isWorkerRunning();
        stopWorker();
        staging.swap().count = 0;
        rng = 0x123456789ABCDEF1L;
        double y = 0.0;
        double gMin = Double.POSITIVE_INFINITY;
        double gMax = Double.NEGATIVE_INFINITY;
        for (int b = 0; b < BLOCK_COUNT; b++) {
            int start = b * BLOCK_SIZE;
            int end = Math.min(CAPACITY, start + BLOCK_SIZE);
            double bMin = Double.POSITIVE_INFINITY;
            double bMax = Double.NEGATIVE_INFINITY;
            for (int i = start; i < end; i++) {
                y += nextStep(true);
                values[i] = y;
                if (y < bMin) bMin = y;
                if (y > bMax) bMax = y;
            }
            blockMin[b] = bMin;
            blockMax[b] = bMax;
            if (bMin < gMin) gMin = bMin;
            if (bMax > gMax) gMax = bMax;
        }
        head = 0;
        lastY = y;
        workerY = y;
        workerRng = rng;
        globalYMin = gMin;
        globalYMax = gMax;
        publishRanges();
        if (restart) {
            startWorker();
        }
    }

    /** Appends {@code count} deterministic random-walk samples directly on the FX thread, for tests. */
    void stepBatch(int count) {
        if (count <= 0) {
            return;
        }
        double y = lastY;
        int h = head;
        int lastBlock = h / BLOCK_SIZE;
        for (int i = 0; i < count; i++) {
            y += nextStep(true);
            values[h] = y;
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
        lastY = y;
        recomputeGlobalRange();
        publishRanges();
    }

    private void workerLoop() {
        long lastNanos = System.nanoTime();
        while (running && !Thread.currentThread().isInterrupted()) {
            LockSupport.parkNanos(WORKER_PERIOD_NANOS);
            if (!running) {
                break;
            }
            long now = System.nanoTime();
            double dt = Math.min((now - lastNanos) * 1e-9, 0.05);
            lastNanos = now;
            int n = Math.max(1, (int) Math.round(rateHz * dt));

            long crit = staging.enter();
            try {
                // a stopped worker can still get here once; only the current one writes, and swap() waits for one already inside
                if (worker != Thread.currentThread()) {
                    break;
                }
                Batch active = staging.active();
                int room = BATCH_CAPACITY - active.count;
                int toWrite = Math.min(n, room);
                double y = workerY;
                int dst = active.count;
                double[] buf = active.values;
                for (int i = 0; i < toWrite; i++) {
                    y += nextStep(false);
                    buf[dst + i] = y;
                }
                active.count = dst + toWrite;
                workerY = y;
            } finally {
                staging.exit(crit);
            }
        }
    }

    private void appendValues(double[] src, int count) {
        int h = head;
        int lastBlock = h / BLOCK_SIZE;
        for (int i = 0; i < count; i++) {
            values[h] = src[i];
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
        lastY = src[count - 1];
        recomputeGlobalRange();
        publishRanges();
    }

    private void recomputeBlock(int block) {
        int start = block * BLOCK_SIZE;
        int end = Math.min(CAPACITY, start + BLOCK_SIZE);
        double bMin = Double.POSITIVE_INFINITY;
        double bMax = Double.NEGATIVE_INFINITY;
        for (int i = start; i < end; i++) {
            double v = values[i];
            if (v < bMin) bMin = v;
            if (v > bMax) bMax = v;
        }
        blockMin[block] = bMin;
        blockMax[block] = bMax;
    }

    private void recomputeGlobalRange() {
        double gMin = Double.POSITIVE_INFINITY;
        double gMax = Double.NEGATIVE_INFINITY;
        for (int b = 0; b < BLOCK_COUNT; b++) {
            if (blockMin[b] < gMin) gMin = blockMin[b];
            if (blockMax[b] > gMax) gMax = blockMax[b];
        }
        globalYMin = gMin;
        globalYMax = gMax;
    }

    private void publishRanges() {
        getAxisDescription(DIM_X).set(xAtLogical(0), 0.0);
        getAxisDescription(DIM_Y).set(globalYMin, globalYMax);
        fireInvalidated(ChartBits.DataSetData);
    }

    // publishRanges sets both ranges from the mipmap, where chart-fx would scan all 1,000,000 points per axis each
    // frame
    @Override
    public DataSet recomputeLimits(int dimIndex) {
        return this;
    }

    private double nextStep(boolean fxThread) {
        long x = fxThread ? rng : workerRng;
        x ^= x >>> 12;
        x ^= x << 25;
        x ^= x >>> 27;
        if (fxThread) {
            rng = x;
        } else {
            workerRng = x;
        }
        long bits = (x * 2685821657736338717L) >>> 11;
        return (bits * 0x1.0p-53) * 2.0 - 1.0;
    }

    /** X in samples before the newest, which is at 0 */
    static double xAtLogical(double index) {
        return index - (CAPACITY - 1);
    }

    double valueAtLogical(int index) {
        int phys = head + index;
        if (phys >= CAPACITY) {
            phys -= CAPACITY;
        }
        return values[phys];
    }

    /** Fast min/max over logical range [from, to) using mipmap blocks for interior full blocks. */
    void minMaxRange(int from, int to, double[] outMinMax) {
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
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
                double v = values[phys];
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
        return dimIndex == DIM_X ? xAtLogical(index) : valueAtLogical(index);
    }

    @Override
    public int getIndex(int dimIndex, double... value) {
        if (dimIndex == DIM_X && value.length > 0) {
            long idx = (long) Math.floor(value[0]) + (CAPACITY - 1);
            if (idx < 0) return 0;
            if (idx >= CAPACITY) return CAPACITY - 1;
            return (int) idx;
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

    private static final class Batch {
        final double[] values = new double[BATCH_CAPACITY];
        int count;
    }

    /**
     * Draws a {@link RandomWalkDataSet} with O(plot width) {@code gc.strokeLine} calls, from the min/max mipmap when
     * zoomed out and from the raw samples when zoomed in.
     */
    static final class MinMaxLineRenderer extends BasicDataSetRenderer {

        MinMaxLineRenderer(DataSet... dataSets) {
            super(dataSets);
            setDrawMarker(false);
        }

        @Override
        protected void render(GraphicsContext gc, DataSet dataSet, DataSetNode style) {
            if (!(dataSet instanceof RandomWalkDataSet walk)) {
                super.render(gc, dataSet, style);
                return;
            }
            int indexMin = Math.max(0, walk.getIndex(DIM_X, xMin) - 1);
            int indexMax = Math.min(walk.getDataCount(), walk.getIndex(DIM_X, xMax) + 2);
            int count = indexMax - indexMin;
            if (count <= 1) {
                return;
            }

            double plotWidth = Math.max(1.0, xAxis.getLength());
            gc.save();
            style.applyLineStrokeStyle(gc);

            if (count <= (int) (plotWidth * 2.0)) {
                double prevX = xAxis.getDisplayPosition(xAtLogical(indexMin));
                double prevY = yAxis.getDisplayPosition(walk.valueAtLogical(indexMin));
                for (int i = indexMin + 1; i < indexMax; i++) {
                    double px = xAxis.getDisplayPosition(xAtLogical(i));
                    double py = yAxis.getDisplayPosition(walk.valueAtLogical(i));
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
                walk.minMaxRange(from, to, minMaxScratch);
                double px = xAxis.getDisplayPosition(xAtLogical((from + to) * 0.5));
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

    private final double[] values;
    private final double[] blockMin;
    private final double[] blockMax;
    private final PhasedBuffer<Batch> staging = new PhasedBuffer<>(Batch::new);

    private int head;
    private double lastY;
    private double globalYMin;
    private double globalYMax;
    private long rng;

    private double workerY;
    private long workerRng;
    private volatile int rateHz = 100_000;
    private volatile boolean running;
    private volatile Thread worker;

}

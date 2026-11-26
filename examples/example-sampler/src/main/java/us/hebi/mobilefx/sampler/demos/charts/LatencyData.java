package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.renderer.LineStyle;
import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import io.fair_acc.dataset.events.ChartBits;
import io.fair_acc.dataset.spi.AbstractDataSet;
import io.fair_acc.dataset.utils.DoubleCircularBuffer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import org.HdrHistogram.Histogram;
import org.HdrHistogram.PercentileIterator;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * Wait-free, zero-per-sample-allocation data pipeline for the wakeup latency profiler.
 * <p>
 * A background daemon thread measures {@link Thread#sleep(long, int)} (and optionally a tiered spin wait) against a
 * target interval and records into a front/back {@link PhasedBuffer} backed by {@code WriterReaderPhaser} (no
 * {@code synchronized} monitors, scales from 1 kHz to MHz loops). Once per frame (~60 Hz), the FX thread swaps buffers,
 * merges the ready histograms and scope points into the charts, and resets the ready buffer.
 */
final class LatencyData {

    LatencyData(int scopeCapacity) {
        this.sleepScope = new RingTrace("Thread.sleep", scopeCapacity).addStyleClasses("sleep");
        this.spinScope = new RingTrace("Spin", scopeCapacity).addStyleClasses("spin");
        this.sleepPercentile = new ArrayTrace("Thread.sleep", PERCENTILE_CAPACITY).addStyleClasses("sleep");
        this.spinPercentile = new ArrayTrace("Spin", PERCENTILE_CAPACITY).addStyleClasses("spin");
        this.targetLine = new TargetLineTrace("Target").addStyleClasses("target");
    }

    RingTrace getSleepScope() {
        return sleepScope;
    }

    RingTrace getSpinScope() {
        return spinScope;
    }

    ArrayTrace getSleepPercentile() {
        return sleepPercentile;
    }

    ArrayTrace getSpinPercentile() {
        return spinPercentile;
    }

    TargetLineTrace getTargetLine() {
        return targetLine;
    }

    long getTotalSamples() {
        return sleepHistory.getTotalCount();
    }

    double getSleepP99Ms() {
        return sleepHistory.getTotalCount() == 0 ? 0.0 : sleepHistory.getValueAtPercentile(99.0) * 1e-6;
    }

    double getSpinP99Ms() {
        return spinHistory.getTotalCount() == 0 ? 0.0 : spinHistory.getValueAtPercentile(99.0) * 1e-6;
    }

    long getTargetNanos() {
        return targetNanos;
    }

    void setTargetNanos(long nanos) {
        this.targetNanos = Math.max(100_000L, nanos);
        updateTargetLine();
    }

    boolean isSpinEnabled() {
        return spinEnabled;
    }

    void setSpinEnabled(boolean enabled) {
        this.spinEnabled = enabled;
    }

    boolean isWorkerRunning() {
        return worker != null;
    }

    /**
     * Populates a deterministic preview run at rest so the page opens with realistic data and zero CPU load.
     */
    void loadPreview() {
        reset();
        double targetMs = targetNanos * 1e-6;
        // Deterministic LCG for reproducible snapshots and tests
        long seed = 0x5DEECE66DL;
        int samples = 1200;
        double dt = targetMs * 1e-3;
        for (int i = 0; i < samples; i++) {
            double t = i * dt;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            double u1 = ((seed >>> 33) & 0x7FFFFFFFL) / (double) 0x80000000L;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            double u2 = ((seed >>> 33) & 0x7FFFFFFFL) / (double) 0x80000000L;

            // Typical mobile/desktop OS sleep wakeup: ~1.35x-1.55x baseline + occasional scheduler spikes
            double sleepJitter = 0.38 * targetMs + 0.14 * targetMs * u1;
            if (u2 > 0.985) {
                sleepJitter += targetMs * (0.6 + 1.4 * u1);
            } else if (u2 > 0.92) {
                sleepJitter += targetMs * 0.25 * u1;
            }
            double sleepMs = targetMs + sleepJitter;

            // Tiered spin: hugs target tightly with tiny occasional OS preemption tail
            double spinJitter = 0.008 * targetMs + 0.015 * targetMs * u1;
            if (u2 > 0.992) {
                spinJitter += targetMs * (0.18 + 0.35 * u1);
            }
            double spinMs = targetMs + spinJitter;

            sleepScope.add(t, sleepMs);
            spinScope.add(t, spinMs);
            sleepHistory.recordValue(clampNanos((long) (sleepMs * 1e6)));
            spinHistory.recordValue(clampNanos((long) (spinMs * 1e6)));
        }
        rebuildPercentiles();
        sleepScope.publish();
        spinScope.publish();
        updateTargetLine();
    }

    /** Clears all traces and cumulative histograms. Call on FX thread. */
    void reset() {
        staging.swap().reset();
        sleepHistory.reset();
        spinHistory.reset();
        sleepScope.clear();
        spinScope.clear();
        sleepPercentile.clear();
        spinPercentile.clear();
        updateTargetLine();
    }

    /** Starts the background measurement thread. */
    void startWorker() {
        if (worker != null) {
            return;
        }
        running = true;
        var thread = new Thread(this::workerLoop, "mobilefx-latency-profiler");
        thread.setDaemon(true);
        worker = thread;
        thread.start();
    }

    /** Stops the background measurement thread immediately so zero CPU is used while paused or hidden. */
    void stopWorker() {
        running = false;
        var thread = worker;
        worker = null;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /**
     * Swaps front/back buffers on the FX thread once per frame and publishes new samples to the charts.
     *
     * @return {@code true} if any new samples were published
     */
    boolean drainToCharts() {
        Staging ready = staging.swap();
        if (ready.isEmpty()) {
            return false;
        }

        int n = ready.scopeCount;
        for (int i = 0; i < n; i++) {
            double t = ready.times[i];
            sleepScope.add(t, ready.sleepMs[i]);
            if (!Double.isNaN(ready.spinMs[i])) {
                spinScope.add(t, ready.spinMs[i]);
            }
        }
        if (ready.sleepHist.getTotalCount() > 0) {
            sleepHistory.add(ready.sleepHist);
        }
        if (ready.spinHist.getTotalCount() > 0) {
            spinHistory.add(ready.spinHist);
        }
        ready.reset();

        sleepScope.publish();
        spinScope.publish();
        rebuildPercentiles();
        updateTargetLine();
        return true;
    }

    private void workerLoop() {
        final long startNanos = System.nanoTime();
        while (running && !Thread.currentThread().isInterrupted()) {
            final long target = targetNanos;

            // 1. Measure OS sleep
            long t0 = System.nanoTime();
            sleepNanos(target);
            long t1 = System.nanoTime();
            long sleepDt = clampNanos(t1 - t0);

            if (!running) {
                break;
            }

            // 2. Measure tiered spin (optional)
            long spinDt = -1L;
            if (spinEnabled) {
                long s0 = System.nanoTime();
                spinNanos(target);
                long s1 = System.nanoTime();
                spinDt = clampNanos(s1 - s0);
            }

            if (!running) {
                break;
            }

            double elapsedSec = (System.nanoTime() - startNanos) * 1e-9;
            long crit = staging.enter();
            try {
                staging.active().record(elapsedSec, sleepDt, spinDt);
            } finally {
                staging.exit(crit);
            }
        }
    }

    private void rebuildPercentiles() {
        fillPercentileTrace(sleepHistory, sleepIterator, sleepPercentile);
        fillPercentileTrace(spinHistory, spinIterator, spinPercentile);
        sleepPercentile.publish();
        spinPercentile.publish();
    }

    private static void fillPercentileTrace(Histogram hist, PercentileIterator it, ArrayTrace target) {
        target.resetQuick();
        long total = hist.getTotalCount();
        if (total == 0) {
            return;
        }
        it.reset(PERCENTILE_TICKS_PER_HALF);
        while (it.hasNext()) {
            var v = it.next();
            double p = v.getPercentileLevelIteratedTo();
            if (p >= 100.0) {
                p = 100.0 * ((total - 1.0) / Math.max(1.0, total));
            }
            target.add(PercentileAxis.toAxisX(p), v.getValueIteratedTo() * 1e-6);
        }
    }

    private void updateTargetLine() {
        double maxX = 100.0;
        if (sleepPercentile.getDataCount() > 0) {
            maxX = Math.max(maxX, sleepPercentile.get(DataSet.DIM_X, sleepPercentile.getDataCount() - 1));
        }
        if (spinPercentile.getDataCount() > 0) {
            maxX = Math.max(maxX, spinPercentile.get(DataSet.DIM_X, spinPercentile.getDataCount() - 1));
        }
        double nextDecade = Math.pow(10.0, Math.ceil(Math.log10(maxX))) * 1.15;
        targetLine.set(1.0, Math.max(115.0, nextDecade), targetNanos * 1e-6);
    }

    private static void sleepNanos(long nanos) {
        try {
            Thread.sleep(nanos / 1_000_000L, (int) (nanos % 1_000_000L));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Tiered spin wait: parks when > 2 ms remain, yields when > 50 us remain, and uses {@link Thread#onSpinWait()}
     * for the final stretch. Checks interruption so stopping is immediate.
     */
    private static void spinNanos(long nanos) {
        final long deadline = System.nanoTime() + nanos;
        while (true) {
            final long remaining = deadline - System.nanoTime();
            if (remaining <= 50L) {
                return;
            }
            if (Thread.currentThread().isInterrupted()) {
                return;
            }
            if (remaining > 2_000_000L) {
                LockSupport.parkNanos(remaining - 2_000_000L);
            } else if (remaining > 50_000L) {
                Thread.yield();
            } else {
                Thread.onSpinWait();
            }
        }
    }

    private static long clampNanos(long nanos) {
        return Math.min(Math.max(nanos, MIN_NANOS), MAX_NANOS);
    }

    /** Per-frame staging buffer swapped via {@link PhasedBuffer}: accumulates every sample in HdrHistogram + scope batch. */
    private static final class Staging {

        void record(double elapsedSec, long sleepNanos, long spinNanos) {
            sleepHist.recordValue(sleepNanos);
            if (spinNanos >= 0) {
                spinHist.recordValue(spinNanos);
            }
            if (scopeCount < SCOPE_BATCH_CAPACITY) {
                times[scopeCount] = elapsedSec;
                sleepMs[scopeCount] = sleepNanos * 1e-6;
                spinMs[scopeCount] = spinNanos >= 0 ? spinNanos * 1e-6 : Double.NaN;
                scopeCount++;
            }
        }

        boolean isEmpty() {
            return sleepHist.getTotalCount() == 0 && spinHist.getTotalCount() == 0 && scopeCount == 0;
        }

        void reset() {
            scopeCount = 0;
            if (sleepHist.getTotalCount() > 0) {
                sleepHist.reset();
            }
            if (spinHist.getTotalCount() > 0) {
                spinHist.reset();
            }
        }

        private final Histogram sleepHist = new Histogram(MIN_NANOS, MAX_NANOS, HIST_DIGITS);
        private final Histogram spinHist = new Histogram(MIN_NANOS, MAX_NANOS, HIST_DIGITS);
        private final double[] times = new double[SCOPE_BATCH_CAPACITY];
        private final double[] sleepMs = new double[SCOPE_BATCH_CAPACITY];
        private final double[] spinMs = new double[SCOPE_BATCH_CAPACITY];
        private int scopeCount;

    }

    // ---- Datasets & fast GPU renderers ----

    /** Circular buffer trace for the live scope, published once per frame. */
    static final class RingTrace extends AbstractDataSet<RingTrace> {

        RingTrace(String name, int capacity) {
            super(name, 2);
            this.x = new DoubleCircularBuffer(capacity);
            this.y = new DoubleCircularBuffer(capacity);
        }

        void add(double xVal, double yVal) {
            x.put(xVal);
            y.put(yVal);
        }

        void publish() {
            recomputeLimits(DIM_X);
            recomputeLimits(DIM_Y);
            fireInvalidated(ChartBits.DataSetData);
        }

        void clear() {
            x.reset();
            y.reset();
            publish();
        }

        @Override
        public double get(int dimIndex, int index) {
            return dimIndex == DIM_X ? x.get(index) : y.get(index);
        }

        @Override
        public int getDataCount() {
            return x.available();
        }

        @Override
        public DataSet set(DataSet other, boolean copy) {
            throw new UnsupportedOperationException();
        }

        private final DoubleCircularBuffer x;
        private final DoubleCircularBuffer y;

    }

    /** Reusable primitive array trace for percentile curves (zero allocation per frame). */
    static final class ArrayTrace extends AbstractDataSet<ArrayTrace> {

        ArrayTrace(String name, int initialCapacity) {
            super(name, 2);
            this.x = new double[initialCapacity];
            this.y = new double[initialCapacity];
        }

        void resetQuick() {
            size = 0;
        }

        void add(double xVal, double yVal) {
            if (size == x.length) {
                int next = x.length * 2;
                x = java.util.Arrays.copyOf(x, next);
                y = java.util.Arrays.copyOf(y, next);
            }
            x[size] = xVal;
            y[size] = yVal;
            size++;
        }

        void publish() {
            recomputeLimits(DIM_X);
            recomputeLimits(DIM_Y);
            fireInvalidated(ChartBits.DataSetData);
        }

        void clear() {
            size = 0;
            publish();
        }

        @Override
        public double get(int dimIndex, int index) {
            return dimIndex == DIM_X ? x[index] : y[index];
        }

        @Override
        public int getDataCount() {
            return size;
        }

        @Override
        public DataSet set(DataSet other, boolean copy) {
            throw new UnsupportedOperationException();
        }

        private double[] x;
        private double[] y;
        private int size;

    }

    /** Two-point horizontal reference line for the target wakeup latency. */
    static final class TargetLineTrace extends AbstractDataSet<TargetLineTrace> {

        TargetLineTrace(String name) {
            super(name, 2);
        }

        void set(double x0, double x1, double yVal) {
            this.x0 = x0;
            this.x1 = x1;
            this.y = yVal;
            recomputeLimits(DIM_X);
            recomputeLimits(DIM_Y);
            fireInvalidated(ChartBits.DataSetData);
        }

        @Override
        public double get(int dimIndex, int index) {
            if (dimIndex == DIM_X) {
                return index == 0 ? x0 : x1;
            }
            return y;
        }

        @Override
        public int getDataCount() {
            return 2;
        }

        @Override
        public DataSet set(DataSet other, boolean copy) {
            throw new UnsupportedOperationException();
        }

        private double x0 = 1.0;
        private double x1 = 115.0;
        private double y = 1.0;

    }

    /**
     * Fast GPU-only scatter renderer: draws each sample as a crisp {@code fillRect} quad with zero Marlin software
     * path rasterization, and draws a dot in the legend.
     */
    static final class FastPointsRenderer extends BasicDataSetRenderer {

        FastPointsRenderer(DataSet... dataSets) {
            super(dataSets);
            setPolyLineStyle(LineStyle.NONE);
            setDrawMarker(true);
        }

        @Override
        protected void drawMarkers(GraphicsContext gc, DataSetNode style, double[] x, double[] y, int length) {
            gc.setFill(style.getLineColor());
            final double size = POINT_SIZE;
            final double half = size * 0.5;
            for (int i = 0; i < length; i++) {
                gc.fillRect(x[i] - half, y[i] - half, size, size);
            }
        }

        @Override
        public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
            var gc = canvas.getGraphicsContext2D();
            gc.setFill(style.getLineColor());
            gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
            return true;
        }

        private static final double POINT_SIZE = 2.5;

    }

    /**
     * Fast GPU-only line renderer with circular dot legend symbols (uses {@link BasicDataSetRenderer}'s individual
     * {@code gc.strokeLine} GPU fast path).
     */
    static final class FastLineRenderer extends BasicDataSetRenderer {

        FastLineRenderer(DataSet... dataSets) {
            super(dataSets);
            setDrawMarker(false);
        }

        @Override
        public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
            var gc = canvas.getGraphicsContext2D();
            gc.setFill(style.getLineColor());
            gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
            return true;
        }

    }

    private static final long MIN_NANOS = 1_000L; // 1 us
    private static final long MAX_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final int HIST_DIGITS = 2;
    private static final int PERCENTILE_TICKS_PER_HALF = 25;
    private static final int PERCENTILE_CAPACITY = 1024;
    private static final int SCOPE_BATCH_CAPACITY = 2048;

    private final RingTrace sleepScope;
    private final RingTrace spinScope;
    private final ArrayTrace sleepPercentile;
    private final ArrayTrace spinPercentile;
    private final TargetLineTrace targetLine;

    private final PhasedBuffer<Staging> staging = new PhasedBuffer<>(Staging::new);
    private final Histogram sleepHistory = new Histogram(MIN_NANOS, MAX_NANOS, HIST_DIGITS);
    private final Histogram spinHistory = new Histogram(MIN_NANOS, MAX_NANOS, HIST_DIGITS);
    private final PercentileIterator sleepIterator = new PercentileIterator(sleepHistory, PERCENTILE_TICKS_PER_HALF);
    private final PercentileIterator spinIterator = new PercentileIterator(spinHistory, PERCENTILE_TICKS_PER_HALF);

    private volatile long targetNanos = 1_000_000L; // 1 ms default
    private volatile boolean spinEnabled = true;
    private volatile boolean running;
    private volatile Thread worker;

}

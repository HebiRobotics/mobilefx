package us.hebi.mobilefx.sampler.apps.charts;

import java.nio.IntBuffer;
import java.util.concurrent.locks.LockSupport;

/**
 * One run of the live spectrogram. The FX thread appends the samples it drains. One analysis thread turns every hop of
 * at most {@link #FFT_SIZE} samples into a column of ARGB pixels, one per row of the image. The FX thread copies the
 * new columns into its image.
 * <p>
 * Both handoffs are single-producer single-consumer rings with volatile counters, so neither side waits for the other:
 * <ul>
 * <li>the FX thread drops samples when the input ring is full,
 * <li>the analysis thread parks when it has no hop to read or no free column slot to write.
 * </ul>
 * A run is started once and never restarted, so a thread still finishing a column after {@link #stop()} only writes
 * into its own rings.
 */
final class SpectrogramAnalysis {

    static final int FFT_SIZE = 4096; // 11.7 Hz bins at 48 kHz
    static final double MIN_HZ = 50;
    static final double MAX_HZ = 20_000;
    static final double MIN_DB = -100;
    static final double MAX_DB = -20;

    private static final int INPUT_CAPACITY = 1 << 14; // 341 ms at 48 kHz
    static final int RING_COLUMNS = 64;

    /** An analysis of one column per {@code hop} samples, of {@code rows} rows on the log frequency axis. */
    SpectrogramAnalysis(int sampleRate, int[] colors, int hop, int rows) {
        this.colors = colors;
        this.hop = hop;
        this.rows = rows;
        columns = new int[RING_COLUMNS * rows];
        fft = new RealFft(FFT_SIZE);
        window = new float[FFT_SIZE];
        for (int i = 0; i < FFT_SIZE; i++) {
            // periodic Hann
            window[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / FFT_SIZE));
        }
        // a full-scale sine peaks at (N/4)^2 through the Hann window
        powerToFullScale = 16.0 / ((double) FFT_SIZE * FFT_SIZE);

        // row 0 is the top of the image, rows are evenly spaced on a log axis from MAX_HZ down to MIN_HZ
        double binHz = (double) sampleRate / FFT_SIZE;
        int lastBin = FFT_SIZE / 2;
        rowFirstBin = new int[rows];
        rowLastBin = new int[rows];
        rowFraction = new float[rows];
        for (int row = 0; row < rows; row++) {
            double hiBin = getFrequencyAt(row / (double) rows) / binHz;
            double loBin = getFrequencyAt((row + 1) / (double) rows) / binHz;
            int first = (int) Math.ceil(loBin);
            int last = (int) Math.floor(hiBin);
            if (loBin > lastBin) {
                // above Nyquist at a low sample rate, the row stays at the floor color
                rowFirstBin[row] = -1;
            } else if (last > first) {
                // a row spanning bins takes their maximum
                rowFirstBin[row] = Math.min(first, lastBin - 1);
                rowLastBin[row] = Math.min(last, lastBin);
            } else {
                // a row between two bins interpolates at its center
                double center = Math.min(Math.sqrt(loBin * hiBin), lastBin - 1);
                int bin = (int) center;
                rowFirstBin[row] = bin;
                rowLastBin[row] = bin;
                rowFraction[row] = (float) (center - bin);
            }
        }

        // the color level of a raw power without a log per row: the power at which each level starts, and the level at
        // the start of each run of floats that share their top 16 bits, which spans less than a level
        int levels = colors.length;
        thresholds = new float[levels + 1];
        for (int level = 1; level < levels; level++) {
            double db = MIN_DB + level * (MAX_DB - MIN_DB) / (levels - 1);
            double power = Math.pow(10, db / 10) / powerToFullScale;
            float threshold = (float) power;
            thresholds[level] = threshold < power ? Math.nextUp(threshold) : threshold;
        }
        // no level above the top one, also for an infinite power
        thresholds[levels] = Float.NaN;
        levelAtBits = new byte[1 << 15];
        for (int bits = 0, level = 0; bits < levelAtBits.length; bits++) {
            float start = Float.intBitsToFloat(bits << 16);
            while (level < levels - 1 && start >= thresholds[level + 1]) {
                level++;
            }
            // a NaN power at the floor
            levelAtBits[bits] = (byte) (Float.isNaN(start) ? 0 : level);
        }
    }

    /** Returns the color level of a raw power, which is {@code 10 log10(power)} rounded down on the dB scale. */
    int getLevel(float power) {
        int level = levelAtBits[Float.floatToRawIntBits(power) >>> 16 & 0x7FFF] & 0xFF;
        return power >= thresholds[level + 1] ? level + 1 : level;
    }

    /** Returns the frequency in Hz at a fraction of the height, measured from the top. */
    static double getFrequencyAt(double fromTop) {
        return MAX_HZ * Math.pow(MIN_HZ / MAX_HZ, fromTop);
    }

    void start() {
        var thread = new Thread(this::runAnalysis, "mobilefx-spectrogram");
        thread.setDaemon(true);
        worker = thread;
        thread.start();
    }

    /** Stops the analysis thread without waiting for it. A column it is still computing goes nowhere. */
    void stop() {
        running = false;
        LockSupport.unpark(worker);
    }

    Thread getWorker() {
        return worker;
    }

    /** Appends drained samples on the FX thread, wait-free, and drops what does not fit. */
    void append(float[] samples, int count) {
        long head = inputHead;
        int room = INPUT_CAPACITY - (int) (head - inputTail);
        int n = Math.min(count, room);
        int mask = INPUT_CAPACITY - 1;
        for (int i = 0; i < n; i++) {
            input[(int) (head + i) & mask] = samples[i];
        }
        inputHead = head + n;
        dropped += count - n;
        LockSupport.unpark(worker);
    }

    long getDroppedSamples() {
        return dropped;
    }

    int getHop() {
        return hop;
    }

    int getRows() {
        return rows;
    }

    /**
     * Copies the columns computed since the last call into an image of {@code width} columns of {@link #getRows()}
     * rows, on the FX thread. It starts at column {@code x} and stops at the image's right edge, so the copied columns
     * are one strip.
     *
     * @return the number of columns copied, the rest stay for the next call
     */
    int drainColumns(IntBuffer image, int width, int x) {
        long from = consumed;
        int count = (int) Math.min(written - from, width - x);
        for (int i = 0; i < count; i++, x++) {
            int src = (int) ((from + i) % RING_COLUMNS) * rows;
            for (int row = 0, dst = x; row < rows; row++, dst += width) {
                image.put(dst, columns[src + row]);
            }
        }
        consumed = from + count;
        if (count > 0) {
            LockSupport.unpark(worker);
        }
        return count;
    }

    private void runAnalysis() {
        while (running) {
            if (inputHead - inputTail >= hop && written - consumed < RING_COLUMNS) {
                computeColumn();
            } else {
                LockSupport.park(this);
            }
        }
    }

    /** Fills the frame's history with the tail of these samples, before the first column. */
    void prime(float[] samples) {
        int count = Math.min(FFT_SIZE - hop, samples.length);
        System.arraycopy(samples, samples.length - count, frame, FFT_SIZE - count, count);
    }

    /** Reads one hop from the input ring and writes its column, on the analysis thread or a test's. */
    void computeColumn() {
        System.arraycopy(frame, hop, frame, 0, FFT_SIZE - hop);
        long tail = inputTail;
        int mask = INPUT_CAPACITY - 1;
        for (int i = 0; i < hop; i++) {
            frame[FFT_SIZE - hop + i] = input[(int) (tail + i) & mask];
        }
        inputTail = tail + hop;

        for (int i = 0; i < FFT_SIZE; i++) {
            windowed[i] = frame[i] * window[i];
        }
        fft.computePowerSpectrum(windowed, power);

        long column = written;
        int dst = (int) (column % RING_COLUMNS) * rows;
        for (int row = 0; row < rows; row++) {
            int first = rowFirstBin[row];
            int last = rowLastBin[row];
            float p;
            if (first < 0) {
                columns[dst + row] = colors[0];
                continue;
            } else if (last > first) {
                p = power[first];
                for (int bin = first + 1; bin <= last; bin++) {
                    p = Math.max(p, power[bin]);
                }
            } else {
                float f = rowFraction[row];
                p = power[first] + f * (power[first + 1] - power[first]);
            }
            columns[dst + row] = colors[getLevel(p)];
        }
        written = column + 1;
    }

    int getAvailableSamples() {
        return (int) (inputHead - inputTail);
    }

    long getWrittenColumns() {
        return written;
    }

    private final int[] colors;
    private final int hop;
    private final int rows;
    private final RealFft fft;
    private final float[] window;
    private final double powerToFullScale;
    private final int[] rowFirstBin;
    private final int[] rowLastBin;
    private final float[] rowFraction;
    private final float[] thresholds;
    private final byte[] levelAtBits;

    private final float[] frame = new float[FFT_SIZE];
    private final float[] windowed = new float[FFT_SIZE];
    private final float[] power = new float[FFT_SIZE / 2 + 1];

    private final float[] input = new float[INPUT_CAPACITY];
    private volatile long inputHead; // FX thread
    private volatile long inputTail; // analysis thread
    private long dropped; // FX thread

    private final int[] columns;
    private volatile long written; // analysis thread
    private volatile long consumed; // FX thread

    private volatile boolean running = true;
    private volatile Thread worker;

}

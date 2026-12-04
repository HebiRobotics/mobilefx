package us.hebi.mobilefx.sampler.apps.charts;

import javafx.scene.Scene;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The live spectrogram: a sine ends up in its row, a column allocates nothing, the analysis thread parks while idle
 * and ends on stop, the FX thread only copies columns. With {@code -Dmobilefx.benchmarks=true} it logs the cost per
 * column and per frame.
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class SpectrogramTest {

    @Test
    public void aSineLandsInItsRow() {
        for (double hz : new double[]{100, 1_000, 8_000}) {
            var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
            // -60 dBFS, below the top of the color range, over a full frame of hops
            for (int i = 0; i < FRAME_HOPS; i++) {
                analysis.append(sine(hz, 0.001, i * HOP, HOP), HOP);
                analysis.computeColumn();
            }
            var image = IntBuffer.allocate(COLUMNS * ROWS);
            assertEquals(FRAME_HOPS, analysis.drainColumns(image, COLUMNS, 0));

            // the middle of the brightest rows, at low frequencies several rows share a bin
            int first = 0;
            int last = 0;
            int brightestLevel = -1;
            for (int row = 0; row < ROWS; row++) {
                int level = level(image.get(row * COLUMNS + FRAME_HOPS - 1));
                if (level > brightestLevel) {
                    first = last = row;
                    brightestLevel = level;
                } else if (level == brightestLevel) {
                    last = row;
                }
            }
            int brightest = (first + last) / 2;
            double fromTop = Math.log(hz / SpectrogramAnalysis.MAX_HZ) / Math.log(SpectrogramAnalysis.MIN_HZ / SpectrogramAnalysis.MAX_HZ);
            int expected = (int) (fromTop * ROWS);
            assertEquals(expected, brightest, 2, hz + " Hz");
            // -60 dBFS is half way up the -100..-20 dB range
            assertEquals(127, brightestLevel, 8, hz + " Hz level");
            assertEquals(0, level(image.get(FRAME_HOPS - 1)), "nothing at 20 kHz");
        }
    }

    @Test
    public void rowsAboveNyquistStayDark() {
        // a 16 kHz headset microphone, noise fills every bin up to 8 kHz
        var analysis = new SpectrogramAnalysis(16_000, SpectrogramView.COLORS, HOP, ROWS);
        var random = new Random(1);
        float[] noise = new float[HOP];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < noise.length; j++) {
                noise[j] = (float) (0.5 * random.nextGaussian());
            }
            analysis.append(noise, noise.length);
            analysis.computeColumn();
        }
        var image = IntBuffer.allocate(COLUMNS * ROWS);
        assertEquals(4, analysis.drainColumns(image, COLUMNS, 0));
        assertEquals(0, level(image.get(3)), "nothing at 20 kHz");
        int below = (int) (Math.log(7_000 / SpectrogramAnalysis.MAX_HZ)
                / Math.log(SpectrogramAnalysis.MIN_HZ / SpectrogramAnalysis.MAX_HZ) * ROWS);
        assertTrue(level(image.get(below * COLUMNS + 3)) > 0, "noise at 7 kHz");
    }

    // the first columns saw a zero-filled frame, a bright bar at the preview's left edge
    @Test
    public void aPrimedPreviewStartsWithoutAnEdge() {
        // whole cycles, so the end continues into the start
        float[] samples = sine(1_500, 0.01, 0, 40 * HOP);
        int[] plain = previewLevels(samples, false);
        int[] primed = previewLevels(samples, true);
        int steady = 20;
        long unprimedEdge = levelDistance(plain, 0, steady);
        long primedEdge = levelDistance(primed, 0, steady);
        assertTrue(primedEdge * 4 < unprimedEdge, "edge " + primedEdge + " primed, " + unprimedEdge + " not");
    }

    private static int[] previewLevels(float[] samples, boolean prime) {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        if (prime) {
            analysis.prime(samples);
        }
        int columns = samples.length / HOP;
        float[] hop = new float[HOP];
        for (int from = 0; from + HOP <= samples.length; from += HOP) {
            System.arraycopy(samples, from, hop, 0, HOP);
            analysis.append(hop, HOP);
            analysis.computeColumn();
        }
        var image = IntBuffer.allocate(COLUMNS * ROWS);
        assertEquals(columns, analysis.drainColumns(image, COLUMNS, 0));
        int[] levels = new int[columns * ROWS];
        for (int column = 0; column < columns; column++) {
            for (int row = 0; row < ROWS; row++) {
                levels[column * ROWS + row] = level(image.get(row * COLUMNS + column));
            }
        }
        return levels;
    }

    private static long levelDistance(int[] levels, int a, int b) {
        long sum = 0;
        for (int row = 0; row < ROWS; row++) {
            sum += Math.abs(levels[a * ROWS + row] - levels[b * ROWS + row]);
        }
        return sum;
    }

    @Test
    public void theLevelTableMatchesTheLogOfThePower() {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        double toFullScale = 16.0 / ((double) SpectrogramAnalysis.FFT_SIZE * SpectrogramAnalysis.FFT_SIZE);
        double range = SpectrogramAnalysis.MAX_DB - SpectrogramAnalysis.MIN_DB;
        double scale = (SpectrogramView.COLORS.length - 1) / range;
        var random = new Random(1);
        int checked = 0;
        for (int i = 0; i < 200_000; i++) {
            // across the color range and 20 dB past either end
            double db = SpectrogramAnalysis.MIN_DB - 20 + random.nextDouble() * (range + 40);
            float power = (float) (Math.pow(10, db / 10) / toFullScale);
            double position = (10 * Math.log10(power * toFullScale + 1e-30) - SpectrogramAnalysis.MIN_DB) * scale;
            if (Math.abs(position - Math.rint(position)) < 1e-6) {
                // on a level's edge, where the log's rounding decides
                continue;
            }
            int expected = Math.clamp((int) position, 0, SpectrogramView.COLORS.length - 1);
            assertEquals(expected, analysis.levelOf(power), db + " dB");
            checked++;
        }
        assertTrue(checked > 199_000, checked + " checked");
        assertEquals(0, analysis.levelOf(0));
    }

    // an infinite power's level was one past the color table
    @Test
    public void anInfiniteOrNanPowerHasAColor() {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        assertEquals(0, analysis.levelOf(Float.NaN), "the floor");
        assertEquals(SpectrogramView.COLORS.length - 1, analysis.levelOf(Float.POSITIVE_INFINITY), "the top");
        assertEquals(SpectrogramView.COLORS.length - 1, analysis.levelOf(Float.MAX_VALUE), "the top");
    }

    @Test
    public void aColumnAllocatesNothing() {
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        var image = IntBuffer.allocate(COLUMNS * ROWS);
        float[] hop = sine(440, 0.1, 0, HOP);
        int x = 0;
        for (int i = 0; i < 20_000; i++) {
            analysis.append(hop, hop.length);
            analysis.computeColumn();
            x = (x + analysis.drainColumns(image, COLUMNS, x)) % COLUMNS;
        }
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < 1_000; i++) {
            analysis.append(hop, hop.length);
            analysis.computeColumn();
            x = (x + analysis.drainColumns(image, COLUMNS, x)) % COLUMNS;
        }
        long bytes = threads.getCurrentThreadAllocatedBytes() - before;
        assertTrue(bytes < 1_000, "allocated " + bytes + " bytes over 1000 columns");
    }

    @Test
    public void theAnalysisThreadParksWhileIdleAndEndsOnStop() throws Exception {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        analysis.start();
        var worker = analysis.getWorker();
        var image = IntBuffer.allocate(COLUMNS * ROWS);
        analysis.append(sine(440, 0.1, 0, 8 * HOP), 8 * HOP);
        awaitColumns(analysis, 8);
        assertEquals(8, analysis.drainColumns(image, COLUMNS, 0));
        FxTester.waitFor(5, TimeUnit.SECONDS, () -> worker.getState() == Thread.State.WAITING);
        assertEquals(0, analysis.getAvailableSamples(), "all hops read");

        analysis.stop();
        worker.join(5_000);
        assertFalse(worker.isAlive(), "ended on stop");
    }

    @Test
    public void aFullColumnRingHoldsTheInputBack() throws Exception {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        analysis.start();
        try {
            // the input ring holds 32 hops, the column ring 64 columns
            float[] samples = sine(440, 0.1, 0, 40 * HOP);
            analysis.append(samples, samples.length);
            assertEquals(8 * HOP, analysis.getDroppedSamples(), "dropped past the input ring");
            awaitColumns(analysis, 32);
            analysis.append(samples, 32 * HOP);
            awaitColumns(analysis, 64);
            analysis.append(samples, 32 * HOP);
            FxTester.waitFor(5, TimeUnit.SECONDS, () -> analysis.getWorker().getState() == Thread.State.WAITING);
            assertEquals(64, analysis.getWrittenColumns(), "no slot written before it is drained");
            assertEquals(32 * HOP, analysis.getAvailableSamples(), "the input waits");

            var image = IntBuffer.allocate(COLUMNS * ROWS);
            assertEquals(64, analysis.drainColumns(image, COLUMNS, 0));
            awaitColumns(analysis, 96);
        } finally {
            analysis.stop();
        }
    }

    @Test
    public void aWrapFramesColumnsStopAtTheRightEdge() {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        float[] hop = sine(440, 0.1, 0, HOP);
        for (int i = 0; i < 5; i++) {
            analysis.append(hop, hop.length);
            analysis.computeColumn();
        }
        // a strip up to the edge and the rest from the left next frame, never the whole image
        var image = IntBuffer.allocate(COLUMNS * ROWS);
        assertEquals(2, analysis.drainColumns(image, COLUMNS, COLUMNS - 2));
        assertEquals(3, analysis.drainColumns(image, COLUMNS, 0));
    }

    @FxTest
    public void aColorBarBesideThePlotReadsInDbfs() throws Exception {
        var page = show();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(page.getContent().getScene());
        var chart = page.getSpectrogramChart();
        var bar = chart.lookup(".color-bar");
        assertNotNull(bar, "a color bar");
        assertEquals(chart.getPlotArea().getHeight(), bar.getLayoutBounds().getHeight(), 1, "as tall as the plot");
        var texts = bar.lookupAll("Text").stream().map(node -> ((Text) node).getText()).toList();
        assertEquals(List.of("-20", "-60", "-100", "dBFS"), texts);
    }

    @FxTest
    public void thePreviewShowsBeforeARunWithoutAThread() throws Exception {
        var page = show();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(page.getContent().getScene());
        assertFalse(spectrogram.isRunning(), "no analysis thread");
        // the preview wave's 196 Hz fundamental in the newest column
        int row = (int) (Math.log(196 / SpectrogramAnalysis.MAX_HZ)
                / Math.log(SpectrogramAnalysis.MIN_HZ / SpectrogramAnalysis.MAX_HZ) * ROWS);
        int newest = (spectrogram.getHead() + COLUMNS - 1) % COLUMNS;
        assertTrue(level(spectrogram.getImage().getPixelReader().getArgb(newest, row)) > 64, "the preview's voice");
    }

    // a start kept the preview's image, which scrolled on beside the microphone's columns
    @FxTest
    public void aStartClearsThePreview() throws Exception {
        var page = show();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(page.getContent().getScene());
        spectrogram.start(RATE);
        try {
            assertEquals(0, spectrogram.getHead(), "the first column");
            var reader = spectrogram.getImage().getPixelReader();
            for (int x = 0; x < COLUMNS; x++) {
                int column = x;
                for (int y = 0; y < ROWS; y++) {
                    int row = y;
                    assertEquals(SpectrogramView.COLORS[0], reader.getArgb(x, y),
                            () -> "the floor at " + column + ", " + row);
                }
            }
        } finally {
            spectrogram.stop();
        }
    }

    // a start after a pause cleared the captured columns along with the preview
    @FxTest
    public void aStartAfterAPauseKeepsTheCapturedColumns() throws Exception {
        var page = show();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(page.getContent().getScene());
        spectrogram.start(RATE);
        try {
            float[] samples = sine(1_000, 0.01, 0, 3 * HOP);
            spectrogram.append(samples, samples.length);
            awaitColumns(spectrogram.getAnalysis(), 3);
            spectrogram.update();
            spectrogram.stop();
            spectrogram.start(RATE);
            assertEquals(3, spectrogram.getHead(), "the captured columns");
            // 1 kHz sits half way up the log axis
            assertNotEquals(SpectrogramView.COLORS[0], spectrogram.getImage().getPixelReader().getArgb(2, ROWS / 2));
        } finally {
            spectrogram.stop();
        }
    }

    @FxTest
    public void theImageKeepsItsSizeAndColumnsOnAResize() throws Exception {
        var page = show();
        var scene = page.getContent().getScene();
        var spectrogram = page.getSpectrogram();
        var plot = page.getSpectrogramChart().getPlotArea();
        FxTester.settle(scene);
        var image = spectrogram.getImage();
        assertEquals(COLUMNS, (int) image.getWidth());
        assertEquals(ROWS, (int) image.getHeight());

        spectrogram.start(RATE);
        int before = spectrogram.getHead();
        try {
            float[] samples = sine(1_000, 0.01, 0, 3 * HOP);
            spectrogram.append(samples, samples.length);
            awaitColumns(spectrogram.getAnalysis(), 3);
            // a second frame for the columns past the image's right edge
            spectrogram.update();
            spectrogram.update();
            double width = plot.getWidth();
            // a rotation's new width
            FxTester.runAndWait(() -> scene.getWindow().setWidth(scene.getWindow().getWidth() + 200));
            FxTester.settle(scene);
            assertNotEquals(width, plot.getWidth(), "resized");
            assertSame(image, spectrogram.getImage(), "the same image");
            assertEquals((before + 3) % COLUMNS, spectrogram.getHead(), "its columns kept");
            assertNotEquals(SpectrogramView.COLORS[0], image.getPixelReader().getArgb((before + 2) % COLUMNS, ROWS / 2));
        } finally {
            spectrogram.stop();
        }
    }

    @FxTest
    public void theFxThreadCopiesNewColumnsWithoutALayout() throws Exception {
        var page = show();
        var scene = page.getContent().getScene();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(scene);
        assertTrue(FxTester.isAtRest(scene), "at rest before a run");
        assertSame(scene, page.getSpectrogramChart().getScene(), "shown under the waveform");

        spectrogram.start(RATE);
        var worker = spectrogram.getAnalysis().getWorker();
        int before = spectrogram.getHead();
        try {
            int hop = spectrogram.getAnalysis().getHop();
            float[] samples = sine(1_000, 0.01, 0, 3 * hop);
            spectrogram.append(samples, samples.length);
            awaitColumns(spectrogram.getAnalysis(), 3);
            // a second frame for the columns past the image's right edge
            spectrogram.update();
            spectrogram.update();
            assertEquals((before + 3) % COLUMNS, spectrogram.getHead(), "three columns copied");
            assertFalse(scene.getRoot().isNeedsLayout(), "scrolling needs no layout");
            // 1 kHz sits half way up the log axis
            var image = spectrogram.getImage();
            assertNotEquals(SpectrogramView.COLORS[0], image.getPixelReader().getArgb((before + 2) % COLUMNS, ROWS / 2));
        } finally {
            spectrogram.stop();
        }
        worker.join(5_000);
        assertFalse(worker.isAlive(), "ended on stop");
        assertFalse(page.isWorkerRunning());
    }

    @FxTest
    @EnabledIfSystemProperty(named = "mobilefx.benchmarks", matches = "true")
    public void logsCostPerColumnAndPerFrame() throws Exception {
        var analysis = new SpectrogramAnalysis(RATE, SpectrogramView.COLORS, HOP, ROWS);
        // the view's direct buffer
        var image = ByteBuffer.allocateDirect(COLUMNS * ROWS * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        float[] hop = sine(440, 0.1, 0, HOP);
        int columns = 20_000;
        long columnNanos = 0;
        long drainNanos = 0;
        for (int round = 0; round < 2; round++) {
            int x = 0;
            long compute = 0;
            long drain = 0;
            for (int i = 0; i < columns; i++) {
                long start = System.nanoTime();
                analysis.append(hop, hop.length);
                analysis.computeColumn();
                long mid = System.nanoTime();
                x = (x + analysis.drainColumns(image, COLUMNS, x)) % COLUMNS;
                long end = System.nanoTime();
                compute += mid - start;
                drain += end - mid;
            }
            columnNanos = compute / columns;
            drainNanos = drain / columns;
        }

        // the FX side of a frame as the page's timer runs it, the tester steps frames faster than real time, so the
        // analysis thread is saturated and the input ring drops samples
        var page = show();
        var scene = page.getContent().getScene();
        var spectrogram = page.getSpectrogram();
        FxTester.settle(scene);
        float[] preview = sine(440, 0.1, 0, SpectrogramView.WINDOW);
        long previewNanos = 0;
        for (int round = 0; round < 5; round++) {
            long start = System.nanoTime();
            spectrogram.showPreview(preview, RATE);
            previewNanos = System.nanoTime() - start;
        }
        spectrogram.start(RATE);
        float[] frame = sine(440, 0.1, 0, RATE / 60);
        int frames = 600;
        long updateNanos = 0;
        long updateBytes = 0;
        long pulseNanos = 0;
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        try {
            for (int i = 0; i < frames; i++) {
                long bytes = threads.getCurrentThreadAllocatedBytes();
                long start = System.nanoTime();
                spectrogram.append(frame, frame.length);
                spectrogram.update();
                long mid = System.nanoTime();
                bytes = threads.getCurrentThreadAllocatedBytes() - bytes;
                FxTester.advance(Duration.millis(1000.0 / 60));
                long end = System.nanoTime();
                if (i >= frames / 2) {
                    updateNanos += mid - start;
                    updateBytes += bytes;
                    pulseNanos += end - mid;
                }
            }
        } finally {
            spectrogram.stop();
        }
        System.out.printf("spectrogram: %d ns per column (FFT %d, %d rows), copy %d ns per column, FX update %d ns and %d B per frame, pulse %d us per frame, preview %d us (JVM, headless)%n",
                columnNanos, SpectrogramAnalysis.FFT_SIZE, ROWS, drainNanos,
                updateNanos / (frames / 2), updateBytes / (frames / 2), pulseNanos / (frames / 2) / 1000, previewNanos / 1000);
    }

    @Test
    public void axesReadInHertzAndSeconds() {
        assertEquals("100", SpectrogramView.formatHz(100.00000001));
        assertEquals("1k", SpectrogramView.formatHz(999.9999));
        assertEquals("10k", SpectrogramView.formatHz(10_000));
        assertEquals("-2.5", SpectrogramView.formatSeconds(-2.5));
        assertEquals("0", SpectrogramView.formatSeconds(-0.0));
    }

    // the analysis thread runs in real time, also under a @FxTest's stepped frames
    private static void awaitColumns(SpectrogramAnalysis analysis, long columns) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (analysis.getWrittenColumns() < columns) {
            if (System.nanoTime() > deadline) {
                fail("only " + analysis.getWrittenColumns() + " of " + columns + " columns within 5 s");
            }
            Thread.onSpinWait();
        }
    }

    // the color level of a pixel, its index in the color table
    private static int level(int argb) {
        for (int i = 0; i < SpectrogramView.COLORS.length; i++) {
            if (SpectrogramView.COLORS[i] == argb) {
                return i;
            }
        }
        throw new AssertionError("not a spectrogram color: " + Integer.toHexString(argb));
    }

    private static float[] sine(double hz, double amplitude, int offset, int count) {
        float[] samples = new float[count];
        for (int i = 0; i < count; i++) {
            samples[i] = (float) (amplitude * Math.sin(2 * Math.PI * hz * (offset + i) / RATE));
        }
        return samples;
    }

    // the Live Charts on Audio with a granted microphone, as on a phone
    private static ChartsPage show() throws Exception {
        Shell shell = FxTester.runAndWait(() -> ChartsPage.create(new ChartsDemoTest.FakeMicrophone(PermissionStatus.GRANTED)));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return (ChartsPage) shell.getCurrentPage();
    }

    private static final int RATE = 48_000;
    private static final int HOP = SpectrogramView.HOP;
    private static final int ROWS = SpectrogramView.ROWS;
    private static final int COLUMNS = SpectrogramView.COLUMNS;
    private static final int FRAME_HOPS = SpectrogramAnalysis.FFT_SIZE / HOP;

}

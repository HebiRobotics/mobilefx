package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.dataset.DataSet;
import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the high-rate charts demo ({@link ChartsPage}): opens at rest on Latency, pauses worker and timer on
 * stop/switch/hide/close, handles 1,000,000-point random walk streaming & mipmap queries, supports mobile touch zoom/
 * reset without hijacking page scroll, and passes {@link SlowPaths#assertNone}.
 */
public class ChartsDemoTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    @Test
    public void percentileAxisMapsAndInvertsCleanly() {
        assertEquals(1.0, PercentileAxis.toAxisX(0.0), 1e-9);
        assertEquals(2.0, PercentileAxis.toAxisX(50.0), 1e-9);
        assertEquals(10.0, PercentileAxis.toAxisX(90.0), 1e-9);
        assertEquals(100.0, PercentileAxis.toAxisX(99.0), 1e-9);
        assertEquals(1000.0, PercentileAxis.toAxisX(99.9), 1e-9);
        assertEquals(99.9, PercentileAxis.fromAxisX(1000.0), 1e-9);
        assertEquals("99.9", PercentileAxis.formatPercentile(99.9));
    }

    @Test
    public void randomWalkHoldsOneMillionPointsAndMipmapMatchesExactMinMax() {
        var walk = new RandomWalkDataSet("walk");
        assertEquals(RandomWalkDataSet.CAPACITY, walk.getDataCount());

        // Step across a wrap boundary and verify mipmap min/max matches exact brute-force scan
        walk.stepBatch(5_000);

        double[] mipMinMax = new double[2];
        int from = 123;
        int to = 4_567;
        walk.minMaxRange(from, to, mipMinMax);

        double exactMin = Double.POSITIVE_INFINITY;
        double exactMax = Double.NEGATIVE_INFINITY;
        for (int i = from; i < to; i++) {
            double v = walk.valueAtLogical(i);
            exactMin = Math.min(exactMin, v);
            exactMax = Math.max(exactMax, v);
        }
        assertEquals(exactMin, mipMinMax[0], 1e-12, "mipmap min");
        assertEquals(exactMax, mipMinMax[1], 1e-12, "mipmap max");
    }

    @Test
    public void randomWalkResetWhileRunningKeepsTheWalkContinuous() {
        var walk = new RandomWalkDataSet("walk");
        walk.setRateHz(500_000);
        walk.startWorker();
        try {
            for (int round = 0; round < 20; round++) {
                drainBatches(walk, 10);
                // tapped in a row, so a fill overlaps a worker wakeup (4 ms) even when one fill is quicker
                for (int tap = 0; tap < 3; tap++) {
                    walk.fillInitial();
                }
                assertTrue(walk.isWorkerRunning(), "reset keeps the walk running");
                drainBatches(walk, 3);
                assertEquals(RandomWalkDataSet.CAPACITY, walk.getDataCount());
                double prevX = walk.get(DataSet.DIM_X, 0);
                double prevY = walk.valueAtLogical(0);
                for (int i = 1; i < RandomWalkDataSet.CAPACITY; i++) {
                    double x = walk.get(DataSet.DIM_X, i);
                    double y = walk.valueAtLogical(i);
                    if (x <= prevX || Math.abs(y - prevY) > 1.0) {
                        fail("round " + round + ": walk jumps at " + i + " from " + prevY + " to " + y);
                    }
                    prevX = x;
                    prevY = y;
                }
            }
        } finally {
            walk.stopWorker();
        }
    }

    private static void drainBatches(RandomWalkDataSet walk, int batches) {
        for (int i = 0; i < batches; i++) {
            while (!walk.drainToChart()) {
                Thread.onSpinWait();
            }
        }
    }

    @Test
    public void audioDataSetHolds48kSamplesAndMipmapMatchesExactMinMax() {
        var audio = new AudioDataSet("audio");
        assertEquals(AudioDataSet.CAPACITY, audio.getDataCount());

        float[] batch = new float[1024];
        for (int i = 0; i < batch.length; i++) {
            batch[i] = (float) Math.sin(i * 0.13);
        }
        audio.append(batch, batch.length);

        double[] mipMinMax = new double[2];
        int from = 37;
        int to = 4_123;
        audio.minMaxRange(from, to, mipMinMax);

        float exactMin = Float.POSITIVE_INFINITY;
        float exactMax = Float.NEGATIVE_INFINITY;
        for (int i = from; i < to; i++) {
            float v = audio.sampleAtLogical(i);
            exactMin = Math.min(exactMin, v);
            exactMax = Math.max(exactMax, v);
        }
        assertEquals(exactMin, mipMinMax[0], 1e-6, "audio mipmap min");
        assertEquals(exactMax, mipMinMax[1], 1e-6, "audio mipmap max");
    }

    @FxTest
    public void opensAtRestOnLatencyPreview() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var scene = page.getScopeChart().getScene();
        assertFalse(page.isRunning(), "stopped on open");
        assertFalse(page.isWorkerRunning(), "no worker thread on open");
        assertEquals(0, page.getMode().getSelectedIndex(), "Latency mode default");
        assertEquals("Run", page.getRun().getText());
        assertTrue(page.getLatencyData().getTotalSamples() >= 1000, "preview populated");
        assertTrue(page.getLatencyData().getSleepPercentile().getDataCount() > 10, "percentile curve populated");

        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "0 pulses at rest");
    }

    @FxTest
    public void fixedWalkRangeKeepsShowingTheNewestSamples() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        page.getMode().setSelectedIndex(1);
        var walkChart = page.getWalkChart();
        var xAxis = walkChart.getXAxis();
        var walk = page.getWalkData();
        xAxis.setAutoRanging(false);
        xAxis.set(-1000, 0);
        FxTester.settle(walkChart.getScene());
        double newestBefore = walk.get(DataSet.DIM_Y, walk.getIndex(DataSet.DIM_X, 0.0));

        walk.stepBatch(250);
        FxTester.settle(walkChart.getScene());

        assertEquals(-1000, xAxis.getMin(), "axis min");
        assertEquals(0, xAxis.getMax(), "axis max");
        assertEquals(0.0, walk.get(DataSet.DIM_X, walk.getIndex(DataSet.DIM_X, 0.0)), "newest sample at 0");
        assertNotEquals(newestBefore, walk.get(DataSet.DIM_Y, walk.getIndex(DataSet.DIM_X, 0.0)), "new data at 0");
        assertEquals(newestBefore, walk.get(DataSet.DIM_Y, walk.getIndex(DataSet.DIM_X, -250.0)), "older data moved left");
    }

    @FxTest
    public void pausesWorkerWhenStoppedSwitchedHiddenOrClosed() throws Exception {
        var shell = show();
        var page = (ChartsPage) shell.getCurrentPage();

        // Start latency profiler
        page.getRun().fire();
        assertTrue(page.isRunning(), "running after Run");
        assertTrue(page.isWorkerRunning(), "worker started");
        assertEquals("Stop", page.getRun().getText());

        // Switching to 1M Walk pauses automatically
        page.getMode().setSelectedIndex(1);
        assertFalse(page.isRunning(), "paused on mode switch");
        assertFalse(page.isWorkerRunning(), "worker stopped on mode switch");
        assertEquals("Run", page.getRun().getText());

        // Start 1M Walk and verify its background worker starts and stops cleanly
        page.getRun().fire();
        assertTrue(page.isRunning());
        assertTrue(page.getWalkData().isWorkerRunning(), "1M Walk starts its own background producer");
        assertFalse(page.getLatencyData().isWorkerRunning(), "latency worker stays off in 1M Walk");

        // Push another page -> onHide stops timer and worker
        shell.push(new Page("Other"));
        assertFalse(page.isRunning(), "paused on hide");
        assertFalse(page.isWorkerRunning(), "worker paused on hide");
        shell.back();
        assertTrue(page.isRunning(), "resumes on return");
        assertTrue(page.getWalkData().isWorkerRunning(), "worker resumes on return");

        // Closing the demo stops everything
        var scene = page.getWalkChart().getScene();
        FxTester.runAndWait(() -> scene.setRoot(new StackPane()));
        assertFalse(page.isRunning(), "stopped on close");
        assertFalse(page.isWorkerRunning(), "worker stopped on close");
    }

    @FxTest
    public void dragOnChartZoomsIntoABandWithoutScrollingAndDoubleTapZoomsOut() throws Exception {
        // a small phone, where the charts keep their minimum height and the page scrolls
        var page = (ChartsPage) show(393, 600, null).getCurrentPage();
        var scroll = (ScrollPane) page.getScroller();
        var scopeChart = page.getScopeChart();
        var scene = scopeChart.getScene();

        // a mostly vertical drag on the chart selects a Y band and leaves the page where it is
        var yAxis = scopeChart.getYAxis();
        double ySpan = yAxis.getMax() - yAxis.getMin();
        Touch.swipe(scopeChart.getPlotArea(), 0, -60, Duration.seconds(0.4));
        FxTester.settle(scene);
        assertEquals(0, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(yAxis.isAutoRanging(), "Y zoomed");
        assertTrue(scopeChart.getXAxis().isAutoRanging(), "X left alone");
        assertTrue(yAxis.getMax() - yAxis.getMin() < ySpan * 0.8, "Y span narrowed");

        // a double tap zooms all the way out
        Touch.doubleTap(scopeChart.getPlotArea());
        FxTester.settle(scene);
        assertTrue(yAxis.isAutoRanging(), "double tap restores auto-ranging");
        assertTrue(page.getScopeZoomer().zoomStackDeque().isEmpty(), "zoom history cleared");

        // a drag that starts outside the plot, on the card's edge above the chart, scrolls
        var card = scopeChart.getParent().localToScene(scopeChart.getParent().getLayoutBounds());
        var from = new Point2D(card.getCenterX(), card.getMinY() + 4);
        Touch.swipe(scene, from, from.add(0, -200), Duration.seconds(0.4));
        FxTester.settle(scene);
        assertTrue(scroll.getVvalue() > 0, "drag outside the plot scrolls");

        // a mostly horizontal drag on the walk selects an X band
        page.getMode().setSelectedIndex(1);
        FxTester.settle(scene);
        var walkChart = page.getWalkChart();
        var xAxis = walkChart.getXAxis();
        double xSpan = xAxis.getMax() - xAxis.getMin();
        double vvalue = scroll.getVvalue();
        Touch.swipe(walkChart.getPlotArea(), 120, 0, Duration.seconds(0.4));
        FxTester.settle(scene);
        assertEquals(vvalue, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(xAxis.isAutoRanging(), "X zoomed");
        assertTrue(walkChart.getYAxis().isAutoRanging(), "Y left alone");
        assertTrue(xAxis.getMax() - xAxis.getMin() < xSpan * 0.8, "X span narrowed");

        // as the Reset row
        page.getWalkZoomer().zoomOrigin();
        FxTester.settle(scene);
        assertTrue(xAxis.isAutoRanging(), "reset restores auto-ranging");
    }

    @FxTest
    public void noTextChangesWhileRunning() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var latency = page.getLatencyData();
        page.getRun().fire();
        FxTester.advance(Duration.millis(100));
        var before = texts(page);
        long samples = latency.getTotalSamples();
        // the profiler samples in real time
        Thread.sleep(100);
        FxTester.advance(Duration.millis(100));
        assertTrue(latency.getTotalSamples() > samples, "sampled");
        assertEquals(before, texts(page), "latency");
        page.getRun().fire();

        page.getMode().setSelectedIndex(1);
        page.getRun().fire();
        FxTester.advance(Duration.millis(100));
        before = texts(page);
        FxTester.advance(Duration.millis(500));
        assertEquals(before, texts(page), "walk");
        page.getRun().fire();
    }

    @Test
    public void walkSampleIndexReadsInThousands() {
        assertEquals("-800k", ChartsPage.formatSampleIndex(-800_000));
        assertEquals("-250k", ChartsPage.formatSampleIndex(-250_000));
        assertEquals("-1M", ChartsPage.formatSampleIndex(-1_000_000));
        assertEquals("0", ChartsPage.formatSampleIndex(-1e-10));
    }

    @FxTest
    public void chartsFillTheHeightBesideTheControlsInLandscape() throws Exception {
        var page = (ChartsPage) show(1536, 864, null).getCurrentPage();
        var scene = page.getScopeChart().getScene();
        FxTester.settle(scene);
        var scope = page.getScopeChart().localToScene(page.getScopeChart().getLayoutBounds());
        var percentile = page.getPercentileChart().localToScene(page.getPercentileChart().getLayoutBounds());
        assertTrue(percentile.getMaxY() > 864 - 48, "percentile chart reaches the bottom: " + percentile);
        assertEquals(scope.getHeight(), percentile.getHeight(), 1, "the latency charts share the height");
        assertTrue(scope.getWidth() > 1536 - 400, "the charts take the width left of the controls: " + scope);
    }

    @FxTest
    public void noSlowPathsInEitherModeOrTheme() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    var shell = show();
                    var page = (ChartsPage) shell.getCurrentPage();
                    FxTester.settle(page.getScopeChart().getScene());
                    SlowPaths.assertNone(page.getContent());

                    page.getMode().setSelectedIndex(1);
                    FxTester.settle(page.getWalkChart().getScene());
                    SlowPaths.assertNone(page.getContent());

                    page.getMode().setSelectedIndex(2);
                    FxTester.settle(page.getAudioChart().getScene());
                    SlowPaths.assertNone(page.getContent());
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    var page = (ChartsPage) show().getCurrentPage();
                    FxTester.settle(page.getScopeChart().getScene());
                    snapshots.write("charts-latency-" + MobileTheme.getName() + ".png", page.getScopeChart().getScene().getRoot());

                    var walkPage = (ChartsPage) show().getCurrentPage();
                    walkPage.getMode().setSelectedIndex(1);
                    FxTester.waitForEvents();
                    FxTester.settle(walkPage.getWalkChart().getScene());
                    snapshots.write("charts-walk-" + MobileTheme.getName() + ".png", walkPage.getWalkChart().getScene().getRoot());

                    var audioPage = (ChartsPage) show().getCurrentPage();
                    audioPage.getMode().setSelectedIndex(2);
                    FxTester.waitForEvents();
                    FxTester.settle(audioPage.getAudioChart().getScene());
                    snapshots.write("charts-audio-" + MobileTheme.getName() + ".png", audioPage.getAudioChart().getScene().getRoot());

                    // the Pi 5 kiosk's landscape screen, a page per mode as above
                    String[] modes = {"latency", "walk", "audio"};
                    for (int mode = 0; mode < modes.length; mode++) {
                        var widePage = (ChartsPage) show(1536, 864, null).getCurrentPage();
                        var wideScene = widePage.getScopeChart().getScene();
                        widePage.getMode().setSelectedIndex(mode);
                        FxTester.waitForEvents();
                        FxTester.settle(wideScene);
                        snapshots.write("charts-" + modes[mode] + "-landscape-" + MobileTheme.getName() + ".png", wideScene.getRoot());
                    }
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static List<String> texts(Page page) {
        var texts = new ArrayList<String>();
        for (var node : page.getContent().lookupAll("*")) {
            if (node instanceof Labeled labeled) {
                texts.add(labeled.getText());
            } else if (node instanceof Text text) {
                texts.add(text.getText());
            }
        }
        return texts;
    }

    private static Shell show() throws Exception {
        return show(393, 852, null);
    }

    private static Shell show(double width, double height, Insets safeArea) throws Exception {
        var shell = FxTester.runAndWait(ChartsPage::create);
        FxTester.runAndWait(() -> shell.setSafeArea(safeArea));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTester.waitForEvents();
        return shell;
    }

}

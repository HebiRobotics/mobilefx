package us.hebi.mobilefx.sampler.demos.charts;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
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
        assertEquals(5_000L, walk.getBaseIndex());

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
    public void touchPluginZoomsResetsAndLeavesUnzoomedScrollAlone() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var scroll = (ScrollPane) page.getScroller();

        // Single-finger vertical swipe on unzoomed chart scrolls the page
        Touch.swipe(page.getScopeChart(), 0, -200, Duration.seconds(0.4));
        FxTester.settle(page.getScopeChart().getScene());
        assertTrue(scroll.getVvalue() > 0, "unzoomed chart passes scroll through");

        // Switch to 1M Walk and test zoom + double-click reset via TouchChartPlugin
        page.getMode().setSelectedIndex(1);
        FxTester.settle(page.getWalkChart().getScene());
        var walkChart = page.getWalkChart();
        var xAxis = walkChart.getXAxis();
        double spanBefore = xAxis.getMax() - xAxis.getMin();
        assertTrue(spanBefore > 100_000, "full 1M range initially: " + spanBefore);

        var plotBounds = walkChart.getPlotArea().localToScene(walkChart.getPlotArea().getLayoutBounds());
        double cx = plotBounds.getCenterX();
        double cy = plotBounds.getCenterY();
        Point2D local = walkChart.getPlotArea().sceneToLocal(cx, cy);

        // Zoom in via scroll event (simulating wheel / zoom gesture)
        FxTester.runAndWait(() -> walkChart.getPlotArea().fireEvent(new ScrollEvent(
                ScrollEvent.SCROLL, local.getX(), local.getY(), cx, cy,
                false, false, false, false, false, false,
                0, 200, 0, 200,
                ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0,
                0, null)));
        FxTester.settle(walkChart.getScene());

        assertTrue(page.getWalkTouch().isZoomed(), "zoomed state set");
        assertFalse(xAxis.isAutoRanging(), "auto-ranging disabled while zoomed");
        assertTrue((xAxis.getMax() - xAxis.getMin()) < spanBefore * 0.8, "X span narrowed after zoom");

        // Double-tap resets zoom and re-enables auto-ranging
        FxTester.runAndWait(() -> {
            walkChart.getPlotArea().fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_PRESSED, local.getX(), local.getY(), cx, cy,
                    MouseButton.PRIMARY, 2, true, false, false, false,
                    true, false, false, false, false, true, null));
            walkChart.getPlotArea().fireEvent(new MouseEvent(
                    MouseEvent.MOUSE_RELEASED, local.getX(), local.getY(), cx, cy,
                    MouseButton.PRIMARY, 2, false, false, false, false,
                    false, false, false, false, false, true, null));
        });
        FxTester.settle(walkChart.getScene());

        assertFalse(page.getWalkTouch().isZoomed(), "zoom cleared on double-tap");
        assertTrue(xAxis.isAutoRanging(), "auto-ranging restored on double-tap");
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
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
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

package us.hebi.mobilefx.sampler.apps.charts;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the Wakeup latency check ({@link LatencyPage}). It opens at rest on a preview, and the chart titles say so.
 * It pauses the worker and the timer on stop, hide, and close, zooms on touch without scrolling the page, and does not
 * draw with a slow path ({@link SlowPaths#assertNone}).
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class LatencyPageTest {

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

    @FxTest
    public void opensAtRestOnThePreview() throws Exception {
        var page = (LatencyPage) show().getCurrentPage();
        var scene = page.getScopeChart().getScene();
        assertFalse(page.isRunning(), "stopped on open");
        assertFalse(page.isWorkerRunning(), "no worker thread on open");
        assertEquals("Start", page.getRun().getText());
        assertTrue(page.getLatencyProfiler().getTotalSamples() >= 1000, "preview populated");
        assertTrue(page.getLatencyProfiler().getSleepPercentile().getDataCount() > 10, "percentile curve populated");

        FxTestToolkit.waitForIdle(scene);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(FxTestToolkit.isIdle(scene), "0 pulses at rest");
    }

    // the made up samples of the preview looked like measured ones
    @FxTest
    public void theTitleNamesThePreviewUntilAStart() throws Exception {
        var page = (LatencyPage) show().getCurrentPage();
        var scope = page.getScopeChart();
        var percentiles = page.getPercentileChart();
        assertEquals("Wakeup latency (preview)", scope.getTitle(), "on open");
        assertEquals("Latency percentiles (preview)", percentiles.getTitle(), "on open");
        page.getRun().fire();
        assertEquals("Wakeup latency", scope.getTitle(), "running");
        assertEquals("Latency percentiles", percentiles.getTitle(), "running");
        page.getRun().fire();
        assertEquals("Wakeup latency", scope.getTitle(), "the measured samples after Stop");

        FxTestToolkit.runAndWait(() -> reset(page).getOnAction().handle(null));
        assertEquals("Wakeup latency (preview)", scope.getTitle(), "the preview again after a reset while stopped");
        assertEquals("Latency percentiles (preview)", percentiles.getTitle(), "the preview again after a reset while stopped");
    }

    @FxTest
    public void pausesWorkerWhenStoppedHiddenOrClosed() throws Exception {
        var shell = show();
        var page = (LatencyPage) shell.getCurrentPage();

        page.getRun().fire();
        assertTrue(page.isRunning(), "running after Start");
        assertTrue(page.isWorkerRunning(), "worker started");
        assertEquals("Stop", page.getRun().getText());

        page.getRun().fire();
        assertFalse(page.isRunning(), "stopped by Stop");
        assertFalse(page.isWorkerRunning(), "worker stopped by Stop");
        assertEquals("Start", page.getRun().getText());

        // Push another page -> onHide stops timer and worker
        page.getRun().fire();
        shell.push(new Page("Other"));
        assertFalse(page.isRunning(), "paused on hide");
        assertFalse(page.isWorkerRunning(), "worker paused on hide");
        shell.back();
        assertTrue(page.isRunning(), "resumes on return");
        assertTrue(page.isWorkerRunning(), "worker resumes on return");

        // Closing the demo stops everything
        var scene = page.getScopeChart().getScene();
        FxTestToolkit.runAndWait(() -> scene.setRoot(new StackPane()));
        assertFalse(page.isRunning(), "stopped on close");
        assertFalse(page.isWorkerRunning(), "worker stopped on close");
    }

    @FxTest
    public void dragOnChartZoomsIntoABandWithoutScrollingAndDoubleTapZoomsOut() throws Exception {
        // a small phone, where the charts keep their minimum height and the page scrolls
        var page = (LatencyPage) show(393, 600, null).getCurrentPage();
        var scroll = (ScrollPane) page.getScroller();
        var scopeChart = page.getScopeChart();
        var scene = scopeChart.getScene();

        // a mostly vertical drag on the chart selects a Y band and leaves the page where it is
        var yAxis = scopeChart.getYAxis();
        double ySpan = yAxis.getMax() - yAxis.getMin();
        FakeTouch.swipe(scopeChart.getPlotArea(), 0, -60, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(0, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(yAxis.isAutoRanging(), "Y zoomed");
        assertTrue(scopeChart.getXAxis().isAutoRanging(), "X left alone");
        assertTrue(yAxis.getMax() - yAxis.getMin() < ySpan * 0.8, "Y span narrowed");

        // a double tap zooms all the way out
        FakeTouch.doubleTap(scopeChart.getPlotArea());
        FxTestToolkit.waitForIdle(scene);
        assertTrue(yAxis.isAutoRanging(), "double tap restores auto-ranging");
        assertTrue(page.getScopeZoomer().zoomStackDeque().isEmpty(), "zoom history cleared");

        // a drag that starts outside the plot, on the edge of the card above the chart, scrolls
        var card = Nodes.getSceneBounds(scopeChart.getParent());
        var from = new Point2D(card.getCenterX(), card.getMinY() + 4);
        FakeTouch.swipe(scene, from, from.add(0, -200), Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertTrue(scroll.getVvalue() > 0, "drag outside the plot scrolls");
    }

    @FxTest
    public void noTextChangesWhileRunning() throws Exception {
        var page = (LatencyPage) show().getCurrentPage();
        var latency = page.getLatencyProfiler();
        page.getRun().fire();
        FxTestToolkit.advance(Duration.millis(100));
        var before = SamplerTests.texts(page);
        long samples = latency.getTotalSamples();
        // the profiler samples in real time
        FxTestToolkit.waitFor(() -> latency.getTotalSamples() > samples);
        FxTestToolkit.advance(Duration.millis(100));
        assertEquals(before, SamplerTests.texts(page));
        page.getRun().fire();
    }

    @FxTest
    public void chartsFillTheHeightBesideTheControlsInLandscape() throws Exception {
        var page = (LatencyPage) show(1536, 864, null).getCurrentPage();
        var scene = page.getScopeChart().getScene();
        FxTestToolkit.waitForIdle(scene);
        var scope = Nodes.getSceneBounds(page.getScopeChart());
        var percentile = Nodes.getSceneBounds(page.getPercentileChart());
        assertTrue(percentile.getMaxY() > 864 - 48, "percentile chart reaches the bottom: " + percentile);
        assertEquals(scope.getHeight(), percentile.getHeight(), 1, "the latency charts share the height");
        assertTrue(scope.getWidth() > 1536 - 400, "the charts take the width left of the controls: " + scope);
        assertNull(page.getFab(), "Start at the top of the controls");
        assertSame(scene, page.getColumnRun().getScene());
    }

    // a phone in landscape, where the controls are taller than the screen and scroll
    @FxTest
    public void theProfilerKeepsItsHeaderInPhoneLandscape() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = (LatencyPage) show(800, 360, null).getCurrentPage();
                FxTestToolkit.waitForIdle(page.getScopeChart().getScene());
                var header = (Region) page.getContent().lookup(".list-header");
                var rows = (Region) page.getContent().lookup(".list-group > .rows");
                assertEquals(header.prefHeight(-1), header.getHeight(), 0.5, platform + " header at its full height");
                assertEquals(rows.prefHeight(-1), rows.getHeight(), 0.5, platform + " rows at their full height");
                assertTrue(Nodes.getSceneBounds(rows).getMinY() >= Nodes.getSceneBounds(header).getMaxY() - 0.5,
                        platform + " rows under the header");
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the picker of the target interval beside the charts was cut off at the right edge
    @FxTest
    public void theControlsFitTheWidthInSplitScreen() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = (LatencyPage) show(360, 383, null).getCurrentPage();
                FxTestToolkit.waitForIdle(page.getScopeChart().getScene());
                for (var style : new String[]{".chart", ".segmented-control", ".list-item"}) {
                    for (var node : page.getContent().lookupAll(style)) {
                        var bounds = Nodes.getSceneBounds(node);
                        assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= 360, platform + " " + style + ": " + bounds);
                    }
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void noSlowPathsInEitherTheme() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var page = (LatencyPage) show().getCurrentPage();
                    FxTestToolkit.waitForIdle(page.getScopeChart().getScene());
                    SlowPaths.assertNone(page.getContent());
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var page = (LatencyPage) show().getCurrentPage();
                    FxTestToolkit.waitForIdle(page.getScopeChart().getScene());
                    snapshots.write("latency-" + MobileTheme.getName() + ".png", page.getScopeChart().getScene().getRoot());

                    // the landscape screen of the Pi 5 kiosk
                    var widePage = (LatencyPage) show(1536, 864, null).getCurrentPage();
                    var wideScene = widePage.getScopeChart().getScene();
                    FxTestToolkit.waitForIdle(wideScene);
                    snapshots.write("latency-landscape-" + MobileTheme.getName() + ".png", wideScene.getRoot());
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static ListItem reset(Page page) {
        return SamplerTests.row(page.getContent(), "Reset history");
    }

    private static Shell show() throws Exception {
        return show(393, 852, null);
    }

    private static Shell show(double width, double height, Insets safeArea) throws Exception {
        return SamplerTests.show(LatencyPage::create, width, height, safeArea);
    }

}

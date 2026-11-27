package us.hebi.mobilefx.sampler.apps.charts;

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
import us.hebi.mobilefx.controls.ListItem;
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
 * Tests for the Wakeup latency check ({@link LatencyPage}): opens at rest on a preview named so in its title, pauses
 * worker and timer on stop/hide/close, zooms on touch without hijacking page scroll, and passes
 * {@link SlowPaths#assertNone}.
 */
public class LatencyPageTest {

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

    @FxTest
    public void opensAtRestOnThePreview() throws Exception {
        var page = (LatencyPage) show().getCurrentPage();
        var scene = page.getScopeChart().getScene();
        assertFalse(page.isRunning(), "stopped on open");
        assertFalse(page.isWorkerRunning(), "no worker thread on open");
        assertEquals("Start", page.getRun().getText());
        assertTrue(page.getLatencyData().getTotalSamples() >= 1000, "preview populated");
        assertTrue(page.getLatencyData().getSleepPercentile().getDataCount() > 10, "percentile curve populated");

        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "0 pulses at rest");
    }

    // the preview's invented samples read as measured ones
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

        FxTester.runAndWait(() -> reset(page).getOnAction().handle(null));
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
        FxTester.runAndWait(() -> scene.setRoot(new StackPane()));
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
    }

    @FxTest
    public void noTextChangesWhileRunning() throws Exception {
        var page = (LatencyPage) show().getCurrentPage();
        var latency = page.getLatencyData();
        page.getRun().fire();
        FxTester.advance(Duration.millis(100));
        var before = texts(page);
        long samples = latency.getTotalSamples();
        // the profiler samples in real time
        Thread.sleep(100);
        FxTester.advance(Duration.millis(100));
        assertTrue(latency.getTotalSamples() > samples, "sampled");
        assertEquals(before, texts(page));
        page.getRun().fire();
    }

    @FxTest
    public void chartsFillTheHeightBesideTheControlsInLandscape() throws Exception {
        var page = (LatencyPage) show(1536, 864, null).getCurrentPage();
        var scene = page.getScopeChart().getScene();
        FxTester.settle(scene);
        var scope = page.getScopeChart().localToScene(page.getScopeChart().getLayoutBounds());
        var percentile = page.getPercentileChart().localToScene(page.getPercentileChart().getLayoutBounds());
        assertTrue(percentile.getMaxY() > 864 - 48, "percentile chart reaches the bottom: " + percentile);
        assertEquals(scope.getHeight(), percentile.getHeight(), 1, "the latency charts share the height");
        assertTrue(scope.getWidth() > 1536 - 400, "the charts take the width left of the controls: " + scope);
        assertNull(page.getFab(), "Start at the top of the controls");
        assertSame(scene, page.getColumnRun().getScene());
    }

    @FxTest
    public void noSlowPathsInEitherTheme() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    var page = (LatencyPage) show().getCurrentPage();
                    FxTester.settle(page.getScopeChart().getScene());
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
                    var page = (LatencyPage) show().getCurrentPage();
                    FxTester.settle(page.getScopeChart().getScene());
                    snapshots.write("latency-" + MobileTheme.getName() + ".png", page.getScopeChart().getScene().getRoot());

                    // the Pi 5 kiosk's landscape screen
                    var widePage = (LatencyPage) show(1536, 864, null).getCurrentPage();
                    var wideScene = widePage.getScopeChart().getScene();
                    FxTester.settle(wideScene);
                    snapshots.write("latency-landscape-" + MobileTheme.getName() + ".png", wideScene.getRoot());
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static ListItem reset(Page page) {
        return page.getContent().lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(item -> "Reset history".equals(item.getTitle())).findFirst().orElseThrow();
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
        var shell = FxTester.runAndWait(LatencyPage::create);
        FxTester.runAndWait(() -> shell.setSafeArea(safeArea));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTester.waitForEvents();
        return shell;
    }

}

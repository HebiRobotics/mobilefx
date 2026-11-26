package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.dataset.DataSet;
import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.EmptyState;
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
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the high-rate charts demo ({@link ChartsPage}): opens at rest on Audio, pauses worker and timer on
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
    public void opensAtRestOnAudio() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var scene = page.getContent().getScene();
        assertFalse(page.isRunning(), "stopped on open");
        assertFalse(page.isWorkerRunning(), "no worker thread on open");
        assertEquals(List.of("Audio", "1M Walk", "PID"), page.getMode().getSegments().stream().map(ToggleButton::getText).toList(), "the modes");
        assertEquals(0, page.getMode().getSelectedIndex(), "Audio mode default");
        assertEquals("Run", page.getRun().getText());

        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "0 pulses at rest");
    }

    // the desktop's audio mode ran a simulated signal or the desktop's microphone
    @FxTest
    public void audioOnTheDesktopSaysWhyAndCannotRun() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var missing = emptyState(page);
        assertEquals("No microphone on the desktop", missing.getTitle());
        assertEquals("Audio capture needs a phone.", missing.getText());
        assertNull(page.getAudioChart().getScene(), "no waveform");
        assertTrue(page.getRun().isDisable(), "no Run in Audio");
        assertTrue(page.getContent().lookupAll(".list-item").stream().map(ListItem.class::cast)
                .filter(item -> "Reset waveform".equals(item.getTitle())).findFirst().orElseThrow().isDisable(), "no reset");
        page.getMode().setSelectedIndex(1);
        assertFalse(page.getRun().isDisable(), "Run in 1M Walk");
        page.getMode().setSelectedIndex(0);
        assertTrue(page.getRun().isDisable(), "no Run back in Audio");
        assertFalse(page.isWorkerRunning(), "no capture");
    }

    @FxTest
    public void aBlockedMicrophoneSaysHowToAllowItAndCannotRun() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.BLOCKED)).getCurrentPage();
        var missing = emptyState(page);
        assertEquals("No access to the microphone", missing.getTitle());
        assertEquals("Allow the microphone in the app's settings to see its waveform.", missing.getText());
        assertEquals("Open Settings", ((Button) missing.getAction()).getText());
        assertNull(page.getAudioChart().getScene(), "no waveform");
        assertTrue(page.getRun().isDisable(), "no Run");
    }

    // a denial kept the waveform and Run, which asked again with no word of why nothing ran
    @FxTest
    public void aDenialShowsAllowWhichAsksAgain() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.DENIED);
        var page = (ChartsPage) show(microphone).getCurrentPage();
        assertNotNull(page.getAudioChart().getScene(), "the waveform before the first question");
        assertFalse(page.getRun().isDisable(), "Run asks");
        page.getRun().fire();
        FxTester.waitForEvents();
        assertEquals(1, microphone.requests);
        assertFalse(page.isRunning(), "denied");
        var missing = emptyState(page);
        assertEquals("No access to the microphone", missing.getTitle());
        assertEquals("Allow the microphone to see its waveform.", missing.getText());
        assertNull(page.getAudioChart().getScene(), "no waveform after a denial");
        assertTrue(page.getRun().isDisable(), "no Run after a denial");
        assertTrue(page.getColumnRun().isDisable(), "no column Run after a denial");
        var allow = (Button) missing.getAction();
        assertEquals("Allow", allow.getText());

        allow.fire();
        FxTester.waitForEvents();
        assertEquals(2, microphone.requests, "asked again");
        assertNull(page.getAudioChart().getScene(), "denied again");

        microphone.answer = PermissionStatus.GRANTED;
        allow.fire();
        FxTester.waitForEvents();
        assertEquals(3, microphone.requests);
        assertNotNull(page.getAudioChart().getScene(), "the waveform after the grant");
        assertFalse(page.getRun().isDisable(), "Run after the grant");
    }

    // the empty state stayed after a grant in the settings
    @FxTest
    public void aGrantAfterABlockingAnswerBringsTheWaveformBack() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.DENIED);
        microphone.answer = PermissionStatus.BLOCKED;
        var shell = show(microphone);
        var page = (ChartsPage) shell.getCurrentPage();
        page.getRun().fire();
        FxTester.waitForEvents();
        microphone.status = PermissionStatus.DENIED;
        page.getMode().setSelectedIndex(1);
        page.getMode().setSelectedIndex(0);
        assertNull(page.getAudioChart().getScene(), "blocked by the answer, though the check says denied");
        assertTrue(page.getRun().isDisable());

        microphone.status = PermissionStatus.GRANTED;
        shell.push(new Page("Settings"));
        shell.back();
        assertNotNull(page.getAudioChart().getScene(), "the waveform after the grant");
        assertFalse(page.getRun().isDisable(), "Run after the grant");
    }

    @FxTest
    public void fixedWalkRangeKeepsShowingTheNewestSamples() throws Exception {
        var page = walk(show());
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
        var page = walk(shell);

        // Start 1M Walk and verify its background worker starts
        page.getRun().fire();
        assertTrue(page.isRunning(), "running after Run");
        assertTrue(page.getWalkData().isWorkerRunning(), "1M Walk starts its own background producer");
        assertEquals("Stop", page.getRun().getText());

        // Switching to PID pauses automatically
        page.getMode().setSelectedIndex(2);
        assertFalse(page.isRunning(), "paused on mode switch");
        assertFalse(page.isWorkerRunning(), "worker stopped on mode switch");
        assertEquals("Run", page.getRun().getText());

        page.getMode().setSelectedIndex(1);
        page.getRun().fire();
        assertTrue(page.isRunning());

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
        var page = walk(show(393, 600, null));
        var scroll = (ScrollPane) page.getScroller();
        var walkChart = page.getWalkChart();
        var scene = walkChart.getScene();

        // a mostly vertical drag on the chart selects a Y band and leaves the page where it is
        var yAxis = walkChart.getYAxis();
        double ySpan = yAxis.getMax() - yAxis.getMin();
        Touch.swipe(walkChart.getPlotArea(), 0, -60, Duration.seconds(0.4));
        FxTester.settle(scene);
        assertEquals(0, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(yAxis.isAutoRanging(), "Y zoomed");
        assertTrue(walkChart.getXAxis().isAutoRanging(), "X left alone");
        assertTrue(yAxis.getMax() - yAxis.getMin() < ySpan * 0.8, "Y span narrowed");

        // a double tap zooms all the way out
        Touch.doubleTap(walkChart.getPlotArea());
        FxTester.settle(scene);
        assertTrue(yAxis.isAutoRanging(), "double tap restores auto-ranging");
        assertTrue(page.getWalkZoomer().zoomStackDeque().isEmpty(), "zoom history cleared");

        // a mostly horizontal drag on the walk selects an X band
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
        var page = walk(show());
        page.getRun().fire();
        FxTester.advance(Duration.millis(100));
        var before = texts(page);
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
    public void theChartFillsTheHeightBesideTheControlsInLandscape() throws Exception {
        var page = walk(show(1536, 864, null));
        var scene = page.getWalkChart().getScene();
        FxTester.settle(scene);
        var walk = page.getWalkChart().localToScene(page.getWalkChart().getLayoutBounds());
        assertTrue(walk.getMaxY() > 864 - 48, "walk chart reaches the bottom: " + walk);
        assertTrue(walk.getWidth() > 1536 - 400, "the chart takes the width left of the controls: " + walk);
    }

    @FxTest
    public void noSlowPathsInEitherModeOrTheme() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    var shell = show();
                    var page = (ChartsPage) shell.getCurrentPage();
                    for (int mode = 0; mode < 3; mode++) {
                        page.getMode().setSelectedIndex(mode);
                        FxTester.settle(page.getContent().getScene());
                        SlowPaths.assertNone(page.getContent());
                    }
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
                    var walkPage = walk(show());
                    FxTester.waitForEvents();
                    FxTester.settle(walkPage.getWalkChart().getScene());
                    snapshots.write("charts-walk-" + MobileTheme.getName() + ".png", walkPage.getWalkChart().getScene().getRoot());

                    var audioPage = (ChartsPage) show().getCurrentPage();
                    FxTester.settle(audioPage.getContent().getScene());
                    snapshots.write("charts-audio-" + MobileTheme.getName() + ".png", audioPage.getContent().getScene().getRoot());

                    // the Pi 5 kiosk's landscape screen, a page per mode as above
                    String[] modes = {"audio", "walk", "pid"};
                    for (int mode = 0; mode < modes.length; mode++) {
                        var widePage = (ChartsPage) show(1536, 864, null).getCurrentPage();
                        var wideScene = widePage.getContent().getScene();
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

    // the Live Charts on their 1M Walk mode
    private static ChartsPage walk(Shell shell) {
        var page = (ChartsPage) shell.getCurrentPage();
        page.getMode().setSelectedIndex(1);
        // chart-fx adds the plot area in the chart's first layout
        FxTester.settle(page.getContent().getScene());
        return page;
    }

    private static EmptyState emptyState(Page page) {
        return page.getContent().lookupAll("*").stream().filter(EmptyState.class::isInstance).map(EmptyState.class::cast)
                .findFirst().orElseThrow();
    }

    // a phone's microphone whose permission the test sets, a request answering with the next status
    static final class FakeMicrophone implements ChartsPage.Microphone {

        FakeMicrophone(PermissionStatus status) {
            this.status = status;
        }

        @Override
        public boolean isSupported() {
            return true;
        }

        @Override
        public PermissionStatus checkPermission() {
            return status;
        }

        @Override
        public CompletableFuture<PermissionStatus> requestPermission() {
            requests++;
            status = answer;
            return CompletableFuture.completedFuture(answer);
        }

        PermissionStatus status;
        PermissionStatus answer = PermissionStatus.DENIED;
        int requests;

    }

    private static Shell show() throws Exception {
        return show(393, 852, null);
    }

    private static Shell show(ChartsPage.Microphone microphone) throws Exception {
        var shell = FxTester.runAndWait(() -> ChartsPage.create(microphone));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return shell;
    }

    private static Shell show(double width, double height, Insets safeArea) throws Exception {
        var shell = FxTester.runAndWait(() -> ChartsPage.create());
        FxTester.runAndWait(() -> shell.setSafeArea(safeArea));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTester.waitForEvents();
        return shell;
    }

}

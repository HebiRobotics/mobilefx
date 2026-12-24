package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.axes.spi.TickMark;
import io.fair_acc.dataset.DataSet;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.FakeTouch;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the high-rate charts demo ({@link ChartsPage}). It opens at rest on Audio and pauses the worker and the
 * timer on stop, mode switch, hide, and close. The random walk streams 1,000,000 points and gets its minimum and
 * maximum from a mipmap. A drag on a chart zooms without scrolling the page, a double tap zooms out again, and no mode
 * draws with a slow path ({@link SlowPaths#assertNone}).
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class ChartsDemoTest {

    @Test
    public void randomWalkHoldsOneMillionPointsAndMipmapMatchesExactMinMax() {
        var walk = new RandomWalkDataSet("walk");
        assertEquals(RandomWalkDataSet.CAPACITY, walk.getDataCount());

        // Step across a wrap boundary and verify mipmap min/max matches exact brute-force scan
        walk.stepBatch(5_000);

        double[] mipMinMax = new double[2];
        int from = 123;
        int to = 4_567;
        walk.computeMinMax(from, to, mipMinMax);

        double exactMin = Double.POSITIVE_INFINITY;
        double exactMax = Double.NEGATIVE_INFINITY;
        for (int i = from; i < to; i++) {
            double v = walk.getValueAtLogical(i);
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
                double prevY = walk.getValueAtLogical(0);
                for (int i = 1; i < RandomWalkDataSet.CAPACITY; i++) {
                    double x = walk.get(DataSet.DIM_X, i);
                    double y = walk.getValueAtLogical(i);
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
        audio.computeMinMax(from, to, mipMinMax);

        float exactMin = Float.POSITIVE_INFINITY;
        float exactMax = Float.NEGATIVE_INFINITY;
        for (int i = from; i < to; i++) {
            float v = audio.getSampleAtLogical(i);
            exactMin = Math.min(exactMin, v);
            exactMax = Math.max(exactMax, v);
        }
        assertEquals(exactMin, mipMinMax[0], 1e-6, "audio mipmap min");
        assertEquals(exactMax, mipMinMax[1], 1e-6, "audio mipmap max");
    }

    // the waveform moved once per 100 ms chunk, so 11 of 12 frames at 120 Hz stood still
    @Test
    public void theDrawnNowAdvancesEveryFrameOfARunWithChunkedSamples() {
        // chunks of 100 ms from an iPad, of 10 ms, and of 4 ms from a low latency stream on Android, all with a few
        // percent of jitter
        for (int[] input : new int[][]{{4_800, 100}, {480, 10}, {192, 4}}) {
            var audio = new AudioDataSet("audio");
            audio.start(48_000);
            float[] chunk = new float[input[0]];
            long period = input[1] * 1_000_000L;
            long nextChunk = 0;
            int chunks = 0;
            double previous = Double.NaN;
            for (int frame = 0; frame < 1_200; frame++) {
                long nanos = frame * 1_000_000_000L / 120;
                while (nextChunk <= nanos) {
                    audio.append(chunk, chunk.length);
                    chunks++;
                    nextChunk = chunks * period + (chunks % 3 - 1) * period / 30;
                }
                audio.advance(1_000_000_000L + nanos);
                double now = audio.getNow();
                String when = input[0] + " sample chunks, frame " + frame;
                assertTrue(now <= audio.getWritten() - 1 + 1.25 * input[0], "not far past the newest sample at " + when);
                if (frame >= 120) {
                    assertEquals(48_000 / 120.0, now - previous, 1, "one frame of samples at " + when);
                }
                assertEquals(-2.5, audio.getAxisDescription(DataSet.DIM_X).getMin(), 1e-9, "the window at " + when);
                assertEquals(0, audio.getAxisDescription(DataSet.DIM_X).getMax(), "now at " + when);
                previous = now;
            }
        }
    }

    // the drawn now ran 1.5 chunks behind the newest sample, which is 150 ms for the 100 ms chunks of an iPhone
    @Test
    public void theDrawnNowRunsAtTheNewestChunkWithABlankEdge() {
        var audio = new AudioDataSet("audio");
        audio.start(48_000);
        int width = 700;
        double samplesPerColumn = (double) AudioDataSet.CAPACITY / width;
        double[] centers = new double[width + 2];
        float[] mins = new float[width + 2];
        float[] maxs = new float[width + 2];
        float[] chunk = new float[4_800];
        long nextChunk = 0;
        double previous = Double.NaN;
        int blankColumns = 0;
        for (int frame = 0; frame < 600; frame++) {
            long nanos = frame * 1_000_000_000L / 120;
            while (nextChunk <= nanos) {
                audio.append(chunk, chunk.length);
                nextChunk += 100_000_000L;
            }
            audio.advance(1_000_000_000L + nanos);
            double now = audio.getNow();
            double newest = audio.getWritten() - 1;
            String when = "frame " + frame;
            if (!Double.isNaN(previous)) {
                assertEquals(48_000 / 120.0, now - previous, 1, "one frame of samples at " + when);
            }
            if (now >= 0) {
                assertEquals(newest, now, chunk.length, "within a chunk of the newest sample at " + when);
                previous = now;
            }
            long rawEnd = (long) Math.floor(now) - (AudioDataSet.CAPACITY - 1) + audio.getEndIndex();
            assertTrue(rawEnd <= audio.getWritten(), "raw samples up to the newest at " + when);
            if (Math.floor(now) > newest) {
                assertTrue(audio.getEndIndex() < AudioDataSet.CAPACITY, "fewer raw samples past the newest at " + when);
            }
            int count = audio.fillColumns(-2.5, 0, samplesPerColumn, centers, mins, maxs);
            for (int c = 0; c < count; c++) {
                long column = Math.round((centers[c] * 48_000 + now) / samplesPerColumn - 0.5);
                if (Math.floor(column * samplesPerColumn) > newest) {
                    assertTrue(mins[c] > maxs[c], "column " + c + " past the newest sample empty at " + when);
                    blankColumns++;
                } else if (Math.floor((column + 1) * samplesPerColumn) <= 0) {
                    assertTrue(mins[c] > maxs[c], "column " + c + " before the start empty at " + when);
                } else if (Math.floor((column + 1) * samplesPerColumn) <= newest + 1) {
                    assertTrue(mins[c] <= maxs[c], "column " + c + " before the newest sample filled at " + when);
                }
            }
        }
        assertTrue(blankColumns > 0, "a blank edge");
    }

    // the loud preview stayed after a start, so a quiet microphone looked flat until the preview had left the window
    @Test
    public void aStartEmptiesTheWindowAndTheRangeFollowsTheMicrophone() {
        var audio = new AudioDataSet("audio");
        audio.loadPreview();
        assertTrue(audio.getAxisDescription(DataSet.DIM_Y).getMax() > 0.5, "the loud preview");
        audio.start(48_000);
        assertEquals(-AudioDataSet.MIN_HALF_RANGE, audio.getAxisDescription(DataSet.DIM_Y).getMin(), "empty");
        assertEquals(AudioDataSet.MIN_HALF_RANGE, audio.getAxisDescription(DataSet.DIM_Y).getMax(), "empty");
        int width = 700;
        double[] centers = new double[width + 2];
        float[] mins = new float[width + 2];
        float[] maxs = new float[width + 2];
        int count = audio.fillColumns(-2.5, 0, (double) AudioDataSet.CAPACITY / width, centers, mins, maxs);
        for (int c = 0; c < count; c++) {
            assertTrue(mins[c] > maxs[c], "column " + c + " empty");
        }
        assertEquals(audio.getEndIndex(), audio.getFirstIndex(), "no raw samples");

        float[] chunk = new float[4_800];
        for (int j = 0; j < chunk.length; j++) {
            chunk[j] = (float) (0.05 * Math.sin(2 * Math.PI * 50 * j / 48_000.0));
        }
        for (int frame = 0; frame < 2; frame++) {
            audio.append(chunk, chunk.length);
            audio.advance(1_000_000_000L + frame * 1_000_000_000L / 120);
        }
        assertEquals(0.05, audio.getAxisDescription(DataSet.DIM_Y).getMax(), 1e-3, "the microphone's peak");
        assertEquals(-0.05, audio.getAxisDescription(DataSet.DIM_Y).getMin(), 1e-3, "the microphone's peak");
        assertEquals(AudioDataSet.CAPACITY - 9_600, audio.getFirstIndex(), "the raw path skips the empty part");
        assertEquals(AudioDataSet.CAPACITY, audio.getEndIndex(), "up to the newest sample");
        assertEquals(chunk[0], audio.getSampleAtLogical(audio.getFirstIndex()), "the run's first sample");
    }

    // a start after a pause cleared the captured samples along with the preview
    @Test
    public void aStartAfterAPauseKeepsTheCapturedSamples() {
        var audio = new AudioDataSet("audio");
        audio.start(48_000);
        float[] chunk = new float[4_800];
        for (int j = 0; j < chunk.length; j++) {
            chunk[j] = (float) (0.05 * Math.sin(2 * Math.PI * 50 * j / 48_000.0));
        }
        for (int frame = 0; frame < 2; frame++) {
            audio.append(chunk, chunk.length);
            audio.advance(1_000_000_000L + frame * 1_000_000_000L / 120);
        }
        audio.stop();
        audio.start(48_000);
        assertEquals(9_600, audio.getWritten(), "the captured samples");
        assertEquals(AudioDataSet.CAPACITY - 9_600, audio.getFirstIndex(), "still in the window");
        assertEquals(0.05, audio.getAxisDescription(DataSet.DIM_Y).getMax(), 1e-3, "the captured peak");
    }

    // The drawn now waits for a late chunk at 1.25 chunks past the newest sample. After a stall it continues at the
    // newest sample
    @Test
    public void theDrawnNowHoldsForALateChunkAndResyncsOnTheNewestAfterAStall() {
        var audio = new AudioDataSet("audio");
        audio.start(48_000);
        float[] chunk = new float[4_800];
        long nextChunk = 0;
        double previous = Double.NaN;
        boolean held = false;
        for (int frame = 0; frame < 240; frame++) {
            long nanos = frame * 1_000_000_000L / 120;
            while (nextChunk <= nanos) {
                audio.append(chunk, chunk.length);
                // the chunk due at 1 s arrives 50 ms late
                nextChunk += nextChunk == 900_000_000L ? 150_000_000L : 100_000_000L;
            }
            audio.advance(1_000_000_000L + nanos);
            double now = audio.getNow();
            double cap = audio.getWritten() - 1 + 1.25 * chunk.length;
            assertTrue(now <= cap, "not past a chunk and a quarter at frame " + frame);
            assertFalse(now < previous, "no step back at frame " + frame);
            held |= now == cap;
            previous = now;
        }
        assertTrue(held, "held for the late chunk");

        // no samples for 300 ms, then no frames for 100 ms, and the four chunks arrive at once
        for (int frame = 240; frame < 276; frame++) {
            audio.advance(1_000_000_000L + frame * 1_000_000_000L / 120);
        }
        assertEquals(audio.getWritten() - 1 + 1.25 * chunk.length, audio.getNow(), "held while the microphone stalls");
        for (int i = 0; i < 4; i++) {
            audio.append(chunk, chunk.length);
        }
        audio.advance(1_000_000_000L + 287 * 1_000_000_000L / 120);
        assertEquals(audio.getWritten() - 1, audio.getNow(), "resynced on the newest sample");
    }

    // the columns were regrouped from the start of the window, which moves by a fraction of a column every frame
    @Test
    public void aSteadySineKeepsItsColumnsBetweenFrames() {
        var audio = new AudioDataSet("audio");
        audio.start(48_000);
        int width = 700;
        double pixelsPerUnit = 100;
        double samplesPerColumn = (double) AudioDataSet.CAPACITY / width;
        double[] centers = new double[width + 2];
        float[] mins = new float[width + 2];
        float[] maxs = new float[width + 2];
        float[] previousMins = new float[width + 2];
        float[] previousMaxs = new float[width + 2];
        long previousFirst = 0;
        int previousCount = 0;
        long previousWritten = 0;
        float[] chunk = new float[4_800];
        long written = 0;
        long nextChunk = 0;
        for (int frame = 0; frame < 600; frame++) {
            long nanos = frame * 1_000_000_000L / 120;
            while (nextChunk <= nanos) {
                for (int j = 0; j < chunk.length; j++) {
                    chunk[j] = (float) (0.5 * Math.sin(2 * Math.PI * 50 * (written + j) / 48_000));
                }
                audio.append(chunk, chunk.length);
                written += chunk.length;
                nextChunk += 100_000_000L;
            }
            audio.advance(1_000_000_000L + nanos);
            int count = audio.fillColumns(-2.5, 0, samplesPerColumn, centers, mins, maxs);
            long first = Math.round((centers[0] * 48_000 + audio.getNow()) / samplesPerColumn - 0.5);
            if (frame >= 120) {
                for (int c = 0; c < count; c++) {
                    // the same column in the previous frame, if it already had all of its samples
                    int previous = (int) (first + c - previousFirst);
                    boolean filled = Math.floor((first + c + 1) * samplesPerColumn) <= previousWritten;
                    if (previous < 0 || previous >= previousCount || !filled) {
                        continue;
                    }
                    String when = "column " + (first + c) + " at frame " + frame;
                    assertEquals(previousMins[previous] * pixelsPerUnit, mins[c] * pixelsPerUnit, 1, "min of " + when);
                    assertEquals(previousMaxs[previous] * pixelsPerUnit, maxs[c] * pixelsPerUnit, 1, "max of " + when);
                }
            }
            System.arraycopy(mins, 0, previousMins, 0, count);
            System.arraycopy(maxs, 0, previousMaxs, 0, count);
            previousFirst = first;
            previousCount = count;
            previousWritten = written;
        }
    }

    @FxTest
    public void opensAtRestOnAudio() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var scene = page.getContent().getScene();
        assertFalse(page.isRunning(), "stopped on open");
        assertFalse(page.isWorkerRunning(), "no worker thread on open");
        assertEquals(List.of("Audio", "RNG", "PID"), page.getMode().getSegments().stream().map(ToggleButton::getText).toList(), "the modes");
        assertEquals(0, page.getMode().getSelectedIndex(), "Audio mode default");
        assertEquals("Start", page.getRun().getText());

        FxTestToolkit.waitForIdle(scene);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(FxTestToolkit.isIdle(scene), "0 pulses at rest");
    }

    // on the desktop, the audio mode ran a simulated signal or the microphone of the desktop
    @FxTest
    public void audioOnTheDesktopSaysWhyAndCannotRun() throws Exception {
        var page = (ChartsPage) show().getCurrentPage();
        var missing = emptyState(page);
        assertEquals("No microphone on the desktop", missing.getTitle());
        assertEquals("Audio capture needs a phone.", missing.getText());
        assertNull(page.getAudioChart().getScene(), "no waveform");
        assertTrue(page.getRun().isDisable(), "no Start in Audio");
        assertTrue(SamplerTests.row(page.getContent(), "Reset waveform").isDisable(), "no reset");
        page.getMode().setSelectedIndex(1);
        assertFalse(page.getRun().isDisable(), "Start in RNG");
        page.getMode().setSelectedIndex(0);
        assertTrue(page.getRun().isDisable(), "no Start back in Audio");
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
        assertTrue(page.getRun().isDisable(), "no Start");
    }

    // on the S20 the squeezed page cut the title and the text of the reason to a line each with an ellipsis
    @FxTest
    public void theReasonWrapsOnAShortScreen() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var microphone = new FakeMicrophone(PermissionStatus.BLOCKED);
                var page = (ChartsPage) show(microphone, 393, 640).getCurrentPage();
                FxTestToolkit.waitForIdle(page.getContent().getScene());
                var missing = emptyState(page);
                for (var label : missing.lookupAll(".label")) {
                    var labeled = (Labeled) label;
                    assertEquals(labeled.getText(), shownText(labeled), platform + " not cut");
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // on the S20 the squeezed page cut the header of the group under the mode picker to a sliver
    @FxTest
    public void theControlsKeepTheirHeightOnAShortScreen() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.BLOCKED), 393, 640).getCurrentPage();
                FxTestToolkit.waitForIdle(page.getContent().getScene());
                var header = page.getContent().lookupAll(".label").stream().map(Labeled.class::cast)
                        .filter(label -> "48 kHz Audio".equals(label.getText())).findFirst().orElseThrow();
                assertEquals(header.prefHeight(header.getWidth()), header.getHeight(), 0.5, platform + " the header's line");
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the text that a label shows, which may be cut off with an ellipsis
    private static String shownText(Labeled labeled) {
        var texts = new ArrayList<String>();
        for (var node : labeled.lookupAll(".text")) {
            if (node instanceof Text text && text.getParent() == labeled) {
                texts.add(text.getText());
            }
        }
        return String.join("", texts).replace("\n", " ");
    }

    // after a denial the waveform and Start stayed, and Start asked again without saying why nothing ran
    @FxTest
    public void aDenialShowsAllowWhichAsksAgain() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.DENIED);
        var page = (ChartsPage) show(microphone).getCurrentPage();
        assertNotNull(page.getAudioChart().getScene(), "the waveform before the first question");
        assertFalse(page.getRun().isDisable(), "Start asks");
        page.getRun().fire();
        FxTestToolkit.waitForEvents();
        assertEquals(1, microphone.requests);
        assertFalse(page.isRunning(), "denied");
        var missing = emptyState(page);
        assertEquals("No access to the microphone", missing.getTitle());
        assertEquals("Allow the microphone to see its waveform.", missing.getText());
        assertNull(page.getAudioChart().getScene(), "no waveform after a denial");
        assertTrue(page.getRun().isDisable(), "no Start after a denial");
        assertTrue(page.getColumnRun().isDisable(), "no column Start after a denial");
        var allow = (Button) missing.getAction();
        assertEquals("Allow", allow.getText());

        allow.fire();
        FxTestToolkit.waitForEvents();
        assertEquals(2, microphone.requests, "asked again");
        assertNull(page.getAudioChart().getScene(), "denied again");

        microphone.answer = PermissionStatus.GRANTED;
        allow.fire();
        FxTestToolkit.waitForEvents();
        assertEquals(3, microphone.requests);
        assertNotNull(page.getAudioChart().getScene(), "the waveform after the grant");
        assertFalse(page.getRun().isDisable(), "Start after the grant");
    }

    // the empty state stayed after a grant in the settings
    @FxTest
    public void aGrantAfterABlockingAnswerBringsTheWaveformBack() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.DENIED);
        microphone.answer = PermissionStatus.BLOCKED;
        var shell = show(microphone);
        var page = (ChartsPage) shell.getCurrentPage();
        page.getRun().fire();
        FxTestToolkit.waitForEvents();
        microphone.status = PermissionStatus.DENIED;
        page.getMode().setSelectedIndex(1);
        page.getMode().setSelectedIndex(0);
        assertNull(page.getAudioChart().getScene(), "blocked by the answer, though the check says denied");
        assertTrue(page.getRun().isDisable());

        microphone.status = PermissionStatus.GRANTED;
        shell.push(new Page("Settings"));
        shell.back();
        assertNotNull(page.getAudioChart().getScene(), "the waveform after the grant");
        assertFalse(page.getRun().isDisable(), "Start after the grant");
    }

    @FxTest
    public void fixedWalkRangeKeepsShowingTheNewestSamples() throws Exception {
        var page = walk(show());
        var walkChart = page.getWalkChart();
        var xAxis = walkChart.getXAxis();
        var walk = page.getWalkData();
        xAxis.setAutoRanging(false);
        xAxis.set(-1000, 0);
        FxTestToolkit.waitForIdle(walkChart.getScene());
        double newestBefore = walk.get(DataSet.DIM_Y, walk.getIndex(DataSet.DIM_X, 0.0));

        walk.stepBatch(250);
        FxTestToolkit.waitForIdle(walkChart.getScene());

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

        page.getRun().fire();
        assertTrue(page.isRunning(), "running after Start");
        assertTrue(page.getWalkData().isWorkerRunning(), "RNG starts its own background producer");
        assertEquals("Stop", page.getRun().getText());

        // Switching to PID pauses automatically
        page.getMode().setSelectedIndex(2);
        assertFalse(page.isRunning(), "paused on mode switch");
        assertFalse(page.isWorkerRunning(), "worker stopped on mode switch");
        assertEquals("Start", page.getRun().getText());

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
        FxTestToolkit.runAndWait(() -> scene.setRoot(new StackPane()));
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
        FakeTouch.swipe(walkChart.getPlotArea(), 0, -60, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(0, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(yAxis.isAutoRanging(), "Y zoomed");
        assertTrue(walkChart.getXAxis().isAutoRanging(), "X left alone");
        assertTrue(yAxis.getMax() - yAxis.getMin() < ySpan * 0.8, "Y span narrowed");

        // a double tap zooms all the way out
        FakeTouch.doubleTap(walkChart.getPlotArea());
        FxTestToolkit.waitForIdle(scene);
        assertTrue(yAxis.isAutoRanging(), "double tap restores auto-ranging");
        assertTrue(page.getWalkZoomer().zoomStackDeque().isEmpty(), "zoom history cleared");

        // a mostly horizontal drag on the walk selects an X band
        var xAxis = walkChart.getXAxis();
        double xSpan = xAxis.getMax() - xAxis.getMin();
        double vvalue = scroll.getVvalue();
        FakeTouch.swipe(walkChart.getPlotArea(), 120, 0, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(vvalue, scroll.getVvalue(), "drag on a chart does not scroll");
        assertFalse(xAxis.isAutoRanging(), "X zoomed");
        assertTrue(walkChart.getYAxis().isAutoRanging(), "Y left alone");
        assertTrue(xAxis.getMax() - xAxis.getMin() < xSpan * 0.8, "X span narrowed");

        // as the Reset row
        page.getWalkZoomer().zoomOrigin();
        FxTestToolkit.waitForIdle(scene);
        assertTrue(xAxis.isAutoRanging(), "reset restores auto-ranging");
    }

    // autoZoom of the Zoomer switches the axis mode per drag, but zoomOrigin() only restores the axes of the oldest
    // drag
    @FxTest
    public void aDoubleTapZoomsTheWaveformAllTheWayOutAfterAnyDrags() throws Exception {
        var failures = new ArrayList<String>();
        for (String drags : new String[]{"Y", "Y Y", "X Y", "Y X", "XY", "X XY", "X Y XY", "Y X XY", "XY X Y", "X XY Y"}) {
            var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
            var scene = page.getContent().getScene();
            FxTestToolkit.waitForIdle(scene);
            var chart = page.getAudioChart();
            var audio = (AudioDataSet) chart.getRenderers().getFirst().getDatasets().getFirst();
            var plot = chart.getPlotArea();
            for (String drag : drags.split(" ")) {
                switch (drag) {
                    case "X" -> FakeTouch.swipe(plot, 120, 0, Duration.seconds(0.4));
                    case "Y" -> FakeTouch.swipe(plot, 0, -60, Duration.seconds(0.4));
                    default -> {
                        var bounds = plot.localToScene(plot.getBoundsInLocal());
                        FakeTouch.swipe(scene, new Point2D(bounds.getMinX() + 2, bounds.getMinY() + 2),
                                new Point2D(bounds.getMaxX() - 2, bounds.getMaxY() - 2), Duration.seconds(0.4));
                    }
                }
                FxTestToolkit.waitForIdle(scene);
            }
            FakeTouch.doubleTap(plot);
            FxTestToolkit.waitForIdle(scene);
            var x = chart.getXAxis();
            var y = chart.getYAxis();
            if (!x.isAutoRanging() || !y.isAutoRanging() || Math.abs(x.getMin() + 2.5) > 0.01 || Math.abs(x.getMax()) > 0.01
                    || Math.abs(y.getMax() - 1.1 * audio.getAxisDescription(DataSet.DIM_Y).getMax()) > 1e-6) {
                failures.add(drags + ": X " + (x.isAutoRanging() ? "auto " : "fixed ") + x.getMin() + ".." + x.getMax()
                        + ", Y " + (y.isAutoRanging() ? "auto " : "fixed ") + y.getMin() + ".." + y.getMax());
            }
        }
        assertEquals(List.of(), failures, "drags not zoomed out by a double tap");
    }

    // both spectrogram axes are fixed, so restoring only the auto-ranging axes left the axis of the second drag zoomed
    @FxTest
    public void aDoubleTapZoomsTheSpectrogramAllTheWayOutAfterMixedDrags() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), 393, 852).getCurrentPage();
        var scene = page.getContent().getScene();
        FxTestToolkit.waitForIdle(scene);
        var chart = page.getSpectrogramChart();
        var plot = chart.getPlotArea();
        var x = chart.getXAxis();
        var y = chart.getYAxis();
        double[] full = {x.getMin(), x.getMax(), y.getMin(), y.getMax()};
        FakeTouch.swipe(plot, 120, 0, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        FakeTouch.swipe(plot, 0, -60, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertTrue(x.getMax() - x.getMin() < 0.8 * (full[1] - full[0]), "X zoomed");
        assertTrue(y.getMax() / y.getMin() < 0.8 * (full[3] / full[2]), "Y zoomed");

        FakeTouch.doubleTap(plot);
        FxTestToolkit.waitForIdle(scene);
        assertArrayEquals(full, new double[]{x.getMin(), x.getMax(), y.getMin(), y.getMax()}, 1e-9, "both axes' full ranges");
        assertFalse(x.isAutoRanging() || y.isAutoRanging(), "still fixed");

        // Reset waveform restores the preview of the spectrogram, which also resets the zoom
        FakeTouch.swipe(plot, 0, -60, Duration.seconds(0.4));
        FxTestToolkit.waitForIdle(scene);
        assertTrue(y.getMax() / y.getMin() < 0.8 * (full[3] / full[2]), "Y zoomed again");
        SamplerTests.row(page.getContent(), "Reset waveform")
                .getOnAction().handle(new ActionEvent());
        FxTestToolkit.waitForIdle(scene);
        assertArrayEquals(full, new double[]{x.getMin(), x.getMax(), y.getMin(), y.getMax()}, 1e-9, "the full ranges after a reset");
    }

    @FxTest
    public void aLongPressZoomsTheWaveformAllTheWayOutWithoutABand() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        var scene = page.getContent().getScene();
        FxTestToolkit.waitForIdle(scene);
        var chart = page.getAudioChart();
        var plot = chart.getPlotArea();
        var band = chart.lookup(".chart-zoom-rect");
        var center = plot.localToScene(plot.getWidth() / 2, plot.getHeight() / 2);
        for (boolean moves : new boolean[]{false, true}) {
            String when = moves ? "moved after the long press" : "held still";
            FakeTouch.swipe(plot, 0, -60, Duration.seconds(0.4));
            FakeTouch.swipe(plot, 120, 0, Duration.seconds(0.4));
            FxTestToolkit.waitForIdle(scene);
            assertFalse(chart.getYAxis().isAutoRanging(), "Y zoomed");

            FakeTouch.press(scene, center.getX(), center.getY());
            FxTestToolkit.advance(Gestures.LONG_PRESS.add(Duration.millis(50)));
            if (moves) {
                for (int i = 1; i <= 10; i++) {
                    FakeTouch.moveTo(scene, center.getX() + 10 * i, center.getY() + 6 * i);
                    FxTestToolkit.advance(Duration.millis(1000.0 / 60));
                }
            }
            FakeTouch.release(scene, center.getX() + (moves ? 100 : 0), center.getY() + (moves ? 60 : 0));
            FxTestToolkit.waitForIdle(scene);
            assertTrue(chart.getXAxis().isAutoRanging(), "X auto again, " + when);
            assertTrue(chart.getYAxis().isAutoRanging(), "Y auto again, " + when);
            assertTrue(page.getAudioZoomer().zoomStackDeque().isEmpty(), "zoom history cleared, " + when);
            assertFalse(band.isVisible(), "no band left, " + when);
        }
    }

    @FxTest
    public void noTextChangesWhileRunning() throws Exception {
        var page = walk(show());
        page.getRun().fire();
        FxTestToolkit.advance(Duration.millis(100));
        var before = SamplerTests.texts(page);
        FxTestToolkit.advance(Duration.millis(500));
        assertEquals(before, SamplerTests.texts(page), "walk");
        page.getRun().fire();
    }

    @Test
    public void walkSampleIndexReadsInThousands() {
        assertEquals("-800k", WalkMode.formatSampleIndex(-800_000));
        assertEquals("-250k", WalkMode.formatSampleIndex(-250_000));
        assertEquals("-1M", WalkMode.formatSampleIndex(-1_000_000));
        assertEquals("0", WalkMode.formatSampleIndex(-1e-10));
    }

    @FxTest
    public void theChartFillsTheHeightBesideTheControlsInLandscape() throws Exception {
        var page = walk(show(1536, 864, null));
        var scene = page.getWalkChart().getScene();
        FxTestToolkit.waitForIdle(scene);
        var walk = Nodes.getSceneBounds(page.getWalkChart());
        assertTrue(walk.getMaxY() > 864 - 48, "walk chart reaches the bottom: " + walk);
        assertTrue(walk.getWidth() > 1536 - 400, "the chart takes the width left of the controls: " + walk);
    }

    // on a phone in split screen the controls beside the chart were cut off at the right edge, as the picker of four
    // modes does not get narrower than its labels
    @FxTest
    public void theControlsFitTheWidthInSplitScreen() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), 360, 383).getCurrentPage();
                page.addImuMode();
                for (int mode = 0; mode < 4; mode++) {
                    page.getMode().setSelectedIndex(mode);
                    FxTestToolkit.waitForIdle(page.getContent().getScene());
                    for (var style : List.of(".chart", ".segmented-control", ".list-item")) {
                        for (var node : page.getContent().lookupAll(style)) {
                            var bounds = Nodes.getSceneBounds(node);
                            assertTrue(bounds.getMinX() >= 0 && bounds.getMaxX() <= 360, platform + " mode " + mode + " " + style + ": " + bounds);
                        }
                    }
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void noSlowPathsInEitherModeOrTheme() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var shell = show();
                    var page = (ChartsPage) shell.getCurrentPage();
                    for (int mode = 0; mode < 3; mode++) {
                        page.getMode().setSelectedIndex(mode);
                        FxTestToolkit.waitForIdle(page.getContent().getScene());
                        SlowPaths.assertNone(page.getContent());
                    }
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void theWaveformAndSpectrogramShareAPhonesLandscapeHeight() throws Exception {
        for (int[] screen : new int[][]{{393, 852}, {852, 393}}) {
            var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), screen[0], screen[1]).getCurrentPage();
            FxTestToolkit.waitForIdle(page.getContent().getScene());
            var spectrogramChart = page.getSpectrogramChart();
            assertEquals(page.getAudioChart().getHeight(), spectrogramChart.getHeight(), 1, "the same chart heights at " + screen[1] + " tall");
            double waveform = page.getAudioChart().getPlotArea().getHeight();
            double spectrogram = spectrogramChart.getPlotArea().getHeight();
            assertTrue(waveform > 60 && spectrogram > 60, "usable plots at " + screen[1] + " tall: " + waveform + ", " + spectrogram);
        }
    }

    // both plots only got 94 px of a 211 px card in portrait, because of a legend for the single series of the waveform
    // and an equally tall row above the spectrogram
    @FxTest
    public void theAudioPlotsTakeMostOfTheirCardsInPortrait() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), 393, 852).getCurrentPage();
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        var spectrogramChart = page.getSpectrogramChart();
        double waveform = page.getAudioChart().getPlotArea().getHeight();
        double spectrogram = spectrogramChart.getPlotArea().getHeight();
        assertEquals(waveform, spectrogram, 1, "the same plot heights");
        assertTrue(waveform > 110, "the plots taller: " + waveform);
    }

    // The color bar made the plot of the spectrogram narrower, so the time axis ended left of the one of the waveform.
    // The inset that corrected this used the previous width of the frequency axis
    @FxTest
    public void theWaveformAndSpectrogramPlotsSpanTheSameWidth() throws Exception {
        for (int[] screen : new int[][]{{393, 852}, {1536, 864}, {852, 393}}) {
            var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), screen[0], screen[1]).getCurrentPage();
            var scene = page.getContent().getScene();
            FxTestToolkit.waitForIdle(scene);
            var spectrogramChart = page.getSpectrogramChart();
            var waveform = page.getAudioChart().getPlotArea();
            var spectrogram = spectrogramChart.getPlotArea();
            String size = screen[0] + "x" + screen[1];
            assertSameEdges(waveform, spectrogram, size + " with the preview");

            // five seconds of a quiet room, the amplitude axis at its narrowest range
            var audio = (AudioDataSet) page.getAudioChart().getRenderers().getFirst().getDatasets().getFirst();
            var random = new Random(1);
            float[] frame = new float[800];
            for (int i = 0; i < 300; i++) {
                for (int j = 0; j < frame.length; j++) {
                    frame[j] = (float) (0.00125 * random.nextGaussian());
                }
                audio.append(frame, frame.length);
                FxTestToolkit.advance(Duration.millis(1000.0 / 60));
            }
            FxTestToolkit.waitForIdle(scene);
            assertEquals(AudioDataSet.MIN_HALF_RANGE, audio.getAxisDescription(DataSet.DIM_Y).getMax(), "quiet");
            assertSameEdges(waveform, spectrogram, size + " with room noise");
        }
    }

    private static void assertSameEdges(Region waveform, Region spectrogram, String when) {
        var waveformBounds = Nodes.getSceneBounds(waveform);
        var spectrogramBounds = Nodes.getSceneBounds(spectrogram);
        assertEquals(waveformBounds.getMinX(), spectrogramBounds.getMinX(), 1, "left edges at " + when);
        assertEquals(waveformBounds.getMaxX(), spectrogramBounds.getMaxX(), 1, "right edges at " + when);
    }

    // both titles have the same distance from the top of their chart
    @FxTest
    public void bothChartTitlesLineUpAtALargerFont() throws Exception {
        for (int[] screen : new int[][]{{393, 852}, {852, 393}}) {
            for (String font : new String[]{"", "-fx-font-size: 26px;"}) {
                var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), screen[0], screen[1]).getCurrentPage();
                var spectrogramChart = page.getSpectrogramChart();
                var charts = List.of(page.getAudioChart(), spectrogramChart);
                charts.forEach(chart -> chart.setStyle(font));
                FxTestToolkit.waitForIdle(page.getContent().getScene());
                double[] offsets = charts.stream().mapToDouble(chart -> {
                    var title = (Region) chart.getTitleLegendPane().lookup(".chart-title");
                    return title.localToScene(0, title.snappedTopInset()).getY() - chart.localToScene(0, 0).getY();
                }).toArray();
                assertEquals(offsets[0], offsets[1], 1, "the titles' distance from their chart's top at " + screen[1] + " tall with '" + font + "'");
            }
        }
    }

    // The title of the spectrogram was right on the image. The title of the waveform had the empty top of the value
    // range below it.
    @FxTest
    public void bothAudioTitlesKeepAGapAboveTheirPlots() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        var spectrogramChart = page.getSpectrogramChart();
        double[] gaps = List.of(page.getAudioChart(), spectrogramChart).stream().mapToDouble(chart -> {
            var title = (Region) chart.getTitleLegendPane().lookup(".chart-title");
            var plot = chart.getPlotArea();
            return plot.localToScene(0, 0).getY() - title.localToScene(0, title.getHeight() - title.snappedBottomInset()).getY();
        }).toArray();
        assertEquals(gaps[0], gaps[1], 1, "the same gaps");
        assertTrue(gaps[1] >= 12, "a 12px gap above the spectrogram: " + gaps[1]);
    }

    @FxTest
    public void aWaveformFrameKeepsThePublishedRangesWithoutAScan() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        var audio = (AudioDataSet) page.getAudioChart().getRenderers().getFirst().getDatasets().getFirst();
        float[] frame = new float[800];
        for (int i = 0; i < 120; i++) {
            for (int j = 0; j < frame.length; j++) {
                frame[j] = (float) (0.1 * Math.sin(2 * Math.PI * 440 * (i * frame.length + j) / 48_000));
            }
            audio.append(frame, frame.length);
            FxTestToolkit.advance(Duration.millis(1000.0 / 60));
        }
        // a scan of the samples would have set the minimum and maximum of the signal
        var y = audio.getAxisDescription(DataSet.DIM_Y);
        assertEquals(-y.getMax(), y.getMin(), "published symmetric, not scanned");
    }

    // 120 Hz frames with the 100 ms chunks of an iPad. The measured FX update is what the timer of the page runs
    @FxTest
    @EnabledIfSystemProperty(named = "mobilefx.benchmarks", matches = "true")
    public void logsWaveformCostPerFrame() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        var audio = (AudioDataSet) page.getAudioChart().getRenderers().getFirst().getDatasets().getFirst();
        float[] chunk = new float[4_800];
        for (int j = 0; j < chunk.length; j++) {
            chunk[j] = (float) (0.3 * Math.sin(2 * Math.PI * 50 * j / 48_000.0));
        }
        int frames = 1_200;
        long updateNanos = 0;
        long updateBytes = 0;
        long pulseNanos = 0;
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        audio.start(48_000);
        for (int i = 0; i < frames; i++) {
            long bytes = threads.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            if (i % 12 == 0) {
                audio.append(chunk, chunk.length);
            }
            audio.advance(1_000_000_000L + i * 1_000_000_000L / 120);
            long mid = System.nanoTime();
            bytes = threads.getCurrentThreadAllocatedBytes() - bytes;
            FxTestToolkit.advance(Duration.millis(1000.0 / 120));
            long end = System.nanoTime();
            if (i >= frames / 2) {
                updateNanos += mid - start;
                updateBytes += bytes;
                pulseNanos += end - mid;
            }
        }
        System.out.printf("waveform: FX update %d ns and %d B per frame, pulse %d us per frame (JVM, headless)%n",
                updateNanos / (frames / 2), updateBytes / (frames / 2), pulseNanos / (frames / 2) / 1000);
    }

    @FxTest
    public void aWalkFrameKeepsThePublishedRangesWithoutAScan() throws Exception {
        var page = walk(show());
        var scene = page.getWalkChart().getScene();
        FxTestToolkit.waitForIdle(scene);
        var walk = page.getWalkData();
        var x = walk.getAxisDescription(DataSet.DIM_X);
        var y = walk.getAxisDescription(DataSet.DIM_Y);
        int[] scans = {0};
        walk.setRecorder((tag, level) -> (unit, time) -> scans[0]++);
        // chart-fx only scans if the range changed, so the range has to change in some of these frames
        int changes = 0;
        for (int i = 0; i < 30; i++) {
            double before = y.getLength();
            walk.stepBatch(50_000);
            FxTestToolkit.advance(Duration.millis(1000.0 / 60));
            changes += y.getLength() != before ? 1 : 0;
        }
        assertTrue(changes > 0, "the walk's range changed");
        assertEquals(0, scans[0], "no scan of the 1,000,000 points");
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < RandomWalkDataSet.CAPACITY; i++) {
            min = Math.min(min, walk.getValueAtLogical(i));
            max = Math.max(max, walk.getValueAtLogical(i));
        }
        assertEquals(RandomWalkDataSet.getXAtLogical(0), x.getMin(), "the oldest sample");
        assertEquals(0, x.getMax(), "the newest sample");
        assertEquals(min, y.getMin(), "the walk's minimum");
        assertEquals(max, y.getMax(), "the walk's maximum");
    }

    @FxTest
    public void theWaveformRangeIsSymmetricAndNoNarrowerThanRoomNoise() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        var scene = page.getContent().getScene();
        FxTestToolkit.waitForIdle(scene);
        var audio = (AudioDataSet) page.getAudioChart().getRenderers().getFirst().getDatasets().getFirst();
        var yAxis = page.getAudioChart().getYAxis();
        var y = audio.getAxisDescription(DataSet.DIM_Y);
        assertEquals(0.69, y.getMax(), 0.01, "the preview's peak");

        // five seconds of the room noise of a phone
        var random = new Random(1);
        float[] frame = new float[800];
        for (int i = 0; i < 300; i++) {
            for (int j = 0; j < frame.length; j++) {
                frame[j] = (float) (0.00125 * random.nextGaussian());
            }
            audio.append(frame, frame.length);
            FxTestToolkit.advance(Duration.millis(1000.0 / 60));
        }
        assertEquals(-AudioDataSet.MIN_HALF_RANGE, y.getMin(), "quiet");
        assertEquals(AudioDataSet.MIN_HALF_RANGE, y.getMax(), "quiet");
        assertEquals("FS", yAxis.getUnit(), "relative to full scale");
        assertFalse(((DefaultNumericAxis) yAxis).isAutoUnitScaling(), "no SI prefixes");
        assertEquals(-yAxis.getMax(), yAxis.getMin(), 1e-9, "the axis around 0");
        // the axis adds 5 % padding on either side
        assertEquals(1.1 * AudioDataSet.MIN_HALF_RANGE, yAxis.getMax(), 1e-6, "the axis at the minimum");

        frame[400] = 0.5f;
        audio.append(frame, frame.length);
        FxTestToolkit.advance(Duration.millis(1000.0 / 60));
        assertEquals(0.5, y.getMax(), 1e-6, "loud");
        assertEquals(1.1 * 0.5, yAxis.getMax(), 1e-6, "the axis grown");

        // a zoomed axis ignores the signal until Reset waveform, like after a zoom with the Zoomer
        yAxis.setAutoRanging(false);
        yAxis.set(-0.1, 0.1);
        frame[400] = 0.9f;
        audio.append(frame, frame.length);
        FxTestToolkit.advance(Duration.millis(1000.0 / 60));
        assertEquals(0.1, yAxis.getMax(), 1e-9, "zoomed");
        SamplerTests.row(page.getContent(), "Reset waveform")
                .getOnAction().handle(new ActionEvent());
        FxTestToolkit.waitForIdle(scene);
        assertTrue(yAxis.isAutoRanging(), "auto again after Reset");
        assertEquals(1.1 * y.getMax(), yAxis.getMax(), 1e-6, "the preview's range");
    }

    // chart-fx hid the first time label, which extends past the left edge of the chart where the plot starts
    @FxTest
    public void theTimeAxesShowTheirWindowsOnOpenAndAfterAReset() throws Exception {
        var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED)).getCurrentPage();
        var scene = page.getContent().getScene();
        FxTestToolkit.waitForIdle(scene);
        var spectrogramChart = page.getSpectrogramChart();
        var reset = SamplerTests.row(page.getContent(), "Reset waveform");
        for (String when : new String[]{"on open", "after a reset"}) {
            var waveform = page.getAudioChart().getXAxis();
            assertEquals(-2.5, waveform.getMin(), 0.01, "the waveform " + when);
            assertEquals(0, waveform.getMax(), 0.01, "the waveform " + when);
            var spectrogram = spectrogramChart.getXAxis();
            assertEquals(-5, spectrogram.getMin(), 0.01, "the spectrogram " + when);
            assertEquals(0, spectrogram.getMax(), 0.01, "the spectrogram " + when);
            assertLabelShows((DefaultNumericAxis) waveform, -2.5, "the waveform " + when);
            assertLabelShows((DefaultNumericAxis) spectrogram, -5, "the spectrogram " + when);
            reset.getOnAction().handle(new ActionEvent());
            FxTestToolkit.waitForIdle(scene);
        }
    }

    private static void assertLabelShows(DefaultNumericAxis axis, double value, String when) {
        var values = FxTestToolkit.runAndWait(() -> axis.getTickMarks().stream().filter(TickMark::isVisible).map(TickMark::getValue).toList());
        assertTrue(values.contains(value), value + " at " + when + ": " + values);
    }

    // a reset during a run stopped the analysis of the spectrogram, but the microphone and the waveform kept running
    @FxTest
    public void resetWaveformDuringARunPausesItAndShowsThePreview() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.GRANTED);
        microphone.rate = 48_000;
        var page = (ChartsPage) show(microphone).getCurrentPage();
        var scene = page.getContent().getScene();
        FxTestToolkit.waitForIdle(scene);
        page.getRun().fire();
        assertTrue(page.isRunning(), "running");
        assertTrue(page.getSpectrogram().isRunning(), "the spectrogram running");

        SamplerTests.row(page.getContent(), "Reset waveform")
                .getOnAction().handle(new ActionEvent());
        FxTestToolkit.waitForEvents();
        assertFalse(page.isRunning(), "paused");
        assertFalse(page.getSpectrogram().isRunning(), "the spectrogram paused with it");
        assertEquals("Start", page.getRun().getText());
    }

    // the fake starts no capture, so the first read returns -1, like after the system ended a capture
    @FxTest
    public void anEndedCapturePausesTheRun() throws Exception {
        var microphone = new FakeMicrophone(PermissionStatus.GRANTED);
        microphone.rate = 48_000;
        var page = (ChartsPage) show(microphone).getCurrentPage();
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        page.getRun().fire();
        assertTrue(page.isRunning(), "running");

        FxTestToolkit.waitForEvents();
        assertFalse(page.isRunning(), "paused");
        assertEquals("Start", page.getRun().getText());
    }

    @FxTest
    public void writesSnapshots() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var walkPage = walk(show());
                    FxTestToolkit.waitForEvents();
                    FxTestToolkit.waitForIdle(walkPage.getWalkChart().getScene());
                    snapshots.write("charts-walk-" + MobileTheme.getName() + ".png", walkPage.getWalkChart().getScene().getRoot());

                    var audioPage = (ChartsPage) show().getCurrentPage();
                    FxTestToolkit.waitForIdle(audioPage.getContent().getScene());
                    snapshots.write("charts-audio-" + MobileTheme.getName() + ".png", audioPage.getContent().getScene().getRoot());

                    // a phone with a granted microphone shows the waveform above the spectrogram, here in portrait, in
                    // landscape, and on the screen of the kiosk
                    var granted = new FakeMicrophone(PermissionStatus.GRANTED);
                    String[] sizes = {"", "landscape-phone-", "landscape-"};
                    int[][] screens = {{393, 852}, {852, 393}, {1536, 864}};
                    for (int size = 0; size < sizes.length; size++) {
                        var micPage = (ChartsPage) show(granted, screens[size][0], screens[size][1]).getCurrentPage();
                        var micScene = micPage.getContent().getScene();
                        FxTestToolkit.waitForIdle(micScene);
                        snapshots.write("charts-audio-microphone-" + sizes[size] + MobileTheme.getName() + ".png", micScene.getRoot());
                    }

                    // the landscape screen of the Pi 5 kiosk, one page per mode
                    String[] modes = {"audio", "walk", "pid"};
                    for (int mode = 0; mode < modes.length; mode++) {
                        var widePage = (ChartsPage) show(1536, 864, null).getCurrentPage();
                        var wideScene = widePage.getContent().getScene();
                        widePage.getMode().setSelectedIndex(mode);
                        FxTestToolkit.waitForEvents();
                        FxTestToolkit.waitForIdle(wideScene);
                        snapshots.write("charts-" + modes[mode] + "-landscape-" + MobileTheme.getName() + ".png", wideScene.getRoot());
                    }
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // At font scale 1.15, which is about the text size in the S20 shots, chart-fx fit three labels into the plot.
    // Dividing the padded range by three rounded the tick unit up past the end of the axis, so only 0 was left
    @FxTest
    public void theAmplitudeAxisShowsAPositiveANegativeAndZeroAtAPhonesTextSize() throws Exception {
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double scale : new double[]{1, 1.15}) {
                    FxTestToolkit.useTheme(platform, ColorScheme.DARK);
                    FxTestToolkit.runAndWait(() -> host.setFontScale(scale));
                    var page = (ChartsPage) show(new FakeMicrophone(PermissionStatus.GRANTED), 411, 914).getCurrentPage();
                    var scene = page.getContent().getScene();
                    FxTestToolkit.waitForIdle(scene);
                    var axis = (DefaultNumericAxis) page.getAudioChart().getYAxis();
                    String when = platform + " at " + scale;
                    assertLabelsAroundZero(axis, when + " with the preview");

                    // five seconds of a quiet room
                    var audio = (AudioDataSet) page.getAudioChart().getRenderers().getFirst().getDatasets().getFirst();
                    var random = new Random(1);
                    float[] frame = new float[800];
                    for (int i = 0; i < 300; i++) {
                        for (int j = 0; j < frame.length; j++) {
                            frame[j] = (float) (0.00125 * random.nextGaussian());
                        }
                        audio.append(frame, frame.length);
                        FxTestToolkit.advance(Duration.millis(1000.0 / 60));
                    }
                    FxTestToolkit.waitForIdle(scene);
                    assertLabelsAroundZero(axis, when + " with room noise");
                }
            }
        } finally {
            FxTestToolkit.runAndWait(host::close);
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static void assertLabelsAroundZero(DefaultNumericAxis axis, String when) {
        var values = FxTestToolkit.runAndWait(() -> axis.getTickMarks().stream().filter(TickMark::isVisible).map(TickMark::getValue).toList());
        assertTrue(values.stream().anyMatch(value -> value == 0), "0 at " + when + ": " + values);
        assertTrue(values.stream().anyMatch(value -> value > 0), "a positive label at " + when + ": " + values);
        assertTrue(values.stream().anyMatch(value -> value < 0), "a negative label at " + when + ": " + values);
    }

    // the Live Charts on their RNG mode
    private static ChartsPage walk(Shell shell) {
        var page = (ChartsPage) shell.getCurrentPage();
        page.getMode().setSelectedIndex(1);
        // chart-fx adds the plot area in the first layout of the chart
        FxTestToolkit.waitForIdle(page.getContent().getScene());
        return page;
    }

    private static EmptyState emptyState(Page page) {
        return page.getContent().lookupAll("*").stream().filter(EmptyState.class::isInstance).map(EmptyState.class::cast)
                .findFirst().orElseThrow();
    }

    // a phone microphone with a permission set by the test, which a request changes to the answer
    static final class FakeMicrophone implements AudioMode.Microphone {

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

        @Override
        public int start(int sampleRate) {
            return rate;
        }

        PermissionStatus status;
        PermissionStatus answer = PermissionStatus.DENIED;
        int requests;
        // no capture on the desktop
        int rate;

    }

    private static Shell show() throws Exception {
        return show(393, 852, null);
    }

    private static Shell show(AudioMode.Microphone microphone) throws Exception {
        return show(microphone, 393, 852);
    }

    private static Shell show(AudioMode.Microphone microphone, double width, double height) throws Exception {
        return SamplerTests.show(() -> ChartsPage.create(microphone), width, height);
    }

    private static Shell show(double width, double height, Insets safeArea) throws Exception {
        return SamplerTests.show(() -> ChartsPage.create(), width, height, safeArea);
    }

}

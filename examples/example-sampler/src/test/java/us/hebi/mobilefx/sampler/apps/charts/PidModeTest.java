package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.dataset.DataSet;
import javafx.application.ColorScheme;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.layout.StackPane;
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
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Live Charts' PID mode: the PID settles on its setpoint and Kd damps the overshoot, auto flip flips the setpoint every 2 s,
 * it opens on a finished run at rest, runs from Start until Stop, leaving the page or closing the demo and runs again after a stop, a touch on the chart scrolls the page, and
 * a short chart gets fewer ticks than a large one, up to chart-fx.css's five, and as many at twice the text size, and in landscape the chart takes the left and the
 * controls with Start at their top the right of the safe area
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class PidModeTest {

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
    public void thePidSettlesAndKdDampsTheOvershoot() {
        var defaults = new Simulation();
        overshoot(defaults);
        assertEquals(1, defaults.getState(), 0.01, "settles with the default gains");

        double soft = overshoot(gains(20, 0));
        double damped = overshoot(gains(20, 3));
        assertTrue(soft > 0.1, "overshoot " + soft);
        assertTrue(damped < soft / 3, "overshoot " + damped + " against " + soft);
    }

    @Test
    public void autoFlipFlipsTheSetpointEveryTwoSeconds() {
        var simulation = new Simulation();
        while (simulation.getTime() < Simulation.FLIP_SECONDS - 0.01) {
            simulation.step(0.005);
        }
        assertEquals(1, simulation.getTarget());
        while (simulation.getTime() < Simulation.FLIP_SECONDS + 0.01) {
            simulation.step(0.005);
        }
        assertEquals(-1, simulation.getTarget());

        simulation.setAutoFlip(false);
        for (int i = 0; i < 1000; i++) {
            simulation.step(0.005);
        }
        assertEquals(-1, simulation.getTarget(), "no flip while off");
    }

    @FxTest
    public void opensOnAFinishedRunAtRest() throws Exception {
        var page = pid(show());
        var scene = page.getPidChart().getScene();
        assertFalse(page.isRunning(), "stopped at the show");
        assertEquals("Start", page.getRun().getText());
        var series = page.getPidChart().getRenderers().get(0).getDatasets();
        assertEquals(List.of(1000, 1000), series.stream().map(DataSet::getDataCount).toList(), "a 5 s run at 200 Hz");
        var traces = List.of("setpoint", "state");
        assertEquals(traces, page.getPidChart().getRenderers().get(0).getDatasetNodes().stream()
                .flatMap(node -> node.getStyleClass().stream()).filter(traces::contains).toList(), "the traces' colors in charts.css");
        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "nothing redraws before Start");
    }

    // a slider moved while stopped redrew nothing until Start
    @FxTest
    public void aSliderWhileStoppedRedrawsTheRunAtOnce() throws Exception {
        var page = pid(show());
        var scene = page.getPidChart().getScene();
        var series = page.getPidChart().getRenderers().get(0).getDatasets();
        double before = series.get(1).get(DataSet.DIM_Y, 100);
        slider(page.getContent(), "Kp").setValue(40);
        assertNotEquals(before, series.get(1).get(DataSet.DIM_Y, 100), "the state redrawn without Start");
        assertEquals(List.of(1000, 1000), series.stream().map(DataSet::getDataCount).toList(), "a 5 s run at 200 Hz");
        page.getPidSegments().setSelectedIndex(1);
        page.getSetpoint().setValue(2.5);
        assertEquals(2.5, series.get(0).get(DataSet.DIM_Y, 0), "the run to the new setpoint");
        assertEquals(2.5, page.getSetpoint().getValue(), "the setpoint where it was put, also after the run's flips");
        assertFalse(page.isRunning());
        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "nothing redraws once drawn");
    }

    // Phone IMU charts the gyroscope's x, y and z in place of the loop, its samples once per frame, until Stop
    @FxTest
    public void phoneImuChartsTheGyroscope() throws Exception {
        var page = pid(show());
        var scene = page.getPidChart().getScene();
        assertFalse(shown(page.getPidSource()), "no gyroscope on the desktop");
        page.showPidSource();
        assertTrue(shown(page.getPidSource()));
        page.getPidSource().setSelectedIndex(1);
        var series = page.getPidChart().getRenderers().get(0).getDatasets();
        assertEquals(List.of("X", "Y", "Z"), series.stream().map(DataSet::getName).toList());
        var axes = List.of("x", "y", "z");
        assertEquals(axes, page.getPidChart().getRenderers().get(0).getDatasetNodes().stream()
                .flatMap(node -> node.getStyleClass().stream()).filter(axes::contains).toList(), "red, green and blue in charts.css");
        assertEquals("Gyroscope x, y, z at 200 Hz (rad/s)", page.getPidHeader().getSubtitle());
        assertFalse(page.getPidSegments().isVisible(), "no groups");
        assertFalse(shown(slider(page.getContent(), "Kp")), "no gains");

        page.getRun().fire();
        assertTrue(page.isRunning());
        for (int i = 0; i < 3; i++) {
            page.getPidData().onImuSample(1_000_000_000L + i * 5_000_000L, 0.1 * i, 1.5, -0.2);
        }
        FxTester.advance(Duration.millis(50));
        assertEquals(List.of(3, 3, 3), series.stream().map(DataSet::getDataCount).toList());
        assertEquals(0.01, series.get(0).get(DataSet.DIM_X, 2), 1e-9, "[s] since the first sample");
        assertEquals(1.5, series.get(1).get(DataSet.DIM_Y, 2));
        page.getRun().fire();
        assertFalse(page.isRunning());
        FxTester.settle(scene);
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(scene), "nothing redraws after Stop");

        page.getPidSource().setSelectedIndex(0);
        assertFalse(page.isRunning(), "stopped on PID as on Phone IMU");
        assertEquals(List.of("Setpoint", "State"), series.stream().map(DataSet::getName).toList());
        assertEquals(List.of(1000, 1000), series.stream().map(DataSet::getDataCount).toList(), "the loop's run again");
        assertTrue(page.getPidSegments().isVisible());
        assertTrue(shown(slider(page.getContent(), "Kp")));
        page.getPidSource().setSelectedIndex(1);
        assertFalse(page.isRunning(), "stopped on Phone IMU as on PID");
        assertEquals("Start", page.getRun().getText());
    }

    // a running source hands Start to the other, PID to Phone IMU and back
    @FxTest
    public void theSourceSwitchKeepsRunning() throws Exception {
        var page = pid(show());
        page.showPidSource();
        var series = page.getPidChart().getRenderers().get(0).getDatasets();
        page.getRun().fire();
        page.getPidSource().setSelectedIndex(1);
        assertTrue(page.isRunning(), "running on Phone IMU as on PID");
        assertEquals("Stop", page.getRun().getText());
        page.getPidData().onImuSample(1_000_000_000L, 0.1, 0.2, 0.3);
        FxTester.advance(Duration.millis(50));
        assertEquals(List.of(1, 1, 1), series.stream().map(DataSet::getDataCount).toList(), "the gyroscope's sample");

        page.getPidSource().setSelectedIndex(0);
        assertTrue(page.isRunning(), "running on PID as on Phone IMU");
        assertEquals("Stop", page.getRun().getText());
        FxTester.advance(Duration.seconds(1));
        int steps = series.get(1).getDataCount();
        assertTrue(steps > 0 && steps <= 200, steps + " steps, a fresh run of the loop");
        page.getRun().fire();
        assertFalse(page.isRunning());
    }

    private static boolean shown(Node node) {
        for (; node != null; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
        }
        return true;
    }

    @FxTest
    public void runsFromRunUntilStopOrLeavingThePage() throws Exception {
        var shell = show();
        var page = pid(shell);
        page.getRun().fire();
        assertTrue(page.isRunning(), "running from a tap");
        assertEquals("Stop", page.getRun().getText());
        assertEquals(0, page.getPidChart().getRenderers().get(0).getDatasets().get(0).getDataCount(), "the finished run cleared");
        FxTester.advance(Duration.seconds(2.5));
        assertEquals(-1, page.getSetpoint().getValue(), "the setpoint follows the flip");
        page.getRun().fire();
        assertFalse(page.isRunning(), "stopped by a tap");
        assertEquals("Start", page.getRun().getText());
        FxTester.settle(page.getPidChart().getScene());
        FxTester.advance(Duration.seconds(1));
        assertTrue(FxTester.isAtRest(page.getPidChart().getScene()), "nothing redraws after Stop");

        page.getRun().fire();
        shell.push(new Page("Details"));
        assertFalse(page.isRunning(), "stopped on leaving the page");
        shell.back();
        assertTrue(page.isRunning(), "running again on the return");
        page.getRun().fire();
    }

    @FxTest
    public void stopsWhenTheDemoCloses() throws Exception {
        var page = pid(show());
        page.getRun().fire();
        var scene = page.getPidChart().getScene();
        FxTester.runAndWait(() -> scene.setRoot(new StackPane()));
        assertFalse(page.isRunning());
    }

    @FxTest
    public void aModeSwitchStopsTheLoop() throws Exception {
        var page = pid(show());
        page.getRun().fire();
        assertTrue(page.isRunning());
        page.getMode().setSelectedIndex(1);
        assertFalse(page.isRunning(), "stopped on 1M Walk");
        assertEquals("Start", page.getRun().getText());
        page.getMode().setSelectedIndex(2);
        assertFalse(page.isRunning(), "still stopped back on PID");
        page.getMode().setSelectedIndex(1);
        assertFalse(shown(page.getPidSegments()), "PID's segments only in its mode");
        page.getMode().setSelectedIndex(2);
        assertTrue(shown(page.getPidSegments()), "PID's segments back above its controls");
        assertEquals(List.of("Position loop", "Kp", "Ki", "Kd", "i Clamp"), titles(((ScrollPane) page.getScroller()).getContent()));
    }

    @FxTest
    public void runsAgainAfterStop() throws Exception {
        var page = pid(show());
        page.getRun().fire();
        for (double seconds : new double[]{6, 2.5, 6, 0.1, 1}) {
            FxTester.advance(Duration.seconds(seconds));
            page.getRun().fire();
            FxTester.settle(page.getPidChart().getScene());
            page.getRun().fire();
        }
        assertTrue(page.isRunning());
        page.getRun().fire();
    }

    @FxTest
    public void aTouchOnTheChartScrollsThePage() throws Exception {
        var page = pid(show());
        var scroll = (ScrollPane) page.getScroller();
        Touch.swipe(page.getPidChart(), 0, -200, Duration.seconds(0.5));
        FxTester.settle(page.getPidChart().getScene());
        assertTrue(scroll.getVvalue() > 0, "scrolled to " + scroll.getVvalue());
    }

    // only the dot took the tap on the phones, the plot lay over the rest of the entry
    @FxTest
    public void aTapOnALegendEntrysLabelTogglesItsSeries() throws Exception {
        var page = pid(show());
        var chart = page.getPidChart();
        var series = chart.getRenderers().get(0).getDatasetNodes().get(1);
        var item = chart.lookupAll(".chart-legend-item").stream().skip(1).findFirst().orElseThrow();
        var label = ((Parent) item).lookup(".text");
        FxTester.runAndWait(() -> {
            var at = inScene(label);
            Touch.tap(chart.getScene(), at.getCenterX(), at.getCenterY());
            assertFalse(series.isVisible(), "hidden by a tap on " + series.getName() + "'s label");
            Touch.tap(chart.getScene(), at.getCenterX(), at.getMaxY() + 4);
            assertTrue(series.isVisible(), "shown by a tap just below the label");
        });
    }

    // the entry of a hidden series kept the shown entry's label and dot
    @FxTest
    public void aHiddenSeriesEntryLooksDisabled() throws Exception {
        var page = pid(show());
        var chart = page.getPidChart();
        var series = chart.getRenderers().get(0).getDatasetNodes().get(1);
        var item = (Label) chart.lookupAll(".chart-legend-item").stream().skip(1).findFirst().orElseThrow();
        FxTester.runAndWait(() -> {
            var shown = item.getTextFill();
            series.setVisible(false);
            item.applyCss();
            assertNotEquals(shown, item.getTextFill(), "label of the hidden series");
            assertTrue(item.getGraphic().getOpacity() < 1, "dot of the hidden series");
            series.setVisible(true);
            item.applyCss();
            assertEquals(shown, item.getTextFill(), "label of the shown series");
            assertEquals(1, item.getGraphic().getOpacity(), "dot of the shown series");
        });
    }

    @FxTest
    public void theSegmentedControlShowsOneGroupUnderTheChart() throws Exception {
        var page = pid(show());
        var content = ((ScrollPane) page.getScroller()).getContent();
        assertEquals(0, page.getPidSegments().getSelectedIndex());
        assertEquals(List.of("Position loop", "Kp", "Ki", "Kd", "i Clamp"), titles(content));
        FxTester.runAndWait(() -> page.getPidSegments().setSelectedIndex(1));
        assertEquals(List.of("Position loop", "Setpoint", "Auto flip"), titles(content));
        FxTester.runAndWait(() -> page.getPidSegments().setSelectedIndex(2));
        assertEquals(List.of("Position loop", "Mass", "Damping", "Stiffness"), titles(content));
        FxTester.runAndWait(() -> page.getPidSegments().setSelectedIndex(0));
        assertEquals(List.of("Position loop", "Kp", "Ki", "Kd", "i Clamp"), titles(content));
    }

    // the slider of the row with the title
    private static Slider slider(Node node, String title) {
        if (node instanceof ListItem item && title.equals(item.getTitle())) {
            return (Slider) item.lookup(".slider");
        }
        if (node instanceof Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                var slider = slider(child, title);
                if (slider != null) {
                    return slider;
                }
            }
        }
        return null;
    }

    private static List<String> titles(Node root) {
        var titles = new ArrayList<String>();
        collectTitles(root, titles);
        return titles;
    }

    private static void collectTitles(Node node, List<String> titles) {
        if (node instanceof ListItem item && item.getTitle() != null && !item.getTitle().isEmpty()) {
            titles.add(item.getTitle());
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectTitles(child, titles));
        }
    }

    // 3 s of a 1 Hz turn about each axis, a third of a period apart, 10 samples a frame
    private static void snapshotImu(String name, SnapshotWriter snapshots) throws Exception {
        var page = pid(show());
        page.showPidSource();
        page.getPidSource().setSelectedIndex(1);
        page.getRun().fire();
        for (int i = 0; i < 600; i++) {
            double t = i * 0.005;
            page.getPidData().onImuSample(i * 5_000_000L, Math.sin(2 * Math.PI * t), Math.sin(2 * Math.PI * (t - 1 / 3.0)),
                    Math.sin(2 * Math.PI * (t - 2 / 3.0)));
            if (i % 10 == 9) {
                FxTester.advance(Duration.millis(50));
            }
        }
        snapshots.write(name, page.getPidChart().getScene().getRoot());
        page.getRun().fire();
    }

    @FxTest
    public void snapshotsWhileRunning() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    for (double scale : new double[]{1, 2}) {
                        FxTester.useTheme(platform, scheme);
                        FxTester.runAndWait(() -> MobileTheme.Host.setSystemFontScale(new SimpleDoubleProperty(scale)));
                        var page = pid(show());
                        page.getRun().fire();
                        FxTester.advance(Duration.seconds(3));
                        String name = "pid-" + MobileTheme.getName() + (scale == 1 ? "" : "-text-" + scale);
                        snapshots.write(name + ".png", page.getPidChart().getScene().getRoot());
                        page.getRun().fire();
                        if (scale == 1) {
                            snapshotImu("pid-imu-" + MobileTheme.getName() + ".png", snapshots);
                        }
                    }
                }
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.Host.setSystemFontScale(null));
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void aShortChartGetsFewerTicks() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            int compact = ticksAt("compact", 393, 852, 96, snapshots);
            int large = ticksAt("large", 1024, 1366, 600, snapshots);
            assertTrue(compact < large, compact + " ticks against " + large);
            assertTrue(large <= 5, large + " ticks");
        }
    }

    @FxTest
    public void atTwiceTheTextSizeTheChartKeepsItsTicks() throws Exception {
        try {
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                int[] ticks = new int[2];
                for (int i = 0; i < 2; i++) {
                    double scale = i + 1;
                    FxTester.useTheme(platform, ColorScheme.LIGHT);
                    FxTester.runAndWait(() -> MobileTheme.Host.setSystemFontScale(new SimpleDoubleProperty(scale)));
                    var page = pid(show());
                    page.getRun().fire();
                    FxTester.advance(Duration.seconds(3));
                    page.getRun().fire();
                    FxTester.settle(page.getPidChart().getScene());
                    ticks[i] = page.getPidChart().getYAxis().getTickMarks().size();
                }
                assertTrue(ticks[0] >= 3 && ticks[1] == ticks[0], platform + " " + ticks[1] + " ticks at 2.0 against " + ticks[0]);
            }
        } finally {
            FxTester.runAndWait(() -> MobileTheme.Host.setSystemFontScale(null));
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the chart was a strip above the controls on the phones in landscape (sampler nvd5)
    @FxTest
    public void inLandscapeTheChartTakesTheLeftAndTheControlsTheRight() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.useTheme(platform, ColorScheme.LIGHT);
                boolean ios = platform == MobileOs.IOS;
                double width = ios ? 852 : 800;
                double height = ios ? 393 : 360;
                var safeArea = ios ? new Insets(0, 59, 21, 59) : new Insets(24, 48, 0, 24);
                var page = pid(show(width, height, safeArea));
                page.getRun().fire();
                FxTester.advance(Duration.seconds(3));
                page.getRun().fire();
                FxTester.settle(page.getPidChart().getScene());
                snapshots.write("pid-landscape-" + MobileTheme.getName() + ".png", page.getPidChart().getScene().getRoot());
                FxTester.runAndWait(() -> {
                    double left = safeArea.getLeft();
                    double right = width - safeArea.getRight();
                    double bottom = height - safeArea.getBottom();
                    var chart = inScene(page.getPidChart());
                    double below = bottom - inScene(page.getContent()).getMinY();
                    assertTrue(chart.getWidth() >= 0.5 * (right - left) && chart.getHeight() >= 0.7 * below, platform + " chart at " + chart);
                    var controls = new ArrayList<Node>();
                    collectControls(page.getContent(), controls);
                    assertTrue(controls.size() >= 5, platform + " controls " + controls);
                    for (int i = 0; i < controls.size(); i++) {
                        var at = inScene(controls.get(i));
                        assertTrue(at.getMinX() >= left && at.getMaxX() <= right && at.getMinY() >= safeArea.getTop(),
                                platform + " " + controls.get(i) + " at " + at);
                        assertFalse(at.intersects(chart), platform + " " + controls.get(i) + " over the chart at " + at);
                        for (int j = 0; j < i; j++) {
                            assertFalse(at.intersects(inScene(controls.get(j))), platform + " " + controls.get(i) + " over " + controls.get(j));
                        }
                    }
                    // the segments and the first slider in view beside the chart, the rest scroll
                    for (var control : controls.subList(0, 2)) {
                        assertTrue(inScene(control).getMaxY() <= bottom, platform + " " + control + " below the screen");
                    }
                    // Start at the top of the controls, not floating over a slider (ruling P16)
                    assertNull(page.getFab(), platform + " floating Start");
                    var at = inScene(page.getColumnRun());
                    assertTrue(at.getMinX() >= left && at.getMaxX() <= right && at.getMinY() >= safeArea.getTop()
                                    && at.getMaxY() <= inScene(controls.get(0)).getMinY(), platform + " Start at " + at);
                    assertFalse(at.intersects(chart), platform + " Start over the chart at " + at);
                });
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // on an iPad in landscape the chart stayed at its 280 px in the middle of the card (polish8)
    @FxTest
    public void onATabletInLandscapeTheChartTakesTheCardsHeight() throws Exception {
        var safeArea = new Insets(24, 0, 20, 0);
        var page = pid(show(1210, 834, safeArea));
        FxTester.settle(page.getPidChart().getScene());
        FxTester.runAndWait(() -> {
            var chart = inScene(page.getPidChart());
            double below = 834 - safeArea.getBottom() - inScene(page.getContent()).getMinY();
            assertTrue(chart.getHeight() >= 0.7 * below, "chart at " + chart + " of " + below);
        });
    }

    // the segments, sliders and toggles
    private static void collectControls(Node node, List<Node> controls) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof SegmentedControl || node instanceof Slider || node instanceof Switch) {
            controls.add(node);
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectControls(child, controls));
        }
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    // the y axis's ticks of a chart run for 3 s at the height in a window of the size
    private static int ticksAt(String name, double width, double height, double chartHeight, SnapshotWriter snapshots) throws Exception {
        var shell = FxTester.runAndWait(() -> ChartsPage.create());
        var page = pid(shell);
        page.getPidChart().setStyle("-fx-min-height: " + chartHeight + "px; -fx-pref-height: " + chartHeight + "px;");
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTester.waitForEvents();
        page.getRun().fire();
        FxTester.advance(Duration.seconds(3));
        page.getRun().fire();
        FxTester.settle(page.getPidChart().getScene());
        snapshots.write("pid-" + name + ".png", page.getPidChart().getScene().getRoot());
        return page.getPidChart().getYAxis().getTickMarks().size();
    }

    private static Simulation gains(double kp, double kd) {
        var simulation = new Simulation();
        simulation.setKp(kp);
        simulation.setKd(kd);
        return simulation;
    }

    // the highest state past a step from 0 to 1 within 3 s, after checking it settles there by 10 s
    private static double overshoot(Simulation simulation) {
        simulation.setAutoFlip(false);
        double highest = 0;
        for (int i = 0; i < 2000; i++) {
            simulation.step(0.005);
            if (i < 600) {
                highest = Math.max(highest, simulation.getState());
            }
        }
        assertEquals(1, simulation.getState(), 0.01);
        return highest - 1;
    }

    // the Live Charts on their PID mode
    private static ChartsPage pid(Shell shell) {
        var page = (ChartsPage) shell.getCurrentPage();
        page.getMode().setSelectedIndex(2);
        return page;
    }

    private static Shell show() throws Exception {
        return show(393, 852, null);
    }

    // on a phone of the size with the safe area, null for none
    private static Shell show(double width, double height, Insets safeArea) throws Exception {
        var shell = FxTester.runAndWait(() -> ChartsPage.create());
        FxTester.runAndWait(() -> {
            shell.setSafeArea(safeArea);
            pid(shell);
        });
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), width, height);
        FxTester.waitForEvents();
        return shell;
    }

}

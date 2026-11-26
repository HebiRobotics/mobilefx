package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.demos.charts.LatencyData.FastLineRenderer;
import us.hebi.mobilefx.sampler.demos.charts.LatencyData.FastPointsRenderer;
import us.hebi.mobilefx.sampler.demos.charts.RandomWalkDataSet.MinMaxLineRenderer;
import us.hebi.mobilefx.sampler.demos.charts.TouchChartPlugin.AxisMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * High-rate mobile charts showcase with two switchable demos:
 * <ol>
 *     <li><b>Latency</b> (default): a 1 kHz background wakeup profiler comparing {@link Thread#sleep(long, int)}
 *     against a tiered spin wait, rendered as a live scatter scope above an aggregate HdrHistogram percentile chart
 *     with a target reference line.</li>
 *     <li><b>1M Walk</b>: a 1,000,000-point random walk backed by a flat primitive ring buffer and min/max mipmap,
 *     streaming up to 500 kHz live while remaining pinch-zoomable down to individual samples.</li>
 * </ol>
 * Both modes open on a populated preview at rest (0 pulses/s), run only when started, and immediately stop their
 * worker thread and timer when paused, switched, hidden, or closed.
 */
@Reachable(resources = "charts.css")
@Reachable(condition = io.fair_acc.chartfx.Chart.class, classes = {
        io.fair_acc.chartfx.Chart.class,
        io.fair_acc.chartfx.XYChart.class,
        io.fair_acc.chartfx.axes.spi.AbstractAxis.class,
        io.fair_acc.chartfx.axes.spi.AbstractAxisParameter.class,
        io.fair_acc.chartfx.axes.spi.DefaultNumericAxis.class,
        io.fair_acc.chartfx.legend.spi.DefaultLegend.class,
        io.fair_acc.chartfx.legend.spi.DefaultLegend.LegendItem.class,
        io.fair_acc.chartfx.renderer.spi.AbstractErrorDataSetRendererParameter.class,
        io.fair_acc.chartfx.renderer.spi.AbstractPointReducingRenderer.class,
        io.fair_acc.chartfx.renderer.spi.AbstractRenderer.class,
        io.fair_acc.chartfx.renderer.spi.AbstractRendererXY.class,
        io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer.class,
        io.fair_acc.chartfx.renderer.spi.ErrorDataSetRenderer.class,
        io.fair_acc.chartfx.renderer.spi.GridRenderer.class,
        io.fair_acc.chartfx.ui.css.DataSetNode.class,
        io.fair_acc.chartfx.ui.css.DataSetNodeParameter.class,
        io.fair_acc.chartfx.ui.layout.TitleLabel.class,
        io.fair_acc.chartfx.ui.css.TextStyle.class,
        PercentileAxis.class,
        FastPointsRenderer.class,
        FastLineRenderer.class,
        MinMaxLineRenderer.class,
}, resources = {
        "/io/fair_acc/chartfx/chart.css"
})
public final class ChartsPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().addAll(CHART_STYLESHEET, STYLESHEET);
        shell.addTab("Live Charts", Icons.SETTINGS, new ChartsPage());
        return shell;
    }

    ChartsPage() {
        super("Live Charts");

        // ---- 1. Latency profiler charts ----
        var scopeX = new DefaultNumericAxis();
        var scopeY = new DefaultNumericAxis();
        scopeY.setAutoRangePadding(0.1);
        scopeChart = new XYChart(scopeX, scopeY);
        scopeChart.getRenderers().setAll(new FastPointsRenderer(latencyData.getSleepScope(), latencyData.getSpinScope()));
        scopeChart.getPlotArea().setTriggerDistance(0);
        scopeTouch = new TouchChartPlugin(AxisMode.XY);
        scopeTouch.setXFormatter(v -> String.format(Locale.ROOT, "%.2f s", v));
        scopeTouch.setYFormatter(v -> String.format(Locale.ROOT, "%.2f ms", v));
        scopeChart.getPlugins().add(scopeTouch);

        var pctX = new PercentileAxis();
        var pctY = new DefaultNumericAxis();
        pctY.setForceZeroInRange(true);
        pctY.setAutoRangePadding(0.1);
        percentileChart = new XYChart(pctX, pctY);
        percentileChart.getRenderers().setAll(new FastLineRenderer(
                latencyData.getTargetLine(), latencyData.getSleepPercentile(), latencyData.getSpinPercentile()));
        percentileChart.getPlotArea().setTriggerDistance(0);
        percentileTouch = new TouchChartPlugin(AxisMode.X_ONLY);
        percentileTouch.setXFormatter(v -> "p" + PercentileAxis.formatPercentile(PercentileAxis.fromAxisX(v)));
        percentileTouch.setYFormatter(v -> String.format(Locale.ROOT, "%.2f ms", v));
        percentileChart.getPlugins().add(percentileTouch);

        // ---- 2. 1M points random walk chart ----
        var walkX = new DefaultNumericAxis();
        var walkY = new DefaultNumericAxis();
        walkY.setAutoRangePadding(0.08);
        walkChart = new XYChart(walkX, walkY);
        walkChart.getRenderers().setAll(new MinMaxLineRenderer(walkData));
        walkChart.getPlotArea().setTriggerDistance(0);
        walkTouch = new TouchChartPlugin(AxisMode.XY);
        walkTouch.setXFormatter(v -> String.format(Locale.ROOT, "#%,.0f", v));
        walkTouch.setYFormatter(v -> String.format(Locale.ROOT, "%.1f", v));
        walkChart.getPlugins().add(walkTouch);

        // ---- Chart cards ----
        var scopeRow = chartRow(scopeChart);
        var pctRow = chartRow(percentileChart);
        scopeCard = new ListGroup(null, scopeHeader, scopeRow);
        percentileCard = new ListGroup(null, percentileHeader, pctRow);
        latencyChartsBox = new VBox(scopeCard, percentileCard);
        latencyChartsBox.getStyleClass().add("charts-stack");

        var walkRow = chartRow(walkChart);
        walkCard = new ListGroup(null, walkHeader, walkRow);
        walkChart.getStyleClass().add("walk-chart");

        // ---- Mode & controls ----
        mode.setMaxWidth(Double.MAX_VALUE);
        mode.setSelectedIndex(MODE_LATENCY);
        mode.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                switchMode(idx.intValue());
            }
        });

        targetPicker.setMaxWidth(Double.MAX_VALUE);
        targetPicker.setSelectedIndex(1); // 1 ms
        targetPicker.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                applyTargetInterval(TARGET_NANOS[idx.intValue()]);
            }
        });

        spinToggle.addListener((obs, old, on) -> {
            latencyData.setSpinEnabled(on);
            setSeriesVisible(scopeChart, "Spin", on);
            setSeriesVisible(percentileChart, "Spin", on);
        });

        var targetRow = new ListItem("Target interval");
        targetRow.setContent(targetPicker);
        var resetLatencyRow = ListItem.disclosure("Reset history", "Clear samples and zoom", this::resetLatency);
        latencyControls = new ListGroup("Profiler",
                targetRow,
                ListItem.toggle("Compare tiered spin", spinToggle),
                resetLatencyRow);

        ratePicker.setMaxWidth(Double.MAX_VALUE);
        ratePicker.setSelectedIndex(1); // 100 kHz
        ratePicker.selectedIndexProperty().addListener((obs, old, idx) -> {
            if (idx != null && idx.intValue() >= 0) {
                walkRateHz = WALK_RATES_HZ[idx.intValue()];
                walkData.setRateHz(walkRateHz);
                updateWalkHeader();
            }
        });

        var rateRow = new ListItem("Stream rate");
        rateRow.setContent(ratePicker);
        var resetWalkRow = ListItem.disclosure("Reset view & walk", "Restore zoom and 1M points", this::resetWalk);
        walkControls = new ListGroup("1M Points", rateRow, resetWalkRow);

        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());

        tabs.getStyleClass().add("tabs");
        controls.getChildren().setAll(tabs, latencyControls);

        // ---- Responsive portrait / landscape layout ----
        var scroll = Page.groupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("charts-demo", Styles.GROUPED);

        VBox.setVgrow(scopeChart, Priority.ALWAYS);
        VBox.setVgrow(scopeRow, Priority.ALWAYS);
        VBox.setVgrow(scopeCard, Priority.ALWAYS);
        VBox.setVgrow(percentileChart, Priority.ALWAYS);
        VBox.setVgrow(pctRow, Priority.ALWAYS);
        VBox.setVgrow(percentileCard, Priority.ALWAYS);
        VBox.setVgrow(walkChart, Priority.ALWAYS);
        VBox.setVgrow(walkRow, Priority.ALWAYS);
        VBox.setVgrow(walkCard, Priority.ALWAYS);
        HBox.setHgrow(chartsPane, Priority.ALWAYS);
        VBox.setVgrow(latencyChartsBox, Priority.ALWAYS);

        chartsPane.getChildren().setAll(latencyChartsBox);
        column.getChildren().setAll(chartsPane, controls);
        updateTabs();

        layout.layoutBoundsProperty().addListener((obs, old, bounds) -> {
            boolean nowLandscape = bounds.getWidth() > bounds.getHeight();
            if (nowLandscape != landscape) {
                landscape = nowLandscape;
                applyOrientation(layout, scroll);
            }
        });
        HBox.setHgrow(scroll, Priority.ALWAYS);
        setContent(layout);
        setScroller(scroll);
        setFab(run);

        // Initial preview at rest (0 CPU, 0 pulses)
        latencyData.loadPreview();
        updateLatencyHeaders();
        updateWalkHeader();

        // Stop automatically if the demo is closed or window hidden
        showing = layout.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(obs -> update());
    }

    @Override
    public void onShow() {
        shown = true;
        update();
    }

    @Override
    public void onHide() {
        shown = false;
        update();
    }

    // ---- Package-private accessors for tests ----

    XYChart getScopeChart() {
        return scopeChart;
    }

    XYChart getPercentileChart() {
        return percentileChart;
    }

    XYChart getWalkChart() {
        return walkChart;
    }

    TouchChartPlugin getScopeTouch() {
        return scopeTouch;
    }

    TouchChartPlugin getPercentileTouch() {
        return percentileTouch;
    }

    TouchChartPlugin getWalkTouch() {
        return walkTouch;
    }

    SegmentedControl getMode() {
        return mode;
    }

    SegmentedControl getTargetPicker() {
        return targetPicker;
    }

    SegmentedControl getRatePicker() {
        return ratePicker;
    }

    FloatingActionButton getRun() {
        return run;
    }

    Button getColumnRun() {
        return columnRun;
    }

    boolean isRunning() {
        return timer != null;
    }

    boolean isWorkerRunning() {
        return latencyData.isWorkerRunning() || walkData.isWorkerRunning();
    }

    LatencyData getLatencyData() {
        return latencyData;
    }

    RandomWalkDataSet getWalkData() {
        return walkData;
    }

    // ---- Mode & lifecycle ----

    private void switchMode(int index) {
        // Pause on switch so no background CPU is wasted
        wanted = false;
        update();
        currentMode = index;
        boolean isLatency = index == MODE_LATENCY;
        chartsPane.getChildren().setAll(isLatency ? latencyChartsBox : walkCard);
        controls.getChildren().set(1, isLatency ? latencyControls : walkControls);
    }

    private void applyOrientation(HBox layout, javafx.scene.control.ScrollPane scroll) {
        if (landscape) {
            column.getChildren().setAll(controls);
            layout.getChildren().setAll(chartsPane, scroll);
            HBox.setHgrow(scroll, null);
            scroll.setPrefWidth(CONTROLS_WIDTH);
            setFab(null);
        } else {
            layout.getChildren().setAll(scroll);
            column.getChildren().setAll(chartsPane, controls);
            HBox.setHgrow(scroll, Priority.ALWAYS);
            scroll.setPrefWidth(Region.USE_COMPUTED_SIZE);
            setFab(run);
        }
        updateTabs();
        layout.pseudoClassStateChanged(LANDSCAPE, landscape);
    }

    private void updateTabs() {
        var children = new ArrayList<Node>();
        if (landscape) {
            children.add(columnRun);
        }
        children.add(mode);
        tabs.getChildren().setAll(children);
    }

    private void applyTargetInterval(long nanos) {
        latencyData.setTargetNanos(nanos);
        if (!isRunning()) {
            latencyData.loadPreview();
        } else {
            latencyData.reset();
        }
        updateLatencyHeaders();
    }

    private void resetLatency() {
        scopeTouch.resetZoom();
        percentileTouch.resetZoom();
        if (isRunning()) {
            latencyData.reset();
        } else {
            latencyData.loadPreview();
        }
        updateLatencyHeaders();
    }

    private void resetWalk() {
        walkTouch.resetZoom();
        walkData.fillInitial();
        updateWalkHeader();
    }

    private void toggle() {
        wanted = !wanted;
        update();
    }

    private void update() {
        boolean shouldRun = wanted && shown && showing.getValue();
        if (shouldRun && timer == null) {
            start();
        } else if (!shouldRun && timer != null) {
            stop();
        }
        run.setIcon(wanted ? Icons.STOP : Icons.PLAY);
        run.setText(wanted ? "Stop" : "Run");
    }

    private void start() {
        if (currentMode == MODE_LATENCY) {
            latencyData.reset();
            latencyData.startWorker();
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (latencyData.drainToCharts()) {
                        updateLatencyHeaders();
                    }
                }
            };
        } else {
            walkData.setRateHz(walkRateHz);
            walkData.startWorker();
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    if (walkData.drainToChart()) {
                        updateWalkHeader();
                    }
                }
            };
        }
        timer.start();
    }

    private void stop() {
        latencyData.stopWorker();
        walkData.stopWorker();
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    private void updateLatencyHeaders() {
        double targetMs = latencyData.getTargetNanos() * 1e-6;
        long total = latencyData.getTotalSamples();
        String rateText = targetMs < 1.0
                ? String.format(Locale.ROOT, "%.1f ms", targetMs)
                : String.format(Locale.ROOT, "%.0f ms", targetMs);
        scopeHeader.setSubtitle(String.format(Locale.ROOT, "%s target · %,d samples · pinch to zoom", rateText, total));
        if (total > 0) {
            if (spinToggle.get()) {
                percentileHeader.setSubtitle(String.format(Locale.ROOT, "p99: sleep %.2f ms · spin %.2f ms",
                        latencyData.getSleepP99Ms(), latencyData.getSpinP99Ms()));
            } else {
                percentileHeader.setSubtitle(String.format(Locale.ROOT, "p99: sleep %.2f ms", latencyData.getSleepP99Ms()));
            }
        } else {
            percentileHeader.setSubtitle("Collecting wakeup samples…");
        }
    }

    private void updateWalkHeader() {
        walkHeader.setSubtitle(String.format(Locale.ROOT, "%,d pts · +%d kHz · pinch to zoom",
                RandomWalkDataSet.CAPACITY, walkRateHz / 1000));
    }

    private static ListItem chartRow(XYChart chart) {
        var row = new ListItem();
        row.setContent(chart);
        row.getTitleLabel().setManaged(false);
        return row;
    }

    private static void setSeriesVisible(XYChart chart, String name, boolean visible) {
        for (var renderer : chart.getRenderers()) {
            for (DataSetNode node : renderer.getDatasetNodes()) {
                if (name.equals(node.getName())) {
                    node.setVisible(visible);
                }
            }
        }
    }

    private static final String STYLESHEET = ChartsPage.class.getResource("charts.css").toExternalForm();
    private static final String CHART_STYLESHEET = MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm();
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final double CONTROLS_WIDTH = 300;

    private static final int MODE_LATENCY = 0;
    private static final int MODE_WALK = 1;
    private static final int SCOPE_CAPACITY = 2500;
    private static final long[] TARGET_NANOS = {500_000L, 1_000_000L, 2_000_000L};
    private static final int[] WALK_RATES_HZ = {10_000, 100_000, 500_000};

    private final LatencyData latencyData = new LatencyData(SCOPE_CAPACITY);
    private final RandomWalkDataSet walkData = new RandomWalkDataSet("Random walk");

    private final XYChart scopeChart;
    private final XYChart percentileChart;
    private final XYChart walkChart;
    private final TouchChartPlugin scopeTouch;
    private final TouchChartPlugin percentileTouch;
    private final TouchChartPlugin walkTouch;

    private final ListItem scopeHeader = new ListItem("Wakeup latency", "");
    private final ListItem percentileHeader = new ListItem("Aggregate HdrHistogram", "");
    private final ListItem walkHeader = new ListItem("1M-point random walk", "");

    private final ListGroup scopeCard;
    private final ListGroup percentileCard;
    private final VBox latencyChartsBox;
    private final ListGroup walkCard;
    private final VBox chartsPane = new VBox();

    private final SegmentedControl mode = new SegmentedControl("Latency", "1M Walk");
    private final SegmentedControl targetPicker = new SegmentedControl("0.5 ms", "1 ms", "2 ms");
    private final SegmentedControl ratePicker = new SegmentedControl("10 kHz", "100 kHz", "500 kHz");
    private final BooleanProperty spinToggle = new SimpleBooleanProperty(true);
    private final ListGroup latencyControls;
    private final ListGroup walkControls;

    private final VBox tabs = new VBox();
    private final VBox controls = new VBox();
    private final VBox column = new VBox();
    private final FloatingActionButton run = new FloatingActionButton(Icons.PLAY, "Run", this::toggle);
    private final Button columnRun = new Button();
    private final ObservableValue<Boolean> showing;

    private int currentMode = MODE_LATENCY;
    private int walkRateHz = WALK_RATES_HZ[1];
    private boolean landscape;
    private boolean wanted;
    private boolean shown;
    private AnimationTimer timer;

}

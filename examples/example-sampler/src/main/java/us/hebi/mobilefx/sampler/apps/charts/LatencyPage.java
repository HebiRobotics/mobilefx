package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.plugins.Zoomer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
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
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.apps.charts.LatencyProfiler.FastLineRenderer;
import us.hebi.mobilefx.sampler.apps.charts.LatencyProfiler.FastPointsRenderer;

/**
 * The Wakeup latency check. A scatter chart shows how long {@link Thread#sleep(long, int)} and a tiered spin wait
 * really take for a target interval of 0.5, 1, or 2 ms. A second chart below shows the HdrHistogram percentiles and the
 * target line.
 * <p>
 * The page opens with a preview and only measures after a start. The thread and the timer stop when the page is paused
 * or hidden.
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
@Reachable(resources = "charts.css")
@Reachable(condition = io.fair_acc.chartfx.Chart.class, classes = {
        PercentileAxis.class,
        FastPointsRenderer.class,
        FastLineRenderer.class,
})
public final class LatencyPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().addAll(ChartsPage.CHART_STYLESHEET, ChartsPage.STYLESHEET);
        shell.addTab("Wakeup latency", Icons.SETTINGS, new LatencyPage());
        return shell;
    }

    LatencyPage() {
        super("Wakeup latency");

        var scopeX = new DefaultNumericAxis("Time", "s");
        var scopeY = new DefaultNumericAxis("Wakeup", "ms");
        scopeY.setAutoRangePadding(0.1);
        scopeChart = new XYChart(scopeX, scopeY);
        scopeChart.getRenderers().setAll(new FastPointsRenderer(latencyProfiler.getSleepScope(), latencyProfiler.getSpinScope()));
        scopeZoomer = ChartsPage.addZoomer(scopeChart, AxisMode.XY);

        var pctX = new PercentileAxis();
        var pctY = new DefaultNumericAxis("Latency", "ms");
        pctY.setForceZeroInRange(true);
        pctY.setAutoRangePadding(0.1);
        percentileChart = new XYChart(pctX, pctY);
        percentileChart.getRenderers().setAll(new FastLineRenderer(
                latencyProfiler.getTargetLine(), latencyProfiler.getSleepPercentile(), latencyProfiler.getSpinPercentile()));
        percentileZoomer = ChartsPage.addZoomer(percentileChart, AxisMode.X);

        charts.getChildren().setAll(ChartsPage.createCard(scopeChart), ChartsPage.createCard(percentileChart));
        charts.getStyleClass().addAll("charts-pane", "charts-stack");

        targetPicker.setMaxWidth(Double.MAX_VALUE);
        targetPicker.setSelectedIndex(1); // 1 ms
        targetPicker.selectedIndexProperty().addListener((obs, old, idx) -> applyTargetInterval(TARGET_NANOS[idx.intValue()]));

        spinToggle.addListener((obs, old, on) -> {
            latencyProfiler.setSpinEnabled(on);
            setSeriesVisible(scopeChart, "Spin", on);
            setSeriesVisible(percentileChart, "Spin", on);
        });

        var targetRow = new ListItem("Target interval");
        targetRow.setContent(targetPicker);
        var resetRow = ListItem.disclosure("Reset history", "Clear samples and zoom", this::resetLatency);
        profiler = new ListGroup("Profiler",
                targetRow,
                ListItem.toggle("Compare tiered spin", spinToggle),
                resetRow);

        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());
        tabs.getStyleClass().add("tabs");
        controls.getChildren().setAll(profiler);
        // only the charts shrink to fit the page on the screen, the controls keep their height
        controls.setMinHeight(Region.USE_PREF_SIZE);

        var scroll = Page.createGroupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("charts-demo", Styles.GROUPED);

        HBox.setHgrow(charts, Priority.ALWAYS);
        VBox.setVgrow(charts, Priority.ALWAYS);
        // in portrait the charts take the height that the controls leave. Below their minimum height, the page scrolls.
        scroll.setFitToHeight(true);
        column.getChildren().setAll(charts, controls);

        layout.layoutBoundsProperty().addListener((obs, old, bounds) -> {
            // in split screen, half of a phone can be wider than tall, but it is too narrow for the controls beside the
            // charts
            boolean nowLandscape = bounds.getWidth() > bounds.getHeight() && bounds.getWidth() >= ChartsPage.LANDSCAPE_MIN_WIDTH;
            if (nowLandscape != landscape) {
                landscape = nowLandscape;
                applyOrientation(layout, scroll);
            }
            // on a phone in landscape the charts need every pixel of height
            layout.pseudoClassStateChanged(ChartsPage.SHORT, bounds.getHeight() < ChartsPage.SHORT_HEIGHT);
        });
        HBox.setHgrow(scroll, Priority.ALWAYS);
        setContent(layout);
        setScroller(scroll);
        setFab(run);

        loadPreview();

        // stop when the window hides or closes
        showing = layout.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(obs -> {
            if (showing.getValue()) {
                startIfNeeded();
            } else {
                stop();
            }
        });
    }

    @Override
    public void onShow() {
        shown = true;
        startIfNeeded();
    }

    @Override
    public void onHide() {
        shown = false;
        stop();
    }

    XYChart getScopeChart() {
        return scopeChart;
    }

    XYChart getPercentileChart() {
        return percentileChart;
    }

    Zoomer getScopeZoomer() {
        return scopeZoomer;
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
        return latencyProfiler.isWorkerRunning();
    }

    LatencyProfiler getLatencyProfiler() {
        return latencyProfiler;
    }

    private void applyOrientation(HBox layout, ScrollPane scroll) {
        if (landscape) {
            column.getChildren().setAll(controls);
            controls.getChildren().setAll(tabs, profiler);
            tabs.getChildren().setAll(columnRun);
            layout.getChildren().setAll(charts, scroll);
            HBox.setHgrow(scroll, null);
            scroll.setPrefWidth(ChartsPage.CONTROLS_WIDTH);
            setFab(null);
        } else {
            layout.getChildren().setAll(scroll);
            controls.getChildren().setAll(profiler);
            column.getChildren().setAll(charts, controls);
            HBox.setHgrow(scroll, Priority.ALWAYS);
            scroll.setPrefWidth(Region.USE_COMPUTED_SIZE);
            setFab(run);
        }
        layout.pseudoClassStateChanged(LANDSCAPE, landscape);
    }

    // shows the generated samples of LatencyProfiler.loadPreview. The title says that it is a preview until a start
    // measures real samples.
    private void loadPreview() {
        latencyProfiler.loadPreview();
        scopeChart.setTitle("Wakeup latency (preview)");
        percentileChart.setTitle("Latency percentiles (preview)");
    }

    private void applyTargetInterval(long nanos) {
        latencyProfiler.setTargetNanos(nanos);
        if (!isRunning()) {
            loadPreview();
        } else {
            latencyProfiler.reset();
        }
    }

    private void resetLatency() {
        scopeZoomer.zoomOrigin();
        percentileZoomer.zoomOrigin();
        if (isRunning()) {
            latencyProfiler.reset();
        } else {
            loadPreview();
        }
    }

    private void toggle() {
        wanted = !wanted;
        if (wanted) {
            startIfNeeded();
        } else {
            stop();
        }
        updateRunButton();
    }

    private void startIfNeeded() {
        if (wanted && shown && showing.getValue() && timer == null) {
            start();
        }
    }

    private void updateRunButton() {
        run.setIcon(wanted ? Icons.STOP : Icons.PLAY);
        run.setText(wanted ? "Stop" : "Start");
    }

    private void start() {
        latencyProfiler.reset();
        latencyProfiler.startWorker();
        scopeChart.setTitle("Wakeup latency");
        percentileChart.setTitle("Latency percentiles");
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                latencyProfiler.drainToCharts();
            }
        };
        timer.start();
    }

    private void stop() {
        if (timer == null) {
            return;
        }
        latencyProfiler.stopWorker();
        timer.stop();
        timer = null;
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

    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final int SCOPE_CAPACITY = 2500;
    private static final long[] TARGET_NANOS = {500_000L, 1_000_000L, 2_000_000L};

    private final LatencyProfiler latencyProfiler = new LatencyProfiler(SCOPE_CAPACITY);
    private final XYChart scopeChart;
    private final XYChart percentileChart;
    private final Zoomer scopeZoomer;
    private final Zoomer percentileZoomer;

    private final VBox charts = new VBox();
    private final SegmentedControl targetPicker = new SegmentedControl("0.5 ms", "1 ms", "2 ms");
    private final BooleanProperty spinToggle = new SimpleBooleanProperty(true);
    private final ListGroup profiler;

    private final VBox tabs = new VBox();
    private final VBox controls = new VBox();
    private final VBox column = new VBox();
    private final FloatingActionButton run = new FloatingActionButton(Icons.PLAY, "Start", this::toggle);
    private final Button columnRun = new Button();
    private final ObservableValue<Boolean> showing;

    private boolean landscape;
    private boolean wanted;
    private boolean shown;
    private AnimationTimer timer;

}

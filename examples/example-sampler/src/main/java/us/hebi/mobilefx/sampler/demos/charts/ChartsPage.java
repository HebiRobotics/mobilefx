package us.hebi.mobilefx.sampler.demos.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.plugins.Zoomer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.platform.PermissionStatus;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.demos.charts.AudioDataSet.AudioWaveRenderer;
import us.hebi.mobilefx.sampler.demos.charts.LatencyData.FastLineRenderer;
import us.hebi.mobilefx.sampler.demos.charts.LatencyData.FastPointsRenderer;
import us.hebi.mobilefx.sampler.demos.charts.RandomWalkDataSet.MinMaxLineRenderer;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Live Charts demo: a 1 kHz wakeup latency profile, a random walk of 1M points and a 48 kHz microphone waveform.
 * <p>
 * The latency mode plots {@link Thread#sleep(long, int)} and a tiered spin wait in a scatter chart above their
 * HdrHistogram percentiles and the target line. The walk streams at up to 500 kHz and zooms down to single samples.
 * Each mode opens on a preview, runs only when started and stops its thread or capture and its timer when paused,
 * switched or hidden.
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
        AudioWaveRenderer.class,
}, resources = {
        "/io/fair_acc/chartfx/chart.css",
        // TODO: remove when chart-fx's Zoomer no longer builds its hidden toolbar's icons; ikonli loads every pack's font
        "/META-INF/resources/ikonli/0.0.0/fonts/ikonli.ttf",
        "/META-INF/resources/fontawesome/4.7.0/fonts/fontawesome-webfont.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-brands-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-regular-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-solid-900.ttf"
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

        var scopeX = new DefaultNumericAxis("Time", "s");
        var scopeY = new DefaultNumericAxis("Wakeup", "ms");
        scopeY.setAutoRangePadding(0.1);
        scopeChart = new XYChart(scopeX, scopeY);
        scopeChart.setTitle("Wakeup latency");
        scopeChart.getRenderers().setAll(new FastPointsRenderer(latencyData.getSleepScope(), latencyData.getSpinScope()));
        scopeChart.getPlotArea().setTriggerDistance(0);
        scopeZoomer = addZoomer(scopeChart, AxisMode.XY);

        var pctX = new PercentileAxis();
        var pctY = new DefaultNumericAxis("Latency", "ms");
        pctY.setForceZeroInRange(true);
        pctY.setAutoRangePadding(0.1);
        percentileChart = new XYChart(pctX, pctY);
        percentileChart.setTitle("Latency percentiles");
        percentileChart.getRenderers().setAll(new FastLineRenderer(
                latencyData.getTargetLine(), latencyData.getSleepPercentile(), latencyData.getSpinPercentile()));
        percentileChart.getPlotArea().setTriggerDistance(0);
        percentileZoomer = addZoomer(percentileChart, AxisMode.X);

        var walkX = new DefaultNumericAxis("Sample", null);
        walkX.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return formatSampleIndex(value.doubleValue());
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException();
            }
        });
        var walkY = new DefaultNumericAxis("Value", null);
        walkY.setAutoRangePadding(0.08);
        walkChart = new XYChart(walkX, walkY);
        walkChart.setTitle("1M-point random walk");
        walkChart.getRenderers().setAll(new MinMaxLineRenderer(walkData));
        walkChart.getPlotArea().setTriggerDistance(0);
        walkZoomer = addZoomer(walkChart, AxisMode.XY);

        var audioX = new DefaultNumericAxis("Time", "s");
        var audioY = new DefaultNumericAxis("Amplitude", null);
        audioY.setAutoRangePadding(0.05);
        audioChart = new XYChart(audioX, audioY);
        audioChart.setTitle("Microphone");
        audioChart.getRenderers().setAll(new AudioWaveRenderer(audioData));
        audioChart.getPlotArea().setTriggerDistance(0);
        audioZoomer = addZoomer(audioChart, AxisMode.XY);

        latencyChartsBox = new VBox(card(scopeChart), card(percentileChart));
        latencyChartsBox.getStyleClass().add("charts-stack");
        chartsPane.getStyleClass().add("charts-pane");
        walkCard = card(walkChart);
        walkChart.getStyleClass().add("walk-chart");
        audioCard = card(audioChart);
        audioChart.getStyleClass().add("audio-chart");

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
            }
        });

        var rateRow = new ListItem("Stream rate");
        rateRow.setContent(ratePicker);
        var resetWalkRow = ListItem.disclosure("Reset view & walk", "Restore zoom and 1M points", this::resetWalk);
        walkControls = new ListGroup("1M Points", rateRow, resetWalkRow);

        var resetAudioRow = ListItem.disclosure("Reset waveform", "Restore zoom and preview wave", this::resetAudio);
        audioControls = new ListGroup("48 kHz Audio", audioSourceRow, resetAudioRow);

        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());

        tabs.getStyleClass().add("tabs");
        controls.getChildren().setAll(tabs, latencyControls);

        var scroll = Page.groupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("charts-demo", Styles.GROUPED);

        HBox.setHgrow(chartsPane, Priority.ALWAYS);
        VBox.setVgrow(chartsPane, Priority.ALWAYS);
        VBox.setVgrow(latencyChartsBox, Priority.ALWAYS);
        // in portrait the charts take the height the controls leave, down to their minimum, below which the page scrolls
        scroll.setFitToHeight(true);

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

        latencyData.loadPreview();
        updateAudioSource();

        // stop when the window hides or closes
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

    XYChart getScopeChart() {
        return scopeChart;
    }

    XYChart getPercentileChart() {
        return percentileChart;
    }

    XYChart getWalkChart() {
        return walkChart;
    }

    XYChart getAudioChart() {
        return audioChart;
    }

    Zoomer getScopeZoomer() {
        return scopeZoomer;
    }

    Zoomer getPercentileZoomer() {
        return percentileZoomer;
    }

    Zoomer getWalkZoomer() {
        return walkZoomer;
    }

    Zoomer getAudioZoomer() {
        return audioZoomer;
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
        return latencyData.isWorkerRunning() || walkData.isWorkerRunning() || NativeAudioInput.isRunning();
    }

    LatencyData getLatencyData() {
        return latencyData;
    }

    RandomWalkDataSet getWalkData() {
        return walkData;
    }

    AudioDataSet getAudioData() {
        return audioData;
    }

    private void switchMode(int index) {
        // a switch pauses
        wanted = false;
        update();
        currentMode = index;
        Node chartNode = switch (index) {
            case MODE_WALK -> walkCard;
            case MODE_AUDIO -> audioCard;
            default -> latencyChartsBox;
        };
        ListGroup controlGroup = switch (index) {
            case MODE_WALK -> walkControls;
            case MODE_AUDIO -> audioControls;
            default -> latencyControls;
        };
        chartsPane.getChildren().setAll(chartNode);
        controls.getChildren().set(1, controlGroup);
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
    }

    private void resetLatency() {
        scopeZoomer.zoomOrigin();
        percentileZoomer.zoomOrigin();
        if (isRunning()) {
            latencyData.reset();
        } else {
            latencyData.loadPreview();
        }
    }

    private void resetWalk() {
        walkZoomer.zoomOrigin();
        walkData.fillInitial();
    }

    private void resetAudio() {
        audioZoomer.zoomOrigin();
        audioData.loadPreview();
    }

    private void toggle() {
        wanted = !wanted;
        update();
    }

    private void update() {
        boolean shouldRun = wanted && shown && showing.getValue();
        if (shouldRun && timer == null && !audioPermissionPending) {
            start();
        } else if (!shouldRun && (timer != null || audioPermissionPending)) {
            audioPermissionPending = false;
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
                    latencyData.drainToCharts();
                }
            };
            timer.start();
        } else if (currentMode == MODE_WALK) {
            walkData.setRateHz(walkRateHz);
            walkData.startWorker();
            timer = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    walkData.drainToChart();
                }
            };
            timer.start();
        } else {
            startAudioWithPermission();
        }
    }

    private void startAudioWithPermission() {
        if (NativeAudioInput.checkPermission() == PermissionStatus.GRANTED) {
            startAudioCapture();
            return;
        }
        audioPermissionPending = true;
        NativeAudioInput.requestPermission().thenAccept(status -> Platform.runLater(() -> {
            if (!audioPermissionPending) {
                return;
            }
            audioPermissionPending = false;
            if (status == PermissionStatus.GRANTED && wanted && shown && showing.getValue() && currentMode == MODE_AUDIO) {
                startAudioCapture();
            } else {
                wanted = false;
                update();
                Snackbar.show(audioChart, "Microphone permission is required for live audio");
            }
        }));
    }

    private void startAudioCapture() {
        int rate = NativeAudioInput.start(NativeAudioInput.TARGET_SAMPLE_RATE);
        if (rate <= 0) {
            wanted = false;
            update();
            Snackbar.show(audioChart, "Audio input is not available");
            return;
        }
        audioData.setSampleRate(rate);
        updateAudioSource();
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                int n = NativeAudioInput.drain(audioDrainScratch);
                if (n > 0) {
                    audioData.append(audioDrainScratch, n);
                }
            }
        };
        timer.start();
    }

    private void stop() {
        latencyData.stopWorker();
        walkData.stopWorker();
        NativeAudioInput.stop();
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        if (currentMode == MODE_AUDIO) {
            updateAudioSource();
        }
    }

    private void updateAudioSource() {
        if (!NativeAudioInput.isRunning()) {
            audioSourceRow.setValue("Preview");
        } else {
            audioSourceRow.setValue(NativeAudioInput.isLiveHardware() ? "Microphone" : "Simulated 48 kHz");
        }
    }

    // grouped thousands or millions without an exponent, e.g. -800k
    static String formatSampleIndex(double value) {
        long index = Math.round(value);
        var format = NumberFormat.getIntegerInstance(Locale.ROOT);
        if (Math.abs(index) >= 1_000_000) {
            return format.format(index / 1e6) + "M";
        } else if (Math.abs(index) >= 1_000) {
            return format.format(index / 1e3) + "k";
        }
        return format.format(index);
    }

    private static StackPane card(XYChart chart) {
        var card = new StackPane(chart);
        card.getStyleClass().add("chart-card");
        VBox.setVgrow(card, Priority.ALWAYS);
        return card;
    }

    // as Scope's ChartFxUtil.newZoomer, a mostly horizontal drag zooms into an X band and a mostly vertical one into a
    // Y band, and as touch has no secondary click a double tap zooms all the way out
    private static Zoomer addZoomer(XYChart chart, AxisMode mode) {
        var zoomer = new Zoomer(mode);
        zoomer.setZoomScrollFilter(event -> false);
        zoomer.setAutoZoomEnabled(mode == AxisMode.XY);
        zoomer.setAddButtonsToToolBar(false);
        zoomer.setSliderVisible(false);
        zoomer.setZoomOriginMouseFilter(event -> event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2
                && isOnCanvas(chart, event));
        chart.getPlugins().add(zoomer);
        Scrolling.ownsDrags(chart.getPlotArea());
        return zoomer;
    }

    // Zoomer also listens on the scene
    private static boolean isOnCanvas(XYChart chart, MouseEvent event) {
        var canvas = chart.getCanvas();
        return canvas.getBoundsInLocal().contains(canvas.sceneToLocal(event.getSceneX(), event.getSceneY()));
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
    private static final int MODE_AUDIO = 2;
    private static final int SCOPE_CAPACITY = 2500;
    private static final long[] TARGET_NANOS = {500_000L, 1_000_000L, 2_000_000L};
    private static final int[] WALK_RATES_HZ = {10_000, 100_000, 500_000};

    private final LatencyData latencyData = new LatencyData(SCOPE_CAPACITY);
    private final RandomWalkDataSet walkData = new RandomWalkDataSet("Random walk");
    private final AudioDataSet audioData = new AudioDataSet("48 kHz PCM");
    private final float[] audioDrainScratch = new float[NativeAudioInput.MAX_DRAIN];

    private final XYChart scopeChart;
    private final XYChart percentileChart;
    private final XYChart walkChart;
    private final XYChart audioChart;
    private final Zoomer scopeZoomer;
    private final Zoomer percentileZoomer;
    private final Zoomer walkZoomer;
    private final Zoomer audioZoomer;

    private final ListItem audioSourceRow = new ListItem("Input source");

    private final VBox latencyChartsBox;
    private final StackPane walkCard;
    private final StackPane audioCard;
    private final VBox chartsPane = new VBox();

    private final SegmentedControl mode = new SegmentedControl("Latency", "1M Walk", "Audio");
    private final SegmentedControl targetPicker = new SegmentedControl("0.5 ms", "1 ms", "2 ms");
    private final SegmentedControl ratePicker = new SegmentedControl("10 kHz", "100 kHz", "500 kHz");
    private final BooleanProperty spinToggle = new SimpleBooleanProperty(true);
    private final ListGroup latencyControls;
    private final ListGroup walkControls;
    private final ListGroup audioControls;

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
    private boolean audioPermissionPending;
    private AnimationTimer timer;

}

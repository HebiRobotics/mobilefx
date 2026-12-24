package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.Axis;
import io.fair_acc.chartfx.axes.AxisMode;
import io.fair_acc.chartfx.plugins.Zoomer;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleButton;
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
import us.hebi.mobile.incubator.audio.MobileAudio;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.apps.charts.AudioDataSet.AudioWaveRenderer;
import us.hebi.mobilefx.sampler.apps.charts.RandomWalkDataSet.MinMaxLineRenderer;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleFunction;

/**
 * The Live Charts demo with a segmented control for the modes:
 * <ul>
 * <li>Audio shows the 48 kHz waveform and the spectrogram of the microphone. This needs a phone that allows the
 * microphone, so the desktop and a refused permission show the reason instead.
 * <li>RNG shows a random walk of 1M points that streams at up to 500 kHz and zooms down to single samples.
 * <li>PID simulates the position loop of example 05 in hebi-charts at 200 Hz and shows the last 5 s. A segmented
 * control below the chart selects the gains, the target, or the plant.
 * <li>IMU shows x, y, and z of the gyroscope. It is only available on phones that have one.
 * </ul>
 * All modes except IMU open with a preview. A mode only runs after the user has started it. The thread, capture, or
 * sensor and the timer stop when the user pauses, switches the mode, or leaves the page.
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
        MinMaxLineRenderer.class,
        AudioWaveRenderer.class,
        DotLegendRenderer.class,
        Spectrogram.ImageRenderer.class,
}, resources = {
        "/io/fair_acc/chartfx/chart.css",
        // TODO: remove when the Zoomer of chart-fx no longer builds the icons of its hidden toolbar. ikonli loads the
        // fonts of all packs.
        "/META-INF/resources/ikonli/0.0.0/fonts/ikonli.ttf",
        "/META-INF/resources/fontawesome/4.7.0/fonts/fontawesome-webfont.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-brands-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-regular-400.ttf",
        "/META-INF/resources/fontawesome5/5.15.3/fonts/fa-solid-900.ttf"
})
public final class ChartsPage extends Page {

    public static Shell create() {
        return create(AudioMode.NATIVE_MICROPHONE);
    }

    static Shell create(AudioMode.Microphone microphone) {
        var shell = new Shell();
        shell.getStylesheets().addAll(CHART_STYLESHEET, STYLESHEET);
        shell.addTab("Live Charts", Icons.SETTINGS, new ChartsPage(microphone));
        return shell;
    }

    ChartsPage(AudioMode.Microphone microphone) {
        super("Live Charts");
        audio = new AudioMode(microphone, this::shouldRun, this::pause);
        walk = new WalkMode();
        pid = new PidMode();
        imu = new ImuMode();
        modes = List.of(audio, walk, pid, imu);

        chartsPane.getStyleClass().add("charts-pane");

        mode.setMaxWidth(Double.MAX_VALUE);
        if (MobileSensors.isAvailable(Sensor.GYROSCOPE)) {
            addImuMode();
        }
        mode.setSelectedIndex(currentMode);
        mode.selectedIndexProperty().addListener((obs, old, idx) -> {
            switchMode(idx.intValue());
        });

        for (var each : modes) {
            each.controlsProperty().addListener((obs, old, group) -> {
                if (getCurrentMode() == each) {
                    controls.getChildren().set(1, group);
                }
            });
            each.canRunProperty().addListener((obs, old, value) -> updateRunDisabled());
        }

        // in landscape Start is at the top of the controls, because the floating button would cover a slider
        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());

        tabs.getStyleClass().add("tabs");
        tabs.getChildren().setAll(columnRun, mode);
        for (var each : modes) {
            tabs.getChildren().addAll(each.getTabs());
        }
        controls.getChildren().setAll(tabs, getCurrentMode().controlsProperty().getValue());
        // only the charts shrink to fit the page on the screen, the controls keep their height
        controls.setMinHeight(Region.USE_PREF_SIZE);

        scroll = Page.createGroupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("charts-demo", Styles.GROUPED);

        HBox.setHgrow(chartsPane, Priority.ALWAYS);
        VBox.setVgrow(chartsPane, Priority.ALWAYS);
        // in portrait the charts take the height that the controls leave. Below their minimum height, the page scrolls.
        scroll.setFitToHeight(true);

        chartsPane.getChildren().setAll(getCurrentMode().getChart());
        column.getChildren().setAll(chartsPane, controls);

        layout.layoutBoundsProperty().addListener((obs, old, bounds) -> {
            // in split screen, half of a phone can be wider than tall, but it is too narrow for the controls beside the
            // chart
            boolean nowLandscape = bounds.getWidth() > bounds.getHeight() && bounds.getWidth() >= LANDSCAPE_MIN_WIDTH;
            if (nowLandscape != landscape) {
                landscape = nowLandscape;
                applyOrientation(layout);
            }
            // on a phone in landscape the two audio cards need every pixel of height for their plots
            layout.pseudoClassStateChanged(SHORT, bounds.getHeight() < SHORT_HEIGHT);
        });
        HBox.setHgrow(scroll, Priority.ALWAYS);
        setContent(layout);
        setScroller(scroll);
        setFab(run);

        updateSelected();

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
        for (var each : modes) {
            each.onShow();
        }
        startIfNeeded();
    }

    @Override
    public void onHide() {
        shown = false;
        for (var each : modes) {
            each.onHide();
        }
        stop();
    }

    XYChart getWalkChart() {
        return walk.getWalkChart();
    }

    XYChart getAudioChart() {
        return audio.getAudioChart();
    }

    Zoomer getWalkZoomer() {
        return walk.getWalkZoomer();
    }

    Zoomer getAudioZoomer() {
        return audio.getAudioZoomer();
    }

    SegmentedControl getMode() {
        return mode;
    }

    FloatingActionButton getRun() {
        return run;
    }

    Button getColumnRun() {
        return columnRun;
    }

    boolean isRunning() {
        return getCurrentMode().isRunning();
    }

    boolean isWorkerRunning() {
        return walk.getWalkData().isWorkerRunning() || MobileAudio.getFormat() != null || audio.getSpectrogram().isRunning();
    }

    Spectrogram getSpectrogram() {
        return audio.getSpectrogram();
    }

    XYChart getSpectrogramChart() {
        return audio.getSpectrogramChart();
    }

    RandomWalkDataSet getWalkData() {
        return walk.getWalkData();
    }

    XYChart getPidChart() {
        return pid.getPidChart();
    }

    SegmentedControl getPidSegments() {
        return pid.getPidSegments();
    }

    Slider getSetpoint() {
        return pid.getSetpoint();
    }

    XYChart getImuChart() {
        return imu.getImuChart();
    }

    ImuData getImuData() {
        return imu.getImuData();
    }

    // adds IMU after PID to the mode picker, only for phones with a gyroscope
    void addImuMode() {
        mode.getSegments().add(new ToggleButton("IMU"));
    }

    private void switchMode(int index) {
        // switching the mode pauses
        wanted = false;
        stop();
        updateRunButton();
        currentMode = index;
        var selected = getCurrentMode();
        chartsPane.getChildren().setAll(selected.getChart());
        var listCard = selected == pid || selected == imu;
        chartsPane.pseudoClassStateChanged(LIST_CARD, listCard);
        // in portrait the charts of PID and IMU keep their height so the y axis keeps its ticks, and the page scrolls
        scroll.setFitToHeight(!listCard);
        controls.getChildren().set(1, selected.controlsProperty().getValue());
        updateSelected();
    }

    private ChartMode getCurrentMode() {
        return modes.get(currentMode);
    }

    private void updateSelected() {
        for (var each : modes) {
            each.setSelected(each == getCurrentMode());
        }
        updateColumnRun();
        updateRunDisabled();
    }

    private void applyOrientation(HBox layout) {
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
        for (var each : modes) {
            each.setLandscape(landscape);
        }
        updateColumnRun();
        layout.pseudoClassStateChanged(LANDSCAPE, landscape);
    }

    // shows the Start button of the controls, which is only used in landscape
    private void updateColumnRun() {
        Nodes.setShown(columnRun, landscape);
    }

    // disables Start if the mode cannot run, such as Audio without the microphone
    private void updateRunDisabled() {
        run.setDisable(!getCurrentMode().canRunProperty().getValue());
        columnRun.setDisable(run.isDisable());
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

    private void pause() {
        wanted = false;
        stop();
        updateRunButton();
    }

    private boolean shouldRun() {
        return wanted && shown && showing.getValue();
    }

    private void startIfNeeded() {
        if (shouldRun() && !isRunning()) {
            getCurrentMode().start();
        }
    }

    private void stop() {
        if (isRunning()) {
            getCurrentMode().stop();
        }
    }

    private void updateRunButton() {
        run.setIcon(wanted ? Icons.STOP : Icons.PLAY);
        run.setText(wanted ? "Stop" : "Start");
    }

    static StackPane createCard(XYChart chart) {
        var card = new StackPane(chart);
        card.getStyleClass().add("chart-card");
        VBox.setVgrow(card, Priority.ALWAYS);
        return card;
    }

    static StringConverter<Number> createLabelFormatter(DoubleFunction<String> format) {
        return new StringConverter<>() {
            @Override
            public String toString(Number value) {
                return format.apply(value.doubleValue());
            }

            @Override
            public Number fromString(String string) {
                throw new UnsupportedOperationException();
            }
        };
    }

    // A mostly horizontal drag zooms into an X band and a mostly vertical one into a Y band. Touch has no secondary
    // click, so a double tap or a long press zooms all the way out.
    static Zoomer addZoomer(XYChart chart, AxisMode mode) {
        return addZoomer(chart, mode, () -> false);
    }

    // Restores auto ranging for the axes that had it at creation. fixedRanges restores the full ranges of the other
    // axes, and returns true if one of them was zoomed.
    static Zoomer addZoomer(XYChart chart, AxisMode mode, BooleanSupplier fixedRanges) {
        var autoRanging = chart.getAxes().stream().filter(Axis::isAutoRanging).toList();
        var zoomer = new Zoomer(mode) {
            // the oldest zoom only has the axes that the first drag zoomed, so this resets all of them
            @Override
            public boolean zoomOrigin() {
                boolean zoomed = super.zoomOrigin();
                for (Axis axis : autoRanging) {
                    zoomed |= !axis.isAutoRanging();
                    axis.setAutoRanging(true);
                }
                zoomed |= fixedRanges.getAsBoolean();
                clear();
                return zoomed;
            }
        };
        zoomer.setZoomScrollFilter(event -> false);
        zoomer.setAutoZoomEnabled(mode == AxisMode.XY);
        zoomer.setAddButtonsToToolBar(false);
        zoomer.setSliderVisible(false);
        zoomer.setZoomOriginMouseFilter(event -> false);
        chart.getPlugins().add(zoomer);
        var plot = chart.getPlotArea();
        plot.setTriggerDistance(0);
        // uses the pane of the canvas, because the plot area can only be picked on its children
        Gestures.installUnstyled(chart.getCanvas().getParent()).onDoubleTap(at -> zoomer.zoomOrigin()).onLongPress(at -> {
            // The press started a zoom band that would follow the finger, so this ends it
            Event.fireEvent(plot, new MouseEvent(MouseEvent.MOUSE_RELEASED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, false, false, false, false, false, true, null));
            zoomer.zoomOrigin();
        });
        Scrolling.claimDrags(plot);
        return zoomer;
    }

    static final String STYLESHEET = ChartsPage.class.getResource("charts.css").toExternalForm();
    static final String CHART_STYLESHEET = MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm();
    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final PseudoClass LIST_CARD = PseudoClass.getPseudoClass("list-card");
    static final PseudoClass SHORT = PseudoClass.getPseudoClass("short");
    static final double SHORT_HEIGHT = 480;
    static final double CONTROLS_WIDTH = 300;
    // the narrowest chart is 164 px wide
    static final double LANDSCAPE_MIN_WIDTH = 164 + CONTROLS_WIDTH;

    private final AudioMode audio;
    private final WalkMode walk;
    private final PidMode pid;
    private final ImuMode imu;
    // in the same order as the mode picker
    private final List<ChartMode> modes;
    private final VBox chartsPane = new VBox();

    private final SegmentedControl mode = new SegmentedControl("Audio", "RNG", "PID");

    private final VBox tabs = new VBox();
    private final VBox controls = new VBox();
    private final VBox column = new VBox();
    private final ScrollPane scroll;
    private final FloatingActionButton run = new FloatingActionButton(Icons.PLAY, "Start", this::toggle);
    private final Button columnRun = new Button();
    private final ObservableValue<Boolean> showing;

    private int currentMode;
    private boolean landscape;
    private boolean wanted;
    private boolean shown;

}

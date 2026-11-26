package us.hebi.mobilefx.sampler.apps.pid;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import io.fair_acc.chartfx.renderer.spi.BasicDataSetRenderer;
import io.fair_acc.chartfx.ui.css.DataSetNode;
import io.fair_acc.dataset.DataSet;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * The Live Chart demo: live PID tuning after hebi-charts' example 05, the response of a simulated position loop
 * (Simulation) over the last 5 s in a chart-fx chart above a segmented control that picks the gains, the target or the plant
 * to show below it, so that they tune in view of the chart, in landscape with the chart on the left and the controls scrolling on the right. The
 * chart opens on a finished run with the default gains, which a change of the settings while stopped redraws at once;
 * Run steps a fresh one at 200 Hz until Stop is tapped, pausing while the page is left; stopped, nothing redraws. Where
 * the phone has a gyroscope, PID | Phone IMU switches to its x, y and z at 200 Hz while running, either source running
 * or stopped as the other was.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "pid.css")
@Reachable(condition = io.fair_acc.chartfx.Chart.class, classes = {
        // ChartFX classes that use CSS property verification, as Scope's ReflectConfigLibs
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
        PidPage.DotLegendRenderer.class,
}, resources = {
        "/io/fair_acc/chartfx/chart.css"
})
public final class PidPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().addAll(CHART_STYLESHEET, STYLESHEET);
        shell.addTab("Live Charts", Icons.SETTINGS, new PidPage());
        return shell;
    }

    PidPage() {
        super("Live Charts");

        var yAxis = new DefaultNumericAxis();
        yAxis.setAutoRangePadding(0.1);
        renderer.setDrawMarker(false);
        chart = new XYChart(new DefaultNumericAxis(), yAxis);
        chart.getRenderers().setAll(renderer);
        // the toolbar and the hidden sides slide in from the edges on a mouse over, which a phone has no use for
        chart.getPlotArea().setTriggerDistance(0);
        var response = new ListItem();
        response.setContent(chart);
        // the chart alone, without the line of an empty title above it
        response.getTitleLabel().setManaged(false);

        setpoint.valueProperty().addListener((obs, old, value) -> {
            simulation.setTarget(value.doubleValue());
            recomputePreview();
        });
        autoFlip.addListener((obs, old, value) -> {
            simulation.setAutoFlip(value);
            recomputePreview();
        });
        iClamp.addListener((obs, old, value) -> {
            simulation.setIClamp(value);
            recomputePreview();
        });
        var targetGroup = new ListGroup("Target",
                ListItem.slider("Setpoint", setpoint, PidPage::oneDecimal),
                ListItem.toggle("Auto flip", autoFlip));
        var gains = new ListGroup("PID gains",
                slider("Kp", 0, 100, 5, simulation::setKp),
                slider("Ki", 0, 50, 0, simulation::setKi),
                slider("Kd", 0, 10, 0, simulation::setKd),
                ListItem.toggle("i Clamp", iClamp));
        var system = new ListGroup("System",
                slider("Mass", 0.01, 1, 0.5, simulation::setMass),
                slider("Damping", 0, 5, 1, simulation::setDamping),
                slider("Stiffness", 0, 20, 0, simulation::setStiffness));

        var groups = new ListGroup[]{gains, targetGroup, system};
        source.setMaxWidth(Double.MAX_VALUE);
        source.setSelectedIndex(PID);
        source.selectedIndexProperty().addListener((obs, old, index) -> setImu(index.intValue() == IMU));
        controls.getChildren().setAll(tabs, gains);
        segments.setMaxWidth(Double.MAX_VALUE);
        // in landscape Run sits at the top of the controls, where the floating one would cover a slider
        columnRun.getStyleClass().add(Styles.FILLED);
        columnRun.setMaxWidth(Double.MAX_VALUE);
        columnRun.textProperty().bind(run.textProperty());
        columnRun.graphicProperty().bind(run.iconProperty().map(Icon::create));
        columnRun.setOnAction(event -> toggle());
        tabs.getStyleClass().add("tabs");
        segments.setSelectedIndex(0);
        segments.selectedIndexProperty().addListener((obs, old, index) -> {
            if (index.intValue() >= 0) {
                controls.getChildren().set(1, groups[index.intValue()]);
            }
        });
        var card = new ListGroup(null, header, response);
        var column = new VBox(card, controls);
        var scroll = Page.groupedScrollPane(column);
        var layout = new HBox(scroll);
        layout.getStyleClass().addAll("pid", Styles.GROUPED);
        // in landscape the chart takes the height beside the controls, which scroll on their own
        VBox.setVgrow(chart, Priority.ALWAYS);
        VBox.setVgrow(response, Priority.ALWAYS);
        VBox.setVgrow(response.getParent(), Priority.ALWAYS);
        HBox.setHgrow(card, Priority.ALWAYS);
        layout.layoutBoundsProperty().addListener((obs, old, bounds) -> {
            boolean landscape = bounds.getWidth() > bounds.getHeight();
            if (landscape != (card.getParent() == layout)) {
                layout.getChildren().setAll(landscape ? List.of(card, scroll) : List.of(scroll));
                column.getChildren().setAll(landscape ? List.of(controls) : List.of(card, controls));
                card.getRows().setAll(landscape ? List.of(response) : List.of(header, response));
                this.landscape = landscape;
                updateTabs();
                setFab(landscape ? null : run);
                HBox.setHgrow(scroll, landscape ? null : Priority.ALWAYS);
                scroll.setPrefWidth(landscape ? CONTROLS_WIDTH : Region.USE_COMPUTED_SIZE);
                layout.pseudoClassStateChanged(LANDSCAPE, landscape);
            }
        });
        HBox.setHgrow(scroll, Priority.ALWAYS);
        setContent(layout);
        setScroller(scroll);
        setFab(run);
        if (MobileSensors.isAvailable(Sensor.GYROSCOPE)) {
            showSource();
        }
        // a finished run in the chart from the start, which Run replaces
        recomputePreview();
        // a closed demo or a hidden window gives no onHide
        showing = chart.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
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

    XYChart getChart() {
        return chart;
    }

    FloatingActionButton getRun() {
        return run;
    }

    Button getColumnRun() {
        return columnRun;
    }

    SegmentedControl getSegments() {
        return segments;
    }

    Slider getSetpoint() {
        return setpoint;
    }

    boolean isRunning() {
        return timer != null;
    }

    SegmentedControl getSource() {
        return source;
    }

    ListItem getHeader() {
        return header;
    }

    // PID | Phone IMU above the controls, where the phone has a gyroscope
    void showSource() {
        sourceShown = true;
        updateTabs();
    }

    /**
     * On the sensors' thread: a sample for the next frame, none while that frame's are full
     *
     * @param nanos [ns] on MobilePlatform.clockNanos(), [rad/s] x, y, z
     */
    void onImuSample(long nanos, double x, double y, double z) {
        synchronized (imu) {
            if (imuCount < IMU_BUFFER) {
                imuNanos[imuCount] = nanos;
                imu[3 * imuCount] = x;
                imu[3 * imuCount + 1] = y;
                imu[3 * imuCount + 2] = z;
                imuCount++;
            }
        }
    }

    private void updateTabs() {
        var children = new ArrayList<Node>();
        if (landscape) {
            children.add(columnRun);
        }
        if (sourceShown) {
            children.add(source);
        }
        children.add(segments);
        tabs.getChildren().setAll(children);
    }

    // the gyroscope's traces in place of the loop's, the loop's controls hidden, the new source running if the old one was
    private void setImu(boolean on) {
        if (timer != null) {
            stop();
        }
        renderer.getDatasets().setAll(on ? List.of(imuX, imuY, imuZ) : List.of(target, state));
        header.setSubtitle(on ? "Gyroscope x, y, z at 200 Hz (rad/s)" : SUBTITLE);
        segments.setVisible(!on);
        segments.setManaged(!on);
        var group = controls.getChildren().get(1);
        group.setVisible(!on);
        group.setManaged(!on);
        if (!on && !wanted) {
            recomputePreview();
        }
        update();
    }

    private boolean isImu() {
        return source.getSelectedIndex() == IMU;
    }

    // a finished run of the settings in the chart while stopped, the setpoint left where it is
    private void recomputePreview() {
        if (timer != null || isImu()) {
            return;
        }
        double setpoint = simulation.getTarget();
        simulation.reset();
        target.clear();
        state.clear();
        for (int i = 0; i < WINDOW_SAMPLES; i++) {
            simulation.step(DT);
            target.add(simulation.getTime(), simulation.getTarget());
            state.add(simulation.getTime(), simulation.getState());
        }
        target.publish();
        state.publish();
        simulation.setTarget(setpoint);
    }

    // the frame's samples into the traces, their time from the first since Run
    private void drainImu() {
        synchronized (imu) {
            for (int i = 0; i < imuCount; i++) {
                if (imuStart < 0) {
                    imuStart = imuNanos[i];
                }
                double time = (imuNanos[i] - imuStart) / 1e9;
                imuX.add(time, imu[3 * i]);
                imuY.add(time, imu[3 * i + 1]);
                imuZ.add(time, imu[3 * i + 2]);
            }
            imuCount = 0;
        }
        imuX.publish();
        imuY.publish();
        imuZ.publish();
    }

    private void toggle() {
        wanted = !wanted;
        update();
    }

    // runs while wanted, shown and in a showing window, the button names what a tap does
    private void update() {
        boolean run = wanted && shown && showing.getValue();
        if (run && timer == null) {
            start();
        } else if (!run && timer != null) {
            stop();
        }
        this.run.setIcon(wanted ? Icons.STOP : Icons.PLAY);
        this.run.setText(wanted ? "Stop" : "Run");
    }

    private void start() {
        if (isImu()) {
            startImu();
            return;
        }
        simulation.reset();
        target.clear();
        state.clear();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                if (start < 0) {
                    start = now;
                }
                sample((now - start) / 1e9);
            }

            private long start = -1;

        };
        timer.start();
    }

    // the gyroscope's samples published once per frame
    private void startImu() {
        imuX.clear();
        imuY.clear();
        imuZ.clear();
        synchronized (imu) {
            imuCount = 0;
            imuStart = -1;
        }
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                drainImu();
            }

        };
        timer.start();
        MobileSensors.start(Sensor.GYROSCOPE, HZ, (nanos, x, y, z, unused) -> onImuSample(nanos, x, y, z));
    }

    private void stop() {
        MobileSensors.stop(Sensor.GYROSCOPE);
        timer.stop();
        timer = null;
    }

    // the steps up to the elapsed time, published once per frame, the setpoint following a flip
    private void sample(double elapsed) {
        while (simulation.getTime() + DT <= elapsed) {
            simulation.step(DT);
            target.add(simulation.getTime(), simulation.getTarget());
            state.add(simulation.getTime(), simulation.getState());
        }
        target.publish();
        state.publish();
        setpoint.setValue(simulation.getTarget());
    }

    // a settings row whose slider sets the simulation's value, from the start, and redraws its run while stopped
    private ListItem slider(String title, double min, double max, double value, DoubleConsumer setter) {
        var slider = new Slider(min, max, value);
        setter.accept(value);
        slider.valueProperty().addListener((obs, old, now) -> {
            setter.accept(now.doubleValue());
            recomputePreview();
        });
        return ListItem.slider(title, slider, max <= 1 ? PidPage::twoDecimals : PidPage::oneDecimal);
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String twoDecimals(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    // a dot in the series' color in the legend, which chart-fx.css sizes, where chart-fx draws a line
    static final class DotLegendRenderer extends BasicDataSetRenderer {

        DotLegendRenderer(DataSet... dataSets) {
            super(dataSets);
        }

        @Override
        public boolean drawLegendSymbol(DataSetNode style, Canvas canvas) {
            var gc = canvas.getGraphicsContext2D();
            gc.setFill(style.getLineColor());
            gc.fillOval(0, 0, canvas.getWidth(), canvas.getHeight());
            return true;
        }

    }

    private static final String STYLESHEET = PidPage.class.getResource("pid.css").toExternalForm();
    private static final String CHART_STYLESHEET = MobileTheme.class.getResource("theme/third-party/chart-fx.css").toExternalForm();

    private static final PseudoClass LANDSCAPE = PseudoClass.getPseudoClass("landscape");
    private static final double CONTROLS_WIDTH = 300;

    private static final int HZ = 200;
    private static final double DT = 1.0 / HZ;
    private static final int WINDOW_SAMPLES = 5 * HZ;
    private static final String SUBTITLE = "200 Hz mass-spring-damper";
    private static final int PID = 0;
    private static final int IMU = 1;
    // the gyroscope's samples of a frame, well above 200 Hz at 30 frames a second
    private static final int IMU_BUFFER = 64;

    private final Simulation simulation = new Simulation();
    // by style class, pid.css colors them
    private final Trace target = new Trace("Setpoint", WINDOW_SAMPLES).addStyleClasses("setpoint");
    private final Trace state = new Trace("State", WINDOW_SAMPLES).addStyleClasses("state");
    private final Trace imuX = new Trace("X", WINDOW_SAMPLES).addStyleClasses("x");
    private final Trace imuY = new Trace("Y", WINDOW_SAMPLES).addStyleClasses("y");
    private final Trace imuZ = new Trace("Z", WINDOW_SAMPLES).addStyleClasses("z");
    private final DotLegendRenderer renderer = new DotLegendRenderer(target, state);
    private final ListItem header = new ListItem("Position loop", SUBTITLE);
    private final XYChart chart;
    private final SegmentedControl source = new SegmentedControl("PID", "Phone IMU");
    private final SegmentedControl segments = new SegmentedControl("Gains", "Target", "System");
    private final VBox tabs = new VBox(segments);
    private final VBox controls = new VBox();
    private final long[] imuNanos = new long[IMU_BUFFER];
    private final double[] imu = new double[3 * IMU_BUFFER];
    private int imuCount;
    private long imuStart = -1;
    private boolean sourceShown;
    private boolean landscape;
    private final Slider setpoint = new Slider(-5, 5, 1);
    private final BooleanProperty autoFlip = new SimpleBooleanProperty(true);
    private final BooleanProperty iClamp = new SimpleBooleanProperty(true);
    private final FloatingActionButton run = new FloatingActionButton(Icons.PLAY, "Run", this::toggle);
    private final Button columnRun = new Button();
    private final ObservableValue<Boolean> showing;
    private boolean wanted;
    private boolean shown;
    private AnimationTimer timer;

}

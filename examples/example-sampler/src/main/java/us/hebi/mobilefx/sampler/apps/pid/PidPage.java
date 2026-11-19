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

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

/**
 * The Live Chart demo: live PID tuning after hebi-charts' example 05, the response of a simulated position loop
 * (Simulation) over the last 5 s in a chart-fx chart above a segmented control that picks the gains, the target or the plant
 * to show below it, so that they tune in view of the chart, in landscape with the chart on the left and the controls scrolling on the right. The
 * chart opens on a finished run with the default gains; Run steps a fresh one at 200 Hz until Stop is tapped, pausing
 * while the page is left; stopped, nothing redraws.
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
        var renderer = new DotLegendRenderer(target, state);
        renderer.setDrawMarker(false);
        chart = new XYChart(new DefaultNumericAxis(), yAxis);
        chart.getRenderers().setAll(renderer);
        // the toolbar and the hidden sides slide in from the edges on a mouse over, which a phone has no use for
        chart.getPlotArea().setTriggerDistance(0);
        var header = new ListItem("Position loop", "A simulated mass-spring-damper at 200 Hz");
        var response = new ListItem();
        response.setContent(chart);
        // the chart alone, without the line of an empty title above it
        response.getTitleLabel().setManaged(false);

        setpoint.valueProperty().addListener((obs, old, value) -> simulation.setTarget(value.doubleValue()));
        autoFlip.addListener((obs, old, value) -> simulation.setAutoFlip(value));
        iClamp.addListener((obs, old, value) -> simulation.setIClamp(value));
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
        var controls = new VBox(tabs, gains);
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
                tabs.getChildren().setAll(landscape ? List.of(columnRun, segments) : List.of(segments));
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
        // a finished run in the chart from the start, which Run replaces
        sample(WINDOW_SAMPLES * DT);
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

    private void stop() {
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

    // a settings row whose slider sets the simulation's value, from the start
    private static ListItem slider(String title, double min, double max, double value, DoubleConsumer setter) {
        var slider = new Slider(min, max, value);
        setter.accept(value);
        slider.valueProperty().addListener((obs, old, now) -> setter.accept(now.doubleValue()));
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

    private final Simulation simulation = new Simulation();
    private final Trace target = new Trace("Setpoint", WINDOW_SAMPLES);
    private final Trace state = new Trace("State", WINDOW_SAMPLES);
    private final XYChart chart;
    private final SegmentedControl segments = new SegmentedControl("Gains", "Target", "System");
    private final VBox tabs = new VBox(segments);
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

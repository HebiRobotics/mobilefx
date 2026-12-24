package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.SegmentedControl;

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;

import static us.hebi.mobilefx.controls.Nodes.setShown;

/**
 * The PID mode of the Live Charts, which shows how the position loop responds to the gains, the target, and the plant
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class PidMode extends ChartMode {

    PidMode() {
        var y = new DefaultNumericAxis();
        y.setAutoRangePadding(0.1);
        var renderer = new DotLegendRenderer(data.getTarget(), data.getState());
        renderer.setDrawMarker(false);
        chart = new XYChart(new DefaultNumericAxis(), y);
        chart.getRenderers().setAll(renderer);
        chart.getPlotArea().setTriggerDistance(0);
        response.setContent(chart);
        // only the chart, without the empty title line above it
        response.getTitleLabel().setManaged(false);
        card = new ListGroup(null, header, response);

        chart.getStyleClass().add("pid-chart");
        // in landscape the chart takes the full height beside the controls, which scroll separately
        VBox.setVgrow(chart, Priority.ALWAYS);
        VBox.setVgrow(response, Priority.ALWAYS);
        VBox.setVgrow(response.getParent(), Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);

        var simulation = data.getSimulation();
        setpoint.valueProperty().addListener((obs, old, value) -> {
            simulation.setTarget(value.doubleValue());
            loadPreview();
        });
        autoFlip.addListener((obs, old, value) -> {
            simulation.setAutoFlip(value);
            loadPreview();
        });
        iClamp.addListener((obs, old, value) -> {
            simulation.setIClamp(value);
            loadPreview();
        });
        var target = new ListGroup("Target",
                ListItem.slider("Setpoint", setpoint, PidMode::formatOneDecimal),
                ListItem.toggle("Auto flip", autoFlip));
        var gains = new ListGroup("PID gains",
                createSliderRow("Kp", 0, 100, 5, simulation::setKp),
                createSliderRow("Ki", 0, 50, 0, simulation::setKi),
                createSliderRow("Kd", 0, 10, 0, simulation::setKd),
                ListItem.toggle("i Clamp", iClamp));
        var system = new ListGroup("System",
                createSliderRow("Mass", 0.01, 1, 0.5, simulation::setMass),
                createSliderRow("Damping", 0, 5, 1, simulation::setDamping),
                createSliderRow("Stiffness", 0, 20, 0, simulation::setStiffness));
        groups = new ListGroup[]{gains, target, system};
        segments.setMaxWidth(Double.MAX_VALUE);
        segments.setSelectedIndex(0);
        setControls(groups[0]);
        segments.selectedIndexProperty().addListener((obs, old, index) -> {
            setControls(groups[index.intValue()]);
        });
        // Opens with a finished run in the chart. Start replaces it
        loadPreview();
    }

    @Override
    Node getChart() {
        return card;
    }

    @Override
    List<Node> getTabs() {
        return List.of(segments);
    }

    @Override
    void setSelected(boolean selected) {
        setShown(segments, selected);
    }

    @Override
    void setLandscape(boolean landscape) {
        card.getRows().setAll(landscape ? List.of(response) : List.of(header, response));
    }

    @Override
    boolean isRunning() {
        return timer != null;
    }

    @Override
    void start() {
        data.reset();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                if (start < 0) {
                    start = now;
                }
                data.advanceTo((now - start) / 1e9);
                setpoint.setValue(data.getSimulation().getTarget());
            }

            private long start = -1;

        };
        timer.start();
    }

    @Override
    void stop() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    XYChart getPidChart() {
        return chart;
    }

    SegmentedControl getPidSegments() {
        return segments;
    }

    Slider getSetpoint() {
        return setpoint;
    }

    // shows a finished run of the current settings while the simulation is stopped
    private void loadPreview() {
        if (timer != null) {
            return;
        }
        data.loadPreview();
    }

    // A row with a slider for a value of the simulation, which also sets the initial value. While the simulation is
    // stopped, a change redraws the finished run.
    private ListItem createSliderRow(String title, double min, double max, double value, DoubleConsumer setter) {
        var slider = new Slider(min, max, value);
        setter.accept(value);
        slider.valueProperty().addListener((obs, old, now) -> {
            setter.accept(now.doubleValue());
            loadPreview();
        });
        return ListItem.slider(title, slider, max <= 1 ? PidMode::formatTwoDecimals : PidMode::formatOneDecimal);
    }

    private static String formatOneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String formatTwoDecimals(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private final PidData data = new PidData();
    private final XYChart chart;
    private final ListItem header = new ListItem("Position loop", "200 Hz mass-spring-damper");
    private final ListItem response = new ListItem();
    private final ListGroup card;
    private final SegmentedControl segments = new SegmentedControl("Gains", "Target", "System");
    private final ListGroup[] groups;
    private final Slider setpoint = new Slider(-5, 5, 1);
    private final BooleanProperty autoFlip = new SimpleBooleanProperty(true);
    private final BooleanProperty iClamp = new SimpleBooleanProperty(true);

    private AnimationTimer timer;

}

package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.control.Slider;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.SegmentedControl;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

import static us.hebi.mobilefx.sampler.apps.charts.ChartsPage.setShown;

/**
 * The Live Charts' PID mode: the position loop's response with its gains, target and plant, or the phone's gyroscope
 *
 * @author Florian Enner
 * @since 27 Nov 2026
 */
final class PidMode extends ChartMode {

    PidMode(BooleanSupplier wanted, Runnable update) {
        this.wanted = wanted;
        this.update = update;

        var y = new DefaultNumericAxis();
        y.setAutoRangePadding(0.1);
        renderer.setDrawMarker(false);
        chart = new XYChart(new DefaultNumericAxis(), y);
        chart.getRenderers().setAll(renderer);
        chart.getPlotArea().setTriggerDistance(0);
        response.setContent(chart);
        // the chart alone, without the line of an empty title above it
        response.getTitleLabel().setManaged(false);
        card = new ListGroup(null, header, response);

        chart.getStyleClass().add("pid-chart");
        // in landscape the chart takes the height beside the controls, which scroll on their own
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
                ListItem.slider("Setpoint", setpoint, PidMode::oneDecimal),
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
        groups = new ListGroup[]{gains, target, system};
        source.setMaxWidth(Double.MAX_VALUE);
        source.setSelectedIndex(SOURCE_LOOP);
        source.selectedIndexProperty().addListener((obs, old, index) -> setImu(index.intValue() == SOURCE_IMU));
        segments.setMaxWidth(Double.MAX_VALUE);
        segments.setSelectedIndex(0);
        controls.set(groups[0]);
        segments.selectedIndexProperty().addListener((obs, old, index) -> {
            if (index.intValue() >= 0) {
                controls.set(groups[index.intValue()]);
            }
        });
        if (MobileSensors.isAvailable(Sensor.GYROSCOPE)) {
            showPidSource();
        }
        updateTabs();
        // a finished run in the chart from the start, which Start replaces
        loadPreview();
    }

    @Override
    Node getChart() {
        return card;
    }

    @Override
    ObservableValue<Node> controlsProperty() {
        return controls;
    }

    @Override
    List<Node> getTabs() {
        return List.of(source, segments);
    }

    @Override
    void setSelected(boolean selected) {
        this.selected = selected;
        updateTabs();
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
        if (isImu()) {
            startImu();
        } else {
            startPid();
        }
    }

    @Override
    void stop() {
        MobileSensors.stop(Sensor.GYROSCOPE);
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

    SegmentedControl getPidSource() {
        return source;
    }

    Slider getSetpoint() {
        return setpoint;
    }

    ListItem getPidHeader() {
        return header;
    }

    PidData getPidData() {
        return data;
    }

    // PID | Phone IMU above the PID mode's controls, where the phone has a gyroscope
    void showPidSource() {
        sourceShown = true;
        updateTabs();
    }

    // in the PID mode its source where there is a gyroscope and its groups for the loop
    private void updateTabs() {
        setShown(source, selected && sourceShown);
        setShown(segments, selected && !isImu());
    }

    // the gyroscope's traces in place of the loop's, the loop's controls hidden, the new source running if the old one was
    private void setImu(boolean on) {
        if (timer != null) {
            stop();
        }
        renderer.getDatasets().setAll(on
                ? List.of(data.getImuX(), data.getImuY(), data.getImuZ())
                : List.of(data.getTarget(), data.getState()));
        header.setSubtitle(on ? IMU_SUBTITLE : PID_SUBTITLE);
        updateTabs();
        for (var group : groups) {
            setShown(group, !on);
        }
        if (!on && !wanted.getAsBoolean()) {
            loadPreview();
        }
        update.run();
    }

    private boolean isImu() {
        return source.getSelectedIndex() == SOURCE_IMU;
    }

    // a finished run of the settings in the chart while stopped
    private void loadPreview() {
        if (timer != null || isImu()) {
            return;
        }
        data.loadPreview();
    }

    // a fresh run at 200 Hz, the setpoint following a flip
    private void startPid() {
        data.reset();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                if (start < 0) {
                    start = now;
                }
                data.sample((now - start) / 1e9);
                setpoint.setValue(data.getSimulation().getTarget());
            }

            private long start = -1;

        };
        timer.start();
    }

    // the gyroscope's samples published once per frame
    private void startImu() {
        data.resetImu();
        timer = new AnimationTimer() {

            @Override
            public void handle(long now) {
                data.drainImu();
            }

        };
        timer.start();
        MobileSensors.start(Sensor.GYROSCOPE, PidData.HZ, (nanos, x, y, z, unused) -> data.onImuSample(nanos, x, y, z));
    }

    // a settings row whose slider sets the simulation's value, from the start, and redraws its run while stopped
    private ListItem slider(String title, double min, double max, double value, DoubleConsumer setter) {
        var slider = new Slider(min, max, value);
        setter.accept(value);
        slider.valueProperty().addListener((obs, old, now) -> {
            setter.accept(now.doubleValue());
            loadPreview();
        });
        return ListItem.slider(title, slider, max <= 1 ? PidMode::twoDecimals : PidMode::oneDecimal);
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String twoDecimals(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static final int SOURCE_LOOP = 0;
    private static final int SOURCE_IMU = 1;
    private static final String PID_SUBTITLE = "200 Hz mass-spring-damper";
    private static final String IMU_SUBTITLE = "Gyroscope x, y, z at 200 Hz (rad/s)";

    private final BooleanSupplier wanted;
    private final Runnable update;
    private final PidData data = new PidData();
    private final PidData.DotLegendRenderer renderer = new PidData.DotLegendRenderer(data.getTarget(), data.getState());
    private final XYChart chart;
    private final ListItem header = new ListItem("Position loop", PID_SUBTITLE);
    private final ListItem response = new ListItem();
    private final ListGroup card;
    private final SegmentedControl source = new SegmentedControl("PID", "Phone IMU");
    private final SegmentedControl segments = new SegmentedControl("Gains", "Target", "System");
    private final ListGroup[] groups;
    private final Slider setpoint = new Slider(-5, 5, 1);
    private final BooleanProperty autoFlip = new SimpleBooleanProperty(true);
    private final BooleanProperty iClamp = new SimpleBooleanProperty(true);
    private final ObjectProperty<Node> controls = new SimpleObjectProperty<>();

    private boolean sourceShown;
    private boolean selected;
    private AnimationTimer timer;

}

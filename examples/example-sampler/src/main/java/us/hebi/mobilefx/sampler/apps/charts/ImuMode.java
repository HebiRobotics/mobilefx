package us.hebi.mobilefx.sampler.apps.charts;

import io.fair_acc.chartfx.XYChart;
import io.fair_acc.chartfx.axes.spi.DefaultNumericAxis;
import javafx.animation.AnimationTimer;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;

import java.util.List;

/**
 * The IMU mode of the Live Charts, which shows the gyroscope of the phone. Phones without a gyroscope do not have this
 * mode.
 *
 * @author Florian Enner
 * @since 30 Nov 2026
 */
final class ImuMode extends ChartMode {

    ImuMode() {
        var y = new DefaultNumericAxis();
        y.setAutoRangePadding(0.1);
        var renderer = new DotLegendRenderer(data.getX(), data.getY(), data.getZ());
        renderer.setDrawMarker(false);
        chart = new XYChart(new DefaultNumericAxis(), y);
        chart.getRenderers().setAll(renderer);
        chart.getPlotArea().setTriggerDistance(0);
        response.setContent(chart);
        // only the chart, without the empty title line above it
        response.getTitleLabel().setManaged(false);
        card = new ListGroup(null, header, response);

        chart.getStyleClass().add("imu-chart");
        VBox.setVgrow(chart, Priority.ALWAYS);
        VBox.setVgrow(response, Priority.ALWAYS);
        VBox.setVgrow(response.getParent(), Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);

        // no controls below the mode picker
        setControls(new Region());
    }

    @Override
    Node getChart() {
        return card;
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
                data.drain();
            }

        };
        timer.start();
        MobileSensors.start(Sensor.GYROSCOPE, ImuData.HZ, (nanos, x, y, z, unused) -> data.onSample(nanos, x, y, z));
    }

    @Override
    void stop() {
        MobileSensors.stop(Sensor.GYROSCOPE);
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    XYChart getImuChart() {
        return chart;
    }

    ImuData getImuData() {
        return data;
    }

    private final ImuData data = new ImuData();
    private final XYChart chart;
    private final ListItem header = new ListItem("Gyroscope", "x, y, z at max rate (rad/s)");
    private final ListItem response = new ListItem();
    private final ListGroup card;
    private AnimationTimer timer;

}

package us.hebi.graalvm.mobile.example.services;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.graalvm.mobile.sensors.MobileSensors;
import us.hebi.graalvm.mobile.sensors.MobileSensors.SampleListener;
import us.hebi.graalvm.mobile.sensors.MobileSensors.Sensor;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * mobile-sensors: starts every sensor at a rate and shows once a second what arrived of each,
 * the rate, the shortest and longest gap between the OS's timestamps and the last sample. The
 * sensors stop when the page leaves the scene.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class SensorsPage extends VBox {

    SensorsPage() {
        super(12);
        FlowPane buttons = new FlowPane(12, 12);
        for (int rateHz : new int[]{50, 100, 200}) {
            Button start = new Button("Start " + rateHz + " Hz");
            start.setOnAction(event -> start(rateHz));
            buttons.getChildren().add(start);
        }
        Button stop = new Button("Stop");
        stop.setOnAction(event -> stop());
        Button pressure = new Button("Ask for pressure");
        pressure.setOnAction(event -> MobileSensors.requestPressure().thenAcceptAsync(allowed -> {
            pressure.setText("Pressure: " + (allowed ? "allowed" : "denied"));
            System.out.println("services: pressure " + allowed);
        }, Platform::runLater));
        buttons.getChildren().addAll(stop, pressure);
        getChildren().add(buttons);

        for (Sensor sensor : Sensor.values()) {
            Label label = new Label(sensor + (MobileSensors.isAvailable(sensor) ? " stopped" : " not available"));
            label.setWrapText(true);
            labels.put(sensor, label);
            getChildren().add(label);
        }

        refresh.setCycleCount(Timeline.INDEFINITE);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stop();
            }
        });
    }

    private void start(int rateHz) {
        for (Sensor sensor : START_ORDER) {
            Samples samples = new Samples();
            received.put(sensor, samples);
            MobileSensors.start(sensor, rateHz, samples);
        }
        System.out.println("services: sensors started at " + rateHz + " Hz");
        refresh.playFromStart();
    }

    private void stop() {
        refresh.stop();
        for (Sensor sensor : Sensor.values()) {
            MobileSensors.stop(sensor);
            if (received.remove(sensor) != null && MobileSensors.isAvailable(sensor)) {
                labels.get(sensor).setText(sensor + " stopped");
            }
        }
    }

    private void show() {
        received.forEach((sensor, samples) -> {
            if (MobileSensors.isAvailable(sensor)) {
                String text = sensor + " " + samples.takeSecond();
                System.out.println("services: " + text);
                labels.get(sensor).setText(text);
            }
        });
    }

    /**
     * What arrived since the last look. Filled on the sensors' thread
     */
    private static final class Samples implements SampleListener {

        @Override
        public synchronized void onSample(long nanos, double a, double b, double c, double d) {
            count++;
            if (lastNanos != 0) {
                long gap = nanos - lastNanos;
                minGapNanos = Math.min(minGapNanos, gap);
                maxGapNanos = Math.max(maxGapNanos, gap);
            }
            lastNanos = nanos;
            this.a = a;
            this.b = b;
            this.c = c;
            this.d = d;
        }

        synchronized String takeSecond() {
            if (count == 0) {
                return "no samples";
            }
            String text = count < 2
                    ? String.format(Locale.ROOT, "%d Hz, last %.3f %.3f %.3f %.3f", count, a, b, c, d)
                    : String.format(Locale.ROOT, "%d Hz, gaps %.2f to %.2f ms, last %.3f %.3f %.3f %.3f",
                    count, minGapNanos * 1E-6, maxGapNanos * 1E-6, a, b, c, d);
            count = 0;
            minGapNanos = Long.MAX_VALUE;
            maxGapNanos = Long.MIN_VALUE;
            return text;
        }

        private int count;
        private long lastNanos;
        private long minGapNanos = Long.MAX_VALUE;
        private long maxGapNanos = Long.MIN_VALUE;
        private double a, b, c, d;

    }

    // Linear acceleration first, see MobileSensors.start
    private static final Sensor[] START_ORDER = {Sensor.LINEAR_ACCELERATION, Sensor.ACCELEROMETER, Sensor.GYROSCOPE,
            Sensor.MAGNETOMETER, Sensor.ORIENTATION, Sensor.PRESSURE};

    private final Map<Sensor, Label> labels = new EnumMap<>(Sensor.class);
    private final Map<Sensor, Samples> received = new EnumMap<>(Sensor.class);
    private final Timeline refresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> show()));

}

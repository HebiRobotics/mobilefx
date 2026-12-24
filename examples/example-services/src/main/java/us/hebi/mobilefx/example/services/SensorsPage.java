package us.hebi.mobilefx.example.services;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobile.sensors.MobileSensors;
import us.hebi.mobile.sensors.MobileSensors.SampleListener;
import us.hebi.mobile.sensors.MobileSensors.Sensor;
import us.hebi.mobile.sensors.SensorSamples;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * MobileSensors: starts every sensor at a rate, with a listener or pulled by a reader thread. Once a second it shows
 * what arrived of each: the rate, the shortest and longest gap between the OS's timestamps, and the last sample. The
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
        Button pull = new Button("Pull 100 Hz");
        pull.setOnAction(event -> startReader(100));
        buttons.getChildren().add(pull);
        Button stop = new Button("Stop");
        stop.setOnAction(event -> stop());
        Button pressure = new Button("Ask for pressure");
        pressure.setOnAction(event -> MobileSensors.requestPermission().thenAcceptAsync(status -> {
            pressure.setText("Pressure: " + status);
            System.out.println("services: pressure " + status);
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
            SampleStats samples = new SampleStats();
            received.put(sensor, samples);
            MobileSensors.start(sensor, rateHz, samples);
        }
        System.out.println("services: sensors started at " + rateHz + " Hz");
        refresh.playFromStart();
    }

    private void startReader(int rateHz) {
        stop();
        for (Sensor sensor : START_ORDER) {
            received.put(sensor, new SampleStats());
            MobileSensors.start(sensor, rateHz);
        }
        System.out.println("services: sensors pulled at " + rateHz + " Hz");
        refresh.playFromStart();
        if (received.keySet().stream().anyMatch(MobileSensors::isAvailable)) { // read returns at once without one
            Map<Sensor, SampleStats> targets = new EnumMap<>(received);
            pulling = true;
            reader = new Thread(() -> read(targets), "services-sensors");
            reader.setDaemon(true);
            reader.start();
        }
    }

    /**
     * Runs on the reader thread, which owns the sensors' queue until its last read after the stop
     */
    private void read(Map<Sensor, SampleStats> targets) {
        SensorSamples batch = new SensorSamples(256);
        while (pulling) {
            int count = MobileSensors.read(batch, 100, TimeUnit.MILLISECONDS);
            for (int i = 0; i < count; i++) {
                SampleStats samples = targets.get(batch.getSensor(i));
                if (samples != null) {
                    samples.onSample(batch.getTimestampNanos(i), batch.getValue(i, 0), batch.getValue(i, 1),
                            batch.getValue(i, 2), batch.getValue(i, 3));
                }
            }
        }
        MobileSensors.read(batch, 0, TimeUnit.MILLISECONDS); // closes the queue, the sensors stopped before the flag
    }

    private void stop() {
        refresh.stop();
        for (Sensor sensor : Sensor.values()) {
            MobileSensors.stop(sensor);
            if (received.remove(sensor) != null && MobileSensors.isAvailable(sensor)) {
                labels.get(sensor).setText(sensor + " stopped");
            }
        }
        if (reader != null) {
            pulling = false;
            try {
                // A read wakes on the stop and the next one closes the queue, so this is short
                reader.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            reader = null;
        }
    }

    private void show() {
        received.forEach((sensor, samples) -> {
            if (MobileSensors.isAvailable(sensor)) {
                String text = sensor + " " + samples.describeAndReset();
                System.out.println("services: " + text);
                labels.get(sensor).setText(text);
            }
        });
    }

    /**
     * What arrived since the last look. Filled on the sensors' thread or the reader's
     */
    private static final class SampleStats implements SampleListener {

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

        synchronized String describeAndReset() {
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
    private final Map<Sensor, SampleStats> received = new EnumMap<>(Sensor.class);
    private Thread reader;
    private volatile boolean pulling;
    private final Timeline refresh = new Timeline(new KeyFrame(Duration.seconds(1), event -> show()));

}

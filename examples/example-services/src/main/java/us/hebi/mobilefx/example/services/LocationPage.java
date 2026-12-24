package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.location.MobileLocation.Location;
import us.hebi.mobile.location.MobileLocation.LocationListener;

import java.util.Locale;

/**
 * Shows the calls of {@code MobileLocation}. It asks for the permission, and starts and stops the location updates. The
 * label shows the last fix, the number of fixes, and the thread of the callback. The updates stop when the page leaves
 * the scene.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class LocationPage extends VBox {

    LocationPage() {
        super(24);
        Button ask = new Button("Ask for location");
        ask.setOnAction(event -> MobileLocation.requestPermission().thenAcceptAsync(
                status -> showResult("location " + status), Platform::runLater));
        Button start = new Button("Start location");
        start.setOnAction(event -> {
            count = 0;
            MobileLocation.removeLocationListener(shown);
            MobileLocation.addLocationListener(shown, Platform::runLater);
            showResult(MobileLocation.start() ? "location started" : "location not started, enabled " + MobileLocation.isEnabled()
                    + ", permission " + MobileLocation.checkPermission());
        });
        Button stop = new Button("Stop location");
        stop.setOnAction(event -> {
            stop();
            showResult("location stopped after " + count + " fixes");
        });
        Button fail = new Button("Throwing listener");
        fail.setOnAction(event -> {
            MobileLocation.removeLocationListener(throwing);
            MobileLocation.addLocationListener(throwing, Runnable::run);
            showResult(MobileLocation.start() ? "location started with a listener that throws" : "location not started");
        });

        said.setWrapText(true);
        said.setText((MobileLocation.isAvailable() ? "location available" : "location not available")
                + (MobileLocation.isEnabled() ? ", on" : ", off"));
        getChildren().addAll(new FlowPane(12, 12, ask, start, stop, fail), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                stop();
            }
        });
    }

    private void stop() {
        MobileLocation.stop();
        MobileLocation.removeLocationListener(shown);
        MobileLocation.removeLocationListener(throwing);
    }

    // runs on the FX thread
    private void onLocation(Location fix) {
        String text = String.format(Locale.ROOT, "fix %.5f %.5f, altitude %.1f m, ellipsoidal %.1f m, accuracy %.1f m "
                        + "and %.1f m, %.2f m/s course %.0f deg, %.1f s old, utc %tT, thread %s",
                fix.getLatitude(), fix.getLongitude(), fix.getAltitude(), fix.getEllipsoidalAltitude(),
                fix.getHorizontalAccuracy(), fix.getVerticalAccuracy(), fix.getSpeed(), fix.getCourse(),
                (System.currentTimeMillis() - fix.getUtcMillis()) * 1E-3, fix.getUtcMillis(), Thread.currentThread().getName());
        long gapMillis = lastNanos == 0 ? 0 : (fix.getClockNanos() - lastNanos) / 1_000_000;
        lastNanos = fix.getClockNanos();
        showResult(++count + " " + text + ", " + gapMillis + " ms after the one before");
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private final LocationListener shown = this::onLocation;
    private final LocationListener throwing = fix -> {
        throw new IllegalStateException("thrown by the listener at " + fix.getClockNanos());
    };
    private int count;
    private long lastNanos;

}

package us.hebi.graalvm.mobile.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.mobile.location.MobileLocation;
import us.hebi.graalvm.mobile.location.MobileLocation.Location;

import java.util.Locale;

/**
 * mobile-location: asks for the permission, starts and stops the fixes and shows the last one
 * with the thread it came on and the count. The fixes stop when the page leaves the scene.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
class LocationPage extends VBox {

    LocationPage() {
        super(24);
        Button ask = new Button("Ask for location");
        ask.setOnAction(event -> MobileLocation.request().thenAcceptAsync(
                granted -> say("location " + (granted ? "allowed" : "denied")), Platform::runLater));
        Button start = new Button("Start location");
        start.setOnAction(event -> {
            count = 0;
            MobileLocation.start(this::onLocation);
            say("location started");
        });
        Button stop = new Button("Stop location");
        stop.setOnAction(event -> {
            MobileLocation.stop();
            say("location stopped after " + count + " fixes");
        });
        Button fail = new Button("Throwing listener");
        fail.setOnAction(event -> {
            MobileLocation.start(fix -> {
                throw new IllegalStateException("thrown by the listener at " + fix.getNanos());
            });
            say("location started with a listener that throws");
        });

        said.setWrapText(true);
        said.setText(MobileLocation.isAvailable() ? "location available" : "location not available");
        getChildren().addAll(new FlowPane(12, 12, ask, start, stop, fail), said);
        sceneProperty().addListener((property, old, scene) -> {
            if (scene == null) {
                MobileLocation.stop();
            }
        });
    }

    // The OS's thread
    private void onLocation(Location fix) {
        String text = String.format(Locale.ROOT, "fix %.5f %.5f, altitude %.1f m, ellipsoidal %.1f m, accuracy %.1f m "
                        + "and %.1f m, %.2f m/s heading %.0f deg, %.1f s old, utc %tT, thread %s",
                fix.getLatitude(), fix.getLongitude(), fix.getAltitude(), fix.getEllipsoidalAltitude(),
                fix.getHorizontalAccuracy(), fix.getVerticalAccuracy(), fix.getSpeed(), fix.getHeading(),
                (System.currentTimeMillis() - fix.getUtcMillis()) * 1E-3, fix.getUtcMillis(), Thread.currentThread().getName());
        long gapMillis = lastNanos == 0 ? 0 : (fix.getNanos() - lastNanos) / 1_000_000;
        lastNanos = fix.getNanos();
        Platform.runLater(() -> say(++count + " " + text + ", " + gapMillis + " ms after the one before"));
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();
    private int count;
    private long lastNanos;

}

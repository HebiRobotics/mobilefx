package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.incubator.notifications.MobileNotifications;
import us.hebi.mobile.incubator.notifications.LocalNotification;

import java.time.Instant;

/**
 * Shows the calls of {@code MobileNotifications}. It asks for the permission and schedules a notification in ten
 * seconds. The notification can be inexact, exact, or on a separate channel. It also lists and cancels the pending
 * notifications, and opens the settings page for exact alarms on Android.
 * <p>
 * A tap on a notification prints the payload, including the tap that started the app. The page shows all previous taps
 * when it opens.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class NotificationsPage extends VBox {

    NotificationsPage() {
        super(24);
        Button permission = new Button("Permission");
        permission.setOnAction(event -> MobileNotifications.requestPermission()
                .thenAccept(status -> Platform.runLater(() -> showResult("permission " + status + ", enabled " + MobileNotifications.isEnabled()))));
        Button later = new Button("In 10 s");
        later.setOnAction(event -> schedule(createBuilder("later").build()));
        Button exact = new Button("Exact in 10 s");
        exact.setOnAction(event -> schedule(createBuilder("exact").setExact(true).build()));
        Button alert = new Button("Alert in 10 s");
        alert.setOnAction(event -> {
            MobileNotifications.createChannel(ALERTS, "Alerts", MobileNotifications.Importance.HIGH);
            schedule(createBuilder("alert").setChannel(ALERTS).build());
        });
        Button pending = new Button("Pending");
        pending.setOnAction(event -> MobileNotifications.getPending().whenComplete((list, error) ->
                Platform.runLater(() -> showResult(error == null ? "pending " + list : "pending " + error.getMessage()))));
        Button cancel = new Button("Cancel all");
        cancel.setOnAction(event -> {
            MobileNotifications.cancelAll();
            showResult("canceled");
        });
        Button settings = new Button("Exact alarm settings");
        settings.setOnAction(event -> MobileNotifications.openExactAlarmSettings());

        said.setWrapText(true);
        said.setText("available " + MobileNotifications.isAvailable() + ", permission " + MobileNotifications.checkPermission()
                + ", exact " + MobileNotifications.canScheduleExact() + ", " + taps);
        getChildren().addAll(new FlowPane(12, 12, permission, later, exact, alert, pending, cancel, settings), said);
    }

    // gets the tap that started the app, and listens for all later taps
    static void addListeners() {
        taps = "launch tap " + MobileNotifications.getAndClearLaunchTap();
        System.out.println("services: " + taps);
        MobileNotifications.addTapListener((id, payload) -> {
            taps += ", tapped " + id + " " + payload;
            System.out.println("services: tapped " + id + " " + payload);
        }, Runnable::run);
    }

    private static LocalNotification.Builder createBuilder(String id) {
        return LocalNotification.builder().setId(id).setTitle("Services").setBody("The " + id + " notification")
                .setTime(Instant.now().plusSeconds(10)).setPayload(id + " payload");
    }

    private void schedule(LocalNotification notification) {
        MobileNotifications.schedule(notification).whenComplete((done, error) -> {
            String text = (error == null ? "scheduled " + notification.getId() : "schedule " + error.getMessage())
                    + ", thread " + Thread.currentThread().getName();
            Platform.runLater(() -> showResult(text));
        });
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static final String ALERTS = "alerts";
    private static volatile String taps = "";
    private final Label said = new Label();

}

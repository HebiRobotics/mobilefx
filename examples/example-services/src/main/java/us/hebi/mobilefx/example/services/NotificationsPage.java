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
 * MobileNotifications: asks for the permission and schedules a notification in ten seconds, inexact or exact and on a
 * channel of its own. It lists and cancels the pending ones, and opens Android's page for exact alarms. A tap on a
 * notification prints its payload, also the one that started the app, and the page shows them when it opens.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class NotificationsPage extends VBox {

    NotificationsPage() {
        super(24);
        Button permission = new Button("Permission");
        permission.setOnAction(event -> MobileNotifications.requestPermission()
                .thenAccept(status -> Platform.runLater(() -> say("permission " + status + ", enabled " + MobileNotifications.isEnabled()))));
        Button later = new Button("In 10 s");
        later.setOnAction(event -> schedule(builder("later").build()));
        Button exact = new Button("Exact in 10 s");
        exact.setOnAction(event -> schedule(builder("exact").exact(true).build()));
        Button alert = new Button("Alert in 10 s");
        alert.setOnAction(event -> {
            MobileNotifications.createChannel(ALERTS, "Alerts", MobileNotifications.Importance.HIGH);
            schedule(builder("alert").channel(ALERTS).build());
        });
        Button pending = new Button("Pending");
        pending.setOnAction(event -> MobileNotifications.getPending().whenComplete((list, error) ->
                Platform.runLater(() -> say(error == null ? "pending " + list : "pending " + error.getMessage()))));
        Button cancel = new Button("Cancel all");
        cancel.setOnAction(event -> {
            MobileNotifications.cancelAll();
            say("cancelled");
        });
        Button settings = new Button("Exact alarm settings");
        settings.setOnAction(event -> MobileNotifications.openExactAlarmSettings());

        said.setWrapText(true);
        said.setText("available " + MobileNotifications.isAvailable() + ", permission " + MobileNotifications.checkPermission()
                + ", exact " + MobileNotifications.canScheduleExact() + ", " + taps);
        getChildren().addAll(new FlowPane(12, 12, permission, later, exact, alert, pending, cancel, settings), said);
    }

    // The tap that started the app, then each tap
    static void listen() {
        taps = "launch tap " + MobileNotifications.getLaunchTap();
        System.out.println("services: " + taps);
        MobileNotifications.addTapListener((id, payload) -> {
            taps += ", tapped " + id + " " + payload;
            System.out.println("services: tapped " + id + " " + payload);
        }, Runnable::run);
    }

    private static LocalNotification.Builder builder(String id) {
        return LocalNotification.builder().id(id).title("Services").body("The " + id + " notification")
                .time(Instant.now().plusSeconds(10)).payload(id + " payload");
    }

    private void schedule(LocalNotification notification) {
        MobileNotifications.schedule(notification).whenComplete((done, error) -> {
            String text = (error == null ? "scheduled " + notification.getId() : "schedule " + error.getMessage())
                    + ", thread " + Thread.currentThread().getName();
            Platform.runLater(() -> say(text));
        });
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static final String ALERTS = "alerts";
    private static volatile String taps = "";
    private final Label said = new Label();

}

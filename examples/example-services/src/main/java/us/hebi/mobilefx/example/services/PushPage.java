package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.incubator.notifications.MobileNotifications;
import us.hebi.mobile.incubator.notifications.MobilePush;
import us.hebi.mobile.incubator.notifications.PushMessage;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the calls of {@code MobilePush}. It registers for push messages and shows the token, or unregisters again. It
 * also lists the messages that the app has received, including the one whose notification started the app. The
 * permission is the same as for {@code NotificationsPage}.
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
class PushPage extends VBox {

    PushPage() {
        super(24);
        Button permission = new Button("Permission");
        permission.setOnAction(event -> MobileNotifications.requestPermission()
                .thenAccept(status -> Platform.runLater(() -> showResult("permission " + status))));
        Button register = new Button("Register");
        register.setOnAction(event -> MobilePush.register().whenComplete((token, error) -> {
            if (error == null) {
                System.out.println("services: push token " + token.getProvider() + " " + token.getToken());
            }
            Platform.runLater(() -> showResult(error == null ? token.getProvider() + " " + token.getToken() : "register " + error.getMessage()));
        }));
        Button unregister = new Button("Unregister");
        unregister.setOnAction(event -> {
            MobilePush.unregister();
            showResult("unregistered");
        });

        said.setWrapText(true);
        said.setText("available " + MobilePush.isAvailable() + ", permission " + MobileNotifications.checkPermission());
        messages.setEditable(false);
        messages.setWrapText(true);
        messages.setPrefRowCount(12);
        messages.setText(String.join("\n", log));
        getChildren().addAll(new FlowPane(12, 12, permission, register, unregister), said, messages);
        shown = this;
    }

    // Gets the message whose notification started the app, and listens for all later messages and tokens. They are
    // stored until the page opens.
    static void addListeners() {
        PushMessage launch = MobilePush.getAndClearLaunchMessage();
        if (launch != null) {
            appendLog("launch " + launch);
        }
        MobilePush.addMessageListener(message -> appendLog("message " + message), Platform::runLater);
        MobilePush.addTokenListener(token -> appendLog("new token " + token.getProvider() + " " + token.getToken()), Platform::runLater);
    }

    // runs on the FX thread
    private static void appendLog(String text) {
        System.out.println("services: push " + text);
        log.add(text);
        if (shown != null) {
            shown.messages.appendText((shown.messages.getText().isEmpty() ? "" : "\n") + text);
        }
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private static final List<String> log = new ArrayList<>(); // FX thread
    private static PushPage shown; // the latest page, FX thread
    private final Label said = new Label();
    private final TextArea messages = new TextArea();

}

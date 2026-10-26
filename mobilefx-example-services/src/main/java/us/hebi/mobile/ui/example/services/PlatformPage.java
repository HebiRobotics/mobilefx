package us.hebi.mobile.ui.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.platform.MobilePlatform;

/**
 * mobile-platform: opens a web page in the system's browser, tells and asks for the permissions
 * of the camera and the location, and opens the app's settings.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
class PlatformPage extends VBox {

    PlatformPage() {
        super(24);
        Button open = new Button("Open URL");
        open.setOnAction(event -> {
            say((MobilePlatform.openUrl(URL) ? "opened " : "could not open ") + URL);
        });

        Button camera = new Button("Check camera");
        camera.setOnAction(event -> say("camera " + MobileCamera.checkPermission()));
        Button location = new Button("Check location");
        location.setOnAction(event -> say("location " + MobileLocation.checkPermission()));
        Button ask = new Button("Ask camera");
        ask.setOnAction(event -> MobileCamera.requestPermission().thenAcceptAsync(
                status -> say("asked camera, " + status), Platform::runLater));
        Button settings = new Button("Settings");
        settings.setOnAction(event -> {
            MobilePlatform.openAppSettings();
            say("opened the settings");
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, open, camera, location, ask, settings), said);
    }

    private void say(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

    private static final String URL = "https://www.hebirobotics.com";

}

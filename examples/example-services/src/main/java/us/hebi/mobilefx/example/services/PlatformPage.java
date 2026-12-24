package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import us.hebi.mobile.camera.MobileCamera;
import us.hebi.mobile.location.MobileLocation;
import us.hebi.mobile.platform.MobilePlatform;

/**
 * Shows some calls of {@code MobilePlatform}. It opens a web page in the browser of the system, checks the permissions
 * for the camera and the location, asks for the camera, and opens the settings of the app.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
class PlatformPage extends VBox {

    PlatformPage() {
        super(24);
        Button open = new Button("Open URL");
        open.setOnAction(event -> {
            showResult((MobilePlatform.openUrl(URL) ? "opened " : "could not open ") + URL);
        });

        Button camera = new Button("Check camera");
        camera.setOnAction(event -> showResult("camera " + MobileCamera.checkPermission()));
        Button location = new Button("Check location");
        location.setOnAction(event -> showResult("location " + MobileLocation.checkPermission()));
        Button ask = new Button("Ask camera");
        ask.setOnAction(event -> MobileCamera.requestPermission().thenAcceptAsync(
                status -> showResult("asked camera, " + status), Platform::runLater));
        Button settings = new Button("Settings");
        settings.setOnAction(event -> {
            MobilePlatform.openAppSettings();
            showResult("opened the settings");
        });

        said.setWrapText(true);
        getChildren().addAll(new FlowPane(12, 12, open, camera, location, ask, settings), said);
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private final Label said = new Label();

    private static final String URL = "https://www.hebirobotics.com";

}

package us.hebi.mobile.ui.example.hello;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * The smallest MobileFX app: a label and a button that counts its taps. It stays a plain {@link Application} on purpose,
 * the path without {@link us.hebi.mobile.ui.host.MobileApplication} and its theme.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class HelloFx extends Application {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Label label = new Label("Hello from JavaFX on " + System.getProperty("os.name"));
        Button button = new Button("Taps: 0");
        button.setOnAction(event -> button.setText("Taps: " + ++taps));
        VBox root = new VBox(24, label, button);
        root.setAlignment(Pos.CENTER);
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(root, bounds.getWidth(), bounds.getHeight()));
        stage.show();
    }

    private int taps;

}

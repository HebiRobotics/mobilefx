package us.hebi.graalvm.mobile.example.jfx;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import us.hebi.graalvm.mobile.platform.MobilePlatform;
import us.hebi.graalvm.mobile.stub.inimage.InImageStub;

/**
 * A JavaFX scene in a library the host app loads: what the runtime says about itself, a value
 * that comes from the OS through a module, a button that proves touches arrive, and one that asks
 * for a permission when it is pressed.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class HelloFx extends Application {

    @Override
    public void start(Stage stage) {
        Label label = new Label("Hello from JavaFX " + System.getProperty("javafx.runtime.version")
                + "\nos " + System.getProperty("os.name") + ' ' + System.getProperty("os.arch")
                + "\nruntime " + Runtime.version()
                + "\ninimage battery " + battery());
        label.setWrapText(true);
        System.out.println(label.getText()); // what devicectl --console shows of a phone

        Button button = new Button("Taps: 0");
        button.setOnAction(event -> {
            button.setText("Taps: " + ++taps);
            System.out.println("hellofx: taps " + taps);
        });

        Button location = new Button("Ask for the location");
        location.setOnAction(event -> MobilePlatform.requestPermissions(LOCATION).thenAcceptAsync(granted -> {
            location.setText("Location: " + (granted ? "granted" : "denied"));
            System.out.println("hellofx: location " + granted);
        }, Platform::runLater));

        VBox root = new VBox(24, label, button, location);
        root.setPadding(new Insets(72, 24, 24, 24));
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(root, bounds.getWidth(), bounds.getHeight()));
        stage.show();
        MobilePlatform.addAppStateListener(state -> System.out.println("hellofx: app state " + state));
    }

    private static String battery() {
        try {
            return String.valueOf(InImageStub.batteryLevel());
        } catch (Throwable t) {
            return "failed: " + t;
        }
    }

    private int taps;

    private static final String LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

}

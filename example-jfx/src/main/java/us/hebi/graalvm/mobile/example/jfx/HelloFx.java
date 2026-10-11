package us.hebi.graalvm.mobile.example.jfx;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import us.hebi.graalvm.mobile.platform.MobilePlatform;
import us.hebi.graalvm.mobile.platform.jfx.KeyboardType;
import us.hebi.graalvm.mobile.platform.jfx.MobileFxPlatform;
import us.hebi.graalvm.mobile.stub.inimage.InImageStub;

/**
 * A JavaFX scene in a library the host app loads: what the runtime says about itself, a value
 * that comes from the OS through a module, a button that proves touches arrive, one that asks
 * for a permission when it is pressed, a text field for the keyboard and a spinner for its
 * digits, and what MobileFxPlatform says about the window. Android's back clears the tap count first and leaves the app once it is
 * zero.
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

        MobileFxPlatform.setBackHandler(() -> {
            System.out.println("hellofx: back with taps " + taps);
            if (taps == 0) {
                return false;
            }
            taps = 0;
            button.setText("Taps: 0");
            return true;
        });

        Button location = new Button("Ask for the location");
        location.setOnAction(event -> MobilePlatform.requestPermissions(LOCATION).thenAcceptAsync(granted -> {
            location.setText("Location: " + (granted ? "granted" : "denied"));
            System.out.println("hellofx: location " + granted);
        }, Platform::runLater));

        Label window = new Label();
        window.textProperty().bind(Bindings.createStringBinding(HelloFx::window, MobileFxPlatform.safeAreaProperty(),
                MobileFxPlatform.keyboardProperty(), MobileFxPlatform.darkProperty(), MobileFxPlatform.landscapeProperty(),
                MobileFxPlatform.appStateProperty()));
        window.textProperty().addListener((property, old, text) -> System.out.println("hellofx: " + text.replace('\n', ',')));
        System.out.println("hellofx: " + window.getText().replace('\n', ','));

        CheckBox landscape = new CheckBox("Landscape only");
        landscape.setOnAction(event -> MobileFxPlatform.setLandscapeLocked(landscape.isSelected()));
        CheckBox screenOn = new CheckBox("Keep the screen on");
        screenOn.setOnAction(event -> MobileFxPlatform.setKeepScreenOn(screenOn.isSelected()));

        TextField field = new TextField();
        field.setPromptText("Brings up the keyboard");
        field.textProperty().addListener((property, old, text) -> System.out.println("hellofx: text " + text));
        field.setOnAction(event -> System.out.println("hellofx: entered " + field.getText()));

        Spinner<Integer> count = new Spinner<>(0, 100, 5);
        count.setEditable(true);
        MobileFxPlatform.setKeyboardType(count, KeyboardType.NUMBER);
        count.valueProperty().addListener((property, old, value) -> System.out.println("hellofx: count " + value));

        VBox root = new VBox(24, label, button, location, field, count, window, landscape, screenOn);
        root.paddingProperty().bind(Bindings.createObjectBinding(() -> {
            Insets safeArea = MobileFxPlatform.safeAreaProperty().get();
            return new Insets(safeArea.getTop() + 24, safeArea.getRight() + 24, safeArea.getBottom() + 24, safeArea.getLeft() + 24);
        }, MobileFxPlatform.safeAreaProperty()));
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(root, bounds.getWidth(), bounds.getHeight()));
        stage.show();
        MobilePlatform.addAppStateListener(state -> System.out.println("hellofx: app state " + state));
    }

    private static String window() {
        Insets safeArea = MobileFxPlatform.safeAreaProperty().get();
        return "safe area " + safeArea.getTop() + ' ' + safeArea.getRight() + ' ' + safeArea.getBottom() + ' ' + safeArea.getLeft()
                + "\nkeyboard " + MobileFxPlatform.keyboardProperty().get().height()
                + (MobileFxPlatform.darkProperty().get() ? "\ndark" : "\nlight")
                + (MobileFxPlatform.landscapeProperty().get() ? ", landscape" : ", portrait")
                + ", app state " + MobileFxPlatform.appStateProperty().get();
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

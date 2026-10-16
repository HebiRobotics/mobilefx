package us.hebi.mobile.ui.example.hello;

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
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import us.hebi.mobile.example.natives.inimage.InImageStub;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.ui.host.KeyboardType;
import us.hebi.mobile.ui.host.MobileFxPlatform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * A JavaFX scene in a library the host app loads: what the runtime says about itself, a value
 * that comes from the OS through a module, a button that proves touches arrive, one that asks
 * for a permission when it is pressed, a text field for the keyboard and a spinner for its
 * digits, what MobileFxPlatform says about the window, a button for each further call of
 * the base, and the text files other apps open with it. Android's back clears the tap count
 * first and leaves the app once it is zero.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class HelloFx extends Application {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        launch(args);
    }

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

        Button documents = new Button("Documents");
        documents.setOnAction(event -> {
            Path file = MobilePlatform.getDocumentsDirectory().resolve("hellofx.txt");
            try {
                Files.writeString(file, "Written by HelloFx at " + Instant.now() + '\n');
                say("documents wrote " + file + ", " + Files.size(file) + " bytes");
            } catch (IOException e) {
                say("documents failed " + e);
            }
        });
        Button power = new Button("Power");
        power.setOnAction(event -> say(power()));
        MobilePlatform.addPowerListener(() -> say("changed " + power()));

        Button tap = new Button("Tap haptic");
        tap.setOnAction(event -> {
            MobilePlatform.tapHaptic();
            say("tap haptic");
        });
        Button vibrate = new Button("Vibrate");
        vibrate.setOnAction(event -> {
            MobilePlatform.vibrate();
            say("vibrate");
        });

        Button settings = new Button("App settings");
        settings.setOnAction(event -> {
            MobilePlatform.openAppSettings();
            say("app settings");
        });

        Button bars = new Button("Dark bars");
        bars.setOnAction(event -> {
            appDark = appDark == null ? Boolean.TRUE : appDark ? Boolean.FALSE : null;
            MobileFxPlatform.setAppDark(appDark);
            bars.getScene().getRoot().setStyle(appDark == null ? null : appDark ? "-fx-base: #303030; -fx-background: #202020" : "-fx-background: white");
            say("app dark " + appDark);
        });

        // No button: another app opens or shares a text file with this one
        MobilePlatform.addOpenListener(file -> Platform.runLater(() -> {
            try {
                say("opened " + file + ", " + Files.size(file) + " bytes");
            } catch (IOException e) {
                say("opened " + file + " failed " + e);
            }
        }));

        FlowPane additions = new FlowPane(12, 12, documents, power, tap, vibrate, settings, bars);
        said.setWrapText(true);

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

        VBox root = new VBox(24, label, button, location, field, count, window, landscape, screenOn, additions, said);
        root.paddingProperty().bind(Bindings.createObjectBinding(() -> {
            Insets safeArea = MobileFxPlatform.safeAreaProperty().get();
            return new Insets(safeArea.getTop() + 24, safeArea.getRight() + 24, safeArea.getBottom() + 24, safeArea.getLeft() + 24);
        }, MobileFxPlatform.safeAreaProperty()));
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(root, bounds.getWidth(), bounds.getHeight()));
        stage.show();

        // Where a test cannot tap: HELLOFX_PRESS=Power,Vibrate in the environment presses those additions once
        String press = System.getenv("HELLOFX_PRESS");
        if (press != null) {
            List<String> names = List.of(press.split(","));
            Platform.runLater(() -> additions.getChildren().stream()
                    .map(Button.class::cast)
                    .filter(pressed -> names.contains(pressed.getText()))
                    .forEach(Button::fire));
        }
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

    // What a button of the additions did, for the console and for a screenshot
    private void say(String text) {
        System.out.println("hellofx: " + text);
        said.setText(text);
    }

    private static String power() {
        return "battery " + MobilePlatform.getBatteryLevel() + " %, " + MobilePlatform.getBatteryTemperature() + " C, thermal state "
                + MobilePlatform.getThermalState();
    }

    private static String battery() {
        try {
            return String.valueOf(InImageStub.batteryLevel());
        } catch (Throwable t) {
            return "failed: " + t;
        }
    }

    private int taps;
    private Boolean appDark; // null as the system
    private final Label said = new Label();

    private static final String LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

}

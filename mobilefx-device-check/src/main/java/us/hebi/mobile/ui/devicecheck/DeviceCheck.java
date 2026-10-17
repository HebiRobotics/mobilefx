package us.hebi.mobile.ui.devicecheck;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.Appearance;
import us.hebi.mobile.platform.MobilePlatform.OrientationLock;
import us.hebi.mobile.ui.controls.MobileTheme.Keys;
import us.hebi.mobile.ui.host.MobileFxPlatform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Checks of mobilefx-host and the base on a phone: what the runtime says about itself, a button
 * that proves touches arrive, one that asks for a permission when it is pressed, a text field for
 * the keyboard and a spinner for its digits, what MobileFxPlatform says about the window, a
 * button for each further call of the base, and the text files other apps open with it. Android's
 * back clears the tap count first and leaves the app once it is zero.
 *
 * @author Florian Enner
 * @since 10 Oct 2026
 */
public class DeviceCheck extends Application {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Label label = new Label("Hello from JavaFX " + System.getProperty("javafx.runtime.version")
                + "\nos " + System.getProperty("os.name") + ' ' + System.getProperty("os.arch")
                + "\nruntime " + Runtime.version());
        label.setWrapText(true);
        System.out.println(label.getText()); // what devicectl --console shows of a phone

        Button button = new Button("Taps: 0");
        button.setOnAction(event -> {
            button.setText("Taps: " + ++taps);
            System.out.println("devicecheck: taps " + taps);
        });

        MobileFxPlatform.setBackHandler(() -> {
            System.out.println("devicecheck: back with taps " + taps);
            if (taps == 0) {
                return false;
            }
            taps = 0;
            button.setText("Taps: 0");
            return true;
        });

        // iOS asks when the location is first used
        Button location = new Button("Ask for the location");
        location.setOnAction(event -> MobilePermission.android(LOCATION).request().thenAcceptAsync(status -> {
            location.setText("Location: " + status);
            System.out.println("devicecheck: location " + status);
        }, Platform::runLater));

        Button documents = new Button("Documents");
        documents.setOnAction(event -> {
            Path file = MobilePlatform.getDocumentsDirectory().resolve("devicecheck.txt");
            try {
                Files.writeString(file, "Written by DeviceCheck at " + Instant.now() + '\n');
                say("documents wrote " + file + ", " + Files.size(file) + " bytes");
            } catch (IOException e) {
                say("documents failed " + e);
            }
        });
        Button power = new Button("Power");
        power.setOnAction(event -> say(power()));
        MobilePlatform.addPowerListener(() -> say("changed " + power()), Platform::runLater);

        Button tap = new Button("Tap haptic");
        tap.setOnAction(event -> {
            MobilePlatform.haptic(MobilePlatform.Haptic.TAP);
            say("tap haptic");
        });
        Button vibrate = new Button("Vibrate");
        vibrate.setOnAction(event -> {
            MobilePlatform.haptic(MobilePlatform.Haptic.VIBRATE);
            say("vibrate");
        });

        Button settings = new Button("App settings");
        settings.setOnAction(event -> {
            MobilePlatform.openAppSettings();
            say("app settings");
        });

        Button bars = new Button("Dark bars");
        bars.setOnAction(event -> {
            appearance = switch (appearance) {
                case SYSTEM -> Appearance.DARK;
                case DARK -> Appearance.LIGHT;
                case LIGHT -> Appearance.SYSTEM;
            };
            MobilePlatform.setAppearance(appearance);
            bars.getScene().getRoot().setStyle(switch (appearance) {
                case SYSTEM -> null;
                case DARK -> "-fx-base: #303030; -fx-background: #202020";
                case LIGHT -> "-fx-background: white";
            });
            say("appearance " + appearance);
        });

        // No button: another app opens or shares a text file with this one
        MobilePlatform.addFileOpenListener(file -> {
            try {
                say("opened " + file + ", " + Files.size(file) + " bytes");
            } catch (IOException e) {
                say("opened " + file + " failed " + e);
            }
        }, Platform::runLater);

        FlowPane additions = new FlowPane(12, 12, documents, power, tap, vibrate, settings, bars);
        said.setWrapText(true);

        Label window = new Label();
        window.textProperty().bind(Bindings.createStringBinding(DeviceCheck::window, MobileFxPlatform.safeAreaProperty(),
                MobileFxPlatform.keyboardProperty(), MobileFxPlatform.darkProperty(), MobileFxPlatform.landscapeProperty(),
                MobileFxPlatform.appStateProperty()));
        window.textProperty().addListener((property, old, text) -> System.out.println("devicecheck: " + text.replace('\n', ',')));
        System.out.println("devicecheck: " + window.getText().replace('\n', ','));

        CheckBox landscape = new CheckBox("Landscape only");
        landscape.setOnAction(event -> MobilePlatform.setOrientationLock(
                landscape.isSelected() ? OrientationLock.LANDSCAPE : OrientationLock.NONE));
        CheckBox screenOn = new CheckBox("Keep the screen on");
        screenOn.setOnAction(event -> MobilePlatform.setKeepScreenOn(screenOn.isSelected()));

        TextField field = new TextField();
        field.setPromptText("Brings up the keyboard");
        field.textProperty().addListener((property, old, text) -> System.out.println("devicecheck: text " + text));
        field.setOnAction(event -> System.out.println("devicecheck: entered " + field.getText()));

        Spinner<Integer> count = new Spinner<>(0, 100, 5);
        count.setEditable(true);
        MobileFxPlatform.setKeyboardType(count, Keys.NUMBER);
        count.valueProperty().addListener((property, old, value) -> System.out.println("devicecheck: count " + value));

        VBox root = new VBox(24, label, button, location, field, count, window, landscape, screenOn, additions, said);
        root.paddingProperty().bind(Bindings.createObjectBinding(() -> {
            Insets safeArea = MobileFxPlatform.safeAreaProperty().get();
            return new Insets(safeArea.getTop() + 24, safeArea.getRight() + 24, safeArea.getBottom() + 24, safeArea.getLeft() + 24);
        }, MobileFxPlatform.safeAreaProperty()));
        ScrollPane scroll = new ScrollPane(root); // a phone in landscape is shorter than the checks
        scroll.setFitToWidth(true);
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(scroll, bounds.getWidth(), bounds.getHeight()));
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
        MobilePlatform.addAppStateListener(state -> System.out.println("devicecheck: app state " + state));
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
        System.out.println("devicecheck: " + text);
        said.setText(text);
    }

    private static String power() {
        return "battery " + MobilePlatform.getBatteryLevel() + " %, thermal state " + MobilePlatform.getThermalState();
    }

    private int taps;
    private Appearance appearance = Appearance.SYSTEM;
    private final Label said = new Label();

    private static final String LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

}

package us.hebi.mobilefx.example.services;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import us.hebi.mobile.platform.MobilePermission;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.Appearance;
import us.hebi.mobile.platform.MobilePlatform.OrientationLock;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.host.MobileFx;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Shows what mobilefx-host and {@code MobilePlatform} provide:
 * <ul>
 * <li>the version of JavaFX, the name and architecture of the OS, and the version of Java
 * <li>a button that counts taps, and one that asks for a permission
 * <li>a text field that opens the keyboard, and a spinner that opens the keyboard for digits
 * <li>the state of the window from {@code MobileFx}
 * <li>checkboxes and buttons for other calls of {@code MobilePlatform}
 * </ul>
 * If another app opens text files with this app, the files are only printed on the console.
 *
 * @author Florian Enner
 * @since 12 Nov 2026
 */
class HostPage extends VBox {

    HostPage() {
        Label runtime = new Label(describeRuntime());
        runtime.setWrapText(true);

        Button button = new Button("Taps: 0");
        button.setOnAction(event -> {
            button.setText("Taps: " + ++taps);
            System.out.println("services: taps " + taps);
        });

        // iOS asks when the location is used for the first time
        Button location = new Button("Ask for the location");
        location.setOnAction(event -> MobilePermission.ofAndroid(LOCATION).request().thenAcceptAsync(status -> {
            location.setText("Location: " + status);
            System.out.println("services: location " + status);
        }, Platform::runLater));

        TextField field = new TextField();
        field.setPromptText("Brings up the keyboard");
        field.textProperty().addListener((property, old, text) -> System.out.println("services: text " + text));
        field.setOnAction(event -> System.out.println("services: entered " + field.getText()));

        Spinner<Integer> count = new Spinner<>(0, 100, 5);
        count.setEditable(true);
        InputTraits.setKeyboardType(count, KeyboardType.NUMBER);
        count.valueProperty().addListener((property, old, value) -> System.out.println("services: count " + value));

        Label window = new Label();
        window.textProperty().bind(WINDOW);

        CheckBox landscape = new CheckBox("Landscape only");
        landscape.setOnAction(event -> MobilePlatform.setOrientationLock(
                landscape.isSelected() ? OrientationLock.LANDSCAPE : OrientationLock.ANY));
        CheckBox screenOn = new CheckBox("Keep the screen on");
        screenOn.setOnAction(event -> MobilePlatform.setKeepScreenOn(screenOn.isSelected()));

        Button documents = new Button("Documents");
        documents.setOnAction(event -> {
            Path file = MobilePlatform.getDocumentsDirectory().resolve("host.txt");
            try {
                Files.writeString(file, "Written by the services example at " + Instant.now() + '\n');
                showResult("documents wrote " + file + ", " + Files.size(file) + " bytes");
            } catch (IOException e) {
                showResult("documents failed " + e);
            }
        });
        Button power = new Button("Power");
        power.setOnAction(event -> showResult(describePower()));

        Button tap = new Button("Tap haptic");
        tap.setOnAction(event -> {
            MobilePlatform.playHaptic(MobilePlatform.Haptic.TAP);
            showResult("tap haptic");
        });
        Button vibrate = new Button("Vibrate");
        vibrate.setOnAction(event -> {
            MobilePlatform.playHaptic(MobilePlatform.Haptic.VIBRATE);
            showResult("vibrate");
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
            showResult("appearance " + appearance);
        });

        additions = new FlowPane(12, 12, documents, power, tap, vibrate, bars);
        said.setWrapText(true);
        ScrollPane scroll = new ScrollPane(new VBox(24, runtime, button, location, field, count, window, landscape, screenOn, additions, said));
        scroll.setFitToWidth(true); // the page is taller than a phone in landscape
        setVgrow(scroll, Priority.ALWAYS);
        getChildren().add(scroll);
    }

    // Prints the runtime and the window at the start of the app. After that, it prints every change of the window, the
    // power, and the app state, and the files that other apps open.
    static void addListeners() {
        System.out.println(describeRuntime()); // also visible with devicectl --console for a phone
        System.out.println("services: " + WINDOW.get().replace('\n', ','));
        WINDOW.addListener((binding, old, text) -> System.out.println("services: " + text.replace('\n', ',')));
        MobilePlatform.addPowerListener(() -> System.out.println("services: changed " + describePower()), Platform::runLater);
        // There is no button for this. Another app has to open or share text files with this app.
        MobilePlatform.addFileOpenListener(files -> {
            System.out.println("services: opened together " + files.size());
            for (Path file : files) {
                try {
                    System.out.println("services: opened " + file + ", " + Files.size(file) + " bytes");
                } catch (IOException e) {
                    System.out.println("services: opened " + file + " failed " + e);
                }
            }
        }, Platform::runLater);
        MobilePlatform.addAppStateListener(state -> System.out.println("services: app state " + state), Runnable::run);
    }

    // presses the buttons with these names once, for tests that can't tap
    void press(List<String> names) {
        additions.getChildren().stream()
                .map(Button.class::cast)
                .filter(pressed -> names.contains(pressed.getText()))
                .forEach(Button::fire);
    }

    private static String describeRuntime() {
        return "Hello from JavaFX " + System.getProperty("javafx.runtime.version")
                + "\nos " + System.getProperty("os.name") + ' ' + System.getProperty("os.arch")
                + "\nruntime " + Runtime.version();
    }

    private static String describeWindow() {
        Insets safeArea = MobileFx.safeAreaProperty().get();
        return "safe area " + safeArea.getTop() + ' ' + safeArea.getRight() + ' ' + safeArea.getBottom() + ' ' + safeArea.getLeft()
                + "\nkeyboard " + MobileFx.keyboardOverlapProperty().get().overlap()
                + (MobileFx.systemDarkProperty().get() ? "\ndark" : "\nlight")
                + (MobileFx.landscapeProperty().get() ? ", landscape" : ", portrait")
                + ", app state " + MobileFx.appStateProperty().get();
    }

    private static String describePower() {
        return "battery " + MobilePlatform.getBatteryLevel() + " % " + MobilePlatform.getBatteryState() + ", thermal state "
                + MobilePlatform.getThermalState();
    }

    private void showResult(String text) {
        System.out.println("services: " + text);
        said.setText(text);
    }

    private int taps;
    private Appearance appearance = Appearance.SYSTEM;
    private final FlowPane additions;
    private final Label said = new Label();

    private static final StringBinding WINDOW = Bindings.createStringBinding(HostPage::describeWindow, MobileFx.safeAreaProperty(),
            MobileFx.keyboardOverlapProperty(), MobileFx.systemDarkProperty(), MobileFx.landscapeProperty(), MobileFx.appStateProperty());
    private static final String LOCATION = "android.permission.ACCESS_COARSE_LOCATION";

}

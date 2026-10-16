package us.hebi.mobile.ui.example.services;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.ui.host.MobileFxPlatform;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.function.Supplier;

/**
 * A list of pages, one per OS service module, each with a button per call of the module and a
 * label for what the call did. Android's back and the page's own button return to the list.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class ServicesApp extends Application {

    // the native image's main class, the host launches it by name
    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        pages.put("Platform", PlatformPage::new);
        pages.put("Network", NetworkPage::new);
        pages.put("Sensors", SensorsPage::new);
        pages.put("Location", LocationPage::new);
        pages.put("Files", FilesPage::new);
        pages.put("Camera", CameraPage::new);
        pages.put("Pictures", PicturesPage::new);

        VBox list = new VBox(12, new Label("Services"));
        pages.forEach((name, page) -> {
            Button open = new Button(name);
            open.setOnAction(event -> show(new VBox(24, new Label(name), page.get(), back)));
            list.getChildren().add(open);
        });
        back.setOnAction(event -> show(list));
        // hebiservices: URLs, the scheme of the Android manifest and the Partial-Info.plist, also the one of a start
        MobilePlatform.addUrlListener(url -> System.out.println("services: url " + url));
        MobileFxPlatform.setBackHandler(() -> {
            if (root.getChildren().contains(list)) {
                return false;
            }
            show(list);
            return true;
        });
        show(list);

        root.paddingProperty().bind(Bindings.createObjectBinding(() -> {
            Insets safeArea = MobileFxPlatform.safeAreaProperty().get();
            return new Insets(safeArea.getTop() + 24, safeArea.getRight() + 24, safeArea.getBottom() + 24, safeArea.getLeft() + 24);
        }, MobileFxPlatform.safeAreaProperty()));
        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        stage.setScene(new Scene(root, bounds.getWidth(), bounds.getHeight()));
        stage.show();

        // Where a test cannot tap: SERVICES_PRESS=Sensors,Start 50 Hz,3,Stop in the environment presses those buttons
        // in turn, a number waits that many seconds
        String press = System.getenv("SERVICES_PRESS");
        if (press != null) {
            Platform.runLater(() -> press(new ArrayDeque<>(List.of(press.split(",")))));
        }
    }

    private void show(Node content) {
        root.getChildren().setAll(content);
    }

    // One per pulse, a page's buttons exist once the press before opened it
    private void press(Queue<String> names) {
        String name = names.poll();
        if (name == null) {
            return;
        }
        if (name.matches("[0-9]+")) {
            PauseTransition pause = new PauseTransition(Duration.seconds(Integer.parseInt(name)));
            pause.setOnFinished(event -> press(names));
            pause.play();
            return;
        }
        root.lookupAll(".button").stream()
                .map(Button.class::cast)
                .filter(button -> name.equals(button.getText()))
                .findFirst()
                .ifPresent(Button::fire);
        Platform.runLater(() -> press(names));
    }

    private final Map<String, Supplier<Node>> pages = new LinkedHashMap<>();
    private final VBox root = new VBox();
    private final Button back = new Button("Back");

}

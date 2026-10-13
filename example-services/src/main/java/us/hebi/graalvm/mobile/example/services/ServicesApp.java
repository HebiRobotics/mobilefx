package us.hebi.graalvm.mobile.example.services;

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
import us.hebi.graalvm.mobile.platform.jfx.MobileFxPlatform;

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

    @Override
    public void start(Stage stage) {
        pages.put("Network", NetworkPage::new);

        VBox list = new VBox(12, new Label("Services"));
        pages.forEach((name, page) -> {
            Button open = new Button(name);
            open.setOnAction(event -> show(new VBox(24, new Label(name), page.get(), back)));
            list.getChildren().add(open);
        });
        back.setOnAction(event -> show(list));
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

        // Where a test cannot tap: SERVICES_PRESS=Network,Socket buffer in the environment presses those buttons in turn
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

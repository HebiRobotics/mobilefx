package us.hebi.graalvm.mobile.controls.sampler;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Opens popup windows without a touch, from the environment variable SAMPLER_POPUP or once from a file
 * "popup" in the app's files, a comma separated list of choice, combo, menu, date, context, popup and
 * tooltip. The file is for Android, which starts an app without adb's environment. Each one shows for four
 * seconds and logs every second with the popup windows' bounds, so the device log tells a hanging
 * FX thread from a window that swallows the touches or sits in the wrong place. Combo, menu and
 * date are added to the host for their turn.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class PopupProbe {

    /**
     * @return what SAMPLER_POPUP or else that file asks for, null for neither. The file goes once read
     */
    static String kinds(Path file) {
        var kinds = System.getenv("SAMPLER_POPUP");
        if (kinds != null || !Files.exists(file)) {
            return kinds;
        }
        try {
            kinds = Files.readString(file);
            Files.delete(file);
        } catch (IOException e) {
            System.out.println("probe: cannot read " + file + ": " + e);
        }
        return kinds;
    }

    static void start(String kinds, ChoiceBox<?> choice, Pane host, Region root) {
        var queue = new ArrayDeque<>(Arrays.asList(kinds.split(",")));
        System.out.println("probe: screen " + Screen.getPrimary().getBounds() + ", visual " + Screen.getPrimary().getVisualBounds());
        after(3, () -> next(queue, choice, host, root));
    }

    private static void next(Deque<String> queue, ChoiceBox<?> choice, Pane host, Region root) {
        if (queue.isEmpty()) {
            System.out.println("probe: done");
            return;
        }
        var kind = queue.poll().trim();
        var bounds = root.localToScreen(root.getBoundsInLocal());
        double x = bounds.getMinX() + 40;
        double y = bounds.getMinY() + 200;
        System.out.println("probe: showing " + kind + ", visual " + Screen.getPrimary().getVisualBounds());
        Runnable hide;
        BooleanSupplier showing;
        switch (kind) {
            case "choice" -> {
                choice.show();
                hide = choice::hide;
                showing = choice::isShowing;
            }
            case "combo" -> {
                var combo = add(host, new ComboBox<>(FXCollections.observableArrayList("Apple", "Banana", "Cherry")));
                combo.show();
                hide = () -> remove(host, combo, combo::hide);
                showing = combo::isShowing;
            }
            case "menu" -> {
                var menu = add(host, new MenuButton("Menu", null, new MenuItem("One"), new MenuItem("Two")));
                menu.show();
                hide = () -> remove(host, menu, menu::hide);
                showing = menu::isShowing;
            }
            case "date" -> {
                var date = add(host, new DatePicker(LocalDate.of(2026, 10, 12)));
                date.show();
                hide = () -> remove(host, date, date::hide);
                showing = date::isShowing;
            }
            case "context" -> {
                var menu = new ContextMenu(new MenuItem("One"), new MenuItem("Two"));
                menu.show(root, x, y);
                hide = menu::hide;
                showing = menu::isShowing;
            }
            case "popup" -> {
                var popup = new Popup();
                var label = new Label("A popup");
                label.setStyle("-fx-background-color: orange; -fx-padding: 20");
                popup.getContent().add(label);
                popup.show(root, x, y);
                hide = popup::hide;
                showing = popup::isShowing;
            }
            case "tooltip" -> {
                var tooltip = new Tooltip("A tooltip");
                tooltip.show(root, x, y);
                hide = tooltip::hide;
                showing = tooltip::isShowing;
            }
            default -> {
                System.out.println("probe: unknown " + kind);
                next(queue, choice, host, root);
                return;
            }
        }
        System.out.println("probe: show returned, " + describe(showing));
        for (int second = 1; second <= 4; second++) {
            int tick = second;
            after(second, () -> System.out.println("probe: " + kind + " tick " + tick + ", " + describe(showing)));
        }
        after(4.5, () -> {
            hide.run();
            System.out.println("probe: hid " + kind + ", " + describe(showing));
            after(2, () -> next(queue, choice, host, root));
        });
    }

    private static <T extends Region> T add(Pane host, T control) {
        host.getChildren().add(control);
        host.applyCss();
        host.layout();
        return control;
    }

    private static void remove(Pane host, Region control, Runnable hide) {
        hide.run();
        host.getChildren().remove(control);
    }

    private static String describe(BooleanSupplier showing) {
        return "showing " + showing.getAsBoolean() + ", popups " + Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow)
                .map(window -> window.getClass().getSimpleName() + " " + window.getX() + "," + window.getY()
                        + " " + window.getWidth() + "x" + window.getHeight())
                .collect(Collectors.joining("; ", "[", "]"));
    }

    private static void after(double seconds, Runnable action) {
        var pause = new PauseTransition(Duration.seconds(seconds));
        pause.setOnFinished(event -> action.run());
        pause.play();
    }

}

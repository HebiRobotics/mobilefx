package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.InputTraits.KeyboardType;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.OnScreenKeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static us.hebi.mobilefx.sampler.SampleLayouts.createColumn;
import static us.hebi.mobilefx.sampler.SampleLayouts.createSectionTitle;

/**
 * The on-screen keyboard for each KeyboardType, spanning the whole width of the page. The top of the page shows
 * the typed text and a picker for the return key.
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardPage {

    static Region create() {
        var typed = new Label("Typed: ");
        var text = new StringBuilder();
        var returnKey = new ChoiceBox<>(FXCollections.observableArrayList(ReturnKey.values()));
        returnKey.setValue(ReturnKey.DEFAULT);
        var nodes = new ArrayList<Node>(List.of(createSectionTitle("Return key"), returnKey, typed));
        for (var keys : KeyboardType.values()) {
            if (keys == KeyboardType.NONE) {
                continue;
            }
            var keyboard = new OnScreenKeyboard();
            keyboard.setKeyboardType(keys);
            keyboard.returnKeyProperty().bind(returnKey.valueProperty());
            keyboard.setOnType(key -> typed.setText("Typed: " + text.append(key)));
            keyboard.setOnDelete(() -> typed.setText("Typed: " + text.delete(Math.max(0, text.length() - 1), text.length())));
            keyboard.setOnReturn(() -> typed.setText("Typed: " + text.delete(0, text.length())));
            // the whole width of the page, like at the bottom of a phone
            VBox.setMargin(keyboard, new Insets(0, -16, 0, -16));
            nodes.add(createSectionTitle(getTitle(keys), "KeyboardType." + keys.name()));
            nodes.add(keyboard);
        }
        return createColumn(nodes.toArray(Node[]::new));
    }

    // the keys in plain words
    private static String getTitle(KeyboardType keys) {
        return switch (keys) {
            case URL -> "URL";
            case ONE_TIME_CODE -> "One-time code";
            default -> {
                String words = keys.name().replace('_', ' ').toLowerCase(Locale.ROOT);
                yield Character.toUpperCase(words.charAt(0)) + words.substring(1);
            }
        };
    }

}

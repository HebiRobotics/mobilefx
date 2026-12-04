package us.hebi.mobilefx.sampler;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.InputTraits.Keys;
import us.hebi.mobilefx.controls.InputTraits.ReturnKey;
import us.hebi.mobilefx.controls.OnScreenKeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * The on-screen keyboard for each Keys layout at the page's width. The return key picker and what they type are above
 * them.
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
        var nodes = new ArrayList<Node>(List.of(section("Return key"), returnKey, typed));
        for (var keys : Keys.values()) {
            if (keys == Keys.NONE) {
                continue;
            }
            var keyboard = new OnScreenKeyboard();
            keyboard.setKeys(keys);
            keyboard.returnKeyProperty().bind(returnKey.valueProperty());
            keyboard.setOnType(key -> typed.setText("Typed: " + text.append(key)));
            keyboard.setOnDelete(() -> typed.setText("Typed: " + text.delete(Math.max(0, text.length() - 1), text.length())));
            keyboard.setOnReturn(() -> typed.setText("Typed: " + text.delete(0, text.length())));
            // the page's whole width, as at the bottom of a phone
            VBox.setMargin(keyboard, new Insets(0, -16, 0, -16));
            nodes.add(section(title(keys), "Keys." + keys.name()));
            nodes.add(keyboard);
        }
        return column(nodes.toArray(Node[]::new));
    }

    // the keys in plain words
    private static String title(Keys keys) {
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

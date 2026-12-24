package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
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
 * The return keys of the on-screen keyboard, the Done strip of the number pad on iOS, the globe for two languages, and
 * a held key with the long-press list
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardLooksPage {

    static Region create() {
        var nodes = new ArrayList<Node>();
        nodes.add(createSectionTitle("Return keys"));
        for (var returnKey : ReturnKey.values()) {
            if (returnKey == ReturnKey.DEFAULT) {
                continue;
            }
            var keyboard = createKeyboard(KeyboardType.TEXT);
            keyboard.setReturnKey(returnKey);
            String name = returnKey.name();
            nodes.add(createSectionTitle(name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT), "ReturnKey." + name));
            nodes.add(keyboard);
        }
        nodes.addAll(createLooks());
        return createColumn(nodes.toArray(Node[]::new));
    }

    // the Done strip, the globe, and the held key, each with a title
    static List<Node> createLooks() {
        var number = createKeyboard(KeyboardType.NUMBER);
        number.setDoneBarShowing(true);
        var languages = createKeyboard(KeyboardType.TEXT);
        languages.setLocale(Locale.GERMANY);
        languages.getLocales().setAll(Locale.GERMANY, Locale.US);
        var held = createKeyboard(KeyboardType.TEXT);
        held.setLocale(Locale.US);
        held.setId(Samples.OPEN);
        // leaves room above for the long-press popup of 'e' in the snapshots
        VBox.setMargin(held, new Insets(48, -16, 0, -16));
        return List.of(createSectionTitle("Done strip", "OnScreenKeyboard"), number,
                createSectionTitle("Two languages", "OnScreenKeyboard"), languages,
                createSectionTitle("Held key", "OnScreenKeyboard"), held);
    }

    // a keyboard that spans the whole width of the page, like at the bottom of a phone
    static OnScreenKeyboard createKeyboard(KeyboardType keys) {
        var keyboard = new OnScreenKeyboard();
        keyboard.setKeyboardType(keys);
        VBox.setMargin(keyboard, new Insets(0, -16, 0, -16));
        return keyboard;
    }

}

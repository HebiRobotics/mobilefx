package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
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
 * The on-screen keyboard's return keys, the Done strip of iOS's number pad, the globe of two languages, and a held key
 * with its long-press list
 *
 * @author Florian Enner
 * @since 24 Nov 2026
 */
final class OnScreenKeyboardLooksPage {

    static Region create() {
        var nodes = new ArrayList<Node>();
        nodes.add(section("Return keys"));
        for (var returnKey : ReturnKey.values()) {
            if (returnKey == ReturnKey.DEFAULT) {
                continue;
            }
            var keyboard = keyboard(Keys.TEXT);
            keyboard.setReturnKey(returnKey);
            String name = returnKey.name();
            nodes.add(section(name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT), "ReturnKey." + name));
            nodes.add(keyboard);
        }
        nodes.addAll(looks());
        return column(nodes.toArray(Node[]::new));
    }

    // the Done strip, the globe and the held key under their titles
    static List<Node> looks() {
        var number = keyboard(Keys.NUMBER);
        number.setAccessory(true);
        var languages = keyboard(Keys.TEXT);
        languages.setLocale(Locale.GERMANY);
        languages.getLocales().setAll(Locale.GERMANY, Locale.US);
        var held = keyboard(Keys.TEXT);
        held.setLocale(Locale.US);
        held.setId(SamplerPages.OPEN);
        // room above for the long-press popup of 'e' in snapshots
        VBox.setMargin(held, new Insets(48, -16, 0, -16));
        return List.of(section("Done strip", "OnScreenKeyboard"), number,
                section("Two languages", "OnScreenKeyboard"), languages,
                section("Held key", "OnScreenKeyboard"), held);
    }

    // at the page's whole width, as at the bottom of a phone
    static OnScreenKeyboard keyboard(Keys keys) {
        var keyboard = new OnScreenKeyboard();
        keyboard.setKeys(keys);
        VBox.setMargin(keyboard, new Insets(0, -16, 0, -16));
        return keyboard;
    }

}

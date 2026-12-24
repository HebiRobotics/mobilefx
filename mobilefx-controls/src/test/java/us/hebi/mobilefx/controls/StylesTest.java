package us.hebi.mobilefx.controls;

import javafx.scene.control.Button;
import us.hebi.mobilefx.testing.FxTest;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every {@link Styles} class has a rule in both compiled themes, which are read as text. The exceptions are grouped and
 * vibrant. Only iOS draws grouped, but the library reads it on both platforms (Page.isGrouped). Only Android draws
 * vibrant. Also checks that toggleStyleClass adds and removes a class.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class StylesTest {

    @FxTest
    public void everyClassHasRulesInBothThemes() throws Exception {
        for (String name : List.of("theme/ios.css", "theme/android.css")) {
            String selectors = selectors(name);
            for (var field : Styles.class.getFields()) {
                if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                    String styleClass = (String) field.get(null);
                    if (styleClass.equals(Styles.GROUPED) && name.endsWith("android.css")) {
                        continue;
                    }
                    if (styleClass.equals(Styles.VIBRANT) && name.endsWith("ios.css")) {
                        continue;
                    }
                    var selector = Pattern.compile("\\." + Pattern.quote(styleClass) + "(?![\\w-])");
                    assertTrue(selector.matcher(selectors).find(), name + ": no rule for " + field.getName());
                }
            }
        }
    }

    @FxTest
    public void togglesAStyleClass() {
        var button = new Button();
        Styles.toggleStyleClass(button, Styles.FLAT);
        assertTrue(button.getStyleClass().contains(Styles.FLAT));
        Styles.toggleStyleClass(button, Styles.FLAT);
        assertFalse(button.getStyleClass().contains(Styles.FLAT));
    }

    // the selectors of all rules, the declarations removed
    private static String selectors(String name) throws IOException {
        String css;
        try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return css.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("\\{[^{}]*}", "\n");
    }

}

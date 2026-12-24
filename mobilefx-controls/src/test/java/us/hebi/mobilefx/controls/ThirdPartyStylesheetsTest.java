package us.hebi.mobilefx.controls;

import javafx.css.CssParser;
import javafx.css.Rule;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The opt-in stylesheets for third-party libraries parse and bind only to colors that both themes declare on the root
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class ThirdPartyStylesheetsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void parseAndReadRootColors() throws Exception {
        var ios = rootTokens("ios.css");
        var android = rootTokens("android.css");
        for (String name : SHEETS) {
            var url = Objects.requireNonNull(ThirdPartyStylesheetsTest.class.getResource(PATH + name), name);
            CssParser.errorsProperty().clear();
            assertFalse(new CssParser().parse(url).getRules().isEmpty(), name);
            assertEquals(List.of(), CssParser.errorsProperty().stream().map(CssParser.ParseError::toString).toList(), name);

            var referenced = new TreeSet<String>();
            try (var in = url.openStream()) {
                var matcher = REFERENCE.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                while (matcher.find()) {
                    referenced.add(matcher.group(1));
                }
            }
            assertFalse(referenced.isEmpty(), name);
            for (String token : referenced) {
                assertTrue(ios.contains(token), name + " reads " + token + ", not on the root of ios.css");
                assertTrue(android.contains(token), name + " reads " + token + ", not on the root of android.css");
            }
        }
    }

    private static Set<String> rootTokens(String theme) throws IOException {
        var tokens = new TreeSet<String>();
        for (Rule rule : new CssParser().parse(ThirdPartyStylesheetsTest.class.getResource(THEME + theme)).getRules()) {
            if (rule.getSelectors().stream().anyMatch(selector -> selector.toString().equals("*.root"))) {
                rule.getDeclarations().forEach(declaration -> tokens.add(declaration.getProperty()));
            }
        }
        return tokens;
    }

    private static final String THEME = "/us/hebi/mobilefx/controls/theme/";
    private static final String PATH = THEME + "third-party/";
    private static final List<String> SHEETS = List.of("modena-compat.css", "chart-fx.css");
    // a looked-up color as the value of a declaration
    private static final Pattern REFERENCE = Pattern.compile(":\\s*(-color-[a-z0-9-]+)");

}

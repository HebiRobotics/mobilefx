package us.hebi.mobilefx.sampler;

import javafx.css.CssParser;
import javafx.css.CssParser.ParseError;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The compiled stylesheets of the sampler. Every scss source has a css file on the classpath that JavaFX parses without
 * an error, and every css file has a source.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class SamplerStylesheetsTest {

    @Test
    public void parsesEveryCompiledSheet() throws Exception {
        List<String> sheets = compiledSheets();
        assertFalse(sheets.isEmpty(), "no scss under " + SOURCES);

        FxTestToolkit.ensureStarted();
        List<String> found = FxTestToolkit.runAndWait(() -> {
            List<ParseError> errors = CssParser.errorsProperty();
            List<String> parsed = new ArrayList<>();
            for (String sheet : sheets) {
                URL url = SamplerStylesheetsTest.class.getResource("/" + sheet);
                assertNotNull(url, sheet + " is not on the classpath");
                int known = errors.size();
                new CssParser().parse(url);
                errors.subList(known, errors.size()).forEach(error -> parsed.add(sheet + ": " + error));
            }
            return parsed;
        });
        assertEquals(List.of(), found);
    }

    @Test
    public void everyCssHasItsSource() throws IOException {
        List<String> sheets = compiledSheets();
        try (Stream<Path> files = Files.walk(RESOURCES)) {
            List<String> orphans = files.map(file -> RESOURCES.relativize(file).toString().replace('\\', '/'))
                    .filter(file -> file.endsWith(".css"))
                    .filter(file -> !sheets.contains(file) && !file.equals(WEB_PAGE_STYLE))
                    .sorted()
                    .toList();
            assertEquals(List.of(), orphans, "css without a scss under " + SOURCES);
        }
    }

    // the css names the sass plugin writes, partials compile into the sheets that use them
    private static List<String> compiledSheets() throws IOException {
        try (Stream<Path> files = Files.walk(SOURCES)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".scss"))
                    .filter(file -> !file.getFileName().toString().startsWith("_"))
                    .map(file -> SOURCES.relativize(file).toString().replace('\\', '/').replaceAll("\\.scss$", ".css"))
                    .sorted()
                    .toList();
        }
    }

    // found through target/test-classes, so that an IDE run from the root of the repository finds the sources too
    private static Path module() {
        try {
            var classes = SamplerStylesheetsTest.class.getProtectionDomain().getCodeSource().getLocation().toURI();
            return Path.of(classes).getParent().getParent();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final Path MODULE = module();
    private static final Path SOURCES = MODULE.resolve("src/main/scss");
    private static final Path RESOURCES = MODULE.resolve("src/main/resources");

    // the css of the page in the web check, which is not a compiled sheet
    private static final String WEB_PAGE_STYLE = "us/hebi/mobilefx/sampler/checks/web/assets/style.css";

}

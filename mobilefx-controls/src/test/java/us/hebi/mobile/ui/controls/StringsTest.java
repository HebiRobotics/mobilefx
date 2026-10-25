package us.hebi.mobile.ui.controls;


import java.io.IOException;
import java.io.Reader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every language has every word of the English file and no other, a language without a file gets English, and the
 * locales a phone passes find their file under Java's names for them
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class StringsTest {

    @TestFx
    public void everyLanguageHasEveryWord() throws Exception {
        var languages = languages();
        var english = languages.remove("Strings.properties");
        assertTrue(languages.size() >= 30, languages.keySet().toString());
        for (var language : languages.entrySet()) {
            var words = language.getValue();
            assertEquals(english.stringPropertyNames(), words.stringPropertyNames(), language.getKey());
            for (String key : words.stringPropertyNames()) {
                assertFalse(words.getProperty(key).isBlank(), language.getKey() + " " + key);
            }
            // a pattern that takes the same arguments
            assertTrue(String.format(words.getProperty("chip.remove"), "Arm").contains("Arm"), language.getKey());
            assertTrue(String.format(words.getProperty("color.swatch"), "red", 30).contains("30"), language.getKey());
            assertTrue(String.format(words.getProperty("field.counter"), 3, 20).contains("20"), language.getKey());
            assertTrue(String.format(words.getProperty("empty-state.search.query"), "Arm").contains("Arm"), language.getKey());
            for (String key : List.of("time.hour-suffix", "time.hour-24h-suffix", "time.minute-suffix")) {
                assertTrue(String.format(words.getProperty(key), 17).contains("17"), language.getKey() + " " + key);
            }
            String position = String.format(words.getProperty("step.position"), 2, 40);
            int step = position.indexOf("2");
            assertTrue(step >= 0 && step < position.indexOf("40"), language.getKey() + " the step before the total");
        }
    }

    @TestFx
    public void englishWithoutAFile() {
        assertEquals("Cancel", in("xx", () -> Strings.get("action.cancel")));
        assertEquals("Cancel", in("en-GB", () -> Strings.get("action.cancel")));
        assertEquals("Abbrechen", in("de-AT", () -> Strings.get("action.cancel")));
        // no right-to-left languages yet
        assertEquals("Cancel", in("ar", () -> Strings.get("action.cancel")));
        assertEquals("Cancel", in("iw-IL", () -> Strings.get("action.cancel")));
    }

    @TestFx
    public void javaNamesOfPhoneLocales() {
        // Android passes the old codes in and no, a phone's Chinese comes with a region or a script
        assertEquals("Batalkan", in("in-ID", () -> Strings.get("action.cancel")));
        assertEquals("Avbryt", in("no-NO", () -> Strings.get("action.cancel")));
        for (String tag : List.of("zh-CN", "zh-SG", "zh-Hans-CN", "zh")) {
            assertEquals("搜索", in(tag, () -> Strings.get("icon.search")), tag);
        }
        for (String tag : List.of("zh-TW", "zh-HK", "zh-Hant-TW", "zh-Hant-HK", "zh-Hant")) {
            assertEquals("搜尋", in(tag, () -> Strings.get("icon.search")), tag);
        }
        assertEquals("Buscar", in("pt-BR", () -> Strings.get("icon.search")));
        assertEquals("Pesquisar", in("pt-PT", () -> Strings.get("icon.search")));
    }

    @TestFx
    public void platformWords() {
        assertEquals("Einsetzen", in("de", () -> Strings.get("edit.paste", true)));
        assertEquals("Einfügen", in("de", () -> Strings.get("edit.paste", false)));
        assertEquals("Remove Arm", in("en", () -> Strings.format("chip.remove", "Arm")));
    }

    private static String in(String languageTag, Supplier<String> words) {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(languageTag));
            return words.get();
        } finally {
            Locale.setDefault(before);
        }
    }

    // file name to words, read as UTF-8 like ResourceBundle does
    private static Map<String, Properties> languages() throws IOException, URISyntaxException {
        Path dir = Path.of(Strings.class.getResource("Strings.properties").toURI()).getParent();
        var languages = new TreeMap<String, Properties>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(file -> file.getFileName().toString().matches("Strings(_\\w+)?\\.properties")).toList()) {
                var words = new Properties();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    words.load(reader);
                }
                languages.put(file.getFileName().toString(), words);
            }
        }
        return languages;
    }

}

package us.hebi.mobile.platform.internal;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The app's language for the user's languages and the ones the app declares, the user's as the host passes them
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public class AppLanguagesTest {

    @Test
    public void firstUserLanguageTheAppDeclares() {
        assertMatch("en", "de-AT", "");
        assertMatch("de-AT", "de-AT", "en,de");
        assertMatch("de-AT", "fr-FR,de-AT", "en,de");
        assertMatch("en", "fr-FR", "en,de");
        assertMatch("pt-PT", "pt-BR", "pt-PT");
    }

    @Test
    public void chineseByScript() {
        assertMatch("zh-Hans-CN", "zh-Hans-CN", "en,de,zh-Hans,zh-Hant");
        assertMatch("zh-Hant-TW", "zh-Hant-TW", "en,de,zh-Hans,zh-Hant");
    }

    @Test
    public void userLanguagesFromTheHost() {
        var locale = Locale.getDefault();
        var display = Locale.getDefault(Locale.Category.DISPLAY);
        var format = Locale.getDefault(Locale.Category.FORMAT);
        try {
            Locale.setDefault(Locale.FRANCE);
            System.setProperty("mobile.user.languages", "fr-FR,de-AT");
            System.setProperty("mobile.app.languages", "en,de");
            AppLanguages.setDefaultLocale();
            assertEquals(Locale.forLanguageTag("de-AT"), Locale.getDefault());
            assertEquals(Locale.FRANCE, Locale.getDefault(Locale.Category.FORMAT));
        } finally {
            System.clearProperty("mobile.user.languages");
            System.clearProperty("mobile.app.languages");
            Locale.setDefault(locale);
            Locale.setDefault(Locale.Category.DISPLAY, display);
            Locale.setDefault(Locale.Category.FORMAT, format);
        }
    }

    private static void assertMatch(String expected, String user, String declared) {
        assertEquals(Locale.forLanguageTag(expected), AppLanguages.findLanguage(AppLanguages.parseTags(user), AppLanguages.parseTags(declared)),
                user + " with " + declared);
    }

}

package us.hebi.mobile.platform.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Finds the language for the texts of an app. This is the first language of the user that the app declares, in the form
 * of the user's entry. If there is no match, it is the first language that the app declares, and English if the app
 * declares none.
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class AppLanguages {

    /**
     * Sets the default locale, which the resource bundles read, to the language of the app. The app declares its
     * languages in -Dmobile.app.languages, and the hosts pass the languages of the phone in -Dmobile.user.languages.
     * Without the languages of the phone, the current default locale is used in their place. The format locale stays
     * the one that the host passed.
     */
    public static void setDefaultLocale() {
        Locale format = Locale.getDefault(Locale.Category.FORMAT);
        String user = System.getProperty("mobile.user.languages", "");
        List<Locale> userLanguages = user.isBlank() ? List.of(Locale.getDefault()) : parseTags(user);
        Locale.setDefault(findLanguage(userLanguages, parseTags(System.getProperty("mobile.app.languages", ""))));
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    /**
     * @param declared the languages of the app, the fallback first. A script or region has to match if both sides have
     *                 one.
     */
    static Locale findLanguage(List<Locale> user, List<Locale> declared) {
        if (declared.isEmpty()) {
            return Locale.ENGLISH;
        }
        for (Locale language : user) {
            for (Locale app : declared) {
                if (language.getLanguage().equals(app.getLanguage())
                        && matchesIfSet(language.getScript(), app.getScript())
                        && matchesIfSet(language.getCountry(), app.getCountry())) {
                    return language;
                }
            }
        }
        return declared.get(0);
    }

    // Comma separated language tags, "en,de"
    static List<Locale> parseTags(String tags) {
        List<Locale> locales = new ArrayList<>();
        for (String tag : tags.split(",")) {
            if (!tag.isBlank()) {
                locales.add(Locale.forLanguageTag(tag.strip()));
            }
        }
        return locales;
    }

    private static boolean matchesIfSet(String user, String app) {
        return user.isEmpty() || app.isEmpty() || user.equals(app);
    }

    private AppLanguages() {
    }

}

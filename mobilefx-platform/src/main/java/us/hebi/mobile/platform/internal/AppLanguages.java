package us.hebi.mobile.platform.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The language of the app's texts: the first of the user's languages that the app declares, in the form of the
 * user's entry, else the first one declared. An app that declares none is in English
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class AppLanguages {

    /**
     * Sets the default locale, which the resource bundles read, to the app's language. It is picked from
     * -Dmobile.app.languages for the phone's languages in -Dmobile.user.languages, which the hosts pass. Without
     * them the default locale stays. Keeps the format locale passed by the host
     */
    public static void setDefaultLocale() {
        Locale format = Locale.getDefault(Locale.Category.FORMAT);
        String user = System.getProperty("mobile.user.languages", "");
        List<Locale> userLanguages = user.isBlank() ? List.of(Locale.getDefault()) : parseTags(user);
        Locale.setDefault(findLanguage(userLanguages, parseTags(System.getProperty("mobile.app.languages", ""))));
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    /**
     * @param declared the app's languages, the fallback first. A script or region must agree with the user's
     *                 where both state one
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

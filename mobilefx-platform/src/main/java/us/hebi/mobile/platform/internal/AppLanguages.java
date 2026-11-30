package us.hebi.mobile.platform.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The language of the app's texts: the first of the user's languages that the app declares, as the user's entry
 * states it, else the first one declared. An app that declares none is in English
 *
 * @author Florian Enner
 * @since 13 Nov 2026
 */
public final class AppLanguages {

    /**
     * Sets the default locale, which the resource bundles read, to the app's language of -Dmobile.app.languages
     * for the phone's of -Dmobile.user.languages, which the hosts pass, or the default locale alone without them.
     * Keeps the format locale the host passed
     */
    public static void setDefaultLocale() {
        Locale format = Locale.getDefault(Locale.Category.FORMAT);
        String user = System.getProperty("mobile.user.languages", "");
        List<Locale> userLanguages = user.isBlank() ? List.of(Locale.getDefault()) : tags(user);
        Locale.setDefault(match(userLanguages, tags(System.getProperty("mobile.app.languages", ""))));
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    /**
     * @param declared the app's languages, the fallback first. A script or region must agree with the user's
     *                 where both state one
     */
    static Locale match(List<Locale> user, List<Locale> declared) {
        if (declared.isEmpty()) {
            return Locale.ENGLISH;
        }
        for (Locale language : user) {
            for (Locale app : declared) {
                if (language.getLanguage().equals(app.getLanguage())
                        && agrees(language.getScript(), app.getScript())
                        && agrees(language.getCountry(), app.getCountry())) {
                    return language;
                }
            }
        }
        return declared.get(0);
    }

    // Comma separated language tags, "en,de"
    static List<Locale> tags(String tags) {
        List<Locale> locales = new ArrayList<>();
        for (String tag : tags.split(",")) {
            if (!tag.isBlank()) {
                locales.add(Locale.forLanguageTag(tag.strip()));
            }
        }
        return locales;
    }

    private static boolean agrees(String user, String app) {
        return user.isEmpty() || app.isEmpty() || user.equals(app);
    }

    private AppLanguages() {
    }

}

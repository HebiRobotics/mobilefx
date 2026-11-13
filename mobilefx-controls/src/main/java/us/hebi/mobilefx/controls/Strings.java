package us.hebi.mobilefx.controls;

import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ResourceBundle;

/**
 * The words the controls show or a screen reader says, in the language of the default locale, which the launcher
 * sets to the app's language of -Dmobile.app.languages, and English for a language the library has none for, see
 * Strings.properties. A native image has them for the locales in -H:IncludeLocales, which names the app's languages
 * besides the locales it formats for.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
@Reachable(bundles = "Strings")
final class Strings {

    static String get(String key) {
        return ResourceBundle.getBundle(BUNDLE).getString(key);
    }

    // where UIKit and Compose word it differently, the key with .ios or .android
    static String get(String key, boolean ios) {
        return get(key + (ios ? ".ios" : ".android"));
    }

    static String format(String key, Object... args) {
        return String.format(get(key), args);
    }

    static final String BUNDLE = "us.hebi.mobilefx.controls.Strings";

}

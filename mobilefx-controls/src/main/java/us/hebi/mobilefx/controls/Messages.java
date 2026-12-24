package us.hebi.mobilefx.controls;

import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ResourceBundle;

/**
 * The words shown by the controls or read out by a screen reader, in the language of the default locale. The
 * launcher sets that locale to the app's language from -Dmobile.app.languages. Languages the library has no words
 * for get English, see Messages.properties. A native image has them for the locales in -H:IncludeLocales, which lists
 * the app's languages besides the locales it formats for.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
@Reachable(bundles = "Messages")
final class Messages {

    static String get(String key) {
        return ResourceBundle.getBundle(BUNDLE).getString(key);
    }

    // where UIKit and Compose word it differently, the key ends in .ios or .android
    static String get(String key, boolean ios) {
        return get(key + (ios ? ".ios" : ".android"));
    }

    static String format(String key, Object... args) {
        return String.format(get(key), args);
    }

    static final String BUNDLE = "us.hebi.mobilefx.controls.Messages";

}

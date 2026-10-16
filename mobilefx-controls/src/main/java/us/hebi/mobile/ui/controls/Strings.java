package us.hebi.mobile.ui.controls;

import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ResourceBundle;

/**
 * The words the controls show or a screen reader says, in the language of the default locale (the display
 * one, not the format one) and English for a language the library has none for, see Strings.properties.
 * A native image has the languages the app lists in -H:IncludeLocales, the ones it supports.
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

    static final String BUNDLE = "us.hebi.mobile.ui.controls.Strings";

}

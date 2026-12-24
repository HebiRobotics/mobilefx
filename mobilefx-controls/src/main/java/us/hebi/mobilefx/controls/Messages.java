package us.hebi.mobilefx.controls;

import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ResourceBundle;

/**
 * The texts that the controls show and that a screen reader reads, in the language of the default locale. The launcher
 * sets this locale to the language of the app from -Dmobile.app.languages. Languages without a translation use English,
 * see Messages.properties.
 * <p>
 * A native image contains the texts for the locales in -H:IncludeLocales. This option lists the languages of the app,
 * and the locales that are used for formatting.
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

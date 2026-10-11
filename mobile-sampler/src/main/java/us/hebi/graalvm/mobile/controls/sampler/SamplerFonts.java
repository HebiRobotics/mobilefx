package us.hebi.graalvm.mobile.controls.sampler;

import javafx.scene.Scene;
import javafx.scene.text.Font;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

/**
 * SF Pro for the iOS look on a desktop that does not have it, from a local copy of Apple's fonts
 * (developer.apple.com/fonts, which may not be bundled). The phone's "System" is SF already. A loaded
 * family only knows regular and bold, and the regular one loaded last wins, so Semibold goes first
 * and becomes the bold, as "System Font Bold" is SF Semibold on iOS.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class SamplerFonts {

    /**
     * Loads SF Pro Text from -Dmobile.sampler.fonts or MOBILE_SAMPLER_FONTS, a directory with
     * SF-Pro-Text-Semibold.otf and SF-Pro-Text-Regular.otf, and uses it in the scene's iOS theme
     *
     * @return false without the fonts, then the desktop's System font stays
     */
    public static boolean install(Scene scene) {
        if (!loaded && !load()) {
            return false;
        }
        scene.getStylesheets().add(IOS_FONT);
        return true;
    }

    private static boolean load() {
        String dir = System.getProperty("mobile.sampler.fonts", System.getenv("MOBILE_SAMPLER_FONTS"));
        if (dir == null) {
            return false;
        }
        Path semibold = Path.of(dir, "SF-Pro-Text-Semibold.otf");
        Path regular = Path.of(dir, "SF-Pro-Text-Regular.otf");
        if (!Files.isRegularFile(semibold) || !Files.isRegularFile(regular)) {
            return false;
        }
        loaded = Font.loadFont(semibold.toUri().toString(), 17) != null
                && Font.loadFont(regular.toUri().toString(), 17) != null;
        return loaded;
    }

    private static boolean loaded;
    private static final String IOS_FONT = "data:text/css;base64," + Base64.getEncoder().encodeToString(
            ".root:ios { -fx-font-family: \"SF Pro Text\"; }".getBytes(StandardCharsets.UTF_8));

}

package us.hebi.mobilefx.sampler;

import javafx.scene.Scene;
import javafx.scene.text.Font;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads SF Pro for the iOS look on a desktop that does not have it. The fonts come from a local copy
 * (developer.apple.com/fonts), because they may not be bundled. The "System" font of an iPhone already is SF.
 * <p>
 * A loaded family only has regular and bold, and the regular font that was loaded last is used. Semibold is therefore
 * loaded first and becomes the bold font. This matches iOS, where "System Font Bold" is SF Semibold.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
@Reachable(resources = "sampler-fonts.css")
public class SamplerFonts {

    /**
     * Loads SF Pro Text and uses it for the iOS theme of the scene. The directory with SF-Pro-Text-Semibold.otf and
     * SF-Pro-Text-Regular.otf is set with -Dmobilefx.sampler.fonts or MOBILEFX_SAMPLER_FONTS.
     *
     * @return false if the fonts are missing, and the scene keeps the System font of the desktop
     */
    public static boolean install(Scene scene) {
        if (!loaded && !load()) {
            return false;
        }
        scene.getStylesheets().add(IOS_FONT);
        return true;
    }

    private static boolean load() {
        String dir = System.getProperty("mobilefx.sampler.fonts", System.getenv("MOBILEFX_SAMPLER_FONTS"));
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
    private static final String IOS_FONT = SamplerFonts.class.getResource("sampler-fonts.css").toExternalForm();

}

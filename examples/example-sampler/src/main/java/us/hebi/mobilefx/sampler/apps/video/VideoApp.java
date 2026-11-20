package us.hebi.mobilefx.sampler.apps.video;

import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Shell;

/**
 * The Native Video demo: the platform's video player under JavaFX's play button, position slider and time
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class VideoApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Video", MOVIE, new VideoPage());
        return shell;
    }

    private VideoApp() {
    }

    // after Material's smart_display, a screen with a play triangle
    public static final Icon MOVIE = Icon.ofPath("movie", "Video", "M4 6h16v12H4zM10 9.5v5l4-2.5z");

}

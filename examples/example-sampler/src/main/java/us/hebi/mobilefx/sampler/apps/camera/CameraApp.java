package us.hebi.mobilefx.sampler.apps.camera;

import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;

/**
 * The Native Camera demo: the phone's camera with photo and video under JavaFX controls and a level from the
 * accelerometer
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
public final class CameraApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Camera", Icons.CAMERA, new CameraPage());
        return shell;
    }

    private CameraApp() {
    }

}

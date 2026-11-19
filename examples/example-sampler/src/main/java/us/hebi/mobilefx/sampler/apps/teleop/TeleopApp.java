package us.hebi.mobilefx.sampler.apps.teleop;

import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;

/**
 * The Teleop demo: Treadward driven with two thumbs over its camera picture, in landscape
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public final class TeleopApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Camera", Icons.CAMERA, new TeleopPage());
        return shell;
    }

    private TeleopApp() {
    }

}

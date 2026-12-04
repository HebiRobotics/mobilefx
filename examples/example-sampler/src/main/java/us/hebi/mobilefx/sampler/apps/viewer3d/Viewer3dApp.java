package us.hebi.mobilefx.sampler.apps.viewer3d;

import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;

/**
 * The 3D viewer demo: HEBI's T8 actuator on a floor grid, turned, moved, and zoomed with the fingers or the mouse
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public final class Viewer3dApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("3D Viewer", Icons.VISIBILITY, new ViewerPage());
        return shell;
    }

    private Viewer3dApp() {
    }

}

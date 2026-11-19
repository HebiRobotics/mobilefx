package us.hebi.mobilefx.sampler.apps.maps;

import us.hebi.mobilefx.controls.Shell;

/**
 * The Maps demo: the platform's own map below JavaFX's search, map type menu and my location button
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class MapsApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Native Maps", MapsPage.PLACE, new MapsPage());
        return shell;
    }

    private MapsApp() {
    }

}

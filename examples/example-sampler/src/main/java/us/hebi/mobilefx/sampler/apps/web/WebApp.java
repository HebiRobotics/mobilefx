package us.hebi.mobilefx.sampler.apps.web;

import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;

/**
 * The Native Web View demo: a page of the app's own that talks to it, and a site to browse, one web view each
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class WebApp {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Page", Icons.FILE, new HybridPage());
        // made on the first visit, so the site loads only then and every view made is closed with its page
        shell.addTab("Browse", GLOBE, tab -> new BrowsePage());
        return shell;
    }

    private WebApp() {
    }

    // after Material's public, a globe
    public static final Icon GLOBE = Icon.ofPath("public", "Browse", "M12 21a9 9 0 1 1 0-18 9 9 0 0 1 0 18zM3 12h18"
            + "M12 3c2.5 2.5 3.8 5.5 3.8 9s-1.3 6.5-3.8 9c-2.5-2.5-3.8-5.5-3.8-9S9.5 5.5 12 3z");

}

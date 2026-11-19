package us.hebi.mobilefx.sampler.apps.alerts;

import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;

/**
 * The Alerts demo: a robot fleet's inbox that filters, searches, swipes rows away with an undo, marks them read or
 * unread, pulls in new alerts and opens one on a page of its own (alerts.css).
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "alerts.css")
public final class AlertsApp {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().add(STYLESHEET);
        shell.addTab("Swipe Lists", Icons.WARNING, new AlertsPage());
        return shell;
    }

    private AlertsApp() {
    }

    private static final String STYLESHEET = AlertsApp.class.getResource("alerts.css").toExternalForm();

}

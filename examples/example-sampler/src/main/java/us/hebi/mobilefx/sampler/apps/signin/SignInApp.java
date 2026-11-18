package us.hebi.mobilefx.sampler.apps.signin;

import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

/**
 * The Sign in demo: a work email, a one-time code sent to it, then a welcome, each step a page pushed onto the one
 * before (signin.css). Any code but 000000 signs in, nothing is sent anywhere.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "signin.css")
public final class SignInApp {

    public static Shell create() {
        var shell = new Shell();
        shell.getStylesheets().add(STYLESHEET);
        shell.addTab("Sign in", Icons.PERSON, new EmailPage());
        return shell;
    }

    // a thin bar and "Step 2 of 3" over each page
    static VBox step(int step) {
        var bar = new ProgressBar((double) step / STEPS);
        bar.setMaxWidth(Double.MAX_VALUE);
        var label = TextRole.FOOTNOTE.label("Step " + step + " of " + STEPS);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        var box = new VBox(bar, label);
        box.getStyleClass().add("sign-in-step");
        return box;
    }

    private SignInApp() {
    }

    private static final String STYLESHEET = SignInApp.class.getResource("signin.css").toExternalForm();
    private static final int STEPS = 3;

}

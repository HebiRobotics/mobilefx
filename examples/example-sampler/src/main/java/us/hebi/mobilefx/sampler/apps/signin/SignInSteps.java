package us.hebi.mobilefx.sampler.apps.signin;

import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

/**
 * The Sign in demo, starting from its {@link EmailPage}: a work email, then a one-time code sent to it on a pushed
 * page, then a welcome in the code's place (signin.css). Only 000000 signs in, and nothing is sent anywhere.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "signin.css")
final class SignInSteps {

    // a thin bar and a label such as "Step 2 of 3" at the top of each page
    static VBox createProgress(int step) {
        var bar = new ProgressBar((double) step / STEPS);
        bar.setMaxWidth(Double.MAX_VALUE);
        var label = TextRole.FOOTNOTE.createLabel("Step " + step + " of " + STEPS);
        label.getStyleClass().add(Styles.TEXT_MUTED);
        var box = new VBox(bar, label);
        box.getStyleClass().add("sign-in-step");
        return box;
    }

    private SignInSteps() {
    }

    // on each step's content, as the steps show in the sampler's own shell
    static final String STYLESHEET = SignInSteps.class.getResource("signin.css").toExternalForm();
    private static final int STEPS = 3;

}

package us.hebi.mobilefx.sampler.apps.signin;

import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

/**
 * The Sign-in Flow pattern, which starts with the {@link EmailPage} (signin.css). It asks for a work email, then for a
 * one-time code on a pushed page, and then shows a welcome that replaces the code page. Only 000000 signs in, and
 * nothing is sent anywhere.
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

    // set on the content of each step, because the steps are shown in the shell of the sampler
    static final String STYLESHEET = SignInSteps.class.getResource("signin.css").toExternalForm();
    private static final int STEPS = 3;

}

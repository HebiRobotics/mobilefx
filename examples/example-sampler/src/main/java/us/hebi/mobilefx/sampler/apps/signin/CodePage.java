package us.hebi.mobilefx.sampler.apps.signin;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.OneTimeCodeField;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.Locale;

/**
 * The second step, which asks for the code that was sent to the email. The code field gets the focus when the page
 * shows. Once the countdown is over, a button can send a new code.
 */
final class CodePage extends Page {

    CodePage(String email, Runnable onStartOver) {
        super("Verification");
        this.email = email;
        this.onStartOver = onStartOver;
        var headline = TextRole.TITLE_2.createLabel("Enter the code");
        var text = new Label("We sent a 6-digit code to " + email + ". It is valid for 10 minutes.");
        text.setWrapText(true);
        var hint = new Label("Demo code: 000000");
        hint.getStyleClass().add(Styles.TEXT_MUTED);
        hint.getStyleClass().addAll(TextRole.FOOTNOTE.getStyleClass());
        code.setAccessibleText("Verification code");
        code.setOnComplete(event -> verify());
        problem.getStyleClass().addAll("problem", TextRole.FOOTNOTE.getStyleClass());
        Nodes.bindShown(problem, code.invalidProperty());
        countdown.getStyleClass().add(Styles.TEXT_MUTED);
        resend.getStyleClass().add(Styles.FLAT);
        resend.setOnAction(event -> resend());
        verify.getStyleClass().addAll(Styles.ACCENT, Styles.LARGE, Styles.FILL_WIDTH);
        verify.disableProperty().bind(code.codeProperty().length().lessThan(code.getLength()));
        verify.setOnAction(event -> verify());
        var again = new HBox(countdown, resend);
        again.getStyleClass().add("sign-in-again");
        var content = new VBox(SignInSteps.createProgress(2), headline, text, hint, code, problem, again, verify);
        content.getStyleClass().add("sign-in");
        content.getStylesheets().add(SignInSteps.STYLESHEET);
        setContent(content);
        setTabBarVisible(false);
        ticks.setCycleCount(Animation.INDEFINITE);
        update();
    }

    OneTimeCodeField getCode() {
        return code;
    }

    Label getProblem() {
        return problem;
    }

    Label getCountdown() {
        return countdown;
    }

    Button getResend() {
        return resend;
    }

    Button getVerify() {
        return verify;
    }

    @Override
    public void onShow() {
        code.getEditor().requestFocus();
        if (remaining > 0) {
            ticks.play();
        }
    }

    @Override
    public void onHide() {
        ticks.stop();
    }

    // Only 000000 signs in. The welcome page replaces this page, because a used code is not a step to go back to.
    private void verify() {
        if (!code.getCode().equals("000000")) {
            code.setInvalid(true);
            return;
        }
        getShell().replace(new DonePage(email, onStartOver), Shell.SlideDirection.NEXT);
    }

    private void resend() {
        remaining = RESEND_SECONDS;
        update();
        ticks.playFromStart();
        Snackbar.show(resend, "Sent a new code");
    }

    private void tick() {
        remaining--;
        update();
        if (remaining == 0) {
            ticks.stop();
        }
    }

    private void update() {
        countdown.setText(String.format(Locale.ROOT, "Send again in %d:%02d", remaining / 60, remaining % 60));
        Nodes.setShown(countdown, remaining > 0);
        Nodes.setShown(resend, remaining == 0);
    }

    private static final int RESEND_SECONDS = 30;

    private final String email;
    private final Runnable onStartOver;
    private final OneTimeCodeField code = new OneTimeCodeField(6);
    private final Label problem = new Label("That code is not right. Check the email and try again.");
    private final Label countdown = new Label();
    private final Button resend = new Button("Send again");
    private final Button verify = new Button("Verify");
    private int remaining = RESEND_SECONDS;
    // the only timer. It runs while the page shows and the countdown is not over.
    private final Timeline ticks = new Timeline(new KeyFrame(Duration.seconds(1), event -> tick()));

}

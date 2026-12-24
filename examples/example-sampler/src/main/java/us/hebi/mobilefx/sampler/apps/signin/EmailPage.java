package us.hebi.mobilefx.sampler.apps.signin;

import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.FormField;
import us.hebi.mobilefx.controls.InputTraits;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;

import java.util.regex.Pattern;

/**
 * The first step, which asks for a work email. The field starts with the address of the demo. Continue is enabled once
 * there is text, and a problem shows below the field if the text does not look like an address.
 */
public final class EmailPage extends Page {

    public EmailPage() {
        super("Sign in");
        email.setPromptText("name@company.com");
        var field = email.getEditor();
        InputTraits.setKeyboardType(field, InputTraits.KeyboardType.EMAIL);
        InputTraits.setContentType(field, InputTraits.ContentType.EMAIL);
        InputTraits.setCapitalization(field, InputTraits.Capitalization.NONE);
        InputTraits.setAutocorrect(field, false);
        InputTraits.setReturnKey(field, InputTraits.ReturnKey.NEXT);
        email.setOnAction(event -> proceed.fire());
        proceed.getStyleClass().addAll(Styles.ACCENT, Styles.LARGE, Styles.FILL_WIDTH);
        proceed.disableProperty().bind(email.textProperty().map(String::isBlank).orElse(true));
        proceed.setOnAction(event -> proceed());
        email.textProperty().addListener((obs, old, text) -> email.setProblem(null));
        password.getStyleClass().addAll(Styles.FLAT, Styles.FILL_WIDTH);
        password.setOnAction(event -> Snackbar.show(password, "Not part of this demo"));
        var headline = TextRole.TITLE_2.createLabel("Sign in with your work email");
        headline.setWrapText(true);
        var content = new VBox(SignInSteps.createProgress(1), headline, email, proceed, password);
        content.getStyleClass().add("sign-in");
        content.getStylesheets().add(SignInSteps.STYLESHEET);
        setContent(content);
        setTabBarVisible(false);
    }

    FormField getEmail() {
        return email;
    }

    Button getProceed() {
        return proceed;
    }

    static boolean isPlausible(String email) {
        return ADDRESS.matcher(email.strip()).matches();
    }

    private void proceed() {
        if (!isPlausible(email.getText())) {
            email.setProblem("Enter an email address like name@company.com");
            return;
        }
        getShell().push(new CodePage(email.getText().strip(), this::startOver));
    }

    // returns from the welcome page, which is right above this page, and restores the email of the demo
    private void startOver() {
        email.setText(DEMO_EMAIL);
        getShell().back();
    }

    static final String DEMO_EMAIL = "info@hebirobotics.com";
    private static final Pattern ADDRESS = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s.]{2,}");

    private final FormField email = new FormField("Work email", DEMO_EMAIL);
    private final Button proceed = new Button("Continue");
    private final Button password = new Button("Use a password");

}

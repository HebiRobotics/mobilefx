package us.hebi.mobilefx.sampler.apps.signin;

import javafx.scene.control.Button;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Styles;

/**
 * The last step: a welcome, and a Start over button that goes back to the first step
 */
final class DonePage extends Page {

    DonePage(String email, Runnable onStartOver) {
        super("Welcome");
        startOver.getStyleClass().add(Styles.TONAL);
        startOver.setOnAction(event -> onStartOver.run());
        var welcome = new EmptyState(Icons.CHECK_CIRCLE, "You are signed in", "Welcome, " + email + ".");
        welcome.setAction(startOver);
        VBox.setVgrow(welcome, Priority.ALWAYS);
        var content = new VBox(SignInSteps.createProgress(3), welcome);
        content.getStyleClass().add("sign-in");
        content.getStylesheets().add(SignInSteps.STYLESHEET);
        setContent(content);
        setTabBarVisible(false);
    }

    Button getStartOver() {
        return startOver;
    }

    private final Button startOver = new Button("Start over");

}

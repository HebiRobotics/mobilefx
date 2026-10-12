package us.hebi.graalvm.mobile.controls;

import javafx.scene.control.Button;
import javafx.scene.layout.Region;

/**
 * The main action of a page, e.g. a new recording. A Button with the style class "fab": Material 3's
 * FAB with the ripple of Android's buttons, small, large or extended with a label by style class. iOS
 * has no FAB, so a {@link Shell} shows the action as the last button of the top bar there instead.
 * A screen reader says the label, or the icon's text unless the app sets the accessible text. On a
 * {@link Page} the shell controls its visibility.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class FloatingActionButton extends Button {

    public FloatingActionButton(Icons icon, Runnable action) {
        this(icon, null, action);
    }

    /**
     * The extended FAB, the label after the icon
     */
    public FloatingActionButton(Icons icon, String text, Runnable action) {
        super(text == null ? "" : text, icon.create());
        this.icon = icon;
        getStyleClass().add("fab");
        if (text == null) {
            setAccessibleText(icon.getText());
        } else {
            getStyleClass().add("extended");
        }
        setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        setOnAction(event -> action.run());
    }

    /**
     * Adds a style class, small or large for the other sizes
     */
    public FloatingActionButton withStyle(String styleClass) {
        getStyleClass().add(styleClass);
        return this;
    }

    // the same action as a plain icon button, for the top bar or the toolbar on iOS
    IconButton toolbarButton() {
        if (toolbarButton == null) {
            toolbarButton = new IconButton(icon, this::fire);
            toolbarButton.getStyleClass().add("fab-action");
            toolbarButton.disableProperty().bind(disableProperty());
            String text = getAccessibleText() != null ? getAccessibleText() : getText();
            toolbarButton.setAccessibleText(text == null || text.isEmpty() ? icon.getText() : text);
        }
        return toolbarButton;
    }

    // the same action as a FAB without a label, for the navigation rail on Android
    FloatingActionButton railButton() {
        if (railButton == null) {
            railButton = new FloatingActionButton(icon, this::fire);
            railButton.disableProperty().bind(disableProperty());
            railButton.setAccessibleText(toolbarButton().getAccessibleText());
        }
        return railButton;
    }

    private final Icons icon;
    private IconButton toolbarButton;
    private FloatingActionButton railButton;

}

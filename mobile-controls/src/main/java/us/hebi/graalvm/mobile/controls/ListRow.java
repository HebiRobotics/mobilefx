package us.hebi.graalvm.mobile.controls;

import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Two-line list row: a leading slot (status dot or checkbox), title over a muted subtitle, and
 * trailing nodes such as badges or an icon button. The whole row is the touch target, unless it
 * only shows state and its buttons are the targets.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
public class ListRow extends HBox {

    public ListRow() {
        this(true);
    }

    public ListRow(boolean tappable) {
        getStyleClass().add("list-row");
        title.getStyleClass().add("title");
        subtitle.getStyleClass().add("subtitle");
        leading.getStyleClass().add("leading");
        // a row without a status dot or icon starts with its text
        leading.managedProperty().bind(Bindings.isNotEmpty(leading.getChildren()));
        trailing.getStyleClass().add("trailing");
        // the text gives way to badges and buttons, which would otherwise end up as "R..."
        trailing.setMinWidth(Region.USE_PREF_SIZE);
        text.getStyleClass().add("text");
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        getChildren().addAll(leading, text, trailing);
        gestures = tappable ? Gestures.install(this) : null;
    }

    public Gestures gestures() {
        return gestures;
    }

    /**
     * Adds a node below the subtitle, e.g. a progress bar
     */
    public void addLine(Node node) {
        text.getChildren().add(node);
    }

    public Label getTitle() {
        return title;
    }

    public Label getSubtitle() {
        return subtitle;
    }

    public void setLeading(Node node) {
        leading.getChildren().setAll(node);
    }

    public HBox getTrailing() {
        return trailing;
    }

    public void setSelected(boolean value) {
        pseudoClassStateChanged(SELECTED, value);
    }

    private final StackPane leading = new StackPane();
    private final Label title = new Label();
    private final Label subtitle = new Label();
    private final VBox text = new VBox(title, subtitle);
    private final HBox trailing = new HBox();
    private final Gestures gestures;

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

}

package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Placeholder for a screen that has nothing to show yet, such as an empty list. It shows a centered icon, a title, and
 * a short explanation. An optional action below the text lets users do something about it, e.g., a button to try again.
 * <p>
 * Similar to UIContentUnavailableConfiguration in UIKit. Compose does not have a component for this.
 *
 * @author Florian Enner
 * @since 07 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class EmptyState extends VBox {

    public EmptyState() {
        getStyleClass().add("empty-state");
        titleLabel.getStyleClass().addAll("title", TextRole.TITLE_2.getStyleClass());
        titleLabel.setWrapText(true);
        textLabel.getStyleClass().add("text");
        textLabel.setWrapText(true);
        // Show all lines of the text even if the parent is too small, e.g., a card in a fit-to-height scroll pane. The
        // page then scrolls instead of cutting the text off with an ellipsis.
        setMinHeight(USE_PREF_SIZE);
        getChildren().addAll(titleLabel, textLabel);
        icon.addListener((obs, old, value) -> {
            // the old icon or the spinner of loading()
            if (getChildren().getFirst() != titleLabel) {
                getChildren().removeFirst();
            }
            if (value != null) {
                getChildren().add(0, value.create());
            }
        });
    }

    public EmptyState(Icon icon, String title, String text) {
        this();
        setIcon(icon);
        setTitle(title);
        setText(text);
    }

    /**
     * Creates a placeholder with a spinner and a loading text. The app needs to replace it once the content has
     * arrived. Similar to UIContentUnavailableConfiguration.loading().
     */
    public static EmptyState loading() {
        var state = new EmptyState();
        state.setTitle(Messages.get("empty-state.loading"));
        state.getChildren().addFirst(new ProgressIndicator());
        return state;
    }

    /**
     * Creates a placeholder for a search without results. The title includes the query unless the query is null or
     * empty. Similar to UIContentUnavailableConfiguration.search().
     */
    public static EmptyState search(String query) {
        String title = query == null || query.isEmpty()
                ? Messages.get("empty-state.search.title")
                : Messages.format("empty-state.search.query", query);
        return new EmptyState(Icons.SEARCH, title, Messages.get("empty-state.search.text"));
    }

    public final ObjectProperty<Icon> iconProperty() {
        return icon;
    }

    public final Icon getIcon() {
        return icon.get();
    }

    public final void setIcon(Icon value) {
        icon.set(value);
    }

    public final StringProperty titleProperty() {
        return titleLabel.textProperty();
    }

    public final String getTitle() {
        return titleLabel.getText();
    }

    public final void setTitle(String value) {
        titleLabel.setText(value);
    }

    /**
     * The explanation below the title
     */
    public final StringProperty textProperty() {
        return textLabel.textProperty();
    }

    public final String getText() {
        return textLabel.getText();
    }

    public final void setText(String value) {
        textLabel.setText(value);
    }

    /**
     * Optional node below the text, such as a flat button to try again. The default is null.
     */
    public final ObjectProperty<Node> actionProperty() {
        return action;
    }

    public final Node getAction() {
        return action.get();
    }

    public final void setAction(Node value) {
        action.set(value);
    }

    private final ObjectProperty<Node> action = new SimpleObjectProperty<>(this, "action") {
        @Override
        protected void invalidated() {
            getChildren().remove(getChildren().indexOf(textLabel) + 1, getChildren().size());
            if (get() != null) {
                getChildren().add(get());
            }
        }
    };
    private final ObjectProperty<Icon> icon = new SimpleObjectProperty<>(this, "icon");
    private final Label titleLabel = new Label();
    private final Label textLabel = new Label();

}

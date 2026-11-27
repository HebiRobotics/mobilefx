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
 * EmptyState as UIContentUnavailableConfiguration, which Compose has no component for: a centered icon, title and
 * one line of explanation for a screen with nothing to show yet, and under them an action such as a button to try
 * again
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
        // the wrapped lines in full where a parent squeezes it, e.g. a card in a fit-to-height scroll pane, a scroll
        // in place of an ellipsis
        setMinHeight(USE_PREF_SIZE);
        getChildren().addAll(titleLabel, textLabel);
        icon.addListener((obs, old, value) -> {
            // the old icon or loading()'s spinner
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
     * UIContentUnavailableConfiguration.loading(): a spinner over the words for loading, which turns while it
     * shows, so the app swaps it for its content when that arrives
     */
    public static EmptyState loading() {
        var state = new EmptyState();
        state.setTitle(Strings.get("empty-state.loading"));
        state.getChildren().addFirst(new ProgressIndicator());
        return state;
    }

    /**
     * UIContentUnavailableConfiguration.search(): the search glyph over no results for the query, or over no
     * results without one, and a hint to search again
     */
    public static EmptyState search(String query) {
        String title = query == null || query.isEmpty()
                ? Strings.get("empty-state.search.title")
                : Strings.format("empty-state.search.query", query);
        return new EmptyState(Icons.SEARCH, title, Strings.get("empty-state.search.text"));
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
     * The explanation under the title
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
     * A node under the text, e.g. a flat Button to try again, as UIContentUnavailableConfiguration's button, null
     * for none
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

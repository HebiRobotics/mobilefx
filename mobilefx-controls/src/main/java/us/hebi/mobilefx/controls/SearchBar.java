package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.BooleanPropertyBase;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.TextField;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A field for a search query with a magnifying glass at the start and a button that clears the text. While the search
 * is active, the field moves into a search view on top of the {@link MobileRoot}. On iOS this only happens for the
 * search of a {@link TopAppBar}. A bar in the content of a page stays in place and only shows the close button.
 * <p>
 * Apps can listen to the text, to Enter (the Search key of the software keyboard) with the action of the editor, and to
 * {@link #expandedProperty()} for the end of the search. The style class "floating" adds an opaque background and the
 * shadow of an elevated card. It is meant for a bar on top of a map, a video, or a picture, like the search field in
 * Google Maps.
 * <p>
 * Similar to UISearchController with a UISearchBar in UIKit (iOS 27), and to SearchBar with ExpandedFullScreenSearchBar
 * in Compose Material 3.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@DefaultProperty("actions")
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SearchBar extends Control {

    public SearchBar() {
        getStyleClass().add("search-bar");
        setFocusTraversable(false);
        // Focus only on a tap. Otherwise a field that gets disabled would pass its focus and
        // the keyboard to this field.
        editor.setFocusTraversable(false);
        editor.getStyleClass().add(TextRole.BODY.getStyleClass());
        editor.setPromptText(Messages.get("search.prompt"));
        InputTraits.setReturnKey(editor, InputTraits.ReturnKey.SEARCH);
    }

    public final TextField getEditor() {
        return editor;
    }

    public final StringProperty textProperty() {
        return editor.textProperty();
    }

    public final String getText() {
        return editor.getText();
    }

    public final void setText(String value) {
        editor.setText(value);
    }

    public final StringProperty promptTextProperty() {
        return editor.promptTextProperty();
    }

    public final String getPromptText() {
        return editor.getPromptText();
    }

    public final void setPromptText(String value) {
        editor.setPromptText(value);
    }

    /**
     * Whether the search is active. While the search is active, the field is in the search view and has the focus. The
     * field moves back into the bar once the value is false. Without a {@link MobileRoot} the field stays in the bar.
     * <p>
     * Tapping on the field or typing into it starts the search. Back, Escape, page navigation, and the back arrow on
     * Android end the search and keep the text. The close button on iOS also clears the text.
     * <p>
     * Similar to isActive of UISearchController in UIKit and to SearchBarState in Compose.
     */
    public final BooleanProperty expandedProperty() {
        return expanded;
    }

    public final boolean isExpanded() {
        return expanded.get();
    }

    public final void setExpanded(boolean value) {
        expanded.set(value);
    }

    /**
     * The results or suggestions that are shown below the field in the search view. On iOS they only show up once there
     * is text. The default is null, which is useful for apps that filter the current page instead.
     * <p>
     * Similar to the results controller of UISearchController in UIKit and to the content of the expanded search bar in
     * Compose.
     */
    public final ObjectProperty<Node> resultsProperty() {
        return results;
    }

    public final Node getResults() {
        return results.get();
    }

    public final void setResults(Node value) {
        results.set(value);
    }

    /**
     * The titles of the scopes that a search can be limited to. The scopes are only shown in the search view, and only
     * if there are at least two:
     * <ul>
     * <li>iOS: a segmented control below the field, like the scope bar of UISearchBar in UIKit</li>
     * <li>Android: a row of single-choice filter chips above the results, because Material has no scope bar</li>
     * </ul>
     */
    public final ObservableList<String> getScopes() {
        return scopes;
    }

    /**
     * The index of the selected scope. The default is 0, the same as selectedScopeButtonIndex of UISearchBar in UIKit.
     */
    public final IntegerProperty selectedScopeProperty() {
        return selectedScope;
    }

    public final int getSelectedScope() {
        return selectedScope.get();
    }

    public final void setSelectedScope(int index) {
        selectedScope.set(index);
    }

    /**
     * Replaces the magnifying glass, e.g., with a back button or the logo of the app. On Android the back arrow is
     * shown instead while the search is active.
     * <p>
     * Similar to leadingIcon in Compose. UISearchBar in UIKit has no such icon, so on iOS this works the same way as on
     * Android.
     */
    public final ObjectProperty<Node> leadingProperty() {
        return leading;
    }

    public final Node getLeading() {
        return leading.get();
    }

    public final void setLeading(Node value) {
        leading.set(value);
    }

    /**
     * Nodes at the end of the field after the clear button, such as a microphone or an avatar (30 dp in Compose)
     */
    public final ObservableList<Node> getActions() {
        return actions;
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new SearchBarSkin(this);
    }

    private final TextField editor = new TextField();
    private final BooleanProperty expanded = new BooleanPropertyBase() {
        @Override
        protected void invalidated() {
            pseudoClassStateChanged(EXPANDED, get());
        }

        @Override
        public Object getBean() {
            return SearchBar.this;
        }

        @Override
        public String getName() {
            return "expanded";
        }
    };
    private final ObjectProperty<Node> results = new SimpleObjectProperty<>(this, "results");
    private final ObjectProperty<Node> leading = new SimpleObjectProperty<>(this, "leading");
    private final ObservableList<Node> actions = FXCollections.observableArrayList();
    private final ObservableList<String> scopes = FXCollections.observableArrayList();
    private final IntegerProperty selectedScope = new SimpleIntegerProperty(this, "selectedScope");

    static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");

}

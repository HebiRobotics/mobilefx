package us.hebi.mobilefx.controls;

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
 * SearchBar as UISearchController with the UISearchBar of iOS 27 and Compose Material 3's SearchBar with its
 * ExpandedFullScreenSearchBar: a field for a search query with a magnifying-glass icon in front and a clear button
 * behind the text, which expands into a search view over the {@link MobileRoot} while the search is active.
 * The app reacts to the text, to Enter, the keyboard's Search key, through the editor's
 * action, and to {@link #expandedProperty()} going back to false. The style class floating gives the field an opaque
 * fill and the elevated card's shadow, for a bar over a map, a video or a picture, as Google Maps' search pill.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SearchBar extends Control {

    public SearchBar() {
        getStyleClass().add("search-bar");
        setFocusTraversable(false);
        // focus only on a tap, a field that gets disabled would hand its focus and the keyboard to it
        editor.setFocusTraversable(false);
        editor.getStyleClass().add(TextRole.BODY.getStyleClass());
        editor.setPromptText(Strings.get("search.prompt"));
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
     * Whether the search is active, as Compose's SearchBarState and UISearchController's isActive: the field
     * takes the focus and moves into the search view, which the bar gives back when it goes false. A tap on the
     * field and typing into it set it, back, Escape, a navigation and on Android the back arrow clear it, iOS's
     * cancel button also clears the text. Without a {@link MobileRoot} above, the bar stays where it is.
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
     * The results or suggestions below the field while the search is active, Compose's content of the expanded
     * search bar, on iOS UISearchController's results controller, which shows once there is text. Null for none,
     * e.g. an app that filters its page in place.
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
     * The titles of UISearchBar's scope bar: a segmented control below the field while the search is active on iOS,
     * as UISearchController shows it, and a row of single-choice filter chips above the results on Android, where
     * Material has no scope bar. Shown from two titles on, as UIKit's.
     */
    public final ObservableList<String> getScopes() {
        return scopes;
    }

    /**
     * The index of the selected scope, 0 by default as UISearchBar's selectedScopeButtonIndex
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
     * In place of the magnifying glass, Compose's leadingIcon, e.g. a back button or the app's logo. UISearchBar has
     * none, so on iOS it is a borrowed idiom; on Android Compose's back arrow takes its place while the search is active.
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
     * Inside the field's end after the clear button, e.g. a microphone or Compose's 30 dp avatar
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

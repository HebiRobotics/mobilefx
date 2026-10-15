package us.hebi.mobile.ui.controls;

import javafx.beans.property.StringProperty;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.TextField;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * A text field for a search query with a magnifying-glass icon in front and a clear button behind the
 * text, UISearchBar's field with Cancel beside it while it has the focus on iOS, Material 3's search bar
 * on Android ({@link SearchBarSkin}). The app reacts to the text, or to Enter through the editor's
 * action.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class SearchBar extends Control {

    public SearchBar() {
        getStyleClass().add("search-bar");
        setFocusTraversable(false);
        editor.getStyleClass().add(TextRole.BODY.styleClass());
        editor.setPromptText("Search");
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

    @Override
    protected Skin<?> createDefaultSkin() {
        return new SearchBarSkin(this);
    }

    private final TextField editor = new TextField();

}

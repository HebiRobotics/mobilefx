package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The field ("field") holds the magnifying-glass icon ("search-icon"), the editor and the clear button
 * ("clear"), which shows while there is text. Beside the field sits a Cancel button ("cancel") that
 * clears the text and gives up the focus. It is as wide as its max width allows, which the themes open under
 * :focus-within on iOS and keep at zero on Android.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SearchBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class SearchBarSkin extends SkinBase<SearchBar> {

    public SearchBarSkin(SearchBar control) {
        super(control);
        var editor = control.getEditor();
        var icon = Icons.SEARCH.create();
        icon.getStyleClass().add("search-icon");
        clear.getStyleClass().add("clear");
        clear.setAccessibleText("Clear text");
        clear.visibleProperty().bind(editor.textProperty().isNotEmpty());
        clear.managedProperty().bind(clear.visibleProperty());
        HBox.setHgrow(editor, Priority.ALWAYS);
        field.getStyleClass().add("field");
        field.getChildren().addAll(icon, editor, clear);
        cancel.getStyleClass().addAll("cancel", "flat");
        cancel.setFocusTraversable(false);
        cancel.setOnAction(event -> {
            editor.clear();
            // to the nearest ancestor that takes it, a node may forward or ignore a focus request
            var scene = control.getScene();
            for (Node node = control.getParent(); scene != null && node != null && scene.getFocusOwner() == editor;
                 node = node.getParent()) {
                node.requestFocus();
            }
        });
        getChildren().addAll(field, cancel);
    }

    @Override
    public void dispose() {
        clear.managedProperty().unbind();
        clear.visibleProperty().unbind();
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + field.minWidth(-1) + cancelWidth() + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + field.prefWidth(-1) + cancelWidth() + rightInset;
    }

    // without the 44 pt min height of the closed Cancel button
    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + Math.max(field.prefHeight(-1), cancelWidth() > 0 ? cancel.prefHeight(-1) : 0) + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double cancelWidth = snapSizeX(cancelWidth());
        double fieldWidth = Math.max(0, width - cancelWidth);
        double fieldHeight = snapSizeY(Math.min(height, field.prefHeight(fieldWidth)));
        field.resizeRelocate(x, snapPositionY(y + (height - fieldHeight) / 2), fieldWidth, fieldHeight);
        double cancelHeight = snapSizeY(Math.min(height, cancel.prefHeight(-1)));
        cancel.resizeRelocate(x + fieldWidth, snapPositionY(y + (height - cancelHeight) / 2), cancelWidth, cancelHeight);
    }

    // its pref width up to the max width that the theme sets and moves
    private double cancelWidth() {
        return Math.max(0, Math.min(cancel.prefWidth(-1), cancel.maxWidth(-1)));
    }

    private final HBox field = new HBox();
    private final IconButton clear = new IconButton(Icons.CLOSE, () -> {
        getSkinnable().getEditor().clear();
        getSkinnable().getEditor().requestFocus();
    });
    private final Button cancel = new Button("Cancel");

}

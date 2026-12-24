package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Shows the row ("search-row") with the field ("field") and the cancel button ("cancel") beside it. The cancel button
 * is the one of UISearchBar in iOS 27, a round button labeled Close that clears the text and ends the search. It is as
 * wide as its max width allows. On iOS the theme opens the width with :expanded on the row, and on Android it stays at
 * zero.
 * <p>
 * The field contains the leading icon ("leading"), the editor, the clear button ("clear"), and the actions of the app
 * ("trailing"). The clear button is only shown while there is text. The leading icon is the magnifying glass
 * ("search-icon") or the leading node of the app. On Android the back arrow of Compose ("back") replaces it while the
 * search is active.
 * <p>
 * While the search is active the row moves into the {@link SearchView}, and the bar keeps its size. On iOS this only
 * happens for the search of a {@link TopAppBar}, like with UISearchController. A bar in the content of a page works
 * like an inline UISearchBar in UIKit, where the cancel button opens and nothing moves.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SearchBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class SearchBarSkin extends MotionSkin<SearchBar> {

    public SearchBarSkin(SearchBar control) {
        super(control);
        var editor = control.getEditor();
        icon.getStyleClass().add("search-icon");
        back.getStyleClass().add("back");
        leading.getStyleClass().add("leading");
        clear.getStyleClass().add("clear");
        clear.setAccessibleText(Messages.get("search.clear"));
        Nodes.bindShown(clear, editor.textProperty().isNotEmpty());
        trailing.getStyleClass().add("trailing");
        Bindings.bindContent(trailing.getChildren(), control.getActions());
        // hidden without actions, so there is no spacing after the clear button
        Nodes.bindShown(trailing, Bindings.isNotEmpty(trailing.getChildren()));
        HBox.setHgrow(editor, Priority.ALWAYS);
        field.getStyleClass().add("field");
        Skins.cacheWhileEffect(field);
        field.getChildren().addAll(leading, editor, clear, trailing);
        cancel.setIcon(Icons.CLOSE);
        cancel.getStyleClass().add("cancel");
        cancel.setAccessibleText(Messages.get("icon.close"));
        cancel.setOnAction(event -> {
            editor.clear();
            // also needed without a search view, where the open cancel button is the only sign of the search
            dropFocus();
            control.setExpanded(false);
        });
        getChildren().add(row);
        control.leadingProperty().addListener(swapped);
        control.expandedProperty().addListener(expanded);
        control.sceneProperty().addListener(attached);
        motionProperty().addListener(attached);
        field.addEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        editor.textProperty().addListener(typed);
        updateLeading();
        updateSearchView();
    }

    @Override
    public void dispose() {
        var control = getSkinnable();
        control.leadingProperty().removeListener(swapped);
        control.expandedProperty().removeListener(expanded);
        control.sceneProperty().removeListener(attached);
        motionProperty().removeListener(attached);
        field.removeEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        control.getEditor().textProperty().removeListener(typed);
        if (view != null) {
            view.close();
            view = null;
        }
        Bindings.unbindContent(trailing.getChildren(), control.getActions());
        trailing.managedProperty().unbind();
        trailing.visibleProperty().unbind();
        clear.managedProperty().unbind();
        clear.visibleProperty().unbind();
        super.dispose();
    }

    // The row is in the search view while the search is active and the bar has a root to show the view on. On iOS this
    // is only the case for the search of an app bar.
    private void updateSearchView() {
        var control = getSkinnable();
        row.pseudoClassStateChanged(SearchBar.EXPANDED, control.isExpanded());
        boolean shows = control.isExpanded() && control.getScene() != null && MobileRoot.of(control) != null
                && (!getMotion().isIos() || isAppBarSearch(control));
        if (shows) {
            openSearchView();
        } else {
            closeSearchView();
        }
    }

    private void openSearchView() {
        if (view == null) {
            view = SearchView.show(this);
        }
    }

    private void closeSearchView() {
        if (view != null) {
            var leaving = view;
            view = null;
            leaving.close();
        }
    }

    // On Android the search is inside the app bar. On iOS it is next to the bar in the column of the page, below the
    // large title.
    private static boolean isAppBarSearch(SearchBar control) {
        for (Parent parent = control.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof TopAppBar bar && bar.getSearch() == control) {
                return true;
            }
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (child instanceof TopAppBar bar && bar.getSearch() == control) {
                    return true;
                }
            }
        }
        return false;
    }

    // the node of the app replaces the magnifying glass
    private void updateLeading() {
        var node = getSkinnable().getLeading();
        leading.getChildren().set(0, node != null ? node : icon);
    }

    private void onExpanded() {
        if (!getSkinnable().isExpanded()) {
            dropFocus();
        }
        updateSearchView();
    }

    // InputField in Compose expands on a click on the field, and on typing into it while it has the focus. The search
    // bar in UIKit expands with the focus from a tap. The focus alone is not enough, because JavaFX focuses the first
    // control of the scene when the window shows.
    private void onTapped(MouseEvent event) {
        var target = event.getTarget();
        if (event.isStillSincePress() && !isWithin(back, target) && !isWithin(getSkinnable().getLeading(), target)
                && !isWithin(clear, target) && !isWithin(trailing, target)) {
            getSkinnable().setExpanded(true);
        }
    }

    // Whether the click hit a part of the field that handles its own taps. For example, the tap on the back arrow has
    // already ended the search. False if the part is null.
    private static boolean isWithin(Node part, Object target) {
        for (Node node = target instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node == part) {
                return true;
            }
        }
        return false;
    }

    // only when the text grew, like InputField in Compose, so the search does not start when the app resets the query
    private void onTyped(String old, String now) {
        if (getSkinnable().getEditor().isFocused() && now.length() > (old == null ? 0 : old.length())) {
            getSkinnable().setExpanded(true);
        }
    }

    // moves the focus to the nearest ancestor of the bar that accepts it, because a node can forward or ignore the
    // request
    private void dropFocus() {
        var control = getSkinnable();
        var editor = control.getEditor();
        var scene = control.getScene();
        for (Node node = control.getParent(); scene != null && node != null && scene.getFocusOwner() == editor;
             node = node.getParent()) {
            node.requestFocus();
        }
    }

    Region getRow() {
        return row;
    }

    // moves the row from the search view back into the bar
    void returnRowToBar() {
        if (row.getParent() != getSkinnable()) {
            getChildren().add(row);
        }
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + row.minWidth(-1) + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + row.prefWidth(-1) + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // the same height while the row is in the search view, so the nodes below the bar stay in place
    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + row.prefHeight(-1) + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        if (row.getParent() == getSkinnable()) {
            row.resizeRelocate(x, y, width, height);
        }
    }

    // the field with the cancel button beside it
    static final class Row extends Region {

        Row(Region field, Region cancel) {
            this.field = field;
            this.cancel = cancel;
            getStyleClass().add("search-row");
            getChildren().addAll(field, cancel);
        }

        @Override
        protected double computeMinWidth(double height) {
            return snappedLeftInset() + field.minWidth(-1) + computeCancelWidth() + snappedRightInset();
        }

        @Override
        protected double computePrefWidth(double height) {
            return snappedLeftInset() + field.prefWidth(-1) + computeCancelWidth() + snappedRightInset();
        }

        // ignores the min height of 44 pt that the closed cancel button has
        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected double computePrefHeight(double width) {
            return snappedTopInset() + Math.max(computeFieldHeight(-1), computeCancelWidth() > 0 ? cancel.prefHeight(-1) : 0) + snappedBottomInset();
        }

        @Override
        protected double computeMaxHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected void layoutChildren() {
            double x = snappedLeftInset();
            double y = snappedTopInset();
            double width = getWidth() - x - snappedRightInset();
            double height = getHeight() - y - snappedBottomInset();
            double cancelWidth = snapSizeX(computeCancelWidth());
            double fieldWidth = Math.max(0, width - cancelWidth);
            double fieldHeight = snapSizeY(Math.min(height, computeFieldHeight(fieldWidth)));
            field.resizeRelocate(x, snapPositionY(y + (height - fieldHeight) / 2), fieldWidth, fieldHeight);
            double cancelHeight = snapSizeY(Math.min(height, cancel.prefHeight(-1)));
            cancel.resizeRelocate(x + fieldWidth, snapPositionY(y + (height - cancelHeight) / 2), cancelWidth, cancelHeight);
            // hides the closed button from touches, the focus, and screen readers
            cancel.setVisible(cancelWidth > 0);
        }

        // The theme sets the pref height on Android and the min height on iOS, where the capsule grows with the text.
        private double computeFieldHeight(double width) {
            return Math.max(field.minHeight(width), field.prefHeight(width));
        }

        // the pref width, limited by the max width that the theme sets and changes
        private double computeCancelWidth() {
            return Math.max(0, Math.min(cancel.prefWidth(-1), cancel.maxWidth(-1)));
        }

        private final Region field;
        private final Region cancel;

    }

    private final HBox field = new HBox();
    private final Node icon = Icons.SEARCH.create();
    private final IconButton back = new IconButton(Icons.ARROW_BACK, () -> getSkinnable().setExpanded(false));
    private final StackPane leading = new StackPane(icon, back);
    private final IconButton clear = new IconButton(Icons.CLOSE, () -> {
        getSkinnable().getEditor().clear();
        getSkinnable().getEditor().requestFocus();
    });
    private final HBox trailing = new HBox();
    private final IconButton cancel = new IconButton();
    private final Row row = new Row(field, cancel);
    private final InvalidationListener swapped = obs -> updateLeading();
    private final InvalidationListener expanded = obs -> onExpanded();
    private final InvalidationListener attached = obs -> updateSearchView();
    private final EventHandler<MouseEvent> tapped = this::onTapped;
    private final ChangeListener<String> typed = (obs, old, now) -> onTyped(old, now);
    private SearchView view;

}

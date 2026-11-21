package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.SkinBase;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The row ("search-row") holds the field ("field") and beside it UISearchBar's cancel button of iOS 27
 * ("cancel"), a round close button labeled Close that clears the text and ends the search. The field holds
 * the leading icon ("leading": the magnifying glass "search-icon" or the app's leading node in its place, on
 * Android while expanded Compose's back arrow "back"), the editor, the clear button ("clear"), which shows while
 * there is text, and the app's actions ("trailing"). The cancel button is as wide as its max width allows, which
 * the themes open under the row's :expanded on iOS and keep at zero on Android. While the search is active the row
 * moves into the {@link SearchView} and the bar keeps its place, on iOS only for a {@link TopAppBar}'s search, as
 * with UISearchController: a bar in a page's content is UIKit's inline UISearchBar, whose cancel button opens and
 * nothing moves.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SearchBar.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class SearchBarSkin extends SkinBase<SearchBar> {

    public SearchBarSkin(SearchBar control) {
        super(control);
        var editor = control.getEditor();
        icon.getStyleClass().add("search-icon");
        back.getStyleClass().add("back");
        leading.getStyleClass().add("leading");
        clear.getStyleClass().add("clear");
        clear.setAccessibleText(Strings.get("search.clear"));
        Nodes.bindShown(clear, editor.textProperty().isNotEmpty());
        trailing.getStyleClass().add("trailing");
        Bindings.bindContent(trailing.getChildren(), control.getActions());
        // no spacing after the clear button without the app's nodes
        Nodes.bindShown(trailing, Bindings.isNotEmpty(trailing.getChildren()));
        HBox.setHgrow(editor, Priority.ALWAYS);
        field.getStyleClass().add("field");
        Skins.cacheWhileEffect(field);
        field.getChildren().addAll(leading, editor, clear, trailing);
        cancel.setIcon(Icons.CLOSE);
        cancel.getStyleClass().add("cancel");
        cancel.setAccessibleText(Strings.get("icon.close"));
        cancel.setOnAction(event -> {
            editor.clear();
            // also without a view, where the search only shows as the open cancel button
            dropFocus();
            control.setExpanded(false);
        });
        getChildren().add(row);
        control.leadingProperty().addListener(swapped);
        control.expandedProperty().addListener(expanded);
        control.sceneProperty().addListener(attached);
        motion.addListener(attached);
        field.addEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        editor.textProperty().addListener(typed);
        swapLeading();
        apply();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        var control = getSkinnable();
        control.leadingProperty().removeListener(swapped);
        control.expandedProperty().removeListener(expanded);
        control.sceneProperty().removeListener(attached);
        motion.removeListener(attached);
        field.removeEventFilter(MouseEvent.MOUSE_CLICKED, tapped);
        control.getEditor().textProperty().removeListener(typed);
        if (view != null) {
            view.dismiss();
            view = null;
        }
        Bindings.unbindContent(trailing.getChildren(), control.getActions());
        trailing.managedProperty().unbind();
        trailing.visibleProperty().unbind();
        clear.managedProperty().unbind();
        clear.visibleProperty().unbind();
        super.dispose();
    }

    // The row in the search view while the search is active and the bar has a root to show it on, on iOS only
    // for an app bar's search
    private void apply() {
        var control = getSkinnable();
        row.pseudoClassStateChanged(SearchBar.EXPANDED, control.isExpanded());
        boolean shows = control.isExpanded() && control.getScene() != null && MobileRoot.of(control) != null
                && (motion.get() != Motion.Scheme.IOS || isAppBarSearch(control));
        if (shows && view == null) {
            view = SearchView.show(this);
        } else if (!shows && view != null) {
            var leaving = view;
            view = null;
            leaving.dismiss();
        }
    }

    // in the app bar on Android, on iOS in its page's column beside it under the large title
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

    // the app's node in the magnifying glass's place
    private void swapLeading() {
        var node = getSkinnable().getLeading();
        leading.getChildren().set(0, node != null ? node : icon);
    }

    private void onExpanded() {
        if (!getSkinnable().isExpanded()) {
            dropFocus();
        }
        apply();
    }

    // Compose's InputField expands on a click on the field and on typing into it while it has the focus, UIKit's
    // search bar with the focus that a tap gives it. Not on the focus alone, which JavaFX gives the scene's first
    // control when its window shows.
    private void onTapped(MouseEvent event) {
        var target = event.getTarget();
        if (event.isStillSincePress() && !within(back, target) && !within(getSkinnable().getLeading(), target)
                && !within(clear, target) && !within(trailing, target)) {
            getSkinnable().setExpanded(true);
        }
    }

    // the click that follows a tap on a button in the field, which does its own: the back arrow's ended the search;
    // a null part is none
    private static boolean within(Node part, Object target) {
        for (Node node = target instanceof Node hit ? hit : null; node != null; node = node.getParent()) {
            if (node == part) {
                return true;
            }
        }
        return false;
    }

    // only when the text grew, as Compose's InputField, not on the app's own reset of the query
    private void onTyped(String old, String now) {
        if (getSkinnable().getEditor().isFocused() && now.length() > (old == null ? 0 : old.length())) {
            getSkinnable().setExpanded(true);
        }
    }

    // to the nearest ancestor of the bar that takes it, a node may forward or ignore a focus request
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

    // the row back from the search view
    void takeBack() {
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

    // also while the row is in the search view, so nothing below the bar moves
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

    // The field and the cancel button beside it, which is as wide as the theme lets it
    static final class Row extends Region {

        Row(Region field, Region cancel) {
            this.field = field;
            this.cancel = cancel;
            getStyleClass().add("search-row");
            getChildren().addAll(field, cancel);
        }

        @Override
        protected double computeMinWidth(double height) {
            return snappedLeftInset() + field.minWidth(-1) + cancelWidth() + snappedRightInset();
        }

        @Override
        protected double computePrefWidth(double height) {
            return snappedLeftInset() + field.prefWidth(-1) + cancelWidth() + snappedRightInset();
        }

        // without the 44 pt min height of the closed cancel button
        @Override
        protected double computeMinHeight(double width) {
            return computePrefHeight(width);
        }

        @Override
        protected double computePrefHeight(double width) {
            return snappedTopInset() + Math.max(fieldHeight(-1), cancelWidth() > 0 ? cancel.prefHeight(-1) : 0) + snappedBottomInset();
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
            double cancelWidth = snapSizeX(cancelWidth());
            double fieldWidth = Math.max(0, width - cancelWidth);
            double fieldHeight = snapSizeY(Math.min(height, fieldHeight(fieldWidth)));
            field.resizeRelocate(x, snapPositionY(y + (height - fieldHeight) / 2), fieldWidth, fieldHeight);
            double cancelHeight = snapSizeY(Math.min(height, cancel.prefHeight(-1)));
            cancel.resizeRelocate(x + fieldWidth, snapPositionY(y + (height - cancelHeight) / 2), cancelWidth, cancelHeight);
            // closed, it is no button for a finger, the keyboard or a screen reader
            cancel.setVisible(cancelWidth > 0);
        }

        // the theme's height on Android, at least it on iOS, where the capsule grows with the text
        private double fieldHeight(double width) {
            return Math.max(field.minHeight(width), field.prefHeight(width));
        }

        // its pref width up to the max width that the theme sets and moves
        private double cancelWidth() {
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
    private final InvalidationListener swapped = obs -> swapLeading();
    private final InvalidationListener expanded = obs -> onExpanded();
    private final InvalidationListener attached = obs -> apply();
    private final EventHandler<MouseEvent> tapped = this::onTapped;
    private final ChangeListener<String> typed = (obs, old, now) -> onTyped(old, now);
    private SearchView view;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<SearchBar, Motion.Scheme> MOTION = Motion.styleMetaData(
            control -> control.getSkin() instanceof SearchBarSkin skin ? skin.motion : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

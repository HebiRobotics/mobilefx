package us.hebi.mobilefx.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.InvalidationListener;
import javafx.beans.property.StringProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ListGroup: an optional header over rows that sit inset from the sides with rounded outer corners, with the style
 * class list-group. On iOS it is UITableView's inset-grouped section. SwiftUI writes it as Section("Header") { rows }.
 * On Android it is Compose's segmented list items. The rows have the pseudo-classes first and last. A group that
 * follows no other group in its parent has the pseudo-class first. A page of groups has the style class grouped for the
 * grouped background. For a long list use a ListView of ListItems with the style class grouped.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
@DefaultProperty("rows")
public class ListGroup extends VBox {

    public ListGroup() {
        this(null);
    }

    public ListGroup(String header, Node... rows) {
        getStyleClass().add("list-group");
        this.rows.getStyleClass().add("rows");
        Nodes.bindShown(this.header, this.header.textProperty().isNotEmpty());
        footer.getStyleClass().addAll(TextRole.FOOTNOTE.getStyleClass(), "list-footer");
        footer.setWrapText(true);
        Nodes.bindShown(footer, footer.textProperty().isNotEmpty());
        getChildren().addAll(this.header, this.rows, footer);
        getRows().addListener((ListChangeListener<Node>) change -> {
            while (change.next()) {
                for (Node row : change.getRemoved()) {
                    row.pseudoClassStateChanged(FIRST, false);
                    row.pseudoClassStateChanged(LAST, false);
                }
            }
            var list = change.getList();
            for (int i = 0; i < list.size(); i++) {
                list.get(i).pseudoClassStateChanged(FIRST, i == 0);
                list.get(i).pseudoClassStateChanged(LAST, i == list.size() - 1);
            }
        });
        setHeader(header);
        getRows().addAll(rows);
        parentProperty().addListener((obs, old, parent) -> {
            if (old != null) {
                old.getChildrenUnmodifiable().removeListener(siblings);
            }
            if (parent != null) {
                parent.getChildrenUnmodifiable().addListener(siblings);
            }
            updatePositionStates();
        });
    }

    // the space above its header, which differs for a group after another group and for the first one
    private void updatePositionStates() {
        var siblings = getParent() == null ? null : getParent().getChildrenUnmodifiable();
        int index = siblings == null ? -1 : siblings.indexOf(this);
        pseudoClassStateChanged(FIRST, index <= 0 || !(siblings.get(index - 1) instanceof ListGroup));
    }

    /**
     * The rows, with the pseudo-classes first and last on the first and the last
     */
    public final ObservableList<Node> getRows() {
        return rows.getChildren();
    }

    /**
     * The text over the rows, none while null or empty
     */
    public final StringProperty headerProperty() {
        return header.textProperty();
    }

    public final String getHeader() {
        return header.getText();
    }

    public final void setHeader(String value) {
        header.setText(value);
    }

    /**
     * The muted text under the rows, as UITableView's section footer and the summary under a Compose preference
     * category. It wraps. None while null or empty
     */
    public final StringProperty footerProperty() {
        return footer.textProperty();
    }

    public final String getFooter() {
        return footer.getText();
    }

    public final void setFooter(String value) {
        footer.setText(value);
    }

    private final ListSection header = new ListSection();
    private final Label footer = new Label();
    private final VBox rows = new VBox();
    private final InvalidationListener siblings = obs -> updatePositionStates();

    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");

}

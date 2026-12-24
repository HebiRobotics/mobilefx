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
 * A group of rows with rounded outer corners and a margin at the sides (style class "list-group"). It has an optional
 * header above the rows and an optional footer below. For a long list, use a ListView of ListItems with the style class
 * grouped instead.
 * <p>
 * The first and the last row have the pseudo-classes first and last. The group has the pseudo-class first if there is
 * no other group right before it in the parent. The style class grouped on the page sets the grouped background.
 * <p>
 * Similar to an inset-grouped section of UITableView in UIKit, to Section("Header") { rows } in SwiftUI, and to the
 * segmented list items in Compose.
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

    // the space above the header is different for a group after another group and for the first group
    private void updatePositionStates() {
        var siblings = getParent() == null ? null : getParent().getChildrenUnmodifiable();
        int index = siblings == null ? -1 : siblings.indexOf(this);
        pseudoClassStateChanged(FIRST, index <= 0 || !(siblings.get(index - 1) instanceof ListGroup));
    }

    /**
     * The rows of the group. The first and the last row have the pseudo-classes first and last.
     */
    public final ObservableList<Node> getRows() {
        return rows.getChildren();
    }

    /**
     * The text above the rows. The header is hidden if the text is null or empty.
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
     * The muted text below the rows, which wraps. The footer is hidden if the text is null or empty. Similar to the
     * section footer of UITableView in UIKit and to the summary below a preference category in Compose.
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

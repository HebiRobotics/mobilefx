package us.hebi.mobile.ui.controls;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The header of a section of rows, UITableView's section header and the header of Compose's lists, with the
 * style class list-header. A sticky one pins at the top of a scrolling pane until the next one pushes it up. As an
 * item of a ListView its cell has the pseudo-class header and is no list item, so a tap on it selects nothing.
 *
 * @author Florian Enner
 * @since 17 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class ListSection extends Label {

    public ListSection() {
        this(null);
    }

    public ListSection(String text) {
        super(text);
        getStyleClass().add("list-header");
        sticky.addListener((obs, old, value) -> {
            if (value) {
                getStyleClass().add("sticky");
            } else {
                getStyleClass().remove("sticky");
            }
        });
        // as the cell takes it as its graphic, before the flow styles the cell
        parentProperty().addListener((obs, old, parent) -> {
            if (old instanceof ListCell<?>) {
                old.pseudoClassStateChanged(HEADER, false);
                old.setAccessibleRole(AccessibleRole.LIST_ITEM);
            }
            if (parent instanceof ListCell<?>) {
                parent.pseudoClassStateChanged(HEADER, true);
                parent.setAccessibleRole(AccessibleRole.TEXT);
            }
        });
    }

    /**
     * Pinned at the top of a scrolling pane while its rows scroll under it, also the style class sticky
     */
    public final BooleanProperty stickyProperty() {
        return sticky;
    }

    public final boolean isSticky() {
        return sticky.get();
    }

    public final void setSticky(boolean value) {
        sticky.set(value);
    }

    private final BooleanProperty sticky = new SimpleBooleanProperty(this, "sticky");

    private static final PseudoClass HEADER = PseudoClass.getPseudoClass("header");

}

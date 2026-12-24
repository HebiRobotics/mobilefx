package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Skin;
import javafx.scene.control.skin.LabelSkin;
import javafx.scene.layout.Pane;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The header of a section of rows, as UITableView's section header, with the style class list-header. Compose's lists
 * have the same header. A sticky one pins at the top of a scrolling pane until the next one pushes it up. As an item of
 * a ListView its cell has the pseudo-class header and is not a list item, so a tap on it selects nothing. After other
 * nodes of its pane it has the pseudo-class following, which iOS spaces as a header after rows. As the first node of
 * its pane it has the pseudo-class first, which iOS spaces as the first header under the bar.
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
            if (old instanceof Pane) {
                old.getChildrenUnmodifiable().removeListener(placed);
            }
            if (parent instanceof Pane) {
                parent.getChildrenUnmodifiable().addListener(placed);
            }
            updatePositionStates();
        });
    }

    /**
     * Pinned at the top of a scrolling pane while its rows scroll under it. Also sets the style class sticky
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

    /**
     * The node at the end of the header on the title's baseline, such as a tag, null for none. The title wraps or
     * truncates before it
     */
    public final ObjectProperty<Node> trailingProperty() {
        return trailing;
    }

    public final Node getTrailing() {
        return trailing.get();
    }

    public final void setTrailing(Node node) {
        trailing.set(node);
    }

    private final ObjectProperty<Node> trailing = new SimpleObjectProperty<>(this, "trailing");

    @Override
    protected Skin<?> createDefaultSkin() {
        return new TrailingSkin(this);
    }

    // Label's own skin with the trailing node after the title. It lays the title out in the width the node leaves
    private static class TrailingSkin extends LabelSkin {

        TrailingSkin(ListSection control) {
            super(control);
            registerChangeListener(control.trailingProperty(), obs -> {
                updateChildren();
                control.requestLayout();
            });
        }

        // the stock skin sets its text and graphic as the only children whenever either changes
        @Override
        protected void updateChildren() {
            super.updateChildren();
            if (getTrailing() != null) {
                getChildren().add(getTrailing());
            }
        }

        @Override
        protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            double width = super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
            return getTrailing() == null ? width : width + getGap() + snapSizeX(getTrailing().prefWidth(-1));
        }

        // a header with a trailing node spans its row, so the node sits at the row's end
        @Override
        protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            return getTrailing() == null ? super.computeMaxWidth(height, topInset, rightInset, bottomInset, leftInset) : Double.MAX_VALUE;
        }

        // a title that wraps does so in the width left of the trailing node
        @Override
        protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
            double left = getTrailing() == null || width == -1 ? width : width - getGap() - snapSizeX(getTrailing().prefWidth(-1));
            return super.computePrefHeight(left, topInset, rightInset, bottomInset, leftInset);
        }

        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            Node node = getTrailing();
            if (node == null) {
                super.layoutChildren(x, y, w, h);
                return;
            }
            double width = snapSizeX(node.prefWidth(-1));
            layoutLabelInArea(x, y, w - width - getGap(), h);
            node.resize(width, snapSizeY(node.prefHeight(width)));
            double baseline = y + h;
            for (Node child : getChildren()) {
                if (child != node && child instanceof Text text) {
                    baseline = text.getLayoutY() + text.getLayoutBounds().getMinY() + text.getBaselineOffset();
                }
            }
            node.relocate(x + w - width, snapPositionY(baseline - node.getBaselineOffset()));
        }

        private Node getTrailing() {
            return ((ListSection) getSkinnable()).getTrailing();
        }

        private double getGap() {
            return snapSpaceX(getSkinnable().getGraphicTextGap());
        }

    }

    private void updatePositionStates() {
        int index = getParent() instanceof Pane pane ? pane.getChildren().indexOf(this) : -1;
        pseudoClassStateChanged(FIRST, index == 0);
        pseudoClassStateChanged(FOLLOWING, index > 0);
    }

    private final InvalidationListener placed = obs -> updatePositionStates();

    private static final PseudoClass HEADER = PseudoClass.getPseudoClass("header");
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass FOLLOWING = PseudoClass.getPseudoClass("following");

}

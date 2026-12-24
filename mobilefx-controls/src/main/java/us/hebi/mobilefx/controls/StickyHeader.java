package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

import java.util.List;

/**
 * A copy of the last header that scrolled above the top of a pane or a list, with the style classes list-header and
 * sticky. It is pinned there until the next one pushes it up, as in UITableView's plain style and Compose's
 * stickyHeader. Grouped lists do not pin, so it is opt-in. Only the content's children and their children are
 * searched for headers, in their order, and a list's items.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class StickyHeader {

    StickyHeader() {
        pinned.setManaged(false);
        pinned.setVisible(false);
        pinned.setMouseTransparent(true);
        pinned.setFocusTraversable(false);
    }

    /**
     * The copy, a child of the pane's skin over the viewport
     */
    Label getNode() {
        return pinned;
    }

    /**
     * @param top [viewport px] of what shows of the content, such as above the viewport under a bar that scrolled away
     * @param radius [px] of the round corners there, 0 without
     */
    void update(Node content, Region viewport, double top, double radius) {
        Label header = null;
        double next = Double.NaN;
        if (content instanceof Parent parent) {
            search:
            for (var child : parent.getChildrenUnmodifiable()) {
                for (var node : child instanceof Parent inner && !isSticky(child)
                        ? inner.getChildrenUnmodifiable() : List.of(child)) {
                    if (!isSticky(node)) {
                        continue;
                    }
                    // by its band, below the air above a header that follows rows
                    double y = viewport.sceneToLocal(node.localToScene(0, ((Region) node).snappedTopInset())).getY();
                    // the scene's floats put one that is right at the top up to 1e-5 px above it
                    if (y >= top - 0.01) {
                        next = y;
                        break search;
                    }
                    header = (Label) node;
                }
            }
        }
        pin(header, header == null ? 0 : header.getHeight() - header.snappedTopInset(), viewport.getLayoutY() + next,
                viewport.getLayoutX(), viewport.getLayoutY() + top, viewport.getWidth(), radius);
    }

    /**
     * The same for a vertical list whose items are headers, shown as their cells' graphic as by the default cell. The
     * items give the header above the top, even once its row is no longer a cell. In a grouped list it is as wide as
     * the content of a row.
     */
    void update(List<?> items, ScrollingVirtualFlow<?> flow, boolean grouped) {
        Label header = null;
        double next = Double.NaN;
        double height = 0;
        double x = flow.getLayoutX();
        double width = ((Region) flow.getSheet().getParent()).getWidth();
        var first = flow.isVertical() && items != null ? flow.getFirstVisibleCell() : null;
        var last = flow.getLastVisibleCell();
        if (grouped && first != null) {
            x += flow.sceneToLocal(first.localToScene(first.snappedLeftInset(), 0)).getX();
            width = first.getWidth() - first.snappedLeftInset() - first.snappedRightInset();
        }
        if (first != null && last != null) {
            // by their rows, which the flow placed and sized before the rows lay out the headers
            for (int i = first.getIndex(); i <= last.getIndex() && i < items.size(); i++) {
                var row = flow.getVisibleCell(i);
                if (items.get(i) instanceof Label node && isSticky(node) && node.getParent() == row) {
                    // below the space above the first header of a grouped list
                    rowHeight = row.getHeight() - row.snappedTopInset() - row.snappedBottomInset();
                    double y = flow.sceneToLocal(row.localToScene(0, row.snappedTopInset())).getY();
                    if (y >= 0) {
                        next = y;
                        break;
                    }
                    header = node;
                    height = rowHeight;
                }
            }
            for (int i = Math.min(first.getIndex(), items.size()) - 1; header == null && i >= 0; i--) {
                if (items.get(i) instanceof Label node && isSticky(node)) {
                    header = node;
                    // as tall as the last one that was a row
                    height = rowHeight > 0 ? rowHeight : pinned.prefHeight(width);
                }
            }
        }
        pin(header, height, flow.getLayoutY() + next, x, flow.getLayoutY(), width, 0);
    }

    // at y, unless the next header at next pushes it up, in the skin's coordinates
    private void pin(Label header, double height, double next, double x, double y, double width, double radius) {
        pinned.setVisible(header != null);
        if (header == null) {
            return;
        }
        if (header != copied) {
            copied = header;
            pinned.getStyleClass().setAll(header.getStyleClass());
            pinned.getStyleClass().add("pinned");
        }
        pinned.setText(header.getText());
        // pushed up by the next header
        double pushed = Double.isNaN(next) ? 0 : Math.min(0, next - y - height);
        pinned.resizeRelocate(x, y + pushed, width, height);
        // the part pushed out by the next header would cover a bar above the list, and its text the outside of a round
        // corner, up to where the corner's curve is above the text's start
        double inside = Math.max(0, radius - pinned.snappedLeftInset());
        double corner = radius - Math.sqrt(radius * radius - inside * inside);
        clip.setY(corner - pushed);
        clip.setWidth(width);
        clip.setHeight(Math.max(0, height + pushed - corner));
        pinned.setClip(pushed < 0 ? clip : null);
    }

    private static boolean isSticky(Node node) {
        return node instanceof Label && node.isVisible()
                && node.getStyleClass().contains("list-header") && node.getStyleClass().contains("sticky");
    }

    private final Label pinned = new Label();
    private final Rectangle clip = new Rectangle();
    // the header that the copy shows
    private Label copied;
    // [px] of the last row of a list that was a header
    private double rowHeight;

}

package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

import java.util.List;

/**
 * A copy of the last header that scrolled above the top of a pane or a list, with the style classes list-header and
 * sticky. The copy stays pinned at the top until the next header pushes it up. Headers of grouped lists are not pinned
 * natively, so this is opt-in.
 * <p>
 * In a pane, only the children of the content and the children of those are searched for headers, in their order. In a
 * list, the items are searched.
 * <p>
 * Similar to the plain style of UITableView in UIKit and to stickyHeader in Compose.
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
     * The copy, which the skin of the pane adds above the viewport
     */
    Label getNode() {
        return pinned;
    }

    /**
     * Pins the header of a pane.
     *
     * @param top [viewport px] the top of the visible content. It is above the viewport if a bar has scrolled away.
     * @param radius [px] the radius of the round corners at the top, 0 for none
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
                    // the top of the band, without the space above a header that follows rows
                    double y = viewport.sceneToLocal(node.localToScene(0, ((Region) node).snappedTopInset())).getY();
                    // the scene uses floats, so a header right at the top can be up to 1e-5 px above it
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
     * Pins the header of a vertical list whose items are headers. The default cell shows them as its graphic.
     * <p>
     * The items determine the header above the top, so it is found even if its row no longer has a cell. In a grouped
     * list the copy is as wide as the content of a row.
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
            // uses the rows, because the flow has already placed and sized them while the headers are not laid out yet
            for (int i = first.getIndex(); i <= last.getIndex() && i < items.size(); i++) {
                var row = flow.getVisibleCell(i);
                if (items.get(i) instanceof Label node && isSticky(node) && node.getParent() == row) {
                    // without the space above the first header of a grouped list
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
                    // as tall as the last header that had a row
                    height = rowHeight > 0 ? rowHeight : pinned.prefHeight(width);
                }
            }
        }
        pin(header, height, flow.getLayoutY() + next, x, flow.getLayoutY(), width, 0);
    }

    // places the copy at y unless the next header pushes it up, in the coordinates of the skin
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
        // The part that the next header pushes out would cover a bar above the list. At a round corner the text would
        // show outside of the corner, so the clip starts where the curve reaches the start of the text.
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
    // [px] the height of the last list row that was a header
    private double rowHeight;

}

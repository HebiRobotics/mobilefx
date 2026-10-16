package us.hebi.mobile.ui.controls;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

import java.util.List;

/**
 * A copy of the last header with the style classes list-header and sticky that scrolled above the top of a
 * pane, pinned there until the next one pushes it up, as in UITableView's plain style and Compose's
 * stickyHeader. Grouped lists do not pin, so it is opt-in. Only the content's children and theirs are
 * searched for headers, in their order.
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
     * @param top [viewport px] of what shows of the content, e.g. above the viewport under a bar that scrolled away
     */
    void update(Node content, Region viewport, double top) {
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
                    double y = viewport.sceneToLocal(node.localToScene(0, 0)).getY();
                    if (y >= top) {
                        next = y;
                        break search;
                    }
                    header = (Label) node;
                }
            }
        }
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
        double height = header.getHeight();
        // pushed up by the next header
        double pushed = Double.isNaN(next) ? 0 : Math.min(0, next - top - height);
        pinned.resizeRelocate(viewport.getLayoutX(), viewport.getLayoutY() + top + pushed, viewport.getWidth(), height);
    }

    private static boolean isSticky(Node node) {
        return node instanceof Label && node.isVisible()
                && node.getStyleClass().contains("list-header") && node.getStyleClass().contains("sticky");
    }

    private final Label pinned = new Label();
    // the header that the copy shows
    private Label copied;

}

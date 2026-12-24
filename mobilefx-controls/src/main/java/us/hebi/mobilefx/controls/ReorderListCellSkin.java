package us.hebi.mobilefx.controls;

import javafx.scene.control.ListCell;
import javafx.scene.control.skin.ListCellSkin;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The stock skin of ListCell with a column for the grip ("reorder-grip" with "lines") at the trailing edge, like the
 * reorder control of UITableViewCell. The grip only takes up space while it is visible.
 * <p>
 * The themes use this skin for the rows of a reorderable list ({@link ListReorder}) and show the grip there. Public for
 * the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = ListCell.class, classes = {ReorderListCellSkin.class, ListCellSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ReorderListCellSkin<T> extends ListCellSkin<T> {

    public ReorderListCellSkin(ListCell<T> control) {
        super(control);
        column = new StackPane(lines);
        column.getStyleClass().add(ListReorder.GRIP);
        column.setManaged(false);
        lines.getStyleClass().add("lines");
        // Drags from the grip lift the row, so neither the scrollers nor the edge swipe back may take them.
        Scrolling.claimDrags(column);
        Drag.markDraggable(column);
        column.visibleProperty().addListener(obs -> control.requestLayout());
        getChildren().add(column);
    }

    @Override
    public void dispose() {
        getChildren().remove(column);
        super.dispose();
    }

    // the stock skin sets its text and graphic as the only children whenever one changes
    @Override
    protected void updateChildren() {
        super.updateChildren();
        if (column != null && !getChildren().contains(column)) {
            getChildren().add(column);
        }
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset) + getColumnWidth();
    }

    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double width = getColumnWidth();
        column.resizeRelocate(x + w - width, y, width, h);
        layoutLabelInArea(x, y, w - width, h);
    }

    private double getColumnWidth() {
        return column.isVisible() ? snapSizeX(column.prefWidth(-1)) : 0;
    }

    private final Region lines = new Region();
    // null while the constructor of the stock skin runs
    private final StackPane column;

}

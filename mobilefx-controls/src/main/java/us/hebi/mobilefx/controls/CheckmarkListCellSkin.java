package us.hebi.mobilefx.controls;

import javafx.scene.control.ListCell;
import javafx.scene.control.skin.ListCellSkin;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The stock skin of ListCell with a column for a check mark ("left-container" with "check") in front of the text, like
 * in the rows of a ContextMenu. The iOS theme uses it for the list of a ComboBox and shows the check mark of UIMenu on
 * the selected row. Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Reachable(condition = ListCell.class, classes = {CheckmarkListCellSkin.class, ListCellSkin.class}, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class CheckmarkListCellSkin<T> extends ListCellSkin<T> {

    public CheckmarkListCellSkin(ListCell<T> control) {
        super(control);
        column = new StackPane(check);
        column.getStyleClass().add("left-container");
        column.setManaged(false);
        column.setMouseTransparent(true);
        check.getStyleClass().add("check");
        getChildren().add(column);
    }

    @Override
    public void dispose() {
        getChildren().remove(column);
        super.dispose();
    }

    // the stock skin sets its text and graphic as the only children whenever either changes
    @Override
    protected void updateChildren() {
        super.updateChildren();
        if (column != null && !getChildren().contains(column)) {
            getChildren().add(column);
        }
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return super.computePrefWidth(height, topInset, rightInset, bottomInset, leftInset) + snapSizeX(column.prefWidth(-1));
    }

    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double width = snapSizeX(column.prefWidth(-1));
        column.resizeRelocate(x, y, width, h);
        layoutLabelInArea(x + width, y, w - width, h);
    }

    private final Region check = new Region();
    // null while the constructor of the stock skin runs
    private final StackPane column;

}

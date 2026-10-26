package us.hebi.mobile.ui.controls;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ListViewSkin;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ListView's own skin whose cells a finger scrolls like a Shell page ({@link Scrolling}), and a tap
 * selects its cell even when the finger moved a little. As a {@link Page}'s content its rows show on under a
 * bar that floats over its end and the last one scrolls clear of the bar. Its rows reorder by a grip once the list
 * is reorderable ({@link ListReorder}). An item that is a sticky {@link ListSection} pins at its top, as in a plain
 * UITableView and Compose's stickyHeader, and a tap on a header or its pinned copy selects nothing.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ListView.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingListViewSkin<T> extends ListViewSkin<T> {

    public ScrollingListViewSkin(ListView<T> control) {
        super(control);
        getVirtualFlow().setPannable(false);
        scrolling = Scrolling.install(flow());
        registerChangeListener(control.orientationProperty(), obs -> scrolling = Scrolling.install(flow()));
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        reorder = new ListReorder<>(control, getVirtualFlow(), getChildren(), this::scrolling);
        // over the rows
        getChildren().add(getChildren().indexOf(getVirtualFlow()) + 1, sticky.getNode());
        flow().setOnCellsMoved(() -> sticky.update(getSkinnable().getItems(), flow()));
        // after Scrolling's, so a drag from a header still scrolls
        flow().addEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        flow().addEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        scrolling.uninstall();
        reorder.dispose();
        flow().setOnCellsMoved(null);
        flow().removeEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        flow().removeEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
        super.dispose();
    }

    // UIScrollView's adjustedContentInset: the flow ends above the page's floating bar and shows its rows on under it
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.contentInset(getSkinnable()));
        flow().setEndInset(inset);
        super.layoutChildren(x, y, w, h - inset);
    }

    // A screen reader's choice of a row, on which a combo box's list closes as on ENTER in the stock skin
    @Override
    protected void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) {
            getSkinnable().fireEvent(new ActionEvent());
        } else {
            super.executeAccessibleAction(action, parameters);
        }
    }

    @Override
    protected VirtualFlow<ListCell<T>> createVirtualFlow() {
        return new ScrollingVirtualFlow<>();
    }

    Scrolling scrolling() {
        return scrolling;
    }

    ListReorder<T> reorder() {
        return reorder;
    }

    private ScrollingVirtualFlow<?> flow() {
        return (ScrollingVirtualFlow<?>) getVirtualFlow();
    }

    private void pressed(MouseEvent event) {
        pressX = event.getSceneX();
        pressY = event.getSceneY();
        jitter = cellAt(event) != null;
    }

    // the cell itself or its text, a control in it may take its own drags, e.g. a slider
    private ListCell<?> cellAt(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getSkinnable(); node = node.getParent()) {
            if (node instanceof ListCell<?> cell) {
                return cell;
            }
            if (node instanceof Control && !(node instanceof Label) || node.getProperties().get(Gestures.class) != null) {
                return null;
            }
        }
        return null;
    }

    // UITableView's headers and Compose's stickyHeader take no selection. CellBehaviorBase selects at the press, or at
    // a touch's release after the press it saw, and the release goes on to the page.
    private void headerTapped(MouseEvent event) {
        var pinned = sticky.getNode();
        if (pinned.isVisible() && pinned.contains(pinned.sceneToLocal(event.getSceneX(), event.getSceneY()))
                || cellAt(event) instanceof ListCell<?> cell && cell.getItem() instanceof ListSection) {
            event.consume();
        }
    }

    // CellBehaviorBase selects a touch on its release only when no drag came in between
    private void dragged(MouseEvent event) {
        jitter &= event.isSynthesized()
                && Math.abs(event.getSceneX() - pressX) <= Gestures.TOUCH_SLOP
                && Math.abs(event.getSceneY() - pressY) <= Gestures.TOUCH_SLOP;
        if (jitter) {
            event.consume();
        }
    }

    private final EventHandler<MouseEvent> onPress = this::pressed;
    private final EventHandler<MouseEvent> onDrag = this::dragged;
    private final EventHandler<MouseEvent> onHeader = this::headerTapped;
    private Scrolling scrolling;
    private final ListReorder<T> reorder;
    private final StickyHeader sticky = new StickyHeader();
    private double pressX;
    private double pressY;
    private boolean jitter;

}

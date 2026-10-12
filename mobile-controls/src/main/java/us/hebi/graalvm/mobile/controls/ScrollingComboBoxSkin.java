package us.hebi.graalvm.mobile.controls;

import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ComboBox's own skin whose list a finger can scroll and then pick from. The stock skin hides the
 * list on every release, so the end of a drag that scrolled it closed it. The row under a finger that
 * has not moved is {@link Gestures#ACTIVE}, as in {@link MenuDrag}, since a touch leaves :hover on the
 * row it lifted from.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ComboBox.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingComboBoxSkin<T> extends ComboBoxListViewSkin<T> {

    public ScrollingComboBoxSkin(ComboBox<T> control) {
        super(control);
        setHideOnClick(false);
        getPopupContent().addEventHandler(MouseEvent.MOUSE_PRESSED, onPressed);
        getPopupContent().addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getPopupContent().addEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        registerChangeListener(control.showingProperty(), obs -> activate(null));
    }

    @Override
    public void dispose() {
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_PRESSED, onPressed);
        getPopupContent().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getPopupContent().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        activate(null);
        super.dispose();
    }

    // a handler, so not a press that Scrolling's filter took to stop a fling
    private void pressed(MouseEvent event) {
        start = new Point2D(event.getSceneX(), event.getSceneY());
        activate(cellAt(event));
    }

    private void dragged(MouseEvent event) {
        if (start != null && start.distance(event.getSceneX(), event.getSceneY()) > Gestures.TOUCH_SLOP) {
            start = null;
            activate(null);
        }
    }

    // a handler, after the cell has selected a tap, and after Scrolling's filter has seen the drag
    private void released(MouseEvent event) {
        start = null;
        activate(null);
        var list = (ListView<?>) getPopupContent();
        if (list.getSkin() instanceof ScrollingListViewSkin<?> skin && skin.scrolling().scrolledSincePress() || isOnScrollBar(event)) {
            return;
        }
        getSkinnable().hide();
    }

    // JDK-8115969, as the stock skin's
    private boolean isOnScrollBar(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ScrollBar) {
                return true;
            }
        }
        return false;
    }

    private void activate(Node cell) {
        if (activeCell != null) {
            activeCell.pseudoClassStateChanged(Gestures.ACTIVE, false);
        }
        activeCell = cell;
        if (cell != null) {
            cell.pseudoClassStateChanged(Gestures.ACTIVE, true);
        }
    }

    private Node cellAt(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != getPopupContent(); node = node.getParent()) {
            if (node instanceof ListCell<?>) {
                return node;
            }
        }
        return null;
    }

    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private Point2D start;
    private Node activeCell;

}

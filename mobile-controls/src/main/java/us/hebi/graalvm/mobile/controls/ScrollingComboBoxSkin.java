package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.stage.PopupWindow;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * ComboBox's own skin whose list a finger can scroll and then pick from. The stock skin hides the
 * list on every release, so the end of a drag that scrolled it closed it. The row under a finger that
 * has not moved is {@link Gestures#ACTIVE}, as in {@link MenuDrag}, since a touch leaves :hover on the
 * row it lifted from. The list drops like {@link DropDownChoiceBoxSkin}'s menu, clear of the system bars,
 * and opens on the selected item.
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
        if (placed != null) {
            placed.xProperty().removeListener(onMoved);
            placed.yProperty().removeListener(onMoved);
            ((Region) getPopupContent()).heightProperty().removeListener(onMoved);
        }
        activate(null);
        super.dispose();
    }

    @Override
    public void show() {
        var list = (ListView<?>) getPopupContent();
        // before its first show, the list is in the combo's own scene
        if (list.getScene() != null && list.getScene().getWindow() instanceof PopupWindow popup && popup.isShowing()) {
            return;
        }
        super.show();
        if (list.getScene().getWindow() instanceof PopupWindow popup && popup != placed) {
            // the stock skin moves the list again at the box's next layout (reconfigurePopup), and on the phones
            // the list gets its full height only after the show
            placed = popup;
            popup.xProperty().addListener(onMoved);
            popup.yProperty().addListener(onMoved);
            list.heightProperty().addListener(onMoved);
        }
        place(list);
        revealSelected(list);
    }

    // Below the box where the list fits, else above where it fits, else on the side with more room and as tall
    // as that room, as DropDownChoiceBoxSkin's menu. The stock skin only fixes it to the screen, whose visual
    // bounds include the system bars on Android.
    private void place(ListView<?> list) {
        var box = getSkinnable().localToScreen(getSkinnable().getLayoutBounds());
        if (box == null || !(list.getScene().getWindow() instanceof PopupWindow popup)) {
            return;
        }
        placing = true;
        try {
            // the stock fix knows only the screen, which includes the system bars on Android
            popup.setAutoFix(false);
            // the stock reconfigurePopup fixes the min height to the pref height of a list it found shorter
            list.setMinHeight(Region.USE_COMPUTED_SIZE);
            list.setPrefHeight(Region.USE_COMPUTED_SIZE);
            double height = snapSizeY(Math.min(list.prefHeight(-1), list.maxHeight(-1)));
            var area = DropDownChoiceBoxSkin.area(getSkinnable(), box);
            double below = area.getMaxY() - box.getMaxY();
            double above = box.getMinY() - area.getMinY();
            boolean down = height <= below || height > above && below >= above;
            double room = Math.max(0, down ? below : above);
            if (height > room) {
                height = room;
                list.setMinHeight(height);
                list.setPrefHeight(height);
            }
            list.resize(list.getWidth(), height);
            list.layout();
            var shown = list.localToScreen(list.getLayoutBounds());
            double top = down ? box.getMaxY() : box.getMinY() - height;
            double left = Math.max(area.getMinX() + TextMenu.MARGIN, Math.min(shown.getMinX(), area.getMaxX() - TextMenu.MARGIN - shown.getWidth()));
            // both from where it was, setX also puts y back at the anchor, which a move inside the window's own
            // updateWindow (the stock reconfigurePopup) leaves at the stock skin's spot
            double x = popup.getX() + left - shown.getMinX();
            double y = popup.getY() + top - shown.getMinY();
            popup.setX(x);
            popup.setY(y);
        } finally {
            placing = false;
        }
    }

    // after the stock skin or a late size moved the list
    private void placeAgain() {
        if (!placing && placed != null && placed.isShowing()) {
            place((ListView<?>) getPopupContent());
        }
    }

    // The selected item in the middle of the list, as far as its rows go, as DropDownChoiceBoxSkin's menu. The
    // stock skin leaves the list where it was, at the top on the first show.
    private void revealSelected(ListView<?> list) {
        var selection = ((ComboBox<?>) getSkinnable()).getSelectionModel();
        int index = selection == null ? -1 : selection.getSelectedIndex();
        if (index < 0 || !(list.lookup(".virtual-flow") instanceof VirtualFlow<?> flow)) {
            return;
        }
        flow.scrollToTop(index);
        flow.layout();
        var cell = flow.getVisibleCell(index);
        if (cell != null) {
            flow.scrollPixels(-(flow.getHeight() - cell.getHeight()) / 2);
        }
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
    private final InvalidationListener onMoved = observable -> placeAgain();
    private PopupWindow placed;
    private boolean placing;
    private Point2D start;
    private Node activeCell;

}

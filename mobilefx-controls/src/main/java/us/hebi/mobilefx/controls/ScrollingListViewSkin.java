package us.hebi.mobilefx.controls;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.MapChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.skin.ListViewSkin;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.List;

/**
 * The skin of a ListView with finger scrolling like the page of a Shell ({@link FingerScroller}). It adds the following
 * to the stock skin:
 * <ul>
 * <li>A tap selects a cell even if the finger moved a little.</li>
 * <li>As the content of a {@link Page}, the rows also show under a bar that floats over the end, and the last row
 * scrolls clear of the bar.</li>
 * <li>The rows of a reorderable list have a grip to move them ({@link ListReorder}).</li>
 * <li>An item that is a sticky {@link ListSection} pins at the top of the list, as in a plain UITableView in UIKit and
 * with stickyHeader in Compose. A tap on a header or on the pinned copy selects nothing.</li>
 * <li>With {@link Scrolling#setStackFromEnd stackFromEnd}, the rows stack from the end, like in a chat.</li>
 * <li>A header above the rows, such as a large title, collapses before the rows scroll.</li>
 * <li>With the style class grouped, each {@link ListItem} looks like a row of a {@link ListGroup}.</li>
 * </ul>
 * Public for the stylesheet, not API.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = ListView.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class ScrollingListViewSkin<T> extends ListViewSkin<T> {

    public ScrollingListViewSkin(ListView<T> control) {
        super(control);
        getVirtualFlow().setPannable(false);
        installScrolling();
        registerChangeListener(control.orientationProperty(), obs -> installScrolling());
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        reorder = new ListReorder<>(control, getVirtualFlow(), getChildren(), this::getScroller);
        // above the rows
        getChildren().add(getChildren().indexOf(getVirtualFlow()) + 1, sticky.getNode());
        getFlow().setOnCellsMoved(() -> {
            sticky.update(getSkinnable().getItems(), getFlow(), getSkinnable().getStyleClass().contains(Styles.GROUPED));
            Scrolling.onRowsMoved(getSkinnable(), getFlow());
        });
        // after the filter of FingerScroller, so a drag from a header still scrolls
        getFlow().addEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        getFlow().addEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
        getFlow().addEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        control.getProperties().addListener(onProperties);
        registerChangeListener(control.itemsProperty(), obs -> {
            listenToItems(control.getItems());
            Scrolling.onItemsReplaced(control);
        });
        listenToItems(control.getItems());
        getFlow().setOnUserScroll(this::onUserScrolled);
        getFlow().setOnAtEndChanged(() -> Scrolling.getOrCreateAtEndProperty(control).set(getFlow().isAtEnd()));
    }

    /**
     * Called after a finger, a fling, or a wheel moved the rows. It is not called when the app or the layout of the
     * list moved them. Similar to scrollViewDidScroll of UIScrollViewDelegate in UIKit while isDragging or
     * isDecelerating.
     */
    final ObjectProperty<EventHandler<ActionEvent>> onUserScrollProperty() {
        return onUserScroll;
    }

    final EventHandler<ActionEvent> getOnUserScroll() {
        return onUserScroll.get();
    }

    final void setOnUserScroll(EventHandler<ActionEvent> value) {
        onUserScroll.set(value);
    }

    // The old skin removes the pseudo-class from the list in its dispose, so it has to be set after that
    @Override
    public void install() {
        super.install();
        onStackFromEndChanged();
        Scrolling.getOrCreateAtEndProperty(getSkinnable()).set(getFlow().isAtEnd());
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        if (getSkinnable().getProperties().get(Scrolling.PULL_DOWN) instanceof FingerScroller.PullHandler pull) {
            scrolling.removePullHandler(pull);
        }
        scrolling.uninstall();
        reorder.dispose();
        getFlow().setOnCellsMoved(null);
        getFlow().setOnUserScroll(null);
        getFlow().setOnAtEndChanged(null);
        getFlow().removeEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        getFlow().removeEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
        getFlow().removeEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        setHeader(null);
        listenToItems(null);
        getSkinnable().getProperties().removeListener(onProperties);
        getSkinnable().pseudoClassStateChanged(STACK_FROM_END, false);
        super.dispose();
    }

    // Same as adjustedContentInset of UIScrollView. The flow ends above the floating bar of the page and shows more
    // rows under the bar. It starts below the header, which moves up by the collapsed height.
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.getScrollerInset(getSkinnable()));
        getFlow().setEndInset(inset);
        double above = 0;
        if (header != null) {
            double height = header.prefHeight(w);
            collapse = computeCollapse(Math.min(collapse, height), height, w, h - inset);
            header.resizeRelocate(x, y - collapse, w, height);
            headerClip.setY(collapse);
            headerClip.setWidth(w);
            headerClip.setHeight(height - collapse);
            above = Math.min(h - inset, height - collapse);
        }
        jumpedTo = -1;
        laidOutRows = getRowCount();
        super.layoutChildren(x, y + above, w, h - inset - above);
    }

    // [px] the collapsed height of the header after the app scrolled to a row or removed rows. The large title in UIKit
    // follows the content offset the same way. A finger can leave the header collapsed above rows that are at the top,
    // or above a short list.
    private double computeCollapse(double collapse, double height, double width, double room) {
        int rows = getRowCount();
        if (jumpedTo == 0) {
            return 0;
        }
        boolean scrolled = jumpedTo > 0 && getFlow().getPosition() > 0;
        if (!scrolled && rows >= laidOutRows) {
            return collapse;
        }
        // the rows are as high as they will be at the width they get
        getFlow().resize(width, getFlow().getHeight());
        double most = Math.max(0, height + getFlow().computeRowsLength(rows, room) - room);
        return Math.min(scrolled ? height : collapse, most);
    }

    // the heights of the rows depend on the style of the platform, so they are measured for the first layout
    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        int rows = Scrolling.getVisibleRowCount(getSkinnable());
        if (rows > 0 && getSkinnable().getOrientation() == Orientation.VERTICAL) {
            return topInset + getFlow().computeRowsLength(rows) + bottomInset;
        }
        return super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // A screen reader selected a row. This closes the list of a combo box, the same as ENTER in the stock skin.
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
        return new ScrollingVirtualFlow<>() {
            private boolean grouped;

            @Override
            public void scrollTo(int index) {
                super.scrollTo(index);
                onJumpTo(index);
            }

            @Override
            public void scrollToTop(int index) {
                super.scrollToTop(index);
                onJumpTo(index);
                // the viewport gets longer when the header collapses, so this keeps the row at the top
                if (header != null && index > 0 && !Scrolling.isStackFromEnd(getSkinnable())) {
                    keepRow(index, 0);
                }
            }

            @Override
            protected void layoutChildren() {
                boolean wasGrouped = grouped;
                grouped = getSkinnable().getStyleClass().contains(Styles.GROUPED);
                if (wasGrouped && !grouped) {
                    ((Group) getSheet()).getChildren().forEach(cell -> {
                        cell.pseudoClassStateChanged(FIRST, false);
                        cell.pseudoClassStateChanged(FOLLOWING, false);
                        cell.pseudoClassStateChanged(LAST, false);
                    });
                }
                super.layoutChildren();
            }

            @Override
            protected void setCellIndex(ListCell<T> cell, int index) {
                updatePositionStates(cell, index);
                super.setCellIndex(cell, index);
            }
        };
    }

    FingerScroller getScroller() {
        return scrolling;
    }

    /**
     * The node above the rows that collapses first as they scroll, such as a large title
     */
    void setHeader(Node header) {
        if (this.header == header) {
            return;
        }
        if (this.header != null) {
            getChildren().remove(this.header);
            this.header.setClip(null);
        }
        this.header = header;
        collapse = 0;
        if (header != null) {
            header.setClip(headerClip);
            getChildren().add(getChildren().indexOf(getVirtualFlow()) + 1, header);
        }
        scrolling.setHeader(header);
        getSkinnable().requestLayout();
    }

    private void onJumpTo(int index) {
        scrolling.stopSnap();
        jumpedTo = Math.max(0, index);
        getSkinnable().requestLayout();
    }

    Node getHeader() {
        return header;
    }

    // [px] how much of the header is scrolled away, see FlowTarget in FingerScroller
    double getCollapse() {
        return collapse;
    }

    void setCollapse(double collapse) {
        collapse = Math.max(0, Math.min(getHeaderLength(), collapse));
        if (this.collapse != collapse) {
            this.collapse = collapse;
            getSkinnable().requestLayout();
        }
    }

    // as laid out
    double getHeaderLength() {
        return header == null ? 0 : header.getLayoutBounds().getHeight();
    }

    ListReorder<T> getReorder() {
        return reorder;
    }

    // -mobile-motion, from the theme
    Motion.Style getMotion() {
        return getFlow().getMotion();
    }

    // Sets the pseudo-classes first and last on the first and last row of a grouped list, as in a ListGroup. This has
    // to happen before the flow styles a placed cell. The rows after a ListSection form a separate group. The cells of
    // other lists do not change.
    private void updatePositionStates(ListCell<T> cell, int index) {
        var list = getSkinnable();
        if (!list.getStyleClass().contains(Styles.GROUPED)) {
            return;
        }
        int count = getRowCount();
        boolean filled = index >= 0 && index < count;
        boolean row = filled && !isHeader(index);
        boolean following = row && index > 0 && isHeader(index - 1);
        cell.pseudoClassStateChanged(FIRST, filled && index == 0 || following);
        cell.pseudoClassStateChanged(FOLLOWING, following);
        cell.pseudoClassStateChanged(LAST, row && (index == count - 1 || isHeader(index + 1)));
    }

    // the number of items. getItemCount of the stock skin is outdated until the layout of the skin.
    private int getRowCount() {
        var items = getSkinnable().getItems();
        return items == null ? 0 : items.size();
    }

    private boolean isHeader(int index) {
        return getSkinnable().getItems().get(index) instanceof ListSection;
    }

    ScrollingVirtualFlow<?> getFlow() {
        return (ScrollingVirtualFlow<?>) getVirtualFlow();
    }

    // includes the PullToRefresh of the list, also after the orientation changed
    private void installScrolling() {
        scrolling = FingerScroller.install(this);
        scrolling.setHeader(header);
        if (getSkinnable().getProperties().get(Scrolling.PULL_DOWN) instanceof FingerScroller.PullHandler pull) {
            scrolling.setPullHandler(pull);
        }
    }

    private void listenToItems(ObservableList<T> items) {
        if (watched != null) {
            watched.removeListener(onItems);
        }
        watched = items;
        if (items != null) {
            items.addListener(onItems);
        }
    }

    // The row at the top keeps its place and is followed through the change. The cells still show the state before the
    // change. Compose follows the row by its key in the same way (lazy/LazyListScrollPosition.kt:95 at androidx
    // 0fdef378). The stock skin keeps the index at the top, so a row added above would push the visible rows down. A
    // list that is scrolled to the top shows the new row, like UITableView.
    private void onItemsChanged(ListChangeListener.Change<? extends T> change) {
        boolean all = hasReplacedAllRows(change);
        int index = keepTopRow(change);
        // The check for the start of the list only starts over if the top row is gone. If a chat replaces all items to
        // add older rows above it, the next batch has to load even if the last one was too short to scroll away from
        // the start.
        if (all && index < 0) {
            Scrolling.onItemsReplaced(getSkinnable());
        }
    }

    // keeps the top row in place and returns the index after the change, or -1 if there is no row to follow
    private int keepTopRow(ListChangeListener.Change<? extends T> change) {
        var flow = getVirtualFlow();
        boolean stackFromEnd = Scrolling.isStackFromEnd(getSkinnable());
        if (stackFromEnd && getFlow().isAtEnd() || flow.getFirstVisibleCell() == null) {
            return -1;
        }
        ListCell<T> top = flow.getFirstVisibleCell();
        // A list that loads older rows at the start keeps the visible rows in place. Otherwise it would reach the start
        // again at once.
        if (!stackFromEnd && top.getIndex() == 0 && getStart(top) >= 0
                && getSkinnable().getProperties().get(Scrolling.START_REACHED) == null) {
            return -1;
        }
        while (top != null && getStart(top) + getLength(top) <= 0) {
            top = flow.getVisibleCell(top.getIndex() + 1);
        }
        if (top == null || top.isEmpty()) {
            return -1;
        }
        int index = findNewIndex(change, top.getIndex(), top.getItem());
        if (index >= 0 && index != top.getIndex()) {
            getFlow().keepRow(index, getStart(top));
        }
        return index;
    }

    // along the axis of the list, same as in the flow
    private double getStart(ListCell<T> cell) {
        return getSkinnable().getOrientation() == Orientation.VERTICAL ? cell.getLayoutY() : cell.getLayoutX();
    }

    private double getLength(ListCell<T> cell) {
        return getSkinnable().getOrientation() == Orientation.VERTICAL ? cell.getHeight() : cell.getWidth();
    }

    // whether the change replaced every row
    private static boolean hasReplacedAllRows(ListChangeListener.Change<?> change) {
        boolean all = change.next() && change.wasRemoved() && change.getAddedSize() == change.getList().size()
                && !change.next();
        change.reset();
        return all;
    }

    // the index of the row after the change, found by identity in the rows that replaced it, -1 if it was removed
    private static int findNewIndex(ListChangeListener.Change<?> change, int index, Object item) {
        while (change.next() && index >= 0) {
            if (change.getFrom() > index) {
                break;
            } else if (change.wasPermutated()) {
                index = index < change.getTo() ? change.getPermutation(index) : index;
            } else if (change.wasRemoved() && index < change.getFrom() + change.getRemovedSize()) {
                var added = change.getAddedSubList();
                int at = index - change.getFrom();
                at = at < added.size() && added.get(at) == item ? at : findByIdentity(added, item);
                index = at < 0 ? -1 : change.getFrom() + at;
            } else {
                index += change.getAddedSize() - change.getRemovedSize();
            }
        }
        return index;
    }

    // by identity, because an equal item is a different row
    private static int findByIdentity(List<?> rows, Object item) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) == item) {
                return i;
            }
        }
        return -1;
    }

    private void onPropertyChanged(MapChangeListener.Change<?, ?> change) {
        if (change.getKey() == Scrolling.STACK_FROM_END) {
            onStackFromEndChanged();
        } else if (change.getKey() == Scrolling.END_REACHED || change.getKey() == Scrolling.START_REACHED) {
            Scrolling.onRowsMoved(getSkinnable(), getFlow());
        } else if (change.getKey() == Scrolling.PULL_DOWN) {
            if (change.getValueRemoved() instanceof FingerScroller.PullHandler old) {
                scrolling.removePullHandler(old);
            }
            if (change.getValueAdded() instanceof FingerScroller.PullHandler pull) {
                scrolling.setPullHandler(pull);
            }
        }
    }

    private void onStackFromEndChanged() {
        boolean on = Scrolling.isStackFromEnd(getSkinnable());
        getFlow().setStackFromEnd(on);
        getSkinnable().pseudoClassStateChanged(STACK_FROM_END, on);
    }

    private void onUserScrolled() {
        var handler = getOnUserScroll();
        if (handler != null) {
            handler.handle(new ActionEvent(getSkinnable(), getSkinnable()));
        }
    }

    private void onMousePressed(MouseEvent event) {
        pressX = event.getSceneX();
        pressY = event.getSceneY();
        jitter = findCellAt(event) != null;
    }

    // The cell under the event, but only for the cell or a text in it. A control in the cell may handle drags itself,
    // such as a slider.
    private ListCell<?> findCellAt(MouseEvent event) {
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

    // A tap on a header does not select it, like in UITableView and for stickyHeader in Compose. CellBehaviorBase
    // selects at the press, or for a touch at the release if it saw the press. The release still goes to the page.
    private void onHeaderTapped(MouseEvent event) {
        var pinned = sticky.getNode();
        if (pinned.isVisible() && pinned.contains(pinned.sceneToLocal(event.getSceneX(), event.getSceneY()))
                || findCellAt(event) instanceof ListCell<?> cell && cell.getItem() instanceof ListSection) {
            event.consume();
        }
    }

    // ListViewBehavior focuses the list at a press. This would take the focus and the keyboard from a text field, such
    // as the message field of a chat below the list. The lists in UIKit and Compose keep both during a touch. The press
    // ends at the flow, after the cell behavior saw it, so the row still selects when the finger lifts.
    private void keepTextFocus(MouseEvent event) {
        var scene = getSkinnable().getScene();
        if (event.isSynthesized() && scene != null && scene.getFocusOwner() instanceof TextInputControl) {
            event.consume();
        }
    }

    // CellBehaviorBase selects a touch on its release only when no drag came in between
    private void onMouseDragged(MouseEvent event) {
        jitter &= event.isSynthesized()
                && Math.abs(event.getSceneX() - pressX) <= Gestures.TOUCH_SLOP
                && Math.abs(event.getSceneY() - pressY) <= Gestures.TOUCH_SLOP;
        if (jitter) {
            event.consume();
        }
    }

    private static final PseudoClass STACK_FROM_END = PseudoClass.getPseudoClass("stack-from-end");
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass FOLLOWING = PseudoClass.getPseudoClass("following");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private final EventHandler<MouseEvent> onPress = this::onMousePressed;
    private final EventHandler<MouseEvent> onDrag = this::onMouseDragged;
    private final EventHandler<MouseEvent> onHeader = this::onHeaderTapped;
    private final EventHandler<MouseEvent> onTextPress = this::keepTextFocus;
    private final ListChangeListener<T> onItems = this::onItemsChanged;
    private final MapChangeListener<Object, Object> onProperties = this::onPropertyChanged;
    private final ObjectProperty<EventHandler<ActionEvent>> onUserScroll = new SimpleObjectProperty<>(this, "onUserScroll");
    private ObservableList<T> watched;
    private FingerScroller scrolling;
    private final ListReorder<T> reorder;
    private final StickyHeader sticky = new StickyHeader();
    private final Rectangle headerClip = new Rectangle();
    private Node header;
    private double collapse;
    // the row the app scrolled to since the last layout, -1 for none
    private int jumpedTo = -1;
    private int laidOutRows;
    private double pressX;
    private double pressY;
    private boolean jitter;

}

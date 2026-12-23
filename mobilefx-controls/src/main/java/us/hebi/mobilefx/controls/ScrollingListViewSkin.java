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
 * ListView's own skin, whose cells a finger scrolls like a Shell page ({@link Scrolling}). A tap selects its cell even
 * when the finger moved a little. As a {@link Page}'s content its rows show on under a bar that floats over its end,
 * and the last one scrolls clear of the bar. Its rows reorder by a grip once the list is reorderable
 * ({@link ListReorder}). An item that is a sticky {@link ListSection} pins at the list's top, as in a plain
 * UITableView. Compose has stickyHeader for it. A tap on a header or its pinned copy selects nothing. With
 * {@link Scrolling#setStackFromEnd stackFromEnd} its rows stack from the end like a chat's. A header above the rows,
 * such as a large title, collapses before they scroll. With the style class grouped, its {@link ListItem}s look like
 * the rows of a {@link ListGroup}. Public for the stylesheet, not API.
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
        reorder = new ListReorder<>(control, getVirtualFlow(), getChildren(), this::scrolling);
        // over the rows
        getChildren().add(getChildren().indexOf(getVirtualFlow()) + 1, sticky.getNode());
        flow().setOnCellsMoved(() -> {
            sticky.update(getSkinnable().getItems(), flow(), getSkinnable().getStyleClass().contains(Styles.GROUPED));
            Scrolling.rowsMoved(getSkinnable(), flow());
        });
        // after Scrolling's, so a drag from a header still scrolls
        flow().addEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        flow().addEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
        flow().addEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        control.getProperties().addListener(onProperties);
        registerChangeListener(control.itemsProperty(), obs -> {
            watchItems(control.getItems());
            Scrolling.itemsReplaced(control);
        });
        watchItems(control.getItems());
        flow().setOnUserScroll(this::userScrolled);
        flow().setOnAtEnd(() -> Scrolling.atEnd(control).set(flow().isAtEnd()));
    }

    /**
     * Called after the user moved the rows by a finger, its fling, or a wheel, as UIScrollViewDelegate's
     * scrollViewDidScroll while isDragging or isDecelerating. Not after the app or the list's own layout moved them.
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

    // after the old skin's dispose, which took the pseudo-class off the list
    @Override
    public void install() {
        super.install();
        stackFromEndChanged();
        Scrolling.atEnd(getSkinnable()).set(flow().isAtEnd());
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        if (getSkinnable().getProperties().get(Scrolling.PULL_DOWN) instanceof Scrolling.Pull pull) {
            scrolling.removePull(pull);
        }
        scrolling.uninstall();
        reorder.dispose();
        flow().setOnCellsMoved(null);
        flow().setOnUserScroll(null);
        flow().setOnAtEnd(null);
        flow().removeEventFilter(MouseEvent.MOUSE_PRESSED, onHeader);
        flow().removeEventFilter(MouseEvent.MOUSE_CLICKED, onHeader);
        flow().removeEventHandler(MouseEvent.MOUSE_PRESSED, onTextPress);
        setHeader(null);
        watchItems(null);
        getSkinnable().getProperties().removeListener(onProperties);
        getSkinnable().pseudoClassStateChanged(STACK_FROM_END, false);
        super.dispose();
    }

    // UIScrollView's adjustedContentInset. The flow ends above the page's floating bar and shows its rows on under it.
    // It starts below the header. The header moves up by its collapse.
    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        double inset = Math.min(h, Page.contentInset(getSkinnable()));
        flow().setEndInset(inset);
        double above = 0;
        if (header != null) {
            double height = header.prefHeight(w);
            collapse = followRows(Math.min(collapse, height), height, w, h - inset);
            header.resizeRelocate(x, y - collapse, w, height);
            headerClip.setY(collapse);
            headerClip.setWidth(w);
            headerClip.setHeight(height - collapse);
            above = Math.min(h - inset, height - collapse);
        }
        jumpedTo = -1;
        laidOutRows = rowCount();
        super.layoutChildren(x, y + above, w, h - inset - above);
    }

    // [px] the header collapse after the app scrolled to a row or removed rows. UIKit's large title follows the content
    // offset the same way. A finger may leave the header collapsed over rows at their top or over a short list.
    private double followRows(double collapse, double height, double width, double room) {
        int rows = rowCount();
        if (jumpedTo == 0) {
            return 0;
        }
        boolean scrolled = jumpedTo > 0 && flow().getPosition() > 0;
        if (!scrolled && rows >= laidOutRows) {
            return collapse;
        }
        // the rows are as high as they will be at the width they get
        flow().resize(width, flow().getHeight());
        double most = Math.max(0, height + flow().rowsLength(rows, room) - room);
        return Math.min(scrolled ? height : collapse, most);
    }

    // the rows' own heights, which the platform's style sets, so the first layout has them
    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        int rows = Scrolling.getVisibleRowCount(getSkinnable());
        if (rows > 0 && getSkinnable().getOrientation() == Orientation.VERTICAL) {
            return topInset + flow().rowsLength(rows) + bottomInset;
        }
        return super.computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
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
        return new ScrollingVirtualFlow<>() {
            private boolean grouped;

            @Override
            public void scrollTo(int index) {
                super.scrollTo(index);
                jumped(index);
            }

            @Override
            public void scrollToTop(int index) {
                super.scrollToTop(index);
                jumped(index);
                // still at the top once the header's collapse made the viewport longer
                if (header != null && index > 0 && !Scrolling.isStackFromEnd(getSkinnable())) {
                    keep(index, 0);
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
                placeRow(cell, index);
                super.setCellIndex(cell, index);
            }
        };
    }

    Scrolling scrolling() {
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

    private void jumped(int index) {
        scrolling.stopSettling();
        jumpedTo = Math.max(0, index);
        getSkinnable().requestLayout();
    }

    Node getHeader() {
        return header;
    }

    // [px] of the header scrolled away, see Scrolling's FlowTarget
    double getCollapse() {
        return collapse;
    }

    void setCollapse(double collapse) {
        collapse = Math.max(0, Math.min(headerLength(), collapse));
        if (this.collapse != collapse) {
            this.collapse = collapse;
            getSkinnable().requestLayout();
        }
    }

    // as laid out
    double headerLength() {
        return header == null ? 0 : header.getLayoutBounds().getHeight();
    }

    ListReorder<T> reorder() {
        return reorder;
    }

    // -mobile-motion, from the theme
    Motion.Scheme getMotion() {
        return flow().getMotion();
    }

    // the pseudo-classes first and last on the first and last row of a grouped list, as in a ListGroup. They are set
    // before the flow styles a placed cell. The rows after a ListSection form a separate group. The cells of other
    // lists are left alone.
    private void placeRow(ListCell<T> cell, int index) {
        var list = getSkinnable();
        if (!list.getStyleClass().contains(Styles.GROUPED)) {
            return;
        }
        int count = rowCount();
        boolean filled = index >= 0 && index < count;
        boolean row = filled && !isHeader(index);
        boolean following = row && index > 0 && isHeader(index - 1);
        cell.pseudoClassStateChanged(FIRST, filled && index == 0 || following);
        cell.pseudoClassStateChanged(FOLLOWING, following);
        cell.pseudoClassStateChanged(LAST, row && (index == count - 1 || isHeader(index + 1)));
    }

    // the size of the items. The stock skin's getItemCount lags behind them until its layout.
    private int rowCount() {
        var items = getSkinnable().getItems();
        return items == null ? 0 : items.size();
    }

    private boolean isHeader(int index) {
        return getSkinnable().getItems().get(index) instanceof ListSection;
    }

    ScrollingVirtualFlow<?> flow() {
        return (ScrollingVirtualFlow<?>) getVirtualFlow();
    }

    // with the list's PullToRefresh, also after the orientation changed
    private void installScrolling() {
        scrolling = Scrolling.install(this);
        scrolling.setHeader(header);
        if (getSkinnable().getProperties().get(Scrolling.PULL_DOWN) instanceof Scrolling.Pull pull) {
            scrolling.onPullDown(pull);
        }
    }

    private void watchItems(ObservableList<T> items) {
        if (watched != null) {
            watched.removeListener(onItems);
        }
        watched = items;
        if (items != null) {
            items.addListener(onItems);
        }
    }

    // The row at the top, as the cells still show it, keeps its place and is followed through the change, as Compose
    // follows it by its key (lazy/LazyListScrollPosition.kt:95 at androidx 0fdef378). The stock skin keeps the index at
    // the top, so a row that comes in above would push the rows in view down. A list at its top shows the new row, as
    // UITableView's does.
    private void itemsChanged(ListChangeListener.Change<? extends T> change) {
        boolean all = replacedAll(change);
        int index = followTop(change);
        // Not for older rows that came in above the top row, as in a chat, or a short batch would stop the paging.
        if (all && index < 0) {
            Scrolling.itemsReplaced(getSkinnable());
        }
    }

    // the top row's index after the change, once kept in its place, -1 without one to follow
    private int followTop(ListChangeListener.Change<? extends T> change) {
        var flow = getVirtualFlow();
        boolean stackFromEnd = Scrolling.isStackFromEnd(getSkinnable());
        if (stackFromEnd && flow().isAtEnd() || flow.getFirstVisibleCell() == null) {
            return -1;
        }
        ListCell<T> top = flow.getFirstVisibleCell();
        // A list that loads older rows at its start keeps the rows in view, or it would reach the start again at once.
        if (!stackFromEnd && top.getIndex() == 0 && start(top) >= 0
                && getSkinnable().getProperties().get(Scrolling.START_REACHED) == null) {
            return -1;
        }
        while (top != null && start(top) + length(top) <= 0) {
            top = flow.getVisibleCell(top.getIndex() + 1);
        }
        if (top == null || top.isEmpty()) {
            return -1;
        }
        int index = movedIndex(change, top.getIndex(), top.getItem());
        if (index >= 0 && index != top.getIndex()) {
            flow().keep(index, start(top));
        }
        return index;
    }

    // along the list's axis, as the flow's
    private double start(ListCell<T> cell) {
        return getSkinnable().getOrientation() == Orientation.VERTICAL ? cell.getLayoutY() : cell.getLayoutX();
    }

    private double length(ListCell<T> cell) {
        return getSkinnable().getOrientation() == Orientation.VERTICAL ? cell.getHeight() : cell.getWidth();
    }

    // any change that replaced every row
    private static boolean replacedAll(ListChangeListener.Change<?> change) {
        boolean all = change.next() && change.wasRemoved() && change.getAddedSize() == change.getList().size()
                && !change.next();
        change.reset();
        return all;
    }

    // the row at index after the change, found by identity in the rows that replaced it, -1 once removed
    private static int movedIndex(ListChangeListener.Change<?> change, int index, Object item) {
        while (change.next() && index >= 0) {
            if (change.getFrom() > index) {
                break;
            } else if (change.wasPermutated()) {
                index = index < change.getTo() ? change.getPermutation(index) : index;
            } else if (change.wasRemoved() && index < change.getFrom() + change.getRemovedSize()) {
                var added = change.getAddedSubList();
                int at = index - change.getFrom();
                at = at < added.size() && added.get(at) == item ? at : sameIndex(added, item);
                index = at < 0 ? -1 : change.getFrom() + at;
            } else {
                index += change.getAddedSize() - change.getRemovedSize();
            }
        }
        return index;
    }

    // by identity, an equal item is another row
    private static int sameIndex(List<?> rows, Object item) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) == item) {
                return i;
            }
        }
        return -1;
    }

    private void propertyChanged(MapChangeListener.Change<?, ?> change) {
        if (change.getKey() == Scrolling.STACK_FROM_END) {
            stackFromEndChanged();
        } else if (change.getKey() == Scrolling.END_REACHED || change.getKey() == Scrolling.START_REACHED) {
            Scrolling.rowsMoved(getSkinnable(), flow());
        } else if (change.getKey() == Scrolling.PULL_DOWN) {
            if (change.getValueRemoved() instanceof Scrolling.Pull old) {
                scrolling.removePull(old);
            }
            if (change.getValueAdded() instanceof Scrolling.Pull pull) {
                scrolling.onPullDown(pull);
            }
        }
    }

    private void stackFromEndChanged() {
        boolean on = Scrolling.isStackFromEnd(getSkinnable());
        flow().setStackFromEnd(on);
        getSkinnable().pseudoClassStateChanged(STACK_FROM_END, on);
    }

    private void userScrolled() {
        var handler = getOnUserScroll();
        if (handler != null) {
            handler.handle(new ActionEvent(getSkinnable(), getSkinnable()));
        }
    }

    private void pressed(MouseEvent event) {
        pressX = event.getSceneX();
        pressY = event.getSceneY();
        jitter = cellAt(event) != null;
    }

    // the cell itself or its text, as a control in it may take its own drags, such as a slider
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

    // ListViewBehavior focuses the list at a press, which took the focus and the keyboard from a field, such as a
    // chat's composer under its messages. UIKit's and Compose's lists leave both under a touch. The press ends at the
    // flow, after the cell's behavior saw it, so the row still selects at the lift.
    private void keepTextFocus(MouseEvent event) {
        var scene = getSkinnable().getScene();
        if (event.isSynthesized() && scene != null && scene.getFocusOwner() instanceof TextInputControl) {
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

    private static final PseudoClass STACK_FROM_END = PseudoClass.getPseudoClass("stack-from-end");
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass FOLLOWING = PseudoClass.getPseudoClass("following");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private final EventHandler<MouseEvent> onPress = this::pressed;
    private final EventHandler<MouseEvent> onDrag = this::dragged;
    private final EventHandler<MouseEvent> onHeader = this::headerTapped;
    private final EventHandler<MouseEvent> onTextPress = this::keepTextFocus;
    private final ListChangeListener<T> onItems = this::itemsChanged;
    private final MapChangeListener<Object, Object> onProperties = this::propertyChanged;
    private final ObjectProperty<EventHandler<ActionEvent>> onUserScroll = new SimpleObjectProperty<>(this, "onUserScroll");
    private ObservableList<T> watched;
    private Scrolling scrolling;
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

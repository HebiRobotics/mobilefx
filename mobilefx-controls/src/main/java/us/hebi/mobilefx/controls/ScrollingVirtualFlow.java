package us.hebi.mobilefx.controls;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;

/**
 * A VirtualFlow that leaves the touch to {@link FingerScroller}. The scroller moves the flow by pixels. Past an edge,
 * it shifts or stretches the sheet of cells, depending on -mobile-motion of the flow. With an end inset, the flow also
 * shows rows below the viewport, such as under a bar that floats over the end.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class ScrollingVirtualFlow<T extends IndexedCell<?>> extends VirtualFlow<T> {

    ScrollingVirtualFlow() {
        // dragging a scroll bar on the desktop sets the position, which decides whether the end shows
        getVbar().addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> jumped = true);
        getHbar().addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> jumped = true);
        // onScroll in VirtualFlow scrolls along the axis when the wheel turns
        addEventFilter(ScrollEvent.SCROLL, event -> byUser = !event.isDirect()
                && (isVertical() ? event.getDeltaY() != 0 : event.getDeltaX() != 0 || event.getDeltaY() != 0));
    }

    // With INPUT_TOUCH, VirtualFlow hides its bar 1 s after a release and then refuses to scroll, which would stop a
    // fling.
    @Override
    public double scrollPixels(double delta) {
        var bar = isVertical() ? getVbar() : getHbar();
        if (!bar.isVisible() && overflows()) {
            bar.setVisible(true);
        }
        boolean user = byUser;
        byUser = false;
        var row = isUnmoved() ? findFirstFullRow() : null;
        int held = row == null ? -1 : row.getIndex();
        double heldStart = row == null ? 0 : getStart(row);
        double moved = super.scrollPixels(delta);
        if (held >= 0 && moved != 0) {
            correctRow(held, heldStart - moved);
        }
        if (stackFromEnd) {
            setAtEnd(endShows());
        }
        placedPosition = getPosition();
        onCellsMoved();
        if (user && moved != 0 && onUserScroll != null) {
            onUserScroll.run();
        }
        return moved;
    }

    /**
     * {@link #scrollPixels} for a finger or its fling
     */
    double scrollByUser(double delta) {
        byUser = true;
        return scrollPixels(delta);
    }

    /**
     * @param action runs after a finger, a fling, or a wheel moved the rows
     */
    void setOnUserScroll(Runnable action) {
        onUserScroll = action;
    }

    @Override
    public void scrollTo(int index) {
        kept = -1;
        super.scrollTo(index);
        clampPosition();
        jumped = true;
        jumpedTo = index;
    }

    @Override
    public void scrollToTop(int index) {
        kept = -1;
        scrollRowToTop(index);
        jumped = true;
        jumpedTo = index;
    }

    private void scrollRowToTop(int index) {
        super.scrollToTop(index);
        clampPosition();
    }

    // A jump to a row in the last viewport leaves the position above 1. The clamp in setValue of the position only
    // clamps the old value, and setPosition does not call it (jfx27u VirtualFlow.java:933-947). The invalidation of the
    // position then computes the offset back from it, which is a hair short for some fractional rows. The next layout
    // then starts a row early and ends at the top (43.7 px rows, 10 of them in 400 px).
    private void clampPosition() {
        if (getPosition() > 1) {
            setPosition(1);
        }
    }

    /**
     * @param stackFromEnd whether the rows sit at the end and stay there as rows come in, see
     *                     {@link Scrolling#setStackFromEnd}
     */
    void setStackFromEnd(boolean stackFromEnd) {
        if (this.stackFromEnd != stackFromEnd) {
            this.stackFromEnd = stackFromEnd;
            setAtEnd(true);
            requestLayout();
        }
    }

    /**
     * Whether the end is in view and stays there as rows are added, until a scroll leaves the end. Only used with
     * stackFromEnd.
     */
    boolean isAtEnd() {
        return atEnd;
    }

    /**
     * @param action runs after {@link #isAtEnd()} changed
     */
    void setOnAtEndChanged(Runnable action) {
        onAtEnd = action;
    }

    private void setAtEnd(boolean atEnd) {
        if (this.atEnd != atEnd) {
            this.atEnd = atEnd;
            if (onAtEnd != null) {
                onAtEnd.run();
            }
        }
    }

    /**
     * Keeps a row in place through the next layout, such as while rows are added above it
     *
     * @param index  of the row in the current items
     * @param offset [px] from the start of the flow to the start of the row
     */
    void keepRow(int index, double offset) {
        kept = index;
        keptOffset = offset;
        requestLayout();
    }

    /**
     * @param action runs after a layout or a scroll moved the cells
     */
    void setOnCellsMoved(Runnable action) {
        onCellsMoved = action;
    }

    private void onCellsMoved() {
        if (onCellsMoved != null) {
            onCellsMoved.run();
        }
    }

    /**
     * @param endInset [px] height below the viewport of a vertical flow where the next rows still show
     */
    void setEndInset(double endInset) {
        if (this.endInset != endInset) {
            this.endInset = endInset;
            requestLayout();
        }
    }

    @Override
    protected void layoutChildren() {
        boolean keep = !(stackFromEnd && atEnd) && kept >= 0 && kept < getCellCount();
        if (keep) {
            scrollRowToTop(kept);
        }
        var row = keep || jumped || stackFromEnd && atEnd || !isUnmoved() ? null : findFirstFullRow();
        int held = row == null ? -1 : row.getIndex();
        double heldStart = row == null ? 0 : getStart(row);
        super.layoutChildren();
        if (keep) {
            scrollRowTo(kept, keptOffset);
        } else if (stackFromEnd && jumped && (jumpedTo < 0 || jumpedTo < getCellCount() - 1)) {
            setAtEnd(endShows());
        } else if (stackFromEnd && (atEnd || jumped)) {
            // also for a jump to the last row. VirtualFlow places the row from estimates, so it may end below the
            // viewport.
            scrollLastRowToEnd();
        } else if (held >= 0) {
            correctRow(held, heldStart);
        }
        kept = -1;
        jumped = false;
        jumpedTo = -1;
        placedPosition = getPosition();
        placedCount = getCellCount();
        placedWidth = getWidth();
        placedHeight = getHeight();
        if (stackFromEnd) {
            moveShortRowsToEnd();
        }
        if (endInset > 0 || clip != null) {
            showBelowViewport();
        }
        onCellsMoved();
    }

    // In UITableView and LazyColumn the rows are as wide as the list. VirtualFlow widens all rows to the widest pref,
    // so a long subtitle would push a trailing time or badge out of view. The height is snapped the same way the cell
    // snaps the row height. Otherwise the next cell would cover the last line of the row, where an iOS row draws the
    // divider.
    @Override
    protected void resizeCell(T cell) {
        if (cell == null || !isVertical()) {
            super.resizeCell(cell);
            return;
        }
        double width = getRowWidth();
        double height = getFixedCellSize() > 0 ? getFixedCellSize()
                : snapSizeY(Math.max(cell.minHeight(width), Math.min(cell.prefHeight(width), cell.maxHeight(width))));
        cell.resize(width, height);
    }

    // [px] length of the first rows, also before a layout. Each row is measured like VirtualFlow measures a row without
    // a cell in view.
    double computeRowsLength(int rows) {
        return computeRowsLength(rows, Double.MAX_VALUE);
    }

    // [px] the same, but measured only until the rows are longer than the limit
    double computeRowsLength(int rows, double limit) {
        double length = 0;
        for (int i = 0; i < rows && length <= limit; i++) {
            T cell = getCell(i);
            length += getLength(cell);
            if (cell.getParent() != getSheet()) {
                cell.updateIndex(-1);
            }
        }
        return length;
    }

    // Same as the viewport breadth of VirtualFlow: the width without a scroll bar that takes room beside the rows. With
    // touch, the bar takes no room.
    private double getRowWidth() {
        var bar = getVbar();
        return getWidth() - (bar.isVisible() && !TOUCH ? snapSizeX(bar.prefWidth(-1)) : 0);
    }

    // VirtualFlow keeps cells only for the viewport and clips at the end of it. The rows after the last cell therefore
    // use the additional cells in this class.
    private void showBelowViewport() {
        var container = getSheet().getParent();
        if (clip == null) {
            clip = new Rectangle();
            container.setClip(clip);
        }
        double room = isVertical() ? endInset : 0;
        var bounds = container.getLayoutBounds();
        clip.setWidth(bounds.getWidth());
        clip.setHeight(bounds.getHeight() + room);

        var sheet = ((Group) getSheet()).getChildren();
        var last = getLastVisibleCell();
        int used = 0;
        if (room > 0 && last != null) {
            double y = getStart(last) + getLength(last);
            for (int index = last.getIndex() + 1; index < getCellCount() && y < getViewportLength() + room; index++) {
                if (used == below.size()) {
                    below.add(getCellFactory().call(this));
                }
                T cell = below.get(used++);
                if (cell.getParent() == null) {
                    sheet.add(cell);
                }
                setCellIndex(cell, index);
                resizeCell(cell);
                cell.relocate(last.getLayoutX(), y);
                cell.setVisible(true);
                y += cell.getHeight();
            }
        }
        for (int i = used; i < below.size(); i++) {
            T cell = below.get(i);
            cell.updateIndex(-1);
            cell.setVisible(false);
        }
    }

    // moves the row back to the offset that it had before the rows above it changed
    private void scrollRowTo(int index, double offset) {
        var cell = getVisibleCell(index);
        if (cell != null) {
            scrollPixels(getStart(cell) - offset);
        }
    }

    // Whether the rows are where the last layout or scroll left them. Otherwise the rows were moved by the app, a drag
    // of the scroll bar, or a resize.
    private boolean isUnmoved() {
        return getPosition() == placedPosition && getCellCount() == placedCount
                && getWidth() == placedWidth && getHeight() == placedHeight;
    }

    // The first row that starts in view, as LazyColumn keeps its first visible item. A row added above it by a scroll
    // may grow in the next layout. This must not push the rows below down.
    private T findFirstFullRow() {
        var row = getFirstVisibleCell();
        while (row != null && getStart(row) < 0 && getVisibleCell(row.getIndex() + 1) != null) {
            row = getVisibleCell(row.getIndex() + 1);
        }
        return row;
    }

    // Moves the row to where a layout or scroll should have left it. VirtualFlow places the rows from estimates of the
    // rows that it has not measured yet, which moved the rows by a few px on the first pass through rows of different
    // heights.
    private void correctRow(int index, double start) {
        // A scroll by the error measures more rows, so it can place them wrong again, but by less. A scroll by only a
        // px or two may not move them at all.
        for (int i = 0; i < 3; i++) {
            var cell = getVisibleCell(index);
            if (cell == null || Math.abs(getStart(cell) - start) < 1 || super.scrollPixels(getStart(cell) - start) == 0) {
                break;
            }
        }
        var cell = getVisibleCell(index);
        if (cell != null && Math.abs(getStart(cell) - start) >= 1) {
            double shift = start - getStart(cell);
            for (var row = getFirstVisibleCell(); row != null; row = getVisibleCell(row.getIndex() + 1)) {
                if (isVertical()) {
                    row.setLayoutY(row.getLayoutY() + shift);
                } else {
                    row.setLayoutX(row.getLayoutX() + shift);
                }
            }
        }
        // avoid a gap above the first row
        var first = getFirstVisibleCell();
        if (first != null && first.getIndex() == 0 && getStart(first) > 0.5) {
            super.scrollPixels(getStart(first));
        }
    }

    // Moves the end of the last row to the end of the flow. VirtualFlow places a row that it jumps to from estimates of
    // the rows above. At position 1 it scrolls no further, although the last row may end below the flow. In this case
    // the last row first goes to the top. This jump is not clamped, because at position 1 the estimates would place the
    // row below again. The scroll back to the end of the row then takes the position back to 1 or below.
    private void scrollLastRowToEnd() {
        int last = getCellCount() - 1;
        // A flow without room shows no row, and the jump to the last one would ask for the next layout every time.
        if (last < 0 || getViewportLength() <= 0) {
            return;
        }
        var cell = getVisibleCell(last);
        // VirtualFlow adds the rows below as it scrolls, so this brings in a last row that is just below. It also works
        // where a jump to the row would place it below again from the same estimates.
        if (cell == null && scrollPixels(getViewportLength()) != 0) {
            cell = getVisibleCell(last);
        }
        double gap = cell == null ? 0 : getStart(cell) + getLength(cell) - getViewportLength();
        if (cell == null || gap > 0.5 && Math.abs(scrollPixels(gap) - gap) > 0.5) {
            super.scrollToTop(last);
            super.layoutChildren();
            cell = getVisibleCell(last);
            if (cell != null) {
                scrollPixels(getStart(cell) + getLength(cell) - getViewportLength());
            }
        } else if (gap < -0.5) {
            scrollPixels(gap);
        }
        setAtEnd(true);
    }

    // Moves rows that are shorter than the flow to the end, like LinearLayoutManager with stackFromEnd. The empty rows
    // that VirtualFlow adds to fill the rest are hidden.
    private void moveShortRowsToEnd() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null || first.getIndex() > 0 || last.getIndex() < getCellCount() - 1) {
            return;
        }
        double room = getViewportLength() - (getStart(last) + getLength(last));
        if (room < 0.5 || getStart(first) < 0) {
            return;
        }
        for (Node node : ((Group) getSheet()).getChildren()) {
            if (node instanceof IndexedCell<?> cell && cell.isVisible() && !below.contains(cell)) {
                if (cell.isEmpty()) {
                    cell.setVisible(false);
                } else if (isVertical()) {
                    cell.setLayoutY(cell.getLayoutY() + room);
                } else {
                    cell.setLayoutX(cell.getLayoutX() + room);
                }
            }
        }
    }

    // whether the last row ends in the viewport
    private boolean endShows() {
        var last = getLastVisibleCell();
        return last == null || last.getIndex() == getCellCount() - 1 && getStart(last) + getLength(last) <= getViewportLength() + 0.5;
    }

    boolean overflows() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return false;
        }
        return first.getIndex() > 0 || last.getIndex() < getCellCount() - 1
                || getStart(first) < 0 || getStart(last) + getLength(last) > getViewportLength();
    }

    /**
     * [px] scrolled from the top, estimated as if all cells had the average length of the visible cells
     */
    double getScrollOffset() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return 0;
        }
        double average = (getStart(last) + getLength(last) - getStart(first)) / (last.getIndex() - first.getIndex() + 1);
        return first.getIndex() * average - getStart(first);
    }

    /**
     * [px] from the end of the viewport to the end of the last row, estimated the same way as {@link #getScrollOffset}
     */
    double getDistanceToEnd() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return 0;
        }
        double average = (getStart(last) + getLength(last) - getStart(first)) / (last.getIndex() - first.getIndex() + 1);
        return (getCellCount() - 1 - last.getIndex()) * average + getStart(last) + getLength(last) - getViewportLength();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // -mobile-motion, from the theme
    Motion.Style getMotion() {
        return motion.get();
    }

    // the group of cells inside the clipped container
    Node getSheet() {
        if (sheet == null) {
            sheet = lookup(".sheet");
        }
        return sheet;
    }

    private double getStart(T cell) {
        return isVertical() ? cell.getLayoutY() : cell.getLayoutX();
    }

    private double getLength(T cell) {
        return isVertical() ? cell.getHeight() : cell.getWidth();
    }

    private Node sheet;
    // [px] see setEndInset
    private double endInset;
    // replaces the clip of the clipped container, taller by the inset
    private Rectangle clip;
    private final List<T> below = new ArrayList<>();
    private Runnable onCellsMoved;
    private Runnable onUserScroll;
    private Runnable onAtEnd;
    // whether the next scroll comes from the user, see scrollByUser
    private boolean byUser;
    private boolean stackFromEnd;
    // see isAtEnd
    private boolean atEnd = true;
    // whether the app scrolled to a row since the last layout, which decides whether the end shows
    private boolean jumped;
    // the row that the app scrolled to, -1 for a drag of the scroll bar
    private int jumpedTo = -1;
    // the row to keep in place, -1 for none, and the offset in px
    private int kept = -1;
    private double keptOffset;
    // where the last layout or scroll left the flow, see placed
    private double placedPosition = Double.NaN;
    private int placedCount = -1;
    private double placedWidth;
    private double placedHeight;
    private final StyleableObjectProperty<Motion.Style> motion = Motion.createStyleProperty(this, MOTION);

    private static final CssMetaData<ScrollingVirtualFlow<?>, Motion.Style> MOTION = Motion.createStyleMetaData(flow -> flow.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(VirtualFlow.getClassCssMetaData(),
            MOTION);
    private static final boolean TOUCH = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);

}

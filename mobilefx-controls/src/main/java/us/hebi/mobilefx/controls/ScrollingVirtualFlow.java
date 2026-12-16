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
 * A VirtualFlow that leaves the touch to {@link Scrolling}. Scrolling moves the flow by pixels and shifts or stretches
 * its sheet of cells past an edge, by the flow's -mobile-motion. With an inset at its end it keeps showing rows below
 * its viewport, such as under a bar that floats over that end.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class ScrollingVirtualFlow<T extends IndexedCell<?>> extends VirtualFlow<T> {

    ScrollingVirtualFlow() {
        // a drag of a desktop's bar sets the position, which decides whether the end shows
        getVbar().addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> jumped = true);
        getHbar().addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> jumped = true);
        // VirtualFlow's own onScroll scrolls by a wheel's turn along its axis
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
        var row = placed() ? heldRow() : null;
        int held = row == null ? -1 : row.getIndex();
        double heldStart = row == null ? 0 : start(row);
        double moved = super.scrollPixels(delta);
        if (held >= 0 && moved != 0) {
            holdAt(held, heldStart - moved);
        }
        if (stackFromEnd) {
            setAtEnd(endShows());
        }
        placedPosition = getPosition();
        cellsMoved();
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
     * @param action after a finger, its fling or a wheel moved the rows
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
        rowToTop(index);
        jumped = true;
        jumpedTo = index;
    }

    private void rowToTop(int index) {
        super.scrollToTop(index);
        clampPosition();
    }

    // A jump to a row in the last viewport leaves the position above 1. The position's clamp in setValue clamps the
    // old value, and setPosition does not call it (jfx27u VirtualFlow.java:933-947). Its invalidation takes the offset
    // back from that position, a hair short for some fractional rows. The next layout then starts a row early and ends
    // at the top (43.7 px rows, 10 of them in 400 px).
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
     * Whether the end shows and stays in view as rows come in, until a scroll leaves it. Only with stackFromEnd.
     */
    boolean isAtEnd() {
        return atEnd;
    }

    /**
     * @param action after {@link #isAtEnd()} changed
     */
    void setOnAtEnd(Runnable action) {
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
     * Keeps a row where it shows through the next layout, such as while rows come in above it
     *
     * @param index  of the row in the items as they are now
     * @param offset [px] of its start from the flow's
     */
    void keep(int index, double offset) {
        kept = index;
        keptOffset = offset;
        requestLayout();
    }

    /**
     * @param action after a layout or a scroll moved the cells
     */
    void setOnCellsMoved(Runnable action) {
        onCellsMoved = action;
    }

    private void cellsMoved() {
        if (onCellsMoved != null) {
            onCellsMoved.run();
        }
    }

    /**
     * @param endInset [px] below the viewport of a vertical flow where the rows that follow still show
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
            rowToTop(kept);
        }
        var row = keep || jumped || stackFromEnd && atEnd || !placed() ? null : heldRow();
        int held = row == null ? -1 : row.getIndex();
        double heldStart = row == null ? 0 : start(row);
        super.layoutChildren();
        if (keep) {
            keepAt(kept, keptOffset);
        } else if (stackFromEnd && jumped && (jumpedTo < 0 || jumpedTo < getCellCount() - 1)) {
            setAtEnd(endShows());
        } else if (stackFromEnd && (atEnd || jumped)) {
            // also a jump to the last row, which VirtualFlow places from its estimates and may leave ending below the
            // viewport
            toEnd();
        } else if (held >= 0) {
            holdAt(held, heldStart);
        }
        kept = -1;
        jumped = false;
        jumpedTo = -1;
        placedPosition = getPosition();
        placedCount = getCellCount();
        placedWidth = getWidth();
        placedHeight = getHeight();
        if (stackFromEnd) {
            sitAtEnd();
        }
        if (endInset > 0 || clip != null) {
            showBelowViewport();
        }
        cellsMoved();
    }

    // UITableView's and LazyColumn's rows are as wide as the list. VirtualFlow widens all rows to the widest pref, so a
    // long subtitle would push a trailing time or badge out of view. The height is snapped the same way the cell snaps
    // its row height. Otherwise the next cell would cover the last line of the row, where an iOS row draws its divider.
    @Override
    protected void resizeCell(T cell) {
        if (cell == null || !isVertical()) {
            super.resizeCell(cell);
            return;
        }
        double width = rowWidth();
        double height = getFixedCellSize() > 0 ? getFixedCellSize()
                : snapSizeY(Math.max(cell.minHeight(width), Math.min(cell.prefHeight(width), cell.maxHeight(width))));
        cell.resize(width, height);
    }

    // [px] the first rows, each measured as VirtualFlow measures a row without a cell in view, also before a layout
    double rowsLength(int rows) {
        return rowsLength(rows, Double.MAX_VALUE);
    }

    // [px] as above, measured only until the rows are longer than the limit
    double rowsLength(int rows, double limit) {
        double length = 0;
        for (int i = 0; i < rows && length <= limit; i++) {
            T cell = getCell(i);
            length += length(cell);
            if (cell.getParent() != getSheet()) {
                cell.updateIndex(-1);
            }
        }
        return length;
    }

    // VirtualFlow's viewport breadth: its width less a bar that takes room beside the rows. With touch no bar does.
    private double rowWidth() {
        var bar = getVbar();
        return getWidth() - (bar.isVisible() && !TOUCH ? snapSizeX(bar.prefWidth(-1)) : 0);
    }

    // VirtualFlow keeps cells only for its viewport and clips at its end. So the rows after its last one are this
    // flow's own cells.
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
            double y = start(last) + length(last);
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

    // the row at the offset, as it was before the rows above it changed
    private void keepAt(int index, double offset) {
        var cell = getVisibleCell(index);
        if (cell != null) {
            scrollPixels(start(cell) - offset);
        }
    }

    // whether the rows are where the last layout or scroll left them. Otherwise the app, a bar's drag, or a resize
    // moved them.
    private boolean placed() {
        return getPosition() == placedPosition && getCellCount() == placedCount
                && getWidth() == placedWidth && getHeight() == placedHeight;
    }

    // The first row that starts in view, as LazyColumn keeps its first visible item. A row added above it by a scroll
    // may grow in the next layout, which must not push the rows below down.
    private T heldRow() {
        var row = getFirstVisibleCell();
        while (row != null && start(row) < 0 && getVisibleCell(row.getIndex() + 1) != null) {
            row = getVisibleCell(row.getIndex() + 1);
        }
        return row;
    }

    // The row where a layout or scroll should have left it. VirtualFlow places the rows anew from its estimates of the
    // rows it has not measured yet. That moved them by a few px on the first pass through rows of different heights.
    private void holdAt(int index, double start) {
        // A scroll by the error measures more rows and so may place them anew again, by less. A px or two not at all.
        for (int i = 0; i < 3; i++) {
            var cell = getVisibleCell(index);
            if (cell == null || Math.abs(start(cell) - start) < 1 || super.scrollPixels(start(cell) - start) == 0) {
                break;
            }
        }
        var cell = getVisibleCell(index);
        if (cell != null && Math.abs(start(cell) - start) >= 1) {
            double shift = start - start(cell);
            for (var row = getFirstVisibleCell(); row != null; row = getVisibleCell(row.getIndex() + 1)) {
                if (isVertical()) {
                    row.setLayoutY(row.getLayoutY() + shift);
                } else {
                    row.setLayoutX(row.getLayoutX() + shift);
                }
            }
        }
        // and no gap above the first row
        var first = getFirstVisibleCell();
        if (first != null && first.getIndex() == 0 && start(first) > 0.5) {
            super.scrollPixels(start(first));
        }
    }

    // The last row's end on the flow's. VirtualFlow places a row it jumps to from estimates of the rows above. At
    // position 1 it scrolls no further, although the last row may end below it. So then the row goes to the top first,
    // unclamped, as at 1 the estimates would place it below again. The scroll back to its end then takes the position
    // back to 1 or below.
    private void toEnd() {
        int last = getCellCount() - 1;
        // A flow without room shows no row, and the jump to the last one would ask for the next layout every time.
        if (last < 0 || getViewportLength() <= 0) {
            return;
        }
        var cell = getVisibleCell(last);
        // VirtualFlow adds the rows below as it scrolls, so a last row just below comes in. This also works where a
        // jump to it would place it below again from the same estimates.
        if (cell == null && scrollPixels(getViewportLength()) != 0) {
            cell = getVisibleCell(last);
        }
        double gap = cell == null ? 0 : start(cell) + length(cell) - getViewportLength();
        if (cell == null || gap > 0.5 && Math.abs(scrollPixels(gap) - gap) > 0.5) {
            super.scrollToTop(last);
            super.layoutChildren();
            cell = getVisibleCell(last);
            if (cell != null) {
                scrollPixels(start(cell) + length(cell) - getViewportLength());
            }
        } else if (gap < -0.5) {
            scrollPixels(gap);
        }
        setAtEnd(true);
    }

    // Rows shorter than the flow sit at its end, as LinearLayoutManager's with stackFromEnd, without the empty rows
    // VirtualFlow fills the rest with
    private void sitAtEnd() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null || first.getIndex() > 0 || last.getIndex() < getCellCount() - 1) {
            return;
        }
        double room = getViewportLength() - (start(last) + length(last));
        if (room < 0.5 || start(first) < 0) {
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
        return last == null || last.getIndex() == getCellCount() - 1 && start(last) + length(last) <= getViewportLength() + 0.5;
    }

    boolean overflows() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return false;
        }
        return first.getIndex() > 0 || last.getIndex() < getCellCount() - 1
                || start(first) < 0 || start(last) + length(last) > getViewportLength();
    }

    /**
     * [px] scrolled from the top, estimated from the cells that show, as if all had their average length
     */
    double getScrolled() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return 0;
        }
        double average = (start(last) + length(last) - start(first)) / (last.getIndex() - first.getIndex() + 1);
        return first.getIndex() * average - start(first);
    }

    /**
     * [px] from the viewport's end to the last row's, estimated as {@link #getScrolled}
     */
    double getToEnd() {
        var first = getFirstVisibleCell();
        var last = getLastVisibleCell();
        if (first == null || last == null) {
            return 0;
        }
        double average = (start(last) + length(last) - start(first)) / (last.getIndex() - first.getIndex() + 1);
        return (getCellCount() - 1 - last.getIndex()) * average + start(last) + length(last) - getViewportLength();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // -mobile-motion, from the theme
    Motion.Scheme getMotion() {
        return motion.get();
    }

    // the group of cells inside the clipped container
    Node getSheet() {
        if (sheet == null) {
            sheet = lookup(".sheet");
        }
        return sheet;
    }

    private double start(T cell) {
        return isVertical() ? cell.getLayoutY() : cell.getLayoutX();
    }

    private double length(T cell) {
        return isVertical() ? cell.getHeight() : cell.getWidth();
    }

    private Node sheet;
    // [px] see setEndInset
    private double endInset;
    // in place of the clipped container's own, taller by the inset
    private Rectangle clip;
    private final List<T> below = new ArrayList<>();
    private Runnable onCellsMoved;
    private Runnable onUserScroll;
    private Runnable onAtEnd;
    // whether the next scroll is the user's, see scrollByUser
    private boolean byUser;
    private boolean stackFromEnd;
    // see isAtEnd
    private boolean atEnd = true;
    // whether the app scrolled to a row since the last layout, which decides whether the end shows
    private boolean jumped;
    // the row it scrolled to, -1 for a bar's drag
    private int jumpedTo = -1;
    // the row to keep where it shows, -1 for none, and [px] where
    private int kept = -1;
    private double keptOffset;
    // where the last layout or scroll left the flow, see placed
    private double placedPosition = Double.NaN;
    private int placedCount = -1;
    private double placedWidth;
    private double placedHeight;
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<ScrollingVirtualFlow<?>, Motion.Scheme> MOTION = Motion.styleMetaData(flow -> flow.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(VirtualFlow.getClassCssMetaData(),
            MOTION);
    private static final boolean TOUCH = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);

}

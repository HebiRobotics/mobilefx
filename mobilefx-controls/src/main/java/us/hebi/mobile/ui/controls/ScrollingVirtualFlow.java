package us.hebi.mobile.ui.controls;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A VirtualFlow that leaves the finger to {@link Scrolling}, which moves it by pixels and shifts or
 * stretches its sheet of cells past an edge, by the flow's -mobile-motion. With an inset at its end it goes on
 * showing rows below its viewport, e.g. under a bar that floats there.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
class ScrollingVirtualFlow<T extends IndexedCell<?>> extends VirtualFlow<T> {

    // with INPUT_TOUCH, VirtualFlow hides its bar 1 s after a release and then refuses to scroll, which would stop a fling
    @Override
    public double scrollPixels(double delta) {
        var bar = isVertical() ? getVbar() : getHbar();
        if (!bar.isVisible() && overflows()) {
            bar.setVisible(true);
        }
        double moved = super.scrollPixels(delta);
        cellsMoved();
        return moved;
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
        super.layoutChildren();
        if (endInset > 0 || clip != null) {
            showBelowViewport();
        }
        cellsMoved();
    }

    // UITableView's and LazyColumn's rows are as wide as the list, where VirtualFlow widens all to the widest pref, so a
    // long subtitle would push a trailing time or badge out of view
    @Override
    protected void resizeCell(T cell) {
        if (cell == null || !isVertical()) {
            super.resizeCell(cell);
            return;
        }
        double width = rowWidth();
        double height = getFixedCellSize() > 0 ? getFixedCellSize()
                : Math.max(cell.minHeight(width), Math.min(cell.prefHeight(width), cell.maxHeight(width)));
        cell.resize(width, height);
    }

    // VirtualFlow's viewport breadth: its width less a bar that takes room beside the rows, which none does with touch
    private double rowWidth() {
        var bar = getVbar();
        return getWidth() - (bar.isVisible() && !TOUCH ? snapSizeX(bar.prefWidth(-1)) : 0);
    }

    // VirtualFlow keeps cells for its viewport only and clips at its end, so the rows after its last one are cells of
    // this flow's own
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
     * [px] scrolled from the top, estimated from the cells that show as if all were as long on average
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
    private final StyleableObjectProperty<Motion.Scheme> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<ScrollingVirtualFlow<?>, Motion.Scheme> MOTION = Motion.styleMetaData(flow -> flow.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;
    private static final boolean TOUCH = Platform.isSupported(ConditionalFeature.INPUT_TOUCH);

    static {
        var list = new ArrayList<>(VirtualFlow.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

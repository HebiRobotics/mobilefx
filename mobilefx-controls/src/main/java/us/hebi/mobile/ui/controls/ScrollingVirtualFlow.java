package us.hebi.mobile.ui.controls;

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
        return super.scrollPixels(delta);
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

    /**
     * @param on whether the cells go by fractions of a pixel, while a finger or a fling moves them. Off puts them on
     *           whole ones again, which VirtualFlow's layout skips for a position it laid out
     *           already.
     */
    void setFractional(boolean on) {
        if (fractional == on) {
            return;
        }
        fractional = on;
        if (!on) {
            for (var cell : ((Group) getSheet()).getChildren()) {
                if (isVertical()) {
                    cell.setLayoutY(snapSpaceY(cell.getLayoutY()));
                } else {
                    cell.setLayoutX(snapSpaceX(cell.getLayoutX()));
                }
            }
        }
    }

    // VirtualFlow.positionCell places the cells with these
    @Override
    public double snapSpaceX(double value) {
        return fractional ? value : super.snapSpaceX(value);
    }

    @Override
    public double snapSpaceY(double value) {
        return fractional ? value : super.snapSpaceY(value);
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
    private boolean fractional;
    private final List<T> below = new ArrayList<>();
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<ScrollingVirtualFlow<?>, Motion.Style> MOTION = Motion.styleMetaData(flow -> flow.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(VirtualFlow.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

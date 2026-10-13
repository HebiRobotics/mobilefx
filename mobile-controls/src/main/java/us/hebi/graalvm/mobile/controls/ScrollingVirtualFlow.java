package us.hebi.graalvm.mobile.controls;

import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Node;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.skin.VirtualFlow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A VirtualFlow that leaves the finger to {@link Scrolling}, which moves it by pixels and shifts or
 * stretches its sheet of cells past an edge, by the flow's -mobile-motion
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
    private final StyleableObjectProperty<Motion.Style> motion = Motion.styleProperty(this, MOTION);

    private static final CssMetaData<ScrollingVirtualFlow<?>, Motion.Style> MOTION = Motion.styleMetaData(flow -> flow.motion);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(VirtualFlow.getClassCssMetaData());
        list.add(MOTION);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

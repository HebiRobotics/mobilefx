package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.SimpleStyleableIntegerProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableIntegerProperty;
import javafx.css.StyleableProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.control.SkinBase;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows the dots ("dot") of a {@link PageIndicator} in a row, with :selected on the dot of the current page. Each dot
 * is in a cell that is as wide as the distance between two dots. If there are more pages than -mobile-max-dots, only
 * that many dots show, and this window follows the current page as in UIPageControl. At an edge with more pages beyond
 * it, the last dot shrinks to -mobile-edge-dot-scale and the dot next to it to 3/4.
 * <p>
 * A tap on either side of the current dot moves by one page to that side. A finger that moves along the row moves by
 * one page for each cell, with a selection tick. The indicator is :scrubbing while the finger moves, which shows a
 * capsule like the one of UIPageControl.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = PageIndicator.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class PageIndicatorSkin extends SkinBase<PageIndicator> {

    public PageIndicatorSkin(PageIndicator control) {
        super(control);
        Scrolling.claimDrags(control, Orientation.HORIZONTAL);
        Drag.markDraggable(control);
        update();
        registerChangeListener(control.pageCountProperty(), obs -> update());
        registerChangeListener(control.selectedIndexProperty(), obs -> update());
        control.addEventFilter(MouseEvent.ANY, onMouse);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        getSkinnable().getProperties().remove(Scrolling.class);
        getSkinnable().getProperties().remove(Drag.class);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + dots.size() * getCellWidth() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + (dots.isEmpty() ? 0 : Skins.computeHeight(dots.get(0))) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    // centers the row
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double pitch = getCellWidth();
        double left = x + (width - dots.size() * pitch) / 2;
        for (int i = 0; i < dots.size(); i++) {
            var dot = dots.get(i);
            double dotHeight = Skins.computeHeight(dot);
            dot.resizeRelocate(snapPositionX(left + i * pitch), snapPositionY(y + (height - dotHeight) / 2), snapSizeX(pitch), snapSizeY(dotHeight));
        }
    }

    // Updates the window of pages that have a dot. It only moves as far as needed to keep the current page off the
    // shrunk dots at the edges.
    private void update() {
        var control = getSkinnable();
        int count = Math.max(0, control.getPageCount());
        int current = Math.max(0, Math.min(count - 1, control.getSelectedIndex()));
        int visible = Math.min(count, Math.max(1, maxDots.get()));
        if (count > visible) {
            int margin = Math.min(2, (visible - 1) / 2);
            first = Math.max(first, current + margin - visible + 1);
            first = Math.min(first, current - margin);
            first = Math.max(0, Math.min(count - visible, first));
        } else {
            first = 0;
        }
        while (dots.size() < visible) {
            var dot = new Region();
            dot.getStyleClass().add("dot");
            dot.setMouseTransparent(true);
            dots.add(dot);
        }
        while (dots.size() > visible) {
            dots.remove(dots.size() - 1);
        }
        for (int i = 0; i < visible; i++) {
            int page = first + i;
            var dot = dots.get(i);
            dot.pseudoClassStateChanged(SELECTED, page == current);
            double scale = Math.min(getEdgeScale(i, first > 0), getEdgeScale(visible - 1 - i, first + visible < count));
            dot.setScaleX(scale);
            dot.setScaleY(scale);
        }
        if (!getChildren().equals(dots)) {
            getChildren().setAll(dots);
        }
        control.requestLayout();
    }

    // the scale of a dot by the distance to an edge
    private double getEdgeScale(int fromEdge, boolean morePages) {
        return !morePages || fromEdge > 1 ? 1 : fromEdge == 0 ? edgeDotScale.get() : 0.75;
    }

    private void handle(MouseEvent event) {
        var control = getSkinnable();
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            pressX = event.getX();
            pressPage = control.getSelectedIndex();
            scrubbing = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && !Double.isNaN(pressX)) {
            double dx = event.getX() - pressX;
            if (!scrubbing && Math.abs(dx) > Gestures.TOUCH_SLOP) {
                scrubbing = true;
                control.pseudoClassStateChanged(SCRUBBING, true);
            }
            if (scrubbing) {
                int page = Math.max(0, Math.min(control.getPageCount() - 1, pressPage + (int) Math.round(dx / getCellWidth())));
                if (page != control.getSelectedIndex()) {
                    control.setSelectedIndex(page);
                    MobileTheme.playHaptic(MobileTheme.Haptic.SELECTION);
                }
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressX)) {
            if (!scrubbing) {
                control.step(event.getX() < computeCurrentDotCenter() ? -1 : 1);
            }
            onCanceled();
        } else {
            return;
        }
        event.consume();
    }

    private void onCanceled() {
        pressX = Double.NaN;
        scrubbing = false;
        getSkinnable().pseudoClassStateChanged(SCRUBBING, false);
    }

    private double computeCurrentDotCenter() {
        int index = getSkinnable().getSelectedIndex() - first;
        if (index < 0 || index >= dots.size()) {
            return getSkinnable().getWidth() / 2;
        }
        var dot = dots.get(index);
        return dot.getLayoutX() + dot.getWidth() / 2;
    }

    // the width of a cell from CSS
    private double getCellWidth() {
        return dots.isEmpty() ? 0 : Math.max(1, Skins.computeWidth(dots.get(0)));
    }

    private final List<Region> dots = new ArrayList<>();
    // the page of the first visible dot
    private int first;
    private double pressX = Double.NaN;
    private int pressPage;
    private boolean scrubbing;
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final StyleableIntegerProperty maxDots = new SimpleStyleableIntegerProperty(MAX_DOTS, this, "maxDots", DEFAULT_MAX_DOTS) {
        @Override
        protected void invalidated() {
            update();
        }
    };
    private final StyleableDoubleProperty edgeDotScale = new SimpleStyleableDoubleProperty(EDGE_DOT_SCALE, this, "edgeDotScale", DEFAULT_EDGE_DOT_SCALE) {
        @Override
        protected void invalidated() {
            update();
        }
    };

    // The value of the Android theme. The iOS theme sets the 8 dots of UIPageControl, measured on the iOS 27 simulator.
    private static final int DEFAULT_MAX_DOTS = 7;
    // The value of the Android theme. The iOS theme sets the 3.3 of 8 pt of UIPageControl, measured on the iOS 27
    // simulator.
    private static final double DEFAULT_EDGE_DOT_SCALE = 0.5;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final PseudoClass SCRUBBING = PseudoClass.getPseudoClass("scrubbing");

    private static final CssMetaData<PageIndicator, Number> MAX_DOTS = new CssMetaData<>("-mobile-max-dots",
            StyleConverter.getSizeConverter(), DEFAULT_MAX_DOTS) {
        @Override
        public boolean isSettable(PageIndicator control) {
            return control.getSkin() instanceof PageIndicatorSkin skin && !skin.maxDots.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(PageIndicator control) {
            return control.getSkin() instanceof PageIndicatorSkin skin ? skin.maxDots : Skins.createDetachedProperty(this);
        }
    };
    private static final CssMetaData<PageIndicator, Number> EDGE_DOT_SCALE = Css.createSize("-mobile-edge-dot-scale", DEFAULT_EDGE_DOT_SCALE,
            control -> control.getSkin() instanceof PageIndicatorSkin skin ? skin.edgeDotScale : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(SkinBase.getClassCssMetaData(),
            MAX_DOTS, EDGE_DOT_SCALE);

}

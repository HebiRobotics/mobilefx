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
import java.util.Collections;
import java.util.List;

/**
 * The dots ("dot", the current page's :selected) of a {@link PageIndicator} in a row, each in a cell as wide as the
 * pitch from dot to dot. With more pages than -mobile-max-dots it shows that many, as UIPageControl a window that
 * follows the current page, and the two dots at an edge with more pages beyond it shrink to 3/4 and
 * -mobile-edge-dot-scale. A tap on either side of the current dot moves a page that way. A finger that moves along the
 * row steps a page for each pitch it travels, with a selection tick, while the indicator is :scrubbing, which shows
 * UIPageControl's capsule.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@Reachable(condition = PageIndicator.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class PageIndicatorSkin extends SkinBase<PageIndicator> {

    public PageIndicatorSkin(PageIndicator control) {
        super(control);
        Scrolling.ownsDrags(control, Orientation.HORIZONTAL);
        Drag.mark(control);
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
        return leftInset + dots.size() * pitch() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + (dots.isEmpty() ? 0 : Skins.height(dots.get(0))) + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    // the row in the middle
    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        double pitch = pitch();
        double left = x + (width - dots.size() * pitch) / 2;
        for (int i = 0; i < dots.size(); i++) {
            var dot = dots.get(i);
            double dotHeight = Skins.height(dot);
            dot.resizeRelocate(snapPositionX(left + i * pitch), snapPositionY(y + (height - dotHeight) / 2), snapSizeX(pitch), snapSizeY(dotHeight));
        }
    }

    // The window of pages that the dots show, moved only as far as keeps the current page off its shrunk edges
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
            double scale = Math.min(edgeScale(i, first > 0), edgeScale(visible - 1 - i, first + visible < count));
            dot.setScaleX(scale);
            dot.setScaleY(scale);
        }
        if (!getChildren().equals(dots)) {
            getChildren().setAll(dots);
        }
        control.requestLayout();
    }

    // the dot that far from an edge with more pages beyond it
    private double edgeScale(int fromEdge, boolean morePages) {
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
                int page = Math.max(0, Math.min(control.getPageCount() - 1, pressPage + (int) Math.round(dx / pitch())));
                if (page != control.getSelectedIndex()) {
                    control.setSelectedIndex(page);
                    MobileTheme.haptic(MobileTheme.Haptic.SELECTION);
                }
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressX)) {
            if (!scrubbing) {
                control.step(event.getX() < currentDotCenter() ? -1 : 1);
            }
            canceled();
        } else {
            return;
        }
        event.consume();
    }

    private void canceled() {
        pressX = Double.NaN;
        scrubbing = false;
        getSkinnable().pseudoClassStateChanged(SCRUBBING, false);
    }

    private double currentDotCenter() {
        int index = getSkinnable().getSelectedIndex() - first;
        if (index < 0 || index >= dots.size()) {
            return getSkinnable().getWidth() / 2;
        }
        var dot = dots.get(index);
        return dot.getLayoutX() + dot.getWidth() / 2;
    }

    // the dots' cells from CSS
    private double pitch() {
        return dots.isEmpty() ? 0 : Math.max(1, Skins.width(dots.get(0)));
    }

    private final List<Region> dots = new ArrayList<>();
    // the page of the first dot
    private int first;
    private double pressX = Double.NaN;
    private int pressPage;
    private boolean scrubbing;
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> canceled();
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

    // the library's own window of pages, UIPageControl's 8 measured on the iOS 27 simulator
    private static final int DEFAULT_MAX_DOTS = 7;
    // the library's own edge dot, UIPageControl's 3.3 pt of 8 measured on the iOS 27 simulator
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
            return control.getSkin() instanceof PageIndicatorSkin skin ? skin.maxDots : Skins.detached(this);
        }
    };
    private static final CssMetaData<PageIndicator, Number> EDGE_DOT_SCALE = new CssMetaData<>("-mobile-edge-dot-scale",
            StyleConverter.getSizeConverter(), DEFAULT_EDGE_DOT_SCALE) {
        @Override
        public boolean isSettable(PageIndicator control) {
            return control.getSkin() instanceof PageIndicatorSkin skin && !skin.edgeDotScale.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(PageIndicator control) {
            return control.getSkin() instanceof PageIndicatorSkin skin ? skin.edgeDotScale : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(SkinBase.getClassCssMetaData());
        list.add(MAX_DOTS);
        list.add(EDGE_DOT_SCALE);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

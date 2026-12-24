package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.collections.FXCollections;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongSupplier;

/**
 * Lays out the items ("item") of a {@link Carousel} side by side. The widths follow keylines, as in
 * CarouselLayoutManager in Material Components. Each item is as wide as a large item and masked to the width of the
 * keyline, so the content is cut and not scaled.
 * <p>
 * After a release the carousel comes to rest on an item, as with CarouselSnapHelper on Android and a paged UIScrollView
 * on iOS. Uncontained items glide to a stop anywhere. The arrow keys and scrolling sideways move the carousel by one
 * item.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = Carousel.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class CarouselSkin extends MotionSkin<Carousel> {

    public CarouselSkin(Carousel control) {
        super(control);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        Scrolling.claimDrags(control, Orientation.HORIZONTAL, this::isAtEdge);
        position = Math.max(0, control.getSelectedIndex());
        rebuild();
        registerListChangeListener(control.getItems(), change -> rebuild());
        registerChangeListener(control.layoutProperty(), obs -> control.requestLayout());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling) {
                moveTo(control.getSelectedIndex(), 0);
            }
        });
        control.addEventFilter(MouseEvent.ANY, onMouse);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
        control.addEventHandler(ScrollEvent.SCROLL, onScroll);
        Drag.markDraggable(control);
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
        spring.stop();
        glide.stop();
        spread.stop();
        getSkinnable().removeEventFilter(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().removeEventHandler(ScrollEvent.SCROLL, onScroll);
        getSkinnable().setClip(null);
        getSkinnable().getProperties().remove(Scrolling.class);
        getSkinnable().getProperties().remove(Drag.class);
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + smallWidth.get() + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + getItemWidth() + spacing.get() + smallWidth.get() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (Item item : items) {
            height = Math.max(height, item.prefHeight(-1));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        computeSlotWidths();
        getSkinnable().setPageCount(items.isEmpty() ? 0 : (int) Math.round(maxPosition) + 1);
        if (!tracking && !isMoving()) {
            double rest = clamp(position);
            if (rest != position) {
                position = rest;
                select(rest);
            }
        }
        place();
    }

    // computes the widths of the slots from the start edge: large ones, then medium and small, or none for uncontained
    private void computeSlotWidths() {
        double small = smallWidth.get();
        double target = Math.max(small, getItemWidth());
        double gap = spacing.get();
        if (items.isEmpty() || getSkinnable().getLayout() == Carousel.Layout.UNCONTAINED) {
            slots = null;
            large = target;
            stride = large + gap;
            double total = items.size() * stride - gap;
            maxPosition = Math.max(0, (total - width) / stride);
            return;
        }
        if (getSkinnable().getLayout() == Carousel.Layout.HERO) {
            large = Math.max(small, width - small - gap);
            focal = 1;
            allocateSlots(2);
            slots[0] = large;
            slots[1] = small;
        } else {
            // As many large items as fit beside the small one. If the rest is wide enough it becomes a medium item,
            // otherwise the large items grow.
            focal = (int) Math.max(1, Math.floor((width - small) / (target + gap)));
            double rest = width - small - focal * (target + gap);
            double medium = rest - gap;
            if (medium >= small) {
                large = target;
                allocateSlots(focal + 2);
                slots[focal] = medium;
            } else {
                large = Math.max(small, (width - small - focal * gap) / focal);
                allocateSlots(focal + 1);
            }
            for (int i = 0; i < focal; i++) {
                slots[i] = large;
            }
            slots[slots.length - 1] = small;
        }
        stride = large + gap;
        maxPosition = Math.max(0, items.size() - slots.length);
    }

    // Allocates the buffers for the slots. They are kept while the number of slots stays the same, so a glide does not
    // allocate in every frame.
    private void allocateSlots(int n) {
        if (slots == null || slots.length != n) {
            slots = new double[n];
            shiftedWidths = new double[n];
            fromWidths = new double[n];
            toWidths = new double[n];
            placeWidths = new double[n + 2];
            placeLefts = new double[n + 2];
        }
    }

    private void place() {
        double rest = clamp(position);
        // only iOS goes past an edge, like the rubber band of UIScrollView
        double past = (position - rest) * stride;
        double shift = past == 0 || width <= 0 ? 0 : -Scrolling.computeRubberBand(past, width);
        if (slots == null) {
            for (int i = 0; i < items.size(); i++) {
                double left = (i - rest) * stride + shift;
                place(items.get(i), left, large, left < width && left + large > 0);
            }
            return;
        }
        // Adds a slot with the width of a small item outside of each edge. Items move in from these slots and out to
        // them.
        int n = slots.length;
        double[] widths = placeWidths;
        double[] lefts = placeLefts;
        double small = smallWidth.get();
        double gap = spacing.get();
        double[] shifted = computeShiftedSlots(rest);
        widths[0] = small;
        lefts[0] = -gap - small;
        for (int k = 1; k <= n + 1; k++) {
            widths[k] = k <= n ? shifted[k - 1] : small;
            lefts[k] = lefts[k - 1] + widths[k - 1] + gap;
        }
        for (int i = 0; i < items.size(); i++) {
            double slot = i - rest + 1;
            if (slot <= 0 || slot >= n + 1) {
                place(items.get(i), 0, 0, false);
                continue;
            }
            int k = (int) Math.floor(slot);
            double fraction = slot - k;
            double masked = Numbers.lerp(widths[k], widths[k + 1], fraction);
            double left = Numbers.lerp(lefts[k], lefts[k + 1], fraction) + shift;
            place(items.get(i), left, masked, true);
        }
    }

    /**
     * Computes the widths of the slots at a position. At the start these are the widths from arrange(). Over the last
     * items before the end, the small and medium slots move to the start one by one, such as L L M S, S L L M, S M L L.
     */
    private double[] computeShiftedSlots(double rest) {
        int steps = slots.length - focal;
        double start = Math.max(0, maxPosition - steps);
        double step = maxPosition > start ? (rest - start) / (maxPosition - start) * steps : 0;
        step = Math.max(0, Math.min(steps, step));
        int before = (int) Math.floor(step);
        double fraction = step - before;
        double[] from = computeWidthsAfter(before, fromWidths);
        double[] to = computeWidthsAfter(Math.min(steps, before + 1), toWidths);
        double[] widths = shiftedWidths;
        for (int k = 0; k < widths.length; k++) {
            widths[k] = Numbers.lerp(from[k], to[k], fraction);
        }
        return widths;
    }

    // the widths of the slots after this many of the small and medium slots have moved to the start
    private double[] computeWidthsAfter(int moved, double[] widths) {
        int k = 0;
        for (int i = 0; i < moved; i++) {
            widths[k++] = slots[slots.length - 1 - i];
        }
        for (int i = 0; i < focal; i++) {
            widths[k++] = large;
        }
        for (int i = focal; i < slots.length - moved; i++) {
            widths[k++] = slots[i];
        }
        return widths;
    }

    /**
     * @param left   start of the visible part, from the start of the content area
     * @param masked width of the visible part. The item itself stays as wide as a large item.
     */
    private void place(Item item, double left, double masked, boolean visible) {
        item.setVisible(visible);
        if (!visible) {
            return;
        }
        double margin = (large - masked) / 2;
        // the visible edge is on a pixel, but the edge of the item may be between two pixels
        item.resizeRelocate(snapPositionX(x + left) - margin, y, large, height);
        item.mask(margin, masked);
    }

    private void rebuild() {
        var control = getSkinnable();
        spread.stop();
        pending.clear();
        items.clear();
        for (Node content : control.getItems()) {
            var item = new Item(items.size(), content);
            item.setCache(resting);
            items.add(item);
        }
        getChildren().setAll(items);
        control.requestLayout();
    }

    private void handle(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || items.isEmpty()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            // a press catches a moving carousel where it is
            caught = isMoving() || position != clamp(position);
            spring.stop();
            glide.stop();
            pressX = event.getSceneX();
            pressY = event.getSceneY();
            pressPosition = position;
            pressNanos = nanoTime.getAsLong();
            finger.press(pressNanos, pressX, event.isSynthesized());
            tracking = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            onMouseDragged(event);
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressX)) {
            pressX = Double.NaN;
            boolean wasTracking = tracking;
            tracking = false;
            if (wasTracking) {
                event.consume();
                Gestures.disarm(event.getTarget(), getSkinnable());
            }
            finishDrag(wasTracking ? -finger.getReleaseVelocity(nanoTime.getAsLong(), getMotion()) / stride : 0);
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (Double.isNaN(pressX)) {
            return;
        }
        double sceneX = event.getSceneX();
        if (!tracking) {
            var claim = Gestures.claimHorizontal(event, this, getSkinnable(), pressX, pressY,
                    getMotion().isIos(), nanoTime.getAsLong() - pressNanos);
            if (claim == Gestures.Claim.WAIT) {
                return;
            }
            if (claim == Gestures.Claim.YIELD) {
                // the drag belongs to the page, which scrolls, or to a control in an item
                pressX = Double.NaN;
                finishDrag(0);
                return;
            }
            // set after the claim, because the cancel event also passes through this filter
            tracking = true;
            pressX = sceneX;
            pressPosition = position;
        } else {
            event.consume();
        }
        finger.addSample(nanoTime.getAsLong(), sceneX);
        double next = pressPosition - (sceneX - pressX) / stride;
        show(getMotion().isIos() && isAnimated() ? next : clamp(next));
    }

    private void handle(KeyEvent event) {
        switch (event.getCode()) {
            case LEFT, KP_LEFT -> step(-1);
            case RIGHT, KP_RIGHT -> step(1);
            default -> {
                return;
            }
        }
        event.consume();
    }

    // Sideways only, such as with a trackpad or Shift and the wheel. A vertical wheel scrolls the page around the
    // carousel.
    private void handle(ScrollEvent event) {
        if (event.isDirect() || event.isInertia() || Math.abs(event.getDeltaX()) <= Math.abs(event.getDeltaY())) {
            return;
        }
        step(event.getDeltaX() < 0 ? 1 : -1);
        event.consume();
    }

    // moves by one item from the current target and comes to rest as after a swipe
    private void step(int direction) {
        if (items.isEmpty() || tracking) {
            return;
        }
        moveTo(Math.round(isMoving() ? heading : position) + direction, 0);
    }

    private void onCanceled() {
        if (Gestures.isCanceling(this)) {
            return;
        }
        pressX = Double.NaN;
        if (tracking) {
            tracking = false;
            finishDrag(0);
        }
    }

    /**
     * Comes to rest after a release
     *
     * @param velocity [items/s] positive toward the end
     */
    private void finishDrag(double velocity) {
        if (slots == null) {
            fling(velocity);
            return;
        }
        moveTo(Motion.computePageTarget(getMotion(), position, velocity, stride, MIN_FLING), velocity);
    }

    /**
     * Uncontained items continue with the fling of a page on the platform, {@link Motion#SCROLL_DECAY} for
     * -mobile-motion ios and {@link Motion#SCROLL_SPLINE} for android. The fling stops at the edges, and slow releases
     * do not fling.
     */
    private void fling(double velocity) {
        double at = position;
        double rest = clamp(at);
        boolean android = getMotion().isAndroid();
        if (rest != at || Math.abs(velocity * stride) <= (android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN)) {
            moveTo(rest, velocity);
            return;
        }
        Fling curve = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
        // [px] distance to the end of the fling
        double way = curve.computeDistance(velocity * stride);
        double end = clamp(at + way / stride);
        if (!isAnimated()) {
            show(end);
            select(end);
            return;
        }
        heading = end;
        glide.play(curve.computeDuration(way), t -> clamp(at + curve.computePosition(way, t) / stride), end);
    }

    /**
     * Moves to a position and selects the index at that position once the move ends. Without motion it jumps.
     *
     * @param velocity [items/s] start velocity of the spring on iOS
     */
    private void moveTo(double target, double velocity) {
        spring.stop();
        glide.stop();
        if (width <= 0) {
            // before the first layout, which clamps it
            show(target);
            return;
        }
        double rest = clamp(target);
        heading = rest;
        if (!isAnimated() || rest == position) {
            show(rest);
            select(rest);
        } else if (getMotion().isIos()) {
            spring.setValue(position);
            spring.setOnFinished(event -> select(rest));
            spring.animateTo(rest, Motion.CAROUSEL, velocity);
            if (spring.getStatus() != Animation.Status.RUNNING) {
                select(rest);
            }
        } else {
            // the deceleration of LinearSmoothScroller at the speed of CarouselSnapHelper
            double from = position;
            double millis = Math.ceil(Math.ceil(Math.abs(rest - from) * stride * SNAP_MILLIS_PER_PIXEL) / SNAP_DECELERATION);
            glide.play(millis / 1000, t -> from + (rest - from) * DECELERATE.interpolate(0.0, 1.0, t * 1000 / millis), rest);
        }
    }

    // whether the carousel is at rest at the end for a drag toward the end, or at the start for a drag toward the start
    private boolean isAtEdge(double toward) {
        return !tracking && !caught && !isMoving() && (toward > 0 ? position >= maxPosition : position <= 0);
    }

    private boolean isMoving() {
        return spring.getStatus() == Animation.Status.RUNNING || glide.getStatus() == Animation.Status.RUNNING;
    }

    private void show(double position) {
        this.position = position;
        place();
        setItemsCached(!tracking && !isMoving());
    }

    private void select(double position) {
        setItemsCached(true);
        settling = true;
        getSkinnable().setSelectedIndex((int) Math.round(position));
        settling = false;
    }

    // Caches the items while they are at rest, because the rounded masks render offscreen in every frame in which the
    // page around them scrolls. The item in view and the hidden items, which are not drawn, are cached immediately. The
    // remaining visible items follow one per frame, nearest first, so no single frame has to build every cache.
    private void setItemsCached(boolean resting) {
        if (this.resting == resting) {
            return;
        }
        this.resting = resting;
        spread.stop();
        pending.clear();
        if (!resting) {
            for (Item item : items) {
                item.setCache(false);
            }
            return;
        }
        int inView = (int) Math.round(clamp(position));
        for (Item item : items) {
            if (item.isVisible()) {
                pending.add(item);
            } else {
                item.setCache(true);
            }
        }
        pending.sort(Comparator.comparingInt(item -> Math.abs(item.index - inView)));
        cacheNext();
        if (!pending.isEmpty()) {
            spread.start();
        }
    }

    private void cacheNext() {
        if (!pending.isEmpty()) {
            pending.remove(0).setCache(true);
        }
        if (pending.isEmpty()) {
            spread.stop();
        }
    }

    private double clamp(double position) {
        return Math.max(0, Math.min(maxPosition, position));
    }

    // the width of a large or uncontained item from the theme
    private double getItemWidth() {
        return items.isEmpty() ? 0 : items.get(0).prefWidth(-1);
    }

    @Override
    protected Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        return switch (attribute) {
            case ITEM_COUNT -> items.size();
            case ITEM_AT_INDEX -> parameters[0] instanceof Integer index && index >= 0 && index < items.size() ? items.get(index) : null;
            case FOCUS_ITEM -> items.isEmpty() ? null : items.get(Math.max(0, Math.min(items.size() - 1, getSkinnable().getSelectedIndex())));
            case SELECTED_ITEMS -> FXCollections.emptyObservableList();
            case MULTIPLE_SELECTION -> false;
            default -> super.queryAccessibleAttribute(attribute, parameters);
        };
    }

    @Override
    protected void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.SHOW_ITEM && parameters.length > 0 && parameters[0] instanceof Item item) {
            getSkinnable().setSelectedIndex(item.index);
        } else {
            super.executeAccessibleAction(action, parameters);
        }
    }

    /**
     * Clips the content of an item to the rounded shape of the background. Screen readers see a list item.
     */
    private static class Item extends StackPane {

        Item(int index, Node content) {
            super(content);
            this.index = index;
            getStyleClass().add("item");
            setAccessibleRole(AccessibleRole.LIST_ITEM);
            setClip(mask);
        }

        void mask(double left, double width) {
            double radius = 0;
            var background = getBackground();
            if (background != null && !background.getFills().isEmpty()) {
                radius = background.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
            }
            mask.setX(left);
            mask.setWidth(width);
            mask.setHeight(getHeight());
            double arc = 2 * Math.min(radius, Math.min(width, getHeight()) / 2);
            mask.setArcWidth(arc);
            mask.setArcHeight(arc);
        }

        @Override
        public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
            return switch (attribute) {
                case INDEX -> index;
                case SELECTED -> false;
                case TEXT -> getChildren().isEmpty() ? null : getChildren().get(0).queryAccessibleAttribute(AccessibleAttribute.TEXT);
                default -> super.queryAccessibleAttribute(attribute, parameters);
            };
        }

        private final int index;
        private final Rectangle mask = new Rectangle();

    }

    /**
     * Moves the position along a path over the seconds since the start, such as a curve or the decay of a fling
     */
    final class PathTransition extends Transition {

        PathTransition() {
            setInterpolator(Interpolator.LINEAR);
        }

        void play(double seconds, DoubleUnaryOperator path, double rest) {
            this.path = path;
            this.rest = rest;
            setCycleDuration(Duration.seconds(seconds));
            setOnFinished(event -> {
                show(rest);
                select(rest);
            });
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            show(path.applyAsDouble(fraction * getCycleDuration().toSeconds()));
            // a fling stopped by an edge is over
            if (position == rest && fraction < 1) {
                stop();
                select(rest);
            }
        }

        private DoubleUnaryOperator path;
        private double rest;

    }

    private final List<Item> items = new ArrayList<>();
    // the items that still need to be cached after coming to rest, nearest to the item in view first
    private final List<Item> pending = new ArrayList<>();
    private final AnimationTimer spread = new AnimationTimer() {
        @Override
        public void start() {
            drawn = false;
            super.start();
        }

        @Override
        public void handle(long now) {
            // the first call falls in the frame that draws the item in view, because a spring ends in the same pulse
            if (drawn) {
                cacheNext();
            }
            drawn = true;
        }

        private boolean drawn;
    };
    private final SpringTransition spring = new SpringTransition(PRECISION, this::show);
    // package-private for the tests, which step it by hand
    final PathTransition glide = new PathTransition();
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final EventHandler<KeyEvent> onKey = this::handle;
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    private final StyleableDoubleProperty spacing = new SimpleStyleableDoubleProperty(SPACING, this, "spacing", DEFAULT_SPACING) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final StyleableDoubleProperty smallWidth = new SimpleStyleableDoubleProperty(SMALL_WIDTH, this, "smallWidth", DEFAULT_SMALL_WIDTH) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    // in items from the first one, only below 0 or past the end while a finger pulls on iOS
    private double position;
    // where a spring or glide comes to rest
    private double heading;
    private double maxPosition;
    private double[] slots;
    private double[] shiftedWidths;
    private double[] fromWidths;
    private double[] toWidths;
    private double[] placeWidths;
    private double[] placeLefts;
    private int focal;
    private double large;
    private double stride = 1;
    private boolean settling;
    private boolean tracking;
    // The press stopped the carousel while it was moving or past an end. The drag then stays here even at an edge.
    private boolean caught;
    private boolean resting = true;
    private double pressX = Double.NaN;
    private double pressY;
    private double pressPosition;
    private long pressNanos;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;
    private double x;
    private double y;
    private double width;
    private double height;

    // [px/s] minimum fling velocity of RecyclerView, 50 dp/s. On Android a faster release snaps to the next item in the
    // direction of the fling.
    static final double MIN_FLING = 50;
    // the 100 ms per inch of 160 dp of CarouselSnapHelper, and the factor of LinearSmoothScroller for the deceleration
    // time
    private static final double SNAP_MILLIS_PER_PIXEL = 100.0 / 160;
    private static final double SNAP_DECELERATION = 0.3356;
    // 1 - (1 - t)^2 of DecelerateInterpolator
    private static final Interpolator DECELERATE = Interpolator.SPLINE(1 / 3.0, 2 / 3.0, 2 / 3.0, 1);
    // of the position in items
    private static final double PRECISION = 0.002;
    // Material 3 has 8 dp between the items and small items of 40 to 56 dp
    private static final double DEFAULT_SPACING = 8;
    private static final double DEFAULT_SMALL_WIDTH = 56;

    private static final CssMetaData<Carousel, Number> SPACING = Css.createSize("-mobile-item-spacing", DEFAULT_SPACING,
            control -> control.getSkin() instanceof CarouselSkin skin ? skin.spacing : null);
    private static final CssMetaData<Carousel, Number> SMALL_WIDTH = Css.createSize("-mobile-small-item-width", DEFAULT_SMALL_WIDTH,
            control -> control.getSkin() instanceof CarouselSkin skin ? skin.smallWidth : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            SPACING, SMALL_WIDTH);

}

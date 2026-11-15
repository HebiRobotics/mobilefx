package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.collections.FXCollections;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongSupplier;

/**
 * The items ("item") of a {@link Carousel} side by side, on keylines as Material Components'
 * CarouselLayoutManager places them: each as wide as a large one and masked to its keyline's width, so
 * the content is cut, not scaled. A release comes to rest on an item as CarouselSnapHelper does on Android
 * and a paged scroll view on iOS, uncontained items glide to a stop anywhere. The arrow keys and a sideways
 * scroll move it an item on.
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
        Scrolling.ownsDrags(control, Orientation.HORIZONTAL);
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
        Drag.mark(control);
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
        return leftInset + itemWidth() + spacing.get() + smallWidth.get() + rightInset;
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
        arrange();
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

    // the slots from the start edge at rest, large ones, then medium and small, or none for uncontained
    private void arrange() {
        double small = smallWidth.get();
        double target = Math.max(small, itemWidth());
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
            resize(2);
            slots[0] = large;
            slots[1] = small;
        } else {
            // as many large ones as fit beside the small one, a medium one takes the rest or the large ones grow
            focal = (int) Math.max(1, Math.floor((width - small) / (target + gap)));
            double rest = width - small - focal * (target + gap);
            double medium = rest - gap;
            if (medium >= small) {
                large = target;
                resize(focal + 2);
                slots[focal] = medium;
            } else {
                large = Math.max(small, (width - small - focal * gap) / focal);
                resize(focal + 1);
            }
            for (int i = 0; i < focal; i++) {
                slots[i] = large;
            }
            slots[slots.length - 1] = small;
        }
        stride = large + gap;
        maxPosition = Math.max(0, items.size() - slots.length);
    }

    // the slots and the buffers of place, kept while their number stays, so that the frames of a glide reuse them
    private void resize(int n) {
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
        // past an edge only on iOS, as UIScrollView's rubber band
        double past = (position - rest) * stride;
        double shift = past == 0 || width <= 0 ? 0 : -Scrolling.rubberBand(past, width);
        if (slots == null) {
            for (int i = 0; i < items.size(); i++) {
                double left = (i - rest) * stride + shift;
                place(items.get(i), left, large, left < width && left + large > 0);
            }
            return;
        }
        // with a slot of a small item outside either edge, which items leave to and come from
        int n = slots.length;
        double[] widths = placeWidths;
        double[] lefts = placeLefts;
        double small = smallWidth.get();
        double gap = spacing.get();
        double[] shifted = shiftedSlots(rest);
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
            double masked = lerp(widths[k], widths[k + 1], fraction);
            double left = lerp(lefts[k], lefts[k + 1], fraction) + shift;
            place(items.get(i), left, masked, true);
        }
    }

    /**
     * The slot widths at a position: the start arrangement, then over the last items before the end
     * the small and medium slots move one by one to the start, e.g. L L M S, S L L M, S M L L
     */
    private double[] shiftedSlots(double rest) {
        int steps = slots.length - focal;
        double start = Math.max(0, maxPosition - steps);
        double step = maxPosition > start ? (rest - start) / (maxPosition - start) * steps : 0;
        step = Math.max(0, Math.min(steps, step));
        int before = (int) Math.floor(step);
        double fraction = step - before;
        double[] from = widthsAfter(before, fromWidths);
        double[] to = widthsAfter(Math.min(steps, before + 1), toWidths);
        double[] widths = shiftedWidths;
        for (int k = 0; k < widths.length; k++) {
            widths[k] = lerp(from[k], to[k], fraction);
        }
        return widths;
    }

    // the slot widths once that many of the small and medium slots moved to the start
    private double[] widthsAfter(int moved, double[] widths) {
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
     * @param left   of the visible part from the start of the content area
     * @param masked width of the visible part, the item stays as wide as a large one around it
     */
    private void place(Item item, double left, double masked, boolean visible) {
        item.setVisible(visible);
        if (!visible) {
            return;
        }
        double margin = (large - masked) / 2;
        // the visible edge on a pixel, the item around it may sit between two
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
            spring.stop();
            glide.stop();
            pressX = event.getSceneX();
            pressY = event.getSceneY();
            pressPosition = position;
            pressNanos = nanoTime.getAsLong();
            finger.press(pressNanos, pressX, event.isSynthesized());
            tracking = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            dragged(event);
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressX)) {
            pressX = Double.NaN;
            boolean wasTracking = tracking;
            tracking = false;
            if (wasTracking) {
                event.consume();
                Gestures.disarm(event.getTarget(), getSkinnable());
            }
            settle(wasTracking ? -finger.lift(nanoTime.getAsLong(), getMotion()) / stride : 0);
        }
    }

    private void dragged(MouseEvent event) {
        if (Double.isNaN(pressX)) {
            return;
        }
        double sceneX = event.getSceneX();
        if (!tracking) {
            var claim = Gestures.claimHorizontal(event, this, getSkinnable(), pressX, pressY,
                    getMotion() == Motion.Scheme.IOS, nanoTime.getAsLong() - pressNanos);
            if (claim == Gestures.Claim.WAIT) {
                return;
            }
            if (claim == Gestures.Claim.YIELD) {
                // the page's, which scrolls, or that of a control in an item
                pressX = Double.NaN;
                settle(0);
                return;
            }
            // before tracking, as the cancel passes this filter too
            tracking = true;
            pressX = sceneX;
            pressPosition = position;
        } else {
            event.consume();
        }
        finger.add(nanoTime.getAsLong(), sceneX);
        double next = pressPosition - (sceneX - pressX) / stride;
        show(getMotion() == Motion.Scheme.IOS && isAnimated() ? next : clamp(next));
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

    // sideways only, e.g. a trackpad or Shift and the wheel, a vertical wheel scrolls the page around it
    private void handle(ScrollEvent event) {
        if (event.isDirect() || event.isInertia() || Math.abs(event.getDeltaX()) <= Math.abs(event.getDeltaY())) {
            return;
        }
        step(event.getDeltaX() < 0 ? 1 : -1);
        event.consume();
    }

    // an item on from where it is heading, coming to rest as after a swipe
    private void step(int direction) {
        if (items.isEmpty() || tracking) {
            return;
        }
        moveTo(Math.round(isMoving() ? heading : position) + direction, 0);
    }

    private void canceled() {
        if (Gestures.isCanceling(this)) {
            return;
        }
        pressX = Double.NaN;
        if (tracking) {
            tracking = false;
            settle(0);
        }
    }

    /**
     * Comes to rest after a release
     *
     * @param velocity [items/s] positive toward the end
     */
    private void settle(double velocity) {
        if (slots == null) {
            glide(velocity);
            return;
        }
        moveTo(Motion.pageTarget(getMotion(), position, velocity, stride, MIN_FLING), velocity);
    }

    /**
     * Uncontained, the fling of the platform's page from the speed that flings one, {@link Motion#SCROLL_DECAY}
     * for -mobile-motion ios and {@link Motion#SCROLL_SPLINE} for android, which stops at the edges
     */
    private void glide(double velocity) {
        double at = position;
        double rest = clamp(at);
        boolean android = getMotion() == Motion.Scheme.ANDROID;
        if (rest != at || Math.abs(velocity * stride) <= (android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN)) {
            moveTo(rest, velocity);
            return;
        }
        Fling curve = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
        // [px] to where the fling ends
        double way = curve.distance(velocity * stride);
        double end = clamp(at + way / stride);
        if (!isAnimated()) {
            show(end);
            select(end);
            return;
        }
        heading = end;
        glide.play(curve.seconds(way), t -> clamp(at + curve.position(way, t) / stride), end);
    }

    /**
     * Moves to a position and makes it the index there, at once without motion
     *
     * @param velocity [items/s] that the spring on iOS starts with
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
        } else if (getMotion() == Motion.Scheme.IOS) {
            spring.set(position);
            spring.setOnFinished(event -> select(rest));
            spring.animateTo(Motion.CAROUSEL, rest, velocity);
            if (spring.getStatus() != Animation.Status.RUNNING) {
                select(rest);
            }
        } else {
            // LinearSmoothScroller's deceleration at CarouselSnapHelper's speed
            double from = position;
            double millis = Math.ceil(Math.ceil(Math.abs(rest - from) * stride * SNAP_MILLIS_PER_PIXEL) / SNAP_DECELERATION);
            glide.play(millis / 1000, t -> from + (rest - from) * DECELERATE.interpolate(0.0, 1.0, t * 1000 / millis), rest);
        }
    }

    private boolean isMoving() {
        return spring.getStatus() == Animation.Status.RUNNING || glide.getStatus() == Animation.Status.RUNNING;
    }

    private void show(double position) {
        this.position = position;
        place();
        rest(!tracking && !isMoving());
    }

    private void select(double position) {
        rest(true);
        settling = true;
        getSkinnable().setSelectedIndex((int) Math.round(position));
        settling = false;
    }

    // cached while still, as the rounded masks render offscreen every frame the page around them scrolls; the item in
    // view and the hidden ones, which no frame draws, at once, the others on screen one per frame, nearest first, so
    // that no frame builds every cache
    private void rest(boolean resting) {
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

    // the width of the theme for a large or uncontained item
    private double itemWidth() {
        return items.isEmpty() ? 0 : items.get(0).prefWidth(-1);
    }

    private static double lerp(double from, double to, double fraction) {
        return from + (to - from) * fraction;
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
     * The content of an item clipped to the rounded shape of its background, a list item for a screen reader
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
     * Moves the position along a path over the seconds since the start, e.g. a curve or a fling's decay
     */
    final class Glide extends Transition {

        Glide() {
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
            // a fling that an edge stopped is over
            if (position == rest && fraction < 1) {
                stop();
                select(rest);
            }
        }

        private DoubleUnaryOperator path;
        private double rest;

    }

    private final List<Item> items = new ArrayList<>();
    // the items still to cache after coming to rest, nearest the one in view first
    private final List<Item> pending = new ArrayList<>();
    private final AnimationTimer spread = new AnimationTimer() {
        @Override
        public void start() {
            drawn = false;
            super.start();
        }

        @Override
        public void handle(long now) {
            // the first call falls in the frame that draws the item in view, after a spring's end in the same pulse
            if (drawn) {
                cacheNext();
            }
            drawn = true;
        }

        private boolean drawn;
    };
    private final SpringTransition spring = new SpringTransition(PRECISION, this::show);
    // package-private for the tests, which play it by hand
    final Glide glide = new Glide();
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> canceled();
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
    // in items from the first one at the start, past 0 or the end only while a finger pulls on iOS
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
    private boolean resting = true;
    private double pressX = Double.NaN;
    private double pressY;
    private double pressPosition;
    private long pressNanos;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private double x;
    private double y;
    private double width;
    private double height;

    // [px/s] RecyclerView's minimum fling velocity, 50 dp/s, from which a contained carousel snaps on in its direction
    static final double MIN_FLING = 50;
    // CarouselSnapHelper's 100 ms per inch of 160 dp, and LinearSmoothScroller's time to decelerate over the way
    private static final double SNAP_MILLIS_PER_PIXEL = 100.0 / 160;
    private static final double SNAP_DECELERATION = 0.3356;
    // DecelerateInterpolator's 1 - (1 - t)^2
    private static final Interpolator DECELERATE = Interpolator.SPLINE(1 / 3.0, 2 / 3.0, 2 / 3.0, 1);
    // of the position in items
    private static final double PRECISION = 0.002;
    // Material 3's 8 dp between items and its small items of 40 to 56 dp
    private static final double DEFAULT_SPACING = 8;
    private static final double DEFAULT_SMALL_WIDTH = 56;

    private static final CssMetaData<Carousel, Number> SPACING = new CssMetaData<>("-mobile-item-spacing",
            StyleConverter.getSizeConverter(), DEFAULT_SPACING) {
        @Override
        public boolean isSettable(Carousel control) {
            return control.getSkin() instanceof CarouselSkin skin && !skin.spacing.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(Carousel control) {
            return control.getSkin() instanceof CarouselSkin skin ? skin.spacing : Skins.detached(this);
        }
    };
    private static final CssMetaData<Carousel, Number> SMALL_WIDTH = new CssMetaData<>("-mobile-small-item-width",
            StyleConverter.getSizeConverter(), DEFAULT_SMALL_WIDTH) {
        @Override
        public boolean isSettable(Carousel control) {
            return control.getSkin() instanceof CarouselSkin skin && !skin.smallWidth.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(Carousel control) {
            return control.getSkin() instanceof CarouselSkin skin ? skin.smallWidth : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
        list.add(SPACING);
        list.add(SMALL_WIDTH);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

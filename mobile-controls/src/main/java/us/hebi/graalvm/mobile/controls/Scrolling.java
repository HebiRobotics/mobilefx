package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Skin;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.util.Duration;

/**
 * Finger scrolling for a ScrollPane on mouse drags, which is what JavaFX synthesizes from touch:
 * starts once a drag along the axis passes the touch slop, keeps going with the release velocity and
 * shows the scroll bar only while moving. Direct (touch) scroll events are dropped so they do not
 * scroll a second time, the mouse wheel still works. A press during a fling stops it and does not
 * count as a tap. A list of the same direction inside scrolls by itself, e.g. the one in a sheet.
 * <p>
 * Past an edge the content goes on like the platform's: UIScrollView's rubber band and bounce on
 * iOS, also for a list shorter than the screen, and the stretch of Android 12's EdgeEffect, only
 * when the content overflows. A fling that hits the edge carries its speed into either.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Scrolling {

    public interface Pull {

        /**
         * @param pixels how far the finger pulled down past the top, 0 when it let go of the pull
         */
        void pulled(double pixels);

        /**
         * @param pixels         how far it was pulled when the finger lifted
         * @param pixelsPerSecond downward speed of the finger at that moment
         */
        void released(double pixels, double pixelsPerSecond);

    }

    public static Scrolling install(ScrollPane scroll) {
        return new Scrolling(scroll, false);
    }

    /**
     * Sideways, e.g. a row of chips
     */
    public static Scrolling installHorizontal(ScrollPane scroll) {
        return new Scrolling(scroll, true);
    }

    /**
     * Drags down at the top go here instead of being clamped, e.g. to drag a sheet away
     */
    public Scrolling onPullDown(Pull pull) {
        this.pull = pull;
        return this;
    }

    /**
     * Drags along the axis that start on the node are the node's own, e.g. a wheel picker in a scrolling page
     */
    public static void leaveAlone(Node node, Orientation axis) {
        node.getProperties().put(Scrolling.class, axis);
    }

    /**
     * Pixels the content is scrolled down
     */
    public static double getOffset(ScrollPane scroll) {
        return scroll.getVvalue() * range(scroll);
    }

    /**
     * Scrolls just far enough that the node shows whole, e.g. a row that was just added
     */
    public static void reveal(ScrollPane scroll, Node node) {
        double range = range(scroll);
        if (range <= 0) {
            return;
        }
        var bounds = scroll.getContent().sceneToLocal(node.localToScene(node.getLayoutBounds()));
        double viewport = scroll.getViewportBounds().getHeight();
        double top = Math.min(bounds.getMinY(), Math.max(getOffset(scroll), bounds.getMaxY() - viewport));
        scroll.setVvalue(Math.max(0, Math.min(range, top)) / range);
    }

    private Scrolling(ScrollPane scroll, boolean horizontal) {
        this.scroll = scroll;
        this.horizontal = horizontal;
        scroll.getProperties().put(Scrolling.class, this);
        scroll.skinProperty().addListener(obs -> {
            var bar = bar();
            if (bar != null) {
                bar.setOpacity(0);
            }
        });
        scroll.addEventFilter(MouseEvent.MOUSE_PRESSED, this::pressed);
        scroll.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::dragged);
        scroll.addEventFilter(MouseEvent.MOUSE_RELEASED, this::released);
        scroll.addEventFilter(Gestures.CANCELED, event -> canceled());
        scroll.addEventFilter(ScrollEvent.ANY, event -> {
            if (event.isDirect()) {
                event.consume();
            } else {
                showBar();
            }
        });
        hideBar.setOnFinished(e -> fade(bar(), 0, BAR_FADE_OUT));
        // with INPUT_TOUCH, i.e. on the phones, the skin pans by itself and on past the edges, so the drags end at the content
        scroll.contentProperty().addListener((obs, old, content) -> endDragsAt(old, content));
        endDragsAt(null, scroll.getContent());
    }

    private void endDragsAt(Node old, Node content) {
        if (old != null) {
            old.removeEventHandler(MouseEvent.MOUSE_DRAGGED, endDrag);
        }
        if (content != null) {
            content.addEventHandler(MouseEvent.MOUSE_DRAGGED, endDrag);
        }
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (isInsideNested(event)) {
            start = Double.NaN;
            return;
        }
        boolean wasFlinging = (fling.running && Math.abs(fling.velocity) > TAP_STOPS_FLING)
                || (bounce.getStatus() == Animation.Status.RUNNING && Math.abs(bounce.getVelocity()) > TAP_STOPS_FLING);
        fling.stop();
        // the finger catches a bounce where it is
        bounce.stop();
        past = Motion.ANDROID ? overscroll : rubberBandOvershoot(overscroll, viewport());
        start = along(event);
        startAcross = across(event);
        lastY = start;
        dragging = false;
        pulled = 0;
        sampleCount = 0;
        sample(start);
        if (wasFlinging) {
            event.consume();
        }
    }

    private void dragged(MouseEvent event) {
        if (Double.isNaN(start)) {
            return;
        }
        double y = along(event);
        if (!dragging) {
            double dy = Math.abs(y - start);
            if (dy <= Gestures.TOUCH_SLOP || dy < Math.abs(across(event) - startAcross)) {
                return;
            }
            dragging = true;
            lastY = y;
            showBar();
        }
        scrollBy(lastY - y, true);
        lastY = y;
        sample(y);
    }

    private void released(MouseEvent event) {
        if (Double.isNaN(start) || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        start = Double.NaN;
        if (!dragging) {
            settleOverscroll(0);
            return;
        }
        dragging = false;
        sample(along(event));
        double velocity = velocity();
        if (pulled > 0) {
            double pixels = pulled;
            pulled = 0;
            pull.released(pixels, -velocity);
        } else if (overscroll != 0) {
            settleOverscroll(velocity);
        } else if (Math.abs(velocity) > MIN_FLING) {
            fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
        } else {
            hideBar.playFromStart();
        }
    }

    private boolean isInsideNested(MouseEvent event) {
        for (var node = event.getTarget() instanceof Node target ? target : null; node != null && node != scroll; node = node.getParent()) {
            var own = node.getProperties().get(Scrolling.class);
            if (own instanceof Scrolling nested && nested.horizontal == horizontal
                    || own instanceof Orientation axis && (axis == Orientation.HORIZONTAL) == horizontal) {
                return true;
            }
        }
        return false;
    }

    private void canceled() {
        start = Double.NaN;
        settleOverscroll(0);
        if (dragging) {
            dragging = false;
            hideBar.playFromStart();
        }
    }

    /**
     * @param pixels positive scrolls the content down (finger moving up)
     * @param finger whether a finger moves it, only a finger pulls or goes past an edge
     * @return false when the content could not move any further that way
     */
    private boolean scrollBy(double pixels, boolean finger) {
        if (finger && pull != null && past == 0 && (pulled > 0 || (pixels < 0 && scroll.getVvalue() <= scroll.getVmin()))) {
            pulled = Math.max(0, pulled - pixels);
            pull.pulled(pulled);
            return true;
        }
        if (finger && past != 0) {
            // back toward the content takes the overscroll first
            double next = past + pixels;
            if (next * past > 0) {
                past = next;
                showOverscroll(Motion.ANDROID ? past : rubberBand(past, viewport()));
                return true;
            }
            past = 0;
            showOverscroll(0);
            pixels = next;
        }
        double range = range();
        var position = horizontal ? scroll.hvalueProperty() : scroll.vvalueProperty();
        double min = horizontal ? scroll.getHmin() : scroll.getVmin();
        double max = horizontal ? scroll.getHmax() : scroll.getVmax();
        double before = position.get();
        // the pixels beyond the edge
        double rest = pixels;
        if (range > 0) {
            double target = before + pixels / range * (max - min);
            position.set(Math.max(min, Math.min(max, target)));
            rest = (target - position.get()) / (max - min) * range;
        }
        if (finger && rest != 0 && bouncesAt(rest)) {
            past = rest;
            showOverscroll(Motion.ANDROID ? past : rubberBand(past, viewport()));
            return true;
        }
        return position.get() != before;
    }

    /**
     * @param side negative for the top or left edge
     */
    private boolean bouncesAt(double side) {
        if (!Motion.isOn(scroll) || viewport() <= 0 || (side < 0 && pull != null)) {
            return false;
        }
        // UIScrollView's alwaysBounceVertical, which lists set, but not where a pull owns the top
        return range() > 0 || (!Motion.ANDROID && !horizontal && pull == null);
    }

    private boolean atEdge(double side) {
        double position = horizontal ? scroll.getHvalue() : scroll.getVvalue();
        return side > 0
                ? position >= (horizontal ? scroll.getHmax() : scroll.getVmax())
                : position <= (horizontal ? scroll.getHmin() : scroll.getVmin());
    }

    /**
     * Springs the content back to the edge, with the finger's speed on iOS and only that of a flick
     * back into the content on Android, whose release starts the stretch from rest
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private void settleOverscroll(double velocity) {
        past = 0;
        if (overscroll == 0) {
            return;
        }
        if (!Motion.isOn(scroll)) {
            showOverscroll(0);
        } else if (Motion.ANDROID) {
            bounce(overscroll, velocity * overscroll < 0 ? velocity : 0);
        } else {
            // the bounce moves the rubber band's offset, which follows the finger slower the farther it is out
            double dimension = viewport();
            double slope = RUBBER_BAND / Math.pow(Math.abs(rubberBandOvershoot(overscroll, dimension)) * RUBBER_BAND / dimension + 1, 2);
            bounce(overscroll, Math.max(-MAX_BOUNCE_VELOCITY, Math.min(MAX_BOUNCE_VELOCITY, velocity * slope)));
        }
        hideBar.playFromStart();
    }

    /**
     * Fling into the edge, which goes past it with the speed it had
     */
    private void absorb(double velocity) {
        bounce(0, Motion.ANDROID
                ? velocity * ABSORB_VELOCITY_FACTOR
                : Math.max(-MAX_BOUNCE_VELOCITY, Math.min(MAX_BOUNCE_VELOCITY, velocity)));
    }

    private void bounce(double from, double velocity) {
        bounceSide = Math.signum(from != 0 ? from : velocity);
        bounce.set(from);
        bounce.animateTo(Motion.ANDROID ? Motion.STRETCH : Motion.BOUNCE, 0, velocity);
        if (bounce.getStatus() == Animation.Status.RUNNING && scroll.getScene() != null && scroll.getScene().getRoot() instanceof Shell shell) {
            shell.play(bounce);
        }
    }

    private void bounced(double value) {
        if (value * bounceSide < 0) {
            // a flick back into the content passed the edge and scrolls on from there
            double velocity = bounce.getVelocity();
            bounce.stop();
            showOverscroll(0);
            if (Math.abs(velocity) > MIN_FLING) {
                fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
            }
        } else if (Motion.ANDROID && Math.abs(value) > viewport()) {
            // EdgeEffect stops the stretch at a pulled viewport and recedes from rest
            double stop = Math.signum(value) * viewport();
            bounce.continueFrom(stop, 0);
            showOverscroll(stop);
        } else {
            showOverscroll(value);
        }
    }

    /**
     * @param value pixels past the end, negative past the start, the content's offset on iOS and the
     *              stretch's pull on Android
     */
    private void showOverscroll(double value) {
        overscroll = value;
        var content = scroll.getContent();
        var transform = Motion.ANDROID ? stretch : shift;
        if (content != overscrolled) {
            if (overscrolled != null) {
                overscrolled.getTransforms().remove(transform);
            }
            overscrolled = content;
            if (content != null) {
                content.getTransforms().add(transform);
            }
        }
        double dimension = viewport();
        if (Motion.ANDROID) {
            double offset = horizontal ? scroll.getHvalue() * range() : getOffset(scroll);
            double scale = 1 + stretch(value, dimension);
            double pivot = stretchPivot(value, offset, dimension);
            if (horizontal) {
                stretch.setX(scale);
                stretch.setPivotX(pivot);
            } else {
                stretch.setY(scale);
                stretch.setPivotY(pivot);
            }
        } else if (horizontal) {
            shift.setX(-value);
        } else {
            shift.setY(-value);
        }
    }

    /**
     * UIScrollView's rubber band, how far the content goes for a finger that pulls it past the edge
     *
     * @param overshoot finger pixels past the edge, either sign
     * @param dimension of the viewport along the axis
     */
    static double rubberBand(double overshoot, double dimension) {
        return Math.signum(overshoot) * (1 - 1 / (Math.abs(overshoot) * RUBBER_BAND / dimension + 1)) * dimension;
    }

    /**
     * The finger pixels past the edge that show the content at an offset, the inverse of {@link #rubberBand}
     */
    static double rubberBandOvershoot(double offset, double dimension) {
        double out = Math.min(Math.abs(offset), dimension * MAX_RUBBER_BAND_FRACTION);
        return out == 0 ? 0 : Math.signum(offset) * dimension / RUBBER_BAND * out / (dimension - out);
    }

    /**
     * EdgeEffect's dampStretchVector (Android 12), the content grows by this fraction along the axis
     *
     * @param pulled    pixels pulled past the edge, either sign
     * @param dimension of the viewport along the axis
     */
    static double stretch(double pulled, double dimension) {
        if (dimension <= 0) {
            return 0;
        }
        double distance = Math.min(1, Math.abs(pulled) / dimension);
        return STRETCH_LINEAR * distance
                + STRETCH_EXPONENTIAL * (1 - Math.exp(-distance * Math.E / STRETCH_EXPONENTIAL_DISTANCE));
    }

    /**
     * EdgeEffect keeps the pulled edge where it is and stretches the content away from it into the
     * viewport, toward the finger
     *
     * @param pulled    pixels pulled past the end, negative past the start
     * @param offset    pixels the content is scrolled
     * @param dimension of the viewport along the axis
     * @return the pulled edge of the viewport in the content's coordinates
     */
    static double stretchPivot(double pulled, double offset, double dimension) {
        return pulled < 0 ? offset : offset + dimension;
    }

    private double range() {
        return horizontal ? widthRange(scroll) : range(scroll);
    }

    private double viewport() {
        var viewport = scroll.getViewportBounds();
        return viewport == null ? 0 : horizontal ? viewport.getWidth() : viewport.getHeight();
    }

    private double along(MouseEvent event) {
        return horizontal ? event.getSceneX() : event.getSceneY();
    }

    private double across(MouseEvent event) {
        return horizontal ? event.getSceneY() : event.getSceneX();
    }

    // a ring of the newest samples within the velocity window, the oldest is overwritten when full
    private void sample(double y) {
        long now = System.nanoTime();
        int newest = (sampleStart + sampleCount) % SAMPLES;
        sampleTimes[newest] = now;
        samplePositions[newest] = y;
        if (sampleCount < SAMPLES) {
            sampleCount++;
        } else {
            sampleStart = (sampleStart + 1) % SAMPLES;
        }
        while (now - sampleTimes[sampleStart] > VELOCITY_WINDOW_NANOS) {
            sampleStart = (sampleStart + 1) % SAMPLES;
            sampleCount--;
        }
    }

    /**
     * Content pixels per second over the last few drag events, positive when scrolling down
     */
    private double velocity() {
        int first = sampleStart;
        int last = (sampleStart + sampleCount - 1) % SAMPLES;
        double seconds = (sampleTimes[last] - sampleTimes[first]) * 1E-9;
        return seconds <= 0 ? 0 : (samplePositions[first] - samplePositions[last]) / seconds;
    }

    private void showBar() {
        hideBar.stop();
        fade(bar(), 1, BAR_FADE_IN);
        if (!dragging && !fling.running) {
            hideBar.playFromStart();
        }
    }

    // looked up once per skin, a lookup parses the selector and collects a set
    private ScrollBar bar() {
        if (bar != null && bar.getParent() != null && scroll.getSkin() == barSkin) {
            return bar;
        }
        bar = null;
        barSkin = scroll.getSkin();
        for (Node node : scroll.lookupAll(".scroll-bar")) {
            var orientation = horizontal ? Orientation.HORIZONTAL : Orientation.VERTICAL;
            if (node instanceof ScrollBar candidate && candidate.getOrientation() == orientation && candidate.getParent() != null) {
                bar = candidate;
                break;
            }
        }
        return bar;
    }

    private void fade(Node node, double opacity, Duration duration) {
        if (node == null) {
            return;
        }
        barFade.stop();
        if (!Motion.isOn(node)) {
            node.setOpacity(opacity);
            return;
        }
        barFade.setNode(node);
        barFade.setDuration(duration);
        barFade.setFromValue(node.getOpacity());
        barFade.setToValue(opacity);
        barFade.playFromStart();
    }

    private static double range(ScrollPane scroll) {
        var content = scroll.getContent();
        if (content == null || scroll.getViewportBounds() == null) {
            return 0;
        }
        return Math.max(0, content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    private static double widthRange(ScrollPane scroll) {
        var content = scroll.getContent();
        if (content == null || scroll.getViewportBounds() == null) {
            return 0;
        }
        return Math.max(0, content.getLayoutBounds().getWidth() - scroll.getViewportBounds().getWidth());
    }

    /**
     * Decelerates like the platforms do, a velocity that falls to 1/e in about a third of a second
     */
    private class Fling extends AnimationTimer {

        void start(double velocity) {
            this.velocity = velocity;
            last = System.nanoTime();
            running = true;
            start();
        }

        @Override
        public void stop() {
            super.stop();
            if (running) {
                running = false;
                hideBar.playFromStart();
            }
        }

        @Override
        public void handle(long now) {
            double seconds = (now - last) * 1E-9;
            last = now;
            boolean moved = scroll.getScene() != null && scrollBy(velocity * seconds, false);
            if (moved && atEdge(velocity) && bouncesAt(velocity)) {
                stop();
                absorb(velocity);
                return;
            }
            velocity *= Math.exp(-seconds / FLING_TIME_CONSTANT_SECONDS);
            if (!moved || Math.abs(velocity) < MIN_FLING_END) {
                stop();
            }
        }

        double velocity;
        long last;
        boolean running;

    }

    private final ScrollPane scroll;
    private final boolean horizontal;
    private final EventHandler<MouseEvent> endDrag = MouseEvent::consume;
    private final Fling fling = new Fling();
    private final SpringTransition bounce = new SpringTransition(BOUNCE_PRECISION, this::bounced);
    private final Translate shift = new Translate();
    private final Scale stretch = new Scale();
    private final FadeTransition barFade = new FadeTransition();
    private final PauseTransition hideBar = new PauseTransition(BAR_VISIBLE_AFTER);
    private final long[] sampleTimes = new long[SAMPLES];
    private final double[] samplePositions = new double[SAMPLES];
    private int sampleStart;
    private int sampleCount;
    private ScrollBar bar;
    private Skin<?> barSkin;
    private Pull pull;
    private double start = Double.NaN;
    private double startAcross;
    private double lastY;
    private double pulled;
    // finger pixels past an edge, negative before the start
    private double past;
    // what shows past an edge, see showOverscroll
    private double overscroll;
    private double bounceSide;
    private Node overscrolled;
    private boolean dragging;

    private static final long VELOCITY_WINDOW_NANOS = 100_000_000;
    // drag events within the window, a 120 Hz screen delivers about 12
    private static final int SAMPLES = 32;
    private static final double MIN_FLING = 300;
    private static final double MAX_FLING = 8000;
    private static final double MIN_FLING_END = 20;
    private static final double TAP_STOPS_FLING = 100;
    private static final double FLING_TIME_CONSTANT_SECONDS = 0.325;
    private static final Duration BAR_FADE_IN = Motion.SHORT;
    private static final Duration BAR_FADE_OUT = Motion.LONG;
    private static final Duration BAR_VISIBLE_AFTER = Duration.millis(600);
    // UIScrollView's rubber band constant
    private static final double RUBBER_BAND = 0.55;
    // the inverse goes to infinity at a whole viewport
    private static final double MAX_RUBBER_BAND_FRACTION = 0.99;
    // [px/s] about 90 px past the edge with the bounce spring, a faster fling would throw the content far out
    private static final double MAX_BOUNCE_VELOCITY = 4000;
    private static final double BOUNCE_PRECISION = 0.5;
    // AOSP EdgeEffect (Android 12): LINEAR_STRETCH_INTENSITY, EXP_STRETCH_INTENSITY,
    // SCROLL_DIST_AFFECTED_BY_EXP_STRETCH and ON_ABSORB_VELOCITY_ADJUSTMENT, the latter scales the
    // fling's px/s into the start velocity of a spring that runs in pixels (mDistance * mHeight)
    private static final double STRETCH_LINEAR = 0.016;
    private static final double STRETCH_EXPONENTIAL = 0.016;
    private static final double STRETCH_EXPONENTIAL_DISTANCE = 0.33;
    static final double ABSORB_VELOCITY_FACTOR = 13;

}

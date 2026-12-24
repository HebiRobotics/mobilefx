package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.shape.Rectangle;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.List;
import java.util.function.LongSupplier;

/**
 * The pages of a {@link Pager} side by side, each as large as the pager. A release comes to rest on the page before or
 * after the finger, as a paged UIScrollView does on iOS. On Android HorizontalPager's snap does the same. A page set by
 * code moves to that page on the same spring, and cross-fades in place under {@link MobileTheme.Animations#CROSS_FADE}.
 * The arrow keys and a sideways scroll move the pager a page on.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
@Reachable(condition = Pager.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class PagerSkin extends MotionSkin<Pager> {

    public PagerSkin(Pager control) {
        super(control);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        position = Math.max(0, control.getSelectedIndex());
        claimDrags();
        rebuild();
        registerListChangeListener(control.getPages(), change -> rebuild());
        registerChangeListener(control.pannableProperty(), obs -> claimDrags());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling) {
                if (Motion.isCrossFade(control)) {
                    crossFade(control.getSelectedIndex());
                } else {
                    moveTo(control.getSelectedIndex(), 0);
                }
            }
        });
        control.addEventFilter(MouseEvent.ANY, onMouse);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
        control.addEventHandler(ScrollEvent.SCROLL, onScroll);
    }

    @Override
    public void dispose() {
        stopMotion();
        getSkinnable().removeEventFilter(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().removeEventHandler(ScrollEvent.SCROLL, onScroll);
        getSkinnable().setClip(null);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Node page : getPages()) {
            width = Math.max(width, page.minWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (Node page : getPages()) {
            height = Math.max(height, page.minHeight(-1));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Node page : getPages()) {
            width = Math.max(width, page.prefWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (Node page : getPages()) {
            height = Math.max(height, page.prefHeight(-1));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        if (!tracking && !isMoving()) {
            double rest = clamp(position);
            if (rest != position) {
                position = rest;
                select(rest);
            }
        }
        place();
    }

    // Every page at the full size, with the ones out of sight hidden. Past the first or the last page only on iOS, as
    // UIScrollView's rubber band.
    private void place() {
        var pages = getPages();
        double rest = clamp(position);
        double past = (position - rest) * width;
        double shift = past == 0 || width <= 0 ? 0 : -Scrolling.computeRubberBand(past, width);
        for (int i = 0; i < pages.size(); i++) {
            var page = pages.get(i);
            double left = page == fadingOut ? 0 : (i - rest) * width + shift;
            page.setVisible(page == fadingOut || left < width && left + width > 0);
            page.resizeRelocate(snapPositionX(x + left), y, width, height);
        }
    }

    private void rebuild() {
        finishFade();
        getChildren().setAll(getPages());
        getSkinnable().requestLayout();
    }

    private void claimDrags() {
        if (getSkinnable().isPannable()) {
            Scrolling.claimDrags(getSkinnable(), Orientation.HORIZONTAL, this::isAtEdge);
        } else {
            getSkinnable().getProperties().remove(Scrolling.class);
        }
    }

    private void handle(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || getPages().isEmpty() || !getSkinnable().isPannable()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            // a press catches a moving pager where it is
            caught = isMoving() || position != clamp(position);
            spring.stop();
            finishFade();
            pressX = event.getSceneX();
            downX = pressX;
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
            if (wasTracking && width > 0) {
                finishDrag(-finger.getReleaseVelocity(nanoTime.getAsLong(), getMotion()) / width, -(event.getSceneX() - downX) / width);
            } else {
                finishDrag(0, 0);
            }
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (Double.isNaN(pressX) || width <= 0) {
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
                // the page's own, which scrolls, or that of a control on the page
                pressX = Double.NaN;
                finishDrag(0, 0);
                return;
            }
            tracking = true;
            pressX = sceneX;
            pressPosition = position;
        } else {
            event.consume();
        }
        finger.addSample(nanoTime.getAsLong(), sceneX);
        double next = pressPosition - (sceneX - pressX) / width;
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

    // Sideways only, such as a trackpad or Shift and the wheel. A vertical wheel scrolls the page around it.
    private void handle(ScrollEvent event) {
        if (event.isDirect() || event.isInertia() || Math.abs(event.getDeltaX()) <= Math.abs(event.getDeltaY())) {
            return;
        }
        step(event.getDeltaX() < 0 ? 1 : -1);
        event.consume();
    }

    // a page on from the one it is heading to
    private void step(int direction) {
        if (!getPages().isEmpty() && !tracking) {
            getSkinnable().setSelectedIndex((int) clamp(getSkinnable().getSelectedIndex() + direction));
        }
    }

    private void onCanceled() {
        if (Gestures.isCanceling(this)) {
            return;
        }
        pressX = Double.NaN;
        if (tracking) {
            tracking = false;
            finishDrag(0, 0);
        }
    }

    /**
     * Comes to rest on the page before or after the finger after a release
     *
     * @param velocity [pages/s] positive toward the last page
     * @param travel   [pages] of the finger since the press, positive toward the last page
     */
    private void finishDrag(double velocity, double travel) {
        if (getMotion().isAndroid() && Math.abs(velocity * width) <= MIN_FLING) {
            moveTo(computeSlowTarget(position, travel, width), velocity);
        } else {
            moveTo(Motion.computePageTarget(getMotion(), position, velocity, width, MIN_FLING), velocity);
        }
    }

    /**
     * Where a release below a fling comes to rest on Android, as Compose's calculateFinalSnappingBound. It goes on in
     * the finger's direction past half a page of travel. From 56 dp it goes back to the page behind the finger.
     * Otherwise it goes to the nearer page.
     *
     * @param at     [pages] the position at the release
     * @param travel [pages] of the finger since the press, positive toward the last page
     * @param width  [px] of a page
     */
    static double computeSlowTarget(double at, double travel, double width) {
        double pages = Math.abs(travel);
        if (pages - Math.floor(pages) > 0.5) {
            return travel > 0 ? Math.ceil(at) : Math.floor(at);
        } else if (pages * width >= Math.min(POSITION_THRESHOLD, width / 2)) {
            return travel > 0 ? Math.floor(at) : Math.ceil(at);
        } else {
            return Math.round(at);
        }
    }

    /**
     * Makes the page at the position the current one and moves to that page, at once without motion.
     *
     * @param velocity [pages/s] that the spring starts with
     */
    private void moveTo(double target, double velocity) {
        stopMotion();
        if (width <= 0) {
            // before the first layout, which clamps it
            show(target);
            return;
        }
        double rest = clamp(target);
        select(rest);
        if (!isAnimated() || rest == position) {
            show(rest);
            return;
        }
        spring.setValue(position);
        spring.animateTo(rest, getMotion().isIos() ? Motion.PAGER : Motion.PAGER_COMPOSE, velocity);
    }

    // UIKit's cross-fade in place of the slide, as for the shell's pages
    private void crossFade(int target) {
        stopMotion();
        int from = (int) Math.round(clamp(position));
        if (width <= 0 || getPages().isEmpty()) {
            show(target);
            return;
        }
        double rest = clamp(target);
        select(rest);
        show(rest);
        if (from == rest) {
            return;
        }
        fadingOut = getPages().get(from);
        fadingIn = getPages().get((int) rest);
        fadingIn.setOpacity(0);
        place();
        fade = new Timeline(new KeyFrame(Motion.PAGE_CROSS_FADE,
                new KeyValue(fadingIn.opacityProperty(), 1, Interpolator.EASE_BOTH),
                new KeyValue(fadingOut.opacityProperty(), 0, Interpolator.EASE_BOTH)));
        fade.setOnFinished(event -> finishFade());
        fade.play();
    }

    private void finishFade() {
        if (fade == null) {
            return;
        }
        fade.stop();
        fade = null;
        fadingIn.setOpacity(1);
        fadingOut.setOpacity(1);
        fadingIn = null;
        fadingOut = null;
        place();
    }

    private void stopMotion() {
        spring.stop();
        finishFade();
    }

    // whether the pager is at rest on the last page for a drag toward the end, or on the first page for a drag toward
    // the start
    private boolean isAtEdge(double toward) {
        return !tracking && !caught && !isMoving() && (toward > 0 ? position >= getPages().size() - 1 : position <= 0);
    }

    private boolean isMoving() {
        return spring.getStatus() == Animation.Status.RUNNING || fade != null;
    }

    private void show(double position) {
        this.position = position;
        place();
    }

    private void select(double position) {
        settling = true;
        getSkinnable().setSelectedIndex((int) Math.round(position));
        settling = false;
    }

    private double clamp(double position) {
        return Math.max(0, Math.min(getPages().size() - 1, position));
    }

    private List<Node> getPages() {
        return getSkinnable().getPages();
    }

    private final SpringTransition spring = new SpringTransition(PRECISION, this::show);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final EventHandler<KeyEvent> onKey = this::handle;
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    // in pages from the first one, past 0 or the last only while a finger pulls on iOS
    private double position;
    private boolean settling;
    private boolean tracking;
    // the press stopped it while it moved or stood past an end, so the drag stays here even at an edge
    private boolean caught;
    private double pressX = Double.NaN;
    // [scene px] of the press, which moves on past the slop
    private double downX;
    private double pressY;
    private double pressPosition;
    private long pressNanos;
    private final DragVelocity finger = new DragVelocity(Orientation.HORIZONTAL);
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private Timeline fade;
    private Node fadingIn;
    private Node fadingOut;
    private double x;
    private double y;
    private double width;
    private double height;

    // [px/s] Compose's MinFlingVelocityDp of 400 dp/s, from which a release snaps on in its direction
    // (SnapFlingBehavior.kt, used by calculateFinalSnappingItem in LazyListSnapLayoutInfoProvider.kt, androidx-main
    // 53bc2d6e)
    static final double MIN_FLING = 400;
    // [px] Compose's DefaultPositionThreshold of 56 dp, from which a slower release goes back to the page behind the
    // finger (PagerState.kt, used by calculateFinalSnappingBound in PagerSnapLayoutInfoProvider.kt, androidx-main
    // 53bc2d6e)
    static final double POSITION_THRESHOLD = 56;
    // of the position in pages
    private static final double PRECISION = 0.001;

}

package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Skin;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongSupplier;

/**
 * Finger scrolling for a ScrollPane, for the cells of a ListView ({@link ScrollingListViewSkin}), and for the rows of a
 * menu in the scene ({@link MenuRows}). It works with the mouse drags that JavaFX synthesizes from touch:
 * <ul>
 * <li>Scrolling starts once a drag along the axis passes the touch slop. After the release the content continues like a
 * fling on the platform.</li>
 * <li>A press during a fling stops the fling and does not count as a tap</li>
 * <li>A pressed row or button is released once the drag scrolls ({@link Gestures#CANCELED}). With -mobile-motion ios a
 * control keeps the touch if the finger rested on it, as in UIScrollView.</li>
 * <li>Direct (touch) scroll events are dropped, because they would scroll a second time. The mouse wheel still
 * works.</li>
 * <li>The scroll bar only shows while the content moves</li>
 * </ul>
 * <p>
 * If a list is inside another scroller with the same direction, such as a list in a sheet, the list scrolls if the rows
 * overflow. Otherwise the outer scroller gets the drag. The outer scroller also gets a drag that starts while the list
 * is already at the end in that direction. On Android the list keeps the drag in that case and passes on what is left
 * to the nearest outer scroller, which stops at its edges. This is the nested scrolling of Compose, and it works the
 * same with every motion scheme.
 * <p>
 * Past an edge the content moves like on the platform of the theme:
 * <ul>
 * <li>-mobile-motion ios: the rubber band and the bounce of UIScrollView, also for a list that is shorter than the
 * screen</li>
 * <li>-mobile-motion android: the stretch of EdgeEffect in Android 12, only if the content overflows</li>
 * </ul>
 * A fling that hits the edge carries the speed into this effect. Without a skin of the themes, the platform comes from
 * {@link MobileTheme#getPlatform}.
 *
 * @author Florian Enner
 * @since 24 Dec 2026
 */
public class FingerScroller {

    public interface PullHandler {

        /**
         * @param pixels distance that the finger pulled down past the top. The value is negative if the finger is above
         *               the start of the pull. At minus {@link #getPullUpRange} the pull ends, and the content scrolls from
         *               there.
         */
        void onPulled(double pixels);

        /**
         * @param pixels         distance of the pull when the finger lifted
         * @param pixelsPerSecond downward speed of the finger when it lifted
         */
        void onReleased(double pixels, double pixelsPerSecond);

        /**
         * Called when the finger leaves without lifting, for example because another gesture took over. The pull should
         * go back without triggering an action. By default this calls {@link #onReleased} with zeros.
         *
         * @param pixels distance of the pull when the finger left
         */
        default void onCanceled(double pixels) {
            onReleased(0, 0);
        }

        /**
         * [px] distance that a drag up moves the pull before the content scrolls, for example for a sheet below its
         * largest detent. The default is 0.
         */
        default double getPullUpRange() {
            return 0;
        }

    }

    public static FingerScroller install(ScrollPane scroll) {
        return install(scroll, false);
    }

    /**
     * Installs horizontal scrolling, for example for a row of chips
     */
    public static FingerScroller installHorizontal(ScrollPane scroll) {
        return install(scroll, true);
    }

    // One per pane, so the skin of the theme finds the one that a sheet or a pull to refresh has installed.
    private static FingerScroller install(ScrollPane scroll, boolean horizontal) {
        var installed = findOrUninstall(scroll, horizontal);
        return installed != null ? installed : new FingerScroller(scroll, horizontal, new PaneTarget(scroll, horizontal));
    }

    static FingerScroller install(ScrollingListViewSkin<?> skin) {
        var flow = skin.getFlow();
        var installed = findOrUninstall(flow, !flow.isVertical());
        return installed != null ? installed : new FingerScroller(flow, !flow.isVertical(), new FlowTarget(skin));
    }

    // the rows of a menu in the scene
    static FingerScroller install(MenuRows rows) {
        var installed = findOrUninstall(rows, false);
        return installed != null ? installed : new FingerScroller(rows, false, new RowsTarget(rows));
    }

    private static FingerScroller findOrUninstall(Region scroll, boolean horizontal) {
        if (scroll.getProperties().get(Scrolling.class) instanceof FingerScroller installed) {
            if (installed.horizontal == horizontal) {
                return installed;
            }
            installed.uninstall();
        }
        return null;
    }

    /**
     * The scroller for a pane that may show both bars, such as a plot in a page. It is horizontal while the content
     * only overflows in that direction. A scroller with a pull or a rest position stays as it is.
     */
    FingerScroller switchDirection(ScrollPane scroll, boolean sideways) {
        if (sideways == horizontal || pull != null || snap != null || scroll.getProperties().get(Scrolling.class) != this) {
            return this;
        }
        var along = install(scroll, sideways);
        along.textField = textField;
        // the finger still scrolls the pane, but uninstall made the bar of the old direction opaque again
        hideBarNow.invalidated(null);
        return along;
    }

    /**
     * Whether the pane is a text field, which has no overscroll on Android. What a drag or a fling has left at an edge
     * is dropped if the outer scroller can't take it, as in a Compose text field (TextFieldScroll.android.kt). On iOS a
     * text that fits does not bounce, as in UITextView, where alwaysBounceVertical is off.
     */
    FingerScroller setTextField(boolean value) {
        textField = value;
        return this;
    }

    /**
     * Sends drags down at the top to the handler, for example to drag a sheet away. Drags up also go to the handler
     * first, as far as {@link PullHandler#getPullUpRange}. After that the content scrolls.
     */
    public FingerScroller setPullHandler(PullHandler pull) {
        this.pull = pull;
        return this;
    }

    /**
     * Removes the pull handler, unless another one has already replaced it. For example, the app may keep a BottomSheet
     * with a list, and the list would otherwise still drag the old sheet.
     */
    void removePullHandler(PullHandler pull) {
        if (this.pull == pull) {
            this.pull = null;
            pulled = 0;
        }
    }

    boolean isHorizontal() {
        return horizontal;
    }

    PullHandler getPull() {
        return pull;
    }

    /**
     * Sets where the content comes to rest after the finger lifts without a fling, or after a fling ran out. For
     * example, a large title is either shown completely or not at all.
     *
     * @param snap   gets the scroll offset [px] and returns the offset at which the content comes to rest
     * @param height [px] of the top app bar that moves with the content, for the duration of the snap in the Views
     *               scheme
     */
    FingerScroller setSnap(DoubleUnaryOperator snap, DoubleSupplier height) {
        this.snap = snap;
        snapHeight = height;
        return this;
    }

    /**
     * Sets the callback for the speed that a fling had when it stopped at an edge, for example for a top app bar that
     * continues with this speed
     *
     * @param edgeFling [px/s] of the content, positive toward the end
     */
    FingerScroller onEdgeFling(DoubleConsumer edgeFling) {
        this.edgeFling = edgeFling;
        return this;
    }

    /**
     * Adds a handler for a bar that moves with the content, such as an exit always bottom app bar. The handler brings
     * the bar to rest, and the content itself stays where it is. Compose does this in onPostFling once the content is
     * done. There is one handler per bar, so a floating toolbar and a bottom app bar can both have one. Setting it
     * again replaces the old handler.
     *
     * @param barSettle [px/s] gets the speed that was left when an edge stopped a fling or a drag, positive toward the
     *                  end, otherwise 0
     */
    FingerScroller addBarSnapHandler(Object bar, DoubleConsumer barSettle) {
        barSettles.put(bar, barSettle);
        return this;
    }

    // removes the handler of a bar that no longer follows the scroll, such as a replaced floating toolbar, without
    // installing a scroller
    static void removeBarSnapHandler(ScrollPane scroll, Object bar) {
        if (scroll.getProperties().get(Scrolling.class) instanceof FingerScroller installed) {
            installed.barSettles.remove(bar);
        }
    }

    private FingerScroller(Region scroll, boolean horizontal, Target target) {
        this.scroll = scroll;
        this.horizontal = horizontal;
        this.target = target;
        finger = new DragVelocity(horizontal ? Orientation.HORIZONTAL : Orientation.VERTICAL);
        settle = new SpringTransition(BOUNCE_PRECISION, offset -> target.move(offset - target.getOffset()));
        toTop.setOnFinished(event -> finishScrollToTop());
        scroll.getProperties().put(Scrolling.class, this);
        if (scroll instanceof Control control) {
            control.skinProperty().addListener(hideBarNow);
        }
        hideBarNow.invalidated(null);
        addInputFilters(scroll);
    }

    /**
     * Sets a node beside the scroll that scrolls along, such as the large title of a list. Drags that start on it also
     * scroll, and it moves with the content past the top.
     */
    void setHeader(Node header) {
        if (this.header != null) {
            removeInputFilters(this.header);
            this.header.getTransforms().remove(shift);
        }
        this.header = header;
        if (header != null) {
            addInputFilters(header);
        }
    }

    private void addInputFilters(Node node) {
        node.addEventFilter(TouchEvent.TOUCH_PRESSED, onTouchPressed);
        node.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        node.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        node.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        node.addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, onEntered);
        node.addEventFilter(Gestures.CANCELED, onCanceled);
        node.addEventFilter(ScrollEvent.ANY, onScroll);
    }

    private void removeInputFilters(Node node) {
        node.removeEventFilter(TouchEvent.TOUCH_PRESSED, onTouchPressed);
        node.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        node.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        node.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        node.removeEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, onEntered);
        node.removeEventFilter(Gestures.CANCELED, onCanceled);
        node.removeEventFilter(ScrollEvent.ANY, onScroll);
    }

    /**
     * Removes the finger scrolling, for example when the skin that installed it is removed
     */
    void uninstall() {
        if (scroll.getProperties().get(Scrolling.class) != this) {
            return;
        }
        scroll.getProperties().remove(Scrolling.class);
        stopKeepingTextFocus();
        stopResampling();
        fling.stop();
        flingOn.stop();
        bounce.stop();
        settle.stop();
        toTop.stop();
        hideBar.stop();
        barFade.stop();
        releaseKeyboard(0);
        if (overscrolled != null) {
            overscrolled.getTransforms().removeAll(shift, stretch);
            overscrolled = null;
        }
        cache(null);
        var bar = findScrollBar();
        if (bar != null) {
            bar.setOpacity(1);
        }
        if (scroll instanceof Control control) {
            control.skinProperty().removeListener(hideBarNow);
        }
        removeInputFilters(scroll);
        setHeader(null);
        target.dispose();
    }

    /**
     * Stops a fling, a bounce, and a running drag, and puts the content back inside the edges. This is used for the
     * rows of a menu that are replaced, for example.
     */
    void stop() {
        fling.stop();
        flingOn.stop();
        bounce.stop();
        settle.stop();
        toTop.stop();
        start = Double.NaN;
        stopResampling();
        dragging = false;
        releaseKeyboard(0);
        past = 0;
        if (overscroll != 0) {
            showOverscroll(0);
        }
    }

    /**
     * Stops the animation to the position from {@link #setSnap}, because the app jumps somewhere else
     */
    void stopSnap() {
        settle.stop();
    }

    /**
     * Scrolls the content back to the top, also while it moves. Used for a tap on the status bar on iOS.
     */
    void scrollToTop() {
        stop();
        double offset = target.getOffset();
        if (horizontal || offset <= 0) {
            return;
        }
        showBar();
        if (!Motion.isAnimated(scroll)) {
            target.move(-offset);
            finishScrollToTop();
            return;
        }
        aboveTop = offset;
        toTop.start(offset);
    }

    private void moveTowardTop(double above) {
        target.move(above - aboveTop);
        aboveTop = above;
    }

    // the estimated position of a list may end short of the top
    private void finishScrollToTop() {
        if (scroll instanceof ScrollingVirtualFlow<?> flow) {
            flow.setPosition(0);
        }
    }

    /**
     * Whether the current or last press scrolled or stopped a fling, so the release does not select a row
     */
    boolean hasScrolledSincePress() {
        return scrolled;
    }

    /**
     * Whether a finger drags the content now, also one that holds it still
     */
    boolean isDragged() {
        return dragging;
    }

    private boolean isMoving() {
        return (fling.running && Math.abs(fling.velocity) > TAP_STOPS_FLING)
                || (bounce.getStatus() == Animation.Status.RUNNING && Math.abs(bounce.getVelocity()) > TAP_STOPS_FLING)
                // content past an end is on its way back, however slow at its turn
                || overscroll != 0;
    }

    // Glass sends the touch before the mouse press, so the touch arrives while the content still moves. A control that
    // reads touches, such as Drag, would react to the press that stops the content and light up. Controls in UIKit and
    // Compose don't light up under a press that stops a scroller.
    private void onTouchPressed(TouchEvent event) {
        if (event.getTouchCount() == 1 && !leavesDragToOuter() && isMoving()) {
            event.consume();
        }
    }

    private void onMousePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        keepTextFocus(event);
        nested = isInsideNested(event);
        // A press on an inner list or on a node that claims the drags also stops the content, as UIKit and Compose do
        // on touch-down. The drag decides whether the content follows.
        if (leavesDragToOuter()) {
            start = Double.NaN;
            scrolled = false;
            return;
        }
        boolean wasFlinging = isMoving();
        caught = fling.running || settle.getStatus() == Animation.Status.RUNNING;
        fling.stop();
        flingOn.stop();
        // the finger catches a bounce where it is
        bounce.stop();
        settle.stop();
        toTop.stop();
        updatePlatform();
        past = android ? overscroll : Scrolling.computeRubberBandOvershoot(overscroll, getViewportLength());
        start = getPositionOnScrollAxis(event);
        startAcross = getPositionOnCrossAxis(event);
        lastY = start;
        stopResampling();
        dragging = false;
        scrolled = wasFlinging;
        // a pull or a keyboard drag that never got a release, e.g., because the app went to the background
        cancelPull();
        releaseKeyboard(0);
        pressNanos = nanoTime.getAsLong();
        finger.press(pressNanos, start, event.isSynthesized());
        touchClock = Long.MAX_VALUE;
        sampleAges = 0;
        updateTouchClock(event);
        if (wasFlinging) {
            event.consume();
        }
    }

    // ScrollPaneBehavior focuses the pane at the press, which would take the focus and the keyboard away from a text
    // that is being edited. A drag that scrolls the page keeps both on Android (seen on Android 13) and in UIKit and
    // SwiftUI (iOS 27). The press is therefore consumed below the pane, as the behavior would consume it. The
    // pane takes the focus when a tap lifts, which hides the keyboard.
    private void keepTextFocus(MouseEvent event) {
        stopKeepingTextFocus();
        focusAtLift = false;
        var scene = scroll.getScene();
        if (!event.isSynthesized() || !(scroll instanceof ScrollPane) || scene == null
                || !(scene.getFocusOwner() instanceof TextInputControl text)) {
            return;
        }
        for (Node node = event.getTarget() instanceof Node at ? at : null; node != null && node != text; node = node.getParent()) {
            if (node.getParent() == scroll) {
                keptOn = node;
                node.addEventHandler(MouseEvent.MOUSE_PRESSED, keepFocus);
                return;
            }
        }
    }

    // InputTraits.setKeyboardDismissMode, set on a ScrollPane or on the ListView of a list. A native view resigns first
    // responder, and here the root takes the focus. This does not happen if the host hands the keyboard to the finger
    // or if the drag moves the keyboard. The scroll pane of a text area is skipped, because it scrolls the text.
    private void dismissKeyboard(MouseEvent event) {
        var scene = scroll.getScene();
        var owner = scene == null ? null : scene.getFocusOwner();
        Node traits = scroll instanceof ScrollPane ? scroll : scroll instanceof ScrollingVirtualFlow<?> ? scroll.getParent() : null;
        var mode = traits == null ? KeyboardDismissMode.NONE : InputTraits.getEffectiveKeyboardDismissMode(traits);
        if (!event.isSynthesized() || mode == KeyboardDismissMode.NONE || isInText(scroll) || owner == null
                || !KeyboardPadding.takesText(owner)) {
            return;
        }
        // imeNestedScroll in Compose can also open the keyboard again after it was closed for the focused field
        var root = MobileRoot.of(scroll);
        if (mode == KeyboardDismissMode.INTERACTIVE && MobileTheme.getSystemKeyboardScroll() != null && root != null) {
            keyboardScroll = MobileTheme.getSystemKeyboardScroll();
            keyboardAt = root.getHostKeyboardOverlap();
            keyboardShown = Math.max(keyboardAt, keyboardScroll.getShownOverlap());
            keyboardMoved = false;
        } else if (MobileTheme.hasKeyboard(owner) && (mode != KeyboardDismissMode.INTERACTIVE || !MobileTheme.handKeyboardToFinger())) {
            scene.getRoot().requestFocus();
        }
    }

    // As WindowInsetsNestedScrollConnection in Compose. The keyboard gets the whole step, also the part past the end.
    private void moveKeyboard(double pixels) {
        keyboardAt = Math.max(0, Math.min(keyboardShown, keyboardAt + pixels));
        keyboardMoved = true;
        keyboardScroll.moveBy(pixels);
    }

    /**
     * Releases a keyboard that was moved by the drag. A release toward hidden passes the speed to the keyboard if it is
     * still up. A release toward shown only does so at the end of the content. Otherwise the keyboard goes to the
     * nearer state. This matches onPreFling and onPostFling in Compose.
     *
     * @param velocity [px/s] of the content, positive toward the end
     * @return [px/s] the speed that is left for the content
     */
    private double releaseKeyboard(double velocity) {
        var released = keyboardScroll;
        keyboardScroll = null;
        if (released == null || !keyboardMoved) {
            return velocity;
        }
        // Compose caps the release at maximumFlingVelocity before onPreFling, so the host spline sees the same speed
        velocity = Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity));
        boolean takes = velocity < 0 ? keyboardAt > 0 : !target.overflows() || target.isAtEdge(1);
        released.release(takes || velocity < 0 ? velocity : 0);
        if (takes && velocity < 0) {
            flingPastKeyboard(velocity);
        }
        return takes ? 0 : velocity;
    }

    // As onPreFling in Compose. If the spline moves the keyboard past hidden, the keyboard stops at hidden, and the
    // content flings on with the speed that is left. The spline of the host uses the same curve.
    private void flingPastKeyboard(double velocity) {
        double way = Motion.SCROLL_SPLINE.computeDistance(velocity);
        if (-way <= keyboardAt) {
            return;
        }
        double before = 0;
        double after = Motion.SCROLL_SPLINE.computeDuration(way);
        for (int i = 0; i < 32; i++) {
            double seconds = (before + after) / 2;
            if (-Motion.SCROLL_SPLINE.computePosition(way, seconds) < keyboardAt) {
                before = seconds;
            } else {
                after = seconds;
            }
        }
        // the position is clamped before the release, so a crossing before SPEED_SECONDS uses the shorter time span
        double from = Math.max(0, after - FlingTransition.SPEED_SECONDS);
        pastKeyboard = after == from ? velocity
                : (Motion.SCROLL_SPLINE.computePosition(way, after) - Motion.SCROLL_SPLINE.computePosition(way, from)) / (after - from);
        flingOn.start(Duration.seconds(after));
    }

    private static boolean isInText(Node node) {
        for (Node at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof TextInputControl) {
                return true;
            }
        }
        return false;
    }

    private void stopKeepingTextFocus() {
        if (keptOn != null) {
            keptOn.removeEventHandler(MouseEvent.MOUSE_PRESSED, keepFocus);
            keptOn = null;
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (Double.isNaN(start)) {
            return;
        }
        double y = getPositionOnScrollAxis(event);
        updateTouchClock(event);
        if (!dragging) {
            double dy = Math.abs(y - start);
            if (dy <= Gestures.TOUCH_SLOP || dy < Math.abs(getPositionOnCrossAxis(event) - startAcross)) {
                return;
            }
            // An inner list keeps the drag, unless the drag starts at the end of the list in that direction. With the
            // motion of UIKit the content here then moves, also past the edge, as measured on an iPhone. On Android
            // the list keeps the drag even at the end. This follows Compose, where the child that gets the touch owns
            // the gesture and passes the rest on (outer). With Views on Android 13 the parent takes the drag.
            // A control that caught the touch since the press also keeps the drag, such as a range slider once the
            // thumb is dragged. If the press stopped a fling, it never reached these nodes, so the content follows the
            // finger. UIScrollView and scrollable in Compose also keep following the touch that caught them.
            double toward = start - y;
            var below = (Node) event.getSource();
            if (!scrolled && (Scrolling.isClaimed(event.getTarget() instanceof Node node ? node : null, below, horizontal, toward)
                    || nested && (!target.overflows() || android))) {
                start = Double.NaN;
                snapAfterTap();
                return;
            }
            // the control keeps the touch, unless the press stopped a fling and never reached the control
            if (!android && !scrolled && Gestures.isKeptByControl(event.getTarget(), below, nanoTime.getAsLong() - pressNanos)) {
                onCanceled();
                return;
            }
            dragging = true;
            scrolled = true;
            focusAtLift = false;
            dismissKeyboard(event);
            lastY = y;
            showBar();
            // the row or button under the finger releases the press, like a cell once UIScrollView or an Android
            // scroller takes the touch
            Gestures.cancelPress(this, event.getTarget(), below);
            startResampling();
        }
        if (!resampling) {
            scrollBy(lastY - y, true);
        }
        lastY = y;
        finger.addSample(nanoTime.getAsLong(), y);
    }

    // The offset from the touch clock to nanoTime, computed from the newest sample at each event of the drag. A handler
    // always runs some time after the sample, so the smallest difference is the closest to zero delay.
    private void updateTouchClock(MouseEvent event) {
        var touch = resamples && event.isSynthesized() ? MobileTheme.getSystemTouchSamples() : null;
        if (touch != null && touch.nanos.length > 0) {
            touchClock = Math.min(touchClock, nanoTime.getAsLong() - touch.nanos[touch.nanos.length - 1]);
        }
    }

    // iOS does not deliver the touch samples in sync with the frames. At slow speeds a frame got no sample and the next
    // one got two, so the content moved by 0 and 2 pixels. Each frame therefore moves the content to where the finger
    // was shortly before, as InputConsumer does for every app on Android. The mouse events only record the samples for
    // the release.
    private void startResampling() {
        var touch = touchClock != Long.MAX_VALUE ? MobileTheme.getSystemTouchSamples() : null;
        if (touch == null || touch.nanos.length == 0) {
            return;
        }
        shown = computeFingerPosition(touch, toTouchClockNanos(nanoTime.getAsLong()), RESAMPLE_LATENCY);
        resampling = true;
        resample.start();
    }

    private void stopResampling() {
        if (resampling) {
            resampling = false;
            resample.stop();
        }
    }

    /**
     * Moves the content to where the finger was shortly before the frame. Does nothing unless a drag is resampled.
     *
     * @param nanos of the frame, on the clock of {@link #nanoTime}
     */
    void scrollToResampledFinger(long nanos) {
        var touch = resampling ? MobileTheme.getSystemTouchSamples() : null;
        if (touch == null || touch.nanos.length == 0) {
            return;
        }
        double at = computeFingerPosition(touch, toTouchClockNanos(nanos), resampleLatency(touch));
        scrollBy(shown - at, true);
        shown = at;
    }

    // [ns] The time of the frame on the touch clock. The start of a pulse jitters, so this is the frame time of the
    // system if there is one. Otherwise the time is converted with touchClock.
    private long toTouchClockNanos(long nanos) {
        long frame = MobileTheme.getSystemFrameNanos();
        return frame != 0 ? frame : nanos - touchClock;
    }

    // [ns] How long before the frame time of the system the shown finger position is. This is the smallest age of the
    // newest sample in the last frames, plus RESAMPLE_MARGIN. On iOS 27 (iPhone 14 Pro) the sample was 12 to 15 ms old
    // in every frame. The 5 ms of Android would predict 7 to 10 ms in each frame, and a frame with a late sample stood
    // still. Without a frame time this is RESAMPLE_LATENCY.
    private long resampleLatency(TouchSamples touch) {
        long frame = MobileTheme.getSystemFrameNanos();
        if (frame == 0) {
            return RESAMPLE_LATENCY;
        }
        sampleAge[sampleAges++ % sampleAge.length] = frame - touch.nanos[touch.nanos.length - 1];
        if (sampleAges == 2 * sampleAge.length) {
            sampleAges = sampleAge.length;
        }
        long least = Long.MAX_VALUE;
        for (int i = Math.min(sampleAges, sampleAge.length) - 1; i >= 0; i--) {
            least = Math.min(least, sampleAge[i]);
        }
        return least + RESAMPLE_MARGIN;
    }

    /**
     * The position of the finger at the time minus the latency, as in InputConsumer::resampleTouchState. It is
     * interpolated between the two samples around that time, or predicted from the last two samples by at most
     * RESAMPLE_MAX_PREDICTION. Android also limits the prediction to half the gap between the samples, but a 120 Hz
     * finger would outrun that in a frame without a sample.
     *
     * @param nanos   on the clock of the touch samples
     * @param latency [ns]
     * @return [scene px] along the axis
     */
    private double computeFingerPosition(TouchSamples touch, long nanos, long latency) {
        long[] times = touch.nanos;
        double[] positions = horizontal ? touch.x : touch.y;
        long at = nanos - latency;
        int i = times.length - 1;
        while (i > 0 && times[i] > at) {
            i--;
        }
        if (times[i] > at) {
            return positions[0];
        }
        if (i < times.length - 1) {
            long delta = times[i + 1] - times[i];
            return delta < RESAMPLE_MIN_DELTA ? positions[i]
                    : positions[i] + (positions[i + 1] - positions[i]) * (at - times[i]) / delta;
        }
        long delta = i > 0 ? times[i] - times[i - 1] : 0;
        if (delta < RESAMPLE_MIN_DELTA || delta > RESAMPLE_MAX_DELTA) {
            return positions[i];
        }
        long until = Math.min(at, times[i] + RESAMPLE_MAX_PREDICTION);
        return positions[i] + (positions[i] - positions[i - 1]) * (until - times[i]) / delta;
    }

    private void onMouseReleased(MouseEvent event) {
        if (event.getButton() == MouseButton.PRIMARY) {
            stopKeepingTextFocus();
            if (focusAtLift) {
                focusAtLift = false;
                scroll.requestFocus();
            }
        }
        if (Double.isNaN(start) || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        start = Double.NaN;
        if (!dragging) {
            snapAfterTap();
            return;
        }
        dragging = false;
        if (resampling) {
            stopResampling();
            // the distance to the last sample that the frames have not shown yet
            var touch = MobileTheme.getSystemTouchSamples();
            if (touch != null && touch.nanos.length > 0) {
                scrollBy(shown - (horizontal ? touch.x : touch.y)[touch.nanos.length - 1], true);
            }
        }
        // [px/s] of the content, positive when scrolling down
        double velocity = releaseKeyboard(-finger.getReleaseVelocity(nanoTime.getAsLong(), android ? Motion.Style.ANDROID : Motion.Style.IOS));
        // The bars also snap after a stretch. applyToFling in Compose flings on into the edge, and the bars get that
        // speed.
        double intoEdge = pulled == 0 && velocity * overscroll > 0 ? velocity : 0;
        if (springBack(velocity)) {
            for (DoubleConsumer barSettle : barSettles.values()) {
                barSettle.accept(intoEdge);
            }
            return;
        }
        var outer = findOuter();
        if (outer != null && outer.springBack(velocity)) {
            hideBar.start(BAR_VISIBLE_AFTER);
        } else if (Math.abs(velocity) > getMinFlingVelocity()) {
            fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
        } else {
            snapToRest(velocity);
            // such as a top app bar moved halfway by the drag, which Compose's onPostFling brings to rest
            if (outer != null) {
                outer.snapToRest(velocity);
            }
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    /**
     * Lets a pull or a stretch go back after the finger lifted. Returns false if there is neither.
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private boolean springBack(double velocity) {
        boolean pulling = pulled != 0;
        // a stretch that the pull released recedes already
        boolean stretched = pulling ? past != 0 : overscroll != 0;
        if (pulling) {
            double pixels = pulled;
            pulled = 0;
            pull.onReleased(pixels, -velocity);
        }
        if (stretched) {
            settleOverscroll(pulling ? 0 : velocity);
        }
        return pulling || stretched;
    }

    // On Android the nearest outer scroller with the same direction, which takes what this one has left at an edge.
    // Null on iOS, where each scroller goes past its edges.
    private FingerScroller findOuter() {
        if (!android) {
            return null;
        }
        for (var node = scroll.getParent(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof FingerScroller outer && outer.horizontal == horizontal) {
                return outer;
            }
        }
        return null;
    }

    // As onPreScroll in Compose. A pull of the outer scroller goes back first, and a sheet below the largest detent
    // goes up first.
    private boolean canTakeFirst(double pixels) {
        return pull != null && (pulled != 0 || pixels > 0 && pull.getPullUpRange() > 0);
    }

    /**
     * Moves the pull by a step of the finger
     *
     * @return [px] the part of a step up that went past the top of the pull and was not consumed
     */
    private double pullBy(double pixels) {
        if (android && past < 0) {
            settleOverscroll(0);
        }
        double top = -pull.getPullUpRange();
        double next = pulled - pixels;
        pulled = Math.max(top, next);
        pull.onPulled(pulled);
        // when the pull reaches its top, the content scrolls with the drag from here
        if (pulled == top) {
            pulled = 0;
            return Math.max(0, top - next);
        }
        return 0;
    }

    /**
     * Moves the content for an inner scroller without going past an edge, as onPostScroll in Compose
     * (performRawScroll). At the top this moves the pull if there is one.
     *
     * @return [px] the part that was not consumed
     */
    private double scrollForInner(double pixels) {
        if (pull != null && pixels < 0 && target.isAtEdge(-1)) {
            scrollBy(pixels, true);
            return 0;
        }
        showBar();
        return target.move(pixels);
    }

    // whether a fling in this direction can continue here, as onPostFling in Compose
    private boolean canTakeFling(double side) {
        return target.overflows() && !target.isAtEdge(side);
    }

    // [px/s] a slower release leaves the content where it is
    private double getMinFlingVelocity() {
        return android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN;
    }

    // The press may have caught the content while it moved. In Compose a press on a running scroll starts a drag at
    // once, and the end of that drag snaps (shouldScrollImmediately, foundation/gestures/Scrollable.kt at androidx
    // 0fdef378). A tap at rest does not.
    private void snapAfterTap() {
        settleOverscroll(0);
        if (!android || caught) {
            snapToRest(0);
        }
    }

    /**
     * Springs the content to where {@link #setSnap} wants it, such as off a half collapsed large title
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private void snapToRest(double velocity) {
        for (DoubleConsumer barSettle : barSettles.values()) {
            barSettle.accept(0);
        }
        if (snap == null || overscroll != 0) {
            return;
        }
        double offset = target.getOffset();
        double to = snap.applyAsDouble(offset);
        if (to == offset) {
            return;
        }
        if (!Motion.isAnimated(scroll)) {
            target.move(to - offset);
            return;
        }
        settle.setValue(offset);
        if (android) {
            // Snaps from rest. Compose uses the effects spring of the scheme, the Views scheme uses the snap of Views.
            var spring = Motion.Token.DEFAULT_EFFECTS.getSpring(getScheme(), scroll);
            if (spring != null) {
                settle.animateTo(to, spring, 0);
            } else {
                settle.animateTo(to, Motion.computeTopAppBarSnapDuration(Math.abs(to - offset), snapHeight.getAsDouble()), Motion.DECELERATE);
            }
        } else {
            settle.animateTo(to, Motion.TITLE_SNAP, velocity);
        }
    }

    private MobileTheme.AndroidMotion getScheme() {
        return scroll instanceof ScrollPane pane && pane.getSkin() instanceof ScrollingScrollPaneSkin skin
                ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
    }

    // inside the scroll or its header, whichever got the event
    private boolean isInsideNested(MouseEvent event) {
        return Scrolling.isClaimed(event.getTarget() instanceof Node target ? target : null, (Node) event.getSource(), horizontal);
    }

    /**
     * Whether this scroller takes a drag along the axis that starts on the content, see {@link Scrolling#isClaimed}
     */
    boolean canTakeDrag(boolean horizontal, double toward) {
        return this.horizontal == horizontal && target.overflows()
                && (toward == 0 || scrolled || !target.isAtEdge(toward));
    }

    // an inner scroller that can't move passes the drag to the outer one, like a UIScrollView inside a scrolling one
    private boolean leavesDragToOuter() {
        if (target.overflows()) {
            return false;
        }
        for (var node = scroll.getParent(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof FingerScroller outer && outer.horizontal == horizontal) {
                return true;
            }
        }
        return false;
    }

    // A stock button stays pressed until the release and arms again when the finger comes back over it. This happens
    // when the finger lifts after a step that was faster than the content, or on the way back from past an edge.
    private void onMouseEntered(MouseEvent event) {
        if (dragging) {
            event.consume();
        }
    }

    private void onCanceled() {
        if (Gestures.isCanceling(this)) {
            return;
        }
        focusAtLift = false;
        start = Double.NaN;
        cancelPull();
        settleOverscroll(0);
        releaseKeyboard(0);
        if (dragging) {
            stopResampling();
            dragging = false;
            snapToRest(0);
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    // the pull goes back without a refresh, as UIRefreshControl and SwipeRefreshLayout do after a canceled touch
    private void cancelPull() {
        if (pulled != 0) {
            double pixels = pulled;
            pulled = 0;
            pull.onCanceled(pixels);
        }
    }

    // switches to the stretch or the rubber band of the current theme, unless the content is still past an edge
    private void updatePlatform() {
        var motion = target.getMotionStyle();
        boolean stretches = motion != null ? motion.isAndroid() : MobileTheme.getPlatform().isAndroid();
        if (stretches == android || overscroll != 0) {
            return;
        }
        android = stretches;
        if (overscrolled != null) {
            overscrolled.getTransforms().removeAll(shift, stretch);
            overscrolled = null;
        }
    }

    /**
     * @param pixels positive scrolls the content down (finger moving up)
     * @param finger whether a finger moves it, only a finger pulls or goes past an edge
     * @return false when the content could not move any further that way
     */
    private boolean scrollBy(double pixels, boolean finger) {
        // Nested scrolling as in Compose (ScrollingLogic.performScroll). The outer scroller goes first if it has a
        // pull. Then this one moves, and the outer one gets what is left. The rest goes past the edge of this one.
        var outer = finger ? findOuter() : null;
        if (outer != null && past == 0 && outer.pull != pull && outer.canTakeFirst(pixels)) {
            // this one continues with what the pull did not consume (PullToRefresh.kt:377-380, androidx 0fdef378)
            pixels = outer.pullBy(pixels);
            if (pixels == 0) {
                return true;
            }
        }
        // A drag down from an overscroll that was caught at the top also pulls. In Compose the pull takes what a drag
        // leaves there (PullToRefresh.kt:335-353), and the stretch then recedes (AndroidOverscroll.android.kt:626-646,
        // androidx 0fdef378). UIScrollView keeps the rubber band under the finger.
        boolean pulls = past == 0 || pulled != 0 || (past < 0 && pixels < 0);
        if (finger && pull != null && pulls && (pulled != 0 || (pixels < 0 && target.isAtEdge(-1)) || (pixels > 0 && pull.getPullUpRange() > 0))) {
            // Scrolls by the rest of a step up that went past the sheet or an empty pull. Nested scrolling in Compose
            // also passes on what the pull did not consume (PullToRefresh.kt:372-383, androidx 0fdef378).
            double rest = pullBy(pixels);
            if (rest != 0) {
                scrollBy(rest, true);
            }
            return true;
        }
        if (finger && past != 0) {
            // a drag back toward the content reduces the overscroll first
            double next = past + pixels;
            if (next * past > 0) {
                past = next;
                showOverscroll(android ? past : Scrolling.computeRubberBand(past, getViewportLength()));
                return true;
            }
            past = 0;
            showOverscroll(0);
            pixels = next;
        }
        // onPreScroll of imeNestedScroll in Compose, a drag down closes the keyboard first
        if (finger && keyboardScroll != null && pixels < 0 && keyboardAt > 0) {
            moveKeyboard(pixels);
            return true;
        }
        double before = target.getPosition();
        // the pixels beyond the edge
        double rest = target.move(pixels);
        if (outer != null && rest != 0) {
            rest = outer.scrollForInner(rest);
        }
        // onPostScroll of imeNestedScroll, a drag up past the end opens the keyboard
        if (finger && keyboardScroll != null && rest > 0 && keyboardAt < keyboardShown) {
            moveKeyboard(rest);
            return true;
        }
        if (finger && rest != 0 && bouncesAt(rest, true)) {
            past = rest;
            showOverscroll(android ? past : Scrolling.computeRubberBand(past, getViewportLength()));
            return true;
        }
        return target.getPosition() != before;
    }

    /**
     * @param side   negative for the top or left edge
     * @param finger whether a finger moves it. At the top a pull takes the finger, but a fling still goes past the
     *               edge.
     */
    private boolean bouncesAt(double side, boolean finger) {
        if (!Motion.isAnimated(scroll) || getViewportLength() <= 0 || (finger && side < 0 && pull != null) || (textField && android)) {
            return false;
        }
        // Like alwaysBounceVertical in UIScrollView. Lists set it. Not for UITextView, or where a pull owns the top.
        return target.overflows() || (!android && !horizontal && pull == null && !textField);
    }

    /**
     * Springs the content back to the edge. On iOS this uses the speed of the finger. On Android the stretch recedes
     * from rest after a release, so only the speed of a flick back into the content counts.
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private void settleOverscroll(double velocity) {
        past = 0;
        if (overscroll == 0) {
            return;
        }
        if (!Motion.isAnimated(scroll)) {
            showOverscroll(0);
        } else if (android) {
            bounce(overscroll, velocity * overscroll < 0 ? velocity : 0);
        } else {
            // the bounce moves the offset of the rubber band, which follows the finger slower the farther it is out
            double dimension = getViewportLength();
            double overshoot = Math.abs(Scrolling.computeRubberBandOvershoot(overscroll, dimension));
            double slope = Scrolling.RUBBER_BAND / Math.pow(overshoot * Scrolling.RUBBER_BAND / dimension + 1, 2);
            bounce(overscroll, Math.max(-MAX_BOUNCE_VELOCITY, Math.min(MAX_BOUNCE_VELOCITY, velocity * slope)));
        }
        hideBar.start(BAR_VISIBLE_AFTER);
    }

    /**
     * Continues a fling past the edge with the speed that it had at the edge
     */
    private void absorb(double velocity) {
        bounce(0, android
                ? velocity * ABSORB_VELOCITY_FACTOR
                : Math.max(-MAX_BOUNCE_VELOCITY, Math.min(MAX_BOUNCE_VELOCITY, velocity)), Motion.ABSORB);
    }

    private void bounce(double from, double velocity) {
        bounce(from, velocity, Motion.BOUNCE);
    }

    // with the spring for -mobile-motion ios
    private void bounce(double from, double velocity, Spring ios) {
        bounceSide = Math.signum(from != 0 ? from : velocity);
        bounce.setValue(from);
        bounce.animateTo(0, android ? Motion.STRETCH : ios, velocity);
    }

    private void onBounced(double value) {
        if (value * bounceSide < 0) {
            // a flick back into the content passed the edge and scrolls on from there
            double velocity = bounce.getVelocity();
            bounce.stop();
            showOverscroll(0);
            if (Math.abs(velocity) > getMinFlingVelocity()) {
                fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
            }
        } else if (android && Math.abs(value) > getViewportLength()) {
            // EdgeEffect stops the stretch at a pulled viewport and recedes from rest
            double stop = Math.signum(value) * getViewportLength();
            bounce.continueFrom(stop, 0);
            showOverscroll(stop);
        } else {
            showOverscroll(value);
        }
    }

    /**
     * @param value pixels past the end, negative past the start. This is the offset of the content on iOS, and the pull
     *              of the stretch on Android.
     */
    private void showOverscroll(double value) {
        overscroll = value;
        if (value == 0) {
            // at rest there is no transform or cache on the content, because the pane may replace the content
            cache(null);
            if (overscrolled != null) {
                overscrolled.getTransforms().removeAll(shift, stretch);
                overscrolled = null;
            }
            if (header != null) {
                header.getTransforms().remove(shift);
            }
            return;
        }
        var content = target.getContent();
        var node = target.getOverscrolledNode();
        var transform = android ? stretch : shift;
        // before the transform, see cache
        cache(node);
        if (node != overscrolled) {
            if (overscrolled != null) {
                overscrolled.getTransforms().remove(transform);
            }
            overscrolled = node;
            if (node != null) {
                node.getTransforms().add(transform);
            }
        }
        if (!android && header != null && !header.getTransforms().contains(shift)) {
            header.getTransforms().add(shift);
        }
        double dimension = getViewportLength();
        if (android) {
            double scale = 1 + Scrolling.computeStretch(value, dimension);
            // a flow places its cells in viewport coordinates
            double pivot = Scrolling.getStretchPivot(value, node == content && !(target instanceof FlowTarget) ? target.getOffset() : 0, dimension);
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

    // A stretch would repaint the whole viewport at each scale (45-80 ms a frame on a Galaxy S20), and a rubber band at
    // each offset (a page of controls lagged on the iPhone). With a cache, only a texture is scaled or moved. JavaFX
    // draws a cache under a Scale along one axis off by the scale of the last repaint, see bugfixes.CacheFilterScale
    // in jfx-static-feature.
    private void cache(Node node) {
        if (node == cached) {
            return;
        }
        if (cached != null) {
            cached.setCache(wasCache);
            cached.setCacheHint(wasHint);
        }
        if (clipped != null) {
            clipped.setClip(null);
            clipped = null;
        }
        if (clippedSheet != null) {
            clippedSheet.setPulled(false);
            clippedSheet = null;
        }
        // Content cached by the app stays as it is. A skin viewport goes back to the cache setting of the stock skin.
        cached = node != null && (!node.isCache() || node != target.getContent()) ? node : null;
        if (cached != null) {
            wasCache = cached.isCache();
            wasHint = cached.getCacheHint();
            cached.setCacheHint(CacheHint.SCALE);
            cached.setCache(true);
        }
        // The clip of a viewport stretches together with the viewport, so the parent gets a clip at the resting
        // position. In a bottom sheet SheetChrome sets this clip.
        var parent = node == null || node == target.getContent() || node.getClip() == null ? null : node.getParent();
        if (parent != null && parent.getClip() == null && parent.getProperties().get(SheetChrome.class) instanceof SheetChrome chrome) {
            clippedSheet = chrome;
            clippedSheet.setPulled(true);
        } else if (parent != null && parent.getClip() == null) {
            var at = node.getClip().getBoundsInParent();
            var bounds = parent.getLayoutBounds();
            double minX = Math.min(bounds.getMinX(), node.getLayoutX() + at.getMinX());
            double minY = Math.min(bounds.getMinY(), node.getLayoutY() + at.getMinY());
            double maxX = Math.max(bounds.getMaxX(), node.getLayoutX() + at.getMaxX());
            double maxY = Math.max(bounds.getMaxY(), node.getLayoutY() + at.getMaxY());
            clipped = parent;
            clipped.setClip(new Rectangle(minX, minY, maxX - minX, maxY - minY));
        }
    }

    private double getViewportLength() {
        return target.getViewportLength();
    }

    private double getPositionOnScrollAxis(MouseEvent event) {
        return horizontal ? event.getSceneX() : event.getSceneY();
    }

    private double getPositionOnCrossAxis(MouseEvent event) {
        return horizontal ? event.getSceneY() : event.getSceneX();
    }

    private void showBar() {
        hideBar.stop();
        fade(findScrollBar(), 1, BAR_FADE_IN);
        if (!dragging && !fling.running) {
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    private void hideBars() {
        // Also hides the bar of the other direction. No finger scrolls it, so it would stay visible with the opacity of
        // the theme.
        for (Node node : scroll.getChildrenUnmodifiable()) {
            if (node instanceof ScrollBar other) {
                other.setOpacity(0);
            }
        }
        var bar = findScrollBar();
        if (bar != null) {
            bar.setOpacity(0);
        }
    }

    // looked up once per skin, because a lookup parses the selector and collects a set
    private ScrollBar findScrollBar() {
        var skin = scroll instanceof Control control ? control.getSkin() : null;
        if (bar != null && bar.getParent() != null && skin == barSkin) {
            return bar;
        }
        bar = null;
        barSkin = skin;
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
        if (!Motion.isAnimated(node)) {
            node.setOpacity(opacity);
            return;
        }
        barFade.setNode(node);
        barFade.setDuration(duration);
        barFade.setFromValue(node.getOpacity());
        barFade.setToValue(opacity);
        barFade.playFromStart();
    }

    private static double computeWidthRange(ScrollPane scroll) {
        var content = scroll.getContent();
        if (content == null || scroll.getViewportBounds() == null) {
            return 0;
        }
        return Math.max(0, content.getLayoutBounds().getWidth() - scroll.getViewportBounds().getWidth());
    }

    // moves the content to the top on the curve of UIScrollView, also with Reduce Motion
    final class ToTop extends Transition {

        ToTop() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param way [px] distance to the top at the start
         */
        void start(double way) {
            this.way = way;
            setCycleDuration(Duration.seconds(Motion.SCROLL_TO_TOP.computeDuration(way)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            moveTowardTop(way - Motion.SCROLL_TO_TOP.computePosition(way, fraction * getCycleDuration().toSeconds()));
        }

        private double way;

    }

    /**
     * Moves the content along the fling of the platform, {@link Motion#SCROLL_DECAY} for -mobile-motion ios and
     * {@link Motion#SCROLL_SPLINE} for android. It stops at the end of the path or when the content is at an edge. If
     * the content bounces, it goes past the edge with the speed that it had there.
     */
    final class FlingTransition extends Transition {

        FlingTransition() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param velocity [px/s] of the content at the release, positive toward the end
         */
        void start(double velocity) {
            start(velocity, null);
        }

        /**
         * @param handedBy the inner scroller if its fling continues here, null for a fling of this scroller
         */
        void start(double velocity, FingerScroller handedBy) {
            this.handedBy = handedBy;
            curve = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
            way = curve.computeDistance(velocity);
            done = 0;
            this.velocity = velocity;
            setCycleDuration(Duration.seconds(curve.computeDuration(way)));
            playFromStart();
            running = true;
        }

        @Override
        public void stop() {
            super.stop();
            if (running) {
                running = false;
                hideBar.start(BAR_VISIBLE_AFTER);
            }
        }

        @Override
        protected void interpolate(double fraction) {
            double seconds = fraction * getCycleDuration().toSeconds();
            double at = curve.computePosition(way, seconds);
            double step = at - done;
            // two pulses at the same time are not a stop
            if (step == 0 && fraction < 1) {
                return;
            }
            done = at;
            velocity = (at - curve.computePosition(way, seconds - SPEED_SECONDS)) / SPEED_SECONDS;
            boolean moved = scroll.getScene() != null && scrollBy(step, false);
            // at the edge the fling continues in the outer scroller, as in dispatchPostFling in Compose
            var outer = fraction < 1 && target.isAtEdge(way) ? findOuter() : null;
            if (outer != null && outer.canTakeFling(way)) {
                stop();
                outer.fling.start(velocity, FingerScroller.this);
                return;
            }
            // A jump to the end of the transition rests at the edge. A fling that continues here for an inner scroller
            // does not go past the edge (SideEffect scroll in Compose).
            if (moved && fraction < 1 && target.isAtEdge(way) && (handedBy != null || bouncesAt(way, false))) {
                stop();
                if (edgeFling != null) {
                    edgeFling.accept(velocity);
                }
                for (DoubleConsumer barSettle : barSettles.values()) {
                    barSettle.accept(velocity);
                }
                // what this one can't take goes back to the stretch of the inner scroller, as in applyToFling in
                // Compose
                if (handedBy == null) {
                    absorb(velocity);
                } else if (handedBy.bouncesAt(way, false)) {
                    handedBy.absorb(velocity);
                }
                return;
            }
            if (!moved || fraction >= 1) {
                stop();
                snapToRest(moved ? velocity : 0);
            }
        }

        private Fling curve;
        private FingerScroller handedBy;
        // [px] the distance to the end of the fling, and how much of it is done
        private double way;
        private double done;
        // [px/s] as of the last pulse
        double velocity;
        boolean running;

        // the time span over which the speed is computed from the curve
        private static final double SPEED_SECONDS = 0.001;

    }

    /**
     * The part that a finger moves: the content of a ScrollPane, the cells of a VirtualFlow, or the rows of a menu
     */
    private interface Target {

        // returns the pixels past an edge that it could not move
        double move(double pixels);

        // changes whenever it moved
        double getPosition();

        boolean isAtEdge(double side);

        boolean overflows();

        double getViewportLength();

        // pixels it is scrolled, in the coordinates of getContent()
        double getOffset();

        // what scrolls
        Node getContent();

        // The node that goes past an edge. This is the viewport if the content may be too large for a cache at the 3x
        // scale of a phone, because such content would be repainted on each frame.
        Node getOverscrolledNode();

        // -mobile-motion from the skin of the theme, null without one
        Motion.Style getMotionStyle();

        void dispose();

    }

    private static class PaneTarget implements Target {

        PaneTarget(ScrollPane scroll, boolean horizontal) {
            this.scroll = scroll;
            this.horizontal = horizontal;
            // With INPUT_TOUCH, i.e., on the phones, the stock skin pans by itself and also past the edges. The drags
            // are therefore consumed in the pane of the skin that holds the content. That pane also fills the viewport
            // beside short content, such as to the right of lines.
            scroll.contentProperty().addListener(contentChanged);
            endDragsAt(null, scroll.getContent());
        }

        @Override
        public double move(double pixels) {
            double range = computeRange();
            if (range <= 0) {
                return pixels;
            }
            var position = horizontal ? scroll.hvalueProperty() : scroll.vvalueProperty();
            double min = horizontal ? scroll.getHmin() : scroll.getVmin();
            double max = horizontal ? scroll.getHmax() : scroll.getVmax();
            double target = position.get() + pixels / range * (max - min);
            double clamped = Math.max(min, Math.min(max, target));
            position.set(clamped);
            // The part that the clamp cut off. Reading the position back is not exact, as the skin of a text area
            // rounds it.
            return (target - clamped) / (max - min) * range;
        }

        @Override
        public double getPosition() {
            return horizontal ? scroll.getHvalue() : scroll.getVvalue();
        }

        @Override
        public boolean isAtEdge(double side) {
            return side > 0
                    ? getPosition() >= (horizontal ? scroll.getHmax() : scroll.getVmax())
                    : getPosition() <= (horizontal ? scroll.getHmin() : scroll.getVmin());
        }

        @Override
        public boolean overflows() {
            return computeRange() > 0;
        }

        @Override
        public double getViewportLength() {
            var viewport = scroll.getViewportBounds();
            return viewport == null ? 0 : horizontal ? viewport.getWidth() : viewport.getHeight();
        }

        @Override
        public double getOffset() {
            return horizontal ? scroll.getHvalue() * computeRange() : Scrolling.getVerticalOffset(scroll);
        }

        @Override
        public Node getContent() {
            return scroll.getContent();
        }

        @Override
        public Node getOverscrolledNode() {
            return scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.findViewport() : scroll.getContent();
        }

        @Override
        public Motion.Style getMotionStyle() {
            return scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getMotion() : null;
        }

        @Override
        public void dispose() {
            scroll.contentProperty().removeListener(contentChanged);
            endDragsAt(scroll.getContent(), null);
        }

        private double computeRange() {
            return horizontal ? computeWidthRange(scroll) : Scrolling.computeRange(scroll);
        }

        private void endDragsAt(Node old, Node content) {
            if (old != null) {
                old.parentProperty().removeListener(parentChanged);
                parentChanged.changed(null, old.getParent(), null);
            }
            if (content != null) {
                content.parentProperty().addListener(parentChanged);
                parentChanged.changed(null, null, content.getParent());
            }
        }

        private final ScrollPane scroll;
        private final boolean horizontal;
        private final EventHandler<MouseEvent> endDrag = MouseEvent::consume;
        private final ChangeListener<Node> contentChanged = (obs, old, content) -> endDragsAt(old, content);
        private final ChangeListener<Parent> parentChanged = (obs, old, parent) -> {
            if (old != null) {
                old.removeEventHandler(MouseEvent.MOUSE_DRAGGED, endDrag);
            }
            if (parent != null) {
                parent.addEventHandler(MouseEvent.MOUSE_DRAGGED, endDrag);
            }
        };

    }

    // A list header scrolls before the rows, like the large title in UIKit and exitUntilCollapsed in Compose. Toward
    // the end the header collapses first. Toward the start it expands once the rows are back at the top.
    private static class FlowTarget implements Target {

        FlowTarget(ScrollingListViewSkin<?> skin) {
            this.skin = skin;
            flow = skin.getFlow();
        }

        // the moved pixels come back rounded, so what is left only counts at an edge
        @Override
        public double move(double pixels) {
            double collapse = skin.getCollapse();
            double collapsing = pixels > 0 ? Math.max(0, Math.min(pixels, skin.getHeaderLength() - collapse)) : 0;
            double rows = pixels - collapsing;
            double moved = rows == 0 ? 0 : flow.scrollByUser(rows);
            double rest = areRowsAtEdge(rows) ? rows - moved : 0;
            if (rest < 0) {
                collapsing = Math.max(rest, -collapse);
                rest -= collapsing;
            }
            skin.setCollapse(collapse + collapsing);
            return rest;
        }

        @Override
        public double getPosition() {
            return skin.getCollapse() + flow.getPosition();
        }

        @Override
        public boolean isAtEdge(double side) {
            return (side > 0 ? skin.getCollapse() >= skin.getHeaderLength() : skin.getCollapse() <= 0) && areRowsAtEdge(side);
        }

        // a short list still collapses its header
        @Override
        public boolean overflows() {
            return flow.overflows() || skin.getHeaderLength() > 0;
        }

        @Override
        public double getViewportLength() {
            return flow.getViewportLength();
        }

        // the estimated offset of the rows is exact while the first row shows
        @Override
        public double getOffset() {
            return skin.getCollapse() + flow.getScrollOffset();
        }

        @Override
        public Node getContent() {
            return flow.getSheet();
        }

        // the cells of the viewport only
        @Override
        public Node getOverscrolledNode() {
            return flow.getSheet();
        }

        @Override
        public Motion.Style getMotionStyle() {
            return flow.getMotion();
        }

        @Override
        public void dispose() {
        }

        private boolean areRowsAtEdge(double side) {
            return !flow.overflows() || (side > 0 ? flow.getPosition() >= 1 : flow.getPosition() <= 0);
        }

        private final ScrollingListViewSkin<?> skin;
        private final ScrollingVirtualFlow<?> flow;

    }

    private static class RowsTarget implements Target {

        RowsTarget(MenuRows rows) {
            this.rows = rows;
        }

        @Override
        public double move(double pixels) {
            return rows.scrollPixels(pixels);
        }

        @Override
        public double getPosition() {
            return rows.getScroll();
        }

        @Override
        public boolean isAtEdge(double side) {
            return side > 0 ? rows.getScroll() >= rows.getMaxScroll() : rows.getScroll() <= 0;
        }

        @Override
        public boolean overflows() {
            return rows.getMaxScroll() > 0;
        }

        @Override
        public double getViewportLength() {
            return rows.getHeight();
        }

        @Override
        public double getOffset() {
            return rows.getScroll();
        }

        @Override
        public Node getContent() {
            return rows.getContent();
        }

        @Override
        public Node getOverscrolledNode() {
            return rows.getViewport();
        }

        // a menu has no skin, so the theme decides
        @Override
        public Motion.Style getMotionStyle() {
            return null;
        }

        @Override
        public void dispose() {
        }

        private final MenuRows rows;

    }

    private final Region scroll;
    private final boolean horizontal;
    private final Target target;
    private final EventHandler<TouchEvent> onTouchPressed = this::onTouchPressed;
    private final EventHandler<MouseEvent> onPressed = this::onMousePressed;
    private final EventHandler<MouseEvent> onDragged = this::onMouseDragged;
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private final EventHandler<MouseEvent> onEntered = this::onMouseEntered;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final EventHandler<MouseEvent> keepFocus = event -> {
        stopKeepingTextFocus();
        event.consume();
        focusAtLift = true;
    };
    private final EventHandler<ScrollEvent> onScroll = event -> {
        if (event.isDirect()) {
            event.consume();
        } else {
            showBar();
        }
    };
    private final InvalidationListener hideBarNow = obs -> hideBars();
    // package-private for the tests, which play them by hand
    final FlingTransition fling = new FlingTransition();
    final SpringTransition bounce = new SpringTransition(BOUNCE_PRECISION, this::onBounced);
    // to where the content rests, see setSnap, package-private for the tests
    final SpringTransition settle;
    // [px] the content still has to go to its top, see scrollToTop
    private final ToTop toTop = new ToTop();
    private double aboveTop;
    private final Translate shift = new Translate();
    private final Scale stretch = new Scale();
    private final FadeTransition barFade = new FadeTransition();
    private final Delay hideBar = new Delay(() -> fade(findScrollBar(), 0, BAR_FADE_OUT));
    private final DragVelocity finger;
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;
    // the touch samples of iOS are out of phase with the frames, see startResampling. Tests can change this.
    boolean resamples = MobileOs.current().isIos();
    private boolean resampling;
    private final AnimationTimer resample = new AnimationTimer() {
        @Override
        public void handle(long now) {
            scrollToResampledFinger(now);
        }
    };
    // [ns] offset from the touch clock to nanoTime, see updateTouchClock
    private long touchClock;
    // [ns] the age of the newest sample at the last frames of the drag, and how many ages were written, see
    // resampleLatency
    private final long[] sampleAge = new long[8];
    private int sampleAges;
    // [scene px] of the resampled finger that the content shows
    private double shown;
    private long pressNanos;
    private ScrollBar bar;
    private Skin<?> barSkin;
    private PullHandler pull;
    private DoubleUnaryOperator snap;
    private DoubleSupplier snapHeight;
    private DoubleConsumer edgeFling;
    final Map<Object, DoubleConsumer> barSettles = new LinkedHashMap<>();
    private double start = Double.NaN;
    // whether the press is on an inner list that scrolls the same way
    private boolean nested;
    private double startAcross;
    private double lastY;
    // [px] distance of the pull. It is positive below the start and negative above it, down to minus the pull-up range.
    private double pulled;
    // finger pixels past an edge, negative before the start
    private double past;
    // what shows past an edge, see showOverscroll
    private double overscroll;
    private double bounceSide;
    private Node overscrolled;
    // see setHeader
    private Node header;
    // whether the press stopped a fling or the scroll to a rest
    private boolean caught;
    // while stretched, see cache
    private Node cached;
    private boolean wasCache;
    private CacheHint wasHint;
    private Parent clipped;
    private SheetChrome clippedSheet;
    // whether the content stretches past an edge, see updatePlatform
    private boolean android;
    // see setTextField
    private boolean textField;
    private boolean dragging;
    // the keyboard that this drag moves, null without one
    private SystemServices.KeyboardScroll keyboardScroll;
    // [scene px] the overlap where this drag put the keyboard, and the overlap of the fully shown keyboard
    private double keyboardAt;
    private double keyboardShown;
    private boolean keyboardMoved;
    // [px/s] the speed that is left for the content once the keyboard is down, see flingPastKeyboard
    private double pastKeyboard;
    private final Delay flingOn = new Delay(() -> fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, pastKeyboard))));
    private boolean scrolled;
    // the child of the pane that consumes a press while a text has the focus, see keepTextFocus
    private Node keptOn;
    private boolean focusAtLift;

    // [px/s] The maximum fling velocity of ViewConfiguration on Android. On iOS this only protects against a spiked
    // touch sample. The path of UIScrollView followed the speed up to the measured 7766 pt/s, with no cap seen.
    private static final double MAX_FLING = 8000;
    private static final double TAP_STOPS_FLING = 100;
    // [ns] from InputConsumer in AOSP: RESAMPLE_LATENCY, RESAMPLE_MIN_DELTA, RESAMPLE_MAX_DELTA, and
    // RESAMPLE_MAX_PREDICTION
    private static final long RESAMPLE_LATENCY = 5_000_000;
    private static final long RESAMPLE_MIN_DELTA = 2_000_000;
    private static final long RESAMPLE_MAX_DELTA = 20_000_000;
    private static final long RESAMPLE_MAX_PREDICTION = 8_000_000;
    // [ns] added to the smallest age of the newest sample, see resampleLatency
    private static final long RESAMPLE_MARGIN = 3_000_000;
    private static final Duration BAR_FADE_IN = Motion.SHORT;
    private static final Duration BAR_FADE_OUT = Motion.LONG;
    private static final Duration BAR_VISIBLE_AFTER = Duration.millis(600);
    // [px/s] Above the measured range of the fit for iOS (overshoot 0.033 s x v, up to about 2400 pt/s on an iPhone 14
    // Pro). A faster fling goes no farther than 27 px past the edge with the bounce spring, and 133 px with the absorb
    // spring.
    private static final double MAX_BOUNCE_VELOCITY = 4000;
    private static final double BOUNCE_PRECISION = 0.5;
    // ON_ABSORB_VELOCITY_ADJUSTMENT of EdgeEffect. It scales the speed of the fling in px/s to the start velocity of a
    // spring that runs in pixels (mDistance * mHeight).
    static final double ABSORB_VELOCITY_FACTOR = 13;

}

package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ChangeListener;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.ListView;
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
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.LongSupplier;

/**
 * Finger scrolling for a ScrollPane, a ListView's cells through {@link ScrollingListViewSkin}, or the rows of a
 * menu in the scene ({@link MenuRows}). It works on mouse drags, which JavaFX synthesizes from touch. Scrolling
 * starts once a drag along the axis passes the touch slop and keeps going like the platform's fling. The scroll bar
 * shows only while moving. Direct (touch) scroll events are dropped so they do not scroll a second time, the mouse
 * wheel still works. A press during a fling stops it and does not count as a tap. A pressed row or button releases
 * once the drag scrolls ({@link Gestures#CANCELED}). With -mobile-motion ios a control that the finger rested on
 * keeps the touch, as in a UIScrollView.
 * <p>
 * A list of the same direction inside, such as the one in a sheet, scrolls by itself when it overflows. A shorter one
 * leaves the drag to the outer one. So does an inner list at its end for a drag that starts at that end. On Android the
 * inner list keeps the drag also at its end. It hands what it leaves to the nearest scroller of the same direction
 * around it, which goes no further than its own edges. This is Compose's nested scrolling, with every motion scheme.
 * <p>
 * Past an edge the content goes on like the theme's platform. For -mobile-motion ios that is UIScrollView's rubber
 * band and bounce, also for a list shorter than the screen. For android it is the stretch of Android 12's
 * EdgeEffect, only when the content overflows. A fling that hits the edge carries its speed into either. Without
 * one of the themes' skins {@link MobileTheme#getPlatform} decides.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Scrolling {

    public interface Pull {

        /**
         * @param pixels how far the finger pulled down past the top, up to minus {@link #roomUp} when it released
         *               the pull
         */
        void pulled(double pixels);

        /**
         * @param pixels         how far it was pulled when the finger lifted
         * @param pixelsPerSecond downward speed of the finger at that moment
         */
        void released(double pixels, double pixelsPerSecond);

        /**
         * The finger left without lifting, such as to another gesture, and the pull goes back without acting on it.
         * By default a release of nothing at rest.
         *
         * @param pixels how far it was pulled
         */
        default void canceled(double pixels) {
            released(0, 0);
        }

        /**
         * [px] how far a drag up moves the pull before the content scrolls, such as a sheet below its largest detent.
         * None by default.
         */
        default double roomUp() {
            return 0;
        }

    }

    public static Scrolling install(ScrollPane scroll) {
        return install(scroll, false);
    }

    /**
     * Sideways, such as a row of chips
     */
    public static Scrolling installHorizontal(ScrollPane scroll) {
        return install(scroll, true);
    }

    // one per pane, the theme's skin finds the one of a sheet or a pull to refresh
    private static Scrolling install(ScrollPane scroll, boolean horizontal) {
        var installed = installed(scroll, horizontal);
        return installed != null ? installed : new Scrolling(scroll, horizontal, new PaneTarget(scroll, horizontal));
    }

    static Scrolling install(ScrollingListViewSkin<?> skin) {
        var flow = skin.flow();
        var installed = installed(flow, !flow.isVertical());
        return installed != null ? installed : new Scrolling(flow, !flow.isVertical(), new FlowTarget(skin));
    }

    // the rows of a menu in the scene
    static Scrolling install(MenuRows rows) {
        var installed = installed(rows, false);
        return installed != null ? installed : new Scrolling(rows, false, new RowsTarget(rows));
    }

    private static Scrolling installed(Region scroll, boolean horizontal) {
        if (scroll.getProperties().get(Scrolling.class) instanceof Scrolling installed) {
            if (installed.horizontal == horizontal) {
                return installed;
            }
            installed.uninstall();
        }
        return null;
    }

    /**
     * The one for a pane that may show both bars, such as a plot in a page. It is sideways while its content overflows
     * only that way. One with a pull or a rest stays as it is.
     */
    Scrolling along(ScrollPane scroll, boolean sideways) {
        if (sideways == horizontal || pull != null || snap != null || scroll.getProperties().get(Scrolling.class) != this) {
            return this;
        }
        var along = install(scroll, sideways);
        along.textField = textField;
        // the pane stays the finger's, uninstall gave this way's bar back opaque
        hideBarNow.invalidated(null);
        return along;
    }

    /**
     * Without an overscroll of its own on Android. What a drag or a fling leaves at an edge, and the scroller around it
     * cannot take, goes nowhere, as in a Compose text field (TextFieldScroll.android.kt). On iOS a text that fits does
     * not bounce, as in a UITextView, whose alwaysBounceVertical is off.
     */
    Scrolling asTextField() {
        textField = true;
        return this;
    }

    /**
     * Drags down at the top go here instead of being clamped, such as to drag a sheet away. So do drags up, as far as
     * {@link Pull#roomUp}, before the content scrolls.
     */
    public Scrolling onPullDown(Pull pull) {
        this.pull = pull;
        return this;
    }

    /**
     * Gives the top back to the content, unless another pull took it since, such as a sheet's on a list that stays
     */
    void removePull(Pull pull) {
        if (this.pull == pull) {
            this.pull = null;
            pulled = 0;
        }
    }

    boolean isHorizontal() {
        return horizontal;
    }

    Pull getPull() {
        return pull;
    }

    /**
     * Where the content comes to rest after the finger lifts without a fling, or after its fling ran out. For example a
     * large title that shows whole or not at all.
     *
     * @param snap   from the pixels the content is scrolled to the pixels it comes to rest at
     * @param height [px] of the top app bar that moves with it, for the time of the Views scheme's snap
     */
    Scrolling onRest(DoubleUnaryOperator snap, DoubleSupplier height) {
        this.snap = snap;
        snapHeight = height;
        return this;
    }

    /**
     * Gets the speed a fling still had where it stopped at an edge, such as for a top app bar that goes on with it
     *
     * @param edgeFling [px/s] of the content, positive toward the end
     */
    Scrolling onEdgeFling(DoubleConsumer edgeFling) {
        this.edgeFling = edgeFling;
        return this;
    }

    /**
     * Brings a bar that moves with the content to rest, but not the content itself, such as an exit always bottom app
     * bar. Compose's onPostFling does this once the content is done. Each bar keeps the handler it set last, so a
     * floating toolbar's handler sits beside a bar's.
     *
     * @param barSettle [px/s] the speed a fling still had where an edge stopped it, positive toward the end, else 0
     */
    Scrolling onBarSettle(Object bar, DoubleConsumer barSettle) {
        barSettles.put(bar, barSettle);
        return this;
    }

    // removes the bar's handler from a scroll it no longer follows, such as a replaced floating toolbar, without
    // installing one
    static void removeBarSettle(ScrollPane scroll, Object bar) {
        if (scroll.getProperties().get(Scrolling.class) instanceof Scrolling installed) {
            installed.barSettles.remove(bar);
        }
    }

    /**
     * Drags along the axis that start on the node are the node's own, such as a wheel picker in a scrolling page.
     * On a ScrollPane it works as {@link #ownsDrags(Node)} does.
     */
    public static void ownsDrags(Node node, Orientation axis) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, axis);
    }

    /**
     * Like {@link #ownsDrags(Node, Orientation)}, but a drag toward an edge the node is at passes to a scroller around
     * it, as in Compose's nested scroll. An example is a pager on its last page inside another pager.
     *
     * @param atEdge whether the node is at rest at the end for a positive argument, or at the start for a negative one
     */
    static void ownsDrags(Node node, Orientation axis, DoublePredicate atEdge) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, new EdgedDrags(axis, atEdge));
    }

    private record EdgedDrags(Orientation axis, DoublePredicate atEdge) {
    }

    /**
     * Drags either way that start on the node are the node's own, such as a joystick in a scrolling page. A ScrollPane
     * loses the finger scrolling of {@link ScrollingScrollPaneSkin}, also when its skin installed it already. For
     * example for an app's own drag scrolling.
     */
    public static void ownsDrags(Node node) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, Boolean.TRUE);
    }

    private static void uninstallFrom(Node node) {
        if (node.getProperties().get(Scrolling.class) instanceof Scrolling installed) {
            installed.uninstall();
        }
    }

    /**
     * Pixels the content is scrolled down
     */
    public static double getOffset(ScrollPane scroll) {
        return scroll.getVvalue() * range(scroll);
    }

    /**
     * Scrolls just far enough that the node shows whole, such as a row that was just added
     */
    public static void reveal(ScrollPane scroll, Node node) {
        if (scroll.isNeedsLayout()) {
            MobileRoot.afterNextLayout(scroll, () -> revealLaidOut(scroll, node));
        } else {
            revealLaidOut(scroll, node);
        }
    }

    /**
     * Scrolls to the end once the content has its new size, such as a log after new text
     */
    public static void revealEnd(ScrollPane scroll) {
        // after the layout, as ScrollPaneSkin rescales vvalue when the content's height changes, which would undo it
        if (scroll.isNeedsLayout()) {
            MobileRoot.afterNextLayout(scroll, () -> scroll.setVvalue(scroll.getVmax()));
        } else {
            scroll.setVvalue(scroll.getVmax());
        }
    }

    /**
     * Whether the rows stack from the end like a chat's, as LinearLayoutManager's stackFromEnd and a LazyColumn with
     * reverseLayout. Rows shorter than the list sit at its end. New rows keep the end in view until the user scrolls
     * away from it. Away from the end, the row at the top stays where it shows while rows come in above it. Needs the
     * theme's list skin. The list shows :stack-from-end while it is on.
     */
    public static void setStackFromEnd(ListView<?> list, boolean value) {
        if (value) {
            list.getProperties().put(STACK_FROM_END, Boolean.TRUE);
        } else {
            list.getProperties().remove(STACK_FROM_END);
        }
        if (value && list.getSkin() != null && !(list.getSkin() instanceof ScrollingListViewSkin)
                && list.getProperties().put(STACK_FROM_END_WARNED, Boolean.TRUE) == null) {
            System.getLogger("mobilefx-controls").log(System.Logger.Level.WARNING,
                    "stackFromEnd needs the theme's list skin, the list has a " + list.getSkin().getClass().getName());
        }
    }

    public static boolean isStackFromEnd(ListView<?> list) {
        return list.getProperties().get(STACK_FROM_END) == Boolean.TRUE;
    }

    /**
     * Whether the last row shows at the end and stays there as rows come in, for example to hide a jump to the latest
     * message. A chat on iOS checks UIScrollView's contentOffset against its bottom for this, and on Android
     * LazyListState's canScrollForward turning false. Only with {@link #setStackFromEnd stackFromEnd}, true without it.
     */
    public static ReadOnlyBooleanProperty atEndProperty(ListView<?> list) {
        return atEnd(list).getReadOnlyProperty();
    }

    public static boolean isAtEnd(ListView<?> list) {
        return atEnd(list).get();
    }

    static ReadOnlyBooleanWrapper atEnd(ListView<?> list) {
        if (list.getProperties().get(AT_END) instanceof ReadOnlyBooleanWrapper atEnd) {
            return atEnd;
        }
        var atEnd = new ReadOnlyBooleanWrapper(list, "atEnd", true);
        list.getProperties().put(AT_END, atEnd);
        return atEnd;
    }

    /**
     * Makes a vertical list as tall as its first rows, as ComboBox's visibleRowCount does for its popup. For example
     * for a few rows in a page, where none should show cut off at its end. 0 for none, the default, where the list
     * takes the stock 400 px.
     */
    public static void setVisibleRowCount(ListView<?> list, int count) {
        if (count > 0) {
            list.getProperties().put(VISIBLE_ROW_COUNT, count);
        } else {
            list.getProperties().remove(VISIBLE_ROW_COUNT);
        }
        list.requestLayout();
    }

    public static int getVisibleRowCount(ListView<?> list) {
        return list.getProperties().get(VISIBLE_ROW_COUNT) instanceof Integer count ? count : 0;
    }

    /**
     * Runs the handler when a vertical scroll comes within one viewport of the end of its content, as React Native's
     * onEndReached. For example to load the next page of a feed. UIKit and Compose leave the app to watch the offset.
     * It runs once per approach. It runs again only after the content got longer, or after the scroll left that range
     * and came back. It also runs once laid out for content that ends within that range from the start. Null removes
     * it.
     */
    public static void setOnEndReached(ScrollPane scroll, Runnable handler) {
        if (scroll.getProperties().remove(END_REACHED) instanceof PaneEnd old) {
            old.dispose();
        }
        if (handler != null) {
            scroll.getProperties().put(END_REACHED, new PaneEnd(scroll, handler));
        }
    }

    /**
     * {@link #setOnEndReached(ScrollPane, Runnable)} for a list. It runs again after more items came in. The distance
     * to the end is estimated from the rows that show. Needs the theme's list skin.
     */
    public static void setOnEndReached(ListView<?> list, Runnable handler) {
        if (handler != null) {
            list.getProperties().put(END_REACHED, new RowsEnd(list, handler));
        } else {
            list.getProperties().remove(END_REACHED);
        }
        if (handler != null && list.getSkin() != null && !(list.getSkin() instanceof ScrollingListViewSkin)
                && list.getProperties().put(END_REACHED_WARNED, Boolean.TRUE) == null) {
            System.getLogger("mobilefx-controls").log(System.Logger.Level.WARNING,
                    "onEndReached needs the theme's list skin, the list has a " + list.getSkin().getClass().getName());
        }
    }

    /**
     * {@link #setOnEndReached(ScrollPane, Runnable)} at the content's start, such as for a chat that loads older
     * messages above. It runs once the scroll has gone a viewport or all the way from the start. Content that starts in
     * view does not count. A pane keeps its offset as content comes in above, so the handler runs again for each load
     * while it shows the start.
     */
    public static void setOnStartReached(ScrollPane scroll, Runnable handler) {
        if (scroll.getProperties().remove(START_REACHED) instanceof PaneEnd old) {
            old.dispose();
        }
        if (handler != null) {
            scroll.getProperties().put(START_REACHED, new PaneStart(scroll, handler));
        }
    }

    /**
     * {@link #setOnStartReached(ScrollPane, Runnable)} for a list. It runs again after more items came in above, which
     * leave the rows in view where they are. Rows that {@link #setStackFromEnd stack from the end} and start in view
     * count from the start. Rows are tracked by identity, so a handler that loads older items keeps the existing item
     * objects. A list rebuilt from equal but new objects starts over at its start. Needs the theme's list skin.
     */
    public static void setOnStartReached(ListView<?> list, Runnable handler) {
        if (handler != null) {
            list.getProperties().put(START_REACHED, new RowsStart(list, handler));
        } else {
            list.getProperties().remove(START_REACHED);
        }
        if (handler != null && list.getSkin() != null && !(list.getSkin() instanceof ScrollingListViewSkin)
                && list.getProperties().put(START_REACHED_WARNED, Boolean.TRUE) == null) {
            System.getLogger("mobilefx-controls").log(System.Logger.Level.WARNING,
                    "onStartReached needs the theme's list skin, the list has a " + list.getSkin().getClass().getName());
        }
    }

    // the list's skin after its rows moved or came in, or a handler changed
    static void rowsMoved(ListView<?> list, ScrollingVirtualFlow<?> flow) {
        if (list.getProperties().get(END_REACHED) instanceof RowsEnd end) {
            end.flow = flow;
            end.changed();
        }
        if (list.getProperties().get(START_REACHED) instanceof RowsEnd start) {
            start.flow = flow;
            start.changed();
        }
    }

    // the list's skin after its items were replaced as a whole
    static void itemsReplaced(ListView<?> list) {
        if (list.getProperties().get(START_REACHED) instanceof RowsStart start) {
            start.left = false;
        }
    }

    private static void revealLaidOut(ScrollPane scroll, Node node) {
        double range = range(scroll);
        if (range <= 0) {
            return;
        }
        var bounds = scroll.getContent().sceneToLocal(Nodes.sceneBounds(node));
        double viewport = scroll.getViewportBounds().getHeight();
        double top = Math.min(bounds.getMinY(), Math.max(getOffset(scroll), bounds.getMaxY() - viewport));
        scroll.setVvalue(Math.max(0, Math.min(range, top)) / range);
    }

    private Scrolling(Region scroll, boolean horizontal, Target target) {
        this.scroll = scroll;
        this.horizontal = horizontal;
        this.target = target;
        finger = new DragVelocity(horizontal ? Orientation.HORIZONTAL : Orientation.VERTICAL);
        settle = new SpringTransition(BOUNCE_PRECISION, offset -> target.move(offset - target.offset()));
        toTop.setOnFinished(event -> toTopDone());
        scroll.getProperties().put(Scrolling.class, this);
        if (scroll instanceof Control control) {
            control.skinProperty().addListener(hideBarNow);
        }
        hideBarNow.invalidated(null);
        listen(scroll);
    }

    /**
     * The header is a node beside the scroll, such as a list's large title. Drags that start on it also scroll, and it
     * moves along past the top.
     */
    void setHeader(Node header) {
        if (this.header != null) {
            stopListening(this.header);
            this.header.getTransforms().remove(shift);
        }
        this.header = header;
        if (header != null) {
            listen(header);
        }
    }

    private void listen(Node node) {
        node.addEventFilter(TouchEvent.TOUCH_PRESSED, onTouchPressed);
        node.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        node.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        node.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        node.addEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, onEntered);
        node.addEventFilter(Gestures.CANCELED, onCanceled);
        node.addEventFilter(ScrollEvent.ANY, onScroll);
    }

    private void stopListening(Node node) {
        node.removeEventFilter(TouchEvent.TOUCH_PRESSED, onTouchPressed);
        node.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        node.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        node.removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        node.removeEventFilter(MouseEvent.MOUSE_ENTERED_TARGET, onEntered);
        node.removeEventFilter(Gestures.CANCELED, onCanceled);
        node.removeEventFilter(ScrollEvent.ANY, onScroll);
    }

    /**
     * Leaves the drags to the node again, such as when the skin that installed it is removed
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
        var bar = bar();
        if (bar != null) {
            bar.setOpacity(1);
        }
        if (scroll instanceof Control control) {
            control.skinProperty().removeListener(hideBarNow);
        }
        stopListening(scroll);
        setHeader(null);
        target.dispose();
    }

    /**
     * Ends a fling, a bounce, and a finger's drag where they are, with the content back inside its edges. For example
     * for a menu's rows that are replaced.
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
     * Stops the scroll toward where {@link #onRest} wants the content. A jump by the app replaces it.
     */
    void stopSettling() {
        settle.stop();
    }

    /**
     * Scrolls the content back to its top from wherever it is or goes, such as on a tap on iOS's status bar
     */
    void scrollToTop() {
        stop();
        double offset = target.offset();
        if (horizontal || offset <= 0) {
            return;
        }
        showBar();
        if (!Motion.isOn(scroll)) {
            target.move(-offset);
            toTopDone();
            return;
        }
        aboveTop = offset;
        toTop.start(offset);
    }

    private void towardTop(double above) {
        target.move(above - aboveTop);
        aboveTop = above;
    }

    // a list's estimate may be short of its top
    private void toTopDone() {
        if (scroll instanceof ScrollingVirtualFlow<?> flow) {
            flow.setPosition(0);
        }
    }

    /**
     * Whether the current or last press scrolled or stopped a fling, so that a list's release picks nothing
     */
    boolean scrolledSincePress() {
        return scrolled;
    }

    /**
     * Whether a finger drags the content now, also one that holds it still
     */
    boolean isDragged() {
        return dragging;
    }

    private boolean moving() {
        return (fling.running && Math.abs(fling.velocity) > TAP_STOPS_FLING)
                || (bounce.getStatus() == Animation.Status.RUNNING && Math.abs(bounce.getVelocity()) > TAP_STOPS_FLING)
                // content past an end is on its way back, however slow at its turn
                || overscroll != 0;
    }

    // Glass sends a finger's touch before its mouse press, so the touch comes while the content still moves. A control
    // that reads touches, such as Drag, would take the press that stops the content as its own and light up. No UIKit
    // or Compose control lights up under a press that stopped its scroller.
    private void touchPressed(TouchEvent event) {
        if (event.getTouchCount() == 1 && !leavesDragToOuter() && moving()) {
            event.consume();
        }
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        keepTextFocus(event);
        nested = isInsideNested(event);
        // a press on a list inside, or on a node that claims its drags, stops the content too, as UIKit and Compose
        // stop it on touch-down. The drag decides whether the content follows.
        if (leavesDragToOuter()) {
            start = Double.NaN;
            scrolled = false;
            return;
        }
        boolean wasFlinging = moving();
        caught = fling.running || settle.getStatus() == Animation.Status.RUNNING;
        fling.stop();
        flingOn.stop();
        // the finger catches a bounce where it is
        bounce.stop();
        settle.stop();
        toTop.stop();
        followTheme();
        past = android ? overscroll : rubberBandOvershoot(overscroll, viewport());
        start = along(event);
        startAcross = across(event);
        lastY = start;
        stopResampling();
        dragging = false;
        scrolled = wasFlinging;
        // a pull or a keyboard's drag whose release never came, such as when the app went to the background under the
        // finger
        cancelPull();
        releaseKeyboard(0);
        pressNanos = nanoTime.getAsLong();
        finger.press(pressNanos, start, event.isSynthesized());
        touchClock = Long.MAX_VALUE;
        sampleAges = 0;
        sampleClock(event);
        if (wasFlinging) {
            event.consume();
        }
    }

    // ScrollPaneBehavior focuses the pane at the press, which took the focus and the keyboard from a text beside a
    // drag. On Android they stay under a drag that scrolls the page (the S20, Android 13), on UIKit and SwiftUI too
    // (the iPhone, iOS 27). So the press ends below the pane, as the behavior would end it. The pane takes the focus at
    // the lift of a tap, which hides the keyboard.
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

    // InputTraits.setKeyboardDismissMode. A native view resigns first responder, here the root takes the focus. Not
    // when the host hands the keyboard to the finger or the drag moves it. Not for the scroll pane of a text area,
    // which scrolls its text. Set on a ScrollPane, or on a list's ListView.
    private void dismissKeyboard(MouseEvent event) {
        var scene = scroll.getScene();
        var owner = scene == null ? null : scene.getFocusOwner();
        Node traits = scroll instanceof ScrollPane ? scroll : scroll instanceof ScrollingVirtualFlow<?> ? scroll.getParent() : null;
        var mode = traits == null ? KeyboardDismissMode.NONE : InputTraits.keyboardDismissMode(traits);
        if (!event.isSynthesized() || mode == KeyboardDismissMode.NONE || isInText(scroll) || owner == null
                || !KeyboardLift.takesText(owner)) {
            return;
        }
        // Compose's imeNestedScroll also opens the keyboard that went down for the focused field
        var root = MobileRoot.of(scroll);
        if (mode == KeyboardDismissMode.INTERACTIVE && MobileTheme.keyboardScroll() != null && root != null) {
            keyboardScroll = MobileTheme.keyboardScroll();
            keyboardAt = root.getHostKeyboardOverlap();
            keyboardShown = Math.max(keyboardAt, keyboardScroll.shown());
            keyboardMoved = false;
        } else if (MobileTheme.hasKeyboard(owner) && (mode != KeyboardDismissMode.INTERACTIVE || !MobileTheme.keyboardFollowsFinger())) {
            scene.getRoot().requestFocus();
        }
    }

    // Compose's WindowInsetsNestedScrollConnection. The whole step goes to the keyboard, also the part past its end.
    private void moveKeyboard(double pixels) {
        keyboardAt = Math.max(0, Math.min(keyboardShown, keyboardAt + pixels));
        keyboardMoved = true;
        keyboardScroll.scrolled(pixels);
    }

    /**
     * The keyboard moved by the drag takes the speed of a release toward hidden while it is up, and toward shown at the
     * content's end. Otherwise it goes to whichever state is nearer, as Compose's onPreFling and onPostFling.
     *
     * @param velocity [px/s] of the content, positive toward the end
     * @return what the content keeps
     */
    private double releaseKeyboard(double velocity) {
        var released = keyboardScroll;
        keyboardScroll = null;
        if (released == null || !keyboardMoved) {
            return velocity;
        }
        // Compose caps the release at maximumFlingVelocity before onPreFling, so the host's spline sees the same speed
        velocity = Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity));
        boolean takes = velocity < 0 ? keyboardAt > 0 : !target.overflows() || target.atEdge(1);
        released.released(takes || velocity < 0 ? velocity : 0);
        if (takes && velocity < 0) {
            flingPastKeyboard(velocity);
        }
        return takes ? 0 : velocity;
    }

    // Compose's onPreFling. A spline that takes the keyboard past hidden finishes the keyboard at hidden. The content
    // then flings on with the speed the spline still had, as the host's spline on the same curve.
    private void flingPastKeyboard(double velocity) {
        double way = Motion.SCROLL_SPLINE.distance(velocity);
        if (-way <= keyboardAt) {
            return;
        }
        double before = 0;
        double after = Motion.SCROLL_SPLINE.seconds(way);
        for (int i = 0; i < 32; i++) {
            double seconds = (before + after) / 2;
            if (-Motion.SCROLL_SPLINE.position(way, seconds) < keyboardAt) {
                before = seconds;
            } else {
                after = seconds;
            }
        }
        // the spline's position clamps a time before the release, so a crossing sooner than that takes its own span
        double from = Math.max(0, after - Coast.SPEED_SECONDS);
        pastKeyboard = after == from ? velocity
                : (Motion.SCROLL_SPLINE.position(way, after) - Motion.SCROLL_SPLINE.position(way, from)) / (after - from);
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

    private void dragged(MouseEvent event) {
        if (Double.isNaN(start)) {
            return;
        }
        double y = along(event);
        sampleClock(event);
        if (!dragging) {
            double dy = Math.abs(y - start);
            if (dy <= Gestures.TOUCH_SLOP || dy < Math.abs(across(event) - startAcross)) {
                return;
            }
            // A list inside keeps the drag, unless it starts at the list's end that way. Then the content here goes on,
            // with UIKit's motion also past its own edge, as on an iPhone (measured). On Android the list keeps the
            // drag also at its end. That follows Compose, where the child that gets the touch owns the gesture and
            // hands the rest on (outer). It does not follow the S20's Views, whose parent takes it. A control that
            // caught the touch since the press keeps it too, such as a range slider's thumb once it is dragged. A press
            // that stopped a fling never reached them, so the content follows that finger, as UIScrollView and
            // Compose's scrollable keep following the touch that caught them.
            double toward = start - y;
            var below = (Node) event.getSource();
            if (!scrolled && (isClaimed(event.getTarget() instanceof Node node ? node : null, below, horizontal, toward)
                    || nested && (!target.overflows() || android))) {
                start = Double.NaN;
                rest();
                return;
            }
            // the control's from here on, unless the press stopped a fling and never reached it
            if (!android && !scrolled && Gestures.isKeptByControl(event.getTarget(), below, nanoTime.getAsLong() - pressNanos)) {
                canceled();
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
        finger.add(nanoTime.getAsLong(), y);
    }

    // The touch clock against nanoTime's, from the newest sample at each event of the drag. Each handler runs some time
    // after its sample, so the least of these differences is the closest to zero delay.
    private void sampleClock(MouseEvent event) {
        var touch = resamples && event.isSynthesized() ? MobileTheme.getSystemTouch() : null;
        if (touch != null && touch.nanos.length > 0) {
            touchClock = Math.min(touchClock, nanoTime.getAsLong() - touch.nanos[touch.nanos.length - 1]);
        }
    }

    // iOS delivers the touch samples as they come, not with the frames. At slow speeds a frame got none and the next
    // two, and the content stepped 0 and 2 pixels. As Android's InputConsumer does for every app, each frame moves the
    // content to where the finger was a little before it, from the drag's start on. The mouse events only keep count.
    private void startResampling() {
        var touch = touchClock != Long.MAX_VALUE ? MobileTheme.getSystemTouch() : null;
        if (touch == null || touch.nanos.length == 0) {
            return;
        }
        shown = fingerAt(touch, touchNanos(nanoTime.getAsLong()), RESAMPLE_LATENCY);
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
     * Moves the content to where the finger was a little before the frame, while the frames move it
     *
     * @param nanos of the frame, on the clock of {@link #nanoTime}
     */
    void frame(long nanos) {
        var touch = resampling ? MobileTheme.getSystemTouch() : null;
        if (touch == null || touch.nanos.length == 0) {
            return;
        }
        double at = fingerAt(touch, touchNanos(nanos), resampleLatency(touch));
        scrollBy(shown - at, true);
        shown = at;
    }

    // [ns] on the touch clock. The system's time of the frame, against which the start of a pulse jitters. Otherwise
    // the time through touchClock.
    private long touchNanos(long nanos) {
        long frame = MobileTheme.getSystemFrameNanos();
        return frame != 0 ? frame : nanos - touchClock;
    }

    // [ns] before the system's frame time at which the frame shows the finger. The least age of the newest sample in
    // the last frames, plus RESAMPLE_MARGIN. On iOS 27 (iPhone 14 Pro) the sample was 12 to 15 ms old in every frame.
    // So Android's 5 ms predicted 7 to 10 ms in each, and a frame whose sample came late stood still. Without the frame
    // times RESAMPLE_LATENCY.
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
     * InputConsumer::resampleTouchState. The finger at the latency before the time, between the two samples around it,
     * or past the newest along the last two by RESAMPLE_MAX_PREDICTION at most. Not by half their gap as on Android,
     * which a 120 Hz finger would outrun in a frame without a sample.
     *
     * @param nanos   on the clock of the touch samples
     * @param latency [ns]
     * @return [scene px] along the axis
     */
    private double fingerAt(TouchSamples touch, long nanos, long latency) {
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

    private void released(MouseEvent event) {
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
            rest();
            return;
        }
        dragging = false;
        if (resampling) {
            stopResampling();
            // the way the frames had left to the last sample
            var touch = MobileTheme.getSystemTouch();
            if (touch != null && touch.nanos.length > 0) {
                scrollBy(shown - (horizontal ? touch.x : touch.y)[touch.nanos.length - 1], true);
            }
        }
        // [px/s] of the content, positive when scrolling down
        double velocity = releaseKeyboard(-finger.lift(nanoTime.getAsLong(), android ? Motion.Scheme.ANDROID : Motion.Scheme.IOS));
        // The bars snap after a stretch too. Compose's applyToFling flings on into the edge, and the bars get its
        // speed.
        double intoEdge = pulled == 0 && velocity * overscroll > 0 ? velocity : 0;
        if (letGo(velocity)) {
            for (DoubleConsumer barSettle : barSettles.values()) {
                barSettle.accept(intoEdge);
            }
            return;
        }
        var outer = outer();
        if (outer != null && outer.letGo(velocity)) {
            hideBar.start(BAR_VISIBLE_AFTER);
        } else if (Math.abs(velocity) > minFling()) {
            fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
        } else {
            rest(velocity);
            // such as a top app bar moved halfway by the drag, which Compose's onPostFling brings to rest
            if (outer != null) {
                outer.rest(velocity);
            }
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    /**
     * A pull or a stretch left by the finger goes back. False without one.
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private boolean letGo(double velocity) {
        boolean pulling = pulled != 0;
        // a stretch that the pull released recedes already
        boolean stretched = pulling ? past != 0 : overscroll != 0;
        if (pulling) {
            double pixels = pulled;
            pulled = 0;
            pull.released(pixels, -velocity);
        }
        if (stretched) {
            settleOverscroll(pulling ? 0 : velocity);
        }
        return pulling || stretched;
    }

    // On Android the nearest scroller around this one that scrolls the same way and takes what it leaves at an edge.
    // Null on iOS, where each goes past its own edges.
    private Scrolling outer() {
        if (!android) {
            return null;
        }
        for (var node = scroll.getParent(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof Scrolling outer && outer.horizontal == horizontal) {
                return outer;
            }
        }
        return null;
    }

    // Compose's onPreScroll. A pull around this one goes back first, or a sheet below its largest detent goes up first.
    private boolean takesFirst(double pixels) {
        return pull != null && (pulled != 0 || pixels > 0 && pull.roomUp() > 0);
    }

    /**
     * Moves the pull by a finger's step
     *
     * @return [px] of a step up that went past its top, which it did not consume
     */
    private double pullBy(double pixels) {
        if (android && past < 0) {
            settleOverscroll(0);
        }
        double top = -pull.roomUp();
        double next = pulled - pixels;
        pulled = Math.max(top, next);
        pull.pulled(pulled);
        // when the pull reaches its top, the content scrolls with the drag from here
        if (pulled == top) {
            pulled = 0;
            return Math.max(0, top - next);
        }
        return 0;
    }

    /**
     * Moves the content for a scroller inside, as Compose's onPostScroll (performRawScroll), without going past an
     * edge. Or moves the pull at the top.
     *
     * @return [px] that it could not take
     */
    private double takeNested(double pixels) {
        if (pull != null && pixels < 0 && target.atEdge(-1)) {
            scrollBy(pixels, true);
            return 0;
        }
        showBar();
        return target.move(pixels);
    }

    // whether a fling toward the side goes on here, Compose's onPostFling
    private boolean takesFling(double side) {
        return target.overflows() && !target.atEdge(side);
    }

    // [px/s] a slower release leaves the content where it is
    private double minFling() {
        return android ? Motion.SCROLL_SPLINE_MIN : Motion.SCROLL_DECAY_MIN;
    }

    // The press may have caught the content while it moved. In Compose a press on a running scroll starts a drag at
    // once, and the end of that drag snaps (shouldScrollImmediately, foundation/gestures/Scrollable.kt at androidx
    // 0fdef378). A tap at rest does not.
    private void rest() {
        settleOverscroll(0);
        if (!android || caught) {
            rest(0);
        }
    }

    /**
     * Springs the content to where {@link #onRest} wants it, such as off a half collapsed large title
     *
     * @param velocity [px/s] of the content, positive toward the end
     */
    private void rest(double velocity) {
        for (DoubleConsumer barSettle : barSettles.values()) {
            barSettle.accept(0);
        }
        if (snap == null || overscroll != 0) {
            return;
        }
        double offset = target.offset();
        double to = snap.applyAsDouble(offset);
        if (to == offset) {
            return;
        }
        if (!Motion.isOn(scroll)) {
            target.move(to - offset);
            return;
        }
        settle.set(offset);
        if (android) {
            // Compose's snap from rest on the scheme's effects spring, Views' with the Views scheme
            var spring = Motion.Token.DEFAULT_EFFECTS.spring(scheme(), scroll);
            if (spring != null) {
                settle.animateTo(spring, to, 0);
            } else {
                settle.animateTo(to, Motion.topAppBarSnap(Math.abs(to - offset), snapHeight.getAsDouble()), Motion.DECELERATE);
            }
        } else {
            settle.animateTo(Motion.TITLE_SNAP, to, velocity);
        }
    }

    private MobileTheme.AndroidMotion scheme() {
        return scroll instanceof ScrollPane pane && pane.getSkin() instanceof ScrollingScrollPaneSkin skin
                ? skin.getScheme() : MobileTheme.AndroidMotion.STANDARD;
    }

    // inside the scroll or its header, whichever got the event
    private boolean isInsideNested(MouseEvent event) {
        return isClaimed(event.getTarget() instanceof Node target ? target : null, (Node) event.getSource(), horizontal);
    }

    /**
     * Whether a drag along the axis that starts on the node belongs to it or to a parent below the given one. That is
     * a list that scrolls that way, a node left alone, such as for a swipe between tabs, or a node with a
     * {@link Gestures#onPan} pan.
     */
    static boolean isClaimed(Node start, Node below, boolean horizontal) {
        return isClaimed(start, below, horizontal, 0);
    }

    /**
     * @param toward positive for a drag that scrolls toward the end, negative toward the start, 0 for either. A list at
     *               that end, or a pager at that edge, leaves the drag alone, unless its press caught it on its way.
     */
    static boolean isClaimed(Node start, Node below, boolean horizontal, double toward) {
        for (var node = start; node != null && node != below; node = node.getParent()) {
            var own = node.getProperties().get(Scrolling.class);
            if (own instanceof Scrolling nested && nested.horizontal == horizontal && nested.target.overflows()
                    && (toward == 0 || nested.scrolled || !nested.target.atEdge(toward))
                    || own instanceof Orientation axis && (axis == Orientation.HORIZONTAL) == horizontal || own == Boolean.TRUE
                    || own instanceof EdgedDrags edged && (edged.axis() == Orientation.HORIZONTAL) == horizontal
                    && (toward == 0 || !edged.atEdge().test(toward))
                    || node.getProperties().get(Gestures.class) instanceof Gestures gestures && gestures.hasPan()) {
                return true;
            }
        }
        return false;
    }

    // a nested one that cannot move passes the drag up, like a UIScrollView in a scrolling one
    private boolean leavesDragToOuter() {
        if (target.overflows()) {
            return false;
        }
        for (var node = scroll.getParent(); node != null; node = node.getParent()) {
            if (node.getProperties().get(Scrolling.class) instanceof Scrolling outer && outer.horizontal == horizontal) {
                return true;
            }
        }
        return false;
    }

    // A stock button stays pressed until the release and arms again when the finger comes back over it. That happens at
    // the lift after a step that outran the content, or on the way back from past an edge.
    private void entered(MouseEvent event) {
        if (dragging) {
            event.consume();
        }
    }

    private void canceled() {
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
            rest(0);
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    // the pull goes back without a refresh, as UIRefreshControl and SwipeRefreshLayout do after a canceled touch
    private void cancelPull() {
        if (pulled != 0) {
            double pixels = pulled;
            pulled = 0;
            pull.canceled(pixels);
        }
    }

    // the stretch or the rubber band as the theme has it now. A press on content that is still past an edge keeps its
    // own.
    private void followTheme() {
        var motion = target.motion();
        boolean stretches = motion != null ? motion == Motion.Scheme.ANDROID : MobileTheme.getPlatform() == MobileOs.ANDROID;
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
        // Compose's nested scrolling (ScrollingLogic.performScroll). The scroller around goes first for its pull. Then
        // this one moves, and the one around gets what this one leaves. The rest goes past this one's edge.
        var outer = finger ? outer() : null;
        if (outer != null && past == 0 && outer.pull != pull && outer.takesFirst(pixels)) {
            // and this one goes on with what it did not consume (PullToRefresh.kt:377-380, androidx 0fdef378)
            pixels = outer.pullBy(pixels);
            if (pixels == 0) {
                return true;
            }
        }
        // also down from a caught overscroll at the top, as Compose's pull takes what a drag leaves there
        // (PullToRefresh.kt:335-353) and its stretch then recedes (AndroidOverscroll.android.kt:626-646, androidx
        // 0fdef378). UIScrollView keeps the rubber band under the finger.
        boolean pulls = past == 0 || pulled != 0 || (past < 0 && pixels < 0);
        if (finger && pull != null && pulls && (pulled != 0 || (pixels < 0 && target.atEdge(-1)) || (pixels > 0 && pull.roomUp() > 0))) {
            // with the rest of a step up, past the sheet or an empty pull. Compose's nested scrolling also hands on
            // what the pull did not consume (PullToRefresh.kt:372-383, androidx 0fdef378).
            double rest = pullBy(pixels);
            if (rest != 0) {
                scrollBy(rest, true);
            }
            return true;
        }
        if (finger && past != 0) {
            // back toward the content takes the overscroll first
            double next = past + pixels;
            if (next * past > 0) {
                past = next;
                showOverscroll(android ? past : rubberBand(past, viewport()));
                return true;
            }
            past = 0;
            showOverscroll(0);
            pixels = next;
        }
        // Compose's onPreScroll of imeNestedScroll. Down closes the keyboard first.
        if (finger && keyboardScroll != null && pixels < 0 && keyboardAt > 0) {
            moveKeyboard(pixels);
            return true;
        }
        double before = target.position();
        // the pixels beyond the edge
        double rest = target.move(pixels);
        if (outer != null && rest != 0) {
            rest = outer.takeNested(rest);
        }
        // and its onPostScroll, up past the end opens it
        if (finger && keyboardScroll != null && rest > 0 && keyboardAt < keyboardShown) {
            moveKeyboard(rest);
            return true;
        }
        if (finger && rest != 0 && bouncesAt(rest, true)) {
            past = rest;
            showOverscroll(android ? past : rubberBand(past, viewport()));
            return true;
        }
        return target.position() != before;
    }

    /**
     * @param side   negative for the top or left edge
     * @param finger whether a finger moves it. A pull takes that at the top, a fling goes past it there too.
     */
    private boolean bouncesAt(double side, boolean finger) {
        if (!Motion.isOn(scroll) || viewport() <= 0 || (finger && side < 0 && pull != null) || (textField && android)) {
            return false;
        }
        // UIScrollView's alwaysBounceVertical, which lists set. Not where a pull owns the top, and not for UITextView.
        return target.overflows() || (!android && !horizontal && pull == null && !textField);
    }

    /**
     * Springs the content back to the edge. On iOS it uses the finger's speed. On Android it uses only the speed of a
     * flick back into the content, since a release there starts the stretch from rest.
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
        } else if (android) {
            bounce(overscroll, velocity * overscroll < 0 ? velocity : 0);
        } else {
            // the bounce moves the rubber band's offset, which follows the finger slower the farther it is out
            double dimension = viewport();
            double slope = RUBBER_BAND / Math.pow(Math.abs(rubberBandOvershoot(overscroll, dimension)) * RUBBER_BAND / dimension + 1, 2);
            bounce(overscroll, Math.max(-MAX_BOUNCE_VELOCITY, Math.min(MAX_BOUNCE_VELOCITY, velocity * slope)));
        }
        hideBar.start(BAR_VISIBLE_AFTER);
    }

    /**
     * Fling into the edge. It goes past the edge with the speed it had.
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
        bounce.set(from);
        bounce.animateTo(android ? Motion.STRETCH : ios, 0, velocity);
    }

    private void bounced(double value) {
        if (value * bounceSide < 0) {
            // a flick back into the content passed the edge and scrolls on from there
            double velocity = bounce.getVelocity();
            bounce.stop();
            showOverscroll(0);
            if (Math.abs(velocity) > minFling()) {
                fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, velocity)));
            }
        } else if (android && Math.abs(value) > viewport()) {
            // EdgeEffect stops the stretch at a pulled viewport and recedes from rest
            double stop = Math.signum(value) * viewport();
            bounce.continueFrom(stop, 0);
            showOverscroll(stop);
        } else {
            showOverscroll(value);
        }
    }

    /**
     * @param value pixels past the end, negative past the start. The content's offset on iOS and the stretch's pull on
     *              Android.
     */
    private void showOverscroll(double value) {
        overscroll = value;
        if (value == 0) {
            // no transform and no hold at rest on content that the pane may replace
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
        var content = target.content();
        var node = target.overscrolled();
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
        double dimension = viewport();
        if (android) {
            double scale = 1 + stretch(value, dimension);
            // a flow places its cells in viewport coordinates
            double pivot = stretchPivot(value, node == content && !(target instanceof FlowTarget) ? target.offset() : 0, dimension);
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

    // A stretch repaints the whole viewport at each scale (45-80 ms a frame on the S20). A rubber band repaints at each
    // offset (a page of controls on the iPhone lagged). A cached one scales or moves a texture. JavaFX draws a cache
    // under a Scale along one axis off by the scale of its last repaint, see jfx-static-feature's
    // bugfixes.CacheFilterScale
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
        // Content cached by the app stays as it is. A skin's viewport goes back to the stock skin's cache.
        cached = node != null && (!node.isCache() || node != target.content()) ? node : null;
        if (cached != null) {
            wasCache = cached.isCache();
            wasHint = cached.getCacheHint();
            cached.setCacheHint(CacheHint.SCALE);
            cached.setCache(true);
        }
        // A viewport's own clip grows with it. Its parent's clip keeps what shows where the viewport's clip is at rest.
        var parent = node == null || node == target.content() || node.getClip() == null ? null : node.getParent();
        if (parent != null && parent.getClip() == null && parent.getProperties().get(SheetFrame.class) instanceof SheetFrame frame) {
            clippedSheet = frame;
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

    /**
     * UIScrollView's rubber band, how far the content moves for a finger that pulls it past the edge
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
     * EdgeEffect's dampStretchVector (Android 12). The content grows by this fraction along the axis.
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

    private double viewport() {
        return target.viewport();
    }

    private double along(MouseEvent event) {
        return horizontal ? event.getSceneX() : event.getSceneY();
    }

    private double across(MouseEvent event) {
        return horizontal ? event.getSceneY() : event.getSceneX();
    }

    private void showBar() {
        hideBar.stop();
        fade(bar(), 1, BAR_FADE_IN);
        if (!dragging && !fling.running) {
            hideBar.start(BAR_VISIBLE_AFTER);
        }
    }

    private void hideBars() {
        // also the other way's, which no finger scrolls, so the theme's opacity would leave it lit
        for (Node node : scroll.getChildrenUnmodifiable()) {
            if (node instanceof ScrollBar other) {
                other.setOpacity(0);
            }
        }
        var bar = bar();
        if (bar != null) {
            bar.setOpacity(0);
        }
    }

    // looked up once per skin, a lookup parses the selector and collects a set
    private ScrollBar bar() {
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

    // the way to the top on UIScrollView's curve, also with Reduce Motion
    final class ToTop extends Transition {

        ToTop() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param way [px] above the top at the start
         */
        void start(double way) {
            this.way = way;
            setCycleDuration(Duration.seconds(Motion.SCROLL_TO_TOP.seconds(way)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            towardTop(way - Motion.SCROLL_TO_TOP.position(way, fraction * getCycleDuration().toSeconds()));
        }

        private double way;

    }

    /**
     * Moves the content along the path of the platform's fling, {@link Motion#SCROLL_DECAY} for -mobile-motion ios and
     * {@link Motion#SCROLL_SPLINE} for android. It ends when the path is over or the content is at an edge. Where the
     * content bounces, it passes the edge with the speed it has at the edge.
     */
    final class Coast extends Transition {

        Coast() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param velocity [px/s] of the content at the release, positive toward the end
         */
        void start(double velocity) {
            start(velocity, null);
        }

        /**
         * @param handedBy the scroller inside whose fling goes on here, null for this one's own
         */
        void start(double velocity, Scrolling handedBy) {
            this.handedBy = handedBy;
            curve = android ? Motion.SCROLL_SPLINE : Motion.SCROLL_DECAY;
            way = curve.distance(velocity);
            done = 0;
            this.velocity = velocity;
            setCycleDuration(Duration.seconds(curve.seconds(way)));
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
            double at = curve.position(way, seconds);
            double step = at - done;
            // two pulses of one time are no stop
            if (step == 0 && fraction < 1) {
                return;
            }
            done = at;
            velocity = (at - curve.position(way, seconds - SPEED_SECONDS)) / SPEED_SECONDS;
            boolean moved = scroll.getScene() != null && scrollBy(step, false);
            // goes on in the scroller around at its edge, Compose's dispatchPostFling
            var outer = fraction < 1 && target.atEdge(way) ? outer() : null;
            if (outer != null && outer.takesFling(way)) {
                stop();
                outer.fling.start(velocity, Scrolling.this);
                return;
            }
            // A jump to the end rests at the edge. One that goes on for a scroller inside does not go past it
            // (Compose's SideEffect scroll).
            if (moved && fraction < 1 && target.atEdge(way) && (handedBy != null || bouncesAt(way, false))) {
                stop();
                if (edgeFling != null) {
                    edgeFling.accept(velocity);
                }
                for (DoubleConsumer barSettle : barSettles.values()) {
                    barSettle.accept(velocity);
                }
                // what this one cannot take goes back to the stretch of the one inside, Compose's applyToFling
                if (handedBy == null) {
                    absorb(velocity);
                } else if (handedBy.bouncesAt(way, false)) {
                    handedBy.absorb(velocity);
                }
                return;
            }
            if (!moved || fraction >= 1) {
                stop();
                rest(moved ? velocity : 0);
            }
        }

        private Fling curve;
        private Scrolling handedBy;
        // [px] to where the fling ends, and how far along it the content is
        private double way;
        private double done;
        // [px/s] as of the last pulse
        double velocity;
        boolean running;

        // over which the speed is taken from the curve
        private static final double SPEED_SECONDS = 0.001;

    }

    /**
     * What a finger moves, a ScrollPane's content or a VirtualFlow's cells
     */
    private interface Target {

        // returns the pixels past an edge that it could not move
        double move(double pixels);

        // changes whenever it moved
        double position();

        boolean atEdge(double side);

        boolean overflows();

        double viewport();

        // pixels it is scrolled, in the coordinates of content()
        double offset();

        // what scrolls
        Node content();

        // What goes past an edge. The viewport in place of a content that a cache at a phone's 3x cannot hold. It then
        // repaints each frame.
        Node overscrolled();

        // -mobile-motion from the theme's skin, null without one
        Motion.Scheme motion();

        void dispose();

    }

    private static class PaneTarget implements Target {

        PaneTarget(ScrollPane scroll, boolean horizontal) {
            this.scroll = scroll;
            this.horizontal = horizontal;
            // With INPUT_TOUCH, that is on the phones, the skin pans by itself and past the edges. So the drags end in
            // the skin's pane that holds the content. That pane fills the viewport also beside short content, such as
            // right of lines.
            scroll.contentProperty().addListener(contentChanged);
            endDragsAt(null, scroll.getContent());
        }

        @Override
        public double move(double pixels) {
            double range = range();
            if (range <= 0) {
                return pixels;
            }
            var position = horizontal ? scroll.hvalueProperty() : scroll.vvalueProperty();
            double min = horizontal ? scroll.getHmin() : scroll.getVmin();
            double max = horizontal ? scroll.getHmax() : scroll.getVmax();
            double target = position.get() + pixels / range * (max - min);
            double clamped = Math.max(min, Math.min(max, target));
            position.set(clamped);
            // what the clamp cut off, as a text area's skin reads the position back rounded through its scroll top
            return (target - clamped) / (max - min) * range;
        }

        @Override
        public double position() {
            return horizontal ? scroll.getHvalue() : scroll.getVvalue();
        }

        @Override
        public boolean atEdge(double side) {
            return side > 0
                    ? position() >= (horizontal ? scroll.getHmax() : scroll.getVmax())
                    : position() <= (horizontal ? scroll.getHmin() : scroll.getVmin());
        }

        @Override
        public boolean overflows() {
            return range() > 0;
        }

        @Override
        public double viewport() {
            var viewport = scroll.getViewportBounds();
            return viewport == null ? 0 : horizontal ? viewport.getWidth() : viewport.getHeight();
        }

        @Override
        public double offset() {
            return horizontal ? scroll.getHvalue() * range() : getOffset(scroll);
        }

        @Override
        public Node content() {
            return scroll.getContent();
        }

        @Override
        public Node overscrolled() {
            return scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.viewport() : scroll.getContent();
        }

        @Override
        public Motion.Scheme motion() {
            return scroll.getSkin() instanceof ScrollingScrollPaneSkin skin ? skin.getMotion() : null;
        }

        @Override
        public void dispose() {
            scroll.contentProperty().removeListener(contentChanged);
            endDragsAt(scroll.getContent(), null);
        }

        private double range() {
            return horizontal ? widthRange(scroll) : Scrolling.range(scroll);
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

    // A list header takes the scroll before the rows, as UIKit's large title and Compose's exitUntilCollapsed do.
    // Toward the end it collapses first. Toward the start it expands once the rows are back at their top.
    private static class FlowTarget implements Target {

        FlowTarget(ScrollingListViewSkin<?> skin) {
            this.skin = skin;
            flow = skin.flow();
        }

        // the pixels it moved come back rounded, so a rest counts only at an edge
        @Override
        public double move(double pixels) {
            double collapse = skin.getCollapse();
            double collapsing = pixels > 0 ? Math.max(0, Math.min(pixels, skin.headerLength() - collapse)) : 0;
            double rows = pixels - collapsing;
            double moved = rows == 0 ? 0 : flow.scrollByUser(rows);
            double rest = rowsAtEdge(rows) ? rows - moved : 0;
            if (rest < 0) {
                collapsing = Math.max(rest, -collapse);
                rest -= collapsing;
            }
            skin.setCollapse(collapse + collapsing);
            return rest;
        }

        @Override
        public double position() {
            return skin.getCollapse() + flow.getPosition();
        }

        @Override
        public boolean atEdge(double side) {
            return (side > 0 ? skin.getCollapse() >= skin.headerLength() : skin.getCollapse() <= 0) && rowsAtEdge(side);
        }

        // a short list still collapses its header
        @Override
        public boolean overflows() {
            return flow.overflows() || skin.headerLength() > 0;
        }

        @Override
        public double viewport() {
            return flow.getViewportLength();
        }

        // the rows' estimate is exact while the first one shows
        @Override
        public double offset() {
            return skin.getCollapse() + flow.getScrolled();
        }

        @Override
        public Node content() {
            return flow.getSheet();
        }

        // the cells of the viewport only
        @Override
        public Node overscrolled() {
            return flow.getSheet();
        }

        @Override
        public Motion.Scheme motion() {
            return flow.getMotion();
        }

        @Override
        public void dispose() {
        }

        private boolean rowsAtEdge(double side) {
            return !flow.overflows() || (side > 0 ? flow.getPosition() >= 1 : flow.getPosition() <= 0);
        }

        private final ScrollingListViewSkin<?> skin;
        private final ScrollingVirtualFlow<?> flow;

    }

    // the handler of setOnEndReached or setOnStartReached. Checked after the layout that moved the scroll or gave the
    // content its length.
    private abstract static class EndReached implements Runnable, InvalidationListener {

        EndReached(Region scroll, Runnable handler, Object key) {
            this.scroll = scroll;
            this.handler = handler;
            this.key = key;
            changed();
        }

        // within a viewport of the content's end or start, once laid out
        abstract boolean near();

        // grows with the content
        abstract double length();

        // once for all changes before the next layout, and the handler runs outside of it
        final void changed() {
            if (!pending) {
                pending = true;
                MobileRoot.afterNextLayout(scroll, this);
            }
        }

        @Override
        public final void invalidated(Observable observable) {
            changed();
        }

        @Override
        public final void run() {
            pending = false;
            if (scroll.getProperties().get(key) != this) {
                return;
            }
            boolean near = near();
            double length = length();
            boolean longer = length > this.length;
            this.length = length;
            if (!near) {
                reached = false;
            } else if (!reached || longer) {
                reached = true;
                handler.run();
            }
        }

        private final Region scroll;
        private final Runnable handler;
        private final Object key;
        private boolean pending;
        private boolean reached;
        private double length;

    }

    private static class PaneEnd extends EndReached {

        PaneEnd(ScrollPane scroll, Runnable handler) {
            this(scroll, handler, END_REACHED);
        }

        PaneEnd(ScrollPane scroll, Runnable handler, Object key) {
            super(scroll, handler, key);
            this.scroll = scroll;
            scroll.vvalueProperty().addListener(this);
            scroll.viewportBoundsProperty().addListener(this);
            scroll.contentProperty().addListener(contentChanged);
            contentChanged.changed(null, null, scroll.getContent());
        }

        @Override
        boolean near() {
            var viewport = scroll.getViewportBounds();
            double toEnd = range(scroll) - getOffset(scroll);
            return viewport != null && viewport.getHeight() > 0 && toEnd <= viewport.getHeight();
        }

        @Override
        double length() {
            var content = scroll.getContent();
            return content == null ? 0 : content.getLayoutBounds().getHeight();
        }

        void dispose() {
            scroll.vvalueProperty().removeListener(this);
            scroll.viewportBoundsProperty().removeListener(this);
            scroll.contentProperty().removeListener(contentChanged);
            if (scroll.getContent() != null) {
                scroll.getContent().layoutBoundsProperty().removeListener(this);
            }
        }

        final ScrollPane scroll;
        private final ChangeListener<Node> contentChanged = (obs, old, content) -> {
            if (old != null) {
                old.layoutBoundsProperty().removeListener(this);
            }
            if (content != null) {
                content.layoutBoundsProperty().addListener(this);
            }
            changed();
        };

    }

    private static final class PaneStart extends PaneEnd {

        PaneStart(ScrollPane scroll, Runnable handler) {
            super(scroll, handler, START_REACHED);
        }

        @Override
        boolean near() {
            var viewport = scroll.getViewportBounds();
            double offset = getOffset(scroll);
            double range = range(scroll);
            left |= viewport != null && range > 0.5 && offset >= Math.min(viewport.getHeight(), range) - 0.5;
            return left && viewport != null && viewport.getHeight() > 0 && offset <= viewport.getHeight();
        }

        // whether the scroll went a viewport or all the way from the start, never for content that starts in view
        private boolean left;

    }

    // by the rows, the skin hands over its flow
    private static class RowsEnd extends EndReached {

        RowsEnd(ListView<?> list, Runnable handler) {
            this(list, handler, END_REACHED);
        }

        RowsEnd(ListView<?> list, Runnable handler, Object key) {
            super(list, handler, key);
        }

        @Override
        boolean near() {
            return flow != null && flow.getViewportLength() > 0 && flow.getToEnd() <= flow.getViewportLength();
        }

        @Override
        double length() {
            return flow == null ? 0 : flow.getCellCount();
        }

        ScrollingVirtualFlow<?> flow;

    }

    // rows that stack from the end count from the start, as a chat's
    private static final class RowsStart extends RowsEnd {

        RowsStart(ListView<?> list, Runnable handler) {
            super(list, handler, START_REACHED);
            this.list = list;
        }

        @Override
        boolean near() {
            if (flow == null || flow.getViewportLength() <= 0) {
                return false;
            }
            double scrolled = flow.getScrolled();
            double range = scrolled + flow.getToEnd();
            left |= range > 0.5 && scrolled >= Math.min(flow.getViewportLength(), range) - 0.5 || isStackFromEnd(list);
            return left && scrolled <= flow.getViewportLength();
        }

        private final ListView<?> list;
        // see PaneStart, again for new items
        private boolean left;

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
        public double position() {
            return rows.getScroll();
        }

        @Override
        public boolean atEdge(double side) {
            return side > 0 ? rows.getScroll() >= rows.maxScroll() : rows.getScroll() <= 0;
        }

        @Override
        public boolean overflows() {
            return rows.maxScroll() > 0;
        }

        @Override
        public double viewport() {
            return rows.getHeight();
        }

        @Override
        public double offset() {
            return rows.getScroll();
        }

        @Override
        public Node content() {
            return rows.getContent();
        }

        @Override
        public Node overscrolled() {
            return rows.getViewport();
        }

        // the theme's, a menu has no skin
        @Override
        public Motion.Scheme motion() {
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
    private final EventHandler<TouchEvent> onTouchPressed = this::touchPressed;
    private final EventHandler<MouseEvent> onPressed = this::pressed;
    private final EventHandler<MouseEvent> onDragged = this::dragged;
    private final EventHandler<MouseEvent> onReleased = this::released;
    private final EventHandler<MouseEvent> onEntered = this::entered;
    private final EventHandler<Event> onCanceled = event -> canceled();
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
    final Coast fling = new Coast();
    final SpringTransition bounce = new SpringTransition(BOUNCE_PRECISION, this::bounced);
    // to where the content rests, see onRest, package-private for the tests
    final SpringTransition settle;
    // [px] the content still has to go to its top, see scrollToTop
    private final ToTop toTop = new ToTop();
    private double aboveTop;
    private final Translate shift = new Translate();
    private final Scale stretch = new Scale();
    private final FadeTransition barFade = new FadeTransition();
    private final Delay hideBar = new Delay(() -> fade(bar(), 0, BAR_FADE_OUT));
    private final DragVelocity finger;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    // the system's touch samples come out of phase with the frames, see startResampling. A test's choice in its place.
    boolean resamples = MobileOs.current() == MobileOs.IOS;
    private boolean resampling;
    private final AnimationTimer resample = new AnimationTimer() {
        @Override
        public void handle(long now) {
            frame(now);
        }
    };
    // [ns] from the touch clock to nanoTime's, see sampleClock
    private long touchClock;
    // [ns] of the newest sample before the frame times of the drag's last frames, and how many were written, see
    // resampleLatency
    private final long[] sampleAge = new long[8];
    private int sampleAges;
    // [scene px] of the resampled finger that the content shows
    private double shown;
    private long pressNanos;
    private ScrollBar bar;
    private Skin<?> barSkin;
    private Pull pull;
    private DoubleUnaryOperator snap;
    private DoubleSupplier snapHeight;
    private DoubleConsumer edgeFling;
    final Map<Object, DoubleConsumer> barSettles = new LinkedHashMap<>();
    private double start = Double.NaN;
    // the press is on a list inside that scrolls the same way
    private boolean nested;
    private double startAcross;
    private double lastY;
    // [px] of the pull, down from where it started, negative up into its roomUp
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
    private SheetFrame clippedSheet;
    // stretches past an edge, see followTheme
    private boolean android;
    // see asTextField
    private boolean textField;
    private boolean dragging;
    // the keyboard that this drag moves, null without one
    private MobileTheme.Host.KeyboardScroll keyboardScroll;
    // [scene px] its overlap where this drag put it and at the end of its last show
    private double keyboardAt;
    private double keyboardShown;
    private boolean keyboardMoved;
    // [px/s] that the keyboard's spline leaves the content once it is down, see flingPastKeyboard
    private double pastKeyboard;
    private final Delay flingOn = new Delay(() -> fling.start(Math.max(-MAX_FLING, Math.min(MAX_FLING, pastKeyboard))));
    private boolean scrolled;
    // the pane's child that ends a press beside a focused text, see keepTextFocus
    private Node keptOn;
    private boolean focusAtLift;

    // [px/s] ViewConfiguration's maximum fling velocity on Android. On iOS the cap is ours, against a spiked touch
    // sample. UIScrollView's path followed the speed up to the measured 7766 pt/s, with no cap seen.
    private static final double MAX_FLING = 8000;
    private static final double TAP_STOPS_FLING = 100;
    // [ns] AOSP InputConsumer's RESAMPLE_LATENCY, RESAMPLE_MIN_DELTA, RESAMPLE_MAX_DELTA and RESAMPLE_MAX_PREDICTION
    private static final long RESAMPLE_LATENCY = 5_000_000;
    private static final long RESAMPLE_MIN_DELTA = 2_000_000;
    private static final long RESAMPLE_MAX_DELTA = 20_000_000;
    private static final long RESAMPLE_MAX_PREDICTION = 8_000_000;
    // [ns] past the newest sample's least age on the system's frame times, see resampleLatency
    private static final long RESAMPLE_MARGIN = 3_000_000;
    private static final Duration BAR_FADE_IN = Motion.SHORT;
    private static final Duration BAR_FADE_OUT = Motion.LONG;
    private static final Duration BAR_VISIBLE_AFTER = Duration.millis(600);
    // UIScrollView's rubber band constant
    private static final double RUBBER_BAND = 0.55;
    // the inverse goes to infinity at a whole viewport
    private static final double MAX_RUBBER_BAND_FRACTION = 0.99;
    // [px/s] above the iOS fit's measured range (overshoot 0.033 s x v, up to about 2400 pt/s on an iPhone 14 Pro). A
    // faster fling goes no farther than 27 px past the edge with the bounce spring, and 133 px with the absorb spring.
    private static final double MAX_BOUNCE_VELOCITY = 4000;
    private static final double BOUNCE_PRECISION = 0.5;
    // AOSP EdgeEffect (Android 12): LINEAR_STRETCH_INTENSITY, EXP_STRETCH_INTENSITY,
    // SCROLL_DIST_AFFECTED_BY_EXP_STRETCH, and ON_ABSORB_VELOCITY_ADJUSTMENT. The latter scales the
    // fling's px/s into the start velocity of a spring that runs in pixels (mDistance * mHeight).
    private static final double STRETCH_LINEAR = 0.016;
    private static final double STRETCH_EXPONENTIAL = 0.016;
    private static final double STRETCH_EXPONENTIAL_DISTANCE = 0.33;
    static final double ABSORB_VELOCITY_FACTOR = 13;
    // keys in a ListView's properties, which its ScrollingListViewSkin reads
    static final Object STACK_FROM_END = new Object();
    private static final Object STACK_FROM_END_WARNED = new Object();
    private static final Object AT_END = new Object();
    private static final Object VISIBLE_ROW_COUNT = new Object();
    static final Object END_REACHED = new Object();
    private static final Object END_REACHED_WARNED = new Object();
    static final Object START_REACHED = new Object();
    private static final Object START_REACHED_WARNED = new Object();
    static final Object PULL_DOWN = new Object();

}

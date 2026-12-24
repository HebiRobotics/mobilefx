package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;

import java.util.function.DoublePredicate;

/**
 * Helpers for the scrolling of a ScrollPane or a ListView. They read the offset, jump to a position, stack rows from
 * the end, run a handler near either end, and let nodes keep their drags. The skins of the theme install the finger
 * scrolling itself, see {@link FingerScroller}.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Scrolling {

    /**
     * Lets the node handle all drags along the axis that start on it, such as a wheel picker in a scrolling page. A
     * ScrollPane loses the finger scrolling, the same as with {@link #claimDrags(Node)}.
     */
    public static void claimDrags(Node node, Orientation axis) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, axis);
    }

    /**
     * Like {@link #claimDrags(Node, Orientation)}, but a drag toward an edge that the node has already reached goes to
     * the scroller around the node, like nested scrolling in Compose. An example is a pager on the last page inside
     * another pager.
     *
     * @param atEdge whether the node rests at the end for a positive argument, or at the start for a negative one
     */
    static void claimDrags(Node node, Orientation axis, DoublePredicate atEdge) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, new EdgedDrags(axis, atEdge));
    }

    private record EdgedDrags(Orientation axis, DoublePredicate atEdge) {
    }

    /**
     * Lets the node handle all drags that start on it, such as a joystick in a scrolling page. A ScrollPane loses the
     * finger scrolling of {@link ScrollingScrollPaneSkin}, even if the skin has already installed it. This can be used
     * for custom drag scrolling.
     */
    public static void claimDrags(Node node) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, Boolean.TRUE);
    }

    private static void uninstallFrom(Node node) {
        if (node.getProperties().get(Scrolling.class) instanceof FingerScroller installed) {
            installed.uninstall();
        }
    }

    /**
     * The distance in pixels that the content is scrolled down
     */
    public static double getVerticalOffset(ScrollPane scroll) {
        return scroll.getVvalue() * computeRange(scroll);
    }

    /**
     * Scrolls just far enough to show the whole node, such as a row that was just added
     */
    public static void reveal(ScrollPane scroll, Node node) {
        if (scroll.isNeedsLayout()) {
            MobileRoot.runAfterNextLayout(scroll, () -> revealLaidOut(scroll, node));
        } else {
            revealLaidOut(scroll, node);
        }
    }

    /**
     * Scrolls to the end once the content has the new size, such as a log after text was added
     */
    public static void scrollToEnd(ScrollPane scroll) {
        // ScrollPaneSkin rescales vvalue when the height of the content changes. This would undo the scroll, so it
        // happens after the layout
        if (scroll.isNeedsLayout()) {
            MobileRoot.runAfterNextLayout(scroll, () -> scroll.setVvalue(scroll.getVmax()));
        } else {
            scroll.setVvalue(scroll.getVmax());
        }
    }

    /**
     * Whether the rows stack from the end, like in a chat. Rows that are shorter than the list sit at the end of the
     * list. New rows keep the end in view until the user scrolls away from the end. After that, the row at the top
     * stays in place when rows are added above it.
     * <p>
     * This requires the list skin of the theme. The list has the pseudo-class :stack-from-end while this is on.
     * <p>
     * Similar to stackFromEnd of LinearLayoutManager on Android and to reverseLayout of LazyColumn in Compose.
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
     * Whether the last row is visible at the end and stays there as rows are added. For example, a chat can use this to
     * hide the button that jumps to the latest message. The value only changes with
     * {@link #setStackFromEnd stackFromEnd}, and is always true without it.
     * <p>
     * Similar to comparing the contentOffset of UIScrollView with the bottom in UIKit, and to canScrollForward of
     * LazyListState in Compose.
     */
    public static ReadOnlyBooleanProperty atEndProperty(ListView<?> list) {
        return getOrCreateAtEndProperty(list).getReadOnlyProperty();
    }

    public static boolean isAtEnd(ListView<?> list) {
        return getOrCreateAtEndProperty(list).get();
    }

    static ReadOnlyBooleanWrapper getOrCreateAtEndProperty(ListView<?> list) {
        if (list.getProperties().get(AT_END) instanceof ReadOnlyBooleanWrapper atEnd) {
            return atEnd;
        }
        var atEnd = new ReadOnlyBooleanWrapper(list, "atEnd", true);
        list.getProperties().put(AT_END, atEnd);
        return atEnd;
    }

    /**
     * Makes a vertical list as tall as the given number of rows, similar to visibleRowCount of ComboBox. This is useful
     * for a few rows in a page, so no row is cut off at the end. The default is 0, which uses the default height of a
     * JavaFX list (400 px).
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
     * Runs the handler when a vertical scroll comes within one viewport of the end of the content, for example to load
     * the next page of a feed. The handler runs once per approach. It runs again after the content got longer, or after
     * the scroll left this range and came back. If the content already ends within this range, the handler runs after
     * the layout. Null removes the handler.
     * <p>
     * Similar to onEndReached in React Native. In UIKit and Compose, apps have to watch the offset themselves.
     */
    public static void setOnEndReached(ScrollPane scroll, Runnable handler) {
        if (scroll.getProperties().remove(END_REACHED) instanceof PaneEndCheck old) {
            old.dispose();
        }
        if (handler != null) {
            scroll.getProperties().put(END_REACHED, new PaneEndCheck(scroll, handler));
        }
    }

    /**
     * Same as {@link #setOnEndReached(ScrollPane, Runnable)} for a list. The handler runs again after items were added.
     * The distance to the end is estimated from the visible rows. This requires the list skin of the theme.
     */
    public static void setOnEndReached(ListView<?> list, Runnable handler) {
        if (handler != null) {
            list.getProperties().put(END_REACHED, new RowsEndCheck(list, handler));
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
     * Same as {@link #setOnEndReached(ScrollPane, Runnable)} for the start of the content, for example to load older
     * messages in a chat. The handler does not run just because the page opens at the start. It only runs after the
     * scroll has moved away from the start by one viewport, or to the end of shorter content.
     * <p>
     * A pane keeps the offset when content is added above, so the handler runs again after each load while the start is
     * in view.
     */
    public static void setOnStartReached(ScrollPane scroll, Runnable handler) {
        if (scroll.getProperties().remove(START_REACHED) instanceof PaneEndCheck old) {
            old.dispose();
        }
        if (handler != null) {
            scroll.getProperties().put(START_REACHED, new PaneStartCheck(scroll, handler));
        }
    }

    /**
     * Same as {@link #setOnStartReached(ScrollPane, Runnable)} for a list. The handler runs again after items were
     * added above, and the visible rows stay in place. With {@link #setStackFromEnd stackFromEnd}, a start that is
     * already in view counts as well.
     * <p>
     * Rows are tracked by identity, so a handler that loads older items has to keep the existing item objects. If all
     * items are replaced by new objects, even equal ones, the tracking starts over. This requires the list skin of the
     * theme.
     */
    public static void setOnStartReached(ListView<?> list, Runnable handler) {
        if (handler != null) {
            list.getProperties().put(START_REACHED, new RowsStartCheck(list, handler));
        } else {
            list.getProperties().remove(START_REACHED);
        }
        if (handler != null && list.getSkin() != null && !(list.getSkin() instanceof ScrollingListViewSkin)
                && list.getProperties().put(START_REACHED_WARNED, Boolean.TRUE) == null) {
            System.getLogger("mobilefx-controls").log(System.Logger.Level.WARNING,
                    "onStartReached needs the theme's list skin, the list has a " + list.getSkin().getClass().getName());
        }
    }

    // called by the list skin after rows moved or were added, or after a handler changed
    static void onRowsMoved(ListView<?> list, ScrollingVirtualFlow<?> flow) {
        if (list.getProperties().get(END_REACHED) instanceof RowsEndCheck end) {
            end.flow = flow;
            end.checkAfterLayout();
        }
        if (list.getProperties().get(START_REACHED) instanceof RowsEndCheck start) {
            start.flow = flow;
            start.checkAfterLayout();
        }
    }

    // called by the list skin after all items were replaced
    static void onItemsReplaced(ListView<?> list) {
        if (list.getProperties().get(START_REACHED) instanceof RowsStartCheck start) {
            start.left = false;
        }
    }

    private static void revealLaidOut(ScrollPane scroll, Node node) {
        double range = computeRange(scroll);
        if (range <= 0) {
            return;
        }
        var bounds = scroll.getContent().sceneToLocal(Nodes.getSceneBounds(node));
        double viewport = scroll.getViewportBounds().getHeight();
        double top = Math.min(bounds.getMinY(), Math.max(getVerticalOffset(scroll), bounds.getMaxY() - viewport));
        scroll.setVvalue(Math.max(0, Math.min(range, top)) / range);
    }

    /**
     * Whether a drag along the axis that starts on the node belongs to the node or to a parent below the given one.
     * This is the case for a list that scrolls that way, a node with {@link #claimDrags(Node)}, such as for a swipe
     * between tabs, or a node with a {@link Gestures#onPan} pan.
     */
    static boolean isClaimed(Node start, Node below, boolean horizontal) {
        return isClaimed(start, below, horizontal, 0);
    }

    /**
     * @param toward positive for a drag that scrolls toward the end, negative toward the start, 0 for either. A list at
     *               that end or a pager at that edge leaves the drag alone. A list that was still moving at the press
     *               keeps the drag.
     */
    static boolean isClaimed(Node start, Node below, boolean horizontal, double toward) {
        for (var node = start; node != null && node != below; node = node.getParent()) {
            var own = node.getProperties().get(Scrolling.class);
            if (own instanceof FingerScroller nested && nested.canTakeDrag(horizontal, toward)
                    || own instanceof Orientation axis && (axis == Orientation.HORIZONTAL) == horizontal || own == Boolean.TRUE
                    || own instanceof EdgedDrags edged && (edged.axis() == Orientation.HORIZONTAL) == horizontal
                    && (toward == 0 || !edged.atEdge().test(toward))
                    || node.getProperties().get(Gestures.class) instanceof Gestures gestures && gestures.hasPan()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The rubber band of UIScrollView: how far the content moves for a finger that pulls it past the edge
     *
     * @param overshoot finger pixels past the edge, either sign
     * @param dimension of the viewport along the axis
     */
    static double computeRubberBand(double overshoot, double dimension) {
        return Math.signum(overshoot) * (1 - 1 / (Math.abs(overshoot) * RUBBER_BAND / dimension + 1)) * dimension;
    }

    /**
     * The distance of the finger past the edge that moves the content to an offset, the inverse of {@link #computeRubberBand}
     */
    static double computeRubberBandOvershoot(double offset, double dimension) {
        double out = Math.min(Math.abs(offset), dimension * MAX_RUBBER_BAND_FRACTION);
        return out == 0 ? 0 : Math.signum(offset) * dimension / RUBBER_BAND * out / (dimension - out);
    }

    /**
     * Same as dampStretchVector of EdgeEffect (Android 12). The content grows by this fraction along the axis.
     *
     * @param pulled    pixels pulled past the edge, either sign
     * @param dimension of the viewport along the axis
     */
    static double computeStretch(double pulled, double dimension) {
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
     * @return the pulled edge of the viewport in the coordinates of the content
     */
    static double getStretchPivot(double pulled, double offset, double dimension) {
        return pulled < 0 ? offset : offset + dimension;
    }

    static double computeRange(ScrollPane scroll) {
        var content = scroll.getContent();
        if (content == null || scroll.getViewportBounds() == null) {
            return 0;
        }
        return Math.max(0, content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    // the handler of setOnEndReached or setOnStartReached. Checked after the layout that moved the scroll or gave the
    // content its length.
    private abstract static class EndReachedCheck implements Runnable, InvalidationListener {

        EndReachedCheck(Region scroll, Runnable handler, Object key) {
            this.scroll = scroll;
            this.handler = handler;
            this.key = key;
            checkAfterLayout();
        }

        // whether the content is laid out and the end or the start is at most a viewport away
        abstract boolean isNear();

        // grows with the content
        abstract double length();

        // checks once for all changes before the next layout, and runs the handler outside of the layout
        final void checkAfterLayout() {
            if (!pending) {
                pending = true;
                MobileRoot.runAfterNextLayout(scroll, this);
            }
        }

        @Override
        public final void invalidated(Observable observable) {
            checkAfterLayout();
        }

        @Override
        public final void run() {
            pending = false;
            if (scroll.getProperties().get(key) != this) {
                return;
            }
            boolean near = isNear();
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

    private static class PaneEndCheck extends EndReachedCheck {

        PaneEndCheck(ScrollPane scroll, Runnable handler) {
            this(scroll, handler, END_REACHED);
        }

        PaneEndCheck(ScrollPane scroll, Runnable handler, Object key) {
            super(scroll, handler, key);
            this.scroll = scroll;
            scroll.vvalueProperty().addListener(this);
            scroll.viewportBoundsProperty().addListener(this);
            scroll.contentProperty().addListener(contentChanged);
            contentChanged.changed(null, null, scroll.getContent());
        }

        @Override
        boolean isNear() {
            var viewport = scroll.getViewportBounds();
            double toEnd = computeRange(scroll) - getVerticalOffset(scroll);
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
            checkAfterLayout();
        };

    }

    private static final class PaneStartCheck extends PaneEndCheck {

        PaneStartCheck(ScrollPane scroll, Runnable handler) {
            super(scroll, handler, START_REACHED);
        }

        @Override
        boolean isNear() {
            var viewport = scroll.getViewportBounds();
            double offset = getVerticalOffset(scroll);
            double range = computeRange(scroll);
            left |= viewport != null && range > 0.5 && offset >= Math.min(viewport.getHeight(), range) - 0.5;
            return left && viewport != null && viewport.getHeight() > 0 && offset <= viewport.getHeight();
        }

        // whether the scroll went a viewport or all the way from the start, never for content that starts in view
        private boolean left;

    }

    // measures by the rows of the flow, which the list skin passes in
    private static class RowsEndCheck extends EndReachedCheck {

        RowsEndCheck(ListView<?> list, Runnable handler) {
            this(list, handler, END_REACHED);
        }

        RowsEndCheck(ListView<?> list, Runnable handler, Object key) {
            super(list, handler, key);
        }

        @Override
        boolean isNear() {
            return flow != null && flow.getViewportLength() > 0 && flow.getDistanceToEnd() <= flow.getViewportLength();
        }

        @Override
        double length() {
            return flow == null ? 0 : flow.getCellCount();
        }

        ScrollingVirtualFlow<?> flow;

    }

    // rows that stack from the end do not have to leave the start first, like in a chat
    private static final class RowsStartCheck extends RowsEndCheck {

        RowsStartCheck(ListView<?> list, Runnable handler) {
            super(list, handler, START_REACHED);
            this.list = list;
        }

        @Override
        boolean isNear() {
            if (flow == null || flow.getViewportLength() <= 0) {
                return false;
            }
            double scrolled = flow.getScrollOffset();
            double range = scrolled + flow.getDistanceToEnd();
            left |= range > 0.5 && scrolled >= Math.min(flow.getViewportLength(), range) - 0.5 || isStackFromEnd(list);
            return left && scrolled <= flow.getViewportLength();
        }

        private final ListView<?> list;
        // see PaneStartCheck, reset when all items are replaced
        private boolean left;

    }

    private Scrolling() {
    }

    // the rubber band constant of UIScrollView
    static final double RUBBER_BAND = 0.55;
    // the inverse goes to infinity at a whole viewport
    private static final double MAX_RUBBER_BAND_FRACTION = 0.99;
    // AOSP EdgeEffect (Android 12): LINEAR_STRETCH_INTENSITY, EXP_STRETCH_INTENSITY, and
    // SCROLL_DIST_AFFECTED_BY_EXP_STRETCH
    private static final double STRETCH_LINEAR = 0.016;
    private static final double STRETCH_EXPONENTIAL = 0.016;
    private static final double STRETCH_EXPONENTIAL_DISTANCE = 0.33;
    // keys in the properties of a ListView, which ScrollingListViewSkin reads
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

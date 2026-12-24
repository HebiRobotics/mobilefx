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
 * Helpers for the scrolling of a ScrollPane or a ListView: the offset, jumps, rows that stack from the end, handlers at
 * either end, and nodes that keep their drags. The theme's skins install the finger scrolling itself, see
 * {@link FingerScroller}.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Scrolling {

    /**
     * Drags along the axis that start on the node are the node's own, such as a wheel picker in a scrolling page.
     * On a ScrollPane it works as {@link #claimDrags(Node)} does.
     */
    public static void claimDrags(Node node, Orientation axis) {
        uninstallFrom(node);
        node.getProperties().put(Scrolling.class, axis);
    }

    /**
     * Like {@link #claimDrags(Node, Orientation)}, but a drag toward an edge the node is at passes to a scroller around
     * it, as in Compose's nested scroll. An example is a pager on its last page inside another pager.
     *
     * @param atEdge whether the node is at rest at the end for a positive argument, or at the start for a negative one
     */
    static void claimDrags(Node node, Orientation axis, DoublePredicate atEdge) {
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
     * Pixels the content is scrolled down
     */
    public static double getVerticalOffset(ScrollPane scroll) {
        return scroll.getVvalue() * computeRange(scroll);
    }

    /**
     * Scrolls just far enough that the node shows whole, such as a row that was just added
     */
    public static void reveal(ScrollPane scroll, Node node) {
        if (scroll.isNeedsLayout()) {
            MobileRoot.runAfterNextLayout(scroll, () -> revealLaidOut(scroll, node));
        } else {
            revealLaidOut(scroll, node);
        }
    }

    /**
     * Scrolls to the end once the content has its new size, such as a log after new text
     */
    public static void scrollToEnd(ScrollPane scroll) {
        // after the layout, as ScrollPaneSkin rescales vvalue when the content's height changes, which would undo it
        if (scroll.isNeedsLayout()) {
            MobileRoot.runAfterNextLayout(scroll, () -> scroll.setVvalue(scroll.getVmax()));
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
        if (scroll.getProperties().remove(END_REACHED) instanceof PaneEndCheck old) {
            old.dispose();
        }
        if (handler != null) {
            scroll.getProperties().put(END_REACHED, new PaneEndCheck(scroll, handler));
        }
    }

    /**
     * {@link #setOnEndReached(ScrollPane, Runnable)} for a list. It runs again after more items came in. The distance
     * to the end is estimated from the rows that show. Needs the theme's list skin.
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
     * {@link #setOnEndReached(ScrollPane, Runnable)} at the content's start, such as for a chat that loads older
     * messages above. It runs once the scroll has gone a viewport or all the way from the start. Content that starts in
     * view does not count. A pane keeps its offset as content comes in above, so the handler runs again for each load
     * while it shows the start.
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
     * {@link #setOnStartReached(ScrollPane, Runnable)} for a list. It runs again after more items came in above, which
     * leave the rows in view where they are. Rows that {@link #setStackFromEnd stack from the end} and start in view
     * count from the start. Rows are tracked by identity, so a handler that loads older items keeps the existing item
     * objects. A list rebuilt from equal but new objects starts over at its start. Needs the theme's list skin.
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
     * UIScrollView's rubber band, how far the content moves for a finger that pulls it past the edge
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
     * EdgeEffect's dampStretchVector (Android 12). The content grows by this fraction along the axis.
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
     * @return the pulled edge of the viewport in the content's coordinates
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

    // by the rows, the skin hands over its flow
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

    // rows that stack from the end count from the start, as a chat's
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
        // see PaneStartCheck, again for new items
        private boolean left;

    }

    private Scrolling() {
    }

    // UIScrollView's rubber band constant
    static final double RUBBER_BAND = 0.55;
    // the inverse goes to infinity at a whole viewport
    private static final double MAX_RUBBER_BAND_FRACTION = 0.99;
    // AOSP EdgeEffect (Android 12): LINEAR_STRETCH_INTENSITY, EXP_STRETCH_INTENSITY, and
    // SCROLL_DIST_AFFECTED_BY_EXP_STRETCH
    private static final double STRETCH_LINEAR = 0.016;
    private static final double STRETCH_EXPONENTIAL = 0.016;
    private static final double STRETCH_EXPONENTIAL_DISTANCE = 0.33;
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

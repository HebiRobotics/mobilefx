package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.collections.MapChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Row reorder as UITableView's reorder control on iOS. A reorderable ListView shows a grip at the trailing edge of each
 * row (style class reorder-grip, {@link ReorderListCellSkin}). Dragging the grip lifts the row over the others (style
 * class lifted), and the rows between make way. The list scrolls by itself near its top or bottom edge. The release
 * drops the row into the gap, and the item moves in the list's items by a remove and an add. Compose ships no reorder,
 * so Android shows the same drag handle in Material's form, as the common reorderable lists of Material 3 do. A
 * canceled touch ({@link Gestures#CANCELED}) or a list that stops being reorderable puts the row back.
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_PUBLIC_METHODS)
public final class ListReorder<T> {

    /**
     * Shows the grips of the list's rows and lets a finger drag the rows, as UITableView in its editing state, and sets
     * the pseudo-class reorderable. The drop removes and adds the item, so the list's items must be a modifiable list.
     */
    public static void setReorderable(ListView<?> list, boolean value) {
        if (value) {
            list.getProperties().put(ListReorder.class, Boolean.TRUE);
        } else {
            list.getProperties().remove(ListReorder.class);
        }
        list.pseudoClassStateChanged(REORDERABLE, value);
    }

    public static boolean isReorderable(ListView<?> list) {
        return Boolean.TRUE.equals(list.getProperties().get(ListReorder.class));
    }

    ListReorder(ListView<T> list, VirtualFlow<ListCell<T>> flow, ObservableList<Node> children, Supplier<Scrolling> scrolling) {
        this.list = list;
        this.flow = flow;
        this.children = children;
        this.scrolling = scrolling;
        list.addEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        list.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        list.addEventFilter(MouseEvent.MOUSE_RELEASED, onRelease);
        list.addEventHandler(Gestures.CANCELED, onCancel);
        list.getProperties().addListener(onProperties);
    }

    void dispose() {
        list.removeEventFilter(MouseEvent.MOUSE_PRESSED, onPress);
        list.removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDrag);
        list.removeEventFilter(MouseEvent.MOUSE_RELEASED, onRelease);
        list.removeEventHandler(Gestures.CANCELED, onCancel);
        list.getProperties().removeListener(onProperties);
        if (lifted != null) {
            finish(false);
        }
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || !isReorderable(list) || lifted != null) {
            return;
        }
        var cell = gripCell(event.getTarget());
        if (cell == null) {
            return;
        }
        // the grip's own, neither a selection nor a scroll
        event.consume();
        // the flow's filter never sees the press, which would stop a fling elsewhere on the list
        scrolling.get().stop();
        touching = true;
        source = cell.getIndex();
        target = source;
        height = cell.getHeight();
        double top = restTop(cell);
        finger = list.sceneToLocal(event.getSceneX(), event.getSceneY()).getY();
        grab = finger - top;
        lifted = flow.getCellFactory().call(flow);
        lifted.updateIndex(source);
        lifted.getStyleClass().add(LIFTED);
        lifted.setManaged(false);
        lifted.setMouseTransparent(true);
        // the shadow renders once, and the lifted row moves as a texture
        lifted.setCache(true);
        var left = list.sceneToLocal(cell.localToScene(0, 0)).getX();
        lifted.resizeRelocate(left, top, cell.getWidth(), height);
        children.add(lifted);
        place(false);
        MobileTheme.haptic(MobileTheme.Haptic.SELECTION);
    }

    // the filled cell of this list whose grip the press is on
    private ListCell<?> gripCell(Object target) {
        boolean onGrip = false;
        for (var node = target instanceof Node hit ? hit : null; node != null && node != list; node = node.getParent()) {
            onGrip |= node.getStyleClass().contains(GRIP);
            if (node instanceof ListCell<?> cell) {
                return onGrip && cell.getListView() == list && !cell.isEmpty() ? cell : null;
            }
        }
        return null;
    }

    // the touch that lifted a row belongs to the grip until its release, also once the row went back
    private void dragged(MouseEvent event) {
        if (!touching) {
            return;
        }
        event.consume();
        if (lifted == null || dropping != null) {
            return;
        }
        finger = list.sceneToLocal(event.getSceneX(), event.getSceneY()).getY();
        follow();
        if (edgeSpeed() != 0 && !autoScrolling) {
            autoScrolling = true;
            frameNanos = nanoTime.getAsLong();
            autoScroll.start();
        }
    }

    private void released(MouseEvent event) {
        if (!touching || event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        event.consume();
        touching = false;
        if (lifted != null && dropping == null) {
            drop(true);
        }
    }

    // the lifted row under the finger within the flow, and the gap opened at its place
    private void follow() {
        double top = Math.max(flowTop(), Math.min(flowTop() + flow.getHeight() - height, finger - grab));
        lifted.setTranslateY(top - lifted.getLayoutY());
        int at = targetAt(top);
        if (at != target) {
            target = at;
            place(true);
        }
    }

    /**
     * Scrolls the list while the lifted row is near an edge, by how far the finger is into the band there
     */
    void frame() {
        long now = nanoTime.getAsLong();
        double seconds = (now - frameNanos) / 1e9;
        frameNanos = now;
        double speed = lifted == null || dropping != null ? 0 : edgeSpeed();
        if (speed == 0) {
            autoScrolling = false;
            autoScroll.stop();
            return;
        }
        if (seconds <= 0) {
            return;
        }
        if (flow.scrollPixels(speed * seconds) == 0) {
            // at the end, and a drag starts it again
            autoScrolling = false;
            autoScroll.stop();
            return;
        }
        // the rows moved under the finger, also new or reused cells
        place(false);
        follow();
    }

    private double edgeSpeed() {
        double band = Math.min(height, flow.getHeight() / 4);
        double top = finger - grab - flowTop();
        double bottom = flow.getHeight() - top - height;
        if (top < band) {
            return -AUTO_SCROLL_SPEED * Math.min(1, (band - top) / band);
        }
        if (bottom < band) {
            return AUTO_SCROLL_SPEED * Math.min(1, (band - bottom) / band);
        }
        return 0;
    }

    // UITableView's swap: a row below the source makes way once the bottom of the lifted row passes the middle of that
    // row, and a row above once the top of the lifted row does. Rows past the shown ones stay on their side of the gap.
    private int targetAt(double top) {
        var first = flow.getFirstVisibleCell();
        var last = flow.getLastVisibleCell();
        if (first == null || last == null) {
            return target;
        }
        int at = source;
        for (int index = 0; index < list.getItems().size(); index++) {
            if (index == source) {
                continue;
            }
            boolean below = index > source;
            boolean passed;
            if (index < first.getIndex()) {
                passed = below;
            } else if (index > last.getIndex()) {
                passed = !below;
            } else {
                var cell = flow.getVisibleCell(index);
                if (cell == null) {
                    continue;
                }
                double middle = restTop(cell) + cell.getHeight() / 2;
                passed = below ? top + height > middle : top < middle;
            }
            if (passed) {
                at += below ? 1 : -1;
            }
        }
        return at;
    }

    // the shown rows at their offsets for the gap at the target, with the source's own hidden under the lifted one
    private void place(boolean animate) {
        var first = flow.getFirstVisibleCell();
        var last = flow.getLastVisibleCell();
        if (first == null || last == null) {
            return;
        }
        for (int index = first.getIndex(); index <= last.getIndex(); index++) {
            var cell = flow.getVisibleCell(index);
            if (cell == null) {
                continue;
            }
            cell.setOpacity(index == source ? 0 : 1);
            double offset = offset(index);
            var placed = this.placed.get(cell);
            boolean reused = placed == null || placed.index != index;
            if (reused) {
                if (placed != null) {
                    placed.motion.stop();
                }
                this.placed.put(cell, placed = new Placed(index, cell.isCache()));
            }
            if (placed.offset == offset && !reused) {
                continue;
            }
            placed.offset = offset;
            placed.motion.stop();
            if (!animate || reused || !Motion.isOn(list)) {
                cell.setCache(placed.wasCache);
                cell.setTranslateY(offset);
            } else {
                var moving = placed;
                cell.setCache(true);
                moving.motion = new Timeline(new KeyFrame(Motion.MEDIUM, new KeyValue(cell.translateYProperty(), offset, Motion.STANDARD)));
                moving.motion.setOnFinished(done -> cell.setCache(moving.wasCache));
                moving.motion.play();
            }
        }
    }

    private double offset(int index) {
        if (index > source && index <= target) {
            return -height;
        }
        if (index < source && index >= target) {
            return height;
        }
        return 0;
    }

    // the lifted row into the gap, or back to its place
    private void drop(boolean move) {
        autoScrolling = false;
        autoScroll.stop();
        if (!move && target != source) {
            target = source;
            place(true);
        }
        double slot = slotTop();
        if (!Motion.isOn(list) || Double.isNaN(slot)) {
            finish(move);
            return;
        }
        dropping = new Timeline(new KeyFrame(Motion.MEDIUM,
                new KeyValue(lifted.translateYProperty(), slot - lifted.getLayoutY(), Motion.STANDARD)));
        dropping.setOnFinished(done -> finish(move));
        dropping.play();
    }

    // the top of the gap by the row at the target's resting place, NaN when it is not shown
    private double slotTop() {
        var cell = flow.getVisibleCell(target);
        if (cell == null) {
            return Double.NaN;
        }
        double top = restTop(cell);
        return target > source ? top + cell.getHeight() - height : top;
    }

    private void finish(boolean move) {
        if (dropping != null) {
            dropping.stop();
            dropping = null;
        }
        children.remove(lifted);
        lifted.updateIndex(-1);
        lifted = null;
        placed.forEach((cell, at) -> {
            at.motion.stop();
            cell.setCache(at.wasCache);
            cell.setTranslateY(0);
            cell.setOpacity(1);
        });
        placed.clear();
        var items = list.getItems();
        if (move && target != source && source < items.size()) {
            // none in a list whose rows open pages
            var selection = list.getSelectionModel();
            boolean selected = selection != null && selection.isSelected(source);
            var item = items.remove(source);
            // the items may have shrunk under the finger
            int at = Math.min(target, items.size());
            items.add(at, item);
            if (selected) {
                selection.select(at);
            }
        }
    }

    // the editing state ended under the finger
    private void propertiesChanged(MapChangeListener.Change<?, ?> change) {
        if (change.getKey() == ListReorder.class && !isReorderable(list)) {
            canceled();
        }
    }

    private void canceled() {
        if (lifted != null && dropping == null) {
            drop(false);
        }
    }

    // [px] in the list, the cell's place without the offset that makes way for the lifted row
    private double restTop(ListCell<?> cell) {
        return list.sceneToLocal(cell.getParent().localToScene(0, cell.getLayoutY())).getY();
    }

    private double flowTop() {
        return flow.getLayoutY();
    }

    int getTarget() {
        return target;
    }

    private static final class Placed {

        Placed(int index, boolean wasCache) {
            this.index = index;
            this.wasCache = wasCache;
        }

        final int index;
        final boolean wasCache;
        double offset;
        Timeline motion = new Timeline();

    }

    private final ListView<T> list;
    private final VirtualFlow<ListCell<T>> flow;
    private final ObservableList<Node> children;
    // the skin's, which installs a new flow when the orientation changes
    private final Supplier<Scrolling> scrolling;
    private final Map<ListCell<?>, Placed> placed = new HashMap<>();
    private final EventHandler<MouseEvent> onPress = this::pressed;
    private final EventHandler<MouseEvent> onDrag = this::dragged;
    private final EventHandler<MouseEvent> onRelease = this::released;
    private final EventHandler<Event> onCancel = event -> canceled();
    private final MapChangeListener<Object, Object> onProperties = this::propertiesChanged;
    private final AnimationTimer autoScroll = new AnimationTimer() {
        @Override
        public void handle(long now) {
            frame();
        }
    };
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private ListCell<T> lifted;
    private boolean touching;
    private Timeline dropping;
    private int source;
    private int target;
    // [px] of the lifted row, from its top to the finger, and the finger in the list
    private double height;
    private double grab;
    private double finger;
    private boolean autoScrolling;
    private long frameNanos;

    // [px/s] at the edge, about UITableView's from memory, not measured
    private static final double AUTO_SCROLL_SPEED = 1000;
    private static final PseudoClass REORDERABLE = PseudoClass.getPseudoClass("reorderable");
    static final String GRIP = "reorder-grip";
    private static final String LIFTED = "lifted";

}

package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * The rows ("item") of a {@link WheelPicker} on a wheel, which shrink and fade away from the middle,
 * over a band ("selection") that marks the row at rest. A drag moves the wheel with the finger, a
 * flick goes on like the platform's fling ({@link Motion#WHEEL_DECAY} for -mobile-motion ios,
 * {@link Motion#WHEEL_SPLINE} for android) and comes to rest on the row nearest to its end, a lift
 * at rest springs onto the nearest row and a tap on a row turns to it. The rows are as tall as the
 * theme makes an item.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = WheelPicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class WheelPickerSkin<T> extends MotionSkin<WheelPicker<T>> {

    public WheelPickerSkin(WheelPicker<T> control) {
        super(control);
        selection.getStyleClass().add("selection");
        selection.setMouseTransparent(true);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        Scrolling.leaveAlone(control, Orientation.VERTICAL);
        rebuild();
        registerListChangeListener(control.getItems(), change -> rebuild());
        registerChangeListener(control.converterProperty(), obs -> rebuild());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling && control.getSelectedIndex() >= 0) {
                turnTo(Motion.WHEEL, control.getSelectedIndex(), 0, false);
            }
        });
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventHandler(ScrollEvent.SCROLL, onScroll);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
    }

    @Override
    public void dispose() {
        spin.stop();
        offset.stop();
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventHandler(ScrollEvent.SCROLL, onScroll);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().setClip(null);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Label row : rows) {
            width = Math.max(width, row.prefWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + VISIBLE_ROWS * rowHeight() + bottomInset;
    }

    // SkinBase takes it from where the rows lie, which was the height of the wheel while each row lay at its place
    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        centerY = y + height / 2;
        double rowHeight = rowHeight();
        rowY = snapPositionY(centerY - rowHeight / 2);
        selection.resizeRelocate(x, rowY, width, snapSizeY(rowHeight));
        // every row in the band, from where a turn only translates it
        for (Label row : rows) {
            row.resizeRelocate(x, rowY, width, rowHeight);
        }
        placeRows(offset.getValue());
    }

    /**
     * Each row that shows at its angle on the wheel, flattened and faded towards the edges. Runs
     * for every drag and pulse of a turn, so it touches the rows around the middle only and moves
     * them by their transforms: relocating a row outside of a layout pass asks every parent up to
     * the scene for a new layout.
     * <p>
     * The rows flatten in steps of the angle. Prism rasterizes text for the scale it is drawn at and
     * keeps the glyphs of every scale (a font strike each, BaseContext's glyph caches), so a scale of
     * its own per row and frame meant new glyphs for every row in every frame of a turn.
     */
    private void placeRows(double at) {
        double rowHeight = rowHeight();
        double radius = rowHeight / ROW_ANGLE;
        int first = Math.max(0, (int) Math.floor(at - QUARTER_TURN_ROWS));
        int last = Math.min(rows.size() - 1, (int) Math.ceil(at + QUARTER_TURN_ROWS));
        for (int i = shownFirst; i <= shownLast; i++) {
            if (i < first || i > last) {
                rows.get(i).setVisible(false);
            }
        }
        shownFirst = first;
        shownLast = last;
        for (int i = first; i <= last; i++) {
            Label row = rows.get(i);
            double angle = (i - at) * ROW_ANGLE;
            boolean visible = Math.abs(angle) < Math.PI / 2;
            row.setVisible(visible);
            if (!visible) {
                continue;
            }
            row.setTranslateY(snapPositionY(centerY + radius * Math.sin(angle) - rowHeight / 2) - rowY);
            row.setScaleY(Math.cos(Math.min(Math.rint(Math.abs(angle) / FLATTEN_STEP), FLATTEN_STEPS - 1) * FLATTEN_STEP));
            // The text and not the row: Prism draws a Region that is not opaque into a texture of its own
            // first (NGRegion.hasOverlappingContents), one more render target per row and frame
            double opacity = Math.max(0, 1 - Math.abs(angle) / (Math.PI / 2));
            for (Node part : row.getChildrenUnmodifiable()) {
                part.setOpacity(opacity);
            }
        }
    }

    private double rowHeight() {
        return rows.isEmpty() ? 32 : Math.max(1, rows.get(0).prefHeight(-1));
    }

    private void rebuild() {
        var control = getSkinnable();
        rows.clear();
        for (T item : control.getItems()) {
            var row = new Label(control.getConverter().toString(item));
            row.getStyleClass().add("item");
            row.setMaxWidth(Double.MAX_VALUE);
            // until placeRows shows it
            row.setVisible(false);
            rows.add(row);
        }
        shownFirst = 0;
        shownLast = -1;
        var children = new ArrayList<Node>();
        children.add(selection);
        children.addAll(rows);
        getChildren().setAll(children);
        // fewer items than before keep the selection on the last one
        int index = control.getSelectedIndex();
        if (index >= rows.size() || index < 0 && !rows.isEmpty()) {
            select(rows.isEmpty() ? -1 : (int) clamp(index));
        }
        target = Math.max(0, control.getSelectedIndex());
        spin.stop();
        offset.set(target);
        control.requestLayout();
    }

    private void handle(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || rows.isEmpty()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            // a press catches a spinning wheel where it is
            caught = spin.getStatus() == Animation.Status.RUNNING;
            spin.stop();
            offset.set(offset.getValue());
            pressY = event.getY();
            pressOffset = offset.getValue();
            finger.press(nanoTime.getAsLong(), pressY);
            dragged = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED) {
            if (Math.abs(event.getY() - pressY) > Gestures.TOUCH_SLOP) {
                dragged = true;
            }
            finger.add(nanoTime.getAsLong(), event.getY());
            offset.set(clamp(pressOffset - (event.getY() - pressY) / rowHeight()));
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED) {
            if (dragged) {
                release(-finger.lift(nanoTime.getAsLong(), getMotion()) / rowHeight());
            } else if (caught) {
                settle(Math.round(offset.getValue()), 0);
            } else {
                // a tap turns the tapped row into the middle
                double row = offset.getValue() + (event.getY() - centerY) / rowHeight();
                settle(Math.round(row), 0);
            }
        }
    }

    private void handle(ScrollEvent event) {
        if (event.getDeltaY() != 0 && !rows.isEmpty()) {
            settle(target + (event.getDeltaY() < 0 ? 1 : -1), 0);
            event.consume();
        }
    }

    private void handle(KeyEvent event) {
        switch (event.getCode()) {
            case UP -> settle(target - 1, 0);
            case DOWN -> settle(target + 1, 0);
            default -> {
                return;
            }
        }
        event.consume();
    }

    /**
     * Lets go of the wheel, which goes on as far as the platform's fling and comes to rest on the row
     * nearest to that. One that would not leave its row springs onto it, as after a lift at rest.
     * UIPickerView does not coast at all below a speed and snaps onto the row under the band.
     *
     * @param velocity [rows/s] of the wheel under the finger, positive toward the last row
     */
    private void release(double velocity) {
        double rowHeight = rowHeight();
        double from = offset.getValue();
        boolean android = getMotion() == Motion.Style.ANDROID;
        if (!android && Math.abs(velocity * rowHeight) < Motion.WHEEL_MIN_FLING) {
            turnTo(Motion.WHEEL_SNAP, (int) clamp(Math.round(from)), velocity, true);
            return;
        }
        var fling = android ? Motion.WHEEL_SPLINE : Motion.WHEEL_DECAY;
        double rest = Math.round(from + fling.distance(velocity * rowHeight) / rowHeight);
        if (!isAnimated() || rest == Math.round(from)) {
            settle(rest, velocity);
            return;
        }
        target = (int) clamp(rest);
        spin.play(fling, from, rest - from, rowHeight);
    }

    // springs onto the row and selects it once there
    private void settle(double row, double velocity) {
        turnTo(Motion.WHEEL, (int) clamp(row), velocity, true);
    }

    private void turnTo(Spring spring, int row, double velocity, boolean selectAtRest) {
        spin.stop();
        target = row;
        offset.setOnFinished(selectAtRest ? event -> select(row) : null);
        if (isAnimated()) {
            offset.animateTo(spring, row, velocity);
        }
        if (offset.getStatus() != Animation.Status.RUNNING) {
            offset.set(row);
            if (selectAtRest) {
                select(row);
            }
        }
    }

    private void select(int row) {
        settling = true;
        getSkinnable().setSelectedIndex(row);
        settling = false;
    }

    private double clamp(double row) {
        return Math.max(0, Math.min(rows.size() - 1, row));
    }

    /**
     * Takes the wheel along the curve of a fling onto the row it ends on and selects that row there,
     * or the first or last one where the way goes past it
     */
    final class Spin extends Transition {

        Spin() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param way rows from the offset to the row, which may lie past the ends
         */
        void play(Fling fling, double from, double way, double rowHeight) {
            this.fling = fling;
            this.from = from;
            this.rowHeight = rowHeight;
            pixels = way * rowHeight;
            setCycleDuration(Duration.seconds(fling.seconds(pixels)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            double at = from + fling.position(pixels, fraction * getCycleDuration().toSeconds()) / rowHeight;
            if (fraction < 1 && at == clamp(at)) {
                offset.set(at);
                return;
            }
            stop();
            offset.set(target);
            select(target);
        }

        private Fling fling;
        private double from;
        private double pixels;
        private double rowHeight;

    }

    private final Region selection = new Region();
    private final List<Label> rows = new ArrayList<>();
    // package-private for the tests, which play both by hand
    final SpringTransition offset = new SpringTransition(PRECISION, this::placeRows);
    final Spin spin = new Spin();
    private final DragVelocity finger = new DragVelocity(Orientation.VERTICAL);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    // System.nanoTime, a test's own clock in its place
    LongSupplier nanoTime = System::nanoTime;
    private boolean settling;
    // the row the wheel is on or on its way to
    private int target;
    private boolean dragged;
    // whether the press stopped a spinning wheel, which is then no tap on a row
    private boolean caught;
    private double pressY;
    private double pressOffset;
    private double centerY;
    // where layoutChildren puts every row
    private double rowY;
    // the rows placeRows left showing
    private int shownFirst;
    private int shownLast = -1;

    // rows above and below the middle that show, and the angle between two rows on the wheel
    private static final int VISIBLE_ROWS = 7;
    private static final double ROW_ANGLE = Math.PI / 9;
    // rows from the middle to where the wheel turns out of sight
    private static final double QUARTER_TURN_ROWS = Math.PI / 2 / ROW_ANGLE;
    // the angles a row flattens at, a part of a row apart so that a wheel at rest shows each row at its own, and
    // short of the edge, where the scale would be zero
    private static final double FLATTEN_STEP = ROW_ANGLE / 8;
    private static final int FLATTEN_STEPS = (int) Math.round(Math.PI / 2 / FLATTEN_STEP);
    // of the offset in rows
    private static final double PRECISION = 0.002;

}

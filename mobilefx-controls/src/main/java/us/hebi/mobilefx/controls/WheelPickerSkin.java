package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.controls.motion.Spring;
import us.hebi.mobilefx.controls.motion.SpringTransition;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Shows the rows ("item") of a {@link WheelPicker} on a wheel. The rows shrink and fade away from the middle, and a
 * band ("selection") marks the row at rest.
 * <p>
 * A drag moves the wheel with the finger. After a flick the wheel continues like a fling of the platform
 * ({@link Motion#WHEEL_DECAY} for -mobile-motion ios, {@link Motion#WHEEL_SPLINE} for android) and comes to rest on the
 * row nearest to the end of the fling. If the finger rests before it lifts, the wheel springs to the nearest row. A tap
 * on a row turns the wheel to that row. For ios this takes 0.3 s for any distance, as in UIPickerView.
 * <p>
 * The platforms also differ in these cases:
 * <ul>
 * <li>ios: a finger pulls the wheel past the ends like the rubber band of UIScrollView, and a fling into an end goes
 * past the end and back</li>
 * <li>android: the wheel stops at the ends, and only follows the finger after the touch slop. A fling ends between two
 * rows like the one of Scroller. Then a second motion moves the wheel to the nearest row ({@link Motion#WHEEL_ADJUST}),
 * as in NumberPicker.</li>
 * </ul>
 * A wheel that wraps around has no ends and shows the first row again after the last one.
 * <p>
 * The theme sets the height of the rows, how much larger the text of the row in the band is (-mobile-selected-scale),
 * and the maximum opacity of the other rows (-mobile-item-opacity). If the scale or the opacity is not 1, the band
 * shows separate copies of the rows ("selected-item" in "selected-items"). This way a row that crosses an edge of the
 * band changes exactly at the edge, as in UIPickerView.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = WheelPicker.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class WheelPickerSkin<T> extends MotionSkin<WheelPicker<T>> {

    public WheelPickerSkin(WheelPicker<T> control) {
        super(control);
        selection.getStyleClass().add("selection");
        selection.setMouseTransparent(true);
        selected.getStyleClass().add("selected-items");
        selected.setMouseTransparent(true);
        selected.setClip(selectedClip);
        for (int i = 0; i < selectedRows.length; i++) {
            selectedRows[i] = new Label();
            selectedRows[i].getStyleClass().addAll("selected-item", TextRole.WHEEL.getStyleClass());
            // unmanaged, so that a new text does not request a layout, and placed together with the rows
            selectedRows[i].setManaged(false);
            selectedRows[i].setVisible(false);
            cuts[i] = new Rectangle();
        }
        selected.getChildren().setAll(selectedRows);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        Scrolling.claimDrags(control, Orientation.VERTICAL);
        rebuild();
        registerListChangeListener(control.getItems(), change -> rebuild());
        registerChangeListener(control.converterProperty(), obs -> rebuild());
        registerChangeListener(control.wrapAroundProperty(), obs -> rebuild());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling && control.getSelectedIndex() >= 0) {
                turnTo(Motion.WHEEL, findNearestRow(control.getSelectedIndex()), 0, false);
            }
        });
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        control.addEventHandler(ScrollEvent.SCROLL, onScroll);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
    }

    @Override
    public void dispose() {
        spin.stop();
        glide.stop();
        offset.stop();
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        getSkinnable().removeEventHandler(ScrollEvent.SCROLL, onScroll);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().setClip(null);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Label row : rows) {
            width = Math.max(width, row.prefWidth(-1));
        }
        return leftInset + width + rightInset;
    }

    // A narrow wheel gives up the side padding of the rows first, so this is the width of the text without it
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (Label row : rows) {
            width = Math.max(width, row.prefWidth(-1) - row.snappedLeftInset() - row.snappedRightInset());
        }
        return leftInset + width + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return topInset + VISIBLE_ROWS * computeRowHeight() + bottomInset;
    }

    // SkinBase would compute it from the positions of the rows, but the layout puts all rows into the band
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
        double rowHeight = computeRowHeight();
        rowY = snapPositionY(centerY - rowHeight / 2);
        selection.resizeRelocate(x, rowY, width, snapSizeY(rowHeight));
        selected.resizeRelocate(x, rowY, width, snapSizeY(rowHeight));
        selectedClip.setWidth(width);
        selectedClip.setHeight(snapSizeY(rowHeight));
        // All rows are in the band, and turning the wheel only translates them. If the wheel is narrower than its pref
        // width, the side padding of the rows goes past the edges, where the clip cuts it off.
        for (Label row : rows) {
            row.resizeRelocate(x - row.snappedLeftInset(), rowY, width + row.snappedLeftInset() + row.snappedRightInset(), rowHeight);
        }
        for (Label row : selectedRows) {
            row.resizeRelocate(-row.snappedLeftInset(), 0, width + row.snappedLeftInset() + row.snappedRightInset(), rowHeight);
        }
        placeRows(offset.getValue());
    }

    /**
     * Places the visible rows at their angles on the wheel, flattened and faded toward the edges. This runs for every
     * drag and every pulse of a turn, so it only touches the rows around the middle and moves them with transforms.
     * Relocating a row outside of a layout pass would request a new layout from every parent up to the scene.
     * <p>
     * The rows flatten in steps of the angle. Prism rasterizes text for the scale at which it is drawn and keeps the
     * glyphs of every scale (a font strike each, see the glyph caches of BaseContext). Without the steps, every row
     * would need new glyphs in every frame of a turn.
     */
    private void placeRows(double at) {
        double rowHeight = computeRowHeight();
        double radius = rowHeight / ROW_ANGLE;
        int first = (int) Math.floor(at - QUARTER_TURN_ROWS);
        int last = (int) Math.ceil(at + QUARTER_TURN_ROWS);
        if (!wraps) {
            first = Math.max(0, first);
            last = Math.min(rows.size() - 1, last);
        }
        for (int i = shownFirst; i <= shownLast; i++) {
            if (i < first || i > last) {
                getRow(i).setVisible(false);
            }
        }
        shownFirst = first;
        shownLast = last;
        for (int i = first; i <= last; i++) {
            Label row = getRow(i);
            double angle = (i - at) * ROW_ANGLE;
            boolean visible = Math.abs(angle) < Math.PI / 2;
            row.setVisible(visible);
            if (!visible) {
                continue;
            }
            row.setTranslateY(snapPositionY(centerY + radius * Math.sin(angle) - rowHeight / 2) - rowY);
            double step = Math.min(Math.rint(Math.abs(angle) / FLATTEN_STEP), FLATTEN_STEPS - 1);
            row.setScaleY(Math.cos(step * FLATTEN_STEP));
            // Fades the text instead of the row. Prism draws a Region that is not opaque into a separate texture first
            // (NGRegion.hasOverlappingContents), which is one more render target per row and frame.
            double opacity = Math.min(Math.max(0, 1 - Math.abs(angle) / (Math.PI / 2)), itemOpacity.get());
            // by index, because a for-each loop creates an iterator per row in every pulse
            var parts = row.getChildrenUnmodifiable();
            for (int j = 0; j < parts.size(); j++) {
                parts.get(j).setOpacity(opacity);
            }
        }
        placeSelected(at, rowHeight);
    }

    /**
     * Shows the two rows that reach into the band a second time, larger and at full opacity, in a layer that ends at
     * the edges of the band. The regular rows are cut off at the same edges, so they only show outside of the band. The
     * rows of UIPickerView also change at the edge of the band.
     * <p>
     * The text is scaled, because a larger font would need a new layout. The cuts are rectangles, which Prism draws
     * with the scissor and without a render target (NGNode.renderRectClip).
     */
    private void placeSelected(double at, double rowHeight) {
        boolean differs = selectedScale.get() != 1 || itemOpacity.get() != 1;
        selected.setVisible(differs);
        int above = (int) Math.floor(at);
        for (int place = above; place <= above + 1; place++) {
            int slot = Math.floorMod(place, selectedRows.length);
            Label row = differs && (wraps || place >= 0 && place < rows.size()) ? getRow(place) : null;
            Label selectedRow = selectedRows[slot];
            Rectangle cut = cuts[slot];
            if (cutRows[slot] != row) {
                // unless the row already has the other cut, which happens on an endless wheel one turn later
                if (cutRows[slot] != null && cutRows[slot].getClip() == cut) {
                    cutRows[slot].setClip(null);
                }
                cutRows[slot] = row;
                if (row != null) {
                    row.setClip(cut);
                    selectedRow.setText(row.getText());
                }
            }
            selectedRow.setVisible(row != null);
            if (row == null) {
                continue;
            }
            double y = row.getTranslateY();
            double flat = row.getScaleY();
            selectedRow.setTranslateY(y);
            selectedRow.setScaleX(selectedScale.get());
            selectedRow.setScaleY(selectedScale.get() * flat);
            // in the coordinates of the row, which scales around the middle
            double half = rowHeight / 2;
            double from = y <= 0 ? 0 : half + (selection.getHeight() - y - half) / flat + CUT_INSET;
            double to = y <= 0 ? half - (y + half) / flat - CUT_INSET : rowHeight;
            cut.setY(Math.min(rowHeight, Math.max(0, from)));
            cut.setHeight(Math.max(0, Math.min(rowHeight, to) - cut.getY()));
            cut.setWidth(row.getWidth());
        }
    }

    // The pref height of a Region ignores the min height from the stylesheet, so this uses the larger one
    private double computeRowHeight() {
        return rows.isEmpty() ? 32 : Math.max(1, Math.max(rows.get(0).minHeight(-1), rows.get(0).prefHeight(-1)));
    }

    // the height of the tallest row of all wheels, for a band across the wheels
    static double computeRowHeight(List<? extends WheelPicker<?>> wheels) {
        double height = 0;
        for (var wheel : wheels) {
            height = Math.max(height, wheel.getSkin() instanceof WheelPickerSkin<?> skin ? skin.computeRowHeight() : 0);
        }
        return height;
    }

    // the label at a place on the wheel, an endless wheel uses the same labels again after a turn
    private Label getRow(int place) {
        return rows.get(wraps ? Math.floorMod(place, rows.size()) : place);
    }

    private void rebuild() {
        var control = getSkinnable();
        int count = control.getItems().size();
        wraps = control.isWrapAround() && count > 0;
        // an endless wheel repeats a list that is too short to fill it
        int turns = wraps ? (MIN_WRAP_ROWS + count - 1) / count : 1;
        for (int slot = 0; slot < cutRows.length; slot++) {
            if (cutRows[slot] != null) {
                cutRows[slot].setClip(null);
                cutRows[slot] = null;
            }
        }
        rows.clear();
        for (int i = 0; i < turns * count; i++) {
            var row = new Label(control.getConverter().toString(control.getItems().get(i % count)));
            row.getStyleClass().addAll("item", TextRole.WHEEL.getStyleClass());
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
        children.add(selected);
        getChildren().setAll(children);
        // fewer items than before keep the selection on the last one
        int index = control.getSelectedIndex();
        if (index >= count || index < 0 && count > 0) {
            select(Math.max(count == 0 ? -1 : 0, Math.min(count - 1, index)));
        }
        target = Math.max(0, control.getSelectedIndex());
        spin.stop();
        glide.stop();
        following = true;
        offset.setValue(target);
        control.requestLayout();
    }

    private void handle(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || rows.isEmpty()) {
            return;
        }
        if (event.getEventType() == MouseEvent.MOUSE_PRESSED) {
            // a press catches a spinning wheel where it is
            caught = spin.getStatus() == Animation.Status.RUNNING;
            following = false;
            spin.stop();
            glide.stop();
            offset.setValue(offset.getValue());
            pressY = event.getY();
            pressOffset = removeRubberBand(offset.getValue());
            // also a wheel that is on the way back from past an end
            caught |= pressOffset != offset.getValue();
            finger.press(nanoTime.getAsLong(), pressY, event.isSynthesized());
            dragged = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && !Double.isNaN(pressY)) {
            boolean inSlop = !dragged && getMotion().isAndroid();
            if (Math.abs(event.getY() - pressY) > Gestures.TOUCH_SLOP) {
                dragged = true;
            }
            finger.addSample(nanoTime.getAsLong(), event.getY());
            if (!inSlop) {
                offset.setValue(applyRubberBand(pressOffset - (event.getY() - pressY) / computeRowHeight()));
            } else if (dragged) {
                // NumberPicker does not move until the finger leaves the touch slop, and follows the finger from there
                pressY = event.getY();
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressY)) {
            pressY = Double.NaN;
            if (dragged) {
                release(-finger.getReleaseVelocity(nanoTime.getAsLong(), getMotion()) / computeRowHeight());
            } else if (caught) {
                springTo(Math.round(offset.getValue()), 0);
            } else {
                // A tap turns the tapped row to the middle, but no farther than the last visible row. The angle is the
                // inverse of the curve in placeRows.
                double sin = (event.getY() - centerY) * ROW_ANGLE / computeRowHeight();
                double away = Math.asin(Math.max(-1, Math.min(1, sin))) / ROW_ANGLE;
                double row = offset.getValue() + Math.max(-LAST_SHOWN_ROW, Math.min(LAST_SHOWN_ROW, away));
                tapTo((int) clamp(Math.round(row)));
            }
        }
    }

    // another gesture took over the touch, such as a swipe between tabs, and gets the remaining drags and the release
    private void onCanceled() {
        if (!Double.isNaN(pressY)) {
            pressY = Double.NaN;
            release(0);
        }
    }

    // UIPickerView takes the same time to a tapped row whatever the distance. For android the wheel springs onto it.
    private void tapTo(int row) {
        if (getMotion().isAndroid()) {
            springTo(row, 0);
        } else {
            glide.play(Motion.WHEEL_TAP, Motion.WHEEL_TAP_CURVE, row);
        }
    }

    private void handle(ScrollEvent event) {
        // The scroll events of a finger come in addition to the drags. On iOS they continue after the finger lifts, for
        // as long as the UIScrollView of the window coasts (GlassViewDelegate.scrollViewDidScroll). Only the mouse
        // wheel is handled here.
        if (event.isDirect()) {
            return;
        }
        if (event.getDeltaY() != 0 && !rows.isEmpty()) {
            springTo(target + (event.getDeltaY() < 0 ? 1 : -1), 0);
            event.consume();
        }
    }

    private void handle(KeyEvent event) {
        switch (event.getCode()) {
            case UP -> springTo(target - 1, 0);
            case DOWN -> springTo(target + 1, 0);
            default -> {
                return;
            }
        }
        event.consume();
    }

    /**
     * Releases the wheel. It continues as far as a fling of the platform and comes to rest on the row nearest to the
     * end of the fling.
     * <ul>
     * <li>UIPickerView does not coast below a minimum speed, and snaps to the row under the band. A fling that would
     * not leave the current row springs to it, as after a lift at rest.</li>
     * <li>In NumberPicker the fling ends between two rows like in Scroller. A second motion moves the wheel to the
     * nearest row, also after a lift at rest.</li>
     * </ul>
     *
     * @param velocity [rows/s] of the wheel under the finger, positive toward the last row
     */
    private void release(double velocity) {
        double rowHeight = computeRowHeight();
        double from = offset.getValue();
        boolean android = getMotion().isAndroid();
        if (from != clamp(from)) {
            // Released past an end. The motion was measured after a hold, so it ignores the speed of the finger.
            turnTo(Motion.WHEEL_END_RETURN, (int) clamp(from), 0, true);
            return;
        }
        if (!android && Math.abs(velocity * rowHeight) < Motion.WHEEL_MIN_FLING) {
            turnTo(Motion.WHEEL_SNAP, (int) clamp(Math.round(from)), velocity, true);
            return;
        }
        var fling = android ? Motion.WHEEL_SPLINE : Motion.WHEEL_DECAY;
        double way = fling.computeDistance(velocity * rowHeight) / rowHeight;
        double rest = Math.round(from + way);
        if (!isAnimated() || !android && rest == Math.round(from)) {
            springTo(rest, velocity);
            return;
        }
        target = (int) clamp(rest);
        if (!android) {
            spin.play(fling, from, rest - from, rowHeight);
        } else if (way != 0) {
            spin.play(fling, from, way, rowHeight);
        } else {
            moveToTargetRow();
        }
    }

    // moves the wheel from the current position onto the row, same as ensureScrollWheelAdjusted in NumberPicker
    private void moveToTargetRow() {
        glide.play(Motion.WHEEL_ADJUST, Motion.QUINTIC_OUT, target);
    }

    // springs onto the row and selects it once there
    private void springTo(double row, double velocity) {
        turnTo(Motion.WHEEL, (int) clamp(row), velocity, true);
    }

    private void turnTo(Spring spring, int row, double velocity, boolean selectAtRest) {
        spin.stop();
        glide.stop();
        target = row;
        following = !selectAtRest;
        offset.setOnFinished(selectAtRest ? event -> select(row) : null);
        if (isAnimated()) {
            offset.animateTo(row, spring, velocity);
        }
        if (offset.getStatus() != Animation.Status.RUNNING) {
            offset.setValue(row);
            if (selectAtRest) {
                select(row);
            }
        }
    }

    // Shows the wheel at the offset. This also counts the turns of an endless wheel (see turns in WheelPicker) and
    // plays the haptic tick of iOS.
    private void showOffset(double at) {
        int turn = wraps ? Math.floorDiv((int) Math.round(at), getSkinnable().getItems().size()) : 0;
        int passed = turn - this.turn;
        this.turn = turn;
        if (passed != 0 && !following) {
            getSkinnable().turnCount.set(getSkinnable().turnCount.get() + passed);
        }
        // UIPickerView ticks for each row that comes into the band under the finger or in a fling. NumberPicker never
        // ticks.
        int band = (int) Math.round(clamp(at));
        if (band != this.band) {
            this.band = band;
            if (!following && getMotion().isIos()) {
                MobileTheme.playHaptic(MobileTheme.Haptic.SELECTION);
            }
        }
        placeRows(at);
    }

    private void select(int row) {
        settling = true;
        getSkinnable().setSelectedIndex(wraps ? Math.floorMod(row, getSkinnable().getItems().size()) : row);
        settling = false;
        getSkinnable().restCount.set(getSkinnable().restCount.get() + 1);
    }

    // No farther than the first and last row. An endless wheel has no such limits
    private double clamp(double row) {
        return wraps ? row : Math.max(0, Math.min(rows.size() - 1, row));
    }

    // the row of the item that is nearest to the current position, on an endless wheel possibly in another turn
    private int findNearestRow(int index) {
        int count = getSkinnable().getItems().size();
        return wraps ? index + count * (int) Math.round((offset.getValue() - index) / count) : index;
    }

    // whether the ends have the rubber band and bounce of UIScrollView. A NumberPicker stops dead at the ends.
    private boolean bounces() {
        return getMotion().isIos() && isAnimated();
    }

    /**
     * @param row the position under the finger, which may lie past the ends
     * @return the position to show, which is past an end only as far as the rubber band allows
     */
    private double applyRubberBand(double row) {
        double end = clamp(row);
        if (row == end || !bounces()) {
            return end;
        }
        double rowHeight = computeRowHeight();
        return end + Scrolling.computeRubberBand((row - end) * rowHeight, getBandHeight()) / rowHeight;
    }

    // the position under the finger for a wheel that shows at the offset, the inverse of banded
    private double removeRubberBand(double offset) {
        double end = clamp(offset);
        double rowHeight = computeRowHeight();
        return end + Scrolling.computeRubberBandOvershoot((offset - end) * rowHeight, getBandHeight()) / rowHeight;
    }

    private double getBandHeight() {
        return getSkinnable().getHeight() * Motion.WHEEL_BAND_HEIGHTS;
    }

    /**
     * Moves the wheel along the curve of a fling and selects the row at the end. If the curve goes past the first or
     * the last row, that row gets selected, and a wheel that bounces passes the row with the speed at that point. For
     * android the curve ends between two rows, and then the wheel adjusts to the nearest one.
     */
    final class FlingTransition extends Transition {

        FlingTransition() {
            setInterpolator(Interpolator.LINEAR);
        }

        /**
         * @param way rows from the offset to where the fling ends, which may lie past the ends
         */
        void play(Fling fling, double from, double way, double rowHeight) {
            this.fling = fling;
            this.from = from;
            this.rowHeight = rowHeight;
            pixels = way * rowHeight;
            setCycleDuration(Duration.seconds(fling.computeDuration(pixels)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            double seconds = fraction * getCycleDuration().toSeconds();
            double at = from + fling.computePosition(pixels, seconds) / rowHeight;
            if (fraction < 1 && at == clamp(at)) {
                offset.setValue(at);
                return;
            }
            stop();
            if (at == clamp(at) && getMotion().isAndroid()) {
                offset.setValue(at);
                moveToTargetRow();
                return;
            }
            offset.setValue(target);
            if (at != clamp(at) && bounces()) {
                double before = fling.computePosition(pixels, seconds - SPEED_SECONDS);
                turnTo(Motion.WHEEL_END_BOUNCE, target, (fling.computePosition(pixels, seconds) - before) / SPEED_SECONDS / rowHeight, true);
                return;
            }
            select(target);
        }

        private Fling fling;
        private double from;
        private double pixels;
        private double rowHeight;

        // the interval for measuring the speed at an end of the wheel
        private static final double SPEED_SECONDS = 0.001;

    }

    /**
     * Moves the wheel onto a row along a curve and selects the row there
     */
    final class RowTransition extends Transition {

        void play(Duration duration, Interpolator curve, int row) {
            spin.stop();
            stop();
            target = row;
            this.row = row;
            from = offset.getValue();
            if (!isAnimated() || from == row) {
                offset.setValue(row);
                select(row);
                return;
            }
            setCycleDuration(duration);
            setInterpolator(curve);
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            double at = from + (row - from) * fraction;
            if (fraction < 1 && Math.abs(row - at) > PRECISION) {
                offset.setValue(at);
                return;
            }
            stop();
            offset.setValue(row);
            select(row);
        }

        private double from;
        private int row;

    }

    private final Region selection = new Region();
    private final List<Label> rows = new ArrayList<>();
    // the copies of the rows that reach into the band, each for the rows with the same index modulo two
    private final Pane selected = new Pane();
    private final Rectangle selectedClip = new Rectangle();
    private final Label[] selectedRows = new Label[2];
    // the clips that cut the regular rows off at the band, and the rows that currently have them
    private final Rectangle[] cuts = new Rectangle[2];
    private final Label[] cutRows = new Label[2];
    // package-private for the tests, which play them by hand
    final SpringTransition offset = new SpringTransition(PRECISION, this::showOffset);
    final FlingTransition spin = new FlingTransition();
    final RowTransition glide = new RowTransition();
    private final StyleableDoubleProperty selectedScale = new SimpleStyleableDoubleProperty(SELECTED_SCALE, this, "selectedScale", 1.0) {
        @Override
        protected void invalidated() {
            placeRows(offset.getValue());
        }
    };
    private final StyleableDoubleProperty itemOpacity = new SimpleStyleableDoubleProperty(ITEM_OPACITY, this, "itemOpacity", 1.0) {
        @Override
        protected void invalidated() {
            placeRows(offset.getValue());
        }
    };
    private final DragVelocity finger = new DragVelocity(Orientation.VERTICAL);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    // the ControlClock, or the clock of a test
    LongSupplier nanoTime = ControlClock::nanos;
    private boolean settling;
    // whether the wheel is endless, false for a wheel without items
    private boolean wraps;
    // the row the wheel is on or on its way to, on an endless wheel any whole number
    private int target;
    // the current turn of an endless wheel, and whether the wheel is turning to a selection set from outside
    private int turn;
    private boolean following;
    // the row in the band as the wheel shows it
    private int band;
    private boolean dragged;
    // whether the press stopped a spinning wheel. Such a press is not a tap on a row
    private boolean caught;
    // NaN without a finger on the wheel
    private double pressY = Double.NaN;
    private double pressOffset;
    private double centerY;
    // where layoutChildren puts every row
    private double rowY;
    // the first and the last row that placeRows made visible
    private int shownFirst;
    private int shownLast = -1;

    // the height of the wheel in rows, and the angle between two rows
    private static final int VISIBLE_ROWS = 7;
    private static final double ROW_ANGLE = Math.PI / 9;
    // rows from the middle to where the wheel turns out of sight
    private static final double QUARTER_TURN_ROWS = Math.PI / 2 / ROW_ANGLE;
    // rows from the middle to the last one that shows at rest
    private static final double LAST_SHOWN_ROW = Math.ceil(QUARTER_TURN_ROWS) - 1;
    // the minimum number of labels on an endless wheel, so that placeRows never needs a label at two places at once
    private static final int MIN_WRAP_ROWS = 2 * (int) Math.ceil(QUARTER_TURN_ROWS) + 1;
    // The rows flatten in steps of this angle. It is a fraction of the angle between two rows, so each row of a wheel
    // at rest has the exact scale. The steps end before the edge, where the scale would be zero.
    private static final double FLATTEN_STEP = ROW_ANGLE / 8;
    private static final int FLATTEN_STEPS = (int) Math.round(Math.PI / 2 / FLATTEN_STEP);
    // of the offset in rows
    private static final double PRECISION = 0.002;
    // [px] a cut ends short of the band edge, because Prism rounds a clip outward to whole pixels (NGNode.renderClip)
    private static final double CUT_INSET = 0.01;

    // the text size in the band relative to the other rows, such as 23.5 pt to 21 pt in UIPickerView
    private static final CssMetaData<WheelPicker<?>, Number> SELECTED_SCALE = Css.createSize("-mobile-selected-scale", 1.0,
            control -> control.getSkin() instanceof WheelPickerSkin<?> skin ? skin.selectedScale : null);
    // the maximum opacity of the rows outside of the band, which also fade toward the edges, such as 0.35 in
    // UIPickerView
    private static final CssMetaData<WheelPicker<?>, Number> ITEM_OPACITY = Css.createSize("-mobile-item-opacity", 1.0,
            control -> control.getSkin() instanceof WheelPickerSkin<?> skin ? skin.itemOpacity : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            SELECTED_SCALE, ITEM_OPACITY);

}

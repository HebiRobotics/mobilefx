package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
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
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * The rows ("item") of a {@link WheelPicker} on a wheel, which shrink and fade away from the middle,
 * over a band ("selection") that marks the row at rest. A drag moves the wheel with the finger, a
 * flick goes on like the platform's fling ({@link Motion#WHEEL_DECAY} for -mobile-motion ios,
 * {@link Motion#WHEEL_SPLINE} for android) and comes to rest on the row nearest to its end, a lift
 * at rest springs onto the nearest row and a tap on a row turns to it, for ios in UIPickerView's 0.3 s
 * whatever the distance. For ios a finger pulls the wheel past its ends like UIScrollView's rubber
 * band and a fling into an end goes past it and back, for android it stops there. For android the
 * wheel also follows the finger only once it left the touch slop, and its fling ends between two
 * rows as Scroller's does, from where NumberPicker's second motion takes it onto the nearer one
 * ({@link Motion#WHEEL_ADJUST}). A wheel that wraps around has no ends and shows its rows again
 * after the last one. The rows are as tall as the theme makes an item, which also says how much
 * larger the text of the row in the band is drawn (-mobile-selected-scale) and how strong the other
 * rows show at most (-mobile-item-opacity). Where the two differ the band shows its rows itself
 * ("selected-item" in "selected-items"), so a row that crosses an edge of the band changes at the edge
 * as UIPickerView's does.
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
            // placed like the rows, and a new text asks no parent for a layout
            selectedRows[i].setManaged(false);
            selectedRows[i].setVisible(false);
            cuts[i] = new Rectangle();
        }
        selected.getChildren().setAll(selectedRows);
        var clip = new Rectangle();
        clip.widthProperty().bind(control.widthProperty());
        clip.heightProperty().bind(control.heightProperty());
        control.setClip(clip);
        Scrolling.ownsDrags(control, Orientation.VERTICAL);
        rebuild();
        registerListChangeListener(control.getItems(), change -> rebuild());
        registerChangeListener(control.converterProperty(), obs -> rebuild());
        registerChangeListener(control.wrapAroundProperty(), obs -> rebuild());
        registerChangeListener(control.selectedIndexProperty(), obs -> {
            if (!settling && control.getSelectedIndex() >= 0) {
                turnTo(Motion.WHEEL, nearest(control.getSelectedIndex()), 0, false);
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

    // the text without the rows' side padding, which a narrow wheel gives up first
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
        selected.resizeRelocate(x, rowY, width, snapSizeY(rowHeight));
        selectedClip.setWidth(width);
        selectedClip.setHeight(snapSizeY(rowHeight));
        // every row in the band, from where a turn only translates it, its side padding past the edges where
        // the clip cuts it on a wheel narrower than its pref
        for (Label row : rows) {
            row.resizeRelocate(x - row.snappedLeftInset(), rowY, width + row.snappedLeftInset() + row.snappedRightInset(), rowHeight);
        }
        for (Label row : selectedRows) {
            row.resizeRelocate(-row.snappedLeftInset(), 0, width + row.snappedLeftInset() + row.snappedRightInset(), rowHeight);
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
        int first = (int) Math.floor(at - QUARTER_TURN_ROWS);
        int last = (int) Math.ceil(at + QUARTER_TURN_ROWS);
        if (!wraps) {
            first = Math.max(0, first);
            last = Math.min(rows.size() - 1, last);
        }
        for (int i = shownFirst; i <= shownLast; i++) {
            if (i < first || i > last) {
                row(i).setVisible(false);
            }
        }
        shownFirst = first;
        shownLast = last;
        for (int i = first; i <= last; i++) {
            Label row = row(i);
            double angle = (i - at) * ROW_ANGLE;
            boolean visible = Math.abs(angle) < Math.PI / 2;
            row.setVisible(visible);
            if (!visible) {
                continue;
            }
            row.setTranslateY(snapPositionY(centerY + radius * Math.sin(angle) - rowHeight / 2) - rowY);
            double step = Math.min(Math.rint(Math.abs(angle) / FLATTEN_STEP), FLATTEN_STEPS - 1);
            row.setScaleY(Math.cos(step * FLATTEN_STEP));
            // The text and not the row: Prism draws a Region that is not opaque into a texture of its own
            // first (NGRegion.hasOverlappingContents), one more render target per row and frame
            double opacity = Math.min(Math.max(0, 1 - Math.abs(angle) / (Math.PI / 2)), itemOpacity.get());
            // by index, a for-each takes an iterator per row in every pulse
            var parts = row.getChildrenUnmodifiable();
            for (int j = 0; j < parts.size(); j++) {
                parts.get(j).setOpacity(opacity);
            }
        }
        placeSelected(at, rowHeight);
    }

    /**
     * The two rows that reach into the band once more as the band shows them, larger and at full
     * strength in a layer that ends at its edges, and their own ones cut off at the edge from the other
     * side: UIPickerView's rows change at the edge of the band and not across it. The text is larger
     * by a scale, a font of its own would lay it out again. The cuts are rectangles, which Prism draws
     * with the scissor and without a render target (NGNode.renderRectClip).
     */
    private void placeSelected(double at, double rowHeight) {
        boolean differs = selectedScale.get() != 1 || itemOpacity.get() != 1;
        selected.setVisible(differs);
        int above = (int) Math.floor(at);
        for (int place = above; place <= above + 1; place++) {
            int slot = Math.floorMod(place, selectedRows.length);
            Label row = differs && (wraps || place >= 0 && place < rows.size()) ? row(place) : null;
            Label selectedRow = selectedRows[slot];
            Rectangle cut = cuts[slot];
            if (cutRows[slot] != row) {
                // unless it has the other cut by now, a turn later on an endless wheel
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
            // in the row's own space, which its scale stretches from its middle
            double half = rowHeight / 2;
            double from = y <= 0 ? 0 : half + (selection.getHeight() - y - half) / flat + CUT_INSET;
            double to = y <= 0 ? half - (y + half) / flat - CUT_INSET : rowHeight;
            cut.setY(Math.min(rowHeight, Math.max(0, from)));
            cut.setHeight(Math.max(0, Math.min(rowHeight, to) - cut.getY()));
            cut.setWidth(row.getWidth());
        }
    }

    // at least the stylesheet's min height, which a Region's pref height leaves out
    private double rowHeight() {
        return rows.isEmpty() ? 32 : Math.max(1, Math.max(rows.get(0).minHeight(-1), rows.get(0).prefHeight(-1)));
    }

    // of the wheels' tallest rows, for a band across wheels
    static double rowHeight(List<? extends WheelPicker<?>> wheels) {
        double height = 0;
        for (var wheel : wheels) {
            height = Math.max(height, wheel.getSkin() instanceof WheelPickerSkin<?> skin ? skin.rowHeight() : 0);
        }
        return height;
    }

    // the label at a place on the wheel, on an endless one the same again a turn later
    private Label row(int place) {
        return rows.get(wraps ? Math.floorMod(place, rows.size()) : place);
    }

    private void rebuild() {
        var control = getSkinnable();
        int count = control.getItems().size();
        wraps = control.isWrapAround() && count > 0;
        // an endless wheel shows a list shorter than itself several times over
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
            following = false;
            spin.stop();
            glide.stop();
            offset.set(offset.getValue());
            pressY = event.getY();
            pressOffset = unbanded(offset.getValue());
            // also one that is on its way back from past an end
            caught |= pressOffset != offset.getValue();
            finger.press(nanoTime.getAsLong(), pressY, event.isSynthesized());
            dragged = false;
        } else if (event.getEventType() == MouseEvent.MOUSE_DRAGGED && !Double.isNaN(pressY)) {
            boolean inSlop = !dragged && getMotion() == Motion.Scheme.ANDROID;
            if (Math.abs(event.getY() - pressY) > Gestures.TOUCH_SLOP) {
                dragged = true;
            }
            finger.add(nanoTime.getAsLong(), event.getY());
            if (!inSlop) {
                offset.set(banded(pressOffset - (event.getY() - pressY) / rowHeight()));
            } else if (dragged) {
                // NumberPicker stays until a move leaves the touch slop and follows the finger from where that one was
                pressY = event.getY();
            }
        } else if (event.getEventType() == MouseEvent.MOUSE_RELEASED && !Double.isNaN(pressY)) {
            pressY = Double.NaN;
            if (dragged) {
                release(-finger.lift(nanoTime.getAsLong(), getMotion()) / rowHeight());
            } else if (caught) {
                settle(Math.round(offset.getValue()), 0);
            } else {
                // a tap turns the tapped row into the middle, back through the curve of placeRows and no farther
                // than the last row that shows
                double sin = (event.getY() - centerY) * ROW_ANGLE / rowHeight();
                double away = Math.asin(Math.max(-1, Math.min(1, sin))) / ROW_ANGLE;
                double row = offset.getValue() + Math.max(-LAST_SHOWN_ROW, Math.min(LAST_SHOWN_ROW, away));
                tapTo((int) clamp(Math.round(row)));
            }
        }
    }

    // another gesture took the finger, e.g. a swipe between tabs, and keeps its drags and release
    private void canceled() {
        if (!Double.isNaN(pressY)) {
            pressY = Double.NaN;
            release(0);
        }
    }

    // UIPickerView takes as long to a tapped row whatever the distance, for android the wheel springs onto it
    private void tapTo(int row) {
        if (getMotion() == Motion.Scheme.ANDROID) {
            settle(row, 0);
        } else {
            glide.play(Motion.WHEEL_TAP, Motion.WHEEL_TAP_CURVE, row);
        }
    }

    private void handle(ScrollEvent event) {
        // A finger's scroll events come along with its drags, on iOS also after the lift for as long as the
        // window's UIScrollView coasts (GlassViewDelegate.scrollViewDidScroll), and are not the mouse wheel
        if (event.isDirect()) {
            return;
        }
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
     * NumberPicker's fling ends where Scroller's does, between two rows, and a second motion takes the
     * wheel onto the nearer one, also after a lift at rest.
     *
     * @param velocity [rows/s] of the wheel under the finger, positive toward the last row
     */
    private void release(double velocity) {
        double rowHeight = rowHeight();
        double from = offset.getValue();
        boolean android = getMotion() == Motion.Scheme.ANDROID;
        if (from != clamp(from)) {
            // let go past an end, measured after a hold, so without the finger's speed
            turnTo(Motion.WHEEL_END_RETURN, (int) clamp(from), 0, true);
            return;
        }
        if (!android && Math.abs(velocity * rowHeight) < Motion.WHEEL_MIN_FLING) {
            turnTo(Motion.WHEEL_SNAP, (int) clamp(Math.round(from)), velocity, true);
            return;
        }
        var fling = android ? Motion.WHEEL_SPLINE : Motion.WHEEL_DECAY;
        double way = fling.distance(velocity * rowHeight) / rowHeight;
        double rest = Math.round(from + way);
        if (!isAnimated() || !android && rest == Math.round(from)) {
            settle(rest, velocity);
            return;
        }
        target = (int) clamp(rest);
        if (!android) {
            spin.play(fling, from, rest - from, rowHeight);
        } else if (way != 0) {
            spin.play(fling, from, way, rowHeight);
        } else {
            adjust();
        }
    }

    // NumberPicker's ensureScrollWheelAdjusted, from where the wheel is onto the row
    private void adjust() {
        glide.play(Motion.WHEEL_ADJUST, Motion.QUINTIC_OUT, target);
    }

    // springs onto the row and selects it once there
    private void settle(double row, double velocity) {
        turnTo(Motion.WHEEL, (int) clamp(row), velocity, true);
    }

    private void turnTo(Spring spring, int row, double velocity, boolean selectAtRest) {
        spin.stop();
        glide.stop();
        target = row;
        following = !selectAtRest;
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

    // counts the times an endless wheel passes from its last row to its first for the picker, WheelPicker's turns
    private void moved(double at) {
        int turn = wraps ? Math.floorDiv((int) Math.round(at), getSkinnable().getItems().size()) : 0;
        int passed = turn - this.turn;
        this.turn = turn;
        if (passed != 0 && !following) {
            getSkinnable().turns.set(getSkinnable().turns.get() + passed);
        }
        // UIPickerView ticks for each row that comes into the band under the finger or in a fling, NumberPicker never
        int band = (int) Math.round(clamp(at));
        if (band != this.band) {
            this.band = band;
            if (!following && getMotion() == Motion.Scheme.IOS) {
                MobileTheme.haptic(MobileTheme.Haptic.SELECTION);
            }
        }
        placeRows(at);
    }

    private void select(int row) {
        settling = true;
        getSkinnable().setSelectedIndex(wraps ? Math.floorMod(row, getSkinnable().getItems().size()) : row);
        settling = false;
        getSkinnable().rests.set(getSkinnable().rests.get() + 1);
    }

    // no farther than the first and last row, which an endless wheel does not have
    private double clamp(double row) {
        return wraps ? row : Math.max(0, Math.min(rows.size() - 1, row));
    }

    // the row of the item that is nearest to where the wheel is, on an endless one maybe across the seam
    private int nearest(int index) {
        int count = getSkinnable().getItems().size();
        return wraps ? index + count * (int) Math.round((offset.getValue() - index) / count) : index;
    }

    // UIScrollView's rubber band and bounce at the ends, where NumberPicker stops dead
    private boolean bounces() {
        return getMotion() == Motion.Scheme.IOS && isAnimated();
    }

    /**
     * @param row where the finger has the wheel, which may lie past the ends
     * @return where the wheel shows, no farther past an end than the rubber band lets it
     */
    private double banded(double row) {
        double end = clamp(row);
        if (row == end || !bounces()) {
            return end;
        }
        double rowHeight = rowHeight();
        return end + Scrolling.rubberBand((row - end) * rowHeight, bandHeight()) / rowHeight;
    }

    // where a finger has a wheel that shows at the offset, the inverse of banded
    private double unbanded(double offset) {
        double end = clamp(offset);
        double rowHeight = rowHeight();
        return end + Scrolling.rubberBandOvershoot((offset - end) * rowHeight, bandHeight()) / rowHeight;
    }

    private double bandHeight() {
        return getSkinnable().getHeight() * Motion.WHEEL_BAND_HEIGHTS;
    }

    /**
     * Takes the wheel along the curve of a fling onto the row it ends on and selects that row there,
     * or the first or last one where the way goes past it, which the wheel passes with the speed it has
     * there where it bounces. For android the way ends between two rows, from where the wheel adjusts.
     */
    final class Spin extends Transition {

        Spin() {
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
            setCycleDuration(Duration.seconds(fling.seconds(pixels)));
            playFromStart();
        }

        @Override
        protected void interpolate(double fraction) {
            double seconds = fraction * getCycleDuration().toSeconds();
            double at = from + fling.position(pixels, seconds) / rowHeight;
            if (fraction < 1 && at == clamp(at)) {
                offset.set(at);
                return;
            }
            stop();
            if (at == clamp(at) && getMotion() == Motion.Scheme.ANDROID) {
                offset.set(at);
                adjust();
                return;
            }
            offset.set(target);
            if (at != clamp(at) && bounces()) {
                double before = fling.position(pixels, seconds - SPEED_SECONDS);
                turnTo(Motion.WHEEL_END_BOUNCE, target, (fling.position(pixels, seconds) - before) / SPEED_SECONDS / rowHeight, true);
                return;
            }
            select(target);
        }

        private Fling fling;
        private double from;
        private double pixels;
        private double rowHeight;

        // over which the speed at an end is taken from the curve
        private static final double SPEED_SECONDS = 0.001;

    }

    /**
     * Takes the wheel onto a row along a curve and selects the row there
     */
    final class Glide extends Transition {

        void play(Duration duration, Interpolator curve, int row) {
            spin.stop();
            stop();
            target = row;
            this.row = row;
            from = offset.getValue();
            if (!isAnimated() || from == row) {
                offset.set(row);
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
                offset.set(at);
                return;
            }
            stop();
            offset.set(row);
            select(row);
        }

        private double from;
        private int row;

    }

    private final Region selection = new Region();
    private final List<Label> rows = new ArrayList<>();
    // the rows that reach into the band as it shows them, each for the places of its index modulo two
    private final Pane selected = new Pane();
    private final Rectangle selectedClip = new Rectangle();
    private final Label[] selectedRows = new Label[2];
    // what cuts their own ones off at the band, and which rows these are
    private final Rectangle[] cuts = new Rectangle[2];
    private final Label[] cutRows = new Label[2];
    // package-private for the tests, which play them by hand
    final SpringTransition offset = new SpringTransition(PRECISION, this::moved);
    final Spin spin = new Spin();
    final Glide glide = new Glide();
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
    private final EventHandler<Event> onCanceled = event -> canceled();
    private final EventHandler<ScrollEvent> onScroll = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    // the ControlClock's, a test's own clock in its place
    LongSupplier nanoTime = ControlClock::nanos;
    private boolean settling;
    // whether the wheel is endless, which an empty one is not
    private boolean wraps;
    // the row the wheel is on or on its way to, on an endless wheel any whole number
    private int target;
    // which time around an endless wheel shows its rows, and whether it turns to a selection set from outside
    private int turn;
    private boolean following;
    // the row in the band as the wheel shows it
    private int band;
    private boolean dragged;
    // whether the press stopped a spinning wheel, which is then no tap on a row
    private boolean caught;
    // NaN without a finger on the wheel
    private double pressY = Double.NaN;
    private double pressOffset;
    private double centerY;
    // where layoutChildren puts every row
    private double rowY;
    // the rows placeRows left showing
    private int shownFirst;
    private int shownLast = -1;

    // rows the wheel is tall, and the angle between two rows on the wheel
    private static final int VISIBLE_ROWS = 7;
    private static final double ROW_ANGLE = Math.PI / 9;
    // rows from the middle to where the wheel turns out of sight
    private static final double QUARTER_TURN_ROWS = Math.PI / 2 / ROW_ANGLE;
    // rows from the middle to the last one that shows at rest
    private static final double LAST_SHOWN_ROW = Math.ceil(QUARTER_TURN_ROWS) - 1;
    // the labels of an endless wheel, so that none is due at two places of the half turn that placeRows covers
    private static final int MIN_WRAP_ROWS = 2 * (int) Math.ceil(QUARTER_TURN_ROWS) + 1;
    // the angles a row flattens at, a part of a row apart so that a wheel at rest shows each row at its own, and
    // short of the edge, where the scale would be zero
    private static final double FLATTEN_STEP = ROW_ANGLE / 8;
    private static final int FLATTEN_STEPS = (int) Math.round(Math.PI / 2 / FLATTEN_STEP);
    // of the offset in rows
    private static final double PRECISION = 0.002;
    // [px] a cut ends short of the band's edge, as Prism rounds a clip outward to whole pixels (NGNode.renderClip)
    private static final double CUT_INSET = 0.01;

    // the size of the text in the band over that of the other rows, e.g. UIPickerView's 23.5 pt over 21 pt
    private static final CssMetaData<WheelPicker<?>, Number> SELECTED_SCALE = new CssMetaData<>("-mobile-selected-scale",
            StyleConverter.getSizeConverter(), 1.0) {
        @Override
        public boolean isSettable(WheelPicker<?> control) {
            return control.getSkin() instanceof WheelPickerSkin<?> skin && !skin.selectedScale.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(WheelPicker<?> control) {
            return control.getSkin() instanceof WheelPickerSkin<?> skin ? skin.selectedScale : Skins.detached(this);
        }
    };
    // the opacity of the rows outside of the band, which fade toward the edges from there, e.g. UIPickerView's 0.35
    private static final CssMetaData<WheelPicker<?>, Number> ITEM_OPACITY = new CssMetaData<>("-mobile-item-opacity",
            StyleConverter.getSizeConverter(), 1.0) {
        @Override
        public boolean isSettable(WheelPicker<?> control) {
            return control.getSkin() instanceof WheelPickerSkin<?> skin && !skin.itemOpacity.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(WheelPicker<?> control) {
            return control.getSkin() instanceof WheelPickerSkin<?> skin ? skin.itemOpacity : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
        list.add(SELECTED_SCALE);
        list.add(ITEM_OPACITY);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

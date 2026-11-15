package us.hebi.mobilefx.controls;

import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Two thumbs ("thumb" with "low" or "high") with the active track ("active-track") between them and an
 * inactive track ("inactive-track") with a stop dot ("stop") outside each, and a bubble ("value-indicator")
 * over a pressed thumb (:showing), which the Android theme shows with the Views scheme as Views' RangeSlider
 * and hides with the standard and expressive ones, as Compose's RangeSlider has none by default. A press
 * takes the nearer thumb, which jumps there with -mobile-tap-to-value (Material's) and otherwise follows
 * the finger from where it was grabbed (UISlider's). A value set by code or keys springs the thumb there on iOS.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = RangeSlider.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class RangeSliderSkin extends MotionSkin<RangeSlider> {

    public RangeSliderSkin(RangeSlider control) {
        super(control);
        activeTrack.getStyleClass().add("active-track");
        activeTrack.setManaged(false);
        activeTrack.setMouseTransparent(true);
        lowThumb.bubble.setViewOrder(-2);
        highThumb.bubble.setViewOrder(-2);
        getChildren().addAll(lowThumb.track, activeTrack, highThumb.track, lowThumb.stop, highThumb.stop,
                lowThumb, highThumb, lowThumb.bubble, highThumb.bubble);
        lowThumb.position.set(lowThumb.fraction());
        highThumb.position.set(highThumb.fraction());
        registerChangeListener(control.lowProperty(), obs -> lowThumb.valueChanged());
        registerChangeListener(control.highProperty(), obs -> highThumb.valueChanged());
        registerChangeListener(control.minProperty(), obs -> jumpToValues());
        registerChangeListener(control.maxProperty(), obs -> jumpToValues());
        registerChangeListener(control.snapToTicksProperty(), obs -> updateBubbles());
        registerChangeListener(control.majorTickUnitProperty(), obs -> updateBubbles());
        control.addEventHandler(MouseEvent.ANY, onMouse);
        control.addEventHandler(KeyEvent.KEY_PRESSED, onKey);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
        Drag.mark(control, this);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventHandler(MouseEvent.ANY, onMouse);
        getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, onKey);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        getSkinnable().getProperties().remove(Drag.class, this);
        getSkinnable().getProperties().remove(Scrolling.class);
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + 2 * reach() + rightInset;
    }

    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    // Slider's
    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return leftInset + 140 + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double thumbs = Math.max(Skins.height(lowThumb), Skins.height(highThumb));
        return topInset + Math.max(thumbs, Skins.height(activeTrack)) + bottomInset;
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.width = width;
        this.middle = y + height / 2;
        placeParts();
    }

    private void placeParts() {
        double size = Skins.height(activeTrack);
        double lowCenter = center(lowThumb);
        double highCenter = center(highThumb);
        // from a thumb's middle to the tracks beside it
        double lowSpace = Skins.width(lowThumb) / 2 + trackGap.get();
        double highSpace = Skins.width(highThumb) / 2 + trackGap.get();
        double lowEnd = lowCenter - lowSpace;
        double highStart = highCenter + highSpace;
        place(lowThumb.track, x, lowEnd, size);
        place(activeTrack, lowCenter + lowSpace, highCenter - highSpace, size);
        place(highThumb.track, highStart, x + width, size);
        double dot = Skins.width(lowThumb.stop);
        place(lowThumb.stop, x + size / 2 - dot / 2, x + size / 2 + dot / 2, dot);
        place(highThumb.stop, x + width - size / 2 - dot / 2, x + width - size / 2 + dot / 2, dot);
        lowThumb.stop.setVisible(dot > 0 && lowEnd - x >= size);
        highThumb.stop.setVisible(dot > 0 && x + width - highStart >= size);
        lowThumb.place(lowCenter);
        highThumb.place(highCenter);
    }

    // a part from "from" to "to" along the track, centered on the middle across it
    private void place(Region part, double from, double to, double size) {
        part.setVisible(to > from);
        part.resizeRelocate(snapPositionX(from), snapPositionY(middle - size / 2), snapSizeX(Math.max(0, to - from)), snapSizeY(size));
    }

    // a thumb's middle reaches from half a thumb inside either end, a pressed thumb that narrows stays where it was
    private double center(Thumb thumb) {
        return x + reach() + thumb.position.get() * Math.max(0, width - 2 * reach());
    }

    private double valueAt(double position) {
        var slider = getSkinnable();
        double span = width - 2 * reach();
        double fraction = span > 0 ? Math.clamp((position - x - reach()) / span, 0, 1) : 0;
        return slider.getMin() + fraction * (slider.getMax() - slider.getMin());
    }

    private double reach() {
        return Math.max(Skins.width(lowThumb), Skins.width(highThumb)) / 2;
    }

    private void jumpToValues() {
        lowThumb.position.set(lowThumb.fraction());
        highThumb.position.set(highThumb.fraction());
    }

    private void updateBubbles() {
        lowThumb.updateBubble();
        highThumb.updateBubble();
    }

    private void handle(MouseEvent event) {
        var type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED && event.getButton() == MouseButton.PRIMARY && !getSkinnable().isDisabled()) {
            press(event.getX());
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            drag(event.getX());
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            release();
        } else {
            return;
        }
        event.consume();
    }

    // the nearer thumb, on two thumbs on top of each other the first drag decides
    private void press(double position) {
        double lowCenter = center(lowThumb);
        double highCenter = center(highThumb);
        double toLow = Math.abs(position - lowCenter);
        double toHigh = Math.abs(position - highCenter);
        if (!tapToValue.get() && Math.min(toLow, toHigh) > GRAB_DISTANCE) {
            return;
        }
        getSkinnable().requestFocus();
        pressPosition = position;
        if (lowCenter == highCenter && toLow <= Skins.width(lowThumb) / 2) {
            tied = true;
        } else if (toLow < toHigh || toLow == toHigh && position < lowCenter) {
            grab(lowThumb, position);
        } else {
            grab(highThumb, position);
        }
    }

    private void drag(double position) {
        if (tied && position != pressPosition) {
            tied = false;
            grab(position < pressPosition ? lowThumb : highThumb, pressPosition);
        }
        if (grabbed != null) {
            // past the slop along the track the finger is the thumb's until the lift, wherever it strays
            if (Math.abs(position - pressPosition) > Gestures.TOUCH_SLOP) {
                Scrolling.ownsDrags(getSkinnable(), Orientation.VERTICAL);
            }
            grabbed.setValue(valueAt(position - grabOffset));
        }
    }

    private void grab(Thumb thumb, double position) {
        grabbed = thumb;
        grabOffset = tapToValue.get() ? 0 : position - center(thumb);
        thumb.markFocused();
        thumb.pseudoClassStateChanged(PRESSED, true);
        (thumb == lowThumb ? highThumb : lowThumb).setViewOrder(0);
        thumb.setViewOrder(-1);
        if (tapToValue.get()) {
            thumb.setValue(valueAt(position));
        }
        thumb.updateBubble();
    }

    // a snapping thumb goes to the nearest tick, which it springs to on iOS
    private void release() {
        tied = false;
        getSkinnable().getProperties().remove(Scrolling.class);
        var thumb = grabbed;
        if (thumb != null) {
            grabbed = null;
            thumb.pseudoClassStateChanged(PRESSED, false);
            thumb.setValue(getSkinnable().snap(thumb.getValue()));
            thumb.updateBubble();
        }
    }

    private void handle(KeyEvent event) {
        var slider = getSkinnable();
        if (slider.isDisabled()) {
            return;
        }
        switch (event.getCode()) {
            case LEFT, DOWN, KP_LEFT, KP_DOWN -> focused.step(-1);
            case RIGHT, UP, KP_RIGHT, KP_UP -> focused.step(1);
            // Slider's, the other thumb stops it on the way
            case HOME -> focused.setValue(slider.getMin());
            case END -> focused.setValue(slider.getMax());
            default -> {
                return;
            }
        }
        event.consume();
    }

    @Override
    protected Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.FOCUS_ITEM) {
            return focused;
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    private final class Thumb extends Region {

        private Thumb(boolean high) {
            this.high = high;
            String side = high ? "high" : "low";
            getStyleClass().addAll("thumb", side);
            Skins.cacheWhileEffect(this);
            track.getStyleClass().addAll("inactive-track", side);
            stop.getStyleClass().addAll("stop", side);
            bubble.getStyleClass().addAll("value-indicator", side);
            bubbleLabel.getStyleClass().add(TextRole.LABEL_LARGE.getStyleClass());
            bubble.getChildren().add(bubbleLabel);
            setMouseTransparent(true);
            // the thumb stays managed, so one that narrows while pressed lays the parts out again
            for (Region part : List.of(track, stop, bubble)) {
                part.setManaged(false);
                part.setMouseTransparent(true);
            }
            setAccessibleRole(AccessibleRole.SLIDER);
            setAccessibleText(Strings.get(high ? "slider.end" : "slider.start"));
        }

        double getValue() {
            return high ? getSkinnable().getHigh() : getSkinnable().getLow();
        }

        // stops at the other thumb
        void setValue(double value) {
            if (high) {
                getSkinnable().setHigh(value);
            } else {
                getSkinnable().setLow(value);
            }
        }

        double fraction() {
            var slider = getSkinnable();
            double range = slider.getMax() - slider.getMin();
            return range > 0 ? (getValue() - slider.getMin()) / range : 0;
        }

        // a key or a screen reader, by a tick on a snapping slider
        void step(int direction) {
            var slider = getSkinnable();
            markFocused();
            double unit = slider.isSnapToTicks() ? slider.getMajorTickUnit() : slider.getBlockIncrement();
            setValue(slider.snap(getValue() + direction * unit));
        }

        void markFocused() {
            if (focused != this) {
                focused = this;
                getSkinnable().notifyAccessibleAttributeChanged(AccessibleAttribute.FOCUS_ITEM);
            }
        }

        // a held thumb follows the finger at once
        void valueChanged() {
            if (grabbed == this) {
                position.set(fraction());
            } else {
                position.animateTo(fraction());
            }
            notifyAccessibleAttributeChanged(AccessibleAttribute.VALUE);
            updateBubble();
        }

        void place(double center) {
            double thumbWidth = snapSizeX(Skins.width(this));
            double thumbHeight = snapSizeY(Skins.height(this));
            resizeRelocate(snapPositionX(center - thumbWidth / 2), snapPositionY(middle - thumbHeight / 2), thumbWidth, thumbHeight);
            placeBubble();
        }

        // the value it will snap to while pressed, over the thumb
        void updateBubble() {
            var slider = getSkinnable();
            boolean showing = slider.isSnapToTicks() && grabbed == this;
            bubble.pseudoClassStateChanged(SHOWING, showing);
            if (showing) {
                bubbleLabel.setText(NumberFormat.getNumberInstance().format(slider.snap(getValue())));
                placeBubble();
            }
        }

        private void placeBubble() {
            double bubbleWidth = snapSizeX(Math.max(bubble.minWidth(-1), bubble.prefWidth(-1)));
            double bubbleHeight = snapSizeY(Math.max(bubble.minHeight(-1), bubble.prefHeight(-1)));
            bubble.resizeRelocate(snapPositionX(getLayoutX() + (getWidth() - bubbleWidth) / 2),
                    snapPositionY(getLayoutY() - BUBBLE_GAP - bubbleHeight), bubbleWidth, bubbleHeight);
        }

        @Override
        public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
            return switch (attribute) {
                case VALUE -> getValue();
                case MIN_VALUE -> getSkinnable().getMin();
                case MAX_VALUE -> getSkinnable().getMax();
                case ORIENTATION -> Orientation.HORIZONTAL;
                default -> super.queryAccessibleAttribute(attribute, parameters);
            };
        }

        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (isDisabled()) {
                return;
            }
            switch (action) {
                case INCREMENT -> step(1);
                case DECREMENT -> step(-1);
                case SET_VALUE -> {
                    markFocused();
                    setValue((Double) parameters[0]);
                }
                default -> super.executeAccessibleAction(action, parameters);
            }
        }

        private final boolean high;
        private final Region track = new Region();
        private final Region stop = new Region();
        private final StackPane bubble = new StackPane();
        private final Label bubbleLabel = new Label();
        // from 0 at min to 1 at max
        private final Value position = value(Motion.SLIDER, Duration.ZERO, Motion.STANDARD, PRECISION, fraction -> placeParts());

    }

    private final Region activeTrack = new Region();
    private final Thumb lowThumb = new Thumb(false);
    private final Thumb highThumb = new Thumb(true);
    private final EventHandler<MouseEvent> onMouse = this::handle;
    private final EventHandler<KeyEvent> onKey = this::handle;
    private final EventHandler<Event> onCanceled = event -> release();
    // from a thumb's edge to the tracks, a negative gap runs them under it
    private final StyleableDoubleProperty trackGap = new SimpleStyleableDoubleProperty(TRACK_GAP, this, "trackGap", DEFAULT_TRACK_GAP) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    private final StyleableBooleanProperty tapToValue = new SimpleStyleableBooleanProperty(TAP_TO_VALUE, this, "tapToValue", true);
    private Thumb focused = lowThumb;
    private Thumb grabbed;
    // a press on two thumbs on top of each other, until the first drag
    private boolean tied;
    private double pressPosition;
    // from the thumb's middle to where it was grabbed
    private double grabOffset;
    private double x;
    private double width;
    private double middle;

    // half of the 44 pt touch target around a thumb's middle, as CupertinoSliderSkin
    private static final double GRAB_DISTANCE = 22;
    // between the bubble and the thumb, not measured, as MaterialSliderSkin
    private static final double BUBBLE_GAP = 4;
    // of the position from 0 to 1, about 0.3 px of a 300 px track
    private static final double PRECISION = 0.001;
    // Material 3's 6 dp between a handle and the tracks
    private static final double DEFAULT_TRACK_GAP = 6;
    private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");
    private static final PseudoClass SHOWING = PseudoClass.getPseudoClass("showing");

    private static final CssMetaData<RangeSlider, Number> TRACK_GAP = new CssMetaData<>("-mobile-track-gap",
            StyleConverter.getSizeConverter(), DEFAULT_TRACK_GAP) {
        @Override
        public boolean isSettable(RangeSlider control) {
            return control.getSkin() instanceof RangeSliderSkin skin && !skin.trackGap.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(RangeSlider control) {
            return control.getSkin() instanceof RangeSliderSkin skin ? skin.trackGap : Skins.detached(this);
        }
    };
    private static final CssMetaData<RangeSlider, Boolean> TAP_TO_VALUE = new CssMetaData<>("-mobile-tap-to-value",
            StyleConverter.getBooleanConverter(), true) {
        @Override
        public boolean isSettable(RangeSlider control) {
            return control.getSkin() instanceof RangeSliderSkin skin && !skin.tapToValue.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(RangeSlider control) {
            return control.getSkin() instanceof RangeSliderSkin skin ? skin.tapToValue : Skins.detached(this);
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(MotionSkin.getClassCssMetaData());
        list.add(TRACK_GAP);
        list.add(TAP_TO_VALUE);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

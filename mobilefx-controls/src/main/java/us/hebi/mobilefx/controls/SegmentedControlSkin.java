package us.hebi.mobilefx.controls;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.beans.value.ChangeListener;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lays out the segments side by side at equal widths. An indicator ("indicator") lies behind the selected segment, and
 * a separator ("separator") is between two segments.
 * <p>
 * On iOS the indicator springs to a new selection, with a softer spring after a tap, as in UISegmentedControl. With
 * reduced motion it fades in at the new selection instead. On Android the indicator jumps, because SegmentedButton in
 * Compose also changes the container color at once.
 * <p>
 * With the standard and expressive schemes on Android, a check ("check") grows in before the selected label, and the
 * label moves aside for the check. The Views scheme has no check, as in MaterialButtonToggleGroup. Setting
 * -mobile-segment-checkmark to false removes the check and the room for it in any scheme, similar to an empty icon for
 * SegmentedButton in Compose.
 * <p>
 * On iOS a finger that drags sideways selects the segment where it lifts, as in UISegmentedControl. If the drag starts
 * on the selected segment, the indicator moves along with the finger. If it starts on another segment, the segment
 * under the finger is :armed, and the indicator moves once the finger lifts.
 * <p>
 * The first and last segments have :first and :last, and so does the indicator at these segments. The separators next
 * to the selection have :beside-selected. A theme can use these to round the ends or to hide separators.
 * <p>
 * A disabled segment of an enabled control has :dimmed, and so does the check on it, because Android has separate
 * disabled colors for the label and the check. The control has :has-dimmed if some segments are dimmed, and :dimmed if
 * all of them are. Android usually draws one outline for the whole control. It only draws one outline per segment with
 * :has-dimmed, because Compose uses a 12 % outline for the dimmed segment. Rounded ends per segment would otherwise
 * cost a path in every frame (docs/performance.md).
 * <p>
 * With {@link SelectionMode#MULTIPLE} (the style class "multiple" on the control) there is no indicator and no drag.
 * Each selected segment has a separate fill, and on Android also a separate check, which appears and disappears without
 * an animation. The check replaces the icon of a segment on Android, similar to the crossfade in
 * SegmentedButtonDefaults.Icon in Compose.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SegmentedControl.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
class SegmentedControlSkin extends MotionSkin<SegmentedControl> {

    public SegmentedControlSkin(SegmentedControl control) {
        super(control);
        indicator.getStyleClass().add("indicator");
        Skins.cacheWhileEffect(indicator);
        check.getStyleClass().add("check");
        check.setMouseTransparent(true);
        check.getTransforms().add(checkScale);
        dissolve.setFromValue(0);
        dissolve.setToValue(1);
        dissolve.setInterpolator(Interpolator.LINEAR);
        rebuild();
        registerListChangeListener(control.getSegments(), change -> {
            while (change.next()) {
                for (Object removed : change.getRemoved()) {
                    resetLabelAndIcon((ToggleButton) removed);
                    ((ToggleButton) removed).selectedProperty().removeListener(onSegmentSelected);
                    ((ToggleButton) removed).disabledProperty().removeListener(onSegmentDisabled);
                    ((Node) removed).pseudoClassStateChanged(DIMMED, false);
                }
            }
            rebuild();
        });
        // the room for the check depends on the scheme
        registerChangeListener(motionSchemeProperty(), obs -> control.requestLayout());
        registerChangeListener(control.disabledProperty(), obs -> updateDimmed());
        registerChangeListener(control.selectionModeProperty(), obs -> {
            dissolve.stop();
            indicator.setOpacity(1);
            rebuild();
            control.requestLayout();
        });
        registerChangeListener(control.getToggleGroup().selectedToggleProperty(), obs -> {
            int index = control.getSelectedIndex();
            updateStates(index);
            if (isMultiple()) {
                // the segments are leaving the group
                return;
            }
            moveCheck(index);
            updateDimmed();
            if (index >= 0) {
                // as UISegmentedControl under Reduce Motion, unless a finger already moved the indicator there
                if (isReduced() && getMotion().isIos() && position.get() != index) {
                    // the first frame of the fade comes with the next pulse
                    indicator.setOpacity(0);
                    dissolve.playFromStart();
                    position.set(index);
                } else if (cleared) {
                    // the indicator was hidden, so it does not slide from the segment that was selected before
                    position.set(index);
                } else {
                    position.animateTo(index, tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT);
                }
                tapped = false;
                cleared = false;
            } else {
                cleared = true;
                // UISegmentedControl with noSegment and SegmentedButton in Compose without a selection show no fill.
                // This does not trigger a layout, so the indicator has to be hidden here.
                dissolve.stop();
                indicator.setOpacity(1);
                position.set(position.get());
            }
        });
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        control.addEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, onReleaseHandled);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_DRAGGED, onDragged);
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_RELEASED, onReleased);
        getSkinnable().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleaseHandled);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        dissolve.stop();
        for (ToggleButton segment : getSkinnable().getSegments()) {
            resetLabelAndIcon(segment);
            segment.selectedProperty().removeListener(onSegmentSelected);
            segment.disabledProperty().removeListener(onSegmentDisabled);
        }
        super.dispose();
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    // Whole pixels per segment, because the layout splits the width into whole pixels. Otherwise a label could be a
    // fraction too short and get cut off.
    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, snapSizeX(segment.minWidth(-1)) + getCheckRoom(segment));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, snapSizeX(segment.prefWidth(-1)) + getCheckRoom(segment));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    // SkinBase would include the positions from the last layout, which is 2 px more after the first frame
    @Override
    protected double computeMinHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            height = Math.max(height, Math.max(segment.minHeight(-1), segment.prefHeight(-1)));
        }
        return topInset + height + bottomInset;
    }

    @Override
    protected double computeMaxWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected double computeMaxHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        return computePrefHeight(width, topInset, rightInset, bottomInset, leftInset);
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
        this.x = x;
        this.y = y;
        var segments = getSkinnable().getSegments();
        segmentWidth = segments.isEmpty() ? 0 : width / segments.size();
        segmentHeight = height;
        for (int i = 0; i < segments.size(); i++) {
            double left = snapPositionX(x + i * segmentWidth);
            double right = snapPositionX(x + (i + 1) * segmentWidth);
            segments.get(i).resizeRelocate(left, y, right - left, height);
            // placing the check needs the position of the label
            segments.get(i).layout();
        }
        for (int i = 0; i < separators.size(); i++) {
            Region separator = separators.get(i);
            double separatorWidth = snapSizeX(separator.prefWidth(-1));
            double separatorHeight = snapSizeY(Math.min(height, separator.prefHeight(-1)));
            separator.resizeRelocate(snapPositionX(x + (i + 1) * segmentWidth - separatorWidth / 2),
                    snapPositionY(y + (height - separatorHeight) / 2), separatorWidth, separatorHeight);
        }
        placeIndicator(position.get());
        placeCheck();
    }

    // As in SegmentedButton in Compose, which shows the check as soon as it is selected. The check grows from the lower
    // left corner and fades in while the label moves aside. The segment that lost the check hides it at once, and the
    // label moves back. If a segment has an icon, the check fades in at the same place without growing, and the icon of
    // the segment that lost the check fades back in.
    private void moveCheck(int index) {
        uncheckedShift.set(checkedShift.get());
        uncheckedFade.set(1 - checkFade.get());
        unchecked = checked;
        checked = index;
        if (getCheckRoom() == 0) {
            checkedShift.set(1);
            uncheckedShift.set(0);
            checkFade.set(1);
            uncheckedFade.set(1);
            return;
        }
        checkedShift.set(0);
        checkFade.set(0);
        checkedShift.animateTo(1);
        uncheckedShift.animateTo(0);
        checkFade.animateTo(1);
        uncheckedFade.animateTo(1);
        placeCheck();
    }

    private void placeCheck() {
        var segments = getSkinnable().getSegments();
        double room = getCheckRoom();
        if (isMultiple()) {
            placeChecks(room);
            return;
        }
        for (int i = 0; i < segments.size(); i++) {
            var segment = segments.get(i);
            double shift = i == checked ? checkedShift.get() : i == unchecked ? uncheckedShift.get() : 0;
            var label = findLabel(segment);
            if (label != null) {
                label.setTranslateX((hasRoomForCheck(segment) ? getCheckRoom(segment) : 0) / 2 * shift);
            }
            var graphic = getShownIcon(segment);
            if (graphic != null) {
                graphic.setOpacity(room == 0 || isIconOnly(segment) ? 1 : i == checked ? 1 - checkFade.get() : i == unchecked ? uncheckedFade.get() : 1);
            }
        }
        var segment = checked >= 0 && checked < segments.size() ? segments.get(checked) : null;
        var graphic = segment != null ? getShownIcon(segment) : null;
        var label = segment != null ? findLabel(segment) : null;
        check.setVisible(room > 0 && !isIconOnly(segment) && (graphic != null || label != null && hasRoomForCheck(segment)));
        if (!check.isVisible()) {
            return;
        }
        double scale = graphic != null ? 1 : checkedShift.get();
        if (graphic != null) {
            placeOver(check, segment, graphic);
        } else {
            placeBefore(check, segment, label, room);
        }
        checkScale.setPivotY(check.getHeight());
        checkScale.setX(scale);
        checkScale.setY(scale);
        check.setOpacity(checkFade.get());
    }

    // with multiple selection there is a check before each selected label, which appears and disappears at once
    private void placeChecks(double room) {
        var segments = getSkinnable().getSegments();
        check.setVisible(false);
        for (int i = 0; i < segments.size() && i < checks.size(); i++) {
            var segment = segments.get(i);
            var label = findLabel(segment);
            var graphic = getShownIcon(segment);
            boolean shown = room > 0 && !isIconOnly(segment) && (graphic != null || label != null && hasRoomForCheck(segment)) && segment.isSelected();
            if (label != null) {
                label.setTranslateX(shown ? getCheckRoom(segment) / 2 : 0);
            }
            if (graphic != null) {
                graphic.setOpacity(shown ? 0 : 1);
            }
            checks.get(i).setVisible(shown);
            if (shown && graphic != null) {
                placeOver(checks.get(i), segment, graphic);
            } else if (shown) {
                placeBefore(checks.get(i), segment, label, room);
            }
        }
    }

    // the check stays where the room for it starts, even while the label still moves
    private void placeBefore(Region mark, ToggleButton segment, Node label, double room) {
        double size = snapSizeX(mark.prefWidth(-1));
        mark.resize(size, size);
        mark.relocate(segment.getLayoutX() + label.getLayoutX() + label.getLayoutBounds().getMinX() - room / 2,
                segment.getLayoutY() + (segment.getHeight() - size) / 2);
    }

    // in the middle of the icon of the segment
    private void placeOver(Region mark, ToggleButton segment, Node graphic) {
        double size = snapSizeX(mark.prefWidth(-1));
        var bounds = graphic.getBoundsInParent();
        mark.resize(size, size);
        mark.relocate(segment.getLayoutX() + bounds.getCenterX() - size / 2, segment.getLayoutY() + bounds.getCenterY() - size / 2);
    }

    // an icon without text acts as the label, so the check does not replace it
    private static boolean isIconOnly(ToggleButton segment) {
        if (segment == null || segment.getGraphic() == null) {
            return false;
        }
        var text = segment.getText();
        return text == null || text.isEmpty() || segment.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY;
    }

    // the icon of the segment, or null if the skin of the segment does not show it
    private static Node getShownIcon(ToggleButton segment) {
        var graphic = segment.getGraphic();
        return graphic != null && graphic.getParent() == segment ? graphic : null;
    }

    // The text of the segment. The theme may replace the skin of the segment, so the text is looked up again if it is
    // outdated.
    private Node findLabel(ToggleButton segment) {
        var label = labels.get(segment);
        if (label == null || label.getParent() != segment) {
            label = segment.lookup(".text");
            if (label != null) {
                labels.put(segment, label);
            }
        }
        return label;
    }

    private static void resetLabelAndIcon(ToggleButton segment) {
        var label = segment.lookup(".text");
        if (label != null) {
            label.setTranslateX(0);
        }
        if (segment.getGraphic() != null) {
            segment.getGraphic().setOpacity(1);
        }
    }

    // Whether the check and the whole label fit inside the padding of the segment. Otherwise only the label shows. The
    // tolerance is one device pixel, because the widest segment of an unstretched control has exactly this width, but
    // the snapped sizes are added up differently.
    private boolean hasRoomForCheck(ToggleButton segment) {
        return snapSizeX(segment.prefWidth(-1)) + getCheckRoom(segment) <= segment.getWidth() + snapSizeX(0.01);
    }

    // the room for the check in a segment, or 0 if the check replaces an icon
    private double getCheckRoom(ToggleButton segment) {
        return segment.getGraphic() != null && segment.getContentDisplay() != ContentDisplay.TEXT_ONLY ? 0 : getCheckRoom();
    }

    // The size of the check and the gap before the label. Every segment reserves this room with the Compose schemes. It
    // is 0 with the Views scheme, as in MaterialButtonToggleGroup, and if the check is turned off.
    private double getCheckRoom() {
        var segments = getSkinnable().getSegments();
        if (!getMotion().isAndroid() || getMotionScheme() == MobileTheme.AndroidMotion.VIEWS || !checkShown.get()
                || segments.isEmpty()) {
            return 0;
        }
        return snapSizeX(check.prefWidth(-1)) + segments.get(0).getGraphicTextGap();
    }

    // at a fractional segment index while it moves
    private void placeIndicator(double index) {
        indicator.setVisible(!isMultiple() && getSkinnable().getSelectedIndex() >= 0);
        double left = snapPositionX(x + index * segmentWidth);
        double right = snapPositionX(x + (index + 1) * segmentWidth);
        indicator.resizeRelocate(left, y, right - left, segmentHeight);
    }

    private void onMousePressed(MouseEvent event) {
        tapped = true;
        grab = null;
        // a drag selects a single segment, so with multiple selection there are only taps
        if (getMotion().isIos() && !isMultiple() && event.getButton() == MouseButton.PRIMARY
                && !getSkinnable().getSegments().isEmpty()) {
            grab = new Point2D(event.getSceneX(), event.getSceneY());
        }
    }

    private void onMouseDragged(MouseEvent event) {
        if (!dragging) {
            if (grab == null) {
                return;
            }
            double dx = Math.abs(event.getSceneX() - grab.getX());
            double dy = Math.abs(event.getSceneY() - grab.getY());
            if (Math.max(dx, dy) <= Gestures.TOUCH_SLOP) {
                return;
            }
            if (dx <= dy) {
                // a vertical drag scrolls the page
                grab = null;
                return;
            }
            // The cancel event makes a scroller around the control forget the press. The pressed segment gets released
            // without firing.
            var pressed = getSkinnable().getSegments().get(findSegmentAt(grab.getX(), grab.getY()));
            Event.fireEvent(event.getTarget(), new Event(Gestures.CANCELED));
            pressed.disarm();
            dragging = true;
            // as in UISegmentedControl, the indicator only follows a finger that went down on it
            following = pressed.isSelected();
            under = following ? getSkinnable().getSelectedIndex() : -1;
        }
        event.consume();
        int index = findSegmentAt(event);
        if (index != under) {
            under = index;
            if (following && isReduced() && getMotion().isIos()) {
                // no slide, as after a tap under Reduce Motion (not measured for a drag)
                position.set(index);
            } else if (following) {
                position.animateTo(index, Motion.SEGMENT_TAP);
            } else {
                armOnly(index);
            }
        }
    }

    // selects the segment where the finger lifts, which may be the segment where it started
    private void onMouseReleased(MouseEvent event) {
        grab = null;
        if (!dragging) {
            return;
        }
        dragging = false;
        event.consume();
        int index = findSegmentAt(event);
        if (!following) {
            armOnly(-1);
        }
        if (index == getSkinnable().getSelectedIndex()) {
            position.animateTo(index, Motion.SEGMENT_TAP);
        } else if (getSkinnable().getSegments().get(index).isDisabled()) {
            // A disabled segment is never picked. The indicator goes back to the selected one.
            if (following) {
                position.animateTo(getSkinnable().getSelectedIndex(), Motion.SEGMENT_TAP);
            }
        } else if (getSkinnable().selectedIndexProperty().isBound()) {
            getSkinnable().getSegments().get(index).fire();
        } else {
            tapped = true;
            getSkinnable().setSelectedIndex(index);
        }
        tapped = false;
    }

    private void onCanceled() {
        tapped = false;
        grab = null;
        if (dragging) {
            dragging = false;
            if (!following) {
                armOnly(-1);
            }
            position.animateTo(Math.max(0, getSkinnable().getSelectedIndex()));
        }
    }

    // Makes the segment under a finger that came from another segment look pressed. A disabled segment does not change,
    // and -1 means none. The skin handles the release, so an armed segment does not fire.
    private void armOnly(int index) {
        var segments = getSkinnable().getSegments();
        for (int i = 0; i < segments.size(); i++) {
            if (i == index && !segments.get(i).isDisabled()) {
                segments.get(i).arm();
            } else {
                segments.get(i).disarm();
            }
        }
    }

    private int findSegmentAt(MouseEvent event) {
        return findSegmentAt(event.getSceneX(), event.getSceneY());
    }

    private int findSegmentAt(double sceneX, double sceneY) {
        int count = getSkinnable().getSegments().size();
        double local = getSkinnable().sceneToLocal(sceneX, sceneY).getX();
        int index = segmentWidth > 0 ? (int) Math.floor((local - x) / segmentWidth) : 0;
        return Math.max(0, Math.min(count - 1, index));
    }

    private void rebuild() {
        var segments = getSkinnable().getSegments();
        labels.clear();
        separators.clear();
        checks.clear();
        for (int i = 1; i < segments.size(); i++) {
            var separator = new Region();
            separator.getStyleClass().add("separator");
            separators.add(separator);
        }
        for (int i = 0; isMultiple() && i < segments.size(); i++) {
            var mark = (Region) Icons.CHECK.create();
            mark.getStyleClass().add("check");
            mark.setMouseTransparent(true);
            mark.setVisible(false);
            checks.add(mark);
        }
        var children = new ArrayList<Node>();
        children.add(indicator);
        children.addAll(separators);
        children.addAll(segments);
        children.add(check);
        children.addAll(checks);
        getChildren().setAll(children);
        for (int i = 0; i < segments.size(); i++) {
            segments.get(i).pseudoClassStateChanged(FIRST, i == 0);
            segments.get(i).pseudoClassStateChanged(LAST, i == segments.size() - 1);
            segments.get(i).selectedProperty().removeListener(onSegmentSelected);
            segments.get(i).selectedProperty().addListener(onSegmentSelected);
            segments.get(i).disabledProperty().removeListener(onSegmentDisabled);
            segments.get(i).disabledProperty().addListener(onSegmentDisabled);
        }
        updateStates(getSkinnable().getSelectedIndex());
        position.set(Math.max(0, getSkinnable().getSelectedIndex()));
        cleared = getSkinnable().getSelectedIndex() < 0;
        checked = isMultiple() ? -1 : getSkinnable().getSelectedIndex();
        unchecked = -1;
        checkedShift.set(1);
        checkFade.set(1);
        uncheckedFade.set(1);
        updateDimmed();
    }

    // Marks the disabled segments of an enabled control and the checks on them. A disabled control dims as a whole, and
    // so does a control with only disabled segments.
    private void updateDimmed() {
        var segments = getSkinnable().getSegments();
        boolean enabled = !getSkinnable().isDisabled();
        boolean anyDimmed = false;
        boolean allDimmed = !segments.isEmpty();
        for (int i = 0; i < segments.size(); i++) {
            boolean dimmed = enabled && segments.get(i).isDisabled();
            anyDimmed |= dimmed;
            allDimmed &= dimmed;
            segments.get(i).pseudoClassStateChanged(DIMMED, dimmed);
            if (i < checks.size()) {
                checks.get(i).pseudoClassStateChanged(DIMMED, dimmed);
            }
        }
        getSkinnable().pseudoClassStateChanged(HAS_DIMMED, anyDimmed && !allDimmed);
        getSkinnable().pseudoClassStateChanged(DIMMED, allDimmed);
        check.pseudoClassStateChanged(DIMMED, enabled && checked >= 0 && checked < segments.size() && segments.get(checked).isDisabled());
    }

    private void updateStates(int index) {
        var segments = getSkinnable().getSegments();
        int last = segments.size() - 1;
        indicator.pseudoClassStateChanged(FIRST, index == 0);
        indicator.pseudoClassStateChanged(LAST, index == last);
        // after a removal there are fewer segments than separators until the rebuild
        for (int i = 0; i < Math.min(separators.size(), last); i++) {
            separators.get(i).pseudoClassStateChanged(BESIDE_SELECTED, segments.get(i).isSelected() || segments.get(i + 1).isSelected());
        }
    }

    private boolean isMultiple() {
        return getSkinnable().getSelectionMode() == SelectionMode.MULTIPLE;
    }

    private final Region indicator = new Region();
    private final List<Region> separators = new ArrayList<>();
    private final AnimatedValue position = createAnimatedValue(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, PRECISION, this::placeIndicator);
    // fades the indicator in at a new segment, instead of the slide under reduced motion on iOS
    private final FadeTransition dissolve = new FadeTransition(Motion.SEGMENT_DISSOLVE, indicator);
    private final Region check = (Region) Icons.CHECK.create();
    private final Scale checkScale = new Scale(1, 1);
    // one for each segment with multiple selection
    private final List<Region> checks = new ArrayList<>();
    private final StyleableBooleanProperty checkShown = new SimpleStyleableBooleanProperty(CHECK, this, "checkShown", true) {
        @Override
        protected void invalidated() {
            getSkinnable().requestLayout();
        }
    };
    // FastSpatial moves the labels and grows the check. DefaultEffects fades the check.
    private final AnimatedValue checkedShift = createAnimatedValue(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, Motion.Token.FAST_SPATIAL,
            PRECISION, shift -> placeCheck());
    private final AnimatedValue uncheckedShift = createAnimatedValue(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, Motion.Token.FAST_SPATIAL,
            PRECISION, shift -> placeCheck());
    private final AnimatedValue checkFade = createAnimatedValue(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, Motion.Token.DEFAULT_EFFECTS,
            PRECISION, opacity -> placeCheck());
    // fades the icon back in on the segment that lost the check
    private final AnimatedValue uncheckedFade = createAnimatedValue(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, Motion.Token.DEFAULT_EFFECTS,
            PRECISION, opacity -> placeCheck());
    // the text node of each segment
    private final Map<ToggleButton, Node> labels = new HashMap<>();
    private int checked = -1;
    private int unchecked = -1;
    private final EventHandler<MouseEvent> onPressed = this::onMousePressed;
    private final EventHandler<MouseEvent> onDragged = this::onMouseDragged;
    private final EventHandler<MouseEvent> onReleased = this::onMouseReleased;
    private final EventHandler<MouseEvent> onReleaseHandled = event -> tapped = false;
    private final EventHandler<Event> onCanceled = event -> onCanceled();
    private final ChangeListener<Boolean> onSegmentSelected = (obs, old, selected) -> {
        updateStates(getSkinnable().getSelectedIndex());
        if (isMultiple()) {
            placeCheck();
        }
    };
    private final ChangeListener<Boolean> onSegmentDisabled = (obs, old, disabled) -> updateDimmed();
    private boolean tapped;
    // whether the selection was cleared, so the next one places the indicator without motion
    private boolean cleared;
    // where a press went down on iOS, until it drags or lifts
    private Point2D grab;
    private boolean dragging;
    // whether the drag takes the indicator along, as a drag from the selected segment does
    private boolean following;
    // the segment under a dragging finger
    private int under;
    private double x;
    private double y;
    private double segmentWidth;
    private double segmentHeight;

    // of the index, about 0.1 px of a 100 px segment
    private static final double PRECISION = 0.001;
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private static final PseudoClass BESIDE_SELECTED = PseudoClass.getPseudoClass("beside-selected");
    private static final PseudoClass DIMMED = PseudoClass.getPseudoClass("dimmed");
    private static final PseudoClass HAS_DIMMED = PseudoClass.getPseudoClass("has-dimmed");
    private static final CssMetaData<SegmentedControl, Boolean> CHECK = Css.createBoolean("-mobile-segment-checkmark", true,
            control -> control.getSkin() instanceof SegmentedControlSkin skin ? skin.checkShown : null);
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA = Css.merge(MotionSkin.getClassCssMetaData(),
            CHECK);

}

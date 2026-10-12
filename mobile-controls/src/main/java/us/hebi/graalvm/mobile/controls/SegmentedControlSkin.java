package us.hebi.graalvm.mobile.controls;

import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.List;

/**
 * The segments side by side at equal widths over an indicator ("indicator") under the selected one,
 * with a separator ("separator") between two segments. The indicator springs to a new selection on
 * iOS, UISegmentedControl's softer spring after a tap, and jumps on Android as Material's segmented
 * buttons do. The indicator has :first and :last at the ends, a separator :beside-selected next to
 * the selection, so a theme can round the ends or hide the separators by CSS alone.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Reachable(condition = SegmentedControl.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class SegmentedControlSkin extends MotionSkin<SegmentedControl> {

    public SegmentedControlSkin(SegmentedControl control) {
        super(control);
        indicator.getStyleClass().add("indicator");
        rebuild();
        registerListChangeListener(control.getSegments(), change -> rebuild());
        registerChangeListener(control.getToggleGroup().selectedToggleProperty(), obs -> {
            int index = control.getSelectedIndex();
            updateStates(index);
            if (index >= 0) {
                position.animateTo(index, tapped ? Motion.SEGMENT_TAP : Motion.SEGMENT);
                tapped = false;
            }
        });
        control.addEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        control.addEventFilter(Gestures.CANCELED, onCanceled);
    }

    @Override
    public void dispose() {
        getSkinnable().removeEventFilter(MouseEvent.MOUSE_PRESSED, onPressed);
        getSkinnable().removeEventHandler(MouseEvent.MOUSE_RELEASED, onReleased);
        getSkinnable().removeEventFilter(Gestures.CANCELED, onCanceled);
        super.dispose();
    }

    @Override
    protected double computeMinWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, segment.minWidth(-1));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    @Override
    protected double computePrefWidth(double height, double topInset, double rightInset, double bottomInset, double leftInset) {
        double width = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            width = Math.max(width, segment.prefWidth(-1));
        }
        return leftInset + width * getSkinnable().getSegments().size() + rightInset;
    }

    @Override
    protected double computePrefHeight(double width, double topInset, double rightInset, double bottomInset, double leftInset) {
        double height = 0;
        for (ToggleButton segment : getSkinnable().getSegments()) {
            height = Math.max(height, segment.prefHeight(-1));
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
        }
        for (int i = 0; i < separators.size(); i++) {
            Region separator = separators.get(i);
            double separatorWidth = snapSizeX(separator.prefWidth(-1));
            double separatorHeight = snapSizeY(Math.min(height, separator.prefHeight(-1)));
            separator.resizeRelocate(snapPositionX(x + (i + 1) * segmentWidth - separatorWidth / 2),
                    snapPositionY(y + (height - separatorHeight) / 2), separatorWidth, separatorHeight);
        }
        placeIndicator(position.get());
    }

    // at a fractional segment index while it moves
    private void placeIndicator(double index) {
        indicator.setVisible(getSkinnable().getSelectedIndex() >= 0);
        double left = snapPositionX(x + index * segmentWidth);
        double right = snapPositionX(x + (index + 1) * segmentWidth);
        indicator.resizeRelocate(left, y, right - left, segmentHeight);
    }

    private void rebuild() {
        var segments = getSkinnable().getSegments();
        separators.clear();
        for (int i = 1; i < segments.size(); i++) {
            var separator = new Region();
            separator.getStyleClass().add("separator");
            separators.add(separator);
        }
        var children = new ArrayList<Node>();
        children.add(indicator);
        children.addAll(separators);
        children.addAll(segments);
        getChildren().setAll(children);
        updateStates(getSkinnable().getSelectedIndex());
        position.set(Math.max(0, getSkinnable().getSelectedIndex()));
    }

    private void updateStates(int index) {
        int last = getSkinnable().getSegments().size() - 1;
        indicator.pseudoClassStateChanged(FIRST, index == 0);
        indicator.pseudoClassStateChanged(LAST, index == last);
        for (int i = 0; i < separators.size(); i++) {
            separators.get(i).pseudoClassStateChanged(BESIDE_SELECTED, index >= 0 && (i == index - 1 || i == index));
        }
    }

    private final Region indicator = new Region();
    private final List<Region> separators = new ArrayList<>();
    private final Value position = value(Motion.SEGMENT, Duration.ZERO, Motion.STANDARD, PRECISION, this::placeIndicator);
    private final EventHandler<MouseEvent> onPressed = event -> tapped = true;
    private final EventHandler<MouseEvent> onReleased = event -> tapped = false;
    private final EventHandler<Event> onCanceled = event -> tapped = false;
    private boolean tapped;
    private double x;
    private double y;
    private double segmentWidth;
    private double segmentHeight;

    // of the index, about 0.1 px of a 100 px segment
    private static final double PRECISION = 0.001;
    private static final PseudoClass FIRST = PseudoClass.getPseudoClass("first");
    private static final PseudoClass LAST = PseudoClass.getPseudoClass("last");
    private static final PseudoClass BESIDE_SELECTED = PseudoClass.getPseudoClass("beside-selected");

}

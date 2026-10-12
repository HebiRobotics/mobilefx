package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Text;

import java.util.List;

/**
 * The handles at both ends of a selected range while the control has the focus, above the text of a text
 * skin: UIKit's lollipops, a bar over the line with a dot above the start and below the end, or Material's
 * teardrops under both ends (style class "text-handle" with "start" or "end", parts "stem" and "knob").
 * They follow the text as it scrolls and hide with their end out of view. The highlight under the
 * selected text gets the style class "selection-highlight".
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class SelectionHandles {

    /**
     * The handles of the text under the skin's nodes, or null while there is none yet: TextAreaSkin's
     * comes with the skin of its scroll pane
     */
    static SelectionHandles find(TextInputControl control, List<Node> skinNodes, ObservableValue<Motion.Style> motion) {
        Text text = findText(skinNodes);
        return text == null ? null : new SelectionHandles(control, skinNodes, text, motion);
    }

    private SelectionHandles(TextInputControl control, List<Node> skinNodes, Text text, ObservableValue<Motion.Style> motion) {
        this.control = control;
        this.skinNodes = skinNodes;
        this.text = text;
        this.motion = motion;
        this.displayed = Caret.displayCaret(control);
        highlight = highlight(text, control);
        if (highlight != null) {
            highlight.getStyleClass().add("selection-highlight");
        }
        skinNodes.addAll(List.of(start.pane, end.pane));
        control.selectionProperty().addListener(update);
        control.focusedProperty().addListener(update);
        control.disabledProperty().addListener(update);
        text.layoutBoundsProperty().addListener(update);
        text.localToSceneTransformProperty().addListener(update);
        motion.addListener(update);
        if (displayed != null) {
            displayed.addListener(update);
        }
        layout();
    }

    void dispose() {
        control.selectionProperty().removeListener(update);
        control.focusedProperty().removeListener(update);
        control.disabledProperty().removeListener(update);
        text.layoutBoundsProperty().removeListener(update);
        text.localToSceneTransformProperty().removeListener(update);
        motion.removeListener(update);
        if (displayed != null) {
            displayed.removeListener(update);
        }
        skinNodes.removeAll(List.of(start.pane, end.pane));
        if (highlight != null) {
            highlight.getStyleClass().remove("selection-highlight");
        }
    }

    void layout() {
        var selection = control.getSelection();
        boolean shown = control.isFocused() && selection.getLength() > 0 && !control.isDisabled()
                && (displayed == null || displayed.get());
        boolean material = motion.getValue() == Motion.Style.ANDROID;
        // the leading edge of the first character and the trailing edge of the last, on their lines
        start.place(shown ? text.caretShape(selection.getStart(), true) : null, material);
        end.place(shown ? text.caretShape(selection.getEnd() - 1, false) : null, material);
    }

    private final class Handle {

        Handle(String styleClass) {
            pane.getStyleClass().addAll("text-handle", styleClass);
            stem.getStyleClass().add("stem");
            knob.getStyleClass().add("knob");
            stem.setManaged(false);
            knob.setManaged(false);
            pane.getChildren().addAll(stem, knob);
            pane.setManaged(false);
            pane.setMouseTransparent(true);
            pane.setVisible(false);
            isStart = styleClass.equals("start");
        }

        void place(PathElement[] caret, boolean material) {
            if (caret == null || caret.length < 2 || !(caret[0] instanceof MoveTo top) || !(caret[1] instanceof LineTo bottom)
                    || !inView(top.getX(), (top.getY() + bottom.getY()) / 2)) {
                pane.setVisible(false);
                return;
            }
            Point2D from = control.sceneToLocal(text.localToScene(top.getX(), top.getY()));
            Point2D to = control.sceneToLocal(text.localToScene(bottom.getX(), bottom.getY()));
            double lineHeight = to.getY() - from.getY();
            double stemWidth = Skins.width(stem);
            double knobWidth = Skins.width(knob);
            double knobHeight = Skins.height(knob);
            stem.resizeRelocate(-stemWidth / 2, 0, stemWidth, lineHeight);
            // UIKit's dot on the end of its bar, Material's drop under the line with its point on the end
            double knobX = material ? (isStart ? -knobWidth : 0) : -knobWidth / 2;
            double knobY = isStart && !material ? -knobHeight : lineHeight;
            knob.resizeRelocate(knobX, knobY, knobWidth, knobHeight);
            pane.relocate(from.getX(), from.getY());
            pane.setVisible(true);
        }

        final Pane pane = new Pane();
        final Region stem = new Region();
        final Region knob = new Region();
        final boolean isStart;

    }

    // inside every clip between the text and the control: TextFieldSkin's text group, TextAreaSkin's viewport
    private boolean inView(double x, double y) {
        Point2D point = new Point2D(x, y);
        for (Node node = text; node != null && node != control; node = node.getParent()) {
            var clip = node.getClip();
            if (clip != null) {
                var bounds = clip.getBoundsInParent();
                if (point.getX() < bounds.getMinX() - SLOP || point.getX() > bounds.getMaxX() + SLOP
                        || point.getY() < bounds.getMinY() || point.getY() > bounds.getMaxY()) {
                    return false;
                }
            }
            point = node.localToParent(point);
        }
        return true;
    }

    // the text, the only Text whose selection fill TextFieldSkin and TextAreaSkin bind
    private static Text findText(List<Node> nodes) {
        for (Node node : nodes) {
            if (node instanceof Text text && text.selectionFillProperty().isBound()) {
                return text;
            }
            if (node instanceof Parent parent) {
                var found = findText(parent.getChildrenUnmodifiable());
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // drawn right before the text: TextFieldSkin's path next to it, TextAreaSkin's group of paths next to its parent
    private static Node highlight(Text text, TextInputControl control) {
        for (Node node = text; node.getParent() != null && node.getParent() != control; node = node.getParent()) {
            var siblings = node.getParent().getChildrenUnmodifiable();
            int index = siblings.indexOf(node);
            if (index > 0) {
                return siblings.get(index - 1);
            }
        }
        return null;
    }

    private final TextInputControl control;
    private final List<Node> skinNodes;
    private final Text text;
    private final ObservableValue<Motion.Style> motion;
    private final ObservableBooleanValue displayed;
    private final Node highlight;
    private final Handle start = new Handle("start");
    private final Handle end = new Handle("end");
    private final InvalidationListener update = obs -> layout();

    // the caret at the end of a field's text sits on the edge of its clip
    private static final double SLOP = 1;

}

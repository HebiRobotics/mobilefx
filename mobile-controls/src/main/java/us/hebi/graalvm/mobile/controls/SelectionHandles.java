package us.hebi.graalvm.mobile.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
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

import java.util.ArrayList;
import java.util.List;

/**
 * The handles at both ends of a selected range while the control has the focus, above the text of a text
 * skin: UIKit's lollipops, a bar over the line with a dot above the start and below the end, or Material's
 * teardrops under both ends (style class "text-handle" with "start" or "end", parts "stem" and "knob"), and
 * Material's insertion handle, a drop under the caret ("insertion"), while {@link TextTouch} shows it. A
 * finger takes them by their "target", a touch-sized area around the knob, which the theme moves along the
 * stem. They follow the text as it scrolls and hide with their end out of view. The highlight under the
 * selected text gets the style class "selection-highlight".
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class SelectionHandles {

    enum Kind {START, END, INSERTION}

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
        this.moving = moving(text, control);
        highlight = highlight(text, control);
        if (highlight != null) {
            highlight.getStyleClass().add("selection-highlight");
        }
        skinNodes.addAll(List.of(start.pane, end.pane, insertion.pane));
        control.selectionProperty().addListener(update);
        control.caretPositionProperty().addListener(update);
        control.focusedProperty().addListener(update);
        control.disabledProperty().addListener(update);
        control.editableProperty().addListener(update);
        text.layoutBoundsProperty().addListener(update);
        for (Node node : moving) {
            node.layoutXProperty().addListener(update);
            node.layoutYProperty().addListener(update);
        }
        motion.addListener(update);
        if (displayed != null) {
            displayed.addListener(update);
        }
        layout();
    }

    void dispose() {
        control.selectionProperty().removeListener(update);
        control.caretPositionProperty().removeListener(update);
        control.focusedProperty().removeListener(update);
        control.disabledProperty().removeListener(update);
        control.editableProperty().removeListener(update);
        text.layoutBoundsProperty().removeListener(update);
        for (Node node : moving) {
            node.layoutXProperty().removeListener(update);
            node.layoutYProperty().removeListener(update);
        }
        motion.removeListener(update);
        if (displayed != null) {
            displayed.removeListener(update);
        }
        skinNodes.removeAll(List.of(start.pane, end.pane, insertion.pane));
        if (highlight != null) {
            highlight.getStyleClass().remove("selection-highlight");
        }
    }

    void layout() {
        var selection = control.getSelection();
        boolean shown = control.isFocused() && !control.isDisabled() && (displayed == null || displayed.get());
        boolean ranged = shown && selection.getLength() > 0;
        boolean material = motion.getValue() == Motion.Style.ANDROID;
        // the leading edge of the first character and the trailing edge of the last, on their lines
        start.place(ranged ? text.caretShape(selection.getStart(), true) : null, material);
        end.place(ranged ? text.caretShape(selection.getEnd() - 1, false) : null, material);
        // no caret to move in a text that cannot be typed, e.g. a spinner's value
        insertion.place(shown && material && insertionShown && control.isEditable() && selection.getLength() == 0
                ? caretShape(control.getCaretPosition()) : null, material);
    }

    /**
     * Material's drop under the caret, shown while the selection is empty
     */
    void setInsertionShown(boolean value) {
        if (insertionShown != value) {
            insertionShown = value;
            layout();
        }
    }

    boolean isInsertionShown() {
        return insertionShown;
    }

    /**
     * The handle whose target a press picked, the one with its knob nearest to the finger where two overlap
     *
     * @param local the finger in the control's coordinates
     */
    Kind handleAt(Node picked, Point2D local) {
        var handles = List.of(start, end, insertion);
        if (handles.stream().noneMatch(handle -> isWithin(picked, handle.pane))) {
            return null;
        }
        Handle nearest = null;
        for (Handle handle : handles) {
            // the scene picks only the topmost of the targets over the finger
            if (handle.pane.isVisible() && (isWithin(picked, handle.pane) || handle.isOnTarget(local))
                    && (nearest == null || handle.knobCenter().distance(local) < nearest.knobCenter().distance(local))) {
                nearest = handle;
            }
        }
        return nearest == null ? null : nearest.kind;
    }

    /**
     * Whether the finger is on the insertion handle's line of text, over which its target reaches from the knob below
     *
     * @param local the finger in the control's coordinates
     */
    boolean isOnInsertionLine(Point2D local) {
        return local.getY() < insertion.pane.getLayoutY() + insertion.lineHeight;
    }

    /**
     * The middle of the line at the handle's end, in the control's coordinates
     */
    Point2D point(Kind kind) {
        Handle handle = kind == Kind.START ? start : kind == Kind.END ? end : insertion;
        return new Point2D(handle.pane.getLayoutX(), handle.pane.getLayoutY() + handle.lineHeight / 2);
    }

    /**
     * The selection's ends or the caret with the handles on them, in the control's coordinates, for a menu
     * above or below them, or null with none of them in view
     */
    Bounds anchor() {
        var selection = control.getSelection();
        Bounds bounds = selection.getLength() > 0
                ? union(lineBounds(text.caretShape(selection.getStart(), true)), lineBounds(text.caretShape(selection.getEnd() - 1, false)))
                : lineBounds(caretShape(control.getCaretPosition()));
        for (Handle handle : List.of(start, end, insertion)) {
            if (handle.pane.isVisible()) {
                bounds = union(bounds, handle.pane.getBoundsInParent());
            }
        }
        return bounds;
    }

    private final class Handle {

        Handle(Kind kind, String styleClass) {
            this.kind = kind;
            pane.getStyleClass().addAll("text-handle", styleClass);
            stem.getStyleClass().add("stem");
            knob.getStyleClass().add("knob");
            target.getStyleClass().add("target");
            for (Region part : List.of(stem, knob, target)) {
                part.setManaged(false);
            }
            stem.setMouseTransparent(true);
            knob.setMouseTransparent(true);
            pane.setPickOnBounds(false);
            // the edge swipe back leaves a handle to the finger
            Drag.mark(target);
            pane.getChildren().addAll(stem, knob, target);
            pane.setManaged(false);
            pane.setVisible(false);
        }

        void place(PathElement[] caret, boolean material) {
            Bounds line = lineBounds(caret);
            if (line == null) {
                pane.setVisible(false);
                return;
            }
            lineHeight = line.getHeight();
            double stemWidth = Skins.width(stem);
            double knobWidth = Skins.width(knob);
            double knobHeight = Skins.height(knob);
            stem.resizeRelocate(-stemWidth / 2, 0, stemWidth, kind == Kind.INSERTION ? 0 : lineHeight);
            // UIKit's dot on the end of its bar, Material's drop under the line with its point on the end, the
            // insertion handle's turned up to the caret
            double knobX = kind == Kind.INSERTION || !material ? -knobWidth / 2 : kind == Kind.START ? -knobWidth : 0;
            double knobY = kind == Kind.INSERTION ? lineHeight + (Math.sqrt(2) - 1) * knobHeight / 2
                    : kind == Kind.START && !material ? -knobHeight : lineHeight;
            knob.resizeRelocate(knobX, knobY, knobWidth, knobHeight);
            double targetWidth = Skins.width(target);
            double targetHeight = Skins.height(target);
            target.resizeRelocate(knobX + (knobWidth - targetWidth) / 2, knobY + (knobHeight - targetHeight) / 2, targetWidth, targetHeight);
            pane.relocate(line.getMinX(), line.getMinY());
            pane.setVisible(true);
        }

        Point2D knobCenter() {
            var knobBounds = knob.getBoundsInParent();
            return new Point2D(pane.getLayoutX() + knobBounds.getCenterX(), pane.getLayoutY() + knobBounds.getCenterY());
        }

        boolean isOnTarget(Point2D local) {
            return target.getBoundsInParent().contains(local.getX() - pane.getLayoutX(), local.getY() - pane.getLayoutY());
        }

        final Kind kind;
        final Pane pane = new Pane();
        final Region stem = new Region();
        final Region knob = new Region();
        final Region target = new Region();
        double lineHeight;

    }

    // the caret at the end of the text is the trailing edge of the last character
    private PathElement[] caretShape(int index) {
        int length = text.getText() == null ? 0 : text.getText().length();
        return index >= length && length > 0 ? text.caretShape(length - 1, false) : text.caretShape(index, true);
    }

    // a line of the caret in the control's coordinates, null while it is out of view
    private Bounds lineBounds(PathElement[] caret) {
        if (caret == null || caret.length < 2 || !(caret[0] instanceof MoveTo top) || !(caret[1] instanceof LineTo bottom)
                || !inView(top.getX(), (top.getY() + bottom.getY()) / 2)) {
            return null;
        }
        Point2D from = control.sceneToLocal(text.localToScene(top.getX(), top.getY()));
        Point2D to = control.sceneToLocal(text.localToScene(bottom.getX(), bottom.getY()));
        return new BoundingBox(from.getX(), from.getY(), 0, to.getY() - from.getY());
    }

    private static Bounds union(Bounds a, Bounds b) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        double minX = Math.min(a.getMinX(), b.getMinX());
        double minY = Math.min(a.getMinY(), b.getMinY());
        return new BoundingBox(minX, minY, Math.max(a.getMaxX(), b.getMaxX()) - minX, Math.max(a.getMaxY(), b.getMaxY()) - minY);
    }

    private static boolean isWithin(Node node, Node parent) {
        for (; node != null; node = node.getParent()) {
            if (node == parent) {
                return true;
            }
        }
        return false;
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

    // the text and its parents inside the control: TextFieldSkin moves the text as it scrolls, ScrollPaneSkin TextAreaSkin's content
    private static List<Node> moving(Text text, TextInputControl control) {
        var nodes = new ArrayList<Node>();
        for (Node node = text; node != null && node != control; node = node.getParent()) {
            nodes.add(node);
        }
        return nodes;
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
    private final List<Node> moving;
    private final Node highlight;
    private final Handle start = new Handle(Kind.START, "start");
    private final Handle end = new Handle(Kind.END, "end");
    private final Handle insertion = new Handle(Kind.INSERTION, "insertion");
    private boolean insertionShown;
    private final InvalidationListener update = obs -> layout();

    // the caret at the end of a field's text sits on the edge of its clip
    private static final double SLOP = 1;

}

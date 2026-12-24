package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * The handles at both ends of the selection, shown while the text control has the focus. The style class is
 * "text-handle" with "start" or "end", and the parts are "stem" and "knob". The highlight behind the selected text has
 * the style class "selection-highlight". The look depends on the platform:
 * <ul>
 * <li>iOS: a bar over the line, with a dot above the start and below the end, like in UIKit</li>
 * <li>Android: teardrops below both ends, like in Material. There is also an insertion handle ("insertion"), which is a
 * drop below the caret. {@link TextTouch} decides when it shows.</li>
 * </ul>
 * A finger grabs the "target" of a handle, which is a touch-sized area around the knob. The theme can move the target
 * along the stem. If the theme sets a maximum size for the knob, the knob grows to that size while it is dragged, like
 * the selection handles on Android. The handles follow the text when it scrolls and hide when their end is out of view.
 * <p>
 * The handles are on the text handle layer of the {@link MobileRoot}, so they can be drawn and touched on top of the
 * neighbors of the control. Native handles are in windows above the app for the same reason. A root has one set of
 * handles ({@link Panes}), which is placed by the focused control. Without a root there are no handles.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class SelectionHandles {

    enum Kind {START, END, INSERTION}

    /**
     * Creates the handles for the text in the nodes of a skin. Returns null if there is no text yet, because the text
     * of TextAreaSkin is only created with the skin of its scroll pane.
     */
    static SelectionHandles create(TextInputControl control, List<Node> skinNodes, ObservableValue<Motion.Style> motion) {
        Text text = findText(skinNodes);
        return text == null ? null : new SelectionHandles(control, text, motion);
    }

    private SelectionHandles(TextInputControl control, Text text, ObservableValue<Motion.Style> motion) {
        this.control = control;
        this.text = text;
        this.motion = motion;
        this.displayed = Caret.findDisplayCaretProperty(control);
        this.moving = getScrolledNodes(text, control);
        highlight = findHighlight(text, control);
        if (highlight != null) {
            highlight.getStyleClass().add("selection-highlight");
        }
        // This also covers a moved caret, because TextInputControl.doSelectRange sets a new range after the caret.
        control.selectionProperty().addListener(update);
        control.focusedProperty().addListener(update);
        control.disabledProperty().addListener(update);
        control.editableProperty().addListener(update);
        control.sceneProperty().addListener(update);
        control.localToSceneTransformProperty().addListener(update);
        // also fires when a text area scrolls its text
        text.localToSceneTransformProperty().addListener(update);
        text.layoutBoundsProperty().addListener(update);
        for (Node node : moving) {
            node.layoutXProperty().addListener(update);
            node.layoutYProperty().addListener(update);
        }
        motion.addListener(update);
        if (displayed != null) {
            displayed.addListener(update);
        }
        // Places the handles after the layout of the text, and takes the panes of the root if necessary. The panes have
        // a second hook (see Panes).
        LayoutHooks.install(text, null, this::placeIfDirty);
    }

    void dispose() {
        control.selectionProperty().removeListener(update);
        control.focusedProperty().removeListener(update);
        control.disabledProperty().removeListener(update);
        control.editableProperty().removeListener(update);
        control.sceneProperty().removeListener(update);
        control.localToSceneTransformProperty().removeListener(update);
        text.localToSceneTransformProperty().removeListener(update);
        text.layoutBoundsProperty().removeListener(update);
        for (Node node : moving) {
            node.layoutXProperty().removeListener(update);
            node.layoutYProperty().removeListener(update);
        }
        motion.removeListener(update);
        if (displayed != null) {
            displayed.removeListener(update);
        }
        setDragged(null);
        for (Handle handle : handles) {
            handle.growth.stop();
        }
        release();
        dirty = false;
        if (highlight != null) {
            highlight.getStyleClass().remove("selection-highlight");
        }
    }

    /**
     * Called after the skin has laid out the text. The handles get placed after the layout.
     */
    void invalidate() {
        dirty = true;
    }

    // Also called before reading the positions of the handles, e.g., by a gesture that has just moved the selection.
    private void placeIfDirty() {
        if (dirty) {
            place();
        }
    }

    private void place() {
        dirty = false;
        var selection = control.getSelection();
        boolean shown = control.getScene() != null && control.isFocused() && !control.isDisabled() && (displayed == null || displayed.get());
        boolean ranged = shown && !held && selection.getLength() > 0;
        boolean material = motion.getValue().isAndroid();
        setRoot(shown ? MobileRoot.of(control) : null);
        // the transforms have to be read, otherwise their properties do not report the next change
        control.getLocalToSceneTransform();
        text.getLocalToSceneTransform();
        Bounds visible = shown ? computeVisibleBox(text) : null;
        // UIKit cuts off a handle at the edge of the scroll view around the field. On Android a handle is a separate
        // window, so it is not cut.
        cut = shown && !material && panes != null ? computeVisibleBox(control) : null;
        // the leading edge of the first character and the trailing edge of the last, on their lines
        start.place(ranged ? toLineBounds(text.caretShape(selection.getStart(), true)) : null, material, visible);
        end.place(ranged ? toLineBounds(text.caretShape(selection.getEnd() - 1, false)) : null, material, visible);
        // a text that can't be edited has no caret to move, such as the value of a spinner
        insertion.place(shown && !held && material && insertionShown && control.isEditable() && selection.getLength() == 0
                ? toLineBounds(getCaretShape(control.getCaretPosition())) : null, material, visible);
    }

    // takes the panes of the root while the handles show, also from another control that still has them
    private void setRoot(MobileRoot root) {
        var to = root == null ? null : root.getTextHandles();
        if (to == panes) {
            return;
        }
        release();
        if (to != null) {
            if (to.owner != null) {
                to.owner.release();
            }
            to.owner = this;
            panes = to;
            start.parts = to.start;
            end.parts = to.end;
            insertion.parts = to.insertion;
            for (Handle handle : handles) {
                MobileRoot.inheritStyle(handle.parts.pane, control);
            }
        }
    }

    // hides the panes and leaves them to the next control that shows handles
    private void release() {
        if (panes == null) {
            return;
        }
        for (Handle handle : handles) {
            handle.parts.pane.setVisible(false);
            handle.parts = null;
        }
        panes.owner = null;
        panes = null;
    }

    /**
     * Whether the handles are on the layer of a root, where a press on a handle does not pass through the control
     */
    boolean isOnLayer() {
        placeIfDirty();
        return panes != null;
    }

    /**
     * Sets the handler for events on the handles while this control shows them, or null for none
     */
    void setOnHandle(EventHandler<Event> handler) {
        onHandle = handler;
    }

    /**
     * Sets whether the insertion handle of Material shows below the caret. It only shows while the selection is empty.
     */
    void setInsertionShown(boolean value) {
        if (insertionShown != value) {
            insertionShown = value;
            place();
        }
    }

    /**
     * Hides the handles while a finger rests on the text. They return when the finger lifts.
     */
    void setHeld(boolean value) {
        if (held != value) {
            held = value;
            place();
        }
    }

    /**
     * Whether the finger is on the text and not on the empty space after or below it. The finger can be up to the touch
     * slop away from the characters on either side of the insertion index.
     *
     * @param local the finger in the coordinates of the control
     * @param index the insertion index under the finger
     */
    boolean isOnText(Point2D local, int index) {
        Bounds line = getLineBounds(index);
        if (line == null) {
            return false;
        }
        // in the middle of a wide character the finger can be farther than the slop from the nearest caret position
        int length = text.getText() == null ? 0 : text.getText().length();
        double minX = line.getMinX();
        double maxX = line.getMinX();
        for (int beside : new int[]{index - 1, index + 1}) {
            Bounds other = beside < 0 || beside > length ? null : getLineBounds(beside);
            if (other != null && other.getMinY() == line.getMinY()) {
                minX = Math.min(minX, other.getMinX());
                maxX = Math.max(maxX, other.getMinX());
            }
        }
        return local.getX() >= minX - Gestures.TOUCH_SLOP && local.getX() <= maxX + Gestures.TOUCH_SLOP
                && local.getY() >= line.getMinY() - Gestures.TOUCH_SLOP && local.getY() <= line.getMaxY() + Gestures.TOUCH_SLOP;
    }

    /**
     * Sets the handle that is being dragged, or null once the finger lifts. If the ends of the selection cross, the
     * same finger continues with the other handle, which then gets the enlarged size immediately.
     */
    void setDragged(Kind kind) {
        Handle handle = kind == null ? null : getHandle(kind);
        if (handle == dragged) {
            return;
        }
        Handle before = dragged;
        dragged = handle;
        if (before != null && handle != null) {
            before.growth.stop();
            handle.grown.set(before.grown.get());
            before.grown.set(0);
        } else if (before != null) {
            before.shrinkKnob();
        }
        if (handle != null) {
            handle.growKnob();
        }
    }

    /**
     * Returns the handle with the target that was pressed. If two targets overlap, this is the handle with the knob
     * nearest to the finger.
     *
     * @param local the finger in the coordinates of the control
     */
    Kind findHandleAt(Node picked, Point2D local) {
        if (panes == null || !isWithin(picked, panes.layer)) {
            return null;
        }
        placeIfDirty();
        Handle nearest = null;
        for (Handle handle : handles) {
            // the scene picks only the topmost of the targets over the finger
            if (handle.isShown() && (isWithin(picked, handle.parts.pane) || handle.isOnTarget(local))
                    && (nearest == null || handle.getKnobCenter().distance(local) < nearest.getKnobCenter().distance(local))) {
                nearest = handle;
            }
        }
        return nearest == null ? null : nearest.kind;
    }

    /**
     * The Text of the skin, which contains the text of the control as displayed
     */
    Text getTextNode() {
        return text;
    }

    /**
     * The line of the caret at the index in the coordinates of the control, or null if there is none
     */
    Bounds getLineBounds(int index) {
        return toLineBounds(getCaretShape(index));
    }

    /**
     * The line at the end of the selection that belongs to the handle, in the coordinates of the control
     */
    Bounds getLineBounds(Kind kind) {
        placeIfDirty();
        Handle handle = getHandle(kind);
        return new BoundingBox(handle.origin.getX(), handle.origin.getY(), 0, handle.lineHeight);
    }

    /**
     * The middle of the line at the end of the selection that belongs to the handle, in the coordinates of the control
     */
    Point2D getLineCenter(Kind kind) {
        placeIfDirty();
        Handle handle = getHandle(kind);
        return handle.origin.add(0, handle.lineHeight / 2);
    }

    /**
     * Whether the finger is on the visible knob or stem of the handle, and not only on the larger target
     *
     * @param local the finger in the coordinates of the control
     */
    boolean isOnDrawn(Kind kind, Point2D local) {
        placeIfDirty();
        Handle handle = getHandle(kind);
        return handle.parts != null && handle.isOnDrawn(local);
    }

    private Handle getHandle(Kind kind) {
        return kind == Kind.START ? start : kind == Kind.END ? end : insertion;
    }

    /**
     * The lines at the ends of the selection or at the caret, in the coordinates of the control. Null if none are in
     * view.
     */
    Bounds getSelectionBounds() {
        var selection = control.getSelection();
        Bounds visible = computeVisibleBox(text);
        if (selection.getLength() > 0 && control instanceof TextArea) {
            // In a text area the lines between the ends count too. The menu of UIKit (iPhone, iOS 27) and
            // FloatingActionMode in AOSP use the visible part of the selection, even if both ends are scrolled out.
            return clipToBox(unite(toLineBounds(text.caretShape(selection.getStart(), true)),
                    toLineBounds(text.caretShape(selection.getEnd() - 1, false))), visible);
        }
        return selection.getLength() > 0
                ? unite(getVisibleSpan(toLineBounds(text.caretShape(selection.getStart(), true)), visible),
                getVisibleSpan(toLineBounds(text.caretShape(selection.getEnd() - 1, false)), visible))
                : getVisibleSpan(toLineBounds(getCaretShape(control.getCaretPosition())), visible);
    }

    /**
     * The bounds of the selection ends or the caret together with the visible handles, in the coordinates of the
     * control. A menu is placed above or below these bounds. Null if none are in view.
     */
    Bounds getMenuBounds() {
        placeIfDirty();
        Bounds bounds = getSelectionBounds();
        for (Handle handle : handles) {
            if (handle.isShown()) {
                bounds = unite(bounds, handle.getBounds());
            }
        }
        return bounds;
    }

    private final class Handle {

        Handle(Kind kind) {
            this.kind = kind;
            grown.addListener(obs -> updateScale());
        }

        void place(Bounds line, boolean material, Bounds visible) {
            if (line == null) {
                if (parts != null) {
                    parts.pane.setVisible(false);
                }
                return;
            }
            origin = new Point2D(line.getMinX(), line.getMinY());
            lineHeight = line.getHeight();
            if (parts == null) {
                return;
            }
            var pane = parts.pane;
            var stem = parts.stem;
            var knob = parts.knob;
            var target = parts.target;
            double stemWidth = Skins.computeWidth(stem);
            double knobWidth = Skins.computeWidth(knob);
            double knobHeight = Skins.computeHeight(knob);
            stem.resizeRelocate(-stemWidth / 2, 0, stemWidth, kind == Kind.INSERTION ? 0 : lineHeight);
            // In UIKit the dot is at the end of the bar. In Material the drop is below the line with the point at the
            // end of the selection. The point of the insertion handle is turned up to the caret.
            double knobX = kind == Kind.INSERTION || !material ? -knobWidth / 2 : kind == Kind.START ? -knobWidth : 0;
            double knobY = kind == Kind.INSERTION ? lineHeight + (Math.sqrt(2) - 1) * knobHeight / 2
                    : kind == Kind.START && !material ? -knobHeight : lineHeight;
            knob.resizeRelocate(knobX, knobY, knobWidth, knobHeight);
            double targetWidth = Skins.computeWidth(target);
            double targetHeight = Skins.computeHeight(target);
            target.resizeRelocate(knobX + (knobWidth - targetWidth) / 2, knobY + (knobHeight - targetHeight) / 2, targetWidth, targetHeight);
            // the layer and the control can have different coordinates
            var layer = panes.layer;
            Point2D onLayer = layer.sceneToLocal(control.localToScene(origin));
            pane.relocate(layer.snapPositionX(onLayer.getX()), layer.snapPositionY(onLayer.getY()));
            var clip = parts.clip;
            if (cut != null) {
                var onPane = pane.sceneToLocal(cut);
                clip.setX(onPane.getMinX());
                clip.setY(onPane.getMinY());
                clip.setWidth(onPane.getWidth());
                clip.setHeight(onPane.getHeight());
            }
            pane.setClip(cut == null ? null : clip);
            // The knob is above or below the line, so the whole handle shows even if only the knob is in view.
            double top = origin.getY() + Math.min(0, knobY);
            double bottom = origin.getY() + Math.max(lineHeight, knobY + knobHeight);
            pane.setVisible(getVisibleSpan(new BoundingBox(origin.getX(), top, 0, bottom - top), visible) != null);
            updateScale();
        }

        boolean isShown() {
            return parts != null && parts.pane.isVisible();
        }

        // to the maximum size of the knob
        void growKnob() {
            animateKnob(parts != null && parts.knob.getMaxWidth() > 0 ? 1 : 0, Motion.TEXT_HANDLE_GROW);
        }

        void shrinkKnob() {
            animateKnob(0, Motion.TEXT_HANDLE_SHRINK);
        }

        // jumps to the size if animations are off
        private void animateKnob(double to, Duration duration) {
            growth.stop();
            if (grown.get() == to) {
                return;
            }
            if (!Motion.isAnimated(control)) {
                grown.set(to);
                return;
            }
            growth.getKeyFrames().setAll(new KeyFrame(duration, new KeyValue(grown, to, Interpolator.EASE_OUT)));
            growth.play();
        }

        // scales the knob around the point at the end of the line, which stays in place
        void updateScale() {
            if (parts == null) {
                return;
            }
            var knob = parts.knob;
            double size = Skins.computeWidth(knob);
            double factor = 1 + grown.get() * Math.max(0, knob.getMaxWidth() / size - 1);
            double out = (factor - 1) * size / 2;
            knob.setScaleX(factor);
            knob.setScaleY(factor);
            knob.setTranslateX(kind == Kind.INSERTION ? 0 : kind == Kind.START ? -out : out);
            knob.setTranslateY(kind == Kind.INSERTION ? out * Math.sqrt(2) : out);
        }

        Point2D getKnobCenter() {
            var knobBounds = parts.knob.getBoundsInParent();
            return origin.add(knobBounds.getCenterX(), knobBounds.getCenterY());
        }

        boolean isOnDrawn(Point2D local) {
            Point2D at = local.subtract(origin);
            return parts.knob.getBoundsInParent().contains(at) || parts.stem.getBoundsInParent().contains(at);
        }

        boolean isOnTarget(Point2D local) {
            return parts.target.getBoundsInParent().contains(local.subtract(origin));
        }

        // in the coordinates of the control, even though the pane is on the layer
        Bounds getBounds() {
            var drawn = parts.pane.getBoundsInLocal();
            return new BoundingBox(origin.getX() + drawn.getMinX(), origin.getY() + drawn.getMinY(), drawn.getWidth(), drawn.getHeight());
        }

        final Kind kind;
        // the parts from the root while this control shows the handles, otherwise null
        Parts parts;
        // 0 for the normal size of the knob, 1 for the maximum size
        final DoubleProperty grown = new SimpleDoubleProperty();
        final Timeline growth = new Timeline();
        // [control px] the top of the line at the end of the selection that belongs to the handle
        Point2D origin = Point2D.ZERO;
        double lineHeight;

    }

    /**
     * The nodes of the handles on the text handle layer of a {@link MobileRoot}. All text controls of the root share
     * one set, which is placed by the focused control. The nodes stay on the layer and are hidden while no control uses
     * them.
     */
    static final class Panes {

        Panes(MobileRoot.LayerRegion layer) {
            this.layer = layer;
            for (Parts parts : List.of(start, end, insertion)) {
                parts.pane.addEventFilter(MouseEvent.ANY, onHandle);
                parts.pane.addEventFilter(TouchEvent.TOUCH_RELEASED, onHandle);
                parts.pane.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onHandle);
                layer.getNodes().add(parts.pane);
                // The first control places the handles after the layout, when the CSS pass of this pulse is already
                // over.
                parts.pane.applyCss();
            }
            // also runs after the control was removed from the scene, e.g., together with its page
            LayoutHooks.install(layer, null, () -> {
                if (owner != null) {
                    owner.placeIfDirty();
                }
            });
        }

        final MobileRoot.LayerRegion layer;
        final Parts start = new Parts("start");
        final Parts end = new Parts("end");
        final Parts insertion = new Parts("insertion");
        // the control that shows its handles, otherwise null
        SelectionHandles owner;
        // forwards to the TextTouch of the owner, because touches on the layer do not pass through the control
        private final EventHandler<Event> onHandle = event -> {
            if (owner != null && owner.onHandle != null) {
                owner.onHandle.handle(event);
            }
        };

    }

    private static final class Parts {

        Parts(String styleClass) {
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
            // the edge swipe to go back ignores touches on a handle
            Drag.markDraggable(target);
            pane.getChildren().addAll(stem, knob, target);
            pane.setManaged(false);
            pane.setVisible(false);
        }

        final Pane pane = new Pane();
        final Region stem = new Region();
        final Region knob = new Region();
        final Region target = new Region();
        final Rectangle clip = new Rectangle();

    }

    // At the end of the text the caret is at the trailing edge of the last character. If the text ends with a line
    // break, the caret is on the empty line after it.
    private PathElement[] getCaretShape(int index) {
        String string = text.getText();
        int length = string == null ? 0 : string.length();
        return index >= length && length > 0 && string.charAt(length - 1) != '\n'
                ? text.caretShape(length - 1, false) : text.caretShape(index, true);
    }

    // converts the line of a caret shape to the coordinates of the control
    private Bounds toLineBounds(PathElement[] caret) {
        if (caret == null || caret.length < 2 || !(caret[0] instanceof MoveTo top) || !(caret[1] instanceof LineTo bottom)) {
            return null;
        }
        Point2D from = control.sceneToLocal(text.localToScene(top.getX(), top.getY()));
        Point2D to = control.sceneToLocal(text.localToScene(bottom.getX(), bottom.getY()));
        return new BoundingBox(from.getX(), from.getY(), 0, to.getY() - from.getY());
    }

    private static Bounds unite(Bounds a, Bounds b) {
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

    // [scene px] the part of the node that is not cut off by the clips above it, up to the root or the scene. For the
    // text these are the text group of TextFieldSkin and the viewport of TextAreaSkin. For the control it is the scroll
    // pane of a page.
    private Bounds computeVisibleBox(Node from) {
        double minX = Double.NEGATIVE_INFINITY, minY = Double.NEGATIVE_INFINITY;
        double maxX = Double.POSITIVE_INFINITY, maxY = Double.POSITIVE_INFINITY;
        for (Node node = from; node != null; node = node.getParent()) {
            boolean last = node instanceof MobileRoot || node.getParent() == null;
            var box = node.getClip() != null ? node.getClip().getBoundsInParent() : last ? node.getLayoutBounds() : null;
            if (box != null) {
                var inScene = node.localToScene(box);
                minX = Math.max(minX, inScene.getMinX());
                minY = Math.max(minY, inScene.getMinY());
                maxX = Math.min(maxX, inScene.getMaxX());
                maxY = Math.min(maxY, inScene.getMaxY());
            }
            if (last) {
                break;
            }
        }
        return new BoundingBox(minX - SLOP, minY, maxX - minX + 2 * SLOP, maxY - minY);
    }

    // Returns the vertical span if its x is inside the box and at least a part of its height is in view, otherwise
    // null. The span is in the coordinates of the control.
    private Bounds getVisibleSpan(Bounds span, Bounds visible) {
        if (span == null) {
            return null;
        }
        Point2D top = control.localToScene(span.getMinX(), span.getMinY());
        Point2D bottom = control.localToScene(span.getMinX(), span.getMaxY());
        return top.getX() >= visible.getMinX() && top.getX() <= visible.getMaxX()
                && bottom.getY() >= visible.getMinY() && top.getY() <= visible.getMaxY() ? span : null;
    }

    // Limits the span to the top and bottom of the box, or returns null if it is outside. The span is in the
    // coordinates of the control.
    private Bounds clipToBox(Bounds span, Bounds visible) {
        if (span == null) {
            return null;
        }
        var inScene = control.localToScene(span);
        double minY = Math.max(inScene.getMinY(), visible.getMinY());
        double maxY = Math.min(inScene.getMaxY(), visible.getMaxY());
        if (maxY < minY) {
            return null;
        }
        var top = control.sceneToLocal(inScene.getMinX(), minY);
        var bottom = control.sceneToLocal(inScene.getMinX(), maxY);
        return new BoundingBox(span.getMinX(), top.getY(), span.getWidth(), bottom.getY() - top.getY());
    }

    // The text and its parents inside the control. TextFieldSkin scrolls by moving the text, and in a TextAreaSkin the
    // ScrollPaneSkin moves the content.
    private static List<Node> getScrolledNodes(Text text, TextInputControl control) {
        var nodes = new ArrayList<Node>();
        for (Node node = text; node != null && node != control; node = node.getParent()) {
            nodes.add(node);
        }
        return nodes;
    }

    // TextFieldSkin and TextAreaSkin only bind the selection fill of this Text, so it is found by that binding. The
    // last match is used, because the control still contains the nodes of the old skin while a new skin is created.
    static Text findText(List<Node> nodes) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node node = nodes.get(i);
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

    // The highlight is drawn right before the text. In TextFieldSkin it is a path next to the text, and in TextAreaSkin
    // it is a group of paths next to the parent of the text.
    private static Node findHighlight(Text text, TextInputControl control) {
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
    private final Text text;
    private final ObservableValue<Motion.Style> motion;
    private final ObservableBooleanValue displayed;
    private final List<Node> moving;
    private final Node highlight;
    private final Handle start = new Handle(Kind.START);
    private final Handle end = new Handle(Kind.END);
    private final Handle insertion = new Handle(Kind.INSERTION);
    private final List<Handle> handles = List.of(start, end, insertion);
    private Handle dragged;
    // the panes of the root while this control shows its handles, otherwise null
    private Panes panes;
    private EventHandler<Event> onHandle;
    // [scene px] the area that the handles are clipped to, null for no clipping
    private Bounds cut;
    private boolean insertionShown;
    private boolean held;
    private boolean dirty = true;
    private final InvalidationListener update = obs -> dirty = true;

    // the caret at the end of the text in a field is exactly at the edge of the clip
    private static final double SLOP = 1;

}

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
 * The handles at both ends of a selected range while the control has the focus, above the text of a text skin. On iOS
 * they are UIKit's lollipops, a bar over the line with a dot above the start and below the end. On Android they are
 * Material's teardrops under both ends. Their style class is "text-handle" with "start" or "end", and their parts are
 * "stem" and "knob". Material's insertion handle is a drop under the caret ("insertion"), shown while {@link TextTouch}
 * shows it.
 * <p>
 * A finger grabs them by their "target", a touch-sized area around the knob, which the theme moves along the stem.
 * A knob with a maximum size in the theme grows to it under the finger that drags it, as Android's selection
 * handles do. They follow the text as it scrolls and hide when their end is out of view.
 * <p>
 * They are on the text handle layer of the control's {@link MobileRoot}, as the platforms' handles are in windows above
 * the app. So the handles draw over a neighbor of the control and get the touch over that neighbor, whatever lies under
 * them. A root has one set of them ({@link Panes}), placed by the focused control. There are none without a root. The
 * highlight under the selected text gets the style class "selection-highlight".
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class SelectionHandles {

    enum Kind {START, END, INSERTION}

    /**
     * The handles of the text under the skin's nodes, or null while there is none yet. TextAreaSkin's text comes with
     * the skin of its scroll pane.
     */
    static SelectionHandles find(TextInputControl control, List<Node> skinNodes, ObservableValue<Motion.Scheme> motion) {
        Text text = findText(skinNodes);
        return text == null ? null : new SelectionHandles(control, text, motion);
    }

    private SelectionHandles(TextInputControl control, Text text, ObservableValue<Motion.Scheme> motion) {
        this.control = control;
        this.text = text;
        this.motion = motion;
        this.displayed = Caret.displayCaret(control);
        this.moving = moving(text, control);
        highlight = highlight(text, control);
        if (highlight != null) {
            highlight.getStyleClass().add("selection-highlight");
        }
        // also for the caret's moves: TextInputControl.doSelectRange sets a new range after the caret
        control.selectionProperty().addListener(update);
        control.focusedProperty().addListener(update);
        control.disabledProperty().addListener(update);
        control.editableProperty().addListener(update);
        control.sceneProperty().addListener(update);
        control.localToSceneTransformProperty().addListener(update);
        // also a text area's text past an edge of its own scroll pane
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
        // to take the root's panes, whose own hook places them while this control has them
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
     * The skin laid out its text. The handles follow it after the layout.
     */
    void invalidate() {
        dirty = true;
    }

    // also before a read of the handles' places, such as from a gesture right after it moved the selection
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
        boolean material = motion.getValue() == Motion.Scheme.ANDROID;
        host(shown ? MobileRoot.of(control) : null);
        // read, or the property tells of no further move
        control.getLocalToSceneTransform();
        text.getLocalToSceneTransform();
        Bounds visible = shown ? visibleBox(text) : null;
        // UIKit cuts a handle flat at the edge of the scroll view around its field. Android's is a window of its own.
        cut = shown && !material && panes != null ? visibleBox(control) : null;
        // the leading edge of the first character and the trailing edge of the last, on their lines
        start.place(ranged ? lineBounds(text.caretShape(selection.getStart(), true)) : null, material, visible);
        end.place(ranged ? lineBounds(text.caretShape(selection.getEnd() - 1, false)) : null, material, visible);
        // no caret to move in a text that cannot be typed, such as a spinner's value
        insertion.place(shown && !held && material && insertionShown && control.isEditable() && selection.getLength() == 0
                ? lineBounds(caretShape(control.getCaretPosition())) : null, material, visible);
    }

    // the root's panes while they show, taken from another control that still has them
    private void host(MobileRoot root) {
        var to = root == null ? null : root.textHandles();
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

    // hidden for the next control that shows its handles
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
     * Whether the handles are on a root's layer, where a press on one does not pass the control
     */
    boolean isOnLayer() {
        placeIfDirty();
        return panes != null;
    }

    /**
     * Takes the events on the handles while this control shows them, or none with null
     */
    void setOnHandle(EventHandler<Event> handler) {
        onHandle = handler;
    }

    /**
     * Material's drop under the caret, shown while the selection is empty
     */
    void setInsertionShown(boolean value) {
        if (insertionShown != value) {
            insertionShown = value;
            place();
        }
    }

    /**
     * No handle shows under a finger that rests on the text. They come back when it lifts.
     */
    void setHeld(boolean value) {
        if (held != value) {
            held = value;
            place();
        }
    }

    /**
     * Whether the finger is on the text and not on the empty space after or below it. That is within the touch slop of
     * the characters on either side of its insertion index.
     *
     * @param local the finger in the control's coordinates
     * @param index the insertion index under the finger
     */
    boolean isOnText(Point2D local, int index) {
        Bounds line = line(index);
        if (line == null) {
            return false;
        }
        // a finger in the middle of a wide character is farther than the slop from the caret next to it
        int length = text.getText() == null ? 0 : text.getText().length();
        double minX = line.getMinX();
        double maxX = line.getMinX();
        for (int beside : new int[]{index - 1, index + 1}) {
            Bounds other = beside < 0 || beside > length ? null : line(beside);
            if (other != null && other.getMinY() == line.getMinY()) {
                minX = Math.min(minX, other.getMinX());
                maxX = Math.max(maxX, other.getMinX());
            }
        }
        return local.getX() >= minX - Gestures.TOUCH_SLOP && local.getX() <= maxX + Gestures.TOUCH_SLOP
                && local.getY() >= line.getMinY() - Gestures.TOUCH_SLOP && local.getY() <= line.getMaxY() + Gestures.TOUCH_SLOP;
    }

    /**
     * The handle under the finger that drags it, null from the lift on. Another handle takes over its size at once.
     * That is the same finger on the other side of a selection whose ends crossed.
     */
    void setDragged(Kind kind) {
        Handle handle = kind == null ? null : handle(kind);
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
            before.grow(false);
        }
        if (handle != null) {
            handle.grow(true);
        }
    }

    /**
     * The handle whose target a press picked. Where two overlap, the one with its knob nearest to the finger.
     *
     * @param local the finger in the control's coordinates
     */
    Kind handleAt(Node picked, Point2D local) {
        if (panes == null || !isWithin(picked, panes.layer)) {
            return null;
        }
        placeIfDirty();
        Handle nearest = null;
        for (Handle handle : handles) {
            // the scene picks only the topmost of the targets over the finger
            if (handle.isShown() && (isWithin(picked, handle.parts.pane) || handle.isOnTarget(local))
                    && (nearest == null || handle.knobCenter().distance(local) < nearest.knobCenter().distance(local))) {
                nearest = handle;
            }
        }
        return nearest == null ? null : nearest.kind;
    }

    /**
     * The skin's text, with the control's as it shows
     */
    Text text() {
        return text;
    }

    /**
     * The line of the caret at the index in the control's coordinates, null without one
     */
    Bounds line(int index) {
        return lineBounds(caretShape(index));
    }

    /**
     * The line at the handle's end, in the control's coordinates
     */
    Bounds line(Kind kind) {
        placeIfDirty();
        Handle handle = handle(kind);
        return new BoundingBox(handle.origin.getX(), handle.origin.getY(), 0, handle.lineHeight);
    }

    /**
     * The middle of the line at the handle's end, in the control's coordinates
     */
    Point2D point(Kind kind) {
        placeIfDirty();
        Handle handle = handle(kind);
        return handle.origin.add(0, handle.lineHeight / 2);
    }

    /**
     * Whether the finger is on the handle's knob or stem as drawn, not only on its target
     *
     * @param local the finger in the control's coordinates
     */
    boolean isOnDrawn(Kind kind, Point2D local) {
        placeIfDirty();
        Handle handle = handle(kind);
        return handle.parts != null && handle.isOnDrawn(local);
    }

    private Handle handle(Kind kind) {
        return kind == Kind.START ? start : kind == Kind.END ? end : insertion;
    }

    /**
     * The lines of the selection's ends or of the caret in the control's coordinates, null with none of them in view
     */
    Bounds lines() {
        var selection = control.getSelection();
        Bounds visible = visibleBox(text);
        if (selection.getLength() > 0 && control instanceof TextArea) {
            // An area's lines in between count too. UIKit's menu (the iPhone, iOS 27) and AOSP's FloatingActionMode
            // use the part of the selection in the viewport, also with its ends scrolled out.
            return cut(union(lineBounds(text.caretShape(selection.getStart(), true)),
                    lineBounds(text.caretShape(selection.getEnd() - 1, false))), visible);
        }
        return selection.getLength() > 0
                ? union(inView(lineBounds(text.caretShape(selection.getStart(), true)), visible),
                inView(lineBounds(text.caretShape(selection.getEnd() - 1, false)), visible))
                : inView(lineBounds(caretShape(control.getCaretPosition())), visible);
    }

    /**
     * The selection's ends or the caret with the handles on them, in the control's coordinates, for a menu
     * above or below them, or null with none of them in view
     */
    Bounds anchor() {
        placeIfDirty();
        Bounds bounds = lines();
        for (Handle handle : handles) {
            if (handle.isShown()) {
                bounds = union(bounds, handle.bounds());
            }
        }
        return bounds;
    }

    private final class Handle {

        Handle(Kind kind) {
            this.kind = kind;
            grown.addListener(obs -> scale());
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
            double stemWidth = Skins.width(stem);
            double knobWidth = Skins.width(knob);
            double knobHeight = Skins.height(knob);
            stem.resizeRelocate(-stemWidth / 2, 0, stemWidth, kind == Kind.INSERTION ? 0 : lineHeight);
            // UIKit's dot on the end of its bar, Material's drop under the line with its point on the end, and the
            // insertion handle's point turned up to the caret
            double knobX = kind == Kind.INSERTION || !material ? -knobWidth / 2 : kind == Kind.START ? -knobWidth : 0;
            double knobY = kind == Kind.INSERTION ? lineHeight + (Math.sqrt(2) - 1) * knobHeight / 2
                    : kind == Kind.START && !material ? -knobHeight : lineHeight;
            knob.resizeRelocate(knobX, knobY, knobWidth, knobHeight);
            double targetWidth = Skins.width(target);
            double targetHeight = Skins.height(target);
            target.resizeRelocate(knobX + (knobWidth - targetWidth) / 2, knobY + (knobHeight - targetHeight) / 2, targetWidth, targetHeight);
            // the layer's pixels are not the control's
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
            // drawn whole also with only its knob in view, as the knob hangs above or below its line
            double top = origin.getY() + Math.min(0, knobY);
            double bottom = origin.getY() + Math.max(lineHeight, knobY + knobHeight);
            pane.setVisible(inView(new BoundingBox(origin.getX(), top, 0, bottom - top), visible) != null);
            scale();
        }

        boolean isShown() {
            return parts != null && parts.pane.isVisible();
        }

        // to the knob's maximum size and back, at once without motion
        void grow(boolean on) {
            growth.stop();
            double to = on && parts != null && parts.knob.getMaxWidth() > 0 ? 1 : 0;
            if (grown.get() == to) {
                return;
            }
            if (!Motion.isOn(control)) {
                grown.set(to);
                return;
            }
            growth.getKeyFrames().setAll(new KeyFrame(on ? Motion.TEXT_HANDLE_GROW : Motion.TEXT_HANDLE_SHRINK,
                    new KeyValue(grown, to, Interpolator.EASE_OUT)));
            growth.play();
        }

        // about its point on the end of the line, which stays there
        void scale() {
            if (parts == null) {
                return;
            }
            var knob = parts.knob;
            double size = Skins.width(knob);
            double factor = 1 + grown.get() * Math.max(0, knob.getMaxWidth() / size - 1);
            double out = (factor - 1) * size / 2;
            knob.setScaleX(factor);
            knob.setScaleY(factor);
            knob.setTranslateX(kind == Kind.INSERTION ? 0 : kind == Kind.START ? -out : out);
            knob.setTranslateY(kind == Kind.INSERTION ? out * Math.sqrt(2) : out);
        }

        Point2D knobCenter() {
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

        // in the control's coordinates, also on the layer
        Bounds bounds() {
            var drawn = parts.pane.getBoundsInLocal();
            return new BoundingBox(origin.getX() + drawn.getMinX(), origin.getY() + drawn.getMinY(), drawn.getWidth(), drawn.getHeight());
        }

        final Kind kind;
        // the root's while this control shows the handles, otherwise null
        Parts parts;
        // 0 at the knob's own size, 1 at its maximum
        final DoubleProperty grown = new SimpleDoubleProperty();
        final Timeline growth = new Timeline();
        // [control px] the top of the line at the handle's end
        Point2D origin = Point2D.ZERO;
        double lineHeight;

    }

    /**
     * The nodes of the handles on the text handle layer of a {@link MobileRoot}, one set for all its text controls,
     * placed by the focused one. They stay on the layer and are hidden while no control shows its handles.
     */
    static final class Panes {

        Panes(MobileRoot.LayerRegion layer) {
            this.layer = layer;
            for (Parts parts : List.of(start, end, insertion)) {
                parts.pane.addEventFilter(MouseEvent.ANY, onHandle);
                parts.pane.addEventFilter(TouchEvent.TOUCH_RELEASED, onHandle);
                parts.pane.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, onHandle);
                layer.children().add(parts.pane);
                // Styled as they join. The first control places them in the post-layout, after this pulse's CSS pass.
                parts.pane.applyCss();
            }
            // also after the control left the scene, such as with its page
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
        // to the owner's touch, which sees nothing of a touch on the layer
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
            // the edge swipe back leaves a touch on a handle alone
            Drag.mark(target);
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

    // The caret at the end of the text is the trailing edge of the last character. After a line break it is on the
    // empty line.
    private PathElement[] caretShape(int index) {
        String string = text.getText();
        int length = string == null ? 0 : string.length();
        return index >= length && length > 0 && string.charAt(length - 1) != '\n'
                ? text.caretShape(length - 1, false) : text.caretShape(index, true);
    }

    // a line of the caret in the control's coordinates
    private Bounds lineBounds(PathElement[] caret) {
        if (caret == null || caret.length < 2 || !(caret[0] instanceof MoveTo top) || !(caret[1] instanceof LineTo bottom)) {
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

    // [scene px] what the clips above the node leave of it, up to the root or the scene's. Above the text those are
    // TextFieldSkin's text group and TextAreaSkin's viewport. Above the control it is a page's scroll pane.
    private Bounds visibleBox(Node from) {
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

    // the upright span in the control's coordinates when it is inside the box sideways and reaches into it, otherwise
    // null
    private Bounds inView(Bounds span, Bounds visible) {
        if (span == null) {
            return null;
        }
        Point2D top = control.localToScene(span.getMinX(), span.getMinY());
        Point2D bottom = control.localToScene(span.getMinX(), span.getMaxY());
        return top.getX() >= visible.getMinX() && top.getX() <= visible.getMaxX()
                && bottom.getY() >= visible.getMinY() && top.getY() <= visible.getMaxY() ? span : null;
    }

    // the span in the control's coordinates cut to the box from top to bottom, null outside it
    private Bounds cut(Bounds span, Bounds visible) {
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

    // The text and its parents inside the control. TextFieldSkin moves the text as it scrolls, and ScrollPaneSkin
    // moves TextAreaSkin's content.
    private static List<Node> moving(Text text, TextInputControl control) {
        var nodes = new ArrayList<Node>();
        for (Node node = text; node != null && node != control; node = node.getParent()) {
            nodes.add(node);
        }
        return nodes;
    }

    // The text, the only Text whose selection fill TextFieldSkin and TextAreaSkin bind. The last one, as a skin that
    // replaces another is built while the control still has the nodes of the old skin.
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

    // Drawn right before the text. TextFieldSkin's path is next to it, TextAreaSkin's group of paths next to its
    // parent.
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
    private final Text text;
    private final ObservableValue<Motion.Scheme> motion;
    private final ObservableBooleanValue displayed;
    private final List<Node> moving;
    private final Node highlight;
    private final Handle start = new Handle(Kind.START);
    private final Handle end = new Handle(Kind.END);
    private final Handle insertion = new Handle(Kind.INSERTION);
    private final List<Handle> handles = List.of(start, end, insertion);
    private Handle dragged;
    // the root's while this control shows its handles, otherwise null
    private Panes panes;
    private EventHandler<Event> onHandle;
    // [scene px] where the handles are drawn, null for all of them
    private Bounds cut;
    private boolean insertionShown;
    private boolean held;
    private boolean dirty = true;
    private final InvalidationListener update = obs -> dirty = true;

    // the caret at the end of a field's text sits on the edge of its clip
    private static final double SLOP = 1;

}

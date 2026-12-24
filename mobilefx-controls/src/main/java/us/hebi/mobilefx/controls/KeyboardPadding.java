package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.SpringTransition;

/**
 * The keyboard of a page that is not in a {@link Shell}, such as a form in the app's own ScrollPane. The root pads
 * the scroll pane's bottom up to the keyboard, so its end scrolls above it. It also scrolls the focused text field
 * into view, as a shell does for its pages.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class KeyboardPadding {

    KeyboardPadding(ScrollPane scroll) {
        this.scroll = scroll;
    }

    ScrollPane getScrollPane() {
        return scroll;
    }

    // plays the keyboard's move to the height. The duration only counts on Android
    static Animation animate(DoubleProperty keyboard, double height, Duration duration, Interpolator curve) {
        if (Motion.ANDROID) {
            var motion = new Timeline(new KeyFrame(duration, new KeyValue(keyboard, height, curve)));
            motion.play();
            return motion;
        }
        var spring = new SpringTransition(KEYBOARD_PRECISION, keyboard::set);
        spring.setValue(keyboard.get());
        spring.animateTo(height, Motion.KEYBOARD, 0);
        return spring;
    }

    // The keyboard covers the scene below the scroll pane first, such as the safe area the app pads its root by.
    // False when there is no keyboard and nothing of it to undo.
    boolean pad(double height) {
        var scene = scroll.getScene();
        if (lift == 0 && (height <= 0 || scene == null)) {
            return false;
        }
        double below = scene == null ? 0 : scene.getHeight() - Nodes.getSceneBounds(scroll).getMaxY();
        var padding = scroll.getPadding();
        double bottom = padding.getBottom() - lift;
        lift = height <= 0 || scene == null ? 0 : Math.max(0, height - below);
        // the vvalue is a fraction of the range, and the padding changes the range, so the content would move
        offset = scroll.getVvalue() * getScrollRange(scroll);
        scroll.setPadding(new Insets(padding.getTop(), padding.getRight(), bottom + lift, padding.getLeft()));
        return true;
    }

    // Call this after the layout that follows pad. Restores the scroll position of the content and scrolls the focused
    // text field into view.
    void restoreScrollAndRevealFocus() {
        double range = getScrollRange(scroll);
        scroll.setVvalue(range <= 0 ? 0 : Math.min(1, offset / range));
        revealFocusOwner(scroll);
    }

    // [px] how far the content scrolls
    static double getScrollRange(ScrollPane scroll) {
        return scroll.getContent() == null ? 0 : Math.max(0, scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    // Scrolls the ScrollPane around the focused text field inside the root so the field shows with a gap below it,
    // and a FormField's with the line under it. For a field taller than the room, such as a TextArea, it shows the
    // caret, else the top. Returns the field when nothing around it scrolls, so a shell can pan for it, else null.
    static Node revealFocusOwner(Parent root) {
        var focused = root.getScene() == null ? null : root.getScene().getFocusOwner();
        if (!takesText(focused)) {
            return null;
        }
        ScrollPane scroll = null;
        Node shown = focused;
        Node node = focused.getParent();
        for (; node != null && node != root; node = node.getParent()) {
            if (scroll == null && node instanceof ScrollPane pane) {
                scroll = pane;
            }
            // Compose brings the whole decoration box into view (CoreTextField, androidx-main)
            if (scroll == null && node instanceof FormField form && form.getEditor() == focused) {
                shown = form;
            }
        }
        if (node == null) {
            return null;
        }
        if (scroll == null && root instanceof ScrollPane pane) {
            scroll = pane;
        }
        if (scroll == null || scroll.getContent() == null) {
            return shown;
        }
        var content = scroll.getContent();
        double viewport = scroll.getViewportBounds().getHeight();
        double range = content.getLayoutBounds().getHeight() - viewport;
        if (range <= 0) {
            return shown;
        }
        var field = content.sceneToLocal(Nodes.getSceneBounds(shown));
        double room = viewport - Shell.KEYBOARD_GAP;
        if (field.getHeight() > room && shown != focused) {
            field = content.sceneToLocal(Nodes.getSceneBounds(focused));
        }
        if (field.getHeight() > room) {
            // the caret of the mobile skins, see Caret
            var caret = Caret.findCaretPath(focused);
            field = caret != null && caret.isVisible() && !caret.getLayoutBounds().isEmpty()
                    ? content.sceneToLocal(Nodes.getSceneBounds(caret))
                    : new BoundingBox(field.getMinX(), field.getMinY(), field.getWidth(), Math.max(0, room));
        }
        double top = scroll.getVvalue() * range;
        if (field.getMaxY() + Shell.KEYBOARD_GAP > top + viewport) {
            top = field.getMaxY() + Shell.KEYBOARD_GAP - viewport;
        } else if (field.getMinY() < top) {
            top = field.getMinY();
        } else {
            return null;
        }
        scroll.setVvalue(Math.max(0, Math.min(1, top / range)));
        return null;
    }

    // a text control, or one that keeps the focus for its editor
    static boolean takesText(Node focused) {
        return focused instanceof TextInputControl
                || focused instanceof ComboBoxBase<?> box && box.isEditable()
                || focused instanceof Spinner<?> spinner && spinner.isEditable();
    }

    private final ScrollPane scroll;
    // [px] what pad added to the bottom padding
    private double lift;
    // [px] the content's scroll position before pad
    private double offset;

    private static final double KEYBOARD_PRECISION = 0.5;

}

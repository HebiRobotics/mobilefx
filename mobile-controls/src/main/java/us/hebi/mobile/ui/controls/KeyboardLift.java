package us.hebi.mobile.ui.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.BoundingBox;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.util.Duration;
import us.hebi.mobile.ui.controls.motion.SpringTransition;

/**
 * The keyboard of a page that is not in a {@link Shell}, e.g. a form in the app's own ScrollPane: pads the
 * scroll pane's bottom up to the keyboard, so its end scrolls above it, and scrolls the focused text field
 * into view, as a shell does for its pages.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public final class KeyboardLift {

    public KeyboardLift(ScrollPane scroll) {
        this.scroll = scroll;
        keyboard.addListener(obs -> keyboardChanged());
        scroll.sceneProperty().addListener((obs, previous, scene) -> {
            if (previous != null) {
                previous.focusOwnerProperty().removeListener(focus);
                previous.removePreLayoutPulseListener(beforeLayout);
            }
            if (scene != null) {
                scene.focusOwnerProperty().addListener(focus);
                scene.addPreLayoutPulseListener(beforeLayout);
            }
        });
        if (scroll.getScene() != null) {
            scroll.getScene().focusOwnerProperty().addListener(focus);
            scroll.getScene().addPreLayoutPulseListener(beforeLayout);
        }
    }

    // laid out in the pre-layout of the root above, with its shells and overlays, a direct set from an event still
    // gets a pulse
    private void keyboardChanged() {
        var root = MobileRoot.of(scroll);
        if (root != null) {
            root.keyboardChanged(this);
        } else {
            unrooted = true;
        }
        Platform.requestNextPulse();
    }

    // a scroll pane without a root lays itself out
    private void beforeLayout() {
        if (unrooted) {
            unrooted = false;
            if (pad()) {
                scroll.layout();
                reveal();
            }
        }
    }

    // the next field under the keyboard while it is up
    private void onFocusOwner() {
        if (keyboard.get() > 0) {
            revealFocusOwner(scroll);
        }
    }

    /**
     * Moves the padding in step with the system's own animation: on Android with the duration and curve, on iOS
     * with UIKit's spring for the keyboard, which the notification's duration and curve do not describe
     *
     * @param height [px] the keyboard's overlap of the scene from its bottom edge, 0 when it hides
     */
    public void setKeyboard(double height, Duration duration, Interpolator curve) {
        if (motion != null) {
            motion.stop();
            motion = null;
        }
        if (!Motion.isOn(scroll) || duration.lessThanOrEqualTo(Duration.ZERO)) {
            keyboard.set(height);
            return;
        }
        motion = animate(keyboard, height, duration, curve);
        motion.setOnFinished(e -> motion = null);
    }

    // plays the keyboard's move to the height, the duration only counts on Android
    static Animation animate(DoubleProperty keyboard, double height, Duration duration, Interpolator curve) {
        if (Motion.ANDROID) {
            var motion = new Timeline(new KeyFrame(duration, new KeyValue(keyboard, height, curve)));
            motion.play();
            return motion;
        }
        var spring = new SpringTransition(KEYBOARD_PRECISION, keyboard::set);
        spring.set(keyboard.get());
        spring.animateTo(Motion.KEYBOARD, height, 0);
        return spring;
    }

    /**
     * [px] how far the keyboard covers the scene right now, also during its animation
     */
    public double getKeyboard() {
        return keyboard.get();
    }

    // The keyboard covers the scene below the scroll pane first, e.g. the safe area the app pads its root by. False
    // when there is no keyboard and nothing of it to undo.
    boolean pad() {
        double height = keyboard.get();
        var scene = scroll.getScene();
        if (lift == 0 && (height <= 0 || scene == null)) {
            return false;
        }
        double below = scene == null ? 0 : scene.getHeight() - scroll.localToScene(scroll.getLayoutBounds()).getMaxY();
        var padding = scroll.getPadding();
        double bottom = padding.getBottom() - lift;
        lift = height <= 0 || scene == null ? 0 : Math.max(0, height - below);
        // the vvalue is a fraction of the range, which the padding changes, so the content would move
        offset = scroll.getVvalue() * range(scroll);
        scroll.setPadding(new Insets(padding.getTop(), padding.getRight(), bottom + lift, padding.getLeft()));
        return true;
    }

    // after the layout of pad
    void reveal() {
        double range = range(scroll);
        scroll.setVvalue(range <= 0 ? 0 : Math.min(1, offset / range));
        revealFocusOwner(scroll);
    }

    // [px] how far the content scrolls
    private static double range(ScrollPane scroll) {
        return scroll.getContent() == null ? 0 : Math.max(0, scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight());
    }

    // Scrolls the ScrollPane around the focused text field inside the root so the field shows with a gap below
    // it, a FormField's with the line under it. Of a field taller than the room, e.g. a TextArea, it shows the
    // caret, else the top. Returns the field when nothing around it scrolls, which a shell pans for, else null.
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
            if (scroll == null && node instanceof FormField form && form.getField() == focused) {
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
        var field = content.sceneToLocal(shown.localToScene(shown.getLayoutBounds()));
        double room = viewport - Shell.KEYBOARD_GAP;
        if (field.getHeight() > room && shown != focused) {
            field = content.sceneToLocal(focused.localToScene(focused.getLayoutBounds()));
        }
        if (field.getHeight() > room) {
            // the caret of the mobile skins, see Caret
            var caret = Caret.pathOf(focused);
            field = caret != null && caret.isVisible() && !caret.getLayoutBounds().isEmpty()
                    ? content.sceneToLocal(caret.localToScene(caret.getLayoutBounds()))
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
    private final DoubleProperty keyboard = new SimpleDoubleProperty();
    private final ChangeListener<Node> focus = (obs, old, owner) -> onFocusOwner();
    private final Runnable beforeLayout = this::beforeLayout;
    private Animation motion;
    // [px] what pad added to the bottom padding
    private double lift;
    // [px] the content's scroll position before pad
    private double offset;
    // the keyboard changed while no root was above the scroll pane
    private boolean unrooted;

    private static final double KEYBOARD_PRECISION = 0.5;

}

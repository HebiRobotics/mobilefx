package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Runs the endless cycle of the progress skins and of the shimmer of the skeleton. It runs while the control is
 * indeterminate or the skeleton shimmers, as long as the node and all parents are visible in a showing window.
 * Otherwise the skin shows a still frame. The progress also runs with reduced motion, as in UIKit and Material.
 * <p>
 * A running animation keeps the skin in memory, so the animation stops as soon as the control leaves the scene. If the
 * control is out of sight, e.g., scrolled away, the parts do not move until it is visible again.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class ProgressLoop {

    /**
     * @param onFrame places the parts. Called in every pulse while running, and when the state changes.
     */
    ProgressLoop(ProgressIndicator control, Duration cycle, Runnable onFrame) {
        this(control, control.indeterminateProperty(), cycle, onFrame);
    }

    /**
     * @param running replaces the indeterminate state of a progress indicator
     */
    ProgressLoop(Node control, ObservableValue<Boolean> running, Duration cycle, Runnable onFrame) {
        this.control = control;
        this.running = running;
        this.onFrame = onFrame;
        transition = new Cycle() {
            {
                setCycleDuration(cycle);
                setCycleCount(Animation.INDEFINITE);
                setInterpolator(Interpolator.LINEAR);
            }

            @Override
            protected void interpolate(double fraction) {
                ProgressLoop.this.fraction = fraction;
                // a frame out of sight still repaints the whole scene, 11 ms of the render thread on a Galaxy S20
                if (isInSight()) {
                    onFrame.run();
                }
            }
        };
        showing = control.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
        showing.addListener(update);
        treeVisible = createTreeVisibleBinding(control);
        treeVisible.addListener(update);
        running.addListener(update);
        // the skin is still being constructed, so it places the parts in the first layout
        playOrStop();
    }

    /**
     * The position in the cycle from 0 to 1. Only meaningful while running.
     */
    double getFraction() {
        return fraction;
    }

    boolean isRunning() {
        return transition.getStatus() == Animation.Status.RUNNING;
    }

    /**
     * The duration of one cycle
     */
    Duration getCycle() {
        return transition.getCycleDuration();
    }

    /**
     * Changes the duration and restarts the cycle, e.g., for another motion scheme
     */
    void setCycle(Duration cycle) {
        if (!cycle.equals(transition.getCycleDuration())) {
            transition.stop();
            transition.setCycle(cycle);
            update();
        }
    }

    void dispose() {
        transition.stop();
        showing.removeListener(update);
        treeVisible.removeListener(update);
        running.removeListener(update);
    }

    // whether the node and all parents are visible, similar to treeShowing in the stock skins but without NodeHelper
    private static ObservableValue<Boolean> createTreeVisibleBinding(Node node) {
        return node.visibleProperty().flatMap(visible -> visible
                ? node.parentProperty().flatMap(ProgressLoop::createTreeVisibleBinding).orElse(true)
                : null).orElse(false);
    }

    private void update() {
        playOrStop();
        onFrame.run();
    }

    // Whether the control is inside the scene and all clips above it, e.g., not scrolled out of the viewport of a
    // ScrollPane. This only uses primitives because it runs in every pulse.
    private boolean isInSight() {
        var scene = control.getScene();
        if (scene == null) {
            return false;
        }
        toScene(control, control.getBoundsInLocal(), sight);
        for (Node node = control; node != null; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
            if (node.getClip() != null) {
                toScene(node, node.getClip().getBoundsInParent(), clip);
                if (!intersects(sight, clip[0], clip[1], clip[2], clip[3])) {
                    return false;
                }
            }
        }
        return intersects(sight, 0, 0, scene.getWidth(), scene.getHeight());
    }

    // the bounds of the node in the scene as minX, minY, maxX, maxY
    private static void toScene(Node node, Bounds bounds, double[] box) {
        var transform = node.getLocalToSceneTransform();
        box[0] = box[1] = Double.POSITIVE_INFINITY;
        box[2] = box[3] = Double.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            double x = corner % 2 == 0 ? bounds.getMinX() : bounds.getMaxX();
            double y = corner < 2 ? bounds.getMinY() : bounds.getMaxY();
            double sceneX = transform.getMxx() * x + transform.getMxy() * y + transform.getTx();
            double sceneY = transform.getMyx() * x + transform.getMyy() * y + transform.getTy();
            box[0] = Math.min(box[0], sceneX);
            box[1] = Math.min(box[1], sceneY);
            box[2] = Math.max(box[2], sceneX);
            box[3] = Math.max(box[3], sceneY);
        }
    }

    // same as Bounds.intersects, where touching edges count
    private static boolean intersects(double[] box, double minX, double minY, double maxX, double maxY) {
        return box[2] >= minX && box[3] >= minY && box[0] <= maxX && box[1] <= maxY;
    }

    private void playOrStop() {
        if (running.getValue() && treeVisible.getValue() && showing.getValue() && !Boolean.getBoolean(STILL_PROPERTY)) {
            if (!isRunning()) {
                transition.playFromStart();
            }
        } else {
            transition.stop();
        }
    }

    private final Node control;
    private final ObservableValue<Boolean> running;
    private final Runnable onFrame;
    private final Cycle transition;
    // these need a change listener, because the fluent binding does not report a second invalidation without a read
    private final ObservableValue<Boolean> showing;
    private final ObservableValue<Boolean> treeVisible;
    private final ChangeListener<Object> update = (obs, old, value) -> update();
    private double fraction;
    private final double[] sight = new double[4];
    private final double[] clip = new double[4];

    private abstract static class Cycle extends Transition {

        void setCycle(Duration cycle) {
            setCycleDuration(cycle);
        }

    }

    // still frames for snapshots
    static final String STILL_PROPERTY = "mobilefx.testing.stillProgress";

}

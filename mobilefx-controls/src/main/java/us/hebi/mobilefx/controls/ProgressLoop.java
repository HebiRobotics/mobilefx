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
 * The endless cycle of the progress skins and of the skeleton's shimmer. It runs while the control is indeterminate
 * or the skeleton shimmers, while visible with its parents, and in a showing window. The progress also runs under
 * reduced motion, as UIKit's do. Material's do as well. Otherwise the skin shows a still frame. A running animation
 * holds its skin, so the animation stops as soon as the control leaves the scene. Out of sight, such as scrolled away,
 * the parts stay where they are until the control shows again.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class ProgressLoop {

    /**
     * @param onFrame places the parts, in every pulse while running and when the state changes
     */
    ProgressLoop(ProgressIndicator control, Duration cycle, Runnable onFrame) {
        this(control, control.indeterminateProperty(), cycle, onFrame);
    }

    /**
     * @param running in place of a progress indicator's indeterminate state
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
                // a frame out of sight still repaints the whole scene, 11 ms of the render thread on the S20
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
        // the skin places its parts in its first layout, as it is not done constructing yet
        playOrStop();
    }

    /**
     * Of the cycle from 0 to 1, only meaningful while running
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
     * Another cycle from its start, such as for another motion scheme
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

    // Within the scene and every clip above it, such as not scrolled out of a ScrollPane's viewport. In primitives, as
    // it runs in every pulse.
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

    // the scene's box around the node's bounds as minX, minY, maxX, maxY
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

    // as Bounds.intersects, where edges that touch count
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
    // a change listener, as the fluent binding would not report a second invalidation without a read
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

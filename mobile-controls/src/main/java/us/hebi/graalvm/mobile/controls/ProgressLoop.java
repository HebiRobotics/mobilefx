package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * The endless cycle of the progress skins: runs while the control is indeterminate, visible with its
 * parents and in a showing window, also under reduced motion as UIKit's and Material's do, otherwise the
 * skin shows a still frame. A running animation holds its skin, so it stops as soon as the control leaves the scene.
 * Out of sight, e.g. scrolled away, the parts stay where they are until it shows again.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
final class ProgressLoop {

    /**
     * @param onFrame places the parts, in every pulse while running and when the state changes
     */
    ProgressLoop(ProgressIndicator control, Duration cycle, Runnable onFrame) {
        this.control = control;
        this.onFrame = onFrame;
        transition = new Transition() {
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
        treeVisible = treeVisible(control);
        treeVisible.addListener(update);
        control.indeterminateProperty().addListener(update);
        // the skin places its parts in its first layout, it is not done constructing yet
        playOrStop();
    }

    /**
     * Of the cycle from 0 to 1, only meaningful while running
     */
    double fraction() {
        return fraction;
    }

    boolean isRunning() {
        return transition.getStatus() == Animation.Status.RUNNING;
    }

    void dispose() {
        transition.stop();
        showing.removeListener(update);
        treeVisible.removeListener(update);
        control.indeterminateProperty().removeListener(update);
    }

    // the node and every parent above it, the stock skins' treeShowing without NodeHelper
    private static ObservableValue<Boolean> treeVisible(Node node) {
        return node.visibleProperty().flatMap(visible -> visible
                ? node.parentProperty().flatMap(ProgressLoop::treeVisible).orElse(true)
                : HIDDEN);
    }

    private void update() {
        playOrStop();
        onFrame.run();
    }

    // within the scene and every clip above it, e.g. not scrolled out of a ScrollPane's viewport
    private boolean isInSight() {
        var scene = control.getScene();
        if (scene == null) {
            return false;
        }
        Bounds bounds = control.localToScene(control.getBoundsInLocal());
        for (Node node = control; node != null; node = node.getParent()) {
            if (!node.isVisible() || node.getClip() != null && !node.localToScene(node.getClip().getBoundsInParent()).intersects(bounds)) {
                return false;
            }
        }
        return bounds.intersects(0, 0, scene.getWidth(), scene.getHeight());
    }

    private void playOrStop() {
        if (control.isIndeterminate() && treeVisible.getValue() && showing.getValue() && !Boolean.getBoolean(STILL_PROPERTY)) {
            if (!isRunning()) {
                transition.playFromStart();
            }
        } else {
            transition.stop();
        }
    }

    private final ProgressIndicator control;
    private final Runnable onFrame;
    private final Transition transition;
    // a change listener, the fluent binding would not report a second invalidation without a read
    private final ObservableValue<Boolean> showing;
    private final ObservableValue<Boolean> treeVisible;
    private final ChangeListener<Object> update = (obs, old, value) -> update();
    private double fraction;

    private static final ObservableValue<Boolean> HIDDEN = new ReadOnlyBooleanWrapper(false).getReadOnlyProperty();

    // still frames for snapshots
    static final String STILL_PROPERTY = "mobile.controls.stillProgress";

}

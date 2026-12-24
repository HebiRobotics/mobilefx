package us.hebi.mobilefx.controls;

import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Background;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows a view of the platform in the scene, such as a map or a video. The view is below the scene and is visible
 * through a hole at the position of the node. The style class is native-view.
 * <p>
 * The view follows the node in every frame, snapped to device pixels. It shows while the node is visible, not empty,
 * and in a window that is showing. On the desktop the node is a transparent placeholder.
 * <p>
 * To create a custom native node, extend NativeView and call super(MobileFx.createPeer(...)). The app has to call
 * {@link #close()} when it no longer needs the node. The children of the node are private to NativeView.
 * <p>
 * Similar to UIKitView and AndroidView in Compose.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeView extends Region implements AutoCloseable {

    /**
     * Controls the view of the platform. MobileFx.createPeer in mobilefx-host creates it from a NativeViewHandle of
     * mobilefx-platform.
     */
    public interface Peer {

        /**
         * [scene px]
         */
        void setFrame(double x, double y, double width, double height);

        void setShown(boolean shown);

        void setInteractive(boolean interactive);

        /** The ID of the platform view, 0 for none */
        int getId();

        void close();

    }

    public NativeView(Peer view) {
        this.view = view;
        getStyleClass().add("native-view");
        hole.setManaged(false);
        getChildren().add(hole);
        backgroundProperty().addListener(obs -> updateArcs());
        sceneProperty().addListener((obs, old, scene) -> {
            if (old != null) {
                detach(old);
            }
            if (scene != null) {
                attach(scene);
            }
        });
    }

    /**
     * Whether the platform view gets the touches on it. If false, all touches on the view go to JavaFX. True by
     * default.
     */
    public final BooleanProperty interactiveProperty() {
        return interactive;
    }

    public final boolean isInteractive() {
        return interactive.get();
    }

    public final void setInteractive(boolean value) {
        interactive.set(value);
    }

    /**
     * Whether screen readers can enter the content of the platform view, e.g., for a web page or a map. If false, the
     * view is a single element that is read with the accessibleText of the node, e.g., for a video or a camera preview.
     * False by default.
     */
    public final BooleanProperty nativeAccessibilityProperty() {
        return nativeAccessibility;
    }

    public final boolean isNativeAccessibility() {
        return nativeAccessibility.get();
    }

    public final void setNativeAccessibility(boolean value) {
        nativeAccessibility.set(value);
    }

    /** The ID of the platform view, 0 if there is none or if the node is closed */
    public final int getNativeId() {
        return closed ? 0 : view.getId();
    }

    public final boolean isClosed() {
        return closed;
    }

    /**
     * Removes the platform view and closes the handle. The node stays in the scene but no longer shows anything. This
     * has to be called on the FX thread, and calling it again has no effect.
     */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        if (getScene() != null) {
            detach(getScene());
        }
        closed = true;
        hole.setVisible(false);
        view.close();
    }

    /** Hides the holes of all native views in the node for a snapshot. The returned action shows them again. */
    static Runnable hideHoles(Node node) {
        var hidden = new ArrayList<Node>();
        hideHoles(node, hidden);
        return () -> hidden.forEach(shape -> shape.setVisible(true));
    }

    private static void hideHoles(Node node, List<Node> hidden) {
        if (node instanceof NativeView view) {
            for (Node shape : new Node[]{view.hole, view.outerHole}) {
                if (shape != null && shape.isVisible()) {
                    shape.setVisible(false);
                    hidden.add(shape);
                }
            }
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                hideHoles(child, hidden);
            }
        }
    }

    // the hole is placed in every pulse and not during layout
    @Override
    protected void layoutChildren() {
    }

    private void attach(Scene scene) {
        if (closed) {
            return;
        }
        scene.addPostLayoutPulseListener(pulse);
        view.setInteractive(isInteractive());
        holds = CacheSuspension.suspendCaches(this);
        root = MobileRoot.of(this);
        outerHole = root == null ? null : MobileTheme.createOuterHole(hole, root);
        if (outerHole != null) {
            root.addOuterHole(outerHole, this);
            hole.localToSceneTransformProperty().addListener(onHoleChanged);
            hole.layoutBoundsProperty().addListener(onHoleChanged);
            hole.arcWidthProperty().addListener(onHoleChanged);
            hole.arcHeightProperty().addListener(onHoleChanged);
            updateOuterHole();
        }
    }

    private void detach(Scene scene) {
        scene.removePostLayoutPulseListener(pulse);
        CacheSuspension.resumeCaches(holds);
        holds = List.of();
        if (outerHole != null) {
            hole.localToSceneTransformProperty().removeListener(onHoleChanged);
            hole.layoutBoundsProperty().removeListener(onHoleChanged);
            hole.arcWidthProperty().removeListener(onHoleChanged);
            hole.arcHeightProperty().removeListener(onHoleChanged);
            // Removes the outer hole after the current change of the root. That change may be the one that removes this
            // view from the children, and removing the outer hole at the same time would remove the wrong child.
            var removed = outerHole;
            var from = root;
            removed.setVisible(false);
            from.runAfterNextLayout(() -> from.removeOuterHole(removed));
            outerHole = null;
        }
        root = null;
        setShown(false);
    }

    private void onPulse() {
        if (closed) {
            return;
        }
        Window window = getScene().getWindow();
        boolean show = window != null && window.isShowing() && isTreeVisible() && getWidth() > 0 && getHeight() > 0;
        if (show) {
            // The origin and the size are snapped separately. The size only depends on the scale and not on the moving
            // edges, so scrolling never resizes the view (MKMapView fits the map again on a resize).
            Bounds bounds = localToScene(new BoundingBox(0, 0, getWidth(), getHeight()));
            Transform toScene = getLocalToSceneTransform();
            double scaleX = window.getRenderScaleX();
            double scaleY = window.getRenderScaleY();
            var snapped = new BoundingBox(snap(bounds.getMinX(), scaleX), snap(bounds.getMinY(), scaleY),
                    snap(getWidth() * Math.abs(toScene.getMxx()), scaleX), snap(getHeight() * Math.abs(toScene.getMyy()), scaleY));
            Bounds local = sceneToLocal(snapped);
            hole.setX(local.getMinX());
            hole.setY(local.getMinY());
            hole.setWidth(local.getWidth());
            hole.setHeight(local.getHeight());
            if (!snapped.equals(frame)) {
                frame = snapped;
                view.setFrame(snapped.getMinX(), snapped.getMinY(), snapped.getWidth(), snapped.getHeight());
            }
        }
        setShown(show);
    }

    private void setShown(boolean show) {
        if (!show) {
            frame = null;
        }
        if (show != shown) {
            shown = show;
            view.setShown(show);
        }
    }

    private boolean isTreeVisible() {
        for (Node node = this; node != null; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static double snap(double value, double scale) {
        return Math.round(value * scale) / scale;
    }

    // uses the corner radius of the first fill if all corners are the same
    private void updateArcs() {
        double radius = 0;
        Background background = getBackground();
        if (background != null && !background.getFills().isEmpty()) {
            CornerRadii radii = background.getFills().getFirst().getRadii();
            if (radii.isUniform() && !radii.isTopLeftHorizontalRadiusAsPercentage()) {
                radius = radii.getTopLeftHorizontalRadius();
            }
        }
        hole.setArcWidth(2 * radius);
        hole.setArcHeight(2 * radius);
    }

    // copies the hole to the outer hole in the coordinates of the root
    private void updateOuterHole() {
        Bounds bounds = root.sceneToLocal(Nodes.getSceneBounds(hole));
        Transform transform = hole.getLocalToSceneTransform();
        outerHole.setX(bounds.getMinX());
        outerHole.setY(bounds.getMinY());
        outerHole.setWidth(bounds.getWidth());
        outerHole.setHeight(bounds.getHeight());
        outerHole.setArcWidth(hole.getArcWidth() * Math.hypot(transform.getMxx(), transform.getMyx()));
        outerHole.setArcHeight(hole.getArcHeight() * Math.hypot(transform.getMxy(), transform.getMyy()));
    }

    private final Peer view;
    private final Rectangle hole = MobileTheme.createHole();
    private final BooleanProperty interactive = new SimpleBooleanProperty(this, "interactive", true) {
        @Override
        protected void invalidated() {
            hole.setMouseTransparent(!get());
            if (getScene() != null && !closed) {
                view.setInteractive(get());
            }
        }
    };
    private final BooleanProperty nativeAccessibility = new SimpleBooleanProperty(this, "nativeAccessibility");
    private final Runnable pulse = this::onPulse;
    private final InvalidationListener onHoleChanged = obs -> updateOuterHole();
    private List<Node> holds = List.of();
    private MobileRoot root;
    private Rectangle outerHole;
    private Bounds frame;
    private boolean shown;
    private boolean closed;

}

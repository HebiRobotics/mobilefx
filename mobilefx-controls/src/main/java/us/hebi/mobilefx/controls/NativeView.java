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
 * NativeView: a view of the platform shown in the scene, after Compose's UIKitView and AndroidView, with the style
 * class native-view. The view sits below the scene and shows through a hole at the node's place. It follows the node
 * every frame in scene px snapped to device pixels. It shows while the node is in a showing window, visible, and not
 * empty. On the desktop it is a transparent placeholder.
 * <p>
 * An app writes its own native node by extending NativeView with super(MobileFx.handleOf(...)) and closes the node with
 * close(). The node's children are private to NativeView.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public class NativeView extends Region implements AutoCloseable {

    /**
     * The platform's side, such as a NativeViewHandle of mobilefx-platform through MobileFx.handleOf of mobilefx-host
     */
    public interface Handle {

        /**
         * [scene px]
         */
        void setFrame(double x, double y, double width, double height);

        void setShown(boolean shown);

        void setInteractive(boolean interactive);

        /** The platform's id of the view, 0 for none */
        int getId();

        void close();

    }

    public NativeView(Handle view) {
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
     * Whether the platform's view gets the touches on it, true by default. False gives JavaFX every touch on the view.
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
     * True if screen readers enter the platform view's own content (a web page, a map). False by default, for one
     * element read with the node's accessibleText (a video, a camera preview).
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

    /** The platform's id of the view, 0 for none and once closed */
    public final int getNativeId() {
        return closed ? 0 : view.getId();
    }

    public final boolean isClosed() {
        return closed;
    }

    /** Takes the view out of the scene and closes the handle once, on the FX thread. A closed node shows nothing. */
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

    /** Hides the holes and cuts of the views in the node for a snapshot, shown again by the returned restore */
    static Runnable hideHoles(Node node) {
        var hidden = new ArrayList<Node>();
        hideHoles(node, hidden);
        return () -> hidden.forEach(shape -> shape.setVisible(true));
    }

    private static void hideHoles(Node node, List<Node> hidden) {
        if (node instanceof NativeView view) {
            for (Node shape : new Node[]{view.hole, view.cut}) {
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

    // the hole is placed per pulse
    @Override
    protected void layoutChildren() {
    }

    private void attach(Scene scene) {
        if (closed) {
            return;
        }
        scene.addPostLayoutPulseListener(pulse);
        view.setInteractive(isInteractive());
        holds = CacheHolds.hold(this);
        root = MobileRoot.of(this);
        cut = root == null ? null : MobileTheme.newCut(hole, root);
        if (cut != null) {
            root.addCut(cut, this);
            hole.localToSceneTransformProperty().addListener(follow);
            hole.layoutBoundsProperty().addListener(follow);
            hole.arcWidthProperty().addListener(follow);
            hole.arcHeightProperty().addListener(follow);
            follow();
        }
    }

    private void detach(Scene scene) {
        scene.removePostLayoutPulseListener(pulse);
        CacheHolds.release(holds);
        holds = List.of();
        if (cut != null) {
            hole.localToSceneTransformProperty().removeListener(follow);
            hole.layoutBoundsProperty().removeListener(follow);
            hole.arcWidthProperty().removeListener(follow);
            hole.arcHeightProperty().removeListener(follow);
            // Out after the root's change, which may be the one that takes this view out of its children. There a
            // removal of the cut would remove the wrong child.
            var removed = cut;
            var from = root;
            removed.setVisible(false);
            from.afterNextLayout(() -> from.removeCut(removed));
            cut = null;
        }
        root = null;
        setShown(false);
    }

    private void pulse() {
        if (closed) {
            return;
        }
        Window window = getScene().getWindow();
        boolean show = window != null && window.isShowing() && isTreeVisible() && getWidth() > 0 && getHeight() > 0;
        if (show) {
            // Origin and size snapped separately, the size from the scale and not the moving edges. So a scroll never
            // resizes the view (MKMapView refits on a resize).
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

    // the first fill's corners if all are the same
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

    // the cut's copy of the hole in the root's coordinates
    private void follow() {
        Bounds bounds = root.sceneToLocal(Nodes.sceneBounds(hole));
        Transform transform = hole.getLocalToSceneTransform();
        cut.setX(bounds.getMinX());
        cut.setY(bounds.getMinY());
        cut.setWidth(bounds.getWidth());
        cut.setHeight(bounds.getHeight());
        cut.setArcWidth(hole.getArcWidth() * Math.hypot(transform.getMxx(), transform.getMyx()));
        cut.setArcHeight(hole.getArcHeight() * Math.hypot(transform.getMxy(), transform.getMyy()));
    }

    private final Handle view;
    private final Rectangle hole = MobileTheme.newHole();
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
    private final Runnable pulse = this::pulse;
    private final InvalidationListener follow = obs -> follow();
    private List<Node> holds = List.of();
    private MobileRoot root;
    private Rectangle cut;
    private Bounds frame;
    private boolean shown;
    private boolean closed;

}

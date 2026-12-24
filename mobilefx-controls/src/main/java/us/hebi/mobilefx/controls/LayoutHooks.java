package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;

/**
 * Runs hooks of a control before and after the layout. The hooks are on the {@link MobileRoot} above the control, or on
 * the scene if there is no root, e.g., in a Popup or a plain desktop scene. They move along if the node gets another
 * scene.
 * <p>
 * The pre-layout hook also runs once when the node is added to a scene, because this may happen after the pre-layout
 * listeners of the pulse.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
final class LayoutHooks {

    /**
     * @param pre  before the CSS pass, may be null
     * @param post after the layout pass, may be null
     */
    static void install(Node node, Runnable pre, Runnable post) {
        var hooks = new LayoutHooks(pre, post);
        node.sceneProperty().addListener((obs, old, scene) -> hooks.attach(node, scene));
        hooks.attach(node, node.getScene());
    }

    private LayoutHooks(Runnable pre, Runnable post) {
        this.pre = pre;
        this.post = post;
    }

    // also called for a move to another root, because the node leaves the scene and joins it again
    private void attach(Node node, Scene scene) {
        detach();
        if (scene == null) {
            return;
        }
        root = MobileRoot.of(node);
        if (root != null) {
            if (pre != null) {
                root.addPreLayoutHook(pre);
            }
            if (post != null) {
                root.addPostLayoutHook(post);
            }
        } else {
            this.scene = scene;
            if (pre != null) {
                scene.addPreLayoutPulseListener(pre);
            }
            if (post != null) {
                scene.addPostLayoutPulseListener(post);
            }
        }
        if (pre != null && (root == null || root.hasRunHooksFor(scene))) {
            pre.run();
        }
    }

    private void detach() {
        if (root != null) {
            if (pre != null) {
                root.removePreLayoutHook(pre);
            }
            if (post != null) {
                root.removePostLayoutHook(post);
            }
            root = null;
        }
        if (scene != null) {
            if (pre != null) {
                scene.removePreLayoutPulseListener(pre);
            }
            if (post != null) {
                scene.removePostLayoutPulseListener(post);
            }
            scene = null;
        }
    }

    private final Runnable pre;
    private final Runnable post;
    // where the hooks are installed, only one of the two is set
    private MobileRoot root;
    private Scene scene;

}

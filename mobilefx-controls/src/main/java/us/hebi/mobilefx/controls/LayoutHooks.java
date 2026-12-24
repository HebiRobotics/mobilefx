package us.hebi.mobilefx.controls;

import javafx.scene.Node;
import javafx.scene.Scene;

/**
 * A control's pre- and post-layout hooks on the {@link MobileRoot} above it, or on its scene without a root, such as
 * in a Popup or a plain desktop scene. They follow the node from scene to scene. The pre-layout hook also runs once
 * when the node gets a scene, which may be after that pulse's pre-layout listeners.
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

    // a move between roots takes the node out of the scene and back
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
    // the one the hooks are on, else null
    private MobileRoot root;
    private Scene scene;

}

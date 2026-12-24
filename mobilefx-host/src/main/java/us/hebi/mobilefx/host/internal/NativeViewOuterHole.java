package us.hebi.mobilefx.host.internal;

import com.sun.javafx.geom.RectBounds;
import com.sun.javafx.geom.RoundRectangle2D;
import com.sun.javafx.geom.transform.Affine3D;
import com.sun.javafx.geom.transform.BaseTransform;
import com.sun.javafx.scene.NodeHelper;
import com.sun.javafx.scene.shape.RectangleHelper;
import com.sun.javafx.sg.prism.NGGroup;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.javafx.sg.prism.NGRectangle;
import com.sun.prism.CompositeMode;
import com.sun.prism.Graphics;
import com.sun.scenario.effect.Blend;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.mobilefx.controls.MobileRoot;

import java.util.ArrayList;
import java.util.List;

/**
 * A copy of a {@link NativeViewHole} in the root above the content. If an ancestor of the hole renders into a texture,
 * the hole erases only the texture, so this copy erases the frame.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
public final class NativeViewOuterHole extends Rectangle {

    public NativeViewOuterHole(Rectangle hole, MobileRoot root) {
        this.hole = hole;
        this.root = root;
        Helper.install(this);
        setFill(Color.BLACK);
    }

    // Returns the combined opacity of the ancestors if Prism renders one of them into a texture, and fills the path
    // from the hole up. The reasons for a texture are a cache, an effect, a blend mode, a shaped clip, and the opacity
    // of a group. Returns 0 without a texture, because the hole then erased the frame itself
    static float computeOpacity(NGNode hole, NGNode root, List<NGNode> path) {
        float opacity = 1;
        boolean textured = false;
        NGNode node = hole;
        for (; node != null && node != root; node = node.getParent()) {
            if (!node.isVisible()) {
                return 0;
            }
            path.add(node);
            opacity *= node.getOpacity();
            textured |= node.getCacheFilter() != null || node.getEffectFilter() != null
                    || node.getNodeBlendMode() != null && node.getNodeBlendMode() != Blend.Mode.SRC_OVER
                    || node.getClipNode() != null && !isRectangle(node.getClipNode())
                    || node instanceof NGGroup && node.getOpacity() < 1;
        }
        return node == null || !textured || opacity <= 0 ? 0 : opacity;
    }

    // The same as the fast rectangle clip of Prism, but without its fill and transform checks (NGRectangle.isRectClip)
    private static boolean isRectangle(NGNode clip) {
        return clip instanceof NGRectangle rectangle && rectangle.getShape() instanceof RoundRectangle2D shape
                && shape.arcWidth == 0 && shape.arcHeight == 0 && clip.getClipNode() == null
                && clip.getEffectFilter() == null && clip.getOpacity() == 1;
    }

    private static final class Helper extends RectangleHelper {

        static void install(NativeViewOuterHole outerHole) {
            setHelper(outerHole, INSTANCE);
        }

        @Override
        protected NGNode createPeerImpl(Node node) {
            NativeViewOuterHole outerHole = (NativeViewOuterHole) node;
            return new Peer(NodeHelper.getPeer(outerHole.hole), NodeHelper.getPeer(outerHole.root));
        }

        private static final Helper INSTANCE = new Helper();

    }

    // Reads the peers of the hole on the render thread after the sync, as the render method of NGNode reads its
    // children
    private static final class Peer extends NGRectangle {

        Peer(NGNode hole, NGNode root) {
            this.hole = hole;
            this.root = root;
        }

        @Override
        protected void renderContent(Graphics g) {
            List<NGNode> path = new ArrayList<>();
            float opacity = computeOpacity(hole, root, path);
            if (opacity == 0) {
                return;
            }
            com.sun.javafx.geom.Rectangle previousClip = g.getClipRect();
            com.sun.javafx.geom.Rectangle clip = computeVisibleRect(path, g.getTransformNoClone(), previousClip);
            if (clip != null && clip.isEmpty()) {
                return;
            }
            CompositeMode previous = g.getCompositeMode();
            float alpha = g.getExtraAlpha();
            if (clip != null) {
                g.setClipRect(clip);
            }
            g.setCompositeMode(CompositeMode.DST_OUT);
            g.setExtraAlpha(alpha * opacity);
            try {
                super.renderContent(g);
            } finally {
                g.setExtraAlpha(alpha);
                g.setCompositeMode(previous);
                g.setClipRect(previousClip);
            }
        }

        // The device rect that the clips of the ancestors leave of the frame. A shaped clip counts with its bounds. One
        // example is the viewport of a ScrollPane, which clips the hole while the content scrolls
        private static com.sun.javafx.geom.Rectangle computeVisibleRect(List<NGNode> path, BaseTransform rootToDevice,
                com.sun.javafx.geom.Rectangle frame) {
            Affine3D transform = new Affine3D(rootToDevice);
            com.sun.javafx.geom.Rectangle visible = frame;
            for (int i = path.size() - 1; i >= 0; i--) {
                NGNode node = path.get(i);
                transform.concatenate(node.getTransform());
                NGNode clipNode = node.getClipNode();
                if (clipNode != null) {
                    Affine3D clipTransform = new Affine3D(transform);
                    clipTransform.concatenate(clipNode.getTransform());
                    var clip = new com.sun.javafx.geom.Rectangle(clipNode.getContentBounds(new RectBounds(), clipTransform));
                    if (visible != null) {
                        clip.intersectWith(visible);
                    }
                    visible = clip;
                }
            }
            return visible;
        }

        // false, otherwise the search of Prism for a render root would skip the content below the outer hole
        @Override
        protected boolean supportsOpaqueRegions() {
            return false;
        }

        private final NGNode hole;
        private final NGNode root;

    }

    private final Rectangle hole;
    private final MobileRoot root;

}

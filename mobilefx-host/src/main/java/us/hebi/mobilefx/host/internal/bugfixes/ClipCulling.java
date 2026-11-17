/*
 * Parts copied from OpenJFX, Copyright (c) Oracle and/or its affiliates. GPL 2 with the Classpath Exception, see
 * mobilefx-host/LICENSE.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.geom.BaseBounds;
import com.sun.javafx.geom.RectBounds;
import com.sun.javafx.geom.Rectangle;
import com.sun.javafx.geom.transform.BaseTransform;
import com.sun.javafx.logging.PulseLogger;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.javafx.sg.prism.NGPerspectiveCamera;
import com.sun.prism.Graphics;
import com.sun.prism.impl.BaseGraphics;
import us.hebi.mobilefx.host.diagnostics.RenderCounters;
import us.hebi.mobilefx.host.internal.diagnostics.RenderCounts;

import static com.sun.javafx.logging.PulseLogger.PULSE_LOGGING_ENABLED;

/**
 * A fully dirty frame draws every node, also those far outside the clip. Prism culls a child only by the pre-cull
 * bits of the dirty regions (javafx.graphics com/sun/javafx/sg/prism/NGNode.java:1380-1410 in jfx 27), and only
 * under a parent that a dirty region cuts: NGNode.doRender() (:1983-2003) turns culling off below a parent that a
 * region contains, and ViewPainter.paintImpl() (com/sun/javafx/tk/quantum/ViewPainter.java:258-263, :326-329) has
 * no regions at all for a full repaint. NGNode.render() (:1944) then draws each node. A scrolling full-screen
 * viewport on iOS thus drew all rows of the page on every frame, 3.7 ms of paint for 600 rows on the iPhone, 1.2 ms
 * with the fix.
 * <p>
 * The fix skips a node whose complete bounds in device space miss the graphics' clip rect. It keeps upstream's
 * drawing where the test could be wrong: no clip, empty or 3D bounds, a transform that is not 2D, a perspective
 * camera (whose projection the transform leaves out, see ViewPainter.adjustPerspective()) and graphics other than
 * the shader pipelines. Cache builds skip the test, CacheFilterCulling already culls their children against the
 * cache image. This only fixes native images, JVM runs keep the bug. RenderCounts keeps its node stack here, since
 * native-image allows one substitution of render(), so it needs its own once this bugfix is deleted.
 * TODO: delete once fixed upstream
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public final class ClipCulling {

    // render thread only
    private static final RectBounds TEMP_BOUNDS = new RectBounds();
    static boolean cacheBuild;

    @TargetClass(className = "com.sun.javafx.sg.prism.NGNode")
    static final class Target_NGNode {

        @Alias
        private boolean visible;

        @Alias
        private float opacity;

        @Alias
        protected native void doRender(Graphics g);

        @Substitute
        public void render(Graphics g) {
            if (PULSE_LOGGING_ENABLED) {
                PulseLogger.incrementCounter("Nodes visited during render");
            }

            // If it isn't visible, then punt
            if (!visible || opacity == 0f) return;

            if (outsideClip((NGNode) (Object) this, g)) {
                return;
            }

            // We know that we are going to render this node, so we call the
            // doRender method, which subclasses implement to do the actual
            // rendering work.
            if (RenderCounters.isEnabled()) {
                RenderCounts.enter((NGNode) (Object) this);
                try {
                    doRender(g);
                } finally {
                    RenderCounts.exit();
                }
            } else {
                doRender(g);
            }
        }

    }

    static boolean outsideClip(NGNode node, Graphics g) {
        Rectangle clip = g.getClipRectNoClone();
        if (clip == null || cacheBuild || !(g instanceof BaseGraphics graphics)
                || graphics.getCameraNoClone() instanceof NGPerspectiveCamera) {
            return false;
        }
        BaseTransform tx = g.getTransformNoClone();
        return tx.is2D() && misses(node.getCompleteBounds(TEMP_BOUNDS, tx), clip);
    }

    /** True if 2D bounds in device space cover no pixel of the clip */
    static boolean misses(BaseBounds bounds, Rectangle clip) {
        if (bounds.getBoundsType() != BaseBounds.BoundsType.RECTANGLE || bounds.isEmpty()) {
            return false;
        }
        return bounds.getMaxX() <= clip.x || bounds.getMinX() >= clip.x + clip.width
                || bounds.getMaxY() <= clip.y || bounds.getMinY() >= clip.y + clip.height;
    }

    private ClipCulling() {
    }

}

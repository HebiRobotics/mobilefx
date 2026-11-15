package us.hebi.mobilefx.host.internal.diagnostics;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.geom.RectBounds;
import com.sun.javafx.geom.Shape;
import com.sun.javafx.geom.transform.BaseTransform;
import com.sun.javafx.logging.PulseLogger;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.prism.BasicStroke;
import com.sun.prism.Graphics;
import com.sun.prism.impl.shape.MaskData;
import com.sun.prism.impl.shape.ShapeRasterizer;
import com.sun.scenario.effect.FilterContext;
import com.sun.scenario.effect.Filterable;
import com.sun.scenario.effect.impl.ImagePool;
import com.sun.scenario.effect.impl.PoolFilterable;
import com.sun.scenario.effect.impl.Renderer;

import java.util.function.BooleanSupplier;

import static com.sun.javafx.logging.PulseLogger.PULSE_LOGGING_ENABLED;

/**
 * Feeds {@link RenderCounts} in images built with -Dmobilefx.renderCounters=true. The bodies are copies of
 * javafx.graphics in jfx 27 with one counter call each:
 * <ul>
 * <li>NGNode.render() (com/sun/javafx/sg/prism/NGNode.java:1944) keeps the node stack</li>
 * <li>ShapeUtil.rasterizeShape() (com/sun/prism/impl/shape/ShapeUtil.java:46) counts software masks</li>
 * <li>Renderer.getCompatibleImage() (com/sun/scenario/effect/impl/Renderer.java:145) counts every offscreen</li>
 * <li>Effect.getCompatibleImage() (com/sun/scenario/effect/Effect.java:478) counts node effect offscreens</li>
 * </ul>
 * Cache rebuilds are counted in CacheFilterCulling, which already substitutes CacheFilter.renderNodeToCache().
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
final class RenderCountersHooks {

    static final class Enabled implements BooleanSupplier {

        @Override
        public boolean getAsBoolean() {
            return Boolean.getBoolean("mobilefx.renderCounters");
        }

    }

    @TargetClass(className = "us.hebi.mobilefx.host.diagnostics.RenderCounters", onlyWith = Enabled.class)
    static final class Target_RenderCounters {

        @Substitute
        public static boolean isEnabled() {
            return true;
        }

    }

    @TargetClass(className = "com.sun.javafx.sg.prism.NGNode", onlyWith = Enabled.class)
    static final class Target_NGNode {

        @Alias
        private boolean visible;

        @Alias
        private float opacity;

        @Alias
        protected native void doRender(Graphics g);

        @Substitute
        public final void render(Graphics g) {
            if (PULSE_LOGGING_ENABLED) {
                PulseLogger.incrementCounter("Nodes visited during render");
            }
            if (!visible || opacity == 0f) return;
            RenderCounts.enter((NGNode) (Object) this);
            try {
                doRender(g);
            } finally {
                RenderCounts.exit();
            }
        }

    }

    @TargetClass(className = "com.sun.prism.impl.shape.ShapeUtil", onlyWith = Enabled.class)
    static final class Target_ShapeUtil {

        @Alias
        private static ShapeRasterizer shapeRasterizer;

        @Substitute
        public static MaskData rasterizeShape(Shape shape, BasicStroke stroke, RectBounds xformBounds,
                BaseTransform xform, boolean close, boolean antialiasedShape) {
            MaskData md = shapeRasterizer.getMaskData(shape, stroke, xformBounds, xform, close, antialiasedShape);
            RenderCounts.mask(stroke != null, stroke != null && stroke.getDashArray() != null,
                    md.getWidth(), md.getHeight());
            return md;
        }

    }

    @TargetClass(className = "com.sun.scenario.effect.impl.Renderer", onlyWith = Enabled.class)
    static final class Target_Renderer {

        @Alias
        private ImagePool imagePool;

        @Substitute
        public PoolFilterable getCompatibleImage(int w, int h) {
            RenderCounts.offscreen(w, h);
            return imagePool.checkOut((Renderer) (Object) this, w, h);
        }

    }

    @TargetClass(className = "com.sun.scenario.effect.Effect", onlyWith = Enabled.class)
    static final class Target_Effect {

        @Substitute
        public static Filterable getCompatibleImage(FilterContext fctx, int w, int h) {
            RenderCounts.nodeOffscreen(w, h);
            return Renderer.getRenderer(fctx).getCompatibleImage(w, h);
        }

    }

    private RenderCountersHooks() {
    }

}

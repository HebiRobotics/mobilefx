/*
 * Parts copied from OpenJFX, Copyright (c) Oracle and/or its affiliates. GPL 2 with the Classpath Exception, see
 * mobilefx-host/LICENSE.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.PlatformUtil;
import com.sun.javafx.application.PlatformImpl;
import com.sun.javafx.geom.Path2D;
import com.sun.javafx.logging.PulseLogger;
import com.sun.javafx.sg.prism.NGNode;
import com.sun.prism.Graphics;
import com.sun.prism.paint.Color;
import com.sun.prism.paint.Paint;
import javafx.geometry.Insets;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;

import java.util.List;

import static com.sun.javafx.logging.PulseLogger.PULSE_LOGGING_ENABLED;

/**
 * A background fill whose corners are not all equal is rasterized as a path on every frame. The fill loop in
 * NGRegion.renderBackgroundRectanglesDirectly() (javafx.graphics com/sun/javafx/sg/prism/NGRegion.java:1082 in
 * jfx 27) has fast paths only for uniform radii and otherwise fills createPath() (:1135), which on ES2 means Marlin
 * on the CPU plus a mask texture upload of the fill's size (JDK-8090743, open). The first and last rows of a list
 * group (26 26 0 0 / 0 0 26 26 on iOS, 16 16 4 4 / 4 4 16 16 on Android) took that path and halved the frame
 * rate of the sampler's overview on the iPhone.
 * <p>
 * The fix draws opaque color fills with circular radii that pair up per edge as overlapping bands. Both top corners R
 * and both bottom corners r (Android's M3 segmented rows) become a top round rect of height 2R, a bottom round rect
 * of height 2r and a plain rect in between that covers their inner rounded corners. Both left corners L and both
 * right corners r (M3 slider tracks) become the same bands from left to right. It also skips fully transparent color
 * fills, the TODO at :1097. Everything else keeps the path. This only fixes native images, JVM runs keep the bug.
 * TODO: delete once fixed upstream or in the jfx fork
 *
 * @author Florian Enner
 * @since 24 Oct 2026
 */
public final class RegionEdgeRadii {

    @TargetClass(className = "com.sun.javafx.sg.prism.NGRegion")
    static final class Target_NGRegion {

        @Alias
        private Background background;

        @Alias
        static native Paint getPlatformPaint(javafx.scene.paint.Paint paint);

        @Alias
        private native CornerRadii getNormalizedFillRadii(int index);

        @Alias
        private native Path2D createPath(float width, float height, float t, float l, float bo, float ro,
                CornerRadii radii);

        @Substitute
        private void renderBackgroundRectanglesDirectly(Graphics g, float width, float height) {
            final List<BackgroundFill> fills = background.getFills();
            for (int i = 0, max = fills.size(); i < max; i++) {
                final BackgroundFill fill = fills.get(i);
                final Insets insets = fill.getInsets();
                final float t = (float) insets.getTop(),
                        l = (float) insets.getLeft(),
                        b = (float) insets.getBottom(),
                        r = (float) insets.getRight();
                float w = width - l - r;
                float h = height - t - b;
                if (w > 0 && h > 0) {
                    final Paint paint = getPlatformPaint(fill.getFill());
                    if (isTransparent(paint)) {
                        continue;
                    }
                    g.setPaint(paint);
                    final CornerRadii radii = getNormalizedFillRadii(i);
                    if (radii.isUniform() &&
                            !(!PlatformImpl.isCaspian() && !(PlatformUtil.isEmbedded() || PlatformUtil.isIOS()) && radii.getTopLeftHorizontalRadius() > 0 && radii.getTopLeftHorizontalRadius() <= 4)) {
                        float tlhr = (float) radii.getTopLeftHorizontalRadius();
                        float tlvr = (float) radii.getTopLeftVerticalRadius();
                        if (tlhr == 0 && tlvr == 0) {
                            g.fillRect(l, t, w, h);
                        } else {
                            float arcWidth = tlhr + tlhr;
                            float arcHeight = tlvr + tlvr;
                            if (arcWidth > w) arcWidth = w;
                            if (arcHeight > h) arcHeight = h;
                            g.fillRoundRect(l, t, w, h, arcWidth, arcHeight);
                        }
                    } else if (!fillEdgeRadii(g, paint, l, t, w, h, radii)) {
                        if (PULSE_LOGGING_ENABLED) {
                            PulseLogger.incrementCounter("NGRegion renderBackgrounds slow path");
                            PulseLogger.addMessage("Slow background path for " + ((NGNode) (Object) this).getName());
                        }
                        g.fill(createPath(width, height, t, l, b, r, radii));
                    }
                }
            }
        }

    }

    static boolean isTransparent(Paint paint) {
        return paint.getType() == Paint.Type.COLOR && ((Color) paint).getAlpha() == 0;
    }

    // The bands overlap, so only opaque colors: translucent fills would double up, gradients would map per band
    static boolean fillEdgeRadii(Graphics g, Paint paint, float x, float y, float w, float h, CornerRadii radii) {
        if (paint.getType() != Paint.Type.COLOR || !paint.isOpaque()) {
            return false;
        }
        return fillTopBottomRadii(g, x, y, w, h, radii) || fillLeftRightRadii(g, x, y, w, h, radii);
    }

    static boolean fillTopBottomRadii(Graphics g, float x, float y, float w, float h, CornerRadii radii) {
        final double top = radii.getTopLeftHorizontalRadius();
        final double bottom = radii.getBottomLeftHorizontalRadius();
        if (!hasCircularCorners(radii, top, top, bottom, bottom)
                || 2 * Math.max(top, bottom) > w || 2 * top + bottom > h || top + 2 * bottom > h) {
            return false;
        }
        final float t = (float) top, b = (float) bottom;
        if (t > 0) {
            g.fillRoundRect(x, y, w, 2 * t, 2 * t, 2 * t);
        }
        if (b > 0) {
            g.fillRoundRect(x, y + h - 2 * b, w, 2 * b, 2 * b, 2 * b);
        }
        g.fillRect(x, y + t, w, h - t - b);
        return true;
    }

    static boolean fillLeftRightRadii(Graphics g, float x, float y, float w, float h, CornerRadii radii) {
        final double left = radii.getTopLeftHorizontalRadius();
        final double right = radii.getTopRightHorizontalRadius();
        if (!hasCircularCorners(radii, left, right, right, left)
                || 2 * Math.max(left, right) > h || 2 * left + right > w || left + 2 * right > w) {
            return false;
        }
        final float l = (float) left, r = (float) right;
        if (l > 0) {
            g.fillRoundRect(x, y, 2 * l, h, 2 * l, 2 * l);
        }
        if (r > 0) {
            g.fillRoundRect(x + w - 2 * r, y, 2 * r, h, 2 * r, 2 * r);
        }
        g.fillRect(x + l, y, w - l - r, h);
        return true;
    }

    static boolean hasCircularCorners(CornerRadii radii, double topLeft, double topRight, double bottomRight,
            double bottomLeft) {
        return radii.getTopLeftHorizontalRadius() == topLeft && radii.getTopLeftVerticalRadius() == topLeft
                && radii.getTopRightHorizontalRadius() == topRight && radii.getTopRightVerticalRadius() == topRight
                && radii.getBottomRightHorizontalRadius() == bottomRight
                && radii.getBottomRightVerticalRadius() == bottomRight
                && radii.getBottomLeftHorizontalRadius() == bottomLeft
                && radii.getBottomLeftVerticalRadius() == bottomLeft;
    }

    private RegionEdgeRadii() {
    }

}

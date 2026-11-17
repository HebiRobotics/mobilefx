/*
 * Parts copied from OpenJFX, Copyright (c) Oracle and/or its affiliates. GPL 2 with the Classpath Exception, see
 * mobilefx-host/LICENSE.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.font.PrismFontFile;
import com.sun.javafx.geom.transform.BaseTransform;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

import java.lang.ref.Reference;

/**
 * Semibold and bold System text loses the right-most pixel column of its glyphs on iOS. CTGlyph.checkBounds()
 * (javafx.graphics com/sun/javafx/font/coretext/CTGlyph.java:94 in jfx 27) sizes the glyph image from
 * CTFontFile.createGlyphBoundingBox() (coretext/CTFontFile.java:194), which reads the box from the glyf table
 * (native-font/coretext.c:985). SF is a variable font whose glyf table holds the regular instance's box for every
 * weight, so heavier weights overflow the 2 px padding (H at 17 pt x3: glyf 32.2 px, bold outline 35.6 px).
 * <p>
 * This takes the outline's box for everything but color glyphs. Not reported upstream yet. This only fixes
 * native images, JVM runs keep the bug.
 * TODO: delete once jfx sizes glyphs of variable fonts from the outline upstream
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public final class IosGlyphBounds {

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CTFontFile")
    static final class Target_CTFontFile {

        @Substitute
        protected int[] createGlyphBoundingBox(int gc) {
            // Size 12 as upstream, so the font can cache the bounds and scale them to the point size
            PrismFontFile file = (PrismFontFile) (Object) this;
            float size = 12;
            Target_CTFontStrike strike = (Target_CTFontStrike) (Object) file.getStrike(size,
                    BaseTransform.IDENTITY_TRANSFORM);
            try {
                long fontRef = strike.getFontRef();
                if (fontRef == 0) return null;
                Target_CGRect rect;
                if (!((Target_PrismFontFile) (Object) this).isCFF() && file.isColorGlyph(gc)) {
                    rect = Target_OS.CTFontGetBoundingRectForGlyphs(fontRef, (short) gc);
                } else {
                    // Not using tx here as the bounds need to be y up
                    long pathRef = Target_OS.CTFontCreatePathForGlyph(fontRef, (short) gc, null);
                    if (pathRef == 0) return null;
                    rect = Target_OS.CGPathGetPathBoundingBox(pathRef);
                    Target_OS.CGPathRelease(pathRef);
                }
                float scale = file.getUnitsPerEm() / size;
                int[] bb = new int[4];
                bb[0] = (int) (Math.round(rect.origin.x * scale));
                bb[1] = (int) (Math.round(rect.origin.y * scale));
                bb[2] = (int) (Math.round((rect.origin.x + rect.size.width) * scale));
                bb[3] = (int) (Math.round((rect.origin.y + rect.size.height) * scale));
                return bb;
            } finally {
                Reference.reachabilityFence(strike);
            }
        }

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.PrismFontFile")
    static final class Target_PrismFontFile {

        @Alias
        protected native boolean isCFF();

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CTFontStrike")
    static final class Target_CTFontStrike {

        @Alias
        native long getFontRef();

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CGRect")
    static final class Target_CGRect {

        @Alias
        Target_CGPoint origin;

        @Alias
        Target_CGSize size;

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CGPoint")
    static final class Target_CGPoint {

        @Alias
        double x;

        @Alias
        double y;

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CGSize")
    static final class Target_CGSize {

        @Alias
        double width;

        @Alias
        double height;

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CGAffineTransform")
    static final class Target_CGAffineTransform {
    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.OS")
    static final class Target_OS {

        @Alias
        static native Target_CGRect CTFontGetBoundingRectForGlyphs(long font, short glyph);

        @Alias
        static native long CTFontCreatePathForGlyph(long font, short glyph, Target_CGAffineTransform matrix);

        @Alias
        static native Target_CGRect CGPathGetPathBoundingBox(long path);

        @Alias
        static native void CGPathRelease(long path);

    }

    private IosGlyphBounds() {
    }

}

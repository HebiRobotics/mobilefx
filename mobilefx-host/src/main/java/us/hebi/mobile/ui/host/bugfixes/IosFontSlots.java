package us.hebi.mobile.ui.host.bugfixes;

import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.CompositeStrike;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.PGFont;
import com.sun.javafx.text.TextRun;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;

/**
 * Bold System text on iOS is drawn with the semibold face. CTGlyphLayout.getFontSlot() (javafx.graphics
 * com/sun/javafx/font/coretext/CTGlyphLayout.java:73 in jfx 27) matches each run's font to the line's font by
 * display name, and CoreText names the weighted members from IosFontWeights differently ("System Font Bold"), so
 * the lookup by name (FallbackResource.java:221) lands on the emphasized System font, SF Semibold on iOS.
 * <p>
 * This keeps the base slot for runs whose font is the line's own font, without a lookup by name. Not reported
 * upstream yet. This only fixes native images, JVM runs keep the bug.
 * TODO: delete once jfx compares the run's font itself upstream, or once IosFontWeights goes
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
public final class IosFontSlots {

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.CTGlyphLayout")
    static final class Target_CTGlyphLayout {

        @Alias
        private native long createCTLine(long fontRef, char[] chars, boolean rtl, int start, int length);

        @Alias
        private native int getFontSlot(long runRef, CompositeFontResource fr, String name, int slot);

        @Substitute
        public void layout(TextRun run, PGFont font, FontStrike strike, char[] text) {
            int baseSlot = 0;
            CompositeFontResource composite = null;
            if (strike instanceof CompositeStrike) {
                composite = (CompositeFontResource) strike.getFontResource();
                baseSlot = ((Target_GlyphLayout) (Object) this).getInitialSlot(composite);
                strike = ((CompositeStrike) strike).getStrikeSlot(baseSlot);
            }
            float size = strike.getSize();
            String fontName = strike.getFontResource().getFullName();
            long fontRef = ((IosGlyphBounds.Target_CTFontStrike) (Object) strike).getFontRef();
            if (fontRef == 0) return;
            boolean rtl = (run.getLevel() & 1) != 0;
            long lineRef = createCTLine(fontRef, text, rtl, run.getStart(), run.getLength());
            if (lineRef == 0) return;
            long runs = Target_OS.CTLineGetGlyphRuns(lineRef);
            if (runs != 0) {
                int glyphCount = (int) Target_OS.CTLineGetGlyphCount(lineRef);
                int[] glyphs = new int[glyphCount];
                float[] positions = new float[glyphCount * 2 + 2];
                int[] indices = new int[glyphCount];
                long runCount = Target_OS.CFArrayGetCount(runs);
                int glyphStart = 0, posStart = 0, indicesStart = 0;
                for (int i = 0; i < runCount; i++) {
                    long runRef = Target_OS.CFArrayGetValueAtIndex(runs, i);
                    if (runRef == 0) continue;
                    int slot = CoreFoundation.hasFont(runRef, fontRef)
                            ? baseSlot : getFontSlot(runRef, composite, fontName, baseSlot);
                    if (slot != -1) {
                        glyphStart += Target_OS.CTRunGetGlyphs(runRef, slot << 24, glyphStart, glyphs);
                    } else {
                        glyphStart += Target_OS.CTRunGetGlyphs(runRef, 0, glyphStart, glyphs);
                    }
                    if (size > 0) {
                        posStart += Target_OS.CTRunGetPositions(runRef, posStart, positions);
                    }
                    indicesStart += Target_OS.CTRunGetStringIndices(runRef, indicesStart, indices);
                }
                if (size > 0) {
                    positions[posStart] = (float) Target_OS.CTLineGetTypographicBounds(lineRef);
                }
                run.shape(glyphCount, glyphs, positions, indices);
            }
            Target_OS.CFRelease(lineRef);
        }

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.text.GlyphLayout")
    static final class Target_GlyphLayout {

        @Alias
        protected native int getInitialSlot(FontResource fr);

    }

    @Platforms(Platform.IOS.class)
    @TargetClass(className = "com.sun.javafx.font.coretext.OS")
    static final class Target_OS {

        @Alias
        static native long kCTFontAttributeName();

        @Alias
        static native long CFArrayGetCount(long theArray);

        @Alias
        static native long CFArrayGetValueAtIndex(long theArray, long idx);

        @Alias
        static native long CFDictionaryGetValue(long theDict, long key);

        @Alias
        static native void CFRelease(long cf);

        @Alias
        static native long CTLineGetGlyphRuns(long line);

        @Alias
        static native long CTLineGetGlyphCount(long line);

        @Alias
        static native double CTLineGetTypographicBounds(long line);

        @Alias
        static native long CTRunGetAttributes(long run);

        @Alias
        static native int CTRunGetGlyphs(long run, int slotMask, int start, int[] buffer);

        @Alias
        static native int CTRunGetStringIndices(long run, int start, int[] buffer);

        @Alias
        static native int CTRunGetPositions(long run, int start, float[] buffer);

    }

    @Platforms(Platform.IOS.class)
    private static final class CoreFoundation {

        // Unannotated methods are not allowed in a substitution class, so this lives here
        static boolean hasFont(long runRef, long fontRef) {
            long runAttrs = Target_OS.CTRunGetAttributes(runRef);
            if (runAttrs == 0) return false;
            long actualFont = Target_OS.CFDictionaryGetValue(runAttrs, Target_OS.kCTFontAttributeName());
            return actualFont != 0 && equal(actualFont, fontRef) != 0;
        }

        @CFunction("CFEqual")
        private static native byte equal(long cf1, long cf2);

        private CoreFoundation() {
        }

    }

    private IosFontSlots() {
    }

}

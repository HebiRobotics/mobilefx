/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.text.GlyphLayout;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

/**
 * Text on Android draws nothing for scripts that join or reorder their letters (Arabic, Hebrew, Thai, Devanagari),
 * for combining marks and for any right-to-left run, and nothing after them in the same run, such as CJK next to
 * Thai. FTFactory.createGlyphLayout() (javafx.graphics com/sun/javafx/font/freetype/FTFactory.java:87-95 in jfx 27)
 * returns HBGlyphLayout, whose layout() only prints "Only simple text supported.": the Android build defines
 * _ENABLE_HARFBUZZ (buildSrc/android.gradle:377) but links no HarfBuzz. PrismTextLayout.shape()
 * (com/sun/javafx/text/PrismTextLayout.java:895) sends every complex run there, so those runs keep no glyphs.
 * <p>
 * This lays complex runs out with Android's own shaper through AndroidShapedLayout, per code point below Android 12.
 * Not reported upstream: jfx has no maintained Android port. This only fixes native images, JVM runs on the desktop
 * shape with Pango, DirectWrite or CoreText as before.
 * TODO: delete once jfx shapes text on Android itself
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidGlyphLayout {

    @Platforms(Platform.ANDROID.class)
    @TargetClass(className = "com.sun.javafx.font.freetype.FTFactory")
    static final class Target_FTFactory {

        @Substitute
        public GlyphLayout createGlyphLayout() {
            return new AndroidShapedLayout(new AndroidShaper());
        }

    }

    private AndroidGlyphLayout() {
    }

}

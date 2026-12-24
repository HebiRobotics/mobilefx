package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.text.GlyphLayout;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

/**
 * Text on Android draws nothing for scripts that join or reorder their letters (Arabic, Hebrew, Thai, Devanagari), for
 * combining marks, and for any right-to-left run. Text after them in the same run is missing too, such as CJK next to
 * Thai.
 * <p>
 * FTFactory.createGlyphLayout() (javafx.graphics com/sun/javafx/font/freetype/FTFactory.java:87-95 in jfx 27) returns
 * HBGlyphLayout, and its layout() only prints "Only simple text supported.". The reason is that the Android build
 * defines _ENABLE_HARFBUZZ (buildSrc/android.gradle:377) but links no HarfBuzz. PrismTextLayout.shape()
 * (com/sun/javafx/text/PrismTextLayout.java:895) sends every complex run to HBGlyphLayout, so these runs have no
 * glyphs.
 * <p>
 * This fix lays out complex runs with the shaper of Android through AndroidShapedLayout, or per code point on Android
 * 11 and older. Not reported upstream, since jfx has no maintained Android port. This only fixes native images. JVM
 * runs on the desktop still shape text with Pango, DirectWrite, or CoreText.
 * TODO: delete once jfx shapes text on Android itself.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class ComplexTextFix {

    @Platforms(Platform.ANDROID.class)
    @TargetClass(className = "com.sun.javafx.font.freetype.FTFactory")
    static final class Target_FTFactory {

        @Substitute
        public GlyphLayout createGlyphLayout() {
            return new AndroidShapedLayout(new AndroidShaper());
        }

    }

    private ComplexTextFix() {
    }

}

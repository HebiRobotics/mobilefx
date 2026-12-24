package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.font.FontFallbackInfo;
import com.sun.javafx.font.FontResource;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

/**
 * Text on Android draws a box for every emoji and for every character that is missing in the font of the app (CJK,
 * symbols).
 * <p>
 * FTFactory.getFallbacks() (javafx.graphics com/sun/javafx/font/freetype/FTFactory.java:138 in jfx 27) only lists
 * fallback fonts on Linux through fontconfig. This code does not treat Android as Linux, so a composite font has no
 * slot after the font of the app. FreeType could also not draw the color emoji fonts of Android (CBDT bitmaps, the
 * emoji font of Samsung).
 * <p>
 * This fix gives every font one fallback slot with AndroidFallbackFont, which draws with the fonts of Android and
 * caches the glyphs. Not reported upstream, since jfx has no maintained Android port. This only fixes native images,
 * and JVM runs keep the box. There is no JVM test of the bridge, only of AndroidFallbackFont.
 * TODO: delete once jfx falls back to Android's fonts itself.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class FontFallbackFix {

    @Platforms(Platform.ANDROID.class)
    @TargetClass(className = "com.sun.javafx.font.freetype.FTFactory")
    static final class Target_FTFactory {

        @Substitute
        public FontFallbackInfo getFallbacks(FontResource primaryResource) {
            FontFallbackInfo info = new FontFallbackInfo();
            info.add(AndroidFallbackFont.NAME, null, new AndroidFallbackFont(primaryResource, new AndroidGlyphs()));
            return info;
        }

    }

    private FontFallbackFix() {
    }

}

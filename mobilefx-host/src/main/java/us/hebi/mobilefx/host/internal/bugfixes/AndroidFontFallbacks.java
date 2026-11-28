/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.font.FontFallbackInfo;
import com.sun.javafx.font.FontResource;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

/**
 * Text on Android draws a box for every emoji and every character the app's font lacks (CJK, symbols).
 * FTFactory.getFallbacks() (javafx.graphics com/sun/javafx/font/freetype/FTFactory.java:138 in jfx 27) lists
 * fallback fonts only on Linux through fontconfig, and Android is not Linux there, so a composite font has no slot
 * after the app's font. FreeType could not draw Android's color emoji fonts either (CBDT bitmaps, Samsung's emoji font).
 * <p>
 * This gives every font one fallback slot, AndroidFallbackFont, which draws through Android's own fonts and caches
 * each glyph. Not reported upstream: jfx has no maintained Android port. This only fixes native images, JVM runs
 * keep the box. There is no JVM test of the bridge, only of AndroidFallbackFont.
 * TODO: delete once jfx falls back to Android's fonts itself
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidFontFallbacks {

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

    private AndroidFontFallbacks() {
    }

}

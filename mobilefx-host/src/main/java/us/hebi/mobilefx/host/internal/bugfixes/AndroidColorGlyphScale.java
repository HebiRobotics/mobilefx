/*
 * Copyright (c) 2009, 2023, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.  Oracle designates this
 * particular file as subject to the "Classpath" exception as provided
 * by Oracle in the LICENSE file that accompanied this code.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License
 * version 2 for more details (a copy is included in the LICENSE file that
 * accompanied this code).
 *
 * You should have received a copy of the GNU General Public License version
 * 2 along with this work; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Please contact Oracle, 500 Oracle Parkway, Redwood Shores, CA 94065 USA
 * or visit www.oracle.com if you need additional information or have any
 * questions.
 *
 * Modified by HEBI Robotics, 2026: drawColorGlyph() copied into a substitution that scales a color glyph back into user
 * space.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.Glyph;
import com.sun.javafx.scene.text.GlyphList;
import com.sun.prism.Graphics;
import com.sun.prism.PixelFormat;
import com.sun.prism.Texture;
import com.sun.prism.paint.Color;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;

import java.nio.ByteBuffer;

/**
 * Emoji on Android look blurred on the screen of a phone. Graphics.drawColorGlyph() (javafx.graphics
 * com/sun/prism/Graphics.java:226 in jfx 27) draws the image of a color glyph through the graphics transform and uses
 * the size in px as user units (Graphics.java:252). An image at the scale of the screen is therefore drawn too large by
 * that scale. Without this fix, AndroidFallbackFont has to draw color glyphs at the user size, and the 3x scale of the
 * screen then stretches them.
 * <p>
 * This substitution scales the color glyphs of AndroidFallbackFont back into user space, so they can be drawn at the
 * scale of the screen. The color glyphs of any other font are drawn like upstream. Not reported upstream, since jfx has
 * no maintained Android port. This only fixes native images, since JVM runs never use AndroidFallbackFont.
 * TODO: delete together with FontFallbackFix.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidColorGlyphScale {

    @Platforms(Platform.ANDROID.class)
    @TargetClass(className = "com.sun.prism.Graphics")
    static final class Target_Graphics {

        @Substitute
        void drawColorGlyph(GlyphList gl, FontStrike strike, float x, float y,
                            Color selectColor, int selectStart, int selectEnd) {
            int glyphCode = gl.getGlyphCode(0);
            Glyph glyph = strike.getGlyph(glyphCode);
            if (glyph == null) {
                return;
            }
            byte[] glyphImage = glyph.getPixelData(0);
            float scale = AndroidFallbackFont.getColorScale(strike, glyphCode);
            float ox = glyph.getOriginX() / scale;
            float oy = glyph.getOriginY() / scale;
            int height = glyph.getHeight();
            int width = glyph.getWidth() / 4;

            Graphics g = (Graphics) (Object) this;
            PixelFormat format = PixelFormat.BYTE_BGRA_PRE;
            Texture tex = g.getResourceFactory().createTexture(
                    format, Texture.Usage.STATIC, Texture.WrapMode.CLAMP_NOT_NEEDED, width, height);
            int scan = width * tex.getPixelFormat().getBytesPerPixelUnit();
            tex.update(ByteBuffer.wrap(glyphImage), format, 0, 0, 0, 0, width, height, scan, false);
            g.drawTexture(tex, x + ox, y + oy, x + ox + width / scale, y + oy + height / scale, 0, 0, width, height);
            tex.dispose();
        }

    }

}

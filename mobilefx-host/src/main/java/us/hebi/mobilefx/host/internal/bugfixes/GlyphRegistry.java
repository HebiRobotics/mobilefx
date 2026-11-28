/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeGlyphMapper;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Glyph codes of AndroidFallbackFont for the glyphs a shaper placed in one of Android's fonts, one per font, glyph id
 * and whether it is drawn in color. They follow the code points, so both share the slot's 24 bits.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class GlyphRegistry {

    static final int FIRST = Character.MAX_CODE_POINT + 1;

    static boolean isHandle(int code) {
        return code >= FIRST && code <= CompositeGlyphMapper.GLYPHMASK;
    }

    // MISSING_GLYPH once all codes are taken
    synchronized int handleOf(int font, int glyph, boolean color) {
        long key = ((long) font << 32) | ((long) glyph << 1) | (color ? 1 : 0);
        Integer handle = handles.get(key);
        if (handle == null) {
            if (count > CompositeGlyphMapper.GLYPHMASK - FIRST) {
                return CharToGlyphMapper.MISSING_GLYPH;
            }
            if (count == fonts.length) {
                fonts = Arrays.copyOf(fonts, count * 2);
                glyphs = Arrays.copyOf(glyphs, count * 2);
                colors = Arrays.copyOf(colors, count * 2);
            }
            fonts[count] = font;
            glyphs[count] = glyph;
            colors[count] = color;
            handle = FIRST + count++;
            handles.put(key, handle);
        }
        return handle;
    }

    synchronized int fontOf(int handle) {
        return fonts[handle - FIRST];
    }

    synchronized int glyphOf(int handle) {
        return glyphs[handle - FIRST];
    }

    synchronized boolean isColor(int handle) {
        return colors[handle - FIRST];
    }

    private final Map<Long, Integer> handles = new HashMap<>();
    private int[] fonts = new int[64];
    private int[] glyphs = new int[64];
    private boolean[] colors = new boolean[64];
    private int count;

}

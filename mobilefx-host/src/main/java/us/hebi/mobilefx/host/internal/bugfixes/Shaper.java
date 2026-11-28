/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * Shapes a run of text with the app's font first and Android's fonts after it.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
interface Shaper {

    /**
     * The length chars of the text at start in the font file (null for the system's font) at the size in user units
     * and the style of GlyphSource. Null where Android has no shaper (below 12).
     */
    ShapedRun shape(char[] text, int start, int length, boolean rtl, String fontFile, float size, int style);

}

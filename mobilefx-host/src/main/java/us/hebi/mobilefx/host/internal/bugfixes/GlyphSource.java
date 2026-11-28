/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * Measures and draws text through the system's own fonts, which AndroidFallbackFont asks once per code point and size,
 * and draws the glyphs that a Shaper placed in them once per glyph and size.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
interface GlyphSource {

    // Typeface's styles, so the two lowest bits are the style as is
    int BOLD = 1;
    int ITALIC = 2;
    int COLOR = 4;

    /**
     * Whether a system font has the text. Fills out with the advance x64, then left, top, width and height of its
     * image in px, which is the text's bounds grown by a pixel on each side, y down from the baseline, all 0 when
     * the text draws nothing. The matrix is mxx, mxy, myx, myy over the size, or null.
     */
    boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out);

    /**
     * Draws the text into the image that measure sized with the same arguments: premultiplied R, G, B, A for COLOR,
     * else one byte of coverage per pixel.
     */
    void render(String text, float sizePx, float[] matrix, int flags, byte[] into);

    /**
     * Draws a glyph id of a Shaper's font handle into an image of the box's left, top, width and height in px, y down
     * from the glyph's origin, as render does. COLOR is the only flag.
     */
    void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int[] box, byte[] into);

}

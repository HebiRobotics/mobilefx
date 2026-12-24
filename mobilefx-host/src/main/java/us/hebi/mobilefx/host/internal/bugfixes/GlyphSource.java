package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * Measures and draws glyphs with the fonts of the system. AndroidFallbackFont uses this for the code points that the
 * font of the app lacks, and for the glyphs that a Shaper placed in a system font. The results are cached there per
 * size.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
interface GlyphSource {

    // The styles of Typeface, so the two lowest bits can be passed on directly
    int BOLD = 1;
    int ITALIC = 2;
    int COLOR = 4;

    /**
     * Measures the text and returns whether a system font has it. The array gets the advance x64, and then left, top,
     * width, and height of the image in px. The image contains the bounds of the text plus a pixel on each side, with y
     * pointing down from the baseline. All four are 0 if the text draws nothing. The matrix is applied on top of the
     * size and contains mxx, mxy, myx, and myy, or is null.
     */
    boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out);

    /**
     * Draws the text into the image. The size of the image comes from {@code measure} with the same arguments. The
     * format is premultiplied R, G, B, A for COLOR, otherwise one byte of coverage per pixel.
     */
    void render(String text, float sizePx, float[] matrix, int flags, byte[] into);

    /**
     * Draws a glyph with the font that a Shaper returned as a handle. The box contains left, top, width, and height of
     * the image in px, with y pointing down from the origin of the glyph. The format is the same as in {@code render}.
     * COLOR is the only flag.
     */
    void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int[] box, byte[] into);

}

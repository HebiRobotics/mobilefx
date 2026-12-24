package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * Shapes a run of text with the font of the app first and the Android fonts after it.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
interface Shaper {

    /**
     * Shapes the chars from start to start + length. The font file is null for the font of the system, the size is in
     * user units, and the style is BOLD and ITALIC from GlyphSource. Returns null on Android 11 and older, which have
     * no shaper.
     */
    ShapedRun shape(char[] text, int start, int length, boolean rtl, String fontFile, float size, int style);

}

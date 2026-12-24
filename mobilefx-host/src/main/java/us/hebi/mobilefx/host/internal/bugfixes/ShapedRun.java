package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * The result of a Shaper for a run, with the glyphs in visual order. Each glyph has a font, the glyph id in that font,
 * a position, and a cluster. The position is relative to the start of the run in user units with y down. The cluster is
 * the index of its first char, also relative to the start of the run.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class ShapedRun {

    // 0 is the font of the app. Any other font is a handle from the shaper, which is odd for a color font
    static final int APP_FONT = 0;

    static boolean isColorFont(int font) {
        return (font & 1) != 0;
    }

    ShapedRun(int count) {
        this.count = count;
        font = new int[count];
        glyph = new int[count];
        x = new float[count];
        y = new float[count];
        cluster = new int[count];
    }

    final int count;
    final int[] font;
    final int[] glyph;
    final float[] x;
    final float[] y;
    final int[] cluster;
    float advance;

}

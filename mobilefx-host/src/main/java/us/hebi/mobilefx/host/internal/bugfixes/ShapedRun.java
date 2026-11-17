/*
 * Parts copied from OpenJFX, Copyright (c) Oracle and/or its affiliates. GPL 2 with the Classpath Exception, see
 * mobilefx-host/LICENSE.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

/**
 * A run as a Shaper returns it, its glyphs in visual order: each one's font, glyph id in that font, position from the
 * run's start in user units with y down, and the char its cluster starts at, from the run's start.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class ShapedRun {

    // 0 is the app's font, any other font is a handle of the shaper's, odd for a color font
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

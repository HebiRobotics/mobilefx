/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.word.PointerBase;
import org.graalvm.word.WordFactory;

/**
 * Android's fonts through FxGlyphs in Dalvik, one call each. There is no JVM test of this bridge, only the
 * device check with the render log.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
@Platforms(Platform.ANDROID.class)
final class AndroidGlyphs implements GlyphSource {

    @Override
    public boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out) {
        char[] chars = text.toCharArray();
        try (PinnedObject pinnedChars = PinnedObject.create(chars);
             PinnedObject pinnedMatrix = matrix == null ? null : PinnedObject.create(matrix);
             PinnedObject pinnedOut = PinnedObject.create(out)) {
            return measure0(pinnedChars.addressOfArrayElement(0), chars.length, sizePx, address(pinnedMatrix),
                    flags, pinnedOut.addressOfArrayElement(0)) != 0;
        }
    }

    @Override
    public void render(String text, float sizePx, float[] matrix, int flags, byte[] into) {
        char[] chars = text.toCharArray();
        try (PinnedObject pinnedChars = PinnedObject.create(chars);
             PinnedObject pinnedMatrix = matrix == null ? null : PinnedObject.create(matrix);
             PinnedObject pinnedInto = PinnedObject.create(into)) {
            render0(pinnedChars.addressOfArrayElement(0), chars.length, sizePx, address(pinnedMatrix), flags,
                    pinnedInto.addressOfArrayElement(0), into.length);
        }
    }

    @Override
    public void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int[] box, byte[] into) {
        try (PinnedObject pinnedMatrix = matrix == null ? null : PinnedObject.create(matrix);
             PinnedObject pinnedInto = PinnedObject.create(into)) {
            renderGlyph0(font, glyph, sizePx, address(pinnedMatrix), flags, box[0], box[1], box[2], box[3],
                    pinnedInto.addressOfArrayElement(0), into.length);
        }
    }

    private static PointerBase address(PinnedObject array) {
        return array == null ? WordFactory.nullPointer() : array.addressOfArrayElement(0);
    }

    // mobilefx_host.c
    @CFunction("mobilefx_host_glyph_measure")
    private static native int measure0(PointerBase chars, int length, float sizePx, PointerBase matrix, int flags,
                                       PointerBase out);

    @CFunction("mobilefx_host_glyph_render")
    private static native void render0(PointerBase chars, int length, float sizePx, PointerBase matrix, int flags,
                                       PointerBase into, int size);

    @CFunction("mobilefx_host_glyph_render_id")
    private static native void renderGlyph0(int font, int glyph, float sizePx, PointerBase matrix, int flags, int left,
                                            int top, int width, int height, PointerBase into, int size);

}

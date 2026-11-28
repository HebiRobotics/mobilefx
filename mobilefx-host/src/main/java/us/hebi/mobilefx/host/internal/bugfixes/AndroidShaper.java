/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
package us.hebi.mobilefx.host.internal.bugfixes;

import org.graalvm.nativeimage.PinnedObject;
import org.graalvm.nativeimage.Platform;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.word.PointerBase;
import org.graalvm.word.WordFactory;

/**
 * Android's shaper through FxShaper in Dalvik, one call per run, two when a run has more glyphs than room for them.
 * There is no JVM test of this bridge, only the device check.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
@Platforms(Platform.ANDROID.class)
final class AndroidShaper implements Shaper {

    @Override
    public ShapedRun shape(char[] text, int start, int length, boolean rtl, String fontFile, float size, int style) {
        char[] file = fontFile == null ? null : fontFile.toCharArray();
        int capacity = length + 8;
        while (true) {
            int[] ints = new int[3 * capacity];
            float[] floats = new float[2 * capacity + 1];
            int count;
            try (PinnedObject pinnedText = PinnedObject.create(text);
                 PinnedObject pinnedFile = file == null ? null : PinnedObject.create(file);
                 PinnedObject pinnedInts = PinnedObject.create(ints);
                 PinnedObject pinnedFloats = PinnedObject.create(floats)) {
                count = shape0(pinnedText.addressOfArrayElement(start), length, rtl ? 1 : 0, address(pinnedFile),
                        file == null ? 0 : file.length, size, style, pinnedInts.addressOfArrayElement(0), ints.length,
                        pinnedFloats.addressOfArrayElement(0), floats.length);
            }
            if (count < 0) {
                return null;
            }
            if (count > capacity) {
                capacity = count;
                continue;
            }
            // ints: the fonts, then the glyph ids, then the clusters. floats: x and y per glyph, then the advance
            ShapedRun run = new ShapedRun(count);
            System.arraycopy(ints, 0, run.font, 0, count);
            System.arraycopy(ints, count, run.glyph, 0, count);
            System.arraycopy(ints, 2 * count, run.cluster, 0, count);
            for (int i = 0; i < count; i++) {
                run.x[i] = floats[2 * i];
                run.y[i] = floats[2 * i + 1];
            }
            run.advance = floats[2 * count];
            return run;
        }
    }

    private static PointerBase address(PinnedObject array) {
        return array == null ? WordFactory.nullPointer() : array.addressOfArrayElement(0);
    }

    // mobilefx_host.c
    @CFunction("mobilefx_host_shape")
    private static native int shape0(PointerBase chars, int length, int rtl, PointerBase file, int fileLength,
                                     float size, int style, PointerBase ints, int intCount, PointerBase floats,
                                     int floatCount);

}

package us.hebi.mobilefx.host.android;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.fonts.FontVariationAxis;
import android.graphics.fonts.Font;
import android.graphics.text.PositionedGlyphs;
import android.graphics.text.TextRunShaper;
import android.icu.text.BreakIterator;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs of complex text shaped for AndroidShaper in the image by Android's own shaper (Android 12), with the app's font
 * first and the system's fallback chain after it. Every other font a glyph comes from gets a handle once. Called once
 * per run whenever its text changes, from the FX thread.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class DalvikShaper {

    // GlyphSource in the image: BOLD and ITALIC are Typeface's styles
    private static final int STYLE = Typeface.BOLD_ITALIC;

    /**
     * The number of glyphs, -1 below Android 12. When they fit, ints gets each glyph's font, 0 for the app's font
     * file and odd for a color font, then the glyph ids, then the char each glyph's cluster starts at. floats gets x
     * and y of each glyph at the size, y down, then the advance. Glyphs are in visual order.
     */
    static int shape(String text, boolean rtl, String fontFile, float size, int style, int[] ints, float[] floats) {
        if (Build.VERSION.SDK_INT < 31) {
            return -1;
        }
        char[] chars = text.toCharArray();
        Paint paint = createPaint(fontFile, size, style);
        PositionedGlyphs glyphs = TextRunShaper.shapeTextRun(chars, 0, chars.length, 0, chars.length, 0, 0, rtl, paint);
        int count = glyphs.glyphCount();
        if (ints.length < 3 * count || floats.length < 2 * count + 1) {
            return count;
        }
        int[] starts = findGraphemeStarts(text);
        float[] prefixes = new float[starts.length];
        for (int k = 0; k < starts.length; k++) {
            prefixes[k] = paint.getRunAdvance(chars, 0, chars.length, 0, chars.length, rtl, starts[k]);
        }
        float advance = glyphs.getAdvance();
        // A glyph's cluster is the grapheme under a point just right of its left edge, which a mark's is over its base
        float inside = size / 64;
        for (int i = 0; i < count; i++) {
            float x = glyphs.getGlyphX(i);
            ints[i] = getOrCreateHandle(glyphs.getFont(i), fontFile);
            ints[count + i] = glyphs.getGlyphId(i);
            ints[2 * count + i] = starts[findGrapheme(prefixes, rtl ? advance - x - inside : x + inside)];
            floats[2 * i] = x;
            floats[2 * i + 1] = glyphs.getGlyphY(i);
        }
        floats[2 * count] = advance;
        // with AndroidShapedLayout's key for its runs and the thread, which tell why a run is shaped again. The line
        // has the text, so it is logged only after adb shell setprop log.tag.mobilefx-host VERBOSE
        if (Log.isLoggable(TAG, Log.VERBOSE)) {
            Log.v(TAG, "shaped " + chars.length + " chars into " + count + " glyphs, " + rtl + " " + size + " " + style
                    + " " + fontFile + " " + text + " on " + Thread.currentThread().getName());
        }
        return count;
    }

    // The first char of each grapheme, followed by the length of the text
    private static int[] findGraphemeStarts(String text) {
        BreakIterator graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(text);
        int[] starts = new int[text.length() + 1];
        int count = 0;
        for (int offset = graphemes.first(); offset != BreakIterator.DONE; offset = graphemes.next()) {
            starts[count++] = offset;
        }
        return Arrays.copyOf(starts, count);
    }

    // The last grapheme that starts at or before the given advance, measured from the start of the text in reading
    // order
    private static int findGrapheme(float[] prefixes, float advance) {
        int low = 0;
        int high = Math.max(0, prefixes.length - 2);
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (prefixes[middle] <= advance) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low;
    }

    private static Paint createPaint(String fontFile, float size, int style) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
        paint.setTypeface(getTypeface(fontFile, style));
        paint.setTextSize(size);
        return paint;
    }

    // The font file of the app, followed by the fallback chain of the system. The weight and slant come from the file
    private static synchronized Typeface getTypeface(String fontFile, int style) {
        String key = fontFile + " " + (style & STYLE);
        Typeface typeface = typefaces.get(key);
        if (typeface == null) {
            typeface = fontFile == null ? null : new Typeface.Builder(new File(fontFile)).build();
            if (typeface == null) {
                typeface = Typeface.create(Typeface.DEFAULT, style & STYLE);
            }
            typefaces.put(key, typeface);
        }
        return typeface;
    }

    private static synchronized int getOrCreateHandle(Font font, String fontFile) {
        File file = font.getFile();
        if (file != null && file.getPath().equals(fontFile) && font.getTtcIndex() == 0) {
            return 0;
        }
        Object key = file == null ? font : file.getPath() + " " + font.getTtcIndex() + " "
                + FontVariationAxis.toFontVariationSettings(font.getAxes());
        Integer handle = handles.get(key);
        if (handle == null) {
            boolean color = file != null && file.getName().contains("Emoji");
            fonts.add(font);
            handle = (fonts.size() << 1) | (color ? 1 : 0);
            handles.put(key, handle);
        }
        return handle;
    }

    // The font of a handle, which DalvikGlyphs uses to draw the glyphs
    static synchronized Font getFont(int handle) {
        return fonts.get((handle >> 1) - 1);
    }

    private static final String TAG = "mobilefx-host";
    private static final Map<String, Typeface> typefaces = new HashMap<>();
    private static final Map<Object, Integer> handles = new HashMap<>();
    private static final List<Font> fonts = new ArrayList<>();

    private DalvikShaper() {
    }

}

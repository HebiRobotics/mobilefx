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
 * Shapes runs of complex text with the shaper of Android 12 and later, for AndroidShaper in the image. It uses the font
 * of the app first and then the fallback chain of the system. Any other font that a glyph comes from gets a handle
 * once.
 * <p>
 * Called for runs that are not in the cache of AndroidShapedLayout, usually on the FX thread. The render thread lays
 * out text too.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class DalvikShaper {

    // same values as GlyphSource in the image, BOLD and ITALIC are the styles of Typeface
    private static final int STYLE = Typeface.BOLD_ITALIC;

    /**
     * Returns the number of glyphs, or -1 on Android 11 and older. The arrays are only filled if all glyphs fit. ints
     * gets the fonts, then the glyph ids, and then the first char of the cluster of each glyph. A font is 0 for the
     * font file of the app and odd for a color font. floats gets x and y of each glyph with y down, and then the
     * advance. The glyphs are in visual order.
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
        // The cluster of a glyph is the grapheme at a point just right of the left edge. For a mark this point is over
        // the base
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
        // contains the key that AndroidShapedLayout uses for its runs and the thread, which show why a run is shaped
        // again. The line includes the text, so it is only logged after adb shell setprop log.tag.mobilefx-host VERBOSE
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

package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.PGFont;
import com.sun.javafx.text.GlyphLayoutManager;
import com.sun.javafx.text.TextRun;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lays out the complex runs of text on Android: scripts that join or reorder their letters, right-to-left text, and
 * combining marks. The shaper of Android uses the font of the app first and then the fonts of the system. Glyphs from
 * the font of the app keep their ids, and FreeType draws them in the primary slot. All other glyphs get glyph codes in
 * the AndroidFallbackFont slot.
 * <p>
 * Prism draws a run in color if the first glyph is a color glyph. A run therefore only gets color glyphs if all of its
 * glyphs have a color font. Any other run draws all glyphs as masks.
 * <p>
 * Android 11 and older have no shaper. A run is then laid out per code point like simple text, in visual order and with
 * unjoined letters.
 * <p>
 * EmojiSequenceLayout turns an emoji sequence (a family, a skin tone, a flag, a keycap) into a separate complex run,
 * instead of a run per emoji. The shaper combines each of these runs into a single glyph.
 * <p>
 * Prism does not cache shaped complex runs (PrismTextLayout.java:1233-1239 in jfx 27 drops its LayoutCache for them)
 * and shapes them again on every layout pass. This class therefore keeps the last runs of the shaper for all instances,
 * with the input of the shaper as the key.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidShapedLayout extends EmojiSequenceLayout {

    AndroidShapedLayout(Shaper shaper) {
        this.shaper = shaper;
    }

    @Override
    public void layout(TextRun run, PGFont font, FontStrike strike, char[] text) {
        FontResource resource = strike.getFontResource();
        boolean rtl = (run.getLevel() & 1) != 0;
        ShapedRun shaped = shape(text, run.getStart(), run.getLength(), rtl, getFile(resource), strike.getSize(),
                getStyle(resource));
        if (shaped == UNSHAPED) {
            layoutPerCodePoint(run, resource, strike.getSize(), text, rtl);
        } else {
            place(run, shaped, resource);
        }
    }

    // GlyphLayoutManager (javafx.graphics com/sun/javafx/text/GlyphLayoutManager.java:50-56 in jfx 27) creates a new
    // instance while the reusable one is in use, and the render thread lays out text too. The runs are therefore shared
    // between instances under a lock. The shaper runs outside of the lock
    private ShapedRun shape(char[] text, int start, int length, boolean rtl, String fontFile, float size, int style) {
        String key = rtl + " " + size + " " + style + " " + fontFile + " " + new String(text, start, length);
        synchronized (shapedRuns) {
            ShapedRun shaped = shapedRuns.get(key);
            if (shaped != null) {
                return shaped;
            }
        }
        ShapedRun shaped = shaper.shape(text, start, length, rtl, fontFile, size, style);
        if (shaped == null) {
            shaped = UNSHAPED;
        }
        synchronized (shapedRuns) {
            shapedRuns.put(key, shaped);
        }
        return shaped;
    }

    // for tests, which all start with an empty cache
    static void forgetShapedRuns() {
        synchronized (shapedRuns) {
            shapedRuns.clear();
        }
    }

    private static void place(TextRun run, ShapedRun shaped, FontResource resource) {
        int count = shaped.count;
        int slot = findFallbackSlot(resource);
        AndroidFallbackFont fallback = slot < 0 ? null
                : (AndroidFallbackFont) ((CompositeFontResource) resource).getSlotResource(slot);
        boolean color = count > 0;
        for (int i = 0; i < count; i++) {
            color &= ShapedRun.isColorFont(shaped.font[i]);
        }
        int[] glyphs = new int[count];
        float[] positions = new float[2 * count + 2];
        for (int i = 0; i < count; i++) {
            int font = shaped.font[i];
            if (font == ShapedRun.APP_FONT) {
                glyphs[i] = shaped.glyph[i];
            } else if (fallback != null) {
                glyphs[i] = (slot << 24) | fallback.getOrCreateHandle(font, shaped.glyph[i], color);
            } else {
                glyphs[i] = CharToGlyphMapper.MISSING_GLYPH;
            }
            positions[2 * i] = shaped.x[i];
            positions[2 * i + 1] = shaped.y[i];
        }
        positions[2 * count] = shaped.advance;
        run.shape(count, glyphs, positions, shaped.cluster);
    }

    // Same as the layout of simple runs in PrismTextLayout (javafx.graphics
    // com/sun/javafx/text/PrismTextLayout.java:920-938 in jfx 27), but in visual order
    private static void layoutPerCodePoint(TextRun run, FontResource resource, float size, char[] text, boolean rtl) {
        int start = run.getStart();
        int length = run.getLength();
        int[] logical = new int[length];
        resource.getGlyphMapper().charsToGlyphs(start, length, text, logical);
        int[] glyphs = new int[length];
        int[] indices = new int[length];
        float[] positions = new float[2 * length + 2];
        float x = 0;
        for (int i = 0; i < length; i++) {
            int index = rtl ? length - 1 - i : i;
            glyphs[i] = logical[index];
            indices[i] = index;
            positions[2 * i] = x;
            x += resource.getAdvance(glyphs[i], size);
        }
        positions[2 * length] = x;
        run.shape(length, glyphs, positions, indices);
    }

    private static int findFallbackSlot(FontResource resource) {
        if (resource instanceof CompositeFontResource composite) {
            for (int slot = 1; slot < composite.getNumSlots(); slot++) {
                if (composite.getSlotResource(slot) instanceof AndroidFallbackFont) {
                    return slot;
                }
            }
        }
        return -1;
    }

    // The file of the primary font, since the glyph ids from the shaper have to be valid in it. Null for a collection,
    // because the face index is unknown here
    private static String getFile(FontResource resource) {
        FontResource primary = resource instanceof CompositeFontResource composite
                ? composite.getSlotResource(0)
                : resource;
        String file = primary.getFileName();
        return file == null || file.endsWith(".ttc") || file.endsWith(".otc") ? null : file;
    }

    private static int getStyle(FontResource resource) {
        return (resource.isBold() ? GlyphSource.BOLD : 0) | (resource.isItalic() ? GlyphSource.ITALIC : 0);
    }

    @Override
    public void dispose() {
        GlyphLayoutManager.dispose(this);
    }

    // Every layout pass uses the visible runs again, so old versions of a line that is being typed are dropped first
    private static final int MAX_RUNS = 256;
    private static final ShapedRun UNSHAPED = new ShapedRun(0);

    private final Shaper shaper;
    private static final Map<String, ShapedRun> shapedRuns = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ShapedRun> eldest) {
            return size() > MAX_RUNS;
        }
    };

}

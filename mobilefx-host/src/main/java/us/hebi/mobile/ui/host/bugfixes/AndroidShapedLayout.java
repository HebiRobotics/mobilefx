package us.hebi.mobile.ui.host.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.PGFont;
import com.sun.javafx.scene.text.TextLayout;
import com.sun.javafx.scene.text.TextSpan;
import com.sun.javafx.text.GlyphLayout;
import com.sun.javafx.text.GlyphLayoutManager;
import com.sun.javafx.text.PrismTextLayout;
import com.sun.javafx.text.TextRun;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The complex runs of Android's text: scripts that join or reorder their letters, right-to-left text and combining
 * marks. Android's shaper lays each one out with the app's font first and the system's fonts after it. Glyphs of the
 * app's font keep their ids, which FreeType draws in the primary slot, all others become glyph codes of the
 * AndroidFallbackFont slot. Prism draws a run in color when its first glyph is a color glyph, so only a run of color
 * glyphs alone gets them, any other draws all its glyphs as masks. Below Android 12, which has no shaper, a run is
 * laid out per code point as simple text is, its letters unjoined, in visual order.
 * <p>
 * An emoji sequence (a family, a skin tone, a flag, a keycap) becomes a complex run of its own, which the shaper
 * makes one glyph of, instead of a run per emoji.
 * <p>
 * Prism keeps no shaped complex runs (PrismTextLayout.java:1233-1239 in jfx 27 drops its LayoutCache for them) and
 * shapes them again on every layout pass, so the last runs the shaper made are kept here for all instances, by what it
 * was given.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidShapedLayout extends GlyphLayout {

    AndroidShapedLayout(Shaper shaper) {
        this.shaper = shaper;
    }

    @Override
    public void layout(TextRun run, PGFont font, FontStrike strike, char[] text) {
        FontResource resource = strike.getFontResource();
        boolean rtl = (run.getLevel() & 1) != 0;
        ShapedRun shaped = shape(text, run.getStart(), run.getLength(), rtl, fileOf(resource), strike.getSize(),
                styleOf(resource));
        if (shaped == UNSHAPED) {
            layoutPerCodePoint(run, resource, strike.getSize(), text, rtl);
        } else {
            place(run, shaped, resource);
        }
    }

    // GlyphLayoutManager (javafx.graphics com/sun/javafx/text/GlyphLayoutManager.java:50-56 in jfx 27) makes a new
    // instance while its reusable one is lent out, and the render thread lays out text too, so the runs are shared
    // under a lock, which the shaper runs outside of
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

    // for tests, which each start with none
    static void forgetShapedRuns() {
        synchronized (shapedRuns) {
            shapedRuns.clear();
        }
    }

    // GlyphLayout.breakRuns() (javafx.graphics com/sun/javafx/text/GlyphLayout.java:222-240, 326-333 in jfx 27) gives
    // every emoji a simple run of its own and leaves joiners, selectors and keycaps in the text's runs, so a sequence
    // drew as its parts
    @Override
    public int breakRuns(PrismTextLayout layout, char[] chars, int flags) {
        List<int[]> sequences = emojiSequences(chars);
        if (sequences.isEmpty()) {
            return super.breakRuns(layout, chars, flags);
        }
        RecordedRuns recorded = new RecordedRuns(layout);
        flags = super.breakRuns(recorded, chars, flags);
        sequences.removeIf(sequence -> !isInOneRun(recorded.runs, sequence));
        int next = 0;
        for (TextRun run : recorded.runs) {
            int start = run.getStart();
            int end = start + run.getLength();
            int at = start;
            while (next < sequences.size() && sequences.get(next)[0] < end) {
                int[] sequence = sequences.get(next);
                if (sequence[0] > at) {
                    layout.addTextRun(part(run, at, sequence[0], run.isComplex()));
                }
                if (sequence[0] >= start) {
                    layout.addTextRun(part(run, sequence[0], sequence[1], true));
                    flags |= TextLayout.FLAGS_HAS_COMPLEX;
                }
                at = Math.max(at, sequence[1]);
                if (sequence[1] > end) {
                    break;
                }
                next++;
            }
            if (at == start) {
                layout.addTextRun(run);
            } else if (at < end) {
                layout.addTextRun(part(run, at, end, run.isComplex()));
            }
        }
        return flags;
    }

    // Start and end of each grapheme of several code points with an emoji, a regional indicator or a keycap
    private static List<int[]> emojiSequences(char[] chars) {
        List<int[]> sequences = new ArrayList<>();
        if (!hasEmoji(chars, 0, chars.length)) {
            return sequences;
        }
        BreakIterator graphemes = BreakIterator.getCharacterInstance();
        graphemes.setText(new String(chars));
        for (int start = graphemes.first(), end = graphemes.next(); end != BreakIterator.DONE;
             start = end, end = graphemes.next()) {
            if (Character.codePointCount(chars, start, end - start) > 1 && hasEmoji(chars, start, end)) {
                sequences.add(new int[]{start, end});
            }
        }
        return sequences;
    }

    private static boolean hasEmoji(char[] chars, int start, int end) {
        for (int i = start; i < end; ) {
            int codePoint = Character.codePointAt(chars, i, end);
            if (Character.isExtendedPictographic(codePoint) || codePoint == 0x20E3
                    || (codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF)) {
                return true;
            }
            i += Character.charCount(codePoint);
        }
        return false;
    }

    // Not across a span or a change of direction
    private static boolean isInOneRun(List<TextRun> runs, int[] sequence) {
        TextRun first = null;
        for (TextRun run : runs) {
            if (run.getStart() < sequence[1] && run.getStart() + run.getLength() > sequence[0]) {
                if (first == null) {
                    first = run;
                } else if (run.getLevel() != first.getLevel() || run.getTextSpan() != first.getTextSpan()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static TextRun part(TextRun run, int start, int end, boolean complex) {
        return new TextRun(start, end - start, run.getLevel(), complex, 0, run.getTextSpan(), 0, false);
    }

    // The runs that GlyphLayout.breakRuns() makes for the layout
    private static final class RecordedRuns extends PrismTextLayout {

        RecordedRuns(PrismTextLayout layout) {
            super(0);
            this.layout = layout;
        }

        @Override
        public TextSpan[] getTextSpans() {
            return layout.getTextSpans();
        }

        @Override
        public PGFont getFont() {
            return layout.getFont();
        }

        @Override
        public int getDirection() {
            return layout.getDirection();
        }

        @Override
        public void addTextRun(TextRun run) {
            runs.add(run);
        }

        private final PrismTextLayout layout;
        private final List<TextRun> runs = new ArrayList<>();

    }

    private static void place(TextRun run, ShapedRun shaped, FontResource resource) {
        int count = shaped.count;
        int slot = fallbackSlotOf(resource);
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
                glyphs[i] = (slot << 24) | fallback.handleOf(font, shaped.glyph[i], color);
            } else {
                glyphs[i] = CharToGlyphMapper.MISSING_GLYPH;
            }
            positions[2 * i] = shaped.x[i];
            positions[2 * i + 1] = shaped.y[i];
        }
        positions[2 * count] = shaped.advance;
        run.shape(count, glyphs, positions, shaped.cluster);
    }

    // As PrismTextLayout lays out simple runs (javafx.graphics com/sun/javafx/text/PrismTextLayout.java:920-938 in
    // jfx 27), here in visual order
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

    private static int fallbackSlotOf(FontResource resource) {
        if (resource instanceof CompositeFontResource composite) {
            for (int slot = 1; slot < composite.getNumSlots(); slot++) {
                if (composite.getSlotResource(slot) instanceof AndroidFallbackFont) {
                    return slot;
                }
            }
        }
        return -1;
    }

    // The primary's, which the shaper's glyph ids are then valid in. A collection's face index is unknown here
    private static String fileOf(FontResource resource) {
        FontResource primary = resource instanceof CompositeFontResource composite
                ? composite.getSlotResource(0)
                : resource;
        String file = primary.getFileName();
        return file == null || file.endsWith(".ttc") || file.endsWith(".otc") ? null : file;
    }

    private static int styleOf(FontResource resource) {
        return (resource.isBold() ? GlyphSource.BOLD : 0) | (resource.isItalic() ? GlyphSource.ITALIC : 0);
    }

    @Override
    public void dispose() {
        GlyphLayoutManager.dispose(this);
    }

    // Every layout pass uses the runs still shown again, so the lines typed into a field age out first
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

package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.PGFont;
import com.sun.javafx.scene.text.TextLayout;
import com.sun.javafx.text.PrismTextLayout;
import com.sun.javafx.text.TextRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A shaped run takes the glyphs, the positions, and the cluster starts from the shaper as they are. Glyphs of the app
 * font use the primary slot. All other glyphs get a code in the fallback slot, one per font and glyph, and are only in
 * color if the whole run consists of color glyphs. Without a shaper a run is laid out per code point, and a
 * right-to-left run is in visual order. An emoji sequence is a separate complex run. A run is shaped once per text,
 * direction, font, size, and style, and all instances share the last 256 runs.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class AndroidShapedLayoutTest {

    @BeforeEach
    public void forgetRuns() {
        AndroidShapedLayout.forgetShapedRuns();
    }

    @Test
    public void takesPositionsAndAdvance() {
        shaper.next = shaped(new int[]{APP, APP, APP}, new int[]{40, 41, 42}, new float[]{0, 8, 16}, 24,
                new int[]{0, 1, 2});
        shaper.next.y[1] = 2;
        TextRun run = layOut("abc", 0);

        assertEquals(3, run.getGlyphCount());
        assertEquals(41, run.getGlyphCode(1), "slot 0, the app font's id");
        assertEquals(8, run.getPosX(1));
        assertEquals(2, run.getPosY(1), "y down as the line's");
        assertEquals(24, run.getWidth());
        assertEquals(List.of("abc 0 3 false /fonts/Roboto-Regular.ttf 17.0"), shaper.calls);
    }

    @Test
    public void clusterGlyphsShareTheirStart() {
        // A base with two marks, which the shaper turned into three glyphs, and then a letter
        shaper.next = shaped(new int[]{APP, APP, APP, APP}, new int[]{1, 2, 3, 4}, new float[]{0, 9, 9, 10}, 18,
                new int[]{0, 0, 0, 3});
        TextRun run = layOut("a\u0301\u0302b", 0);

        assertEquals(0, run.getCharOffset(2));
        assertEquals(0, run.getGlyphIndex(1), "inside the cluster");
        assertEquals(0, run.getGlyphIndex(2));
        assertEquals(3, run.getGlyphIndex(3));
    }

    @Test
    public void systemFontGlyphsGoToTheFallbackSlot() {
        shaper.next = shaped(new int[]{APP, THAI, THAI, APP}, new int[]{7, 50, 50, 8}, new float[]{0, 5, 10, 15}, 20,
                new int[]{0, 1, 2, 3});
        TextRun run = layOut("a\u0E01\u0E01b", 0);

        int code = run.getGlyphCode(1);
        assertEquals(1, code >>> 24, "the fallback's slot");
        assertTrue(GlyphRegistry.isHandle(code & 0xFFFFFF));
        assertEquals(code, run.getGlyphCode(2), "one code per font and glyph");
        assertEquals(7, run.getGlyphCode(0));
        assertFalse(composite.isColorGlyph(code));
    }

    @Test
    public void colorOnlyInARunOfColorGlyphs() {
        shaper.next = shaped(new int[]{EMOJI}, new int[]{900}, new float[]{0}, 20, new int[]{0});
        TextRun family = layOut("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", 0);
        assertEquals(1, family.getGlyphCount());
        assertTrue(composite.isColorGlyph(family.getGlyphCode(0)));

        shaper.next = shaped(new int[]{APP, EMOJI}, new int[]{7, 900}, new float[]{0, 5}, 25, new int[]{0, 1});
        TextRun mixed = layOut("a\u263A", 0);
        assertFalse(composite.isColorGlyph(mixed.getGlyphCode(1)), "a mask among the app font's glyphs");
        assertNotEquals(family.getGlyphCode(0), mixed.getGlyphCode(1));
    }

    @Test
    public void perCodePointWithoutAShaper() {
        TextRun run = layOut("ab\uD83D\uDE00", 0);
        assertEquals(4, run.getGlyphCount(), "the length");
        assertEquals('a', run.getGlyphCode(0));
        assertEquals((1 << 24) | 0x1F600, run.getGlyphCode(2));
        assertEquals(CharToGlyphMapper.INVISIBLE_GLYPH_ID, run.getGlyphCode(3));
        assertEquals(10, run.getPosX(1));
        assertEquals(20, run.getPosX(2));
    }

    @Test
    public void rightToLeftPerCodePointIsInVisualOrder() {
        TextRun run = layOut("\u05D0\u05D1\u05D2", 1);
        assertEquals(3, run.getGlyphCount());
        assertEquals(0x05D2, run.getGlyphCode(0), "the last letter on the left");
        assertEquals(2, run.getCharOffset(0));
        assertEquals(1, run.getCharOffset(1));
        assertEquals(0, run.getCharOffset(2));
        assertEquals(30, run.getWidth());
    }

    @Test
    public void emojiSequencesAreRunsOfTheirOwn() {
        String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";
        assertEquals(List.of("0 2", "2 8 complex", "10 2"), runsOf("a " + family + " b"));
        assertEquals(List.of("0 1", "1 3 complex", "4 1"), runsOf("x1\uFE0F\u20E3y"), "a keycap");
        assertEquals(List.of("0 4 complex"), runsOf("\uD83C\uDDE9\uD83C\uDDEA"), "a flag");
        assertEquals(List.of("0 4 complex", "4 1"), runsOf("\uD83D\uDC4D\uD83C\uDFFD!"), "a skin tone");
    }

    @Test
    public void shapesARunOnce() {
        layOut("abc", 0);
        layOut("abc", 0);
        assertEquals(1, shaper.calls.size());

        layOut("abd", 0);
        layOut("abc", 1);
        size = 18;
        layOut("abc", 0);
        bold = true;
        layOut("abc", 0);
        assertEquals(5, shaper.calls.size(), "another text, direction, size and style");
    }

    @Test
    public void sharesTheRunsAcrossInstances() {
        layOut("abc", 0);
        TextRun run = new TextRun(0, 3, (byte) 0, true, 0, null, 0, false);
        new AndroidShapedLayout(shaper).layout(run, null, strike, "abc".toCharArray());
        assertEquals(1, shaper.calls.size(), "as GlyphLayoutManager makes one while its own is in use");
    }

    @Test
    public void keepsTheLastRunsUsed() {
        for (int i = 0; i < 256; i++) {
            layOut("run " + i, 0);
        }
        layOut("run 0", 0);
        layOut("run 256", 0);
        assertEquals(257, shaper.calls.size());

        layOut("run 0", 0);
        assertEquals(257, shaper.calls.size(), "used again since");
        layOut("run 1", 0);
        assertEquals(258, shaper.calls.size(), "the oldest");
    }

    private List<String> runsOf(String text) {
        List<TextRun> runs = new ArrayList<>();
        PrismTextLayout collected = new PrismTextLayout(0) {
            @Override
            public PGFont getFont() {
                return font;
            }

            @Override
            public void addTextRun(TextRun run) {
                runs.add(run);
            }
        };
        int flags = layout.breakRuns(collected, text.toCharArray(), 0);
        List<String> described = new ArrayList<>();
        for (TextRun run : runs) {
            described.add(run.getStart() + " " + run.getLength() + (run.isComplex() ? " complex" : ""));
        }
        assertEquals(described.stream().anyMatch(run -> run.endsWith("complex")),
                (flags & TextLayout.FLAGS_HAS_COMPLEX) != 0, "complex flag");
        return described;
    }

    private TextRun layOut(String text, int level) {
        TextRun run = new TextRun(0, text.length(), (byte) level, true, 0, null, 0, false);
        layout.layout(run, null, strike, text.toCharArray());
        return run;
    }

    private static ShapedRun shaped(int[] fonts, int[] glyphs, float[] x, float advance, int[] clusters) {
        ShapedRun run = new ShapedRun(fonts.length);
        for (int i = 0; i < fonts.length; i++) {
            run.font[i] = fonts[i];
            run.glyph[i] = glyphs[i];
            run.x[i] = x[i];
            run.cluster[i] = clusters[i];
        }
        run.advance = advance;
        return run;
    }

    // Returns the next run once, then null as Android 11 does
    private static final class FakeShaper implements Shaper {

        @Override
        public ShapedRun shape(char[] text, int start, int length, boolean rtl, String fontFile, float size, int style) {
            calls.add(new String(text, start, length) + " " + start + " " + length + " " + rtl + " " + fontFile + " " + size);
            ShapedRun run = next;
            next = null;
            return run;
        }

        ShapedRun next;
        final List<String> calls = new ArrayList<>();

    }

    // Every code point is a glyph of 10 wide
    private static final class Mapper extends CharToGlyphMapper {

        @Override
        public int getGlyphCode(int charCode) {
            return charCode >= 0x10000 ? (1 << 24) | charCode : charCode;
        }

    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == float.class) return 0f;
        if (type == int.class) return 0;
        return null;
    }

    private static final int APP = ShapedRun.APP_FONT;
    private static final int THAI = 2;
    private static final int EMOJI = 5;

    private float size = 17;
    private boolean bold;
    private final FontResource primary = proxy(FontResource.class, (proxy, method, args) ->
            method.getName().equals("getFileName") ? "/fonts/Roboto-Regular.ttf" : defaultValue(method.getReturnType()));
    private final AndroidFallbackFont fallback = new AndroidFallbackFont(primary, new GlyphSource() {
        @Override
        public boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out) {
            return false;
        }

        @Override
        public void render(String text, float sizePx, float[] matrix, int flags, byte[] into) {
        }

        @Override
        public void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int[] box, byte[] into) {
        }
    });
    private final CharToGlyphMapper mapper = new Mapper();
    private final CompositeFontResource composite = proxy(CompositeFontResource.class, (proxy, method, args) -> switch (method.getName()) {
        case "getNumSlots" -> 2;
        case "getSlotResource" -> (int) args[0] == 0 ? primary : fallback;
        case "getGlyphMapper" -> mapper;
        case "getAdvance" -> 10f;
        case "isBold" -> bold;
        case "isColorGlyph" -> InvocationHandler.invokeDefault(proxy, method, args);
        default -> defaultValue(method.getReturnType());
    });
    private final FontStrike strike = proxy(FontStrike.class, (proxy, method, args) -> switch (method.getName()) {
        case "getFontResource" -> composite;
        case "getSize" -> size;
        default -> defaultValue(method.getReturnType());
    });
    private final PGFont font = proxy(PGFont.class, (proxy, method, args) ->
            method.getName().equals("getFontResource") ? composite : defaultValue(method.getReturnType()));
    private final FakeShaper shaper = new FakeShaper();
    private final AndroidShapedLayout layout = new AndroidShapedLayout(shaper);

}

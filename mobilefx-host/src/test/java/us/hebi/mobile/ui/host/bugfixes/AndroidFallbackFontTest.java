package us.hebi.mobile.ui.host.bugfixes;

import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.Glyph;
import com.sun.javafx.geom.transform.Affine2D;
import com.sun.javafx.geom.transform.BaseTransform;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android is asked once per code point whether it has a glyph, once per code point and size for its metrics and once
 * per strike and glyph for its image, whatever layout and rendering ask again. Joiners, selectors and tags are blank
 * without asking. Emoji are color glyphs in BGRA, drawn at the screen's scale.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class AndroidFallbackFontTest {

    @Test
    public void looksUpOncePerCodePoint() {
        var mapper = font.getGlyphMapper();
        for (int i = 0; i < 3; i++) {
            assertEquals(GRINNING, mapper.charToGlyph(GRINNING));
            assertEquals(0, mapper.charToGlyph(THAI), "a miss");
        }
        assertEquals(2, source.measures);

        assertEquals(12.75f, font.getAdvance(GRINNING, 17));
        assertEquals(12.75f, font.getAdvance(GRINNING, 17));
        assertEquals(3, source.measures, "once per size");
    }

    @Test
    public void joinersSelectorsAndTagsAreBlank() {
        var strike = font.getStrike(17, BaseTransform.IDENTITY_TRANSFORM);
        for (int codePoint : new int[]{0x200D, 0xFE0E, 0xFE0F, 0xE0020, 0xE0067, 0xE007F}) {
            assertEquals(codePoint, font.getGlyphMapper().charToGlyph(codePoint));
            assertEquals(0, font.getAdvance(codePoint, 17));
            Glyph glyph = strike.getGlyph(codePoint);
            assertEquals(0, glyph.getWidth());
            assertEquals(0, glyph.getPixelData(0).length);
        }
        assertEquals(0, source.measures);
        assertEquals(0, source.renders);
    }

    @Test
    public void emojiPresentationIsColor() {
        assertTrue(font.isColorGlyph(GRINNING));
        assertFalse(font.isColorGlyph(MIDDLE), "CJK");
        assertFalse(font.isColorGlyph(0x00A9), "copyright, text by default");
    }

    @Test
    public void drawsOncePerStrikeAndGlyph() {
        var strike = font.getStrike(17, BaseTransform.IDENTITY_TRANSFORM);
        Glyph emoji = strike.getGlyph(GRINNING);
        byte[] image = emoji.getPixelData(0);
        for (int i = 0; i < 5; i++) {
            assertSame(image, strike.getGlyph(GRINNING).getPixelData(0));
        }
        assertEquals(1, source.renders);
        assertEquals(GlyphSource.COLOR, source.flags.get(0));
        assertEquals(4 * 19, emoji.getWidth(), "bytes");
        assertEquals(19 * 19 * 4, image.length);

        Glyph cjk = strike.getGlyph(MIDDLE);
        assertEquals(19, cjk.getWidth());
        assertEquals(19 * 19, cjk.getPixelData(0).length);
        assertEquals(0, source.flags.get(1), "a mask");
        assertEquals(2, source.renders);
    }

    @Test
    public void scaledStrikeDrawsAtTheScreensSize() {
        var strike = font.getStrike(17, new Affine2D(3, 0, 0, 3, 0, 0));
        Glyph glyph = strike.getGlyph(MIDDLE);
        glyph.getPixelData(0);
        assertEquals(List.of(51f), source.renderSizes);
        assertNull(source.matrix, "a size, no matrix");
        assertEquals(-1, glyph.getOriginX());
        assertEquals(-51, glyph.getOriginY(), "y down from the baseline");
        assertEquals(53, glyph.getHeight());
        assertEquals(38.25f, glyph.getPixelXAdvance());
        assertEquals(12.75f, glyph.getAdvance(), "user space");
    }

    @Test
    public void colorIsBgra() {
        var strike = font.getStrike(17, BaseTransform.IDENTITY_TRANSFORM);
        byte[] emoji = strike.getGlyph(GRINNING).getPixelData(0);
        assertArrayEquals(new byte[]{30, 20, 10, 40, 30, 20, 10, 40}, Arrays.copyOf(emoji, 8));
        byte[] mask = strike.getGlyph(MIDDLE).getPixelData(0);
        assertArrayEquals(new byte[]{10, 20, 30, 40}, Arrays.copyOf(mask, 4), "as drawn");
    }

    // Glyphs for everything but Thai: an advance of 3/4 the size, an image of the size plus a pixel each way.
    // Images repeat R, G, B, A = 10, 20, 30, 40
    private static final class CountingSource implements GlyphSource {

        @Override
        public boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out) {
            measures++;
            if (text.codePointAt(0) == THAI) return false;
            int size = Math.round(sizePx);
            out[0] = Math.round(sizePx * 0.75f * 64);
            out[1] = -1;
            out[2] = -size;
            out[3] = size + 2;
            out[4] = size + 2;
            return true;
        }

        @Override
        public void render(String text, float sizePx, float[] matrix, int flags, byte[] into) {
            renders++;
            renderSizes.add(sizePx);
            this.matrix = matrix;
            this.flags.add(flags);
            for (int i = 0; i < into.length; i++) {
                into[i] = (byte) (10 * (i % 4 + 1));
            }
        }

        int measures;
        int renders;
        float[] matrix;
        final List<Float> renderSizes = new ArrayList<>();
        final List<Integer> flags = new ArrayList<>();

    }

    private static FontResource regular() {
        return (FontResource) Proxy.newProxyInstance(FontResource.class.getClassLoader(),
                new Class<?>[]{FontResource.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : 0);
    }

    private static final int GRINNING = 0x1F600;
    private static final int MIDDLE = 0x4E2D;
    private static final int THAI = 0x0E01;

    private final CountingSource source = new CountingSource();
    private final AndroidFallbackFont font = new AndroidFallbackFont(regular(), source);

}

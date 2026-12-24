package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.CompositeFontResource;
import com.sun.javafx.font.CompositeStrike;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.FontStrikeDesc;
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
 * Android is asked only once per code point whether it has a glyph, once per code point and size for the metrics, and
 * once per strike and glyph for the image, no matter how often layout and rendering ask. Joiners, selectors, and tags
 * are blank without asking. All glyphs are drawn at the scale of the screen. Emoji are color glyphs in BGRA, and their
 * box in user space stays the one of the user size. Glyphs of a shaped run are drawn by id, once per glyph and size,
 * and cropped to their pixels.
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
    public void imagesOutliveTheirStrikes() {
        double cos = Math.cos(0.5), sin = Math.sin(0.5);
        var scaled = new Affine2D(3, 0, 0, 3, 0, 0);
        var rotated = new Affine2D(cos, sin, -sin, cos, 0, 0);
        for (var transform : new BaseTransform[]{scaled, rotated}) {
            for (int i = 0; i < 3; i++) {
                var strike = font.getStrike(17, transform);
                strike.getGlyph(GRINNING).getPixelData(0);
                strike.getGlyph(MIDDLE).getPixelData(0);
                strike.clearDesc();
            }
        }
        assertEquals(4, source.renders, "both at 51 px, the emoji at 17 px and the mask rotated");
        assertEquals(4, source.measures);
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
    public void colorGlyphsAreAtTheScreensScale() {
        var strike = font.getStrike(16, new Affine2D(3, 0, 0, 3, 0, 0));
        Glyph emoji = strike.getGlyph(GRINNING);
        emoji.getPixelData(0);
        assertEquals(List.of(48f), source.renderSizes);
        assertEquals(4 * 50, emoji.getWidth(), "bytes");
        assertEquals(50, emoji.getHeight());
        assertEquals(-1, emoji.getOriginX());
        assertEquals(-48, emoji.getOriginY());
        assertEquals(36, emoji.getPixelXAdvance());
        assertEquals(12, emoji.getAdvance(), "user space");

        double cos = Math.cos(0.5), sin = Math.sin(0.5);
        font.getStrike(20, new Affine2D(3 * cos, 3 * sin, -3 * sin, 3 * cos, 0, 0))
                .getGlyph(GRINNING).getPixelData(0);
        assertNull(source.matrix, "rotated by the graphics");
        assertEquals(List.of(48f, 20f), source.renderSizes, "at the user size");
    }

    @Test
    public void colorGlyphsKeepTheirUserSpaceBox() throws ReflectiveOperationException {
        // Prism draws a color glyph with the composite strike of the text and a code that contains the slot
        var scaled = composite(16, new Affine2D(3, 0, 0, 3, 0, 0));
        var user = composite(16, BaseTransform.IDENTITY_TRANSFORM);
        int code = 1 << 24 | GRINNING;
        Glyph emoji = scaled.getGlyph(code);
        Glyph plain = user.getGlyph(code);
        assertEquals(3, AndroidFallbackFont.getColorScale(scaled, code));
        assertEquals(1, AndroidFallbackFont.getColorScale(user, code));
        assertEquals(plain.getBBox(), emoji.getBBox());
        assertEquals(plain.getAdvance(), emoji.getAdvance());

        // AndroidColorGlyphScale divides the size of the image by the scale. The result is the size of the user size
        // image, except for the pixel of padding on each side
        float scale = AndroidFallbackFont.getColorScale(scaled, code);
        assertEquals(plain.getOriginX(), emoji.getOriginX() / scale, 1);
        assertEquals(plain.getOriginY(), emoji.getOriginY() / scale, 1);
        assertEquals(plain.getWidth() / 4 - 2, (emoji.getWidth() / 4 - 2) / scale);
        assertEquals(plain.getHeight() - 2, (emoji.getHeight() - 2) / scale);
    }

    @Test
    public void colorIsBgra() {
        var strike = font.getStrike(17, BaseTransform.IDENTITY_TRANSFORM);
        byte[] emoji = strike.getGlyph(GRINNING).getPixelData(0);
        assertArrayEquals(new byte[]{30, 20, 10, 40, 30, 20, 10, 40}, Arrays.copyOf(emoji, 8));
        byte[] mask = strike.getGlyph(MIDDLE).getPixelData(0);
        assertArrayEquals(new byte[]{10, 20, 30, 40}, Arrays.copyOf(mask, 4), "as drawn");
    }

    @Test
    public void shapedGlyphsDrawOncePerGlyphAndSize() {
        int mark = font.getOrCreateHandle(THAI_FONT, MARK, false);
        assertEquals(mark, font.getOrCreateHandle(THAI_FONT, MARK, false));
        for (int i = 0; i < 3; i++) {
            var strike = font.getStrike(17, new Affine2D(3, 0, 0, 3, 0, 0));
            for (int j = 0; j < 3; j++) {
                strike.getGlyph(mark).getPixelData(0);
            }
            strike.clearDesc();
        }
        assertEquals(1, source.glyphRenders);
        assertEquals(List.of(51f), source.renderSizes, "at the screen's scale");

        font.getStrike(20, BaseTransform.IDENTITY_TRANSFORM).getGlyph(mark).getPixelData(0);
        assertEquals(2, source.glyphRenders, "another size");
        assertEquals(0, source.measures, "measured by drawing");
    }

    @Test
    public void shapedMarkIsCroppedLeftOfAndAboveItsOrigin() {
        Glyph glyph = font.getStrike(17, BaseTransform.IDENTITY_TRANSFORM).getGlyph(font.getOrCreateHandle(THAI_FONT, MARK, false));
        byte[] image = glyph.getPixelData(0);
        assertArrayEquals(new int[]{-17, -34, 68, 51}, source.box, "4 by 3 em around the origin");
        assertEquals(-3, glyph.getOriginX());
        assertEquals(-12, glyph.getOriginY());
        assertEquals(3, glyph.getWidth());
        assertEquals(4, glyph.getHeight());
        assertEquals(3 * 4, image.length, "cropped to the drawn pixels");
        for (byte pixel : image) {
            assertEquals(7, pixel);
        }
        assertEquals(0, glyph.getAdvance(), "the run's");
    }

    @Test
    public void shapedColorGlyphsAreBgraAtTheScreensScale() {
        int family = font.getOrCreateHandle(EMOJI_FONT, FAMILY, true);
        assertTrue(font.isColorGlyph(family));
        assertFalse(font.isColorGlyph(font.getOrCreateHandle(EMOJI_FONT, FAMILY, false)), "the same glyph as a mask");

        Glyph glyph = font.getStrike(16, new Affine2D(3, 0, 0, 3, 0, 0)).getGlyph(family);
        byte[] image = glyph.getPixelData(0);
        assertEquals(List.of(48f), source.renderSizes);
        assertEquals(List.of(GlyphSource.COLOR), source.flags);
        assertEquals(4 * 48, glyph.getWidth(), "bytes");
        assertEquals(48, glyph.getHeight());
        assertEquals(0, glyph.getOriginX());
        assertEquals(-47, glyph.getOriginY());
        assertArrayEquals(new byte[]{30, 20, 10, 40}, Arrays.copyOf(image, 4));
    }

    // Has glyphs for everything but Thai. The advance is 3/4 of the size, and the image is the size plus a pixel on
    // each side. Images repeat R, G, B, A = 10, 20, 30, 40. The shaped mark is 3 by 4 px with the value 7, left of and
    // above its origin. Any other shaped glyph is a color glyph of the size with its bottom row on the baseline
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

        @Override
        public void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int[] box, byte[] into) {
            glyphRenders++;
            renderSizes.add(sizePx);
            this.box = box.clone();
            this.flags.add(flags);
            int pixel = (flags & GlyphSource.COLOR) != 0 ? 4 : 1;
            int size = Math.round(sizePx);
            int left = glyph == MARK ? -3 : 0, top = glyph == MARK ? -12 : 1 - size;
            int right = glyph == MARK ? 0 : size, bottom = glyph == MARK ? -8 : 1;
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    int at = ((y - box[1]) * box[2] + x - box[0]) * pixel;
                    for (int b = 0; b < pixel; b++) {
                        into[at + b] = (byte) (pixel == 1 ? 7 : 10 * (b + 1));
                    }
                }
            }
        }

        int measures;
        int renders;
        int glyphRenders;
        int[] box;
        float[] matrix;
        final List<Float> renderSizes = new ArrayList<>();
        final List<Integer> flags = new ArrayList<>();

    }

    // A composite with the font of the app in slot 0 and this one in slot 1, like the ones with the slot of
    // FontFallbackFix
    private FontStrike composite(float size, BaseTransform transform) throws ReflectiveOperationException {
        var resource = (CompositeFontResource) Proxy.newProxyInstance(CompositeFontResource.class.getClassLoader(),
                new Class<?>[]{CompositeFontResource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getNumSlots" -> 2;
                    case "getSlotResource" -> (int) args[0] == 1 ? font : regular();
                    default -> null;
                });
        var constructor = CompositeStrike.class.getDeclaredConstructor(CompositeFontResource.class, float.class,
                BaseTransform.class, int.class, FontStrikeDesc.class);
        constructor.setAccessible(true);
        return constructor.newInstance(resource, size, transform, FontResource.AA_GREYSCALE,
                new FontStrikeDesc(size, transform, FontResource.AA_GREYSCALE));
    }

    private static FontResource regular() {
        return (FontResource) Proxy.newProxyInstance(FontResource.class.getClassLoader(),
                new Class<?>[]{FontResource.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : 0);
    }

    private static final int GRINNING = 0x1F600;
    private static final int MIDDLE = 0x4E2D;
    private static final int THAI = 0x0E01;
    private static final int THAI_FONT = 2;
    private static final int EMOJI_FONT = 5;
    private static final int MARK = 101;
    private static final int FAMILY = 2000;

    private final CountingSource source = new CountingSource();
    private final AndroidFallbackFont font = new AndroidFallbackFont(regular(), source);

}

package us.hebi.mobile.ui.host.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.FontResource;
import com.sun.javafx.font.FontStrike;
import com.sun.javafx.font.FontStrikeDesc;
import com.sun.javafx.font.Glyph;
import com.sun.javafx.font.Metrics;
import com.sun.javafx.font.PrismFontFactory;
import com.sun.javafx.geom.Path2D;
import com.sun.javafx.geom.Point2D;
import com.sun.javafx.geom.RectBounds;
import com.sun.javafx.geom.Shape;
import com.sun.javafx.geom.transform.Affine2D;
import com.sun.javafx.geom.transform.BaseTransform;
import com.sun.javafx.scene.text.GlyphList;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The code points that the app's font lacks, drawn with Android's own fonts through the system's fallback chain
 * (CJK, emoji, Samsung's emoji font). It is the only slot after the primary font of a composite, so the primary
 * always wins and this sees only its misses. A glyph code is its code point. Emoji are color glyphs, which Prism
 * draws as a texture of their own, all others go through the glyph cache's mask like the primary's glyphs.
 * <p>
 * Each code point is looked up once, its advance and bounds measured once per size, and each glyph drawn once per
 * strike, so a glyph that was on screen costs no call into Android. Line metrics stay the primary's. There are no
 * outlines: a glyph drawn as a shape is blank, as color glyphs are on iOS.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class AndroidFallbackFont implements FontResource {

    static final String NAME = "Android Fallback";

    AndroidFallbackFont(FontResource primary, GlyphSource source) {
        this.primary = primary;
        this.source = source;
        style = (primary.isBold() ? GlyphSource.BOLD : 0) | (primary.isItalic() ? GlyphSource.ITALIC : 0);
    }

    // Joiners, variation selectors and tags draw nothing between the code points around them. Sequences need shaping
    static boolean isBlank(int codePoint) {
        return codePoint == 0x200D || codePoint == 0xFE0E || codePoint == 0xFE0F
                || (codePoint >= 0xE0020 && codePoint <= 0xE007F);
    }

    @Override
    public boolean isColorGlyph(int gc) {
        return Character.isEmojiPresentation(gc);
    }

    @Override
    public float getAdvance(int gc, float size) {
        int[] metrics = gc == CharToGlyphMapper.MISSING_GLYPH || isBlank(gc) ? null : metricsAt(gc, size);
        return metrics == null ? 0 : metrics[0] / 64f;
    }

    @Override
    public float[] getGlyphBoundingBox(int gc, float size, float[] retArr) {
        if (retArr == null || retArr.length < 4) {
            retArr = new float[4];
        }
        int[] metrics = gc == CharToGlyphMapper.MISSING_GLYPH || isBlank(gc) ? null : metricsAt(gc, size);
        if (metrics == null || metrics[3] == 0) {
            retArr[0] = retArr[1] = retArr[2] = retArr[3] = 0;
        } else {
            // The image less its pixel on each side, y up
            retArr[0] = metrics[1] + 1;
            retArr[1] = -(metrics[2] + metrics[4] - 1);
            retArr[2] = metrics[1] + metrics[3] - 1;
            retArr[3] = -(metrics[2] + 1);
        }
        return retArr;
    }

    // Advance x64, left, top, width and height at the size in px, null without a glyph. Measured once
    private synchronized int[] metricsAt(int codePoint, float sizePx) {
        long key = ((long) codePoint << 32) | (Float.floatToIntBits(sizePx) & 0xFFFFFFFFL);
        int[] metrics = sizes.get(key);
        if (metrics == null) {
            metrics = measure(codePoint, sizePx, null);
            sizes.put(key, metrics == null ? NO_GLYPH : metrics);
        }
        return metrics == NO_GLYPH ? null : metrics;
    }

    private synchronized int[] measure(int codePoint, float sizePx, float[] matrix) {
        int[] metrics = new int[5];
        return source.measure(Character.toString(codePoint), sizePx, matrix, style, metrics) ? metrics : null;
    }

    private synchronized void render(int codePoint, float sizePx, float[] matrix, boolean color, byte[] into) {
        source.render(Character.toString(codePoint), sizePx, matrix, color ? style | GlyphSource.COLOR : style, into);
    }

    // Prism's color texture is BYTE_BGRA_PRE, Android's bitmap R, G, B, A
    static void swapRedBlue(byte[] image) {
        for (int i = 0; i + 3 < image.length; i += 4) {
            byte red = image[i];
            image[i] = image[i + 2];
            image[i + 2] = red;
        }
    }

    @Override
    public CharToGlyphMapper getGlyphMapper() {
        return mapper;
    }

    // Caches misses too, since the composite asks again for every code point that no slot has
    private final class Mapper extends CharToGlyphMapper {

        @Override
        public int getGlyphCode(int charCode) {
            synchronized (AndroidFallbackFont.this) {
                Integer glyph = codes.get(charCode);
                if (glyph == null) {
                    glyph = lookUp(charCode);
                    codes.put(charCode, glyph);
                }
                return glyph;
            }
        }

        private int lookUp(int codePoint) {
            if (isBlank(codePoint)) {
                return codePoint;
            }
            if (codePoint <= 0 || !Character.isValidCodePoint(codePoint)
                    || codePoint == CharToGlyphMapper.INVISIBLE_GLYPH_ID
                    || Character.getType(codePoint) == Character.SURROGATE) {
                return missingGlyph;
            }
            return metricsAt(codePoint, LOOKUP_SIZE) != null ? codePoint : missingGlyph;
        }

    }

    @Override
    public FontStrike getStrike(float size, BaseTransform transform) {
        return getStrike(size, transform, getDefaultAAMode());
    }

    @Override
    public FontStrike getStrike(float size, BaseTransform transform, int aaMode) {
        FontStrikeDesc desc = new FontStrikeDesc(size, transform, aaMode);
        WeakReference<FontStrike> ref = strikeMap.get(desc);
        FontStrike strike = ref == null ? null : ref.get();
        if (strike == null) {
            strike = new Strike(size, transform, aaMode, desc);
            strikeMap.put(desc, new WeakReference<>(strike));
        }
        return strike;
    }

    // A uniform scale, the screen's, is drawn at the scaled size in px; any other transform as a matrix over the size
    private final class Strike implements FontStrike {

        Strike(float size, BaseTransform transform, int aaMode, FontStrikeDesc desc) {
            this.size = size;
            this.aaMode = aaMode;
            this.desc = desc;
            if (transform.isTranslateOrIdentity()) {
                this.transform = BaseTransform.IDENTITY_TRANSFORM;
                sizePx = size;
                matrix = null;
            } else {
                double mxx = transform.getMxx(), mxy = transform.getMxy();
                double myx = transform.getMyx(), myy = transform.getMyy();
                this.transform = new Affine2D(mxx, myx, mxy, myy, 0, 0);
                boolean uniform = mxy == 0 && myx == 0 && mxx == myy && mxx > 0;
                sizePx = uniform ? (float) (size * mxx) : size;
                matrix = uniform ? null : new float[]{(float) mxx, (float) mxy, (float) myx, (float) myy};
            }
        }

        @Override
        public FontResource getFontResource() {
            return AndroidFallbackFont.this;
        }

        @Override
        public float getSize() {
            return size;
        }

        @Override
        public BaseTransform getTransform() {
            return transform;
        }

        @Override
        public boolean drawAsShapes() {
            float limit = PrismFontFactory.getFontSizeLimit();
            if (matrix == null) {
                return sizePx > limit;
            }
            for (float m : matrix) {
                if (Math.abs(m * size) > limit) return true;
            }
            return false;
        }

        @Override
        public int getQuantizedPosition(Point2D point) {
            point.x = Math.round(point.x);
            point.y = Math.round(point.y);
            return 0;
        }

        @Override
        public Metrics getMetrics() {
            return primary.getStrike(size, transform, aaMode).getMetrics();
        }

        @Override
        public Glyph getGlyph(char symbol) {
            return getGlyph(mapper.charToGlyph(symbol));
        }

        @Override
        public Glyph getGlyph(int glyphCode) {
            synchronized (AndroidFallbackFont.this) {
                return glyphs.computeIfAbsent(glyphCode, code -> new FallbackGlyph(this, code));
            }
        }

        @Override
        public void clearDesc() {
            strikeMap.remove(desc);
        }

        @Override
        public int getAAMode() {
            return aaMode;
        }

        @Override
        public float getCharAdvance(char ch) {
            return getAdvance(mapper.charToGlyph(ch), size);
        }

        @Override
        public Shape getOutline(GlyphList gl, BaseTransform transform) {
            return new Path2D();
        }

        final float size;
        final float sizePx;
        final float[] matrix;
        private final BaseTransform transform;
        private final int aaMode;
        private final FontStrikeDesc desc;
        private final Map<Integer, Glyph> glyphs = new HashMap<>();

    }

    // Measured and drawn on first use and kept, so the glyph cache and color texture ask nothing of Android again
    private final class FallbackGlyph implements Glyph {

        FallbackGlyph(Strike strike, int code) {
            this.strike = strike;
            this.code = code;
            color = isColorGlyph(code);
        }

        private int[] metrics() {
            synchronized (AndroidFallbackFont.this) {
                if (metrics == null) {
                    int[] measured = null;
                    if (code != CharToGlyphMapper.MISSING_GLYPH && !isBlank(code)) {
                        measured = strike.matrix == null
                                ? metricsAt(code, strike.sizePx)
                                : measure(code, strike.size, strike.matrix);
                    }
                    metrics = measured == null ? new int[5] : measured;
                }
                return metrics;
            }
        }

        @Override
        public byte[] getPixelData(int subPixel) {
            synchronized (AndroidFallbackFont.this) {
                if (image == null) {
                    int[] metrics = metrics();
                    image = new byte[getWidth() * metrics[4]];
                    if (image.length > 0) {
                        render(code, strike.sizePx, strike.matrix, color, image);
                        if (color) swapRedBlue(image);
                    }
                }
                return image;
            }
        }

        @Override
        public byte[] getPixelData() {
            return getPixelData(0);
        }

        @Override
        public int getGlyphCode() {
            return code;
        }

        @Override
        public RectBounds getBBox() {
            float[] bb = getGlyphBoundingBox(code, strike.size, null);
            return new RectBounds(bb[0], bb[1], bb[2], bb[3]);
        }

        @Override
        public float getAdvance() {
            return AndroidFallbackFont.this.getAdvance(code, strike.size);
        }

        @Override
        public Shape getShape() {
            return new Path2D();
        }

        @Override
        public float getPixelXAdvance() {
            float advance = metrics()[0] / 64f;
            return strike.matrix == null ? advance : advance * strike.matrix[0];
        }

        @Override
        public float getPixelYAdvance() {
            return strike.matrix == null ? 0 : metrics()[0] / 64f * strike.matrix[2];
        }

        @Override
        public boolean isLCDGlyph() {
            return false;
        }

        // In bytes, as Prism's color path expects
        @Override
        public int getWidth() {
            return metrics()[3] * (color ? 4 : 1);
        }

        @Override
        public int getHeight() {
            return metrics()[4];
        }

        @Override
        public int getOriginX() {
            return metrics()[1];
        }

        @Override
        public int getOriginY() {
            return metrics()[2];
        }

        private final Strike strike;
        private final int code;
        private final boolean color;
        private int[] metrics;
        private byte[] image;

    }

    @Override
    public String getFullName() {
        return NAME;
    }

    @Override
    public String getPSName() {
        return NAME;
    }

    @Override
    public String getFamilyName() {
        return NAME;
    }

    @Override
    public String getFileName() {
        return null;
    }

    @Override
    public String getStyleName() {
        return primary.getStyleName();
    }

    @Override
    public String getLocaleFullName() {
        return NAME;
    }

    @Override
    public String getLocaleFamilyName() {
        return NAME;
    }

    @Override
    public String getLocaleStyleName() {
        return primary.getLocaleStyleName();
    }

    @Override
    public int getFeatures() {
        return 0;
    }

    @Override
    public boolean isBold() {
        return primary.isBold();
    }

    @Override
    public boolean isItalic() {
        return primary.isItalic();
    }

    @Override
    public int getDefaultAAMode() {
        return primary.getDefaultAAMode();
    }

    @Override
    public Map<FontStrikeDesc, WeakReference<FontStrike>> getStrikeMap() {
        return strikeMap;
    }

    @Override
    public Object getPeer() {
        return peer;
    }

    @Override
    public void setPeer(Object peer) {
        this.peer = peer;
    }

    @Override
    public boolean isEmbeddedFont() {
        return false;
    }

    // Any size answers whether a font has the code point
    private static final float LOOKUP_SIZE = 12;
    private static final int[] NO_GLYPH = new int[0];

    private final FontResource primary;
    private final GlyphSource source;
    private final int style;
    private final CharToGlyphMapper mapper = new Mapper();
    private final Map<Integer, Integer> codes = new HashMap<>();
    private final Map<Long, int[]> sizes = new HashMap<>();
    private final Map<FontStrikeDesc, WeakReference<FontStrike>> strikeMap = new ConcurrentHashMap<>();
    private Object peer;

}

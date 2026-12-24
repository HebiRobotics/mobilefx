package us.hebi.mobilefx.host.internal.bugfixes;

import com.sun.javafx.font.CharToGlyphMapper;
import com.sun.javafx.font.CompositeStrike;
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
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Draws the code points that are missing in the font of the app with the fonts of Android. This uses the fallback chain
 * of the system, which includes CJK, emoji, and the emoji font of Samsung. It is the only slot after the primary font
 * of a composite, so it is only used if the primary font does not have the character.
 * <p>
 * A glyph code is the same as the code point. Emoji are color glyphs, which Prism draws as a separate texture in user
 * space. They are drawn at the scale of the screen, and AndroidColorGlyphScale scales them back down. All other glyphs
 * use the mask of the glyph cache in device space, like the glyphs of the primary font.
 * <p>
 * Each code point is looked up once, and the advance and bounds are measured once per size. Each glyph is drawn once
 * per size. The last 512 glyph images are kept across strikes, so showing a glyph again typically needs no call into
 * Android. The line metrics are the ones of the primary font. There are no outlines, so a glyph that is drawn as a
 * shape is blank, like color glyphs on iOS.
 * <p>
 * Glyphs that AndroidShapedLayout placed in one of the Android fonts have codes after the last code point, see
 * GlyphRegistry. They are drawn by glyph id, also once per size and into the same cache.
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

    // Joiners, variation selectors, and tags draw nothing between the surrounding code points. Sequences need shaping
    static boolean isBlank(int codePoint) {
        return codePoint == 0x200D || codePoint == 0xFE0E || codePoint == 0xFE0F
                || (codePoint >= 0xE0020 && codePoint <= 0xE007F);
    }

    // The code for a glyph that AndroidShapedLayout placed in one of the Android fonts
    int getOrCreateHandle(int font, int glyph, boolean color) {
        return registry.getOrCreateHandle(font, glyph, color);
    }

    @Override
    public boolean isColorGlyph(int gc) {
        return GlyphRegistry.isHandle(gc) ? registry.isColor(gc) : Character.isEmojiPresentation(gc);
    }

    // Shaped glyphs get their advance from the run and have no bounds before they are drawn
    private static boolean isUnmeasured(int gc) {
        return gc == CharToGlyphMapper.MISSING_GLYPH || isBlank(gc) || GlyphRegistry.isHandle(gc);
    }

    @Override
    public float getAdvance(int gc, float size) {
        int[] metrics = isUnmeasured(gc) ? null : getGlyphMetrics(gc, size);
        return metrics == null ? 0 : metrics[0] / 64f;
    }

    @Override
    public float[] getGlyphBoundingBox(int gc, float size, float[] retArr) {
        if (retArr == null || retArr.length < 4) {
            retArr = new float[4];
        }
        int[] metrics = isUnmeasured(gc) ? null : getGlyphMetrics(gc, size);
        if (metrics == null || metrics[3] == 0) {
            retArr[0] = retArr[1] = retArr[2] = retArr[3] = 0;
        } else {
            // The image has an extra pixel on each side. y points up
            retArr[0] = metrics[1] + 1;
            retArr[1] = -(metrics[2] + metrics[4] - 1);
            retArr[2] = metrics[1] + metrics[3] - 1;
            retArr[3] = -(metrics[2] + 1);
        }
        return retArr;
    }

    // Advance x64, left, top, width, and height for the size in px. Null without a glyph. Measured once
    private synchronized int[] getGlyphMetrics(int codePoint, float sizePx) {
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

    // The color texture in Prism is BYTE_BGRA_PRE, but the Android bitmap is R, G, B, A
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

    // Also caches missing glyphs, since the composite asks again for every code point that no slot has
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
            return getGlyphMetrics(codePoint, LOOKUP_SIZE) != null ? codePoint : missingGlyph;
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

    // A uniform scale, such as the scale of the screen, is part of the size in px. Any other transform is a matrix on
    // top of the size
    private final class Strike implements FontStrike {

        Strike(float size, BaseTransform transform, int aaMode, FontStrikeDesc desc) {
            this.size = size;
            this.aaMode = aaMode;
            this.desc = desc;
            if (transform.isTranslateOrIdentity()) {
                this.transform = BaseTransform.IDENTITY_TRANSFORM;
                sizePx = size;
                matrix = null;
                colorScale = 1;
            } else {
                double mxx = transform.getMxx(), mxy = transform.getMxy();
                double myx = transform.getMyx(), myy = transform.getMyy();
                this.transform = new Affine2D(mxx, myx, mxy, myy, 0, 0);
                boolean uniform = mxy == 0 && myx == 0 && mxx == myy && mxx > 0;
                sizePx = uniform ? (float) (size * mxx) : size;
                matrix = uniform ? null : new float[]{(float) mxx, (float) mxy, (float) myx, (float) myy};
                colorScale = uniform ? (float) mxx : 1;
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
        final float colorScale;
        private final BaseTransform transform;
        private final int aaMode;
        private final FontStrikeDesc desc;
        private final Map<Integer, Glyph> glyphs = new HashMap<>();

    }

    // Image px of a color glyph per user unit, 1 for any other font. Prism passes the composite strike of the text
    static float getColorScale(FontStrike strike, int glyphCode) {
        if (strike instanceof CompositeStrike composite) {
            strike = composite.getStrikeSlot(composite.getStrikeSlotForGlyph(glyphCode));
        }
        return strike instanceof Strike fallback ? fallback.colorScale : 1;
    }

    // Measured and drawn on the first use and then kept, so the glyph cache and the color texture do not call Android
    // again
    private final class FallbackGlyph implements Glyph {

        FallbackGlyph(Strike strike, int code) {
            this.strike = strike;
            this.code = code;
            color = isColorGlyph(code);
            // the image of a color glyph has the scale of the screen if that is uniform, and the user size for any
            // other transform
            sizePx = color && strike.matrix != null ? strike.size : strike.sizePx;
            matrix = color ? null : strike.matrix;
        }

        private GlyphImage getImage() {
            synchronized (AndroidFallbackFont.this) {
                if (image == null) {
                    image = code == CharToGlyphMapper.MISSING_GLYPH || isBlank(code)
                            ? blank
                            : getGlyphImage(code, sizePx, matrix, color);
                }
                return image;
            }
        }

        private int[] getMetrics() {
            return getImage().metrics;
        }

        @Override
        public byte[] getPixelData(int subPixel) {
            synchronized (AndroidFallbackFont.this) {
                GlyphImage image = getImage();
                if (image.pixels == null) {
                    byte[] pixels = new byte[getWidth() * image.metrics[4]];
                    if (pixels.length > 0) {
                        render(code, sizePx, matrix, color, pixels);
                        if (color) swapRedBlue(pixels);
                    }
                    image.pixels = pixels;
                }
                return image.pixels;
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
            float advance = getMetrics()[0] / 64f;
            return matrix == null ? advance : advance * matrix[0];
        }

        @Override
        public float getPixelYAdvance() {
            return matrix == null ? 0 : getMetrics()[0] / 64f * matrix[2];
        }

        @Override
        public boolean isLCDGlyph() {
            return false;
        }

        // In bytes, as Prism's color path expects
        @Override
        public int getWidth() {
            return getMetrics()[3] * (color ? 4 : 1);
        }

        @Override
        public int getHeight() {
            return getMetrics()[4];
        }

        @Override
        public int getOriginX() {
            return getMetrics()[1];
        }

        @Override
        public int getOriginY() {
            return getMetrics()[2];
        }

        private final Strike strike;
        private final int code;
        private final boolean color;
        private final float sizePx;
        private final float[] matrix;
        private GlyphImage image;

    }

    // Kept across strikes, because Prism only has weak references to them. A new strike then does not need to draw the
    // glyphs again
    private synchronized GlyphImage getGlyphImage(int code, float sizePx, float[] matrix, boolean color) {
        String key = code + " " + sizePx + (matrix == null ? "" : " " + Arrays.toString(matrix));
        GlyphImage image = images.get(key);
        if (image == null) {
            if (GlyphRegistry.isHandle(code)) {
                image = drawShaped(code, sizePx, matrix, color);
            } else {
                int[] metrics = matrix == null ? getGlyphMetrics(code, sizePx) : measure(code, sizePx, matrix);
                image = new GlyphImage(metrics == null ? new int[5] : metrics);
            }
            images.put(key, image);
        }
        return image;
    }

    // Draws into a box of 4 by 3 em around the origin of the glyph, since marks are to the left of and above the
    // origin. The image is then cropped to the drawn pixels, so there is a single drawing per glyph and size and no
    // measuring. The advance of the glyph comes from the run
    private GlyphImage drawShaped(int handle, float sizePx, float[] matrix, boolean color) {
        int[] box = computeShapedBox(sizePx, matrix);
        int pixel = color ? 4 : 1;
        byte[] pixels = new byte[box[2] * box[3] * pixel];
        if (pixels.length > 0) {
            source.renderGlyph(registry.getFont(handle), registry.getGlyph(handle), sizePx, matrix,
                    color ? GlyphSource.COLOR : 0, box, pixels);
        }
        GlyphImage image = crop(box, pixels, pixel);
        if (color) swapRedBlue(image.pixels);
        return image;
    }

    // Left, top, width, and height in px around the origin with y down, transformed by the matrix if there is one
    private static int[] computeShapedBox(float sizePx, float[] matrix) {
        float[] xs = {-sizePx, 3 * sizePx};
        float[] ys = {-2 * sizePx, sizePx};
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (float x : xs) {
            for (float y : ys) {
                float px = matrix == null ? x : matrix[0] * x + matrix[1] * y;
                float py = matrix == null ? y : matrix[2] * x + matrix[3] * y;
                left = Math.min(left, px);
                top = Math.min(top, py);
                right = Math.max(right, px);
                bottom = Math.max(bottom, py);
            }
        }
        int x = (int) Math.floor(left);
        int y = (int) Math.floor(top);
        return new int[]{x, y, (int) Math.ceil(right) - x, (int) Math.ceil(bottom) - y};
    }

    // The smallest image that contains all drawn pixels. The advance in the metrics is 0
    private static GlyphImage crop(int[] box, byte[] pixels, int pixel) {
        int width = box[2];
        int height = box[3];
        int minX = width, minY = height, maxX = -1, maxY = -1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int at = (y * width + x) * pixel;
                for (int b = 0; b < pixel; b++) {
                    if (pixels[at + b] != 0) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                        break;
                    }
                }
            }
        }
        GlyphImage image;
        if (maxX < 0) {
            image = new GlyphImage(new int[5]);
            image.pixels = new byte[0];
            return image;
        }
        int cropWidth = maxX - minX + 1;
        int cropHeight = maxY - minY + 1;
        image = new GlyphImage(new int[]{0, box[0] + minX, box[1] + minY, cropWidth, cropHeight});
        image.pixels = new byte[cropWidth * cropHeight * pixel];
        for (int y = 0; y < cropHeight; y++) {
            System.arraycopy(pixels, ((minY + y) * width + minX) * pixel, image.pixels, y * cropWidth * pixel,
                    cropWidth * pixel);
        }
        return image;
    }

    // Advance x64, left, top, width, and height for one size and matrix, and the image once it was drawn
    private static final class GlyphImage {

        GlyphImage(int[] metrics) {
            this.metrics = metrics;
        }

        final int[] metrics;
        byte[] pixels;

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

    // The size does not matter for checking whether a font has the code point
    private static final float LOOKUP_SIZE = 12;
    private static final int[] NO_GLYPH = new int[0];
    private static final int MAX_IMAGES = 512;

    private final FontResource primary;
    private final GlyphSource source;
    private final int style;
    private final CharToGlyphMapper mapper = new Mapper();
    private final GlyphRegistry registry = new GlyphRegistry();
    private final Map<Integer, Integer> codes = new HashMap<>();
    private final Map<Long, int[]> sizes = new HashMap<>();
    private final GlyphImage blank = new GlyphImage(new int[5]);
    private final Map<String, GlyphImage> images = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, GlyphImage> eldest) {
            return size() > MAX_IMAGES;
        }
    };
    private final Map<FontStrikeDesc, WeakReference<FontStrike>> strikeMap = new ConcurrentHashMap<>();
    private Object peer;

}

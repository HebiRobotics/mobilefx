package us.hebi.mobilefx.host.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.Log;

import java.nio.ByteBuffer;

/**
 * Measures and draws the code points that are missing in the fonts of the app, for AndroidGlyphs in the image. The
 * default typeface of Paint uses the fallback chain of the system, which includes CJK, emoji, and the emoji font of
 * Samsung. The glyphs that DalvikShaper placed in Android fonts are drawn by id.
 * <p>
 * Called from the FX thread and the render thread. AndroidFallbackFont caches the results per size.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class DalvikGlyphs {

    // same values as GlyphSource in the image, BOLD and ITALIC are the styles of Typeface
    private static final int STYLE = Typeface.BOLD_ITALIC;
    private static final int COLOR = 4;

    // Whether a system font has the text. out gets the advance x64, and then left, top, width, and height of the image,
    // all 0 if it draws nothing
    static boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out) {
        Paint paint = createPaint(sizePx, flags);
        if (!paint.hasGlyph(text)) {
            return false;
        }
        Rect image = computeImageBounds(paint, text, matrix);
        out[0] = Math.round(paint.measureText(text) * 64);
        out[1] = image.left;
        out[2] = image.top;
        out[3] = image.width();
        out[4] = image.height();
        return true;
    }

    // Draws into the image with the size from measure: premultiplied R, G, B, A for COLOR, otherwise the coverage
    static void render(String text, float sizePx, float[] matrix, int flags, byte[] into) {
        Paint paint = createPaint(sizePx, flags);
        Rect image = computeImageBounds(paint, text, matrix);
        boolean color = (flags & COLOR) != 0;
        int pixel = color ? 4 : 1;
        if (image.isEmpty() || into.length != image.width() * image.height() * pixel) {
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(image.width(), image.height(),
                color ? Bitmap.Config.ARGB_8888 : Bitmap.Config.ALPHA_8);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(-image.left, -image.top);
        if (matrix != null) {
            canvas.concat(createMatrix(matrix));
        }
        canvas.drawText(text, 0, 0, paint);
        copy(bitmap, image.width() * pixel, image.height(), into);
        if (Log.isLoggable(TAG, Log.VERBOSE)) {
            Log.v(TAG, "glyph U+" + Integer.toHexString(text.codePointAt(0)).toUpperCase() + " at " + sizePx + " px");
        }
    }

    // Draws a glyph id in one of the fonts of DalvikShaper in the same way. left and top are relative to the origin of
    // the glyph
    static void renderGlyph(int font, int glyph, float sizePx, float[] matrix, int flags, int left, int top, int width,
                            int height, byte[] into) {
        boolean color = (flags & COLOR) != 0;
        if (into.length != width * height * (color ? 4 : 1)) {
            return;
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, color ? Bitmap.Config.ARGB_8888 : Bitmap.Config.ALPHA_8);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(-left, -top);
        if (matrix != null) {
            canvas.concat(createMatrix(matrix));
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(sizePx);
        canvas.drawGlyphs(new int[]{glyph}, 0, new float[]{0, 0}, 0, 1, DalvikShaper.getFont(font), paint);
        copy(bitmap, width * (color ? 4 : 1), height, into);
        if (Log.isLoggable(TAG, Log.VERBOSE)) {
            Log.v(TAG, "glyph " + glyph + " of font " + font + " at " + sizePx + " px");
        }
    }

    private static void copy(Bitmap bitmap, int row, int height, byte[] into) {
        if (bitmap.getRowBytes() == row) {
            bitmap.copyPixelsToBuffer(ByteBuffer.wrap(into));
        } else {
            ByteBuffer rows = ByteBuffer.allocate(bitmap.getByteCount());
            bitmap.copyPixelsToBuffer(rows);
            for (int y = 0; y < height; y++) {
                System.arraycopy(rows.array(), y * bitmap.getRowBytes(), into, y * row, row);
            }
        }
        bitmap.recycle();
    }

    private static Paint createPaint(float sizePx, int flags) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, flags & STYLE));
        paint.setTextSize(sizePx);
        return paint;
    }

    // The bounds of the text after applying the matrix, plus a pixel on each side for the antialiasing of the edges
    private static Rect computeImageBounds(Paint paint, String text, float[] matrix) {
        Rect image = new Rect();
        paint.getTextBounds(text, 0, text.length(), image);
        if (image.isEmpty()) {
            image.setEmpty();
            return image;
        }
        if (matrix != null) {
            RectF bounds = new RectF(image);
            createMatrix(matrix).mapRect(bounds);
            bounds.roundOut(image);
        }
        image.inset(-1, -1);
        return image;
    }

    // mxx, mxy, myx, and myy with y down, same as in JavaFX
    private static Matrix createMatrix(float[] values) {
        Matrix matrix = new Matrix();
        matrix.setValues(new float[]{values[0], values[1], 0, values[2], values[3], 0, 0, 0, 1});
        return matrix;
    }

    private static final String TAG = "mobilefx-host";

    private DalvikGlyphs() {
    }

}

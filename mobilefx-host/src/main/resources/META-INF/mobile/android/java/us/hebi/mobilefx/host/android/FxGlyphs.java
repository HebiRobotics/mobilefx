/*
 * Copyright (c) 2026 HEBI Robotics. GNU General Public License version 2 only. HEBI Robotics designates this
 * particular file as subject to the "Classpath" exception as provided in the LICENSE file that accompanied this code.
 */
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
 * The code points that the app's fonts lack, measured and drawn for AndroidGlyphs in the image. Paint's default
 * typeface falls back through the system's chain, which covers CJK, emoji and Samsung's emoji font. Called once
 * per code point and size, and once per glyph and strike, from the FX and the render thread. The glyphs FxShaper
 * placed in Android's fonts are drawn by id, once per glyph and size, from the render thread.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
final class FxGlyphs {

    // GlyphSource in the image: BOLD and ITALIC are Typeface's styles
    private static final int STYLE = Typeface.BOLD_ITALIC;
    private static final int COLOR = 4;

    // Whether a system font has the text. out: advance x64, then left, top, width and height of its image, all 0 for none
    static boolean measure(String text, float sizePx, float[] matrix, int flags, int[] out) {
        Paint paint = paint(sizePx, flags);
        if (!paint.hasGlyph(text)) {
            return false;
        }
        Rect image = image(paint, text, matrix);
        out[0] = Math.round(paint.measureText(text) * 64);
        out[1] = image.left;
        out[2] = image.top;
        out[3] = image.width();
        out[4] = image.height();
        return true;
    }

    // Premultiplied R, G, B, A for COLOR, else the coverage, into the image that measure sized
    static void render(String text, float sizePx, float[] matrix, int flags, byte[] into) {
        Paint paint = paint(sizePx, flags);
        Rect image = image(paint, text, matrix);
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
            canvas.concat(matrix(matrix));
        }
        canvas.drawText(text, 0, 0, paint);
        copy(bitmap, image.width() * pixel, image.height(), into);
        if (Log.isLoggable(TAG, Log.VERBOSE)) {
            Log.v(TAG, "glyph U+" + Integer.toHexString(text.codePointAt(0)).toUpperCase() + " at " + sizePx + " px");
        }
    }

    // A glyph id of one of FxShaper's fonts, the same way into an image at left, top of its origin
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
            canvas.concat(matrix(matrix));
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(sizePx);
        canvas.drawGlyphs(new int[]{glyph}, 0, new float[]{0, 0}, 0, 1, FxShaper.fontOf(font), paint);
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

    private static Paint paint(float sizePx, int flags) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, flags & STYLE));
        paint.setTextSize(sizePx);
        return paint;
    }

    // The text's bounds under the matrix, grown by a pixel on each side for the edges' antialiasing
    private static Rect image(Paint paint, String text, float[] matrix) {
        Rect image = new Rect();
        paint.getTextBounds(text, 0, text.length(), image);
        if (image.isEmpty()) {
            image.setEmpty();
            return image;
        }
        if (matrix != null) {
            RectF bounds = new RectF(image);
            matrix(matrix).mapRect(bounds);
            bounds.roundOut(image);
        }
        image.inset(-1, -1);
        return image;
    }

    // mxx, mxy, myx, myy, y down as JavaFX's
    private static Matrix matrix(float[] values) {
        Matrix matrix = new Matrix();
        matrix.setValues(new float[]{values[0], values[1], 0, values[2], values[3], 0, 0, 0, 1});
        return matrix;
    }

    private static final String TAG = "mobilefx-host";

    private FxGlyphs() {
    }

}

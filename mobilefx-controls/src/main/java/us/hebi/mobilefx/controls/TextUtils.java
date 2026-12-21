package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.control.Control;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Measures text like a Text that is not in a scene. It uses the shared text layout of JavaFX's skins where JavaFX
 * exports their package to mobilefx, such as on the class path. Otherwise it uses one reused Text.
 *
 * @author Florian Enner
 * @since 21 Dec 2026
 */
final class TextUtils {

    private TextUtils() {
    }

    /**
     * @return [px] of the widest line of the text in the font. Null counts as empty
     */
    static double getWidth(Font font, String text) {
        return FAST ? JfxUtils.width(font, text) : textWidth(font, text);
    }

    /**
     * @param text not empty. For an empty text a reused layout keeps the cache key of the previous one
     *             (PrismTextLayout.java:146), and with it the line metrics of another bounds type
     * @return [px] of all lines of the text in the font
     */
    static double getHeight(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        // the skin utilities cannot measure visual bounds
        return FAST && boundsType != TextBoundsType.VISUAL
                ? JfxUtils.height(font, text, lineSpacing, boundsType)
                : textHeight(font, text, lineSpacing, boundsType);
    }

    static double textWidth(Font font, String text) {
        return bounds(font, text, 0, TextBoundsType.LOGICAL).getWidth();
    }

    static double textHeight(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        return bounds(font, text, lineSpacing, boundsType).getHeight();
    }

    // a reentrant or concurrent call uses a new Text, like the helper in jfx's Utils
    private static Bounds bounds(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        Text measure = inUse.compareAndSet(false, true) ? Shared.TEXT : new Text();
        try {
            return measure(measure, font, text, lineSpacing, boundsType);
        } finally {
            if (measure == Shared.TEXT) {
                inUse.set(false);
            }
        }
    }

    private static Bounds measure(Text measure, Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        measure.setFont(font);
        measure.setText(text);
        measure.setLineSpacing(lineSpacing);
        measure.setBoundsType(boundsType);
        return measure.getLayoutBounds();
    }

    // the only use of the internal package, loaded only where JavaFX exports it
    static final class JfxUtils {

        static double width(Font font, String text) {
            return com.sun.javafx.scene.control.skin.Utils.computeTextWidth(font, text, 0);
        }

        static double height(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
            return com.sun.javafx.scene.control.skin.Utils.computeTextHeight(font, text, 0, lineSpacing, boundsType);
        }

    }

    // created on the first fallback measure, so this class holds no node before that
    private static final class Shared {
        static final Text TEXT = new Text();
    }

    private static final boolean FAST = Control.class.getModule()
            .isExported("com.sun.javafx.scene.control.skin", TextUtils.class.getModule());
    private static final AtomicBoolean inUse = new AtomicBoolean();

}

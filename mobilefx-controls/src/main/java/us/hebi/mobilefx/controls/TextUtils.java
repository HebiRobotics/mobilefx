package us.hebi.mobilefx.controls;

import javafx.geometry.Bounds;
import javafx.scene.control.Control;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Measures text with the same result as a Text that is not in a scene. If JavaFX exports the package of the skin
 * utilities to mobilefx, such as on the class path, this uses their shared text layout. Otherwise it reuses a single
 * Text.
 *
 * @author Florian Enner
 * @since 21 Dec 2026
 */
final class TextUtils {

    private TextUtils() {
    }

    /**
     * @return [px] the width of the widest line of the text. Null counts as empty.
     */
    static double getWidth(Font font, String text) {
        return FAST ? JfxUtils.computeTextWidth(font, text) : computeTextWidth(font, text);
    }

    /**
     * @param text not empty. With an empty text a reused layout keeps the cache key of the previous text
     *             (PrismTextLayout.java:146), and also the line metrics of a different bounds type
     * @return [px] the height of all lines of the text
     */
    static double getHeight(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        // the skin utilities cannot measure visual bounds
        return FAST && boundsType != TextBoundsType.VISUAL
                ? JfxUtils.computeTextHeight(font, text, lineSpacing, boundsType)
                : computeTextHeight(font, text, lineSpacing, boundsType);
    }

    static double computeTextWidth(Font font, String text) {
        return computeTextBounds(font, text, 0, TextBoundsType.LOGICAL).getWidth();
    }

    static double computeTextHeight(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
        return computeTextBounds(font, text, lineSpacing, boundsType).getHeight();
    }

    // a reentrant or concurrent call uses a new Text, like the helper in the Utils of JavaFX
    private static Bounds computeTextBounds(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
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

    // the only class that uses the internal package, so it is only loaded if JavaFX exports the package
    static final class JfxUtils {

        static double computeTextWidth(Font font, String text) {
            return com.sun.javafx.scene.control.skin.Utils.computeTextWidth(font, text, 0);
        }

        static double computeTextHeight(Font font, String text, double lineSpacing, TextBoundsType boundsType) {
            return com.sun.javafx.scene.control.skin.Utils.computeTextHeight(font, text, 0, lineSpacing, boundsType);
        }

    }

    // created on the first use of the fallback, so that TextUtils does not hold a node before that
    private static final class Shared {
        static final Text TEXT = new Text();
    }

    private static final boolean FAST = Control.class.getModule()
            .isExported("com.sun.javafx.scene.control.skin", TextUtils.class.getModule());
    private static final AtomicBoolean inUse = new AtomicBoolean();

}

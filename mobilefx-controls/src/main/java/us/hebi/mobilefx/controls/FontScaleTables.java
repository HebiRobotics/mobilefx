package us.hebi.mobilefx.controls;

/**
 * Computes the font size of a {@link TextRole} for the text size of the system. On iOS the sizes follow the Dynamic
 * Type tables, which have a size for each text style and content size category. On Android they follow the nonlinear
 * font scaling that Compose applies.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
final class FontScaleTables {

    /**
     * @param scale Configuration.fontScale on Android. On iOS it is the size of the Body style divided by 17 ([UIFont
     *              preferredFontForTextStyle:UIFontTextStyleBody].pointSize / 17).
     */
    static double computeFontSize(MobileOs platform, TextRole role, double scale) {
        return switch (platform) {
            case IOS -> computeIosSize(role, role.getBasePx(platform), scale);
            case ANDROID -> computeAndroidSize(role.getBasePx(platform), scale);
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    /**
     * Whether the iOS text size is one of the accessibility sizes (AX1 and larger). Similar to
     * UIContentSizeCategory.isAccessibilityCategory.
     */
    static boolean isAccessibilityCategory(double scale) {
        return scale * IosStyle.BODY.pt[LARGE] > IosStyle.BODY.pt[XXX_LARGE];
    }

    /**
     * Whether the iOS text size is AX3 or larger. At these sizes the valueCell in UIKit shows the value below the
     * title.
     */
    static boolean isAx3OrLarger(double scale) {
        return scale * IosStyle.BODY.pt[LARGE] >= IosStyle.BODY.pt[AX3];
    }

    private static double computeIosSize(TextRole role, int base, double scale) {
        return switch (role) {
            case BODY, VALUE, BUTTON -> computeScaledSize(IosStyle.BODY, base, scale);
            case SUBHEADLINE, LABEL_LARGE -> computeScaledSize(IosStyle.SUBHEADLINE, base, scale);
            case CHIP, TITLE_SMALL, FOOTNOTE -> computeScaledSize(IosStyle.FOOTNOTE, base, scale);
            case CAPTION_1, BADGE -> computeScaledSize(IosStyle.CAPTION_1, base, scale);
            case CAPTION_2 -> computeScaledSize(IosStyle.CAPTION_2, base, scale);
            case CALLOUT -> computeScaledSize(IosStyle.CALLOUT, base, scale);
            case HEADLINE -> computeScaledSize(IosStyle.HEADLINE, base, scale);
            case TITLE_3, ACTION -> computeScaledSize(IosStyle.TITLE_3, base, scale);
            case TITLE_2 -> computeScaledSize(IosStyle.TITLE_2, base, scale);
            case TITLE_1 -> computeScaledSize(IosStyle.TITLE_1, base, scale);
            case LARGE_TITLE, BAR_LARGE_TITLE -> computeScaledSize(IosStyle.LARGE_TITLE, base, scale);
            case TITLE_LARGE -> computeScaledSize(IosStyle.HEADLINE, base, scale);
            case BAR_TITLE -> Math.min(computeScaledSize(IosStyle.HEADLINE, base, scale), 21);
            case BAR_BUTTON -> Math.min(computeScaledSize(IosStyle.BODY, base, scale), 21);
            case BAR_SUBTITLED_TITLE -> Math.min(computeScaledSize(IosStyle.SUBHEADLINE, base, scale), 19);
            case BAR_SUBTITLE -> Math.min(computeScaledSize(IosStyle.CAPTION_1, base, scale), 16);
            case MONTH -> Math.min(computeScaledSize(IosStyle.BODY, base, scale), 28);
            case TAB, COUNT, WHEEL, DAY, WEEKDAY, TIME, TIME_INPUT, SEGMENT, TOOLBAR_SEGMENT -> base;
        };
    }

    private static double computeScaledSize(IosStyle style, int base, double scale) {
        return base * style.computePointSize(scale) / style.pt[LARGE];
    }

    // All roles scale the same way, because the typography tokens of Compose Material 3 are all in sp
    // (TypeScaleTokens.kt in androidx).
    private static double computeAndroidSize(int base, double scale) {
        return convert(base, scale);
    }

    private static double convert(double sp, double scale) {
        if (scale < MIN_NONLINEAR_SCALE || scale > SCALES[SCALES.length - 1]) {
            return sp * scale;
        }
        int i = 0;
        while (scale > SCALES[i]) {
            i++;
        }
        double lowScale = i == 0 ? 1 : SCALES[i - 1];
        double low = i == 0 ? sp : lookup(DP[i - 1], sp);
        return Numbers.lerp(low, lookup(DP[i], sp), (scale - lowScale) / (SCALES[i] - lowScale));
    }

    private static double lookup(double[] dp, double sp) {
        int last = SP.length - 1;
        if (sp >= SP[last]) {
            return sp * dp[last] / SP[last];
        } else if (sp <= SP[0]) {
            return sp * dp[0] / SP[0];
        }
        int i = 1;
        while (sp > SP[i]) {
            i++;
        }
        return Numbers.lerp(dp[i - 1], dp[i], (sp - SP[i - 1]) / (SP[i] - SP[i - 1]));
    }

    private static final int LARGE = 3;
    // xxxLarge is the last size before AX1. The Body style has 23 pt at xxxLarge and 28 pt at AX1, with nothing in
    // between.
    private static final int XXX_LARGE = 6;
    private static final int AX3 = 9;

    /**
     * Sizes in pt for the content size categories xSmall, Small, Medium, Large, xLarge, xxLarge, xxxLarge, and AX1 to
     * AX5
     */
    enum IosStyle {

        // Apple HIG Typography JSON, iOS/iPadOS Dynamic Type sizes
        LARGE_TITLE(31, 32, 33, 34, 36, 38, 40, 44, 48, 52, 56, 60),
        TITLE_1(25, 26, 27, 28, 30, 32, 34, 38, 43, 48, 53, 58),
        TITLE_2(19, 20, 21, 22, 24, 26, 28, 34, 39, 44, 50, 56),
        TITLE_3(17, 18, 19, 20, 22, 24, 26, 31, 37, 43, 49, 55),
        HEADLINE(14, 15, 16, 17, 19, 21, 23, 28, 33, 40, 47, 53),
        BODY(14, 15, 16, 17, 19, 21, 23, 28, 33, 40, 47, 53),
        CALLOUT(13, 14, 15, 16, 18, 20, 22, 26, 32, 38, 44, 51),
        SUBHEADLINE(12, 13, 14, 15, 17, 19, 21, 25, 30, 36, 42, 49),
        FOOTNOTE(12, 12, 12, 13, 15, 17, 19, 23, 27, 33, 38, 44),
        CAPTION_1(11, 11, 11, 12, 14, 16, 18, 22, 26, 32, 37, 43),
        CAPTION_2(11, 11, 11, 11, 13, 15, 17, 20, 24, 29, 34, 40);

        IosStyle(int... pt) {
            this.pt = pt;
        }

        /**
         * Returns the size for a scale. The Body size (scale x 17) selects the two closest categories, and the size is
         * interpolated between them. The range is limited to xSmall and AX5.
         */
        double computePointSize(double scale) {
            int[] body = BODY.pt;
            double size = scale * body[LARGE];
            if (size <= body[0]) {
                return pt[0];
            }
            for (int i = 1; i < body.length; i++) {
                if (size <= body[i]) {
                    return Numbers.lerp(pt[i - 1], pt[i], (size - body[i - 1]) / (body[i] - body[i - 1]));
                }
            }
            return pt[pt.length - 1];
        }

        private final int[] pt;

    }

    /**
     * Sizes in pt of symbols that UIKit scales separately from the text. Each symbol has the Body sizes of the
     * categories in which it was measured (iOS 27 simulator), and the size of the symbol in each of them.
     */
    enum IosSymbol {

        // the image of UIListContentConfiguration at xSmall, Large, xxxLarge, AX1, AX3, and AX5
        LIST_IMAGE(new int[]{14, 17, 23, 28, 40, 53}, 23.3, 28, 37.7, 36.3, 41, 54.3),
        // the magnifier and the clear button of UISearchTextField at Large, AX1, and AX5
        SEARCH(new int[]{17, 28, 53}, 20.7, 33, 50),
        SEARCH_CLEAR(new int[]{17, 28, 53}, 20, 33, 49.7),
        // the checkmark and detail button accessories of UITableViewCell at Large, AX3, and AX5
        CHECKMARK(new int[]{17, 40, 53}, 19, 36, 48),
        DETAIL(new int[]{17, 40, 53}, 25.7, 37, 49.3),
        // the xmark of UIButton(type: .close) at Large, AX3, and AX5
        CLOSE(new int[]{17, 40, 53}, 17, 39.67, 52.67);

        IosSymbol(int[] body, double... pt) {
            this.body = body;
            this.pt = pt;
        }

        /**
         * Returns the size relative to the size at Large. It is interpolated between the two measured categories around
         * the Body size (scale x 17), and limited to the measured range.
         */
        double computeFactor(double scale) {
            int large = IosStyle.BODY.pt[LARGE];
            return computePointSize(scale * large) / computePointSize(large);
        }

        private double computePointSize(double size) {
            if (size <= body[0]) {
                return pt[0];
            }
            for (int i = 1; i < body.length; i++) {
                if (size <= body[i]) {
                    return Numbers.lerp(pt[i - 1], pt[i], (size - body[i - 1]) / (body[i] - body[i - 1]));
                }
            }
            return pt[pt.length - 1];
        }

        private final int[] body;
        private final double[] pt;

    }

    // Compose FontScaleConverterFactory.android.kt, the same five tables as Android 14
    private static final double MIN_NONLINEAR_SCALE = 1.03;
    private static final double[] SP = {8, 10, 12, 14, 18, 20, 24, 30, 100};
    private static final double[] SCALES = {1.15, 1.3, 1.5, 1.8, 2.0};
    private static final double[][] DP = {
            {9.2, 11.5, 13.8, 16.4, 19.8, 21.8, 25.2, 30, 100},
            {10.4, 13, 15.6, 18.8, 21.6, 23.6, 26.4, 30, 100},
            {12, 15, 18, 22, 24, 26, 28, 30, 100},
            {14.4, 18, 21.6, 24.4, 27.6, 30.8, 32.8, 34.8, 100},
            {16, 20, 24, 26, 30, 34, 36, 38, 100}
    };

    private FontScaleTables() {
    }

}

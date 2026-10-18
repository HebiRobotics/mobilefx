package us.hebi.mobile.ui.controls;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * The sizes of the {@link TextRole}s at the system's text size, as a stylesheet in a data: URI that
 * {@link MobileTheme} adds to each scene. As an author stylesheet it wins over the theme's sizes, which is the
 * user-agent stylesheet.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class FontScaleSheet {

    /**
     * @param scale the system's text size, 1.0 for the platform's default
     */
    static String of(MobileOs platform, double scale) {
        var css = new StringBuilder();
        for (TextRole role : TextRole.values()) {
            css.append('.').append(role.getStyleClass())
                    .append(" { -fx-font-size: ").append(Math.round(role.basePx(platform) * factor(scale))).append("px; }\n");
        }
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.toString().getBytes(StandardCharsets.UTF_8));
    }

    // TODO: the platforms' tables, iOS Dynamic Type per text style and content size category, Android 14+'s
    //  nonlinear fontScale for large text
    private static double factor(double scale) {
        return scale;
    }

    private FontScaleSheet() {
    }

}

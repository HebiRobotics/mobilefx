package us.hebi.mobilefx.controls;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The platform's theme at the system's text size, as a data: URI for the application's user-agent stylesheet.
 * Each rule with a {@link TextRole}'s style class (_type.scss's type mixin) gets the role's size, the rest stays as is.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class FontScaleSheet {

    /**
     * @param scale the system's text size, 1.0 for the platform's default
     */
    static String of(MobileOs platform, double scale) {
        if (platform != lastPlatform || scale != lastScale) {
            lastSheet = "data:text/css;base64," + Base64.getEncoder().encodeToString(
                    theme(platform, scale).getBytes(StandardCharsets.UTF_8));
            lastPlatform = platform;
            lastScale = scale;
        }
        return lastSheet;
    }

    // the platform's stylesheet with the size of each role's rule rewritten in place
    private static String theme(MobileOs platform, double scale) {
        String name = switch (platform) {
            case IOS -> "theme/ios.css";
            case ANDROID -> "theme/android.css";
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
        String css;
        try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(name, e);
        }
        var out = new StringBuilder(css.length());
        int copied = 0;
        var rule = RULE.matcher(css);
        while (rule.find()) {
            var type = TYPE_CLASS.matcher(COMMENT.matcher(rule.group(1)).replaceAll(""));
            var size = FONT_SIZE.matcher(rule.group(2));
            if (type.find() && size.find()) {
                long px = Math.round(FontScaleTables.px(platform, role(platform, type.group(1)), scale));
                out.append(css, copied, rule.start(2) + size.start(1)).append(' ').append(px).append("px");
                copied = rule.start(2) + size.end(1);
            }
        }
        return out.append(css, copied, css.length()).toString();
    }

    private static TextRole role(MobileOs platform, String name) {
        try {
            return TextRole.valueOf(name.replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("no TextRole for .type-" + name + " of the " + platform + " theme", e);
        }
    }

    // FX thread
    private static MobileOs lastPlatform;
    private static double lastScale;
    private static String lastSheet;
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    // innermost blocks, so a rule under a media query starts after the query's brace
    private static final Pattern RULE = Pattern.compile("([^{}]*)\\{([^{}]*)}");
    private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size:([^;}]*)");
    private static final Pattern TYPE_CLASS = Pattern.compile("\\.type-([\\w-]+)(?![\\w-])");

    private FontScaleSheet() {
    }

}

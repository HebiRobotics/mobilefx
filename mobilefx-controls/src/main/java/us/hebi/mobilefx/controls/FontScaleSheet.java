package us.hebi.mobilefx.controls;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The platform's theme at the system's text size, as a data: URI for the application's user-agent stylesheet.
 * Each rule with a {@link TextRole}'s style class (_type.scss's type mixin) gets the role's size. Each px of a rule
 * with -font-scale-symbol (its symbol mixin) grows as that symbol does. Off Apple's systems the iOS theme's System
 * font becomes the bundled Roboto ({@link MobileTheme#systemFontIsSf}). An app's fonts
 * ({@link MobileTheme#setFontFamily}) replace the theme's fonts. The rest stays as is.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class FontScaleSheet {

    /**
     * @param scale the system's text size, 1.0 for the platform's default, which leaves the sizes as they are
     */
    static synchronized String of(MobileOs platform, double scale) {
        String family = MobileTheme.getFontFamily();
        String medium = MobileTheme.getMediumFontFamily();
        if (platform != lastPlatform || scale != lastScale || !Objects.equals(family, lastFamily)
                || !Objects.equals(medium, lastMedium)) {
            lastSheet = "data:text/css;base64," + Base64.getEncoder().encodeToString(
                    theme(platform, scale, family, medium).getBytes(StandardCharsets.UTF_8));
            lastPlatform = platform;
            lastScale = scale;
            lastFamily = family;
            lastMedium = medium;
        }
        return lastSheet;
    }

    // the platform's stylesheet, with the size in each role's rule and the lengths in each symbol's rule rewritten in
    // place
    private static String theme(MobileOs platform, double scale, String family, String medium) {
        String name = MobileTheme.themeResource(platform);
        String css;
        try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(name, e);
        }
        if (platform == MobileOs.IOS && !MobileTheme.systemFontIsSf()) {
            if (!css.contains(SYSTEM_FONT)) {
                throw new IllegalStateException(name + " has no " + SYSTEM_FONT);
            }
            css = css.replace(SYSTEM_FONT, BUNDLED_FONT);
        }
        if (family != null) {
            css = withFamily(css, family, medium);
        }
        if (scale == 1) {
            return css;
        }
        var out = new StringBuilder(css.length());
        int copied = 0;
        var rule = RULE.matcher(css);
        while (rule.find()) {
            var type = TYPE_CLASS.matcher(COMMENT.matcher(rule.group(1)).replaceAll(""));
            var size = FONT_SIZE.matcher(rule.group(2));
            var symbol = SYMBOL.matcher(rule.group(2));
            if (type.find() && size.find()) {
                long px = Math.round(FontScaleTables.px(platform, role(platform, type.group(1)), scale));
                out.append(css, copied, rule.start(2) + size.start(1)).append(' ').append(px).append("px");
                copied = rule.start(2) + size.end(1);
            } else if (symbol.find()) {
                double factor = symbolScale(platform, symbol.group(1), scale);
                var length = PX.matcher(rule.group(2));
                while (length.find()) {
                    double px = Math.round(Double.parseDouble(length.group(1)) * factor * 100) / 100.0;
                    out.append(css, copied, rule.start(2) + length.start(1)).append(px);
                    copied = rule.start(2) + length.end(1);
                }
            }
        }
        return out.append(css, copied, css.length()).toString();
    }

    // the app families replace the theme families, and the regular family stands in for a missing medium one
    private static String withFamily(String css, String family, String medium) {
        String regular = '"' + family + '"';
        String mediumOrRegular = medium != null ? '"' + medium + '"' : regular;
        return THEME_FAMILY.matcher(css).replaceAll(match -> Matcher.quoteReplacement(
                match.group().equals(MEDIUM_FAMILY) ? mediumOrRegular : regular));
    }

    // a symbol that UIKit sizes on its own, else one that grows as the text of a role
    private static double symbolScale(MobileOs platform, String name, double scale) {
        String constant = name.replace('-', '_').toUpperCase(Locale.ROOT);
        for (var symbol : FontScaleTables.IosSymbol.values()) {
            if (symbol.name().equals(constant)) {
                return symbol.scale(scale);
            }
        }
        TextRole role = role(platform, name);
        return FontScaleTables.px(platform, role, scale) / role.basePx(platform);
    }

    private static TextRole role(MobileOs platform, String name) {
        try {
            return TextRole.valueOf(name.replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("no TextRole for .type-" + name + " of the " + platform + " theme", e);
        }
    }

    // guarded by the class, for of
    private static MobileOs lastPlatform;
    private static double lastScale;
    private static String lastFamily;
    private static String lastMedium;
    private static String lastSheet;
    private static final String SYSTEM_FONT = "-fx-font-family: \"System\";";
    private static final String BUNDLED_FONT = "-fx-font-family: \"Roboto\";";
    private static final String MEDIUM_FAMILY = "\"Roboto Medium\"";
    private static final Pattern THEME_FAMILY = Pattern.compile("\"(Roboto Medium|Roboto|System)\"");
    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    // innermost blocks, so a rule under a media query starts after the query's brace
    private static final Pattern RULE = Pattern.compile("([^{}]*)\\{([^{}]*)}");
    private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size:([^;}]*)");
    private static final Pattern TYPE_CLASS = Pattern.compile("\\.type-([\\w-]+)(?![\\w-])");
    private static final Pattern SYMBOL = Pattern.compile("-font-scale-symbol:\\s*([\\w-]+)");
    private static final Pattern PX = Pattern.compile("(?<![\\w.])(\\d*\\.?\\d+)px");

    private FontScaleSheet() {
    }

}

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
 * Creates the stylesheet of a platform for the text size of the system, as a data: URI for the user-agent stylesheet of
 * the application. Everything stays the same, except for:
 * <ul>
 * <li>Rules with the style class of a {@link TextRole} get the font size of the role (type mixin in _type.scss)</li>
 * <li>All px values in a rule with -font-scale-symbol grow together with that symbol (symbol mixin in _type.scss)</li>
 * <li>The System font in the iOS theme becomes the bundled Roboto on systems without SF
 * ({@link MobileTheme#isSystemFontSf})</li>
 * <li>The fonts of the app replace the fonts of the theme ({@link MobileTheme#setFontFamily})</li>
 * </ul>
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
final class FontScaleStylesheet {

    /**
     * @param scale the text size of the system. 1.0 is the default of the platform and does not change any sizes.
     */
    static synchronized String of(MobileOs platform, double scale) {
        String family = MobileTheme.getFontFamily();
        String medium = MobileTheme.getMediumFontFamily();
        if (platform != lastPlatform || scale != lastScale || !Objects.equals(family, lastFamily)
                || !Objects.equals(medium, lastMedium)) {
            lastSheet = "data:text/css;base64," + Base64.getEncoder().encodeToString(
                    createStylesheet(platform, scale, family, medium).getBytes(StandardCharsets.UTF_8));
            lastPlatform = platform;
            lastScale = scale;
            lastFamily = family;
            lastMedium = medium;
        }
        return lastSheet;
    }

    // Loads the stylesheet of the platform. The font size in the rule of each role and the px values in the rule of
    // each symbol are replaced in place.
    private static String createStylesheet(MobileOs platform, double scale, String family, String medium) {
        String name = MobileTheme.getStylesheetPath(platform);
        String css;
        try (var in = Objects.requireNonNull(MobileTheme.class.getResourceAsStream(name), name)) {
            css = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(name, e);
        }
        if (platform.isIos() && !MobileTheme.isSystemFontSf()) {
            if (!css.contains(SYSTEM_FONT)) {
                throw new IllegalStateException(name + " has no " + SYSTEM_FONT);
            }
            css = css.replace(SYSTEM_FONT, BUNDLED_FONT);
        }
        if (family != null) {
            css = replaceFontFamilies(css, family, medium);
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
                long px = Math.round(FontScaleTables.computeFontSize(platform, findRole(platform, type.group(1)), scale));
                out.append(css, copied, rule.start(2) + size.start(1)).append(' ').append(px).append("px");
                copied = rule.start(2) + size.end(1);
            } else if (symbol.find()) {
                double factor = computeSymbolScale(platform, symbol.group(1), scale);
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
    private static String replaceFontFamilies(String css, String family, String medium) {
        String regular = '"' + family + '"';
        String mediumOrRegular = medium != null ? '"' + medium + '"' : regular;
        return THEME_FAMILY.matcher(css).replaceAll(match -> Matcher.quoteReplacement(
                match.group().equals(MEDIUM_FAMILY) ? mediumOrRegular : regular));
    }

    // the factor of a symbol that UIKit scales separately, otherwise the factor of the text role with that name
    private static double computeSymbolScale(MobileOs platform, String name, double scale) {
        String constant = name.replace('-', '_').toUpperCase(Locale.ROOT);
        for (var symbol : FontScaleTables.IosSymbol.values()) {
            if (symbol.name().equals(constant)) {
                return symbol.computeFactor(scale);
            }
        }
        TextRole role = findRole(platform, name);
        return FontScaleTables.computeFontSize(platform, role, scale) / role.getBasePx(platform);
    }

    private static TextRole findRole(MobileOs platform, String name) {
        try {
            return TextRole.valueOf(name.replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("no TextRole for .type-" + name + " of the " + platform + " theme", e);
        }
    }

    // The arguments and the result of the last call of of(...). The method is synchronized, so the fields belong
    // together.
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
    // matches the innermost blocks, so a rule inside a media query starts after the brace of the query
    private static final Pattern RULE = Pattern.compile("([^{}]*)\\{([^{}]*)}");
    private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size:([^;}]*)");
    private static final Pattern TYPE_CLASS = Pattern.compile("\\.type-([\\w-]+)(?![\\w-])");
    private static final Pattern SYMBOL = Pattern.compile("-font-scale-symbol:\\s*([\\w-]+)");
    private static final Pattern PX = Pattern.compile("(?<![\\w.])(\\d*\\.?\\d+)px");

    private FontScaleStylesheet() {
    }

}

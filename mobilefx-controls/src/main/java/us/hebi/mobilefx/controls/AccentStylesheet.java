package us.hebi.mobilefx.controls;

import javafx.scene.paint.Color;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Creates the color tokens for the seed of an accent color, as a stylesheet in a data: URI that {@link MobileTheme}
 * adds to each scene.
 * <p>
 * Android uses the tonal spot scheme of Material 3, except that the primary keeps the chroma of the seed. The tones of
 * the roles come from ColorSpec2021 in material-color-utilities at standard contrast, where the contrast curves leave
 * them unchanged. iOS only tints the primary and keeps the neutral colors of the system.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class AccentStylesheet {

    // Colors the root in the scheme of the scene, and containers with dark-scheme or light-scheme in their scheme.
    // Returns null without a seed.
    static String of(MobileOs platform, boolean dark, Color light, Color darkSeed) {
        if (light == null && darkSeed == null) {
            return null;
        }
        String key = platform + " " + dark + " " + light + " " + darkSeed;
        if (!key.equals(lastKey)) {
            var css = new StringBuilder();
            appendRule(css, ".root", platform, dark, dark ? darkSeed : light);
            appendRule(css, ".light-scheme", platform, false, light);
            appendRule(css, ".dark-scheme", platform, true, darkSeed);
            lastSheet = createDataUri(css);
            lastKey = key;
        }
        return lastSheet;
    }

    // The stylesheet for a single part of the scene. The part with the style class uses the platform and scheme of the
    // root above it, and containers with dark-scheme or light-scheme inside the part use their scheme.
    static String createScoped(String styleClass, Color light, Color darkSeed) {
        var css = new StringBuilder();
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            String root = ".root:" + platform.name().toLowerCase(Locale.ROOT);
            appendRule(css, root + " ." + styleClass, platform, false, light);
            appendRule(css, root + ":dark ." + styleClass, platform, true, darkSeed);
            appendRule(css, root + " .light-scheme, " + root + ":dark .light-scheme", platform, false, light);
            appendRule(css, root + " .dark-scheme, " + root + ":dark .dark-scheme", platform, true, darkSeed);
        }
        return createDataUri(css);
    }

    private static String createDataUri(StringBuilder css) {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void appendRule(StringBuilder css, String selector, MobileOs platform, boolean dark, Color seed) {
        if (seed == null) {
            return;
        }
        css.append(selector).append(" {\n");
        createTokens(platform, dark, toArgb(seed)).forEach((name, value) -> css.append("    -color-").append(name)
                .append(": ").append(value).append(";\n"));
        css.append("}\n");
    }

    static Map<String, String> createTokens(MobileOs platform, boolean dark, int seed) {
        return switch (platform) {
            case ANDROID -> createAndroidTokens(dark, seed);
            case IOS -> createIosTokens(dark, seed);
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    // The roles of _android-palette.scss. The primary keeps the chroma of the seed as in SchemeFidelity, so a brand
    // color keeps its saturation. The chroma of the other palettes is from SchemeTonalSpot: secondary 16, tertiary 24
    // with the hue turned by 60, neutral 6, and neutral variant 8.
    private static Map<String, String> createAndroidTokens(boolean dark, int seed) {
        var hct = Hct.fromInt(seed);
        double hue = hct.getHue();
        var p = TonalPalette.fromHueAndChroma(hue, hct.getChroma());
        var s = TonalPalette.fromHueAndChroma(hue, 16);
        var t = TonalPalette.fromHueAndChroma((hue + 60) % 360, 24);
        var n = TonalPalette.fromHueAndChroma(hue, 6);
        var nv = TonalPalette.fromHueAndChroma(hue, 8);
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", toHex(p.tone(dark ? 80 : 40)));
        tokens.put("on-primary", toHex(p.tone(dark ? 20 : 100)));
        tokens.put("primary-container", toHex(p.tone(dark ? 30 : 90)));
        tokens.put("inverse-primary", toHex(p.tone(dark ? 40 : 80)));
        tokens.put("on-primary-container", toHex(p.tone(dark ? 90 : 10)));
        tokens.put("secondary", toHex(s.tone(dark ? 80 : 40)));
        tokens.put("on-secondary", toHex(s.tone(dark ? 20 : 100)));
        tokens.put("secondary-container", toHex(s.tone(dark ? 30 : 90)));
        tokens.put("on-secondary-container", toHex(s.tone(dark ? 90 : 10)));
        tokens.put("tertiary", toHex(t.tone(dark ? 80 : 40)));
        tokens.put("on-tertiary", toHex(t.tone(dark ? 20 : 100)));
        tokens.put("tertiary-container", toHex(t.tone(dark ? 30 : 90)));
        tokens.put("on-tertiary-container", toHex(t.tone(dark ? 90 : 10)));
        tokens.put("tab-label-selected", toHex(s.tone(dark ? 80 : 40)));
        tokens.put("on-surface", toHex(n.tone(dark ? 90 : 10)));
        tokens.put("on-surface-variant", toHex(nv.tone(dark ? 80 : 30)));
        tokens.put("outline", toHex(nv.tone(dark ? 60 : 50)));
        tokens.put("outline-variant", toHex(nv.tone(dark ? 30 : 80)));
        tokens.put("surface", toHex(n.tone(dark ? 6 : 98)));
        tokens.put("surface-container-lowest", toHex(n.tone(dark ? 4 : 100)));
        tokens.put("surface-container-low", toHex(n.tone(dark ? 10 : 96)));
        tokens.put("surface-container", toHex(n.tone(dark ? 12 : 94)));
        tokens.put("surface-container-high", toHex(n.tone(dark ? 17 : 92)));
        tokens.put("surface-container-highest", toHex(n.tone(dark ? 22 : 90)));
        if (!dark) {
            tokens.put("shadow", toHex(nv.tone(80)));
        }
        tokens.put("inverse-surface", toHex(n.tone(dark ? 90 : 20)));
        tokens.put("inverse-on-surface", toHex(n.tone(dark ? 20 : 95)));
        int onSurface = n.tone(dark ? 90 : 10);
        tokens.put("joystick-fill", toRgba(onSurface, dark ? 0.16 : 0.12));
        tokens.put("joystick-fill-active", toRgba(onSurface, dark ? 0.24 : 0.16));
        tokens.put("pressed-primary", toRgba(p.tone(dark ? 80 : 40), 0.1));
        tokens.put("map-fill", toRgba(p.tone(dark ? 80 : 40), 0.25));
        tokens.put("button-disabled", toRgba(onSurface, 0.1));
        tokens.put("button-fg-disabled", toRgba(nv.tone(dark ? 80 : 30), 0.38));
        tokens.put("button-tonal-disabled", toRgba(onSurface, 0.12));
        tokens.put("button-tonal-fg-disabled", toRgba(onSurface, 0.38));
        tokens.put("button-outline-disabled", toRgba(nv.tone(dark ? 30 : 80), 0.1));
        int surface = n.tone(dark ? 6 : 98);
        tokens.put("content-disabled", toRgba(onSurface, 0.38));
        tokens.put("container-disabled", toRgba(onSurface, 0.12));
        tokens.put("content-disabled-opaque", toHex(blend(onSurface, surface, 0.38)));
        tokens.put("container-disabled-opaque", toHex(blend(onSurface, surface, 0.12)));
        tokens.put("switch-track-disabled", toHex(blend(n.tone(dark ? 22 : 90), surface, 0.12)));
        tokens.put("icon-button-outline-disabled", toRgba(nv.tone(dark ? 30 : 80), 0.38));
        tokens.put("filled-field-indicator-disabled", toHex(blend(onSurface, n.tone(dark ? 22 : 90), 0.38)));
        tokens.put("calendar-selected-disabled", toRgba(p.tone(dark ? 80 : 40), 0.38));
        tokens.put("calendar-selected-fg-disabled", toRgba(p.tone(dark ? 20 : 100), 0.38));
        return tokens;
    }

    // the seed is used for fills and text like the tint in UIKit, so text with a light seed is hard to read
    private static Map<String, String> createIosTokens(boolean dark, int seed) {
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", toHex(seed));
        // white as on the filled buttons in UIKit, and black only if the tint is too light for white
        int onPrimary = computeContrast(seed, WHITE) >= 3 ? WHITE : BLACK;
        tokens.put("on-primary", toHex(onPrimary));
        // the fill of UIButton.Configuration.tinted, measured on the iPhone as the tint at 18 % over white and 25 %
        // over black
        tokens.put("primary-container", toHex(blend(seed, dark ? BLACK : WHITE, dark ? 0.25 : 0.18)));
        // The highlighted buttons, measured on the iPhone, in this order: the plain label and the filled fill, the
        // filled label, the tinted fill, and the tinted label. Most have a lower alpha in light mode and are lighter in
        // dark mode.
        tokens.put("button-primary-pressed", dark ? toHex(blend(WHITE, seed, 0.2)) : toRgba(seed, 0.75));
        tokens.put("button-on-primary-pressed", toRgba(onPrimary, 0.75));
        tokens.put("button-primary-container-pressed", toHex(blend(seed, dark ? BLACK : WHITE, dark ? 0.175 : 0.117)));
        tokens.put("button-on-primary-container-pressed", dark ? toHex(blend(WHITE, seed, 0.1)) : toRgba(seed, 0.75));
        tokens.put("map-fill", toRgba(seed, 0.25));
        tokens.put("calendar-today", toRgba(seed, 0.12));
        tokens.put("calendar-day-pressed", toRgba(seed, 0.06));
        return tokens;
    }

    // the top over the bottom, opaque
    private static int blend(int top, int bottom, double alpha) {
        return ColorUtils.argbFromRgb(mix(ColorUtils.redFromArgb(top), ColorUtils.redFromArgb(bottom), alpha),
                mix(ColorUtils.greenFromArgb(top), ColorUtils.greenFromArgb(bottom), alpha),
                mix(ColorUtils.blueFromArgb(top), ColorUtils.blueFromArgb(bottom), alpha));
    }

    private static int mix(int top, int bottom, double alpha) {
        return (int) Math.round(top * alpha + bottom * (1 - alpha));
    }

    // the WCAG contrast ratio of the relative luminances
    static double computeContrast(int argb1, int argb2) {
        double y1 = ColorUtils.yFromLstar(ColorUtils.lstarFromArgb(argb1));
        double y2 = ColorUtils.yFromLstar(ColorUtils.lstarFromArgb(argb2));
        return (Math.max(y1, y2) + 5) / (Math.min(y1, y2) + 5);
    }

    private static int toArgb(Color color) {
        return ColorUtils.argbFromRgb((int) Math.round(color.getRed() * 255), (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255));
    }

    private static String toHex(int argb) {
        return String.format(Locale.ROOT, "#%06x", argb & 0xffffff);
    }

    private static String toRgba(int argb, double alpha) {
        return "rgba(" + ColorUtils.redFromArgb(argb) + ", " + ColorUtils.greenFromArgb(argb) + ", "
                + ColorUtils.blueFromArgb(argb) + ", " + alpha + ")";
    }

    private AccentStylesheet() {
    }

    private static final int WHITE = 0xffffffff;
    private static final int BLACK = 0xff000000;
    private static String lastKey;
    private static String lastSheet;

}

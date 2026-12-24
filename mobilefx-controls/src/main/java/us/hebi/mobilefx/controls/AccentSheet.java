package us.hebi.mobilefx.controls;

import javafx.scene.paint.Color;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The color tokens of an accent seed, as a stylesheet in a data: URI that {@link MobileTheme} adds to each scene.
 * Android takes Material 3's tonal spot scheme of the seed. The tones of the roles are those of
 * material-color-utilities' ColorSpec2021 at standard contrast, where its contrast curves leave them unchanged. iOS
 * tints only the primary and keeps the system's neutrals.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class AccentSheet {

    // the root in the scene's scheme, and the containers with dark-scheme or light-scheme in theirs. Null without a
    // seed
    static String of(MobileOs platform, boolean dark, Color light, Color darkSeed) {
        if (light == null && darkSeed == null) {
            return null;
        }
        String key = platform + " " + dark + " " + light + " " + darkSeed;
        if (!key.equals(lastKey)) {
            var css = new StringBuilder();
            rule(css, ".root", platform, dark, dark ? darkSeed : light);
            rule(css, ".light-scheme", platform, false, light);
            rule(css, ".dark-scheme", platform, true, darkSeed);
            lastSheet = dataUri(css);
            lastKey = key;
        }
        return lastSheet;
    }

    // a part with the style class in the platform and scheme of the root above it, and the containers with
    // dark-scheme or light-scheme in it in theirs, as the part's own stylesheet
    static String scoped(String styleClass, Color light, Color darkSeed) {
        var css = new StringBuilder();
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            String root = ".root:" + platform.name().toLowerCase(Locale.ROOT);
            rule(css, root + " ." + styleClass, platform, false, light);
            rule(css, root + ":dark ." + styleClass, platform, true, darkSeed);
            rule(css, root + " .light-scheme, " + root + ":dark .light-scheme", platform, false, light);
            rule(css, root + " .dark-scheme, " + root + ":dark .dark-scheme", platform, true, darkSeed);
        }
        return dataUri(css);
    }

    private static String dataUri(StringBuilder css) {
        return "data:text/css;base64," + Base64.getEncoder().encodeToString(css.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void rule(StringBuilder css, String selector, MobileOs platform, boolean dark, Color seed) {
        if (seed == null) {
            return;
        }
        css.append(selector).append(" {\n");
        tokens(platform, dark, argb(seed)).forEach((name, value) -> css.append("    -color-").append(name)
                .append(": ").append(value).append(";\n"));
        css.append("}\n");
    }

    static Map<String, String> tokens(MobileOs platform, boolean dark, int seed) {
        return switch (platform) {
            case ANDROID -> android(dark, seed);
            case IOS -> ios(dark, seed);
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    // the roles of _android-palette.scss: primary at the seed's own chroma as in SchemeFidelity, so a brand color
    // keeps its saturation. Secondary 16, tertiary 24 at the hue turned by 60, neutral 6, and neutral variant 8 as in
    // SchemeTonalSpot
    private static Map<String, String> android(boolean dark, int seed) {
        var hct = Hct.fromInt(seed);
        double hue = hct.getHue();
        var p = TonalPalette.fromHueAndChroma(hue, hct.getChroma());
        var s = TonalPalette.fromHueAndChroma(hue, 16);
        var t = TonalPalette.fromHueAndChroma((hue + 60) % 360, 24);
        var n = TonalPalette.fromHueAndChroma(hue, 6);
        var nv = TonalPalette.fromHueAndChroma(hue, 8);
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", hex(p.tone(dark ? 80 : 40)));
        tokens.put("on-primary", hex(p.tone(dark ? 20 : 100)));
        tokens.put("primary-container", hex(p.tone(dark ? 30 : 90)));
        tokens.put("inverse-primary", hex(p.tone(dark ? 40 : 80)));
        tokens.put("on-primary-container", hex(p.tone(dark ? 90 : 10)));
        tokens.put("secondary", hex(s.tone(dark ? 80 : 40)));
        tokens.put("on-secondary", hex(s.tone(dark ? 20 : 100)));
        tokens.put("secondary-container", hex(s.tone(dark ? 30 : 90)));
        tokens.put("on-secondary-container", hex(s.tone(dark ? 90 : 10)));
        tokens.put("tertiary", hex(t.tone(dark ? 80 : 40)));
        tokens.put("on-tertiary", hex(t.tone(dark ? 20 : 100)));
        tokens.put("tertiary-container", hex(t.tone(dark ? 30 : 90)));
        tokens.put("on-tertiary-container", hex(t.tone(dark ? 90 : 10)));
        tokens.put("tab-label-selected", hex(s.tone(dark ? 80 : 40)));
        tokens.put("on-surface", hex(n.tone(dark ? 90 : 10)));
        tokens.put("on-surface-variant", hex(nv.tone(dark ? 80 : 30)));
        tokens.put("outline", hex(nv.tone(dark ? 60 : 50)));
        tokens.put("outline-variant", hex(nv.tone(dark ? 30 : 80)));
        tokens.put("surface", hex(n.tone(dark ? 6 : 98)));
        tokens.put("surface-container-lowest", hex(n.tone(dark ? 4 : 100)));
        tokens.put("surface-container-low", hex(n.tone(dark ? 10 : 96)));
        tokens.put("surface-container", hex(n.tone(dark ? 12 : 94)));
        tokens.put("surface-container-high", hex(n.tone(dark ? 17 : 92)));
        tokens.put("surface-container-highest", hex(n.tone(dark ? 22 : 90)));
        if (!dark) {
            tokens.put("shadow", hex(nv.tone(80)));
        }
        tokens.put("inverse-surface", hex(n.tone(dark ? 90 : 20)));
        tokens.put("inverse-on-surface", hex(n.tone(dark ? 20 : 95)));
        int onSurface = n.tone(dark ? 90 : 10);
        tokens.put("joystick-fill", rgba(onSurface, dark ? 0.16 : 0.12));
        tokens.put("joystick-fill-active", rgba(onSurface, dark ? 0.24 : 0.16));
        tokens.put("pressed-primary", rgba(p.tone(dark ? 80 : 40), 0.1));
        tokens.put("map-fill", rgba(p.tone(dark ? 80 : 40), 0.25));
        tokens.put("button-disabled", rgba(onSurface, 0.1));
        tokens.put("button-fg-disabled", rgba(nv.tone(dark ? 80 : 30), 0.38));
        tokens.put("button-tonal-disabled", rgba(onSurface, 0.12));
        tokens.put("button-tonal-fg-disabled", rgba(onSurface, 0.38));
        tokens.put("button-outline-disabled", rgba(nv.tone(dark ? 30 : 80), 0.1));
        int surface = n.tone(dark ? 6 : 98);
        tokens.put("content-disabled", rgba(onSurface, 0.38));
        tokens.put("container-disabled", rgba(onSurface, 0.12));
        tokens.put("content-disabled-opaque", hex(blend(onSurface, surface, 0.38)));
        tokens.put("container-disabled-opaque", hex(blend(onSurface, surface, 0.12)));
        tokens.put("switch-track-disabled", hex(blend(n.tone(dark ? 22 : 90), surface, 0.12)));
        tokens.put("icon-button-outline-disabled", rgba(nv.tone(dark ? 30 : 80), 0.38));
        tokens.put("filled-field-indicator-disabled", hex(blend(onSurface, n.tone(dark ? 22 : 90), 0.38)));
        tokens.put("calendar-selected-disabled", rgba(p.tone(dark ? 80 : 40), 0.38));
        tokens.put("calendar-selected-fg-disabled", rgba(p.tone(dark ? 20 : 100), 0.38));
        return tokens;
    }

    // the seed fills and colors text as UIKit's tint does, which makes a light seed hard to read as text
    private static Map<String, String> ios(boolean dark, int seed) {
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", hex(seed));
        // white as on UIKit's filled buttons, and black only on a tint too light for white
        int onPrimary = contrast(seed, WHITE) >= 3 ? WHITE : BLACK;
        tokens.put("on-primary", hex(onPrimary));
        // UIButton.Configuration.tinted's fill, measured on the iPhone as the tint at 18 % over white and 25 % over
        // black
        tokens.put("primary-container", hex(blend(seed, dark ? BLACK : WHITE, dark ? 0.25 : 0.18)));
        // the highlighted buttons, measured on the iPhone: the plain label, the filled fill, the filled label, and the
        // tinted fill and label, at a lower alpha in light and lighter in dark
        tokens.put("button-primary-pressed", dark ? hex(blend(WHITE, seed, 0.2)) : rgba(seed, 0.75));
        tokens.put("button-on-primary-pressed", rgba(onPrimary, 0.75));
        tokens.put("button-primary-container-pressed", hex(blend(seed, dark ? BLACK : WHITE, dark ? 0.175 : 0.117)));
        tokens.put("button-on-primary-container-pressed", dark ? hex(blend(WHITE, seed, 0.1)) : rgba(seed, 0.75));
        tokens.put("map-fill", rgba(seed, 0.25));
        tokens.put("calendar-today", rgba(seed, 0.12));
        tokens.put("calendar-day-pressed", rgba(seed, 0.06));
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

    // WCAG's ratio of the relative luminances
    static double contrast(int argb1, int argb2) {
        double y1 = ColorUtils.yFromLstar(ColorUtils.lstarFromArgb(argb1));
        double y2 = ColorUtils.yFromLstar(ColorUtils.lstarFromArgb(argb2));
        return (Math.max(y1, y2) + 5) / (Math.min(y1, y2) + 5);
    }

    private static int argb(Color color) {
        return ColorUtils.argbFromRgb((int) Math.round(color.getRed() * 255), (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255));
    }

    private static String hex(int argb) {
        return String.format(Locale.ROOT, "#%06x", argb & 0xffffff);
    }

    private static String rgba(int argb, double alpha) {
        return "rgba(" + ColorUtils.redFromArgb(argb) + ", " + ColorUtils.greenFromArgb(argb) + ", "
                + ColorUtils.blueFromArgb(argb) + ", " + alpha + ")";
    }

    private AccentSheet() {
    }

    private static final int WHITE = 0xffffffff;
    private static final int BLACK = 0xff000000;
    private static String lastKey;
    private static String lastSheet;

}

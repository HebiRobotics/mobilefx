package us.hebi.mobile.ui.controls;

import javafx.scene.paint.Color;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The color tokens of an accent seed, as a stylesheet in a data: URI that {@link MobileTheme} adds to each scene.
 * Android takes Material 3's tonal spot scheme of the seed, the tones of the roles as material-color-utilities'
 * ColorSpec2021 has them at standard contrast, where its contrast curves leave them as they are. iOS tints only
 * the primary and keeps the system's neutrals.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
final class AccentSheet {

    static String of(MobileOs platform, boolean dark, Color seed) {
        String key = platform + " " + dark + " " + seed;
        if (!key.equals(lastKey)) {
            var css = new StringBuilder(".root {\n");
            tokens(platform, dark, argb(seed)).forEach((name, value) -> css.append("    -color-").append(name)
                    .append(": ").append(value).append(";\n"));
            css.append("}\n");
            lastSheet = "data:text/css;base64," + Base64.getEncoder().encodeToString(css.toString().getBytes(StandardCharsets.UTF_8));
            lastKey = key;
        }
        return lastSheet;
    }

    static Map<String, String> tokens(MobileOs platform, boolean dark, int seed) {
        return switch (platform) {
            case ANDROID -> android(dark, seed);
            case IOS -> ios(seed);
            case DESKTOP -> throw new IllegalArgumentException("no theme for " + platform);
        };
    }

    // the roles of _android-palette.scss, primary at the seed's own chroma as SchemeFidelity, so a brand color keeps
    // its saturation, secondary 16, neutral 6 and neutral variant 8 as SchemeTonalSpot
    private static Map<String, String> android(boolean dark, int seed) {
        var hct = Hct.fromInt(seed);
        double hue = hct.getHue();
        var p = TonalPalette.fromHueAndChroma(hue, hct.getChroma());
        var s = TonalPalette.fromHueAndChroma(hue, 16);
        var n = TonalPalette.fromHueAndChroma(hue, 6);
        var nv = TonalPalette.fromHueAndChroma(hue, 8);
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", hex(p.tone(dark ? 80 : 40)));
        tokens.put("on-primary", hex(p.tone(dark ? 20 : 100)));
        tokens.put("primary-container", hex(p.tone(dark ? 30 : 90)));
        tokens.put("inverse-primary", hex(p.tone(dark ? 40 : 80)));
        tokens.put("on-primary-container", hex(p.tone(dark ? 90 : 10)));
        tokens.put("secondary-container", hex(s.tone(dark ? 30 : 90)));
        tokens.put("on-secondary-container", hex(s.tone(dark ? 90 : 10)));
        tokens.put("neutral-fg", hex(s.tone(dark ? 80 : 40))); // secondary
        int[] base = dark ? new int[]{95, 90, 80, 70, 60, 40, 30, 22, 17, 12} : new int[]{95, 90, 80, 70, 60, 50, 40, 30, 20, 10};
        for (int i = 0; i < base.length; i++) {
            tokens.put("base-" + i, hex(n.tone(base[i])));
        }
        tokens.put("on-surface", hex(n.tone(dark ? 90 : 10)));
        tokens.put("on-surface-variant", hex(nv.tone(dark ? 80 : 30)));
        tokens.put("outline", hex(nv.tone(dark ? 60 : 50)));
        tokens.put("outline-variant", hex(nv.tone(dark ? 30 : 80)));
        tokens.put("surface", hex(n.tone(dark ? 6 : 98)));
        tokens.put("surface-container-low", hex(n.tone(dark ? 10 : 96)));
        tokens.put("surface-container", hex(n.tone(dark ? 12 : 94)));
        tokens.put("surface-container-high", hex(n.tone(dark ? 17 : 92)));
        tokens.put("surface-container-highest", hex(n.tone(dark ? 22 : 90)));
        if (!dark) {
            tokens.put("shadow", hex(nv.tone(80)));
        }
        tokens.put("inverse-surface", hex(n.tone(dark ? 90 : 20)));
        tokens.put("neutral-emphasis", hex(dark ? nv.tone(60) : n.tone(40)));
        int onSurface = n.tone(dark ? 90 : 10);
        tokens.put("joystick-fill", rgba(onSurface, dark ? 0.16 : 0.12));
        tokens.put("joystick-fill-active", rgba(onSurface, dark ? 0.24 : 0.16));
        return tokens;
    }

    // the seed fills and writes as UIKit's tint, which a light seed leaves hard to read as text
    private static Map<String, String> ios(int seed) {
        var tokens = new LinkedHashMap<String, String>();
        tokens.put("primary", hex(seed));
        // white as on UIKit's filled buttons, black only on a tint too light for it
        tokens.put("on-primary", contrast(seed, WHITE) >= 3 ? hex(WHITE) : hex(BLACK));
        return tokens;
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

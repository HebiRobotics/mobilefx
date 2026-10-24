package us.hebi.mobile.ui.controls;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tokens of a seed: Android's secondary and neutral roles against the vectors of material-color-utilities'
 * SchemeTonalSpotTests.swift (commit dd62982dfdefdfc9232ce8d76e122fb1c6d188ae), its primary roles against Material
 * 3's baseline scheme, iOS's tint and its readable text
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class AccentSheetTest {

    @Test
    public void androidLightFromHighChromaColor() {
        var tokens = AccentSheet.tokens(MobileOs.ANDROID, false, 0xfffa2bec);
        assertRoles(tokens, Map.of(
                "neutral-muted", "#f8daee", // secondaryContainer
                "bg-default", "#fff7f9", // surface
                "fg-default", "#201a1e", // onSurface
                "fg-muted", "#4e444b", // onSurfaceVariant
                "border-default", "#80747b", // outline
                "border-muted", "#d2c2cb")); // outlineVariant
        assertEquals("#362e33", tokens.get("neutral-emphasis-plus"), "inverseSurface");
    }

    @Test
    public void androidDarkFromHighChromaColor() {
        var tokens = AccentSheet.tokens(MobileOs.ANDROID, true, 0xfffa2bec);
        assertRoles(tokens, Map.of(
                "neutral-muted", "#554050",
                "bg-default", "#181216",
                "fg-default", "#ecdfe5",
                "fg-muted", "#d2c2cb",
                "border-default", "#9a8d95",
                "border-muted", "#4e444b"));
        assertEquals("#ecdfe5", tokens.get("neutral-emphasis-plus"), "inverseSurface");
    }

    // the primary roles of Material 3's baseline scheme, which keeps the seed's chroma too
    @Test
    public void androidFromBaselineSeed() {
        var light = AccentSheet.tokens(MobileOs.ANDROID, false, 0xff6750a4);
        assertEquals("#6750a4", light.get("accent"));
        assertEquals("#ffffff", light.get("fg-on-accent"));
        assertBaseline("#eaddff", light.get("accent-subtle"));
        assertBaseline("#21005d", light.get("fg-on-accent-subtle"));
        assertBaseline("#625b71", light.get("neutral-fg"));
        assertBaseline("#1d192b", light.get("fg-on-neutral-muted"));
        assertEquals("#fdf7ff", light.get("bg-default"));
        assertEquals("#1d1b20", light.get("fg-default"));
        var dark = AccentSheet.tokens(MobileOs.ANDROID, true, 0xff6750a4);
        assertBaseline("#d0bcff", dark.get("accent"));
        assertBaseline("#381e72", dark.get("fg-on-accent"));
        assertBaseline("#4f378b", dark.get("accent-subtle"));
        assertBaseline("#eaddff", dark.get("fg-on-accent-subtle"));
        assertBaseline("#ccc2dc", dark.get("neutral-fg"));
        assertBaseline("#e8def8", dark.get("fg-on-neutral-muted"));
        assertEquals("#141218", dark.get("bg-default"));
        assertEquals("#e6e0e9", dark.get("fg-default"));
    }

    // the seed fills, the text darkens to 4.5:1 on the gray page, and on the dark cell the seed reaches it
    @Test
    public void iosTintsTheAccentOnly() {
        var light = AccentSheet.tokens(MobileOs.IOS, false, 0xffe96e38);
        assertEquals(Map.of("accent", "#e96e38", "accent-fg", light.get("accent-fg"), "fg-on-accent", "#ffffff"), light);
        int text = Integer.parseInt(light.get("accent-fg").substring(1), 16) | 0xff000000;
        assertTrue(AccentSheet.contrast(text, 0xfff2f2f7) >= 4.5, light.get("accent-fg"));
        assertTrue(AccentSheet.contrast(text, 0xfff2f2f7) < 4.7, light.get("accent-fg") + " only as dark as it needs");

        var dark = AccentSheet.tokens(MobileOs.IOS, true, 0xffe96e38);
        assertEquals(Map.of("accent", "#e96e38", "accent-fg", "#e96e38", "fg-on-accent", "#ffffff"), dark);
        assertEquals("#ffffff", AccentSheet.tokens(MobileOs.IOS, false, 0xff007aff).get("fg-on-accent"), "systemBlue");
        assertEquals("#000000", AccentSheet.tokens(MobileOs.IOS, false, 0xffffcc00).get("fg-on-accent"), "systemYellow");
    }

    // the published baseline, within one step per channel of the older tool that rounded it
    private static void assertBaseline(String expected, String actual) {
        int a = Integer.parseInt(expected.substring(1), 16);
        int b = Integer.parseInt(actual.substring(1), 16);
        for (int shift = 0; shift <= 16; shift += 8) {
            assertTrue(Math.abs((a >> shift & 0xff) - (b >> shift & 0xff)) <= 1, expected + " vs " + actual);
        }
    }

    private static void assertRoles(Map<String, String> tokens, Map<String, String> expected) {
        expected.forEach((name, value) -> assertEquals(value, tokens.get(name), name));
    }

}

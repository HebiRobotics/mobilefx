package us.hebi.mobilefx.controls;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tokens that AccentStylesheet derives from a seed color. The secondary and neutral roles on Android are compared
 * to the vectors in SchemeTonalSpotTests.swift of material-color-utilities (commit
 * dd62982dfdefdfc9232ce8d76e122fb1c6d188ae), and the primary roles to the baseline scheme of Material 3. On iOS it
 * checks the tint and the label on top of it.
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class AccentStylesheetTest {

    @Test
    public void androidLightFromHighChromaColor() {
        var tokens = AccentStylesheet.createTokens(MobileOs.ANDROID, false, 0xfffa2bec);
        assertRoles(tokens, Map.of(
                "secondary-container", "#f8daee",
                "surface", "#fff7f9",
                "on-surface", "#201a1e",
                "on-surface-variant", "#4e444b",
                "outline", "#80747b",
                "outline-variant", "#d2c2cb"));
        assertEquals("#362e33", tokens.get("inverse-surface"));
    }

    @Test
    public void androidDarkFromHighChromaColor() {
        var tokens = AccentStylesheet.createTokens(MobileOs.ANDROID, true, 0xfffa2bec);
        assertRoles(tokens, Map.of(
                "secondary-container", "#554050",
                "surface", "#181216",
                "on-surface", "#ecdfe5",
                "on-surface-variant", "#d2c2cb",
                "outline", "#9a8d95",
                "outline-variant", "#4e444b"));
        assertEquals("#ecdfe5", tokens.get("inverse-surface"));
    }

    // the primary roles of the baseline scheme in Material 3, which also keeps the chroma of the seed
    @Test
    public void androidFromBaselineSeed() {
        var light = AccentStylesheet.createTokens(MobileOs.ANDROID, false, 0xff6750a4);
        assertEquals("#6750a4", light.get("primary"));
        assertEquals("#ffffff", light.get("on-primary"));
        assertBaseline("#eaddff", light.get("primary-container"));
        assertBaseline("#21005d", light.get("on-primary-container"));
        assertBaseline("#625b71", light.get("secondary"));
        assertBaseline("#ffffff", light.get("on-secondary"));
        assertBaseline("#1d192b", light.get("on-secondary-container"));
        assertBaseline("#7d5260", light.get("tertiary"));
        assertBaseline("#ffd8e4", light.get("tertiary-container"));
        assertBaseline("#31111d", light.get("on-tertiary-container"));
        assertEquals("#fdf7ff", light.get("surface"));
        assertEquals("#1d1b20", light.get("on-surface"));
        assertBaseline("#f5eff7", light.get("inverse-on-surface"));
        var dark = AccentStylesheet.createTokens(MobileOs.ANDROID, true, 0xff6750a4);
        assertBaseline("#d0bcff", dark.get("primary"));
        assertBaseline("#381e72", dark.get("on-primary"));
        assertBaseline("#4f378b", dark.get("primary-container"));
        assertBaseline("#eaddff", dark.get("on-primary-container"));
        assertBaseline("#ccc2dc", dark.get("secondary"));
        assertBaseline("#332d41", dark.get("on-secondary"));
        assertBaseline("#e8def8", dark.get("on-secondary-container"));
        assertBaseline("#efb8c8", dark.get("tertiary"));
        assertBaseline("#492532", dark.get("on-tertiary"));
        assertBaseline("#633b48", dark.get("tertiary-container"));
        assertEquals("#141218", dark.get("surface"));
        assertEquals("#e6e0e9", dark.get("on-surface"));
        assertBaseline("#322f35", dark.get("inverse-on-surface"));
    }

    // The selected label of the navigation bar has the secondary color of Material 3, on the root and in both scoped
    // schemes. There is no token for it on iOS.
    @Test
    public void androidTabLabelInTheSecondary() throws Exception {
        assertBaseline("#625b71", AccentStylesheet.createTokens(MobileOs.ANDROID, false, 0xff6750a4).get("tab-label-selected"));
        assertBaseline("#ccc2dc", AccentStylesheet.createTokens(MobileOs.ANDROID, true, 0xff6750a4).get("tab-label-selected"));
        var seed = Color.web("#6750a4");
        assertEquals(3, sheet(MobileOs.ANDROID, seed).split("-color-tab-label-selected:", -1).length - 1);
        assertFalse(sheet(MobileOs.IOS, seed).contains("-color-tab-label-selected"));
        assertTrue(theme(MobileOs.ANDROID).contains("-color-tab-label-selected:"));
        assertFalse(theme(MobileOs.IOS).contains("-color-tab-label-selected"));
    }

    // The seed is the fill and text color in both schemes, like the tint in UIKit. Text on top of it is white unless
    // the seed is too light.
    @Test
    public void iosTintsThePrimaryAndItsContainer() {
        assertRoles(AccentStylesheet.createTokens(MobileOs.IOS, false, 0xffe96e38), Map.of("primary", "#e96e38", "on-primary", "#ffffff", "primary-container", "#fbe5db"));
        assertRoles(AccentStylesheet.createTokens(MobileOs.IOS, true, 0xffe96e38), Map.of("primary", "#e96e38", "on-primary", "#ffffff", "primary-container", "#3a1c0e"));
        assertEquals("#ffffff", AccentStylesheet.createTokens(MobileOs.IOS, false, 0xff007aff).get("on-primary"), "systemBlue");
        assertEquals("#000000", AccentStylesheet.createTokens(MobileOs.IOS, false, 0xffffcc00).get("on-primary"), "systemYellow");
    }

    // the tinted fill measured on the iPhone 14 Pro, iOS 27, under the systemBlue seeds
    @Test
    public void iosContainerBlendsTheTintLikeUiKit() {
        assertWithin(2, "#d1eaff", AccentStylesheet.createTokens(MobileOs.IOS, false, 0xff0088ff).get("primary-container"));
        assertWithin(2, "#002440", AccentStylesheet.createTokens(MobileOs.IOS, true, 0xff0091ff).get("primary-container"));
    }

    // the highlighted buttons measured on the iPhone 14 Pro, iOS 27, under the systemBlue seeds: the plain label in
    // both schemes, the tinted label in dark
    @Test
    public void iosPressedColorsFollowTheTintLikeUiKit() {
        var light = AccentStylesheet.createTokens(MobileOs.IOS, false, 0xff0088ff);
        var dark = AccentStylesheet.createTokens(MobileOs.IOS, true, 0xff0091ff);
        assertEquals("rgba(0, 136, 255, 0.75)", light.get("button-primary-pressed"));
        assertEquals("rgba(255, 255, 255, 0.75)", light.get("button-on-primary-pressed"));
        assertWithin(1, "#33a7ff", dark.get("button-primary-pressed"));
        assertWithin(1, "#1a9cff", dark.get("button-on-primary-container-pressed"));
        assertEquals("rgba(0, 0, 0, 0.75)", AccentStylesheet.createTokens(MobileOs.IOS, false, 0xffffcc00).get("button-on-primary-pressed"),
                "systemYellow");
    }

    private static String sheet(MobileOs platform, Color seed) {
        String uri = AccentStylesheet.of(platform, false, seed, seed);
        return new String(Base64.getDecoder().decode(uri.substring(uri.indexOf(',') + 1)), StandardCharsets.UTF_8);
    }

    private static String theme(MobileOs platform) throws Exception {
        try (var in = MobileTheme.class.getResourceAsStream("theme/" + platform.name().toLowerCase() + ".css")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // the published baseline, within one step per channel of the older tool that rounded it
    private static void assertBaseline(String expected, String actual) {
        assertWithin(1, expected, actual);
    }

    private static void assertWithin(int step, String expected, String actual) {
        int a = Integer.parseInt(expected.substring(1), 16);
        int b = Integer.parseInt(actual.substring(1), 16);
        for (int shift = 0; shift <= 16; shift += 8) {
            assertTrue(Math.abs((a >> shift & 0xff) - (b >> shift & 0xff)) <= step, expected + " vs " + actual);
        }
    }

    private static void assertRoles(Map<String, String> tokens, Map<String, String> expected) {
        expected.forEach((name, value) -> assertEquals(value, tokens.get(name), name));
    }

}

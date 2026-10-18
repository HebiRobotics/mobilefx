package us.hebi.mobile.ui.controls.color;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Vectors of material-color-utilities' cpp/cam/hct_test.cc and cpp/palettes/tones_test.cc (commit
 * dd62982dfdefdfc9232ce8d76e122fb1c6d188ae) for the vendored copy
 *
 * @author Florian Enner
 * @since 18 Oct 2026
 */
public class HctTest {

    @Test
    public void limitedToSrgb() {
        var hct = Hct.from(120, 200, 50);
        int argb = hct.toInt();
        assertEquals(Cam16.fromInt(argb).getHue(), hct.getHue());
        assertEquals(Cam16.fromInt(argb).getChroma(), hct.getChroma());
        assertEquals(ColorUtils.lstarFromArgb(argb), hct.getTone());
    }

    @Test
    public void truncatesColors() {
        var hct = Hct.from(120, 60, 50);
        double chroma = hct.getChroma();
        assertTrue(chroma < 60);
        hct.setTone(180);
        assertTrue(hct.getChroma() < chroma);
    }

    @Test
    public void correctness() {
        for (int hue = 15; hue < 360; hue += 30) {
            for (int chroma = 0; chroma <= 100; chroma += 10) {
                for (int tone = 20; tone <= 80; tone += 10) {
                    var color = Hct.from(hue, chroma, tone);
                    String name = hue + " " + chroma + " " + tone;
                    if (chroma > 0) {
                        assertEquals(hue, color.getHue(), 4.0, name);
                    }
                    assertTrue(color.getChroma() < chroma + 2.5, name);
                    if (color.getChroma() < chroma - 2.5) {
                        assertTrue(isOnBoundary(color.toInt()), name);
                    }
                    assertEquals(tone, color.getTone(), 0.5, name);
                }
            }
        }
    }

    @Test
    public void tonesOfBlue() {
        var palette = TonalPalette.fromInt(0xff0000ff);
        int[] tones = {100, 95, 90, 80, 70, 60, 50, 40, 30, 20, 10, 0};
        int[] expected = {0xffffffff, 0xfff1efff, 0xffe0e0ff, 0xffbec2ff, 0xff9da3ff, 0xff7c84ff, 0xff5a64ff,
                0xff343dff, 0xff0000ef, 0xff0001ac, 0xff00006e, 0xff000000};
        for (int i = 0; i < tones.length; i++) {
            assertEquals(Integer.toHexString(expected[i]), Integer.toHexString(palette.tone(tones[i])), "tone " + tones[i]);
        }
    }

    @Test
    public void keyColorOfExactChroma() {
        var key = TonalPalette.fromHueAndChroma(50, 60).getKeyColor();
        assertEquals(50, key.getHue(), 10);
        assertEquals(60, key.getChroma(), 0.5);
        assertTrue(key.getTone() > 0 && key.getTone() < 100);
    }

    // hue 149 peaks at chroma 89.6 at tone 87.9
    @Test
    public void keyColorOfUnusuallyHighChroma() {
        var key = TonalPalette.fromHueAndChroma(149, 200).getKeyColor();
        assertEquals(149, key.getHue(), 10);
        assertTrue(key.getChroma() > 89);
        assertTrue(key.getTone() > 0 && key.getTone() < 100);
    }

    @Test
    public void keyColorOfUnusuallyLowChroma() {
        var key = TonalPalette.fromHueAndChroma(50, 3).getKeyColor();
        assertEquals(50, key.getHue(), 10);
        assertEquals(3, key.getChroma(), 0.5);
        assertEquals(50, key.getTone(), 0.5);
    }

    private static boolean isOnBoundary(int argb) {
        for (int component : new int[]{ColorUtils.redFromArgb(argb), ColorUtils.greenFromArgb(argb), ColorUtils.blueFromArgb(argb)}) {
            if (component == 0 || component == 255) {
                return true;
            }
        }
        return false;
    }

}

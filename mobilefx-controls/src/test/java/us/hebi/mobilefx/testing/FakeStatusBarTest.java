package us.hebi.mobilefx.testing;

import javafx.application.ColorScheme;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The drawn status bar: its size in pixels, glyphs dark on light and white on dark on a transparent ground with
 * Android's battery dimmed past its level, iOS's whole row inside a band lower than the island's, none for the desktop,
 * the same pixels for the same arguments, and a shot changed only in the band it is drawn over
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class FakeStatusBarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void rendersPointsTimesScale() {
        var bar = FakeStatusBar.render(MobileOs.IOS, ColorScheme.LIGHT, 393, 54, 3);
        assertEquals(1179, (int) bar.getWidth());
        assertEquals(162, (int) bar.getHeight());
        bar = FakeStatusBar.render(MobileOs.ANDROID, ColorScheme.LIGHT, 360, 26, 2.625);
        assertEquals(945, (int) bar.getWidth());
        assertEquals(68, (int) bar.getHeight());
    }

    @FxTest
    public void drawsDarkGlyphsOnLightAndWhiteOnDark() {
        for (var os : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var light = FakeStatusBar.render(os, ColorScheme.LIGHT, 393, 54, 3);
            var dark = FakeStatusBar.render(os, ColorScheme.DARK, 393, 54, 3);
            assertEquals(0, alpha(light, 0, 0), os.name());
            assertEquals(0, alpha(light, (int) light.getWidth() / 2, (int) light.getHeight() / 2), os + " under the island");
            assertEquals(0, alpha(light, 5, (int) light.getHeight() - 1), os.name());
            int glyphs = 0;
            for (int y = 0; y < light.getHeight(); y++) {
                for (int x = 0; x < light.getWidth(); x++) {
                    var onLight = light.getPixelReader().getColor(x, y);
                    var onDark = dark.getPixelReader().getColor(x, y);
                    if (onLight.getOpacity() > 0.5 && onDark.getOpacity() > 0.5) {
                        assertTrue(onLight.getBrightness() < 0.1, os + " dark at " + x + "," + y);
                        assertTrue(onDark.getBrightness() > 0.9 && onDark.getSaturation() < 0.1, os + " white at " + x + "," + y);
                        glyphs++;
                    }
                }
            }
            assertTrue(glyphs > 1000, os + " " + glyphs);
        }
    }

    @FxTest
    public void fillsTheAndroidBatteryToItsLevelAndDimsTheRest() {
        int pill = (int) ((393 - 35 - 10.3) * 3);
        int empty = (int) ((393 - 35 - 4.3) * 3);
        int cap = (int) ((393 - 35 - 0.6) * 3);
        int y = 27 * 3;
        for (var scheme : ColorScheme.values()) {
            var bar = FakeStatusBar.render(MobileOs.ANDROID, scheme, 393, 54, 3).getPixelReader();
            var color = scheme == ColorScheme.DARK ? Color.WHITE : Color.BLACK;
            assertEquals(color, bar.getColor(pill, y), scheme.name());
            assertEquals(color.getOpacity() * 0.45, bar.getColor(empty, y).getOpacity(), 0.01, scheme.name());
            assertEquals(color.getOpacity() * 0.45, bar.getColor(cap, y).getOpacity(), 0.01, scheme.name());
        }
    }

    @FxTest
    public void movesTheIosRowIntoALowBand() {
        var bar = FakeStatusBar.render(MobileOs.IOS, ColorScheme.LIGHT, 360, 26, 3);
        int last = (int) bar.getHeight() - 1;
        int glyphs = 0;
        for (int x = 0; x < bar.getWidth(); x++) {
            assertEquals(0, alpha(bar, x, 0), x + ",0");
            assertEquals(0, alpha(bar, x, last), x + "," + last);
            for (int y = 0; y <= last; y++) {
                if (alpha(bar, x, y) > 0.5) {
                    glyphs++;
                }
            }
        }
        assertTrue(glyphs > 1000, "glyphs " + glyphs);
    }

    @FxTest
    public void drawsNoBarForTheDesktop() {
        assertThrows(IllegalArgumentException.class, () -> FakeStatusBar.render(MobileOs.DESKTOP, ColorScheme.LIGHT, 393, 54, 3));
    }

    @FxTest
    public void drawsTheSamePixelsForTheSameArguments() {
        for (var os : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            assertTrue(samePixels(FakeStatusBar.render(os, ColorScheme.DARK, 393, 54, 3),
                    FakeStatusBar.render(os, ColorScheme.DARK, 393, 54, 3)), os.name());
        }
        assertFalse(samePixels(FakeStatusBar.render(MobileOs.IOS, ColorScheme.DARK, 393, 54, 3),
                FakeStatusBar.render(MobileOs.ANDROID, ColorScheme.DARK, 393, 54, 3)));
    }

    @FxTest
    public void drawsOverTheBandOnly() {
        var shot = new WritableImage(393 * 2, 300 * 2);
        for (int y = 0; y < shot.getHeight(); y++) {
            for (int x = 0; x < shot.getWidth(); x++) {
                shot.getPixelWriter().setColor(x, y, Color.hsb(x % 360, 0.5, y % 2 == 0 ? 0.4 : 0.6));
            }
        }
        var result = FakeStatusBar.drawOver(shot, MobileOs.IOS, ColorScheme.DARK, 59, 2);
        assertEquals(shot.getWidth(), result.getWidth());
        assertEquals(shot.getHeight(), result.getHeight());
        int changed = 0;
        for (int y = 0; y < shot.getHeight(); y++) {
            for (int x = 0; x < shot.getWidth(); x++) {
                int before = shot.getPixelReader().getArgb(x, y);
                int after = result.getPixelReader().getArgb(x, y);
                if (y >= 59 * 2) {
                    assertEquals(before, after, x + "," + y);
                } else if (before != after) {
                    changed++;
                }
            }
        }
        assertTrue(changed > 500, "changed " + changed);
    }

    private static double alpha(Image image, int x, int y) {
        return image.getPixelReader().getColor(x, y).getOpacity();
    }

    private static boolean samePixels(Image a, Image b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            return false;
        }
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getPixelReader().getArgb(x, y) != b.getPixelReader().getArgb(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

}

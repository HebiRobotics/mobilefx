package us.hebi.mobilefx.testing;

import javafx.application.ColorScheme;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The drawn navigation handle: Android's pill centered 10 dp above the band's bottom, dark on light and light on dark,
 * none for iOS, none drawable for the desktop, and a shot changed only in the bottom band it is drawn over
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public class FakeNavigationBarTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void centersTheAndroidHandleAboveTheBandsBottom() {
        for (double band : new double[]{24, 34}) {
            var bar = FakeNavigationBar.render(MobileOs.ANDROID, ColorScheme.LIGHT, 411, band, 2.625);
            assertEquals(1079, (int) bar.getWidth());
            assertEquals(Math.round(band * 2.625), (int) bar.getHeight());
            int left = Integer.MAX_VALUE, right = -1, top = Integer.MAX_VALUE, bottom = -1;
            for (int y = 0; y < bar.getHeight(); y++) {
                for (int x = 0; x < bar.getWidth(); x++) {
                    if (alpha(bar, x, y) > 0.25) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                    }
                }
            }
            assertEquals(108 * 2.625, right + 1 - left, 2, "width at " + band);
            assertEquals(bar.getWidth(), left + right + 1, 2, "centered at " + band);
            assertEquals((band - 14) * 2.625, top, 1.5, "top at " + band);
            assertEquals((band - 10) * 2.625, bottom + 1, 1.5, "bottom at " + band);
        }
    }

    @FxTest
    public void drawsTheHandleDarkOnLightAndLightOnDark() {
        int x = 1079 / 2;
        int y = (int) (12 * 2.625);
        var light = FakeNavigationBar.render(MobileOs.ANDROID, ColorScheme.LIGHT, 411, 24, 2.625).getPixelReader().getColor(x, y);
        var dark = FakeNavigationBar.render(MobileOs.ANDROID, ColorScheme.DARK, 411, 24, 2.625).getPixelReader().getColor(x, y);
        assertEquals(0, light.getBrightness(), 0.01);
        assertEquals(0x99 / 255.0, light.getOpacity(), 0.01);
        assertEquals(1, dark.getBrightness(), 0.01);
        assertEquals(0, dark.getSaturation(), 0.01);
        assertEquals(0xEB / 255.0, dark.getOpacity(), 0.01);
    }

    @FxTest
    public void drawsNothingForIos() {
        var bar = FakeNavigationBar.render(MobileOs.IOS, ColorScheme.LIGHT, 393, 34, 3);
        assertEquals(1179, (int) bar.getWidth());
        assertEquals(102, (int) bar.getHeight());
        for (int y = 0; y < bar.getHeight(); y++) {
            for (int x = 0; x < bar.getWidth(); x++) {
                assertEquals(0, alpha(bar, x, y), x + "," + y);
            }
        }
        var shot = shot(393 * 2, 300 * 2);
        var result = FakeNavigationBar.drawOver(shot, MobileOs.IOS, ColorScheme.DARK, 34, 2);
        assertEquals(0, changed(shot, result, 0, (int) shot.getHeight()));
    }

    @FxTest
    public void drawsNoBarForTheDesktop() {
        assertThrows(IllegalArgumentException.class, () -> FakeNavigationBar.render(MobileOs.DESKTOP, ColorScheme.LIGHT, 393, 34, 3));
    }

    @FxTest
    public void drawsOverTheBottomBandOnly() {
        var shot = shot(393 * 2, 300 * 2);
        var result = FakeNavigationBar.drawOver(shot, MobileOs.ANDROID, ColorScheme.DARK, 34, 2);
        assertEquals(shot.getWidth(), result.getWidth());
        assertEquals(shot.getHeight(), result.getHeight());
        int band = (int) shot.getHeight() - 34 * 2;
        assertEquals(0, changed(shot, result, 0, band));
        assertTrue(changed(shot, result, band, (int) shot.getHeight()) > 500);
        assertEquals(0, changed(shot, FakeNavigationBar.drawOver(shot, MobileOs.ANDROID, ColorScheme.DARK, 0, 2), 0,
                (int) shot.getHeight()));
    }

    private static WritableImage shot(int width, int height) {
        var shot = new WritableImage(width, height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                shot.getPixelWriter().setColor(x, y, Color.hsb(x % 360, 0.5, y % 2 == 0 ? 0.4 : 0.6));
            }
        }
        return shot;
    }

    private static int changed(Image before, Image after, int fromRow, int toRow) {
        int changed = 0;
        for (int y = fromRow; y < toRow; y++) {
            for (int x = 0; x < before.getWidth(); x++) {
                if (before.getPixelReader().getArgb(x, y) != after.getPixelReader().getArgb(x, y)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    private static double alpha(Image image, int x, int y) {
        return image.getPixelReader().getColor(x, y).getOpacity();
    }

}

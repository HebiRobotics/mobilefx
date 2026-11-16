package us.hebi.mobilefx.testing;

import javafx.application.ColorScheme;
import javafx.scene.Group;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.mobilefx.controls.MobileOs;

/**
 * Android's gesture navigation handle drawn into screenshots, which cannot capture the system's own, as on a Pixel. iOS
 * gets none, as the iPhone's own screenshots leave out the home indicator. FX thread.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
public final class FakeNavigationBar {

    /**
     * [pt] a transparent image of width x height points at the scale with only the handle, dark on LIGHT and light on
     * DARK, for ANDROID and none for IOS
     */
    public static Image render(MobileOs os, ColorScheme scheme, double width, double height, double scale) {
        var handle = new Group();
        if (os == MobileOs.ANDROID) {
            handle.getChildren().add(androidHandle(scheme, width, height));
        } else if (os != MobileOs.IOS) {
            throw new IllegalArgumentException("no navigation bar for " + os);
        }
        return FakeStatusBar.snapshot(handle, width, height, scale);
    }

    /**
     * A copy of the shot with the handle drawn over its bottom points, e.g. the safe area's bottom
     */
    public static WritableImage drawOver(Image shot, MobileOs os, ColorScheme scheme, double bottom, double scale) {
        int width = (int) shot.getWidth();
        int height = (int) shot.getHeight();
        var result = new WritableImage(shot.getPixelReader(), width, height);
        if (Math.round(bottom * scale) < 1) {
            return result;
        }
        var bar = render(os, scheme, width / scale, bottom, scale);
        FakeStatusBar.drawOver(result, bar, Math.max(0, height - (int) bar.getHeight()));
        return result;
    }

    // [dp] AOSP's SystemUI at android-16.0.0_r4: NavigationHandle's pill navigation_home_handle_width wide, twice
    // navigation_handle_radius high and navigation_handle_bottom above the band's bottom, horizontally centered, its
    // colors navigation_bar_home_handle_dark_color and _light_color. Launcher3's phone taskbar draws the same 108 x 4
    // in the middle of its 24 dp taskbar_stashed_size with taskbar_stashed_handle_dark_color and _light_color. The
    // Pixel samples what is behind the handle, we key it on the scheme
    /**
     * [pt] Android's handle in a band of width x height points from 0,0, e.g. the safe area's bottom, a new node per call
     */
    public static Rectangle androidHandle(ColorScheme scheme, double width, double height) {
        var pill = new Rectangle((width - 108) / 2, height - 10 - 2 * 2, 108, 2 * 2);
        pill.setArcWidth(2 * 2);
        pill.setArcHeight(2 * 2);
        pill.setFill(scheme == ColorScheme.DARK ? ANDROID_LIGHT_HANDLE : ANDROID_DARK_HANDLE);
        return pill;
    }

    // #EBFFFFFF and #99000000 in colors.xml
    private static final Color ANDROID_LIGHT_HANDLE = Color.rgb(255, 255, 255, 0xEB / 255.0);
    private static final Color ANDROID_DARK_HANDLE = Color.rgb(0, 0, 0, 0x99 / 255.0);

    private FakeNavigationBar() {
    }

}

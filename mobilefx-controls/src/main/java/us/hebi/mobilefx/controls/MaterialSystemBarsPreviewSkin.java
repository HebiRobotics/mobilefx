package us.hebi.mobilefx.controls;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Path;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.transform.Transform;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * Draws the status bar and the navigation bar of a Pixel for {@link SystemBarsPreview}. The status bar shows 9:30, full
 * signal, full Wi-Fi, and a battery at 83 %. The icons are drawn after the ones of the Pixel, and the clock after
 * Google Sans Flex. The navigation bar depends on the mode:
 * <ul>
 * <li>Gestures: the handle, centered in the bottom band</li>
 * <li>3 buttons: back, home, and recents across the bottom band, or down a side band as in landscape. They have the
 * contrast scrim of AOSP and the press ripple of the Pixel. The back button fires onBack.</li>
 * </ul>
 * The landscape status bar beside a cutout and the shadow of the buttons are not modeled.
 * <p>
 * The glyphs are paths instead of the font and the icons of the OS, so they look the same on every platform. This class
 * is only public for the stylesheet and is not an API for apps.
 *
 * @author Florian Enner
 * @since 16 Nov 2026
 */
@Reachable(condition = SystemBarsPreview.class, memberAccess = MemberAccess.ALL_PUBLIC_CONSTRUCTORS)
public class MaterialSystemBarsPreviewSkin extends SystemBarsPreviewSkin {

    public MaterialSystemBarsPreviewSkin(SystemBarsPreview control) {
        super(control);
        addIcons();
        fill(clock).setContent(ANDROID_CLOCK);
        clock.getTransforms().add(Transform.translate(34, -10.8 / 2));
        statusBar.getChildren().addAll(clock, icons);
        handle.getStyleClass().add("handle");
        handle.setArcWidth(2 * 2);
        handle.setArcHeight(2 * 2);
        handle.setMouseTransparent(true);
        scrim.getStyleClass().add("scrim");
        scrim.setMouseTransparent(true);
        keys.getChildren().addAll(scrim, back, home, recents);
        back.setOnMouseClicked(event -> {
            if (control.getOnBack() != null) {
                control.getOnBack().handle(new ActionEvent(control, null));
            }
        });
        navigationBar.getChildren().addAll(handle, keys);
        registerChangeListener(control.navigationModeProperty(), obs -> showMode());
        showMode();
        // When the skin changes, Control keeps the parts of the old skin. This replaces them.
        getChildren().setAll(statusBar, navigationBar);
    }

    // [dp] The handle follows SystemUI in AOSP at android-16.0.0_r4. The pill of NavigationHandle is
    // navigation_home_handle_width wide, twice navigation_handle_radius high, and navigation_handle_bottom above the
    // bottom of the band. It is centered horizontally. The phone taskbar of Launcher3 draws the same 108 x 4 in the
    // middle of its 24 dp taskbar_stashed_size. The Pixel samples the color behind the handle, here the handle follows
    // the color scheme.
    @Override
    void layoutBars(double width, double height, Insets band) {
        double center = band.getTop() / 2;
        clock.setLayoutY(center);
        icons.setLayoutX(width - 35 - 20.6);
        icons.setLayoutY(center);
        handle.setLayoutX((width - 108) / 2);
        handle.setLayoutY(band.getBottom() - 10 - 2 * 2);
        var side = getNavigationSide(band);
        if (side == Side.BOTTOM) {
            double bottom = band.getBottom();
            scrim.setWidth(width);
            scrim.setHeight(bottom);
            place(back, width / 4 - 70 / 2.0, 0, 70, bottom);
            place(home, width / 2 - 70 / 2.0, 0, 70, bottom);
            place(recents, width * 3 / 4 - 70 / 2.0, 0, 70, bottom);
        } else {
            // [dp] The ReverseLinearLayouts of navigation_layout_vertical.xml swap the width and height of each key. A
            // key is as wide as the bar, navigation_key_width high, and at the same quarters of the height. On the
            // right, NavigationBarView.setAlternativeOrder(rotation == ROTATION_90) reverses the keys, so recents is at
            // the top.
            double bar = side == Side.RIGHT ? band.getRight() : band.getLeft();
            scrim.setWidth(bar);
            scrim.setHeight(height);
            place(side == Side.RIGHT ? recents : back, 0, height / 4 - 70 / 2.0, bar, 70);
            place(home, 0, height / 2 - 70 / 2.0, bar, 70);
            place(side == Side.RIGHT ? back : recents, 0, height * 3 / 4 - 70 / 2.0, bar, 70);
        }
    }

    // [dp] NavigationBar.getBarLayoutParamsForRotation puts the bar on the right at ROTATION_90 and on the left at
    // ROTATION_270, navigation_bar_width wide. NavigationBarView.onMeasure makes the bar vertical unless gestures are
    // on. The preview has no rotation. If the bottom band is below a pixel and there is a side band, the bar goes to
    // the wider side, or to the right as in ROTATION_90 if both are the same.
    @Override
    Side getNavigationSide(Insets band) {
        boolean buttons = getSkinnable().getNavigationMode() == SystemBarsPreview.NavigationMode.THREE_BUTTON;
        if (!buttons || isDrawn(band.getBottom()) || !isDrawn(Math.max(band.getLeft(), band.getRight()))) {
            return Side.BOTTOM;
        }
        return band.getRight() >= band.getLeft() ? Side.RIGHT : Side.LEFT;
    }

    private void showMode() {
        boolean buttons = getSkinnable().getNavigationMode() == SystemBarsPreview.NavigationMode.THREE_BUTTON;
        handle.setVisible(!buttons);
        keys.setVisible(buttons);
    }

    // [dp] A key follows SystemUI in AOSP at android-16.0.0_r4. back.xml, home.xml, and recent_apps.xml are
    // navigation_key_width wide and as high as the bar, with the 20 x 20 vector in the center (scaleType center).
    // The keys are at a quarter, half, and three quarters of the width. This follows from config_navBarLayout
    // "left[.5W],back[1WC];home;recent[1WC],right[.5W]". In the ends_group of navigation_layout.xml the centered frames
    // of back and recents weigh 1 each, the ends weigh 0.5, and the gravity spacer weighs 1. Home is in the centered
    // center_group. The glyph stays upright in a vertical bar.
    private static void place(Pane key, double x, double y, double width, double height) {
        key.resizeRelocate(x, y, width, height);
        var glyph = key.getChildren().getLast();
        glyph.setLayoutX((width - 20) / 2);
        glyph.setLayoutY((height - 20) / 2);
    }

    // [dp, ms] The press ripple follows KeyButtonRipple in AOSP at android-16.0.0_r4 as it looks in the bar. It is a
    // pill as thick as the key and min(key length, key_button_ripple_max_width 95) long along the longer side
    // (isHorizontal). The length is multiplied by a glow scale, which grows to GLOW_MAX_SCALE_FACTOR 1.35 over
    // ANIMATION_DURATION_SCALE 350 with LogInterpolator. The ripple has full alpha until the release fades it out over
    // ANIMATION_DURATION_FADE 450 with ALPHA_OUT_INTERPOLATOR while the pill keeps growing. This is feedback, so it
    // also plays with motion off.
    private static Pane createKey(String name, String icon) {
        var ripple = new Rectangle();
        ripple.getStyleClass().add("key-ripple");
        ripple.setMouseTransparent(true);
        ripple.setVisible(false);
        var glyph = new SVGPath();
        glyph.getStyleClass().add("key-icon");
        glyph.setContent(icon);
        glyph.setMouseTransparent(true);
        var key = new Pane(ripple, glyph);
        key.getStyleClass().addAll("key", name);
        key.setManaged(false);
        var glow = new SimpleDoubleProperty();
        InvalidationListener spread = obs -> spread(key, ripple, glow.get());
        glow.addListener(spread);
        key.widthProperty().addListener(spread);
        key.heightProperty().addListener(spread);
        var grow = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(glow, 0)),
                new KeyFrame(Duration.millis(350), new KeyValue(glow, 1.35, RIPPLE_SCALE)));
        var fade = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(ripple.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(450), new KeyValue(ripple.opacityProperty(), 0, RIPPLE_FADE)));
        fade.setOnFinished(event -> ripple.setVisible(false));
        key.setOnMousePressed(event -> {
            fade.stop();
            ripple.setOpacity(1);
            ripple.setVisible(true);
            grow.playFromStart();
        });
        key.setOnMouseReleased(event -> fade.playFromStart());
        return key;
    }

    // centers the pill in the key, with the longer side of the key times the glow as the length
    private static void spread(Pane key, Rectangle ripple, double glow) {
        double width = key.getWidth();
        double height = key.getHeight();
        boolean horizontal = width > height;
        double thickness = horizontal ? height : width;
        double length = (horizontal ? width : height) * glow;
        ripple.setArcWidth(thickness);
        ripple.setArcHeight(thickness);
        ripple.setX(horizontal ? (width - length) / 2 : 0);
        ripple.setY(horizontal ? 0 : (height - length) / 2);
        ripple.setWidth(horizontal ? length : thickness);
        ripple.setHeight(horizontal ? thickness : length);
    }

    // 1 - 400^(-1.4 t) as in LogInterpolator. The curve ends short of 1, but the animator in AOSP ends on the end
    // value.
    private static final Interpolator RIPPLE_SCALE = new Interpolator() {
        @Override
        protected double curve(double t) {
            return t >= 1 ? 1 : 1 - Math.pow(400, -1.4 * t);
        }
    };
    private static final Interpolator RIPPLE_FADE = Interpolator.SPLINE(0, 0, 0.8, 1);

    // [dp] The sizes and gaps of SystemUI in AOSP at android-16.0.0_r4 with the new icons of the Pixel, centered in the
    // band. The gaps are from status_bar.xml and system_icons.xml, with sp as dp. The ink height of the clock and the
    // insets from the edges are measured on the Pixel images of Google. x starts at the left of the battery, and y at
    // the middle of the band.
    private void addIcons() {
        double battery = 0;
        double wifi = battery - 3 - 3 - 16.21;
        double mobile = wifi - 3 - 3 - 17;
        // 17 x 12, four bars 2.66 wide at a 4.78 pitch
        double[] heights = {5, 7.5, 10, 12};
        for (int i = 0; i < heights.length; i++) {
            var signal = new Rectangle(mobile + i * 4.5 * 17 / 16, 6 - heights[i], 2.5 * 17 / 16, heights[i]);
            signal.setArcWidth(2.5 * 17 / 16);
            signal.setArcHeight(2.5);
            icons.getChildren().add(fill(signal));
        }
        // 16.21 x 12, a dot and two arcs around an apex 0.5 below the icon
        double apex = 5.5;
        icons.getChildren().addAll(
                createFan(wifi + 16.21 / 2, apex, 0, 2.5),
                createFan(wifi + 16.21 / 2, apex, 4.5, 7),
                createFan(wifi + 16.21 / 2, apex, 9, 11.5),
                createBattery(battery, -6));
    }

    // 24 x 14 scaled to 20.6 x 12, without the percentage. The cap is on the right as on the Pixel. The pill is solid
    // up to the level, as BatteryFillDrawable in AOSP clips it. The rest of the pill and the cap are dimmed.
    private static Group createBattery(double x, double y) {
        var pill = new Rectangle(22, 14);
        pill.setArcWidth(7);
        pill.setArcHeight(7);
        var cap = new SVGPath();
        cap.setContent("M22.5,3 H23 A1,1 0 0,1 24,4 V10 A1,1 0 0,1 23,11 H22.5 Z");
        var level = new Rectangle(1.5 + 19 * ANDROID_BATTERY_LEVEL, 14);
        var empty = fill(toStyleablePath(Shape.union(Shape.subtract(pill, level), cap)));
        empty.setOpacity(0.45);
        var battery = new Group(fill(toStyleablePath(Shape.intersect(pill, level))), empty);
        battery.getTransforms().addAll(Transform.translate(x, y), Transform.scale(20.6 / 24, 12 / 14.0));
        return battery;
    }

    // the operations of Shape set the fill of the result in code, and the user agent stylesheet does not override that
    private static Path toStyleablePath(Shape operation) {
        var result = (Path) operation;
        var path = new Path(result.getElements());
        path.setFillRule(result.getFillRule());
        path.setStroke(null);
        return path;
    }

    // measured on Google's Pixel 9 Pro images
    private static final double ANDROID_BATTERY_LEVEL = 0.83;

    // "9:30" as the Pixel draws it, 29.35 x 10.8, traced from Google Sans Flex at wght 600, wdth 100 and opsz 14
    private static final String ANDROID_CLOCK = "M3.79,0.01Q5.48,0.01 6.53,1.02Q7.57,2.02 7.57,3.61Q7.57,4.51 7.15,5.4"
            + "Q6.74,6.29 5.79,7.44L3.11,10.8L1.63,9.68L3.97,6.83L3.95,6.8Q3.76,6.87 3.52,6.91Q3.28,6.96 3.02,6.96"
            + "Q1.72,6.96 0.86,6.04Q0,5.13 0,3.66Q0,2.09 1.06,1.05Q2.13,0.01 3.79,0.01ZM3.78,1.74Q2.97,1.74 2.46,2.25"
            + "Q1.95,2.77 1.95,3.6Q1.95,4.42 2.46,4.93Q2.97,5.44 3.78,5.44Q4.6,5.44 5.11,4.94Q5.63,4.43 5.63,3.6"
            + "Q5.63,2.77 5.11,2.26Q4.58,1.74 3.78,1.74Z"
            + " M10.11,4Q9.59,4 9.22,3.64Q8.86,3.28 8.86,2.75Q8.86,2.23 9.22,1.87Q9.59,1.51 10.11,1.51"
            + "Q10.64,1.51 11.01,1.87Q11.37,2.23 11.37,2.75Q11.37,3.28 11.01,3.64Q10.64,4 10.11,4ZM10.11,9.13"
            + "Q9.59,9.13 9.22,8.77Q8.86,8.41 8.86,7.88Q8.86,7.36 9.22,7Q9.59,6.64 10.11,6.64Q10.64,6.64 11.01,7.01"
            + "Q11.37,7.37 11.37,7.88Q11.37,8.41 11.01,8.77Q10.64,9.13 10.11,9.13Z"
            + " M16.1,10.65Q15.14,10.65 14.48,10.37Q13.81,10.09 13.34,9.58Q12.87,9.07 12.46,7.98L14.13,7.38"
            + "Q14.4,8.04 14.65,8.33Q14.9,8.63 15.23,8.79Q15.57,8.95 16.07,8.95Q16.85,8.95 17.34,8.51"
            + "Q17.82,8.07 17.82,7.41Q17.82,6.7 17.35,6.3Q16.87,5.9 16.04,5.9H15.11V4.39H15.94Q16.65,4.39 17.07,4.03"
            + "Q17.5,3.67 17.5,3Q17.5,2.41 17.09,2.05Q16.69,1.69 16.01,1.69Q15.6,1.69 15.31,1.82Q15.02,1.95 14.8,2.18"
            + "Q14.58,2.41 14.29,2.97L12.74,2.23Q13.23,1.29 13.69,0.87Q14.15,0.45 14.74,0.23Q15.33,0 16.15,0"
            + "Q17.69,0 18.55,0.77Q19.41,1.54 19.41,2.73Q19.41,3.58 18.99,4.14Q18.58,4.71 17.82,4.97V5.02"
            + "Q18.75,5.26 19.27,5.91Q19.79,6.56 19.79,7.55Q19.79,8.88 18.79,9.77Q17.8,10.65 16.1,10.65Z"
            + " M25.17,10.65Q23.28,10.65 22.15,9.19Q21.01,7.72 21.01,5.32Q21.01,2.92 22.15,1.46Q23.28,0 25.17,0"
            + "Q27.07,0 28.21,1.46Q29.35,2.92 29.35,5.32Q29.35,7.72 28.21,9.19Q27.07,10.65 25.17,10.65ZM25.18,8.82"
            + "Q26.26,8.82 26.82,7.88Q27.38,6.94 27.38,5.32Q27.38,3.7 26.82,2.77Q26.26,1.83 25.18,1.83"
            + "Q24.1,1.83 23.54,2.77Q22.98,3.7 22.98,5.32Q22.98,6.94 23.54,7.88Q24.1,8.82 25.18,8.82Z";

    // the pathData of ic_sysbar_back.xml, ic_sysbar_home.xml and ic_sysbar_recent.xml, each on a 20 x 20 viewport
    private static final String ANDROID_BACK = "M15.5417 1.66669C15.1833 1.66669 14.8417 1.76669 14.5333 1.94169L3.21667 8.74169"
            + "C2.775 9.00002 2.5 9.48335 2.5 10C2.5 10.5167 2.775 11 3.21667 11.2584L14.5333 18.05"
            + "C14.8417 18.2334 15.1833 18.325 15.5417 18.325C16.625 18.325 17.5 17.45 17.5 16.3667V3.62502"
            + "C17.5 2.54169 16.625 1.66669 15.5417 1.66669Z";
    private static final String ANDROID_HOME = "M10.0001 18.3334C5.40008 18.3334 1.66675 14.6 1.66675 10"
            + "C1.66675 5.40002 5.40008 1.66669 10.0001 1.66669C14.6001 1.66669 18.3334 5.40002 18.3334 10"
            + "C18.3334 14.6 14.6001 18.3334 10.0001 18.3334Z";
    private static final String ANDROID_RECENTS = "M4.47634 2.5H15.5241C16.6164 2.5 17.5002 3.38382 17.5002 4.4761V15.5239"
            + "C17.5002 16.6162 16.6164 17.5 15.5241 17.5H4.47634C3.38407 17.5 2.50024 16.6162 2.50024 15.5239V4.4761"
            + "C2.50024 3.38382 3.38407 2.5 4.47634 2.5Z";

    private final SVGPath clock = new SVGPath();
    private final Group icons = new Group();
    private final Rectangle handle = new Rectangle(108, 2 * 2);
    private final Pane back = createKey("back", ANDROID_BACK);
    private final Pane home = createKey("home", ANDROID_HOME);
    private final Pane recents = createKey("recents", ANDROID_RECENTS);
    // The contrast scrim of DecorView.calculateBarColor at android-16.0.0_r4 behind the transparent bar of an app. It
    // covers the whole bar under the keys. Gesture navigation has no scrim.
    private final Rectangle scrim = new Rectangle();
    private final Group keys = new Group();

}

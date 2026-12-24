package us.hebi.mobilefx.controls;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.Transition;
import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.Styleable;
import javafx.css.StyleableObjectProperty;
import javafx.scene.Node;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.Fling;
import us.hebi.mobilefx.controls.motion.Spring;

import java.util.function.DoubleConsumer;
import java.util.function.Function;

/**
 * Contains the durations and curves for the animations of all controls. Pages, sheets, and switches move like they do
 * on the platform, based on measurements on iOS 27 and Android 13 (see motion-curves and wheel-fling in
 * docs/measurements). The transitions in the themes use the same values.
 * <p>
 * The CSS property -mobile-motion selects the style:
 * <ul>
 * <li>ios: springs</li>
 * <li>android: the springs of Material 3 where Compose has them ({@link Token}), and the curves of Material 3
 * everywhere else. {@link MobileTheme#androidMotionProperty()} selects the scheme.</li>
 * </ul>
 * Smaller animations follow the motion tokens of Material 3. Things that enter decelerate, and things that leave
 * accelerate.
 * <p>
 * {@link MobileTheme#animationsProperty()} sets how much moves. Reduced motion leaves out everything that stretches or
 * zooms. Cross-fade also fades pages and sheets instead of sliding them. If animations are off, everything changes
 * immediately, and only the progress indicators still run.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Motion {

    /**
     * Whether animations run for the node. This is also true for the reduced levels, and {@link #isReduced} and
     * {@link #isCrossFade} tell what is different there. It is false for {@link MobileTheme.Animations#OFF}, for a node
     * without a scene, and if the app itself has set the reduced motion preference of the scene.
     */
    public static boolean isAnimated(Node node) {
        var scene = node.getScene();
        return scene != null && (!scene.getPreferences().isReducedMotion() || isReduced(node));
    }

    /**
     * Whether {@link MobileTheme} has set the scene of the node to {@link MobileTheme.Animations#REDUCED} or
     * {@link MobileTheme.Animations#CROSS_FADE}. Nothing should stretch, zoom, or overshoot in this case, and
     * everything else moves the same as with full motion. Similar to Reduce Motion on iOS.
     */
    public static boolean isReduced(Node node) {
        var scene = node.getScene();
        return scene != null && scene.getRoot() != null && scene.getPreferences().isReducedMotion()
                && scene.getRoot().getPseudoClassStates().contains(MobileTheme.MOTION_REDUCED);
    }

    /**
     * Whether {@link MobileTheme} has set the scene of the node to {@link MobileTheme.Animations#CROSS_FADE}. Pages,
     * sheets, and overlays should fade instead of slide in this case, but users can still drag them. Similar to Prefer
     * Cross-Fade Transitions on iOS.
     */
    public static boolean isCrossFade(Node node) {
        return isReduced(node) && node.getScene().getRoot().getPseudoClassStates().contains(MobileTheme.MOTION_CROSS_FADE);
    }

    /**
     * Whether the app runs on Android. On the desktop this depends on the system that {@link MobileOs#getDefaultPlatform}
     * simulates. The shell uses it for the back gesture, which does not depend on the theme. It is also the default for
     * the platform-specific CSS properties of the themes in a scene without a theme. Scrolling past an edge, swipe
     * rows, and the animations of the controls use -mobile-motion instead ({@link Style}).
     */
    static final boolean ANDROID = MobileOs.getDefaultPlatform().isAndroid();

    /**
     * The motion style of switches, pages, sheets, carets, and other controls. It is the value of the CSS property
     * -mobile-motion, which the themes set on every node. IOS uses the springs of UIKit, and ANDROID uses the
     * durations, curves, and springs of Material 3.
     */
    public enum Style {
        IOS,
        ANDROID;

        /** Whether animations move like in UIKit */
        public boolean isIos() {
            return this == IOS;
        }

        /** Whether animations move like in Material 3 */
        public boolean isAndroid() {
            return this == ANDROID;
        }

    }

    /**
     * Creates the CSS metadata for -mobile-motion. The property is inherited, and the default is the system of the
     * phone.
     *
     * @param property returns the property that was created with {@link #createStyleProperty}. For a skin it returns null
     *                 once the control has a different skin.
     */
    static <S extends Styleable> CssMetaData<S, Style> createStyleMetaData(Function<S, StyleableObjectProperty<Style>> property) {
        return Css.createEnum("-mobile-motion", Style.class, DEFAULT_STYLE, true, property);
    }

    /**
     * @param bean the styleable node, or the skin for a property of a skin
     */
    static StyleableObjectProperty<Style> createStyleProperty(Object bean, CssMetaData<? extends Styleable, Style> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData, bean, "motion", DEFAULT_STYLE) {
            // JavaFX sets null for "none" in a stylesheet
            @Override
            public Style get() {
                Style style = super.get();
                return style == null ? DEFAULT_STYLE : style;
            }
        };
    }

    /**
     * Creates the CSS metadata for -mobile-motion-scheme. The property is inherited, and the default is STANDARD. The
     * themes set it on every node from {@link MobileTheme#androidMotionProperty()}. It only has an effect with
     * -mobile-motion android.
     *
     * @param property same as for {@link #createStyleMetaData}
     */
    static <S extends Styleable> CssMetaData<S, MobileTheme.AndroidMotion> createSchemeMetaData(
            Function<S, StyleableObjectProperty<MobileTheme.AndroidMotion>> property) {
        return Css.createEnum("-mobile-motion-scheme", MobileTheme.AndroidMotion.class, MobileTheme.AndroidMotion.STANDARD, true,
                property);
    }

    static StyleableObjectProperty<MobileTheme.AndroidMotion> createSchemeProperty(Object bean,
            CssMetaData<? extends Styleable, MobileTheme.AndroidMotion> metaData) {
        return new SimpleStyleableObjectProperty<>(metaData, bean, "motionScheme", MobileTheme.AndroidMotion.STANDARD);
    }

    private static final Style DEFAULT_STYLE = ANDROID ? Style.ANDROID : Style.IOS;

    private Motion() {
    }

    // small state changes, e.g. the scroll bar showing up
    static final Duration SHORT = Duration.millis(100);
    // fades, e.g. the tab switch, a released press, and leaving sheets
    static final Duration MEDIUM = Duration.millis(200);
    // slides across the screen, e.g. pages and entering sheets
    static final Duration LONG = Duration.millis(300);

    // also emphasizedDecelerate and emphasizedAccelerate of Material 3
    static final Interpolator ENTER = Interpolator.SPLINE(0.05, 0.7, 0.1, 1);
    static final Interpolator EXIT = Interpolator.SPLINE(0.3, 0, 0.8, 0.15);
    // moves within the screen, e.g. springing back after a drag
    static final Interpolator STANDARD = Interpolator.SPLINE(0.2, 0, 0, 1);

    /* iOS, the springs of UIKit */

    // push and pop, both pages
    static final Spring PAGE = new Spring(0.24, 1.1);
    // the page after the finger lifts from an edge swipe, starting with the velocity of the finger
    static final Spring EDGE_SWIPE = new Spring(0.30, 0.85);
    // Presents and dismisses a sheet, and finishes a released drag. With Prefer Cross-Fade Transitions the sheet and
    // the dim fade with the same spring instead of sliding. Measured on iOS 27: 10, 50, and 90 % at 0.09, 0.15, and
    // 0.275 s after the tap when it opens, and at 0.07, 0.13, and 0.26 s when it closes. The spring has 0.03, 0.09, and
    // 0.21 s, after a tap delay of 0.04 to 0.06 s.
    static final Spring SHEET = new Spring(0.344, 1.0);
    static final Spring SWITCH = new Spring(0.30, 1.0);
    // The highlight of a UIButton fades back after the release. The themes use cubic-bezier(0.42, 0, 0.58, 1) with this
    // duration, like the CABasicAnimation on iOS 27 (see $button-release).
    static final Duration BUTTON_RELEASE = Duration.millis(250);
    // the indicator of UISegmentedControl, when it is set by code and after a tap
    static final Spring SEGMENT = new Spring(0.40, 0.85);
    static final Spring SEGMENT_TAP = new Spring(0.63, 0.70);
    // With Reduce Motion the indicator fades in at the new segment instead of sliding and stretching. Measured per
    // frame on iOS 27: from 0.01 to 1 in about 0.15 s, and half way at 0.07 s.
    static final Duration SEGMENT_DISSOLVE = Duration.millis(150);
    // Push and pop with Prefer Cross-Fade Transitions. The old page fades out while the new one fades in. Measured on
    // iOS 27: 10, 50, and 90 % at 0.07, 0.20, and 0.35 s of an ease-in-out over 0.40 s. Here it is 0.07, 0.20, and
    // 0.33 s.
    static final Duration PAGE_CROSS_FADE = Duration.millis(400);
    // With Prefer Cross-Fade Transitions, menus, banners, side sheets, and the sidebar of the tab bar fade instead of
    // moving. Not measured on iOS 27.
    static final Duration CROSS_FADE = Duration.millis(250);
    // The loupe of UIKit that shows the text under a finger. It rises from the line to its final position while the
    // height grows. The width overshoots, with 109 % at 0.42 s and 100 % at 0.8 s. The springs are fitted to the width
    // and the top edge in each frame on iOS 27, with an rms of 3.2 pt. Magnifier has the start values.
    static final Spring IOS_MAGNIFIER = new Spring(0.85, 0.60);
    static final Spring IOS_MAGNIFIER_RISE = new Spring(0.34, 1.0);
    // the thumb of UISlider moves to a value that was set by code, measured on iOS 27 with an rms of 0.001
    static final Spring SLIDER = new Spring(0.40, 0.80);
    // the thumb of a joystick returns to the middle after the finger lifts, GCVirtualController was not measured
    static final Spring JOYSTICK = new Spring(0.30, 0.80);
    // UIStepper while a button is held. The first step comes 0.654 s after the press, the next five are 0.50 s apart,
    // and then there is one every 0.10 s. Measured on iOS 27 as 14 steps in 4.0 s.
    static final Duration STEPPER_HOLD = Duration.millis(654);
    static final Duration STEPPER_REPEAT = Duration.millis(500);
    static final int STEPPER_REPEATS = 5;
    static final Duration STEPPER_REPEAT_FAST = Duration.millis(100);
    // UIScrollView returns to the edge after it was pulled past it. For a release without speed on iOS 27, this was
    // measured as an exponential with a time constant of 104 to 108 ms, starting about 8 ms after the release. The
    // spring also uses the release speed. It is fitted to a time constant of 106 ms with an rms of 0.003, and reaches
    // 99 % in 0.51 s.
    static final Spring BOUNCE = new Spring(0.186, 1.92);
    // a half-collapsed large title moves to the nearer end, not measured
    static final Spring TITLE_SNAP = new Spring(0.40, 1.0);
    // UIScrollView scrolls to the top after a tap on the status bar. Measured on iOS 27 at 120 Hz as an exponential
    // that starts at full speed, also with Reduce Motion: 50 % of 1613 pt in 75 ms, 90 % in 242 ms, 99 % in 500 ms, and
    // within 1 pt in 0.8 s. A time constant of 104 ms fits this with an rms of 5.5 pt.
    static final Fling SCROLL_TO_TOP = Fling.decay(0.104, 10);
    // UIScrollView moves past the edge and back after a fling into the edge. It starts with the speed at the edge. On
    // iOS 27 the farthest point was measured at about 90 ms, at a distance of 0.033 s times the speed, with an rms of
    // 0.3 to 0.9 pt.
    static final Spring ABSORB = new Spring(0.57, 1.0);
    // A flung page, with the time constant and end speed [px/s] of UIScrollView. The measured values on a UITableView
    // were the same from 304 to 7766 pt/s.
    static final Fling SCROLL_DECAY = Fling.decay(0.4995, 10);
    // [px/s] A slower release does not fling. This is the value of Flutter for iOS, picked by hand on the iPhone 14
    // Pro. With the 167 of Compose Multiplatform (CMP) and the 250 to 304 pt/s measured on a UITableView, slow strokes
    // stopped abruptly.
    static final double SCROLL_DECAY_MIN = 100;
    // a banner slides in and out at the top or bottom edge, not measured
    static final Spring BANNER = new Spring(0.40, 0.85);
    // The tab bar of iOS 26 changes between the full and the minimized capsule. With Reduce Motion there is no
    // overshoot. Not measured.
    static final Spring TAB_BAR_MINIMIZE = new Spring(0.40, 0.85);
    static final Spring TAB_BAR_MINIMIZE_REDUCED = new Spring(0.40, 1.0);
    // UITabBar fades out in place when a pushed page hides it. Measured on iOS 27: 1.00 until about 90 ms after the
    // push, 0.41, 0.12, and 0.02 at 150, 230, and 330 ms, and 0 from about 400 ms. Here it is 0.40, 0.11, and 0.01,
    // with an rms of 0.006.
    static final Duration TAB_BAR_FADE_DELAY = Duration.millis(90);
    static final Duration TAB_BAR_FADE = Duration.millis(400);
    static final Interpolator TAB_BAR_FADE_CURVE = Interpolator.SPLINE(0.2, 0.3, 0, 1);
    // The Large Content Viewer of a tab bar item in UIKit. On the iOS 27 simulator it fades in over 80 to 100 ms, and
    // out over 95 to 105 ms after the finger lifts. The curves were not measured.
    static final Duration LARGE_CONTENT_IN = Duration.millis(90);
    static final Duration LARGE_CONTENT_OUT = SHORT;
    // Opens and closes a UISearchController. The field, the page below, the large title, and the bar buttons all use
    // the same spring. On the iPhone 14 Pro with iOS 27 (30 fps) it takes about 200 ms to the target, overshoots by
    // 1.5 %, and rests after about 480 ms. The response and damping are derived from these values and are not fitted.
    static final Spring SEARCH = new Spring(0.30, 0.80);
    // no overshoot with Reduce Motion, same as for the other overlays, not measured
    static final Spring SEARCH_REDUCED = new Spring(0.30, 1.0);
    // UIAlertController fades the alert and the dim in and out. When it opens, the alert also scales down from 1.2,
    // except with Reduce Motion. Measured on iOS 27, where the alpha uses the same spring of 0.404 s.
    static final Spring ALERT = new Spring(0.275, 1.0);
    // The action sheet of a UIAlertController with a source, which is a popover. It fades, and scales from the tip of
    // the arrow and back. With Reduce Motion it only fades. Measured on iOS 27 as a stiffness of 331.9 and a damping of
    // 29.15 (0.494 s) when it opens, and 284.0 and 28.65 (0.516 s) when it closes.
    static final Spring POPOVER_GROW = new Spring(0.345, 0.80);
    static final Spring POPOVER_SHRINK = new Spring(0.373, 0.85);
    // The popover tip of TipKit. It fades, and scales from the tip of the arrow and back. With Reduce Motion it only
    // fades. Fitted to a video of the iOS 27 simulator, where it has the full size after about 0.19 s with a small
    // overshoot, and is gone after about 0.22 s.
    static final Spring RICH_TOOLTIP_GROW = new Spring(0.29, 0.80);
    static final Spring RICH_TOOLTIP_SHRINK = new Spring(0.21, 1.0);
    // The software keyboard of iOS opens and closes. The values were read on iOS 27 from the Core Animation objects
    // that UIKit creates. The keyboard notification reports 0.383 s and curve 7 instead.
    static final Spring KEYBOARD = new Spring(0.267, 1.0);
    // UIMenu grows from the button while it fades in, not measured
    static final Spring MENU = new Spring(0.40, 0.85);
    // a wheel picker moves to the row, not measured
    static final Spring WHEEL = new Spring(0.40, 1.0);
    // A flicked wheel picker, with the time constant and end speed [px/s] of UIScrollView. They were measured on a
    // UITableView. On a UIPickerView the distance divided by the speed was 0.49 to 0.51 s.
    static final Fling WHEEL_DECAY = Fling.decay(0.4995, 10);
    // [px/s] a slower release does not fling on a UIPickerView, measured as a limit between 240 and 300
    static final double WHEEL_MIN_FLING = 270;
    // UIPickerView moves to the row under the band after a release without a fling. It was measured to rest 0.24 to
    // 0.32 s after the finger lifts. Here 1 % is left after 0.28 s.
    static final Spring WHEEL_SNAP = new Spring(0.265, 1.0);
    // The rubber band of UIPickerView past an end matches a UIScrollView that is taller than the picker by this factor.
    // Measured as 42.3 pt for 90 pt of finger movement on the picker of 216 pt, which has a table of 291 pt.
    static final double WHEEL_BAND_HEIGHTS = 291 / 216.0;
    // UIPickerView returns to the end after it was held past it. Measured from 42 pt: 19, 8, and 3 pt are left after
    // 0.1, 0.2, and 0.3 s. Here it is 19.1, 8.0, and 3.4 pt.
    static final Spring WHEEL_END_RETURN = new Spring(0.194, 2.0);
    // UIPickerView moves past the end and back after a fling into the end. Measured at about 1200 pt/s: 35 to 49 pt
    // past the end, and within 3 pt after another 0.5 s. Here it is 42 pt and 0.51 s.
    static final Spring WHEEL_END_BOUNCE = new Spring(0.60, 1.0);
    // UIPickerView moves to a tapped row that is one or two rows away. Measured: 5, 11, 33, 58, 82, and 97 % of the
    // distance after 25, 50, 100, 150, 200, and 250 ms. Here it is 2, 9, 32, 59, 81, and 95 %.
    static final Duration WHEEL_TAP = Duration.millis(300);
    static final Interpolator WHEEL_TAP_CURVE = Interpolator.SPLINE(0.3, 0, 0.55, 1);
    // a carousel moves to an item after the release, starting with the velocity of the finger, not measured
    static final Spring CAROUSEL = new Spring(0.40, 1.0);
    // a pager moves to a page after the release or when the page is set by code, like a paged UIScrollView, not
    // measured
    static final Spring PAGER = new Spring(0.40, 1.0);
    // a calendar moves to another month after a tap on an arrow or a swipe, not measured. Android uses LONG with
    // STANDARD instead.
    static final Spring CALENDAR = new Spring(0.40, 1.0);
    // A section opens or closes. This is the default spring of a DisclosureGroup in SwiftUI (duration 0.5, no bounce).
    // The value is from memory. Android uses LONG with STANDARD instead, for expandVertically in Compose. Not measured.
    static final Spring DISCLOSURE = new Spring(0.50, 1.0);
    // A deleted row slides out while the height closes, like deleteRows in UITableView. An inserted row fades in while
    // the height opens, like insertRows with .fade. Both are from memory and not measured.
    static final Duration ROW_DELETE = LONG;
    // A photo viewer opens and closes, zooms after a pinch or a double tap, and returns or closes after a drag down.
    // Not measured.
    static final Spring PHOTO_ZOOM = new Spring(0.35, 1.0);
    // the pager of a photo viewer moves to a photo after the release, starting with the velocity of the finger, not
    // measured
    static final Spring PHOTO_PAGE = new Spring(0.40, 1.0);
    // the top bar of a photo viewer fades in and out after a tap, on both platforms, not measured
    static final Duration PHOTO_CHROME = Duration.millis(200);
    // a full turn of UIActivityIndicatorView in eight steps, not measured
    static final Duration ACTIVITY_TURN = Duration.millis(1000);
    // a segment moves across an indeterminate progress bar, which does not exist in UIKit (UIProgressView)
    static final Duration PROGRESS_SLIDE = Duration.millis(1500);

    /* Android, Material 3 as Material Components 1.13 plays it */

    // shared axis X: both pages slide, the old one fades out at once and the new one fades in after it
    static final Duration AXIS = Duration.millis(450);
    static final Duration AXIS_FADE_OUT = Duration.millis(75);
    static final Duration AXIS_FADE_IN_DELAY = Duration.millis(70);
    static final Duration AXIS_FADE_IN = Duration.millis(360);
    // fade through between tabs, the new one also grows a little
    static final Duration FADE_THROUGH_OUT = Duration.millis(70);
    static final Duration FADE_THROUGH_IN = Duration.millis(365);
    // A removed row fades out, then the rows below move up. An added row fades in after the rows below moved down. From
    // DefaultItemAnimator of RecyclerView (remove and add 120 ms, move 250 ms in the AOSP source), not measured.
    static final Duration ROW_FADE = Duration.millis(120);
    static final Duration ROW_CLOSE = Duration.millis(250);
    // the window animations and the linear dim of BottomSheetDialog, used for a sheet with the Views scheme
    static final Duration SHEET_OPEN = Duration.millis(270);
    static final Duration SHEET_CLOSE = Duration.millis(200);
    static final Duration SCRIM_IN = Duration.millis(400);
    static final Duration SCRIM_OUT = Duration.millis(350);
    static final Interpolator SHEET_CLOSING = Interpolator.SPLINE(0.34, 0.10, 0.49, 0.34);
    // A modal drawer or side sheet opens, and a side sheet closes. These are the window animations of SideSheetDialog
    // with the emphasized curve (m3_side_sheet_enter_from_right, exit_to_right), not measured. The drawer closes in the
    // same way as after a released drag, see computeSettleDuration.
    static final Duration SIDE_SHEET_OPEN = Duration.millis(275);
    static final Duration SIDE_SHEET_CLOSE = Duration.millis(275);
    // a menu expands from the edge at the control while it fades in, not measured
    static final Duration MENU_EXPAND = Duration.millis(250);
    // A menu fades out without a scale, and the list of values of a box fades out faster. Measured on Android 13.
    static final Duration MENU_CLOSE = Duration.millis(230);
    static final Duration DROPDOWN_CLOSE = Duration.millis(85);
    // UIMenu shrinks toward the control and speeds up when it closes, 100 to 135 ms at 30 fps on iOS 27
    static final Duration IOS_MENU_CLOSE = SHORT;
    static final Interpolator IOS_MENU_CLOSING = Interpolator.SPLINE(0.4, 0, 1, 1);
    // the edit menu of UIKit above a text fades in, 130 to 140 ms at 30 fps on iOS 27
    static final Duration IOS_TEXT_MENU_FADE = Duration.millis(130);
    // The thumb of MaterialSwitch. The themes fade the track and the color of the handle with the same duration.
    static final Duration SWITCH_SLIDE = Duration.millis(250);
    // the handle grows to the pressed size before it moves, used by the themes, measured on Android 13 as about 70 ms
    static final Duration SWITCH_HANDLE_GROW = Duration.millis(70);
    // The zoom of the text in the loupe of UIKit, measured as 1.23 to 1.27. The Magnifier of Android has the same zoom.
    static final double MAGNIFIER_ZOOM = 1.25;
    // The text handle of Android grows while a finger drags it, and shrinks back when the finger lifts. Measured on
    // Android 13 as 170 to 180 ms and 190 to 225 ms, both easing out.
    static final Duration TEXT_HANDLE_GROW = Duration.millis(175);
    static final Duration TEXT_HANDLE_SHRINK = Duration.millis(200);
    // the fill and the check mark of CheckBox, used by the themes, measured on Android 13 as about 50 and 65 ms
    static final Duration CHECK_BOX_FILL = Duration.millis(50);
    static final Duration CHECK_MARK = Duration.millis(65);
    // The ring of RadioButton thickens until it is solid, and after a pause the gap to the dot opens. The themes fade
    // the inside of the ring for the first part. Measured on Android 13 as about 110 ms for the ring and 125 ms for
    // the gap, out of about 330 ms in total.
    static final Duration RADIO_FILL = Duration.millis(110);
    static final Duration RADIO_GAP_DELAY = Duration.millis(205);
    static final Duration RADIO_GAP = Duration.millis(125);
    // the indicator of TabLayout moves to the selected tab, motionDurationLong2 with the emphasized curve
    // (Base.Widget.Material3.TabLayout), not measured
    static final Duration TAB_INDICATOR = Duration.millis(500);
    // Snackbar fades in with a scale from 0.8, and fades out without a scale. The durations are motionDurationLong2 and
    // motionDurationMedium1 with the emphasized curve, as in Theme.Material3 (BaseTransientBottomBar). Measured on
    // Android 13 as 504 and about 250 ms.
    static final Duration SNACKBAR_IN = Duration.millis(500);
    static final Duration SNACKBAR_OUT = Duration.millis(250);
    // The SearchView of material-components-android, used with the Views scheme (SearchViewAnimationHelper). The view
    // opens with FAST_OUT_SLOW_IN and closes with the same curve played backwards. The content fades linearly. The
    // original also scales the content from 0.95, which is left out here.
    static final Duration SEARCH_VIEW_SHOW = Duration.millis(300);
    static final Duration SEARCH_VIEW_HIDE = Duration.millis(250);
    static final Duration SEARCH_VIEW_CONTENT_DELAY = Duration.millis(75);
    static final Duration SEARCH_VIEW_CONTENT_IN = Duration.millis(150);
    static final Duration SEARCH_VIEW_CONTENT_OUT = Duration.millis(83);
    // The window animation of MaterialAlertDialog, measured on Android 13. The card grows from 0.86 with ENTER and is
    // within 1 % of the final size after 166 ms (here 173). It fades in faster than it grows. The dim is linear. The
    // card and the dim fade out together.
    static final Duration DIALOG_IN = Duration.millis(400);
    static final Duration DIALOG_FADE_IN = Duration.millis(100);
    static final Duration DIALOG_SCRIM_IN = Duration.millis(411);
    static final Duration DIALOG_OUT = Duration.millis(157);
    // A full-screen cover moves up a little while it fades in, and down while it fades out. The values are the enter
    // and exit durations of Material 3 for content that fills the screen (medium4 and short4) with the emphasized
    // curves. Not measured.
    static final Duration FULL_SCREEN_IN = Duration.millis(400);
    static final Duration FULL_SCREEN_OUT = Duration.millis(200);
    // the indeterminate progress indicators: four grows and shrinks of the circular one, two segments of the linear one
    static final Duration CIRCULAR_INDETERMINATE = Duration.millis(5400);
    static final Duration LINEAR_INDETERMINATE = Duration.millis(1800);
    // The time in which the highlight moves across a skeleton, and the whole cycle including the pause. It moves
    // linearly. Both are from PlaceholderDefaults.shimmerAnimationSpec in accompanist.
    static final Duration SHIMMER = Duration.millis(1700);
    static final Duration SHIMMER_CYCLE = Duration.millis(1900);
    // the ends of the arc and of the segments, Android's FastOutSlowInInterpolator
    static final Interpolator FAST_OUT_SLOW_IN = Interpolator.SPLINE(0.4, 0, 0.2, 1);
    // FastOutLinearInEasing in Compose, used for the scrolled color of the medium and large top app bars
    static final Interpolator FAST_OUT_LINEAR_IN = Interpolator.SPLINE(0.4, 0, 1, 1);
    // the stretch of EdgeEffect recedes with NATURAL_FREQUENCY 24.657 rad/s and DAMPING_RATIO 0.98 (AOSP, Android 12)
    static final Spring STRETCH = new Spring(2 * Math.PI / 24.657, 0.98);
    // A flung page, with the fling of OverScroller and the scroll friction and maximum fling velocity [dp/s] of
    // ViewConfiguration (AOSP source). On the RecyclerView of Android 16 the measured distance was the same at 11
    // speeds. In One UI slow flings go farther, and fast flings less far.
    static final Fling SCROLL_SPLINE = Fling.spline(0.015, 8000);
    // [px/s] the minimum fling velocity of ViewConfiguration, a slower release does not fling
    static final double SCROLL_SPLINE_MIN = 50;
    // A flicked NumberPicker, with the fling of Scroller and the scroll friction of ViewConfiguration. The speed is
    // limited to an eighth of 8000 dp/s (SELECTOR_MAX_FLING_VELOCITY_ADJUSTMENT). This is from the AOSP source, and
    // matches measurements on the NumberPicker of One UI.
    static final Fling WHEEL_SPLINE = Fling.spline(0.015, 8000 / 8.0);
    // NumberPicker moves to the nearest row after a fling. The AOSP source has SELECTOR_ADJUSTMENT_DURATION_MILLIS with
    // DecelerateInterpolator(2.5), which is QUINTIC_OUT. Measured as 90 % within about 300 ms.
    static final Duration WHEEL_ADJUST = Duration.millis(800);
    // The pager of a photo viewer moves to a photo like the HorizontalPager in Compose, with spring(StiffnessMediumLow)
    // and no bounce (PagerDefaults). This is also used with the Views scheme. From memory of the source, not measured.
    static final Spring PHOTO_PAGE_COMPOSE = new Spring(2 * Math.PI / Math.sqrt(400), 1);
    // A pager moves to a page after the release or when the page is set by code. The snap and animateScrollToPage of
    // HorizontalPager both use spring(StiffnessMediumLow) without a bounce. This is also used with the Views scheme.
    // From memory of the source, not measured.
    static final Spring PAGER_COMPOSE = new Spring(2 * Math.PI / Math.sqrt(400), 1);
    // The zoom of a photo viewer with the Views scheme, same as DEFAULT_ZOOM_DURATION in PhotoView with
    // ACCELERATE_DECELERATE. From memory of the source, not measured.
    static final Duration PHOTO_ZOOM_VIEWS = Duration.millis(200);

    /* Android, the motion schemes of Material 3 as Compose plays them */

    /**
     * The springs of the MotionScheme in Compose Material3, used with {@link MobileTheme.AndroidMotion#STANDARD} and
     * {@link MobileTheme.AndroidMotion#EXPRESSIVE}. Spatial springs are for things that move or change their bounds.
     * Effects springs are for color and opacity, and never overshoot.
     * <p>
     * The damping ratios and stiffnesses are those of MotionScheme.standard() and expressive() (Compose Material3
     * androidx-main, MotionSchemeKeyTokens and the spring tokens of StandardMotionTokens and ExpressiveMotionTokens,
     * fetched 2026-10-15). The response is 2 pi / sqrt(stiffness).
     */
    enum Token {
        FAST_SPATIAL(0.9, 1400, 0.6, 800),
        DEFAULT_SPATIAL(0.9, 700, 0.8, 380),
        SLOW_SPATIAL(0.9, 300, 0.8, 200),
        FAST_EFFECTS(1, 3800, 1, 3800),
        DEFAULT_EFFECTS(1, 1600, 1, 1600),
        SLOW_EFFECTS(1, 800, 1, 800);

        Token(double standardDamping, double standardStiffness, double expressiveDamping, double expressiveStiffness) {
            standard = new Spring(2 * Math.PI / Math.sqrt(standardStiffness), standardDamping);
            expressive = new Spring(2 * Math.PI / Math.sqrt(expressiveStiffness), expressiveDamping);
            // no overshoot with reduced motion
            standardReduced = new Spring(2 * Math.PI / Math.sqrt(standardStiffness), 1);
            expressiveReduced = new Spring(2 * Math.PI / Math.sqrt(expressiveStiffness), 1);
        }

        /**
         * @return null for {@link MobileTheme.AndroidMotion#VIEWS}, which uses durations and curves instead of springs
         */
        Spring getSpring(MobileTheme.AndroidMotion scheme, boolean reduced) {
            return switch (scheme) {
                case STANDARD -> reduced ? standardReduced : standard;
                case EXPRESSIVE -> reduced ? expressiveReduced : expressive;
                case VIEWS -> null;
            };
        }

        /**
         * Returns the spring for the scheme, without overshoot if the node has reduced motion ({@link #isReduced})
         */
        Spring getSpring(MobileTheme.AndroidMotion scheme, Node node) {
            return getSpring(scheme, isReduced(node));
        }

        private final Spring standard;
        private final Spring expressive;
        private final Spring standardReduced;
        private final Spring expressiveReduced;
    }

    /**
     * Returns how long a top app bar that comes back on scroll (enterAlways) takes to move to the nearer end after
     * scrolling has stopped. Used with the Views scheme. AppBarLayout in Views uses (distance / height + 1) * 150 ms
     * with {@link #DECELERATE}, but at most 600 ms (MAX_OFFSET_ANIMATION_DURATION, see
     * AppBarLayout.BaseBehavior.animateOffsetTo without a velocity in material-components-android).
     *
     * @param distance [px] how far the bar moves
     * @param height   [px] the height of the whole bar
     */
    static Duration computeTopAppBarSnapDuration(double distance, double height) {
        return Duration.millis(Math.min(600, (int) ((distance / height + 1) * 150)));
    }

    /**
     * DecelerateInterpolator in Android with the default factor of 1
     */
    static final Interpolator DECELERATE = new Interpolator() {
        @Override
        protected double curve(double t) {
            return 1 - (1 - t) * (1 - t);
        }

        @Override
        public String toString() {
            return "Motion.DECELERATE";
        }
    };

    /**
     * Creates a linear fade for the opacity of the node
     */
    static FadeTransition createFade(Node node, double from, double to, Duration duration) {
        var fade = new FadeTransition(duration, node);
        fade.setFromValue(from);
        fade.setToValue(to);
        fade.setInterpolator(Interpolator.LINEAR);
        return fade;
    }

    /** Creates a transition that calls the consumer with the interpolated fraction of each frame */
    static Transition createTransition(Duration duration, Interpolator interpolator, DoubleConsumer frame) {
        return new Transition() {
            {
                setCycleDuration(duration);
                setInterpolator(interpolator);
            }

            @Override
            protected void interpolate(double fraction) {
                frame.accept(fraction);
            }
        };
    }

    /**
     * Returns how long a spring takes to move from rest to the target. Key frames and transitions use this duration to
     * play the spring with {@link #createCurve}.
     */
    static Duration computeDuration(Spring spring) {
        return Duration.seconds(spring.computeSettleTime(1, 0, CURVE_PRECISION));
    }

    /**
     * @param spring null to use the duration of the Views scheme
     */
    static Duration computeDuration(Spring spring, Duration eased) {
        return spring != null ? computeDuration(spring) : eased;
    }

    /**
     * @param spring null to use the curve of the Views scheme
     */
    static Interpolator createCurve(Spring spring, Interpolator eased) {
        return spring != null ? createCurve(spring) : eased;
    }

    /**
     * Converts a spring that starts at rest to a curve over the {@link #computeDuration}. The curve can go above 1 if the
     * spring overshoots.
     */
    static Interpolator createCurve(Spring spring) {
        double seconds = computeDuration(spring).toSeconds();
        return new Interpolator() {
            @Override
            protected double curve(double t) {
                return t >= 1 ? 1 : 1 - spring.computeDisplacement(1, 0, t * seconds);
            }

            @Override
            public String toString() {
                return "Motion.curve(" + spring + ")";
            }
        };
    }

    /**
     * The emphasized easing of Material 3. It consists of two cubic segments, so it can't be created as a SPLINE.
     */
    static final Interpolator EMPHASIZED = new Interpolator() {
        @Override
        protected double curve(double t) {
            return t < EMPHASIZED_JOINT_X
                    ? computeCubicY(t, 0, 0, 0.05, 0, 0.133333, 0.06, EMPHASIZED_JOINT_X, 0.4)
                    : computeCubicY(t, EMPHASIZED_JOINT_X, 0.4, 0.208333, 0.82, 0.25, 1, 1, 1);
        }

        @Override
        public String toString() {
            return "Motion.EMPHASIZED";
        }
    };

    /**
     * AccelerateDecelerateInterpolator in Android, which is half of a cosine wave
     */
    static final Interpolator ACCELERATE_DECELERATE = new Interpolator() {
        @Override
        protected double curve(double t) {
            return 0.5 - 0.5 * Math.cos(Math.PI * t);
        }

        @Override
        public String toString() {
            return "Motion.ACCELERATE_DECELERATE";
        }
    };

    /**
     * The curve that ViewDragHelper uses after a release, e.g., for a dragged bottom sheet that moves back or closes
     */
    static final Interpolator QUINTIC_OUT = new Interpolator() {
        @Override
        protected double curve(double t) {
            double u = 1 - t;
            return 1 - u * u * u * u * u;
        }

        @Override
        public String toString() {
            return "Motion.QUINTIC_OUT";
        }
    };

    /**
     * Returns how long ViewDragHelper takes to move a released view to the rest position (computeAxisDuration). It
     * takes longer if the finger was slower. Without a fling, it takes longer for longer distances. The maximum is
     * 600 ms.
     *
     * @param pixels          the remaining distance to the rest position
     * @param pixelsPerSecond the speed of the finger at the release, in either direction
     * @param width           the width of the parent, which scales the distance that a fling covers
     * @param range           the maximum distance that the view can move
     */
    static Duration computeSettleDuration(double pixels, double pixelsPerSecond, double width, double range) {
        pixels = Math.abs(pixels);
        if (pixels == 0) {
            return Duration.ZERO;
        }
        double speed = Math.min(Math.abs(pixelsPerSecond), MAX_FLING_VELOCITY);
        double millis;
        if (speed >= MIN_FLING_VELOCITY) {
            double half = width / 2;
            double influence = Math.sin((Math.min(1, pixels / width) - 0.5) * 0.3 * Math.PI / 2);
            millis = 4 * Math.round(1000 * (half + half * influence) / speed);
        } else {
            millis = (pixels / range + 1) * BASE_SETTLE_MILLIS;
        }
        return Duration.millis(Math.min(millis, MAX_SETTLE_MILLIS));
    }

    /**
     * Returns the page where a released pager stops, without a limit at the first and last page:
     * <ul>
     * <li>iOS: one of the two pages next to the current position. It is the one that is closer to where the
     * deceleration of a paged scroll view would stop.</li>
     * <li>Android: the next page in the direction of a fling, otherwise the nearest page</li>
     * </ul>
     *
     * @param at       [items] the position at the release
     * @param velocity [items/s] positive toward the end
     * @param stride   [px] the size of an item
     * @param minFling [px/s] a faster release on Android moves on to the next page
     */
    static double computePageTarget(Style style, double at, double velocity, double stride, double minFling) {
        if (style.isIos()) {
            double projected = at + velocity * PAGING_DECELERATION_SECONDS;
            return Math.max(Math.floor(at), Math.min(Math.ceil(at), Math.round(projected)));
        } else if (Math.abs(velocity * stride) > minFling) {
            return velocity > 0 ? Math.ceil(at) : Math.floor(at);
        } else {
            return Math.round(at);
        }
    }

    // y at x on the cubic from (x0, y0) to (x3, y3), whose x increases monotonically
    private static double computeCubicY(double x, double x0, double y0, double x1, double y1, double x2, double y2, double x3, double y3) {
        double lo = 0, hi = 1, s = 0.5;
        for (int i = 0; i < 40; i++) {
            s = (lo + hi) / 2;
            double u = 1 - s;
            double xs = u * u * u * x0 + 3 * u * u * s * x1 + 3 * u * s * s * x2 + s * s * s * x3;
            if (xs < x) {
                lo = s;
            } else {
                hi = s;
            }
        }
        double u = 1 - s;
        return u * u * u * y0 + 3 * u * u * s * y1 + 3 * u * s * s * y2 + s * s * s * y3;
    }

    private static final double EMPHASIZED_JOINT_X = 0.166666;
    // the remaining fraction of the distance at which a spring that is played as a curve ends
    private static final double CURVE_PRECISION = 0.001;
    // ViewDragHelper and ViewConfiguration, in dp
    private static final double BASE_SETTLE_MILLIS = 256;
    private static final double MAX_SETTLE_MILLIS = 600;
    private static final double MIN_FLING_VELOCITY = 50;
    private static final double MAX_FLING_VELOCITY = 8000;
    // UIScrollView.DecelerationRate.fast (0.99 per ms) is used for paging. A fling travels v * 0.99 / (1 - 0.99) ms.
    private static final double PAGING_DECELERATION_SECONDS = 0.099;

}

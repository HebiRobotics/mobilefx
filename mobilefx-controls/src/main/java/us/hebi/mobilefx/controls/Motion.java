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
 * The durations and curves of every animation in the app. Pages, sheets, and switches move like the
 * platform's own, as measured on iOS 27 and Android 13 (motion-curves and wheel-fling in docs/measurements).
 * -mobile-motion ios uses springs. android uses Material 3's curves, or Material's springs where Compose has them,
 * from the scheme picked by {@link MobileTheme#androidMotionProperty()} ({@link Token}). Smaller motions follow
 * Material 3's motion tokens: things that enter decelerate, and things that leave accelerate. The transitions in
 * the themes use the same values. The progress indicators always run. Everything else follows the level of
 * {@link MobileTheme#animationsProperty()}. Reduced motion leaves out what stretches or zooms, cross-fade also
 * fades pages and sheets instead of sliding them, and with none everything changes at once.
 *
 * @author Florian Enner
 * @since 08 Oct 2026
 */
public class Motion {

    /**
     * True while things move, with full motion and with the reduced levels. Under those, {@link #isReduced} and
     * {@link #isCrossFade} tell what changes. False with {@link MobileTheme.Animations#OFF}, for a reduced motion
     * preference set by the app on the scene itself, and outside of a scene.
     */
    public static boolean isAnimated(Node node) {
        var scene = node.getScene();
        return scene != null && (!scene.getPreferences().isReducedMotion() || isReduced(node));
    }

    /**
     * True where {@link MobileTheme} gives the node's scene {@link MobileTheme.Animations#REDUCED} or
     * {@link MobileTheme.Animations#CROSS_FADE}, as iOS's Reduce Motion. Nothing stretches, zooms, or overshoots,
     * and the rest moves as with full motion
     */
    public static boolean isReduced(Node node) {
        var scene = node.getScene();
        return scene != null && scene.getRoot() != null && scene.getPreferences().isReducedMotion()
                && scene.getRoot().getPseudoClassStates().contains(MobileTheme.MOTION_REDUCED);
    }

    /**
     * True where {@link MobileTheme} gives the node's scene {@link MobileTheme.Animations#CROSS_FADE}, as iOS's
     * Prefer Cross-Fade Transitions. Pages, sheets, and overlays fade instead of sliding, but a finger still drags them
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
     * The value of -mobile-motion, which the themes set on every node: UIKit's springs
     * or Material 3's durations and curves for switches, pages, sheets, carets and the like
     */
    public enum Style {
        IOS,
        ANDROID;

        /** Whether it moves like UIKit */
        public boolean isIos() {
            return this == IOS;
        }

        /** Whether it moves like Material 3 */
        public boolean isAndroid() {
            return this == ANDROID;
        }

    }

    /**
     * -mobile-motion for a styleable's CSS metadata, inherited, by default the phone's system
     *
     * @param property returns the property that was created with {@link #createStyleProperty}. For a skin it returns null
     *                 once the control has a different skin.
     */
    static <S extends Styleable> CssMetaData<S, Style> createStyleMetaData(Function<S, StyleableObjectProperty<Style>> property) {
        return Css.createEnum("-mobile-motion", Style.class, DEFAULT_STYLE, true, property);
    }

    /**
     * @param bean the styleable, or for a skin's property the skin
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
     * -mobile-motion-scheme for a styleable's CSS metadata, inherited, by default STANDARD. The themes set it on every
     * node from {@link MobileTheme#androidMotionProperty()}. Only android's motion reads it.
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
    // fades, e.g. the tab switch, a released press and leaving sheets
    static final Duration MEDIUM = Duration.millis(200);
    // slides across the screen, e.g. pages and entering sheets
    static final Duration LONG = Duration.millis(300);

    // also Material 3's emphasizedDecelerate and emphasizedAccelerate
    static final Interpolator ENTER = Interpolator.SPLINE(0.05, 0.7, 0.1, 1);
    static final Interpolator EXIT = Interpolator.SPLINE(0.3, 0, 0.8, 0.15);
    // moves within the screen, e.g. springing back after a drag
    static final Interpolator STANDARD = Interpolator.SPLINE(0.2, 0, 0, 1);

    /* iOS, UIKit's springs */

    // push and pop, both pages
    static final Spring PAGE = new Spring(0.24, 1.1);
    // the page after the finger lifts from an edge swipe, with the finger's velocity
    static final Spring EDGE_SWIPE = new Spring(0.30, 0.85);
    // present, dismiss, and the release of a drag. Under Prefer Cross-Fade Transitions the sheet and dim fade along it
    // instead of sliding, measured on iOS 27 as 10, 50 and 90 % at 0.09, 0.15 and 0.275 s after the tap in and 0.07,
    // 0.13 and 0.26 s out, here 0.03, 0.09 and 0.21 s after a tap delay of 0.04 to 0.06 s
    static final Spring SHEET = new Spring(0.344, 1.0);
    static final Spring SWITCH = new Spring(0.30, 1.0);
    // UIButton's highlight back after the release, in the themes with cubic-bezier(0.42, 0, 0.58, 1): its
    // CABasicAnimation on iOS 27, see $button-release
    static final Duration BUTTON_RELEASE = Duration.millis(250);
    // UISegmentedControl's indicator, set by code and after a tap
    static final Spring SEGMENT = new Spring(0.40, 0.85);
    static final Spring SEGMENT_TAP = new Spring(0.63, 0.70);
    // under Reduce Motion it does not slide or stretch and fades in at the new segment, measured on iOS 27 per frame as
    // 0.01 to 1 in about 0.15 s, half way at 0.07 s
    static final Duration SEGMENT_DISSOLVE = Duration.millis(150);
    // push and pop under Prefer Cross-Fade Transitions: the old page fades out while the new one fades in, measured on
    // iOS 27 as 10, 50 and 90 % at 0.07, 0.20 and 0.35 s of a 0.40 s ease-in-out, here 0.07, 0.20 and 0.33 s
    static final Duration PAGE_CROSS_FADE = Duration.millis(400);
    // menus, banners, and side sheets fade instead of moving with cross-fade, not measured
    // UIKit's under Prefer Cross-Fade Transitions is not measured on iOS 27
    static final Duration CROSS_FADE = Duration.millis(250);
    // UIKit's loupe over the text under a finger rises from the line to its place while its height grows, and its width
    // grows past it, 109 % at 0.42 s, 100 % at 0.8 s. Fitted to its width and top edge per frame on iOS 27 with an rms
    // of 3.2 pt (Magnifier has the start)
    static final Spring IOS_MAGNIFIER = new Spring(0.85, 0.60);
    static final Spring IOS_MAGNIFIER_RISE = new Spring(0.34, 1.0);
    // UISlider's thumb to a value set by code, measured on iOS 27 with an rms of 0.001
    static final Spring SLIDER = new Spring(0.40, 0.80);
    // a joystick's thumb back to the middle after the lift, GCVirtualController's not measured
    static final Spring JOYSTICK = new Spring(0.30, 0.80);
    // UIStepper while held: the first step 0.654 s after the press, five more 0.50 s apart, then one every 0.10 s,
    // measured on iOS 27 as 14 steps in a 4.0 s hold
    static final Duration STEPPER_HOLD = Duration.millis(654);
    static final Duration STEPPER_REPEAT = Duration.millis(500);
    static final int STEPPER_REPEATS = 5;
    static final Duration STEPPER_REPEAT_FAST = Duration.millis(100);
    // UIScrollView back to the edge after a pull past it, measured on iOS 27 from a release at rest as an exponential
    // with a time constant of 104 to 108 ms from about 8 ms after the release. The spring takes the release speed and
    // is fitted to that curve (106 ms, rms 0.003, 99 % in 0.51 s)
    static final Spring BOUNCE = new Spring(0.186, 1.92);
    // a half-collapsed large title to the nearer end, not measured
    static final Spring TITLE_SNAP = new Spring(0.40, 1.0);
    // UIScrollView back to its top on a tap on the status bar, measured on iOS 27 at 120 Hz as an exponential from full
    // speed at the start, the same with Reduce Motion: 50 % of 1613 pt in 75 ms, 90 % in 242 ms, 99 % in 500 ms, within
    // 1 pt in 0.8 s. A time constant of 104 ms fits it with an rms of 5.5 pt.
    static final Fling SCROLL_TO_TOP = Fling.decay(0.104, 10);
    // UIScrollView past the edge and back after a fling into it, from the speed at the edge: measured on iOS 27 as
    // 0.033 s times that speed past the edge at about 90 ms, with an rms of 0.3 to 0.9 pt
    static final Spring ABSORB = new Spring(0.57, 1.0);
    // a flung page: UIScrollView's time constant and end speed [px/s], measured on a UITableView as the same from
    // 304 to 7766 pt/s
    static final Fling SCROLL_DECAY = Fling.decay(0.4995, 10);
    // [px/s] a slower release does not fling: Flutter's for iOS, picked by hand on the iPhone 14 Pro over CMP's 167 and
    // the 250 to 304 pt/s measured on a UITableView, with which slow strokes stopped dead
    static final double SCROLL_DECAY_MIN = 100;
    // a banner in and out from the top edge, not measured
    static final Spring BANNER = new Spring(0.40, 0.85);
    // UITabBar's capsule to the minimized one of iOS 26 and back, not measured, under Reduce Motion without the
    // overshoot
    static final Spring TAB_BAR_MINIMIZE = new Spring(0.40, 0.85);
    static final Spring TAB_BAR_MINIMIZE_REDUCED = new Spring(0.40, 1.0);
    // UITabBar under a pushed page that hides it fades out in place, measured on iOS 27 as 1.00 until about 90 ms after
    // the push, then 0.41, 0.12 and 0.02 at 150, 230 and 330 ms and 0 from about 400 ms, here 0.40, 0.11 and 0.01 with
    // an rms of 0.006
    static final Duration TAB_BAR_FADE_DELAY = Duration.millis(90);
    static final Duration TAB_BAR_FADE = Duration.millis(400);
    static final Interpolator TAB_BAR_FADE_CURVE = Interpolator.SPLINE(0.2, 0.3, 0, 1);
    // UIKit's Large Content Viewer of a tab bar item, iOS 27 simulator: in over 80-100 ms, out over 95-105 ms from the
    // lift, curves not measured
    static final Duration LARGE_CONTENT_IN = Duration.millis(90);
    static final Duration LARGE_CONTENT_OUT = SHORT;
    // UISearchController's presentation and dismissal: the field, the page under it, the large title and the bar
    // buttons on one spring, measured on the iPhone 14 Pro, iOS 27 at 30 fps as about 200 ms to the target with a
    // 1.5 % overshoot and at rest after about 480 ms, here a response and damping from that, not a fit
    static final Spring SEARCH = new Spring(0.30, 0.80);
    // under Reduce Motion without the overshoot, as the other overlays drop it, not measured
    static final Spring SEARCH_REDUCED = new Spring(0.30, 1.0);
    // UIAlertController's present and dismiss: the dim and the alpha, and on the way in also the scale from 1.2,
    // which Reduce Motion leaves out. Measured on iOS 27 with the same 0.404 s alpha spring
    static final Spring ALERT = new Spring(0.275, 1.0);
    // UIAlertController's action sheet from a source, a popover: its alpha and its scale out of the arrow's tip and
    // back, Reduce Motion only the alpha, measured on iOS 27 as stiffness 331.9 and damping 29.15 (0.494 s) in,
    // 284.0 and 28.65 (0.516 s) out
    static final Spring POPOVER_GROW = new Spring(0.345, 0.80);
    static final Spring POPOVER_SHRINK = new Spring(0.373, 0.85);
    // TipKit's popover tip: its alpha and its scale out of the arrow's tip and back, Reduce Motion only the alpha,
    // fitted to a video on the iOS 27 simulator, full size in about 0.19 s with a small overshoot, gone in about 0.22 s
    static final Spring RICH_TOOLTIP_GROW = new Spring(0.29, 0.80);
    static final Spring RICH_TOOLTIP_SHRINK = new Spring(0.21, 1.0);
    // the keyboard both ways, read on iOS 27 from the Core Animation objects UIKit created, while its notification
    // says 0.383 s on curve 7
    static final Spring KEYBOARD = new Spring(0.267, 1.0);
    // UIMenu grows from its button while it fades in, not measured
    static final Spring MENU = new Spring(0.40, 0.85);
    // a wheel picker onto its row, not measured
    static final Spring WHEEL = new Spring(0.40, 1.0);
    // a flicked wheel picker: UIScrollView's time constant and end speed [px/s], measured on a UITableView, and on
    // UIPickerView as 0.49 to 0.51 s of way per speed
    static final Fling WHEEL_DECAY = Fling.decay(0.4995, 10);
    // [px/s] a slower release does not fling on UIPickerView, measured between 240 and 300
    static final double WHEEL_MIN_FLING = 270;
    // UIPickerView onto the row under the band after such a release, measured at rest 0.24 to 0.32 s after the lift,
    // here 1 % left after 0.28 s
    static final Spring WHEEL_SNAP = new Spring(0.265, 1.0);
    // UIPickerView's rubber band past an end is UIScrollView's for a view this many times the picker's height,
    // measured as 42.3 pt for 90 pt of finger on the 216 pt picker, whose table is 291 pt high
    static final double WHEEL_BAND_HEIGHTS = 291 / 216.0;
    // UIPickerView back to its end after a hold past it, measured from 42 pt at 19, 8 and 3 pt after 0.1, 0.2 and
    // 0.3 s, here 19.1, 8.0 and 3.4 pt
    static final Spring WHEEL_END_RETURN = new Spring(0.194, 2.0);
    // UIPickerView past its end and back after a fling into it, measured at about 1200 pt/s as 35 to 49 pt past the
    // end and within 3 pt 0.5 s later, here 42 pt and 0.51 s
    static final Spring WHEEL_END_BOUNCE = new Spring(0.60, 1.0);
    // UIPickerView to a tapped row one or two rows away, measured at 5, 11, 33, 58, 82 and 97 % of the way 25, 50,
    // 100, 150, 200 and 250 ms after it started, here 2, 9, 32, 59, 81 and 95 %
    static final Duration WHEEL_TAP = Duration.millis(300);
    static final Interpolator WHEEL_TAP_CURVE = Interpolator.SPLINE(0.3, 0, 0.55, 1);
    // a carousel onto its item after the release, with the finger's velocity, not measured
    static final Spring CAROUSEL = new Spring(0.40, 1.0);
    // a pager onto its page after the release or to a page set by code, as a paged UIScrollView, not measured
    static final Spring PAGER = new Spring(0.40, 1.0);
    // a calendar onto the next month after a chevron or a swipe, on Android LONG with STANDARD, not measured
    static final Spring CALENDAR = new Spring(0.40, 1.0);
    // a section that opens or closes, SwiftUI's default spring of a DisclosureGroup (duration 0.5, no bounce) from
    // memory, on Android LONG with STANDARD for Compose's expandVertically, not measured
    static final Spring DISCLOSURE = new Spring(0.50, 1.0);
    // a deleted row slides out while its height closes, as UITableView's deleteRows. An inserted row fades in while
    // its height opens, as insertRows with .fade. Both from memory, not measured
    static final Duration ROW_DELETE = LONG;
    // a photo viewer's zoom after a pinch or a double tap, its drag down back or away, its show and close, not measured
    static final Spring PHOTO_ZOOM = new Spring(0.35, 1.0);
    // its pager onto a photo after the release, with the finger's velocity, not measured
    static final Spring PHOTO_PAGE = new Spring(0.40, 1.0);
    // its top bar in and out after a tap, on both platforms, not measured
    static final Duration PHOTO_CHROME = Duration.millis(200);
    // UIActivityIndicatorView's turn in eight steps, not measured
    static final Duration ACTIVITY_TURN = Duration.millis(1000);
    // a segment across an indeterminate bar, which UIProgressView does not have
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
    // a removed row fades out, then the rows below move up. An added row fades in after they moved down.
    // RecyclerView's DefaultItemAnimator (remove and add 120 ms, move 250 ms in the AOSP source), not measured
    static final Duration ROW_FADE = Duration.millis(120);
    static final Duration ROW_CLOSE = Duration.millis(250);
    // BottomSheetDialog's window animations and its linear dim, the Views scheme's sheet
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
    // a menu expands from its edge at the control while it fades in, not measured
    static final Duration MENU_EXPAND = Duration.millis(250);
    // a menu fades out without a scale, a box's list of values faster, measured on the S20
    static final Duration MENU_CLOSE = Duration.millis(230);
    static final Duration DROPDOWN_CLOSE = Duration.millis(85);
    // UIMenu's dismissal shrinks to its control and speeds up, 100 to 135 ms at 30 fps on iOS 27
    static final Duration IOS_MENU_CLOSE = SHORT;
    static final Interpolator IOS_MENU_CLOSING = Interpolator.SPLINE(0.4, 0, 1, 1);
    // UIKit's edit menu over a text fades in, 130 to 140 ms at 30 fps on iOS 27
    static final Duration IOS_TEXT_MENU_FADE = Duration.millis(130);
    // MaterialSwitch's thumb, with which the themes fade the track and the handle's color
    static final Duration SWITCH_SLIDE = Duration.millis(250);
    // its handle to the pressed size before it leaves, in the themes, measured on the S20 as about 70 ms
    static final Duration SWITCH_HANDLE_GROW = Duration.millis(70);
    // the text in the lens of UIKit's loupe, measured as 1.23 to 1.27. Android's Magnifier measured the same.
    static final double MAGNIFIER_ZOOM = 1.25;
    // Android's text handle to its size under the finger that drags it and back at the lift, 170 to 180 ms and
    // 190 to 225 ms on the S20 (Android 13), both easing out
    static final Duration TEXT_HANDLE_GROW = Duration.millis(175);
    static final Duration TEXT_HANDLE_SHRINK = Duration.millis(200);
    // CheckBox's fill and its check mark, in the themes, measured on the S20 as about 50 and 65 ms
    static final Duration CHECK_BOX_FILL = Duration.millis(50);
    static final Duration CHECK_MARK = Duration.millis(65);
    // RadioButton's ring thickens until it is solid, in the themes by a fade of its inside, holds, and the gap to the
    // dot opens, measured on the S20 as about 110 and 125 ms of about 330 in all
    static final Duration RADIO_FILL = Duration.millis(110);
    static final Duration RADIO_GAP_DELAY = Duration.millis(205);
    static final Duration RADIO_GAP = Duration.millis(125);
    // TabLayout's indicator to the selected tab, motionDurationLong2 with the emphasized curve
    // (Base.Widget.Material3.TabLayout), not measured
    static final Duration TAB_INDICATOR = Duration.millis(500);
    // Snackbar's fade in with a scale from 0.8 and its fade out, motionDurationLong2 and Medium1 with the emphasized
    // curve under Theme.Material3 (BaseTransientBottomBar), measured on the S20 as 504 and about 250 ms
    static final Duration SNACKBAR_IN = Duration.millis(500);
    static final Duration SNACKBAR_OUT = Duration.millis(250);
    // Views' SearchView of material-components-android for the Views scheme (SearchViewAnimationHelper): the view in
    // and out on FAST_OUT_SLOW_IN, the out as the in played backwards, and its content's linear fade. Its content's
    // scale from 0.95 is left out.
    static final Duration SEARCH_VIEW_SHOW = Duration.millis(300);
    static final Duration SEARCH_VIEW_HIDE = Duration.millis(250);
    static final Duration SEARCH_VIEW_CONTENT_DELAY = Duration.millis(75);
    static final Duration SEARCH_VIEW_CONTENT_IN = Duration.millis(150);
    static final Duration SEARCH_VIEW_CONTENT_OUT = Duration.millis(83);
    // MaterialAlertDialog's window animation as measured on the S20: the card grows from 0.86 with ENTER, within 1 %
    // of its size after 166 ms (here 173), and fades in sooner, the dim is linear, card and dim fade out together
    static final Duration DIALOG_IN = Duration.millis(400);
    static final Duration DIALOG_FADE_IN = Duration.millis(100);
    static final Duration DIALOG_SCRIM_IN = Duration.millis(411);
    static final Duration DIALOG_OUT = Duration.millis(157);
    // a full-screen cover comes up a little as it fades in and goes down as it fades out, Material 3's enter and exit
    // of what fills the screen (medium4 and short4) on the emphasized curves, not measured
    static final Duration FULL_SCREEN_IN = Duration.millis(400);
    static final Duration FULL_SCREEN_OUT = Duration.millis(200);
    // the indeterminate progress indicators: four grows and shrinks of the circular one, two segments of the linear one
    static final Duration CIRCULAR_INDETERMINATE = Duration.millis(5400);
    static final Duration LINEAR_INDETERMINATE = Duration.millis(1800);
    // a skeleton's highlight across it and its cycle with the pause after, linear, accompanist's
    // PlaceholderDefaults.shimmerAnimationSpec
    static final Duration SHIMMER = Duration.millis(1700);
    static final Duration SHIMMER_CYCLE = Duration.millis(1900);
    // the ends of the arc and of the segments, Android's FastOutSlowInInterpolator
    static final Interpolator FAST_OUT_SLOW_IN = Interpolator.SPLINE(0.4, 0, 0.2, 1);
    // Compose's FastOutLinearInEasing, with which the medium and large top app bars take their scrolled color
    static final Interpolator FAST_OUT_LINEAR_IN = Interpolator.SPLINE(0.4, 0, 1, 1);
    // EdgeEffect's stretch recedes with NATURAL_FREQUENCY 24.657 rad/s and DAMPING_RATIO 0.98 (AOSP, Android 12)
    static final Spring STRETCH = new Spring(2 * Math.PI / 24.657, 0.98);
    // a flung page: OverScroller's fling with ViewConfiguration's scroll friction and maximum fling velocity [dp/s],
    // from AOSP's source, measured on Android 16's RecyclerView as the same way at 11 speeds. One UI's goes
    // farther when slow and less far when fast
    static final Fling SCROLL_SPLINE = Fling.spline(0.015, 8000);
    // [px/s] ViewConfiguration's minimum fling velocity, a slower release does not fling
    static final double SCROLL_SPLINE_MIN = 50;
    // a flicked NumberPicker: Scroller's fling with ViewConfiguration's scroll friction, at most an eighth of its
    // 8000 dp/s (SELECTOR_MAX_FLING_VELOCITY_ADJUSTMENT), from AOSP's source, as measured on One UI's NumberPicker
    static final Fling WHEEL_SPLINE = Fling.spline(0.015, 8000 / 8.0);
    // NumberPicker from where its fling ended onto the nearest row: SELECTOR_ADJUSTMENT_DURATION_MILLIS with
    // DecelerateInterpolator(2.5), which is QUINTIC_OUT, from AOSP's source, measured as 90 % within about 300 ms
    static final Duration WHEEL_ADJUST = Duration.millis(800);
    // a photo viewer's pager onto a photo as Compose's HorizontalPager snaps, spring(StiffnessMediumLow) without a
    // bounce (PagerDefaults, from memory of the source, not measured), also with the Views scheme
    static final Spring PHOTO_PAGE_COMPOSE = new Spring(2 * Math.PI / Math.sqrt(400), 1);
    // a pager onto its page after the release and to a page set by code, as HorizontalPager's snap and its
    // animateScrollToPage, both spring(StiffnessMediumLow) without a bounce (from memory of the source, not measured),
    // also with the Views scheme
    static final Spring PAGER_COMPOSE = new Spring(2 * Math.PI / Math.sqrt(400), 1);
    // its zoom with the Views scheme as PhotoView's: DEFAULT_ZOOM_DURATION with ACCELERATE_DECELERATE (from memory of
    // its source, not measured)
    static final Duration PHOTO_ZOOM_VIEWS = Duration.millis(200);

    /* Android, Material 3's motion schemes as Compose plays them */

    /**
     * The springs of Compose Material3's MotionScheme, by which a component moves under
     * {@link MobileTheme.AndroidMotion#STANDARD} and {@link MobileTheme.AndroidMotion#EXPRESSIVE}: spatial for what
     * moves or changes its bounds, and effects for color and opacity, which never overshoot. Damping ratio and
     * stiffness of MotionScheme.standard() and expressive() (Compose Material3 androidx-main, MotionSchemeKeyTokens
     * and the spring tokens of StandardMotionTokens and ExpressiveMotionTokens, fetched 2026-10-15), here with a
     * response of 2 pi / sqrt(stiffness).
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
            // without the overshoot under reduced motion
            standardReduced = new Spring(2 * Math.PI / Math.sqrt(standardStiffness), 1);
            expressiveReduced = new Spring(2 * Math.PI / Math.sqrt(expressiveStiffness), 1);
        }

        /**
         * @return null for {@link MobileTheme.AndroidMotion#VIEWS}, whose durations and curves stay
         */
        Spring getSpring(MobileTheme.AndroidMotion scheme, boolean reduced) {
            return switch (scheme) {
                case STANDARD -> reduced ? standardReduced : standard;
                case EXPRESSIVE -> reduced ? expressiveReduced : expressive;
                case VIEWS -> null;
            };
        }

        /**
         * For the node's reduced motion ({@link #isReduced})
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
     * The enter always top app bar to its nearer end at rest with the Views scheme, as Views' AppBarLayout snaps:
     * (distance / height + 1) * 150 ms, at most its MAX_OFFSET_ANIMATION_DURATION of 600 ms, with {@link #DECELERATE}
     * (material-components-android, AppBarLayout.BaseBehavior.animateOffsetTo without a velocity)
     *
     * @param distance [px] the bar moves
     * @param height   [px] of the whole bar
     */
    static Duration computeTopAppBarSnapDuration(double distance, double height) {
        return Duration.millis(Math.min(600, (int) ((distance / height + 1) * 150)));
    }

    /**
     * Android's DecelerateInterpolator with its default factor of 1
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
     * A linear fade of the node's opacity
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
     * @param spring null for the duration of the Views scheme
     */
    static Duration computeDuration(Spring spring, Duration eased) {
        return spring != null ? computeDuration(spring) : eased;
    }

    /**
     * @param spring null for the curve of the Views scheme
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
     * Material 3's emphasized easing, which is a path of two cubic segments and has no SPLINE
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
     * Android's AccelerateDecelerateInterpolator, a half cosine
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
     * ViewDragHelper's settle curve, with which a dragged bottom sheet goes back or away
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
     * How long ViewDragHelper takes to settle a released view, from computeAxisDuration: longer for
     * slower fingers and, without a fling, for longer ways.
     *
     * @param pixels          the way left to the rest position
     * @param pixelsPerSecond the finger's speed at the release, either direction
     * @param width           of the parent, which scales the way that a fling covers
     * @param range           how far the view can move at most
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
     * Where a paged release comes to rest, unclamped. On iOS it is the page before or after the finger, wherever a
     * paged scroll view's deceleration would stop. On Android it is the next page in the direction of a fling,
     * otherwise the nearer page
     *
     * @param at       [items] the position at the release
     * @param velocity [items/s] positive toward the end
     * @param stride   [px] of an item
     * @param minFling [px/s] from which an Android release snaps on in its direction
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
    // of the way, where a spring played as a curve ends
    private static final double CURVE_PRECISION = 0.001;
    // ViewDragHelper and ViewConfiguration, in dp
    private static final double BASE_SETTLE_MILLIS = 256;
    private static final double MAX_SETTLE_MILLIS = 600;
    private static final double MIN_FLING_VELOCITY = 50;
    private static final double MAX_FLING_VELOCITY = 8000;
    // UIScrollView.DecelerationRate.fast, 0.99 per ms, which paging uses: a fling travels v * 0.99 / (1 - 0.99) ms
    private static final double PAGING_DECELERATION_SECONDS = 0.099;

}

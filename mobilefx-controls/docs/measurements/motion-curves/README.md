# Motion curves

The motion on iOS, and the motion of Views on Android, come from measured transitions of UIKit on iOS 27 and of Material Components 1.13. They were logged frame by frame from the native controls, normalized to a progress from 0 to 1, and fitted.

- Pages, sheets, and switches in UIKit fit springs in the form of `spring(response:dampingFraction:)` in SwiftUI, with an rms below 0.005 in progress.
- The transitions in Material Components fit its named curves with fixed durations.

[`Motion`](../../../src/main/java/us/hebi/mobilefx/controls/Motion.java) contains these fits, as springs for `-mobile-motion ios` and as Material curves for `android`. For the iOS pages, sheets, and switches, the controls deviate from the native progress by less than 0.025. On Android, many controls use the springs of Compose by default and only use the curves with `AndroidMotion.VIEWS`. The springs of Compose come from the source and are not part of these measurements.

## How it was measured

Two small reference apps, one per platform, played the stock transitions and logged every frame.

- **iOS:** the value came from `layer.presentation()` at each CADisplayLink tick, at 120 Hz. A second pass at 60 Hz gave the same fits within 0.02 s. The keyboard and the alert were read from the Core Animation objects that UIKit created, which are exact.
- **Android:** the view properties were read after each Choreographer frame. Window animations (the dialog and the window of the bottom sheet) were read from `screenrecord` frames, so their shape is approximate and their durations are accurate to a frame.

The touches came from XCUITest and `adb input`, and the fits from numpy and scipy.

The devices were an iPhone 14 Pro with iOS 27.0.1 and a Samsung Galaxy S20 with Android 13 and One UI 5. They were measured at 60 Hz on 2026-10-09 and at 120 Hz on 2026-10-11, with the same fits within a few ms. A phone with Android 16 added a second Android skin on 2026-10-11. The native numbers do not depend on the code of mobilefx.

These numbers have limits:

- All touches were synthetic. Motion that follows a finger (an edge swipe or a dragged sheet) was only fitted from the release on, and how it feels is untested.
- The latency from pulse to screen on the S20 was 65 to 75 ms, so content lagging behind the finger looks worse than any curve error in these tables.
- There is one device per platform version. One UI on the S20 turned out to scroll differently from AOSP. Android 16 matches AOSP, and `Motion` follows AOSP.

Not measured:

- `ModalBottomSheet` in Compose. Only `BottomSheetDialog` from Views was measured.
- The iOS tab switch. UITabBarController switches without animation.
- Side drawers.
- The predictive back gesture on Android, apart from a sparse emulator capture.
- When the iOS edge swipe completes or cancels. Synthetic touches could not determine this.

## Files

- `native-progress.tsv` has the normalized progress of each native animation at fixed times after it started.
- `ios-spring-fits.tsv` has the fitted springs, with the rms of the fit where one was computed against frames. The rms is blank where the Core Animation objects gave the values exactly. It is also blank for fits with an initial velocity, because their rms was only given as a bound (the edge-swipe release, at most 0.001) or in points (the fling into the edge, 0.3 to 0.9 pt).
- `android-curve-fits.tsv` has the closest named curve and the fitted duration, with the start counted from the trigger. The 80 ms of the outgoing fade, the starts of 70 and 100 ms, and the 270 ms of the sheet are rounded readings.
- `ours-deviation.tsv` has the largest deviation in progress between the curves of the controls and the native tables. The curve of the controls was started at the time that minimizes the deviation, so the value is a lower bound that ignores trigger latency.
- `before-deviation.tsv` has the same comparison for the single set of Material-like curves that the controls used before on both platforms. The pop on Android was compared as one motion (closing the shared axis), so its row has a single number.

## Constants in Motion

From these fits, on iOS:

- `PAGE` is spring(0.24, 1.1), rounded from the fitted 1.12. The rounding causes nearly all of the deviation of 0.02.
- `EDGE_SWIPE` is spring(0.30, 0.85).
- `SHEET` is spring(0.344, 1.0), which is mass 3, stiffness 1000, and critical damping.
- `SWITCH` is spring(0.30, 1.0).
- `ALERT` is spring(0.275, 1.0).
- `KEYBOARD` is spring(0.267, 1.0), for moving content up above the keyboard.
- `SEGMENT` is spring(0.40, 0.85) and `SEGMENT_TAP` is spring(0.63, 0.70).
- `SLIDER` is spring(0.40, 0.80), for `setValue(animated:)` of UISlider.
- `ABSORB` is spring(0.57, 1.0), for a fling into the edge, with an overshoot of 0.033 s times the speed at the edge.
- `SCROLL_DECAY` is the exponential of UIScrollView with a time constant of 0.4995 s, the same from 304 to 7766 pt/s.

On Android:

- `EMPHASIZED` over `AXIS`, 450 ms.
- `AXIS_FADE_OUT` 75 ms, and `AXIS_FADE_IN` 360 ms after `AXIS_FADE_IN_DELAY` 70 ms. The native fade starts about 100 ms after the trigger and about 70 ms after the slide.
- `FADE_THROUGH_IN` 365 ms.
- `SHEET_OPEN` 270 ms, and `SHEET_CLOSE` 200 ms with `SHEET_CLOSING`.
- `SCRIM_IN` 400 ms and `SCRIM_OUT` 350 ms, linear.
- `SWITCH_SLIDE` 250 ms with `ACCELERATE_DECELERATE`.
- `SCROLL_SPLINE`, the fling of `OverScroller` in AOSP. RecyclerView on Android 16 matched it at 11 speeds.

Other constants also have comments that say "measured", such as the loupe, the repeat of the stepper, and the Android dialog, check box, and radio button. They were measured when the controls were compared with the native ones. The numbers are in the comments in `Motion`, and the captures are not in the repository.

`BOUNCE` only approximates the measurement. After a release at rest, UIScrollView returned to the edge on an exponential with a time constant of 104 to 108 ms, starting about 8 ms after the release. `BOUNCE` is spring(0.186, 1.92), which is the closest spring to that exponential at 106 ms, with an rms of 0.003 in progress. It is a spring so that the motion can start with the speed of the finger.

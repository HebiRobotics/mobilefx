# Motion curves

The transitions of UIKit on iOS 27 and of Material Components 1.13 on Android, logged frame by frame from the native controls, normalized to a progress from 0 to 1 and fitted. UIKit's pages, sheets and switches fit springs in the form of SwiftUI's `spring(response:dampingFraction:)` with an rms below 0.005 in progress. Material's transitions fit its named curves with fixed durations. [`Motion`](../../../src/main/java/us/hebi/mobilefx/controls/Motion.java) uses the fits, springs for `-mobile-motion ios` and Material's curves for `android`. For the iOS pages, sheets and switch our curves deviate from the native ones by less than 0.025 in progress.

Two small reference apps, one per platform, played the stock transitions and logged every frame. On iOS the value came from `layer.presentation()` at each CADisplayLink tick, at 120 Hz. A second pass at 60 Hz gave the same fits within 0.02 s. The keyboard and the alert were read from the Core Animation objects UIKit created, which are exact. On Android the view properties were read after each Choreographer frame. Window animations (the dialog, the bottom sheet's window) were read from `screenrecord` frames, so their shape is approximate and their durations are accurate to a frame. Touches came from XCUITest and `adb input`, the fits from numpy and scipy.

The devices were an iPhone 14 Pro with iOS 27.0.1 and a Samsung Galaxy S20 with Android 13 and One UI 5, at 60 Hz on 2026-10-09 and at 120 Hz on 2026-10-11, with the same fits within a few ms. A phone with Android 16 added a second Android skin on 2026-10-11. The native numbers do not depend on our code.

These numbers have limits. All touches were synthetic, so finger-driven motion (an edge swipe, a dragged sheet) was fitted only from the release on, and how it feels is untested. The S20's latency from pulse to screen was 65 to 75 ms, so content lagging behind the finger looks worse than any curve error in these tables. There is one device per platform version. The S20's One UI turned out to scroll differently from AOSP, while Android 16 matches AOSP, which `Motion` follows.

Not measured:

- Compose's `ModalBottomSheet`. Only the View `BottomSheetDialog` was measured.
- The iOS tab switch. UITabBarController switches without animation.
- Side drawers.
- Android's predictive back, apart from a sparse emulator capture.
- When the iOS edge swipe completes or cancels, which synthetic touches could not determine.

## Files

- `native-progress.tsv` has the normalized progress of each native animation at fixed times after it started.
- `ios-spring-fits.tsv` has the fitted springs, with the rms of the fit where one was computed against frames. The rms is blank where the Core Animation objects gave the values exactly. It is also blank for fits with an initial velocity, whose rms was only given as a bound (the edge-swipe release, at most 0.001) or in points (the fling into the edge, 0.3 to 0.9 pt).
- `android-curve-fits.tsv` has the closest named curve and its fitted duration, with the start counted from the trigger. The outgoing fade's 80 ms, the starts of 70 and 100 ms and the sheet's 270 ms are rounded readings.
- `ours-deviation.tsv` has the largest deviation in progress of our curves from the native tables, with our curve started at the time that minimizes it. It is a lower bound that ignores trigger latency.
- `before-deviation.tsv` has the same comparison for the single set of Material-like curves the controls used before on both platforms. Android's pop was compared as one motion, the shared axis close, so its row has a single number.

## Constants in Motion

From these fits, on iOS:

- `PAGE` is spring(0.24, 1.1), rounded from the fitted 1.12. The rounding causes its whole 0.02 deviation.
- `EDGE_SWIPE` is spring(0.30, 0.85).
- `SHEET` is spring(0.344, 1.0), which is mass 3, stiffness 1000 and critical damping.
- `SWITCH` is spring(0.30, 1.0).
- `ALERT` is spring(0.275, 1.0).
- `KEYBOARD` is spring(0.267, 1.0), for moving content up above the keyboard.
- `SEGMENT` is spring(0.40, 0.85) and `SEGMENT_TAP` spring(0.63, 0.70).
- `SLIDER` is spring(0.40, 0.80), for UISlider's `setValue(animated:)`.
- `ABSORB` is spring(0.57, 1.0), for a fling into the edge, with an overshoot of 0.033 s times the speed at the edge.
- `SCROLL_DECAY` is UIScrollView's exponential with a time constant of 0.4995 s, the same from 304 to 7766 pt/s.

On Android:

- `EMPHASIZED` over `AXIS`, 450 ms.
- `AXIS_FADE_OUT` 75 ms, and `AXIS_FADE_IN` 360 ms after `AXIS_FADE_IN_DELAY` 70 ms. The native fade starts about 100 ms after the trigger and about 70 ms after the slide.
- `FADE_THROUGH_IN` 365 ms.
- `SHEET_OPEN` 270 ms, and `SHEET_CLOSE` 200 ms with `SHEET_CLOSING`.
- `SCRIM_IN` 400 ms and `SCRIM_OUT` 350 ms, linear.
- `SWITCH_SLIDE` 250 ms with `ACCELERATE_DECELERATE`.
- `SCROLL_SPLINE`, AOSP's `OverScroller` fling, which Android 16's RecyclerView matched at 11 speeds.

The other constants whose comments say "measured" (the loupe, the stepper's repeat, the Android dialog, check box and radio button) were measured when the controls were compared with the native ones. Their numbers are in the comments in `Motion`, and the captures are not in the repository.

`BOUNCE` only approximates what was measured. After a release at rest, UIScrollView returned to its edge on an exponential with a time constant of 104 to 108 ms, starting about 8 ms after the release. `BOUNCE` is the spring closest to that exponential at 106 ms, spring(0.186, 1.92) with an rms of 0.003 in progress. A spring is used so that the release still starts with the finger's speed.

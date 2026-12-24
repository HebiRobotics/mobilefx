# Wheel fling

A flicked _WheelPicker_ should turn as far and as long as the native picker. The measurements below compare it with UIPickerView on iOS 27 and NumberPicker in One UI on Android 13 on the same drags.

- **UIPickerView** coasts with the deceleration of UIScrollView and travels 0.49 to 0.51 s times the release speed. A release slower than 240 to 300 pt/s does not coast at all. In that case the wheel snaps to the nearest row within 0.24 to 0.32 s.
- **NumberPicker** uses the `Scroller` fling from AOSP with the friction of ViewConfiguration. The speed is limited to 1000 dp/s, which is an eighth of the maximum fling velocity. After the fling the wheel adjusts to the nearest row.

[`WheelPickerSkin`](../../../src/main/java/us/hebi/mobilefx/controls/WheelPickerSkin.java) uses these flings as `Motion.WHEEL_DECAY` and `Motion.WHEEL_SPLINE`, with the release speed from `DragVelocity`.

## How it was measured

The drags came from XCUITest on the iPhone, at known speeds, and from `adb shell input swipe` on the S20. They ran first on the native pickers and then on the wheels of the sampler. The traveled rows and the time until the wheel stopped were read from screen recordings, which XCUITest takes at 30 fps.

For _WheelPicker_, builds with temporary console logging in the handler of the skin logged every press and drag with the time since the press, the samples of the tracker, and the velocity at the lift. That logging is not in the repository. The devices were an iPhone 14 Pro with iOS 27.0.1 and a Samsung Galaxy S20 with Android 13 and One UI 5 at 120 Hz, on 2026-10-13.

`ios-rows-per-flick.tsv` lists the build for each result of _WheelPicker_:

- `curves` uses the fling curves of the platforms.
- `estimator` adds the velocity estimator on the handler times.
- `transforms` moves the rows with transforms and fits a line over 100 ms.

The swipes in `wheel-drags.txt` were logged on the `estimator` build. The check with the touch samples of the system ran on the build that uses them, also with logging. The fix that drops the repeated sample of UIKit at the lift came after both.

These numbers have limits:

- The drags were synthetic, smooth, and without jitter, so no measurement includes the release speed of a real finger.
- There is one phone per platform. NumberPicker was only checked in One UI, where it matched the AOSP source.
- The native rows come from 30 fps recordings with at most three repeats per speed.
- The times in `wheel-drags.txt` are handler times instead of touch times. They show how the drags reached JavaFX while the FX thread was busy, which is the problem that [decision 02](../../decisions/02-touch-samples-from-the-host.md) addresses. Only the swipe named G350 had its drags handled at the rate of the screen, because its wheel was at the end and did not get redrawn.

## What was found

- **Before the fling curves of the platforms:** identical swipes moved 6 to 36 rows on the S20, 300 pt/s went further than 3000 pt/s on the iPhone, and every fling ended after about 0.6 s. The skin computed the velocity from the clock of the handler and ran a fixed-time spring to the projected row.
- **With the fling curves (`curves`):** the curve, the duration, and the final row matched on both phones, and Android stopped within a row of the AOSP model. The release speed was still wrong on the iPhone.
- **With estimators on the handler times (`estimator`, then `transforms`):** the iPhone came within about 15 % of UIPickerView from 450 to 1500 pt/s, but 2000 and 3000 pt/s stayed 7 to 27 % low.
- **With the touch samples of the system, on the iPhone:** the rows and the final position matched UIPickerView within 3 % from 300 to 2000 pt/s. Three flicks still read 20 to 30 % low, because UIKit repeats the last position in an extra sample at the lift. The later fix drops that sample.
- **With the touch samples of the system, on the S20:** the velocity came within 1 % of the injected swipe in 15 of 18 runs and within 2 % at worst. With the handler times it was off by -49 % to +22 %. Every run stopped on the row of the AOSP model.

## Files

[`wheel-drags.txt`](../../../src/test/resources/us/hebi/mobilefx/controls/wheel-drags.txt) is the raw capture. It is in the test resources because `DragVelocityTest` replays it. Each line is one swipe with these fields:

- the phone and a name
- the reference speed in px/s that the estimate is compared with. On the iPhone this is the speed at which UIPickerView coasted for the same XCUITest drag, or "snap" where it did not coast. On the S20 it is the speed of the `adb` swipe in dp/s.
- the tolerance in percent
- the time of the lift in ms since the press
- time:y in ms and px for the press and every drag

The other files contain comparisons with UIPickerView:

- `ios-rows-per-flick.tsv` has the rows that _WheelPicker_ and UIPickerView traveled for the same drag on each build.
- `ios-tap-progress.tsv` compares the turn to a tapped row one or two rows away with `WHEEL_TAP` and `WHEEL_TAP_CURVE`.
- `ios-end-return.tsv` compares the return to the end after a hold 42 pt past it with `WHEEL_END_RETURN`.

## Constants in Motion

- `WHEEL_DECAY` is the time constant of UIScrollView of 0.4995 s with an end speed of 10 px/s. On a UITableView and on UIPickerView the travel measured 0.49 to 0.51 s times the speed.
- `WHEEL_MIN_FLING` is 270 px/s, inside the measured 240 to 300 pt/s.
- `WHEEL_SNAP` is spring(0.265, 1.0). It is within 1 % of the target after 0.28 s, inside the measured stop at 0.24 to 0.32 s after the lift.
- `WHEEL_BAND_HEIGHTS` is 291 / 216, the height of the table in UIPickerView divided by the height of the picker. That ratio gives the rubber band of 42.3 pt for a 90 pt drag.
- `WHEEL_END_RETURN` is spring(0.194, 2.0).
- `WHEEL_END_BOUNCE` is spring(0.60, 1.0), for a fling into an end. At about 1200 pt/s UIPickerView went 35 to 49 pt past the end and was back within 3 pt 0.5 s later. _WheelPicker_ goes 42 pt past the end and takes 0.51 s.
- `WHEEL_TAP` is 300 ms on SPLINE(0.3, 0, 0.55, 1).
- `WHEEL_SPLINE` is the fling from AOSP for Android, with a friction of 0.015 and a cap of 8000 / 8 dp/s.
- `WHEEL_ADJUST` is the 800 ms adjustment of NumberPicker with DecelerateInterpolator(2.5), which equals `QUINTIC_OUT`. It measured 90 % within about 300 ms.
- `WHEEL` is the spring onto a row in all other cases. It is not measured.

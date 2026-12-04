# Wheel fling

How far and how long a flicked wheel picker turns, on UIPickerView under iOS 27 and on One UI's NumberPicker under Android 13, compared with our `WheelPicker` on the same drags.

UIPickerView coasts on UIScrollView's deceleration and travels 0.49 to 0.51 s times the release speed. A release slower than 240 to 300 pt/s does not coast at all. The wheel then snaps to the nearest row within 0.24 to 0.32 s. NumberPicker uses AOSP's `Scroller` fling with ViewConfiguration's friction and an eighth of its maximum fling velocity, 1000 dp/s, and then adjusts onto the nearest row. [`WheelPickerSkin`](../../../src/main/java/us/hebi/mobilefx/controls/WheelPickerSkin.java) uses these as `Motion.WHEEL_DECAY` and `Motion.WHEEL_SPLINE`, with the release speed from `DragVelocity`.

The drags came from XCUITest on the iPhone, at known speeds, and from `adb shell input swipe` on the S20. They ran first on the native pickers and then on the sampler's wheels. The rows traveled and the time until the wheel stopped were read from screen recordings, which XCUITest takes at 30 fps. For our wheel, builds with temporary console logging in the skin's handler logged every press and drag with its time since the press, the tracker's samples and the velocity at lift. That logging is not in the repository. The devices were an iPhone 14 Pro with iOS 27.0.1 and a Samsung Galaxy S20 with Android 13 and One UI 5 at 120 Hz, on 2026-10-13.

`ios-rows-per-flick.tsv` lists the build of each of our results:

- curves uses the platforms' fling curves.
- estimator adds the velocity estimator on the handler times.
- transforms moves the rows with transforms and fits a line over 100 ms.

The swipes in `wheel-drags.txt` were logged on the estimator build. The check with the system's touch samples ran on the build that uses them, also with logging. The fix that drops the sample UIKit repeats at lift came after both.

These numbers have limits. The drags were synthetic, smooth and without jitter, so no measurement includes the release speed of a real finger. There is one phone per platform, and NumberPicker was checked only on One UI, where it matched AOSP's source. Native rows come from 30 fps recordings with at most three repeats per speed. The times in `wheel-drags.txt` are handler times, not touch times. They show how the drags reached JavaFX while the FX thread was busy, which is the problem [decision 02](../../decisions/02-touch-samples-from-the-host.md) addresses. Only the swipe named G350 had its drags handled at the screen's rate, because its wheel sat at the end and was not redrawn.

## What was found

- Before the platforms' curves, identical swipes moved 6 to 36 rows on the S20, 300 pt/s went further than 3000 pt/s on the iPhone, and every fling ended after about 0.6 s. The skin took the velocity from the handler's clock and ran a fixed-time spring to the projected row.
- With the platforms' fling curves (curves), the curve, the duration and the final row matched on both phones, and Android stopped within a row of the AOSP model. The release speed was still wrong on the iPhone.
- With estimators on the handler times (estimator, then transforms), the iPhone came within about 15 % of UIPickerView from 450 to 1500 pt/s. 2000 and 3000 pt/s stayed 7 to 27 % low.
- With the system's touch samples, the iPhone's rows and final position matched UIPickerView within 3 % from 300 to 2000 pt/s. Three flicks still read 20 to 30 % low because UIKit repeats the last position in an extra sample at lift, which the later fix drops. On the S20 the velocity came within 1 % of the injected swipe in 15 of 18 runs and within 2 % at worst, against -49 % to +22 % with the handler times. Every run stopped on the row of the AOSP model.

## Files

[`wheel-drags.txt`](../../../src/test/resources/us/hebi/mobilefx/controls/wheel-drags.txt) in the test resources is the raw capture, kept there because `DragVelocityTest` replays it. One swipe per line: the phone, a name, the reference speed in px/s the estimate is compared with, the tolerance in percent, the lift in ms since the press, then time:y in ms and px for the press and every drag. On the iPhone the reference is the speed UIPickerView coasted with for the same XCUITest drag, or "snap" where it did not coast. On the S20 it is the speed of the `adb` swipe in dp/s.

`ios-rows-per-flick.tsv` lists the rows our wheel and UIPickerView traveled for the same drag on each build. `ios-tap-progress.tsv` compares UIPickerView turning to a tapped row one or two rows away with `WHEEL_TAP` and `WHEEL_TAP_CURVE`. `ios-end-return.tsv` compares UIPickerView returning to its end after a hold 42 pt past it with `WHEEL_END_RETURN`.

## Constants in Motion

- `WHEEL_DECAY` is UIScrollView's time constant of 0.4995 s with an end speed of 10 px/s. On a UITableView and on UIPickerView the travel measured 0.49 to 0.51 s times the speed.
- `WHEEL_MIN_FLING` is 270 px/s, inside the measured 240 to 300 pt/s.
- `WHEEL_SNAP` is spring(0.265, 1.0). It is within 1 % of its target after 0.28 s, inside the measured stop at 0.24 to 0.32 s after lift.
- `WHEEL_BAND_HEIGHTS` is 291 / 216, the height of the table in UIPickerView divided by the height of the picker. That ratio gives the rubber band of 42.3 pt for a 90 pt drag.
- `WHEEL_END_RETURN` is spring(0.194, 2.0).
- `WHEEL_END_BOUNCE` is spring(0.60, 1.0), for a fling into an end. At about 1200 pt/s UIPickerView went 35 to 49 pt past the end and was back within 3 pt 0.5 s later (ours 42 pt and 0.51 s).
- `WHEEL_TAP` is 300 ms on SPLINE(0.3, 0, 0.55, 1).
- On Android `WHEEL_SPLINE` is AOSP's fling with a friction of 0.015 and a cap of 8000 / 8 dp/s.
- `WHEEL_ADJUST` is NumberPicker's 800 ms adjust with DecelerateInterpolator(2.5), which equals `QUINTIC_OUT`. It measured 90 % within about 300 ms.
- `WHEEL`, the spring onto a row in all other cases, is not measured.

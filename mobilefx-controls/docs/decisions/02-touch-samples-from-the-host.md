# Touch samples from the host

The speed of a finger when it lifts decides how far a wheel, a list, or a carousel keeps moving. The controls compute this speed from the touch samples of the operating system.

The host reads the time and the unrounded position of each sample. On iOS they come from `UITouch.timestamp` and the coalesced touches. On Android they come from `MotionEvent.getEventTime()` and the historical samples of a batch. `mobilefx-host` passes them to `SystemServices.setSystemTouchSamples` as [`TouchSamples`](../../src/main/java/us/hebi/mobilefx/controls/TouchSamples.java).

[`DragVelocity`](../../src/main/java/us/hebi/mobilefx/controls/DragVelocity.java) then computes the velocity the way the platform does:

- iOS: the least-squares line through the last 40 ms, which matches the measured coasting speed of UIPickerView.
- Android: VelocityTracker with the default LSQ2 strategy, ported from AOSP.
- Without samples, as on the desktop: the times when the JavaFX handlers run.

## The problem with handler times

JavaFX mouse events have no timestamps, and on Android their positions are whole pixels. `System.nanoTime()` in a handler returns the time when the FX thread handled the event, which can be well after the touch. While a wheel turned, the FX thread was busy for about 30 ms per frame. On the iPhone the logged drags arrived in pairs under 2 ms apart, with pauses of 26 to 38 ms between the pairs. That is about 30 Hz, while the touch screen delivers an even 120 Hz when nothing is redrawn. The S20 showed gaps of 20 to 43 ms.

A velocity computed from such times is noise. A 40 ms window holds at most two samples, the end slope of a parabola amplifies the bunching, and a gap looks as if the finger stopped. As a result, identical swipes moved the wheel anywhere from 6 to 36 rows on the S20, and a slow release went further than a fast one on the iPhone.

## Other fixes

Two other fixes were tried first, and both are still in the code:

- **Less work on the FX thread.** The wheel now moves the rows with transforms instead of layout. Afterwards the handlers ran every 15 to 18 ms. This helps everything, but it does not provide touch times.
- **A better estimator on the handler times.** It merges samples under 4 ms apart and fits a line over the last 100 ms. This line is now the fallback without samples. On iOS the fallback only uses the last 40 ms if they contain at least four samples.

Together they brought the wheel on the iPhone within about 15 % of UIPickerView from 450 to 1500 pt/s, but 2000 and 3000 pt/s stayed 7 to 27 % low. The parabola of VelocityTracker on the same handler times turned the wheel by 4, 6, and 4 rows for identical 667 dp/s swipes on the S20, where the AOSP model gives 6. The pulse time does not help either, because it is not the time of the touch.

## Result

With the samples of the system, the iPhone delivers one sample every 8.33 ms in thirds of a point, also while the wheel turns. The number of rows and the final position matched UIPickerView within 3 % from 300 to 2000 pt/s. Three flicks still read 20 to 30 % low, because UIKit repeats the last position in an extra sample when the finger lifts. `DragVelocity` now drops that sample. The results for the S20 are in the [wheel fling measurements](../measurements/wheel-fling/README.md).

The cost is a platform API in `mobilefx-host`. The host connects the samples to the controls when it starts. Two details matter for the times:

- Android before 14 reports whole milliseconds. The estimator tolerates this (checked by `DragVelocityTest`).
- The clock of the touch samples is not the clock of `System.nanoTime()`, so only the differences between samples are used.

All of this was verified with synthetic touches. Real fingers were only used in hand tests, without numbers.

The measurements are in [measurements/wheel-fling](../measurements/wheel-fling/README.md), and `DragVelocityTest` replays the logged swipes.

# Decisions and measurements

This folder keeps the reasons behind the motion and touch handling of mobilefx-controls and the numbers they were taken from. A constant in `Motion` whose comment says "measured" was measured on the phones named in one of the folders below, and `DragVelocityTest` replays the wheel swipes logged there.

Where the controls do their work within a pulse, and why, is in [Architecture](architecture.md).

The decisions so far:

- [Springs, not interpolators](decisions/01-springs-not-interpolators.md): iOS motion runs on springs solved in every pulse, which take a finger's velocity and can be redirected while they run. Android motion uses Material 3's curves and durations, as Material Components does.
- [Touch samples from the host](decisions/02-touch-samples-from-the-host.md): the speed a finger lifts with comes from the operating system's own samples of the touch, not from the time a JavaFX handler happens to run.

The measurements behind them:

- [Motion curves](measurements/motion-curves/README.md): the platforms' own transitions on iOS 27, Android 13 and Android 16, logged per frame and fitted, and our curves against them.
- [Wheel fling](measurements/wheel-fling/README.md): UIPickerView and NumberPicker flings, and the swipes our wheel picker saw on the phones.
- [Keyboard timing](measurements/keyboard/README.md): how the software keyboard shows and hides on both platforms, and what the controls' lift follows.

What is not measured matters as much. Every touch in these folders was synthetic, from XCUITest on the iPhone and `adb` on Android: smooth, without the jitter of a real finger, so none of the numbers says anything about feel. JavaFX pulsed at 60 Hz on the phones when the curves were compared, while UIKit animates at 120 Hz on the iPhone 14 Pro, so an exact curve still looks less smooth than native there. Not measured at all: Android's predictive back beyond a qualitative look on an emulator, the rule by which the iOS edge swipe completes or cancels (ours completes when x + 0.15 s * v passes half the width), Compose's bottom sheet, and every constant in `Motion` whose comment says "not measured".

The raw captures (screen recordings, per-frame logs, the small reference apps that played the native transitions) are not in the repository. They are large, and the iOS recordings show Apple's own UI, which is not ours to redistribute. The folders keep the numbers that were read from them.

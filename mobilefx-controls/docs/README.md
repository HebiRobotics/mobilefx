# Decisions and measurements

This folder explains why mobilefx-controls handles motion and touch the way it does, and keeps the numbers behind it. Constants in `Motion` marked "measured" come from the phones in the folders below. `DragVelocityTest` replays the wheel swipes logged in those folders.

[Architecture](architecture.md) explains where in a pulse the controls do their work.

The decisions so far:

- [Springs, not interpolators](decisions/01-springs-not-interpolators.md): iOS motion runs on springs solved in every pulse. They start with the finger's velocity and can change target while running. Android motion uses Material 3's curves and durations, as Material Components does.
- [Touch samples from the host](decisions/02-touch-samples-from-the-host.md): the release speed of a finger is computed from the operating system's touch samples instead of the times the JavaFX handlers run.

The measurements behind them:

- [Motion curves](measurements/motion-curves/README.md): the native transitions on iOS 27, Android 13 and Android 16, logged per frame and fitted, compared with our curves.
- [Wheel fling](measurements/wheel-fling/README.md): UIPickerView and NumberPicker flings, and the swipes our wheel picker received on the phones.
- [Keyboard timing](measurements/keyboard/README.md): how the software keyboard shows and hides on both platforms, and how pages and sheets move up with it.

The data has limits. Every touch was synthetic, from XCUITest on the iPhone and `adb` on Android. These touches are smooth and lack the jitter of a real finger, so the numbers say nothing about how the controls feel. JavaFX ran at 60 Hz on the phones when the curves were compared, while UIKit animates at 120 Hz on the iPhone 14 Pro. On the iPhone, an exact curve therefore still looks less smooth than native.

Not measured at all:

- Android's predictive back, apart from a look at it on an emulator.
- When the iOS edge swipe completes or cancels. Ours completes when x + 0.15 s * v passes half the width.
- Compose's bottom sheet.
- Every constant in `Motion` whose comment says "not measured".

The raw captures (screen recordings, per-frame logs, the small reference apps that played the native transitions) are not in the repository. They are large, and the iOS recordings show Apple's UI, which we cannot redistribute. The folders keep the numbers read from them.

# Decisions and measurements

This folder explains why mobilefx-controls handles motion and touch the way it does, and contains the numbers behind these decisions. The constants in `Motion` that are marked "measured" were measured on native controls, and most of the numbers are in the folders below. `DragVelocityTest` replays the wheel swipes that were logged on the phones.

[Architecture](architecture.md) explains where in a pulse the controls do their work.

The decisions so far:

- [Springs, not interpolators](decisions/01-springs-not-interpolators.md): motion on iOS uses springs that are solved in every pulse. The springs start with the speed of the finger and can change the target while running. Android uses the springs, curves, and durations of Material 3.
- [Touch samples from the host](decisions/02-touch-samples-from-the-host.md): the release speed of a finger is computed from the touch samples of the operating system instead of the times when the JavaFX handlers run.

The measurements behind them:

- [Motion curves](measurements/motion-curves/README.md): the native transitions on iOS 27, Android 13, and Android 16. They were logged per frame, fitted, and compared with the curves of the controls.
- [Wheel fling](measurements/wheel-fling/README.md): flings of UIPickerView and NumberPicker, and the swipes that _WheelPicker_ received on the phones.
- [Keyboard timing](measurements/keyboard/README.md): how the software keyboard shows and hides on both platforms, and how pages and sheets move up with it.

The data has limits. Every touch was synthetic, from XCUITest on the iPhone and from `adb` on Android. These touches are smooth and lack the jitter of a real finger, so the numbers say nothing about how the controls feel. JavaFX ran at 60 Hz on the phones when the curves were compared, while UIKit animates at 120 Hz on the iPhone 14 Pro. On the iPhone, an exact curve therefore still looks less smooth than the native one.

Not measured at all:

- The predictive back gesture on Android, apart from a look at it on an emulator.
- When the iOS edge swipe completes or cancels. In the controls it completes when x + 0.15 s * v passes half the width.
- The bottom sheet of Compose.
- Every constant in `Motion` with a comment that says "not measured".

The raw captures are not in the repository. They consist of screen recordings, per-frame logs, and the small reference apps that played the native transitions. The files are large, and the iOS recordings show the UI of Apple, which can't be redistributed. The folders contain the numbers that were read from the captures.

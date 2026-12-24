# Keyboard timing

Pages and sheets move up together with the software keyboard of the system, so the controls need the timing of the keyboard. It was measured on both platforms:

- iOS 27: UIKit moves the keyboard on spring(0.267, 1.0) in both directions, read from the Core Animation objects. However, the notification that UIKit sends reports 0.383 s and the undocumented curve 7.
- Android 13 on the Galaxy S20: the keyboard inset moves over 285 ms on bezier(0.2, 0, 0, 1) in both directions, which is the curve in AOSP.
- Android 16 on another phone: the keyboard inset moves on spring(0.244, 1.0).

The host in `mobilefx-host` passes the overlap, duration, and curve of every keyboard animation as a `MobileFx.KeyboardOverlap`. The overlap is how far the keyboard covers the scene from the bottom edge. [`MobileRoot.setKeyboardOverlap`](../../../src/main/java/us/hebi/mobilefx/controls/MobileRoot.java) animates the overlap. The pages of a [`Shell`](../../../src/main/java/us/hebi/mobilefx/controls/Shell.java) and a plain `ScrollPane` in the content are padded by it.

On Android the animation uses the duration and curve that the host sent. On iOS it uses the measured spring `Motion.KEYBOARD`. The notification only provides the height and whether the duration is zero.

## How it was measured

On iOS the position of the keyboard came from the Core Animation objects that UIKit created for it, which are exact. The reported duration and curve came from `UIKeyboardWillChangeFrameNotification`. On Android the inset was logged per frame as the fraction of the insets animation times the height, in the same reference app as the motion curves. The delays were logged from the request to the first frame of the animation.

The devices were an iPhone 14 Pro with iOS 27.0.1 (a keyboard of 328 pt), a Samsung Galaxy S20 with Android 13 and One UI 5 at 120 Hz, and a phone with Android 16, all on 2026-10-11.

These numbers have limits:

- It was not measured whether the content on iOS now starts to move in the same frame as the keyboard.
- On Android the host sends the duration that the system gives the insets animation, but always with the curve from AOSP. If a phone moves the keyboard on a spring, like the one with Android 16, the duration matches and the shape does not.
- On the S20 the first show started 184 ms after the request, and later ones about 73 ms after it. The content starts to move with the animation of the system, so it has the same delay.

Not measured:

- Android without an insets callback. For that case the AOSP source uses 200 ms with linearOutSlowIn and fastOutLinearIn.
- The interactive dismissal on Android.
- The keyboards of other vendors.

## Files

- `keyboard-curves.tsv` has the measured keyboard motion per device, and what the iOS notification reports for it. Cells are blank where a model has no such parameter.
- `keyboard-delays.tsv` has the delays on the S20 from the request to the start of the animation. The 73 ms is a rounded reading.

## Constants in the code

The iOS host (`mobilefx_host.m` in `mobilefx-host`) maps the curve of the notification to a cubic bezier. Curve 7 becomes (0.38, 0.7, 0.125, 1). The documented ease-in-out, ease-in, ease-out, and linear curves become the standard control points of Core Animation. The controls do not use this bezier on iOS, because `Motion.KEYBOARD` is spring(0.267, 1.0).

The Android host (`FxActivity`) sends the duration of the animation with (0.2, 0, 0, 1). According to the comment there, this is SYNC_IME_INTERPOLATOR of InsetsController.

`Shell.applyKeyboard` pads the pages up to the keyboard. A page without a scroller keeps its height, and the platforms differ:

- iOS: the keyboard covers the end of the page, just like it covers the rows of a UIStackView on the iPhone 14 Pro.
- Android: the shell pans the frame up, like the S20 does for a window without a scroll container. If the keyboard stays up and the focus moves to another field, the pan runs on `Motion.STANDARD` over 250 ms. This value was not measured.

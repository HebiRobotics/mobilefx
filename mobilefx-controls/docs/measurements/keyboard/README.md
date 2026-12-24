# Keyboard timing

How the software keyboard shows and hides, and how pages and sheets move up with it.

On iOS 27 UIKit moves the keyboard on spring(0.267, 1.0) in both directions, read from the Core Animation objects. The notification it sends reports 0.383 s and the undocumented curve 7 instead. On the Galaxy S20 with Android 13 the keyboard inset moves over 285 ms on bezier(0.2, 0, 0, 1) in both directions, which is AOSP's curve. A phone with Android 16 uses spring(0.244, 1.0) instead.

The host in `mobilefx-host` passes the overlap, duration and curve of every keyboard move as a `MobileFx.KeyboardOverlap`. The overlap is how far the keyboard covers the scene from its bottom edge. [`MobileRoot.setKeyboardOverlap`](../../../src/main/java/us/hebi/mobilefx/controls/MobileRoot.java) animates that overlap, and the [`Shell`](../../../src/main/java/us/hebi/mobilefx/controls/Shell.java)'s pages and a plain `ScrollPane` in the content are padded by it. On Android the animation uses the duration and curve as sent. On iOS it uses the measured spring, `Motion.KEYBOARD`, and takes only the height and whether the duration is zero from the notification.

On iOS the keyboard's position came from the Core Animation objects UIKit created for it, which are exact. The notification's duration and curve came from `UIKeyboardWillChangeFrameNotification`. On Android the inset was logged per frame as the insets animation's fraction times its height, in the same reference app as the motion curves. The delays were logged from the request to the first frame of the animation. The devices were an iPhone 14 Pro with iOS 27.0.1 (a keyboard of 328 pt), a Samsung Galaxy S20 with Android 13 and One UI 5 at 120 Hz, and a phone with Android 16, all on 2026-10-11.

These numbers have limits. Whether the lift on iOS now starts in the same frame as the keyboard was not measured. On Android the host sends the duration that the system gives the insets animation, with AOSP's curve, whatever the vendor. On a phone whose keyboard runs a spring, like the one with Android 16, the duration is the system's but the shape is AOSP's. On the S20 the first show started 184 ms after the request, and later ones about 73 ms after it. The lift starts with the system's animation, so it has the same delay.

Not measured:

- Android without an insets callback (AOSP's source uses 200 ms linearOutSlowIn and fastOutLinearIn for that case).
- The interactive dismissal on Android.
- The keyboards of other vendors.

## Files

`keyboard-curves.tsv` has the measured keyboard motion per device and what the iOS notification reports for it. Cells are blank where a model has no such parameter. `keyboard-delays.tsv` has the S20's delays from the request to the start of the animation. The 73 ms is a rounded reading.

## Constants in the code

The iOS host (`mobilefx_host.m` in `mobilefx-host`) maps the notification's curve to a cubic bezier. Curve 7 becomes (0.38, 0.7, 0.125, 1), and the documented ease-in-out, ease-in, ease-out and linear become Core Animation's standard control points. The controls do not use that curve on iOS, since `Motion.KEYBOARD` is spring(0.267, 1.0). The Android host (`FxActivity`) sends the animation's duration with (0.2, 0, 0, 1), which its comment identifies as InsetsController's SYNC_IME_INTERPOLATOR.

`Shell.applyKeyboard` pads the pages up to the keyboard. A page without a scroller keeps its height. On iOS the keyboard covers its end, as it covers a UIStackView's rows on the iPhone 14 Pro. On Android the shell pans the frame up instead, as the S20 does for a window without a scroll container. When the keyboard stays up and the focus moves to another field, that pan runs on `Motion.STANDARD` over 250 ms, a value with no measurement behind it.

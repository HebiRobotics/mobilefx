# Springs, not interpolators

On iOS the controls move on springs. [`Spring`](../../src/main/java/us/hebi/mobilefx/controls/motion/Spring.java) is a damped spring with the parameters of `spring(response:dampingFraction:)` in SwiftUI, solved in closed form. [`SpringTransition`](../../src/main/java/us/hebi/mobilefx/controls/motion/SpringTransition.java) evaluates the spring in every pulse. A new target starts from the current position and velocity.

On Android the controls move like Material 3. Page transitions use the curves and durations of Material Components on ordinary JavaFX timelines. Sheets, switches, and menus use the springs of Compose by default, and `AndroidMotion.VIEWS` selects the older curves and durations instead. The constants for both platforms are in `Motion`, and `-mobile-motion` selects the platform.

The transitions in UIKit are springs, so springs fit them. The fits below come from transitions that were logged per frame on an iPhone 14 Pro with iOS 27:

- The push and pop of a page fit spring(0.24, 1.12) with an rms of 0.004 in progress.
- A sheet fits spring(0.344, 1.0) exactly (mass 3, stiffness 1000, critical damping).
- The switch knob fits spring(0.30, 1.0).

Two numbers describe each motion in the same terms that UIKit uses, and they hold for any distance.

The stronger reason is velocity. Much of the motion on a phone starts from a finger, such as a sheet released halfway through a drag, the page after an edge swipe, a list flung into its end, or a released swipe row. UIKit runs the same spring with the speed of the finger as the initial velocity:

- The fit of a released sheet needed an initial velocity of 12.1/s. The speed measured when the finger lifted was 14.2/s.
- After an edge swipe the page continues on spring(0.30, 0.85) with the speed of the finger.
- A fling into the end of a list overshoots by 0.033 s times the speed at the end, on spring(0.57, 1.0).

A JavaFX `Interpolator` maps the fraction of a fixed duration to progress and always starts at rest, so it cannot start with a velocity. When a running motion gets a new target, it either jumps or restarts from zero speed. This happens all the time on a phone, for example when the user taps while a sheet is still coming up, or when a finger catches a moving page.

## Alternatives

The alternatives were tried or measured. A cubic SPLINE with a duration fits a step from rest well: 418 ms for the push with a deviation of 0.001, 457 ms for the sheet with 0.014, and 362 ms for the switch with 0.010. However, these fits fail as soon as a motion starts with a velocity or gets a new target.

The controls used to have one set of Material-like curves for both platforms. Compared with UIKit, the progress was off by 0.17 for a push, 0.57 for the outgoing page of a pop, 0.20 for a sheet, and 0.14 for the switch. With springs the pages are within 0.023, and 0.02 of that comes from rounding the fitted 1.12 to 1.1. Sheets and the switch are within 0.008.

No animation or physics library is needed. The closed-form spring is one small class, and the library has no runtime dependency beyond JavaFX.

On Android the measurements point the other way. Material Components animates with named interpolators over fixed durations, which fit the transitions on the S20 with an rms of 0.001 to 0.01. This is why the page transitions and `AndroidMotion.VIEWS` use curves instead of springs. Where Android itself uses a spring, `Motion` has one too. One example is `STRETCH` for the stretch of EdgeEffect, with values from the AOSP source.

## Costs

- A spring has no fixed duration, so a transition runs until it is close enough to the target. The shell jumps running transitions to the end when it has to.
- A spring is solved once per pulse. JavaFX runs at 60 Hz on the 120 Hz screen of the iPhone, so an exact curve still looks less smooth than UIKit.
- Some springs in `Motion` are guesses, and their comments say "not measured".

The native progress tables, the fits, and the deviation of the controls before and after the change are in [measurements/motion-curves](../measurements/motion-curves/README.md).

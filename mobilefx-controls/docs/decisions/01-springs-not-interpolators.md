# Springs, not interpolators

On iOS the controls move on springs. [`Spring`](../../src/main/java/us/hebi/mobilefx/controls/motion/Spring.java) is a damped spring with the parameters of SwiftUI's `spring(response:dampingFraction:)`, solved in closed form, and [`SpringTransition`](../../src/main/java/us/hebi/mobilefx/controls/motion/SpringTransition.java) evaluates it in every pulse. A new target starts from the current position and velocity. On Android the controls use Material 3's curves and durations on ordinary JavaFX timelines. Both live in `Motion` and are chosen by `-mobile-motion`. Each platform keeps its own mechanism, so springs are not used everywhere.

UIKit's transitions are springs, and springs fit them. Logged per frame on an iPhone 14 Pro with iOS 27:

- The push and pop of a page fit spring(0.24, 1.12) with an rms of 0.004 in progress.
- A sheet fits spring(0.344, 1.0) exactly (mass 3, stiffness 1000, critical damping).
- The switch knob fits spring(0.30, 1.0).

Two numbers describe each motion in UIKit's own terms, and they hold for any distance.

The stronger reason is velocity. Much of the motion on a phone starts from a finger, such as a sheet released halfway through a drag, the page after an edge swipe, a list flung into its end, or a released swipe row. UIKit runs the same spring with the finger's speed as its initial velocity:

- The fit of a released sheet needed an initial velocity of 12.1/s, against 14.2/s measured when the finger lifted.
- After an edge swipe the page continues on spring(0.30, 0.85) from the finger's speed.
- A fling into the end of a list overshoots by 0.033 s times its speed at the end, on spring(0.57, 1.0).

A JavaFX `Interpolator` maps the fraction of a fixed duration to progress and always starts at rest. It cannot start with a velocity. When a running motion gets a new target, it either jumps or restarts from zero speed. On a phone that happens all the time, for example a tap while a sheet is still coming up, or a finger catching a moving page.

The alternatives were tried or measured. A cubic SPLINE with a duration fits a step from rest well: 418 ms for the push with a deviation of 0.001, 457 ms for the sheet with 0.014, 362 ms for the switch with 0.010. Those fits stay in the measurement data as a fallback, but they fail in exactly the cases above. The controls used to have one set of Material-like curves for both platforms. Against UIKit it was off by 0.17 in progress for a push, 0.57 for the outgoing page of a pop, 0.20 for a sheet and 0.14 for the switch. With springs the pages are within 0.023, and 0.02 of that comes from rounding the fitted 1.12 to 1.1. Sheets and the switch are within 0.008. No animation or physics library is needed. The closed-form spring is one small class, and the library has no runtime dependency beyond JavaFX.

On Android the same argument points the other way. Material Components animates with named interpolators over fixed durations, which fit the S20's transitions with an rms of 0.001 to 0.01, so springs would not match Android's transitions. Where Android itself uses a spring, as EdgeEffect's stretch does, `Motion` has one too (`STRETCH`, from AOSP's source).

Springs have costs. A spring has no fixed duration, so a transition runs until it is close enough to its target, and the shell jumps running transitions to their end when it has to. It is solved per pulse, and JavaFX runs at 60 Hz on the iPhone's 120 Hz screen, so an exact curve still looks less smooth than UIKit. Some springs in `Motion` are guesses, and their comments say "not measured".

The native progress tables, the fits, and the deviation of our curves before and after are in [measurements/motion-curves](../measurements/motion-curves/README.md).

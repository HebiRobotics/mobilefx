package us.hebi.mobilefx.controls;

/**
 * Arithmetic that is shared by several controls
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class Numbers {

    /** Returns the value at the given fraction between the two values. The fraction is not clamped. */
    static double lerp(double from, double to, double fraction) {
        return from + (to - from) * fraction;
    }

    /** Limits the value to the range. Returns min if min is larger than max, where Math.clamp would throw. */
    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private Numbers() {
    }

}

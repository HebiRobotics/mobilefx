package us.hebi.mobilefx.controls;

/**
 * Arithmetic that several controls do the same way
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
final class Numbers {

    /** the value a fraction of the way from one to the other, unclamped */
    static double lerp(double from, double to, double fraction) {
        return from + (to - from) * fraction;
    }

    /** the value kept within min and max, min when they cross, where Math.clamp would throw */
    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private Numbers() {
    }

}

package us.hebi.mobile.ui.controls.motion;

/**
 * Lets the tests outside this package step a SpringTransition to a fraction
 */
public final class SpringTransitions {

    public static void interpolate(SpringTransition transition, double fraction) {
        transition.interpolate(fraction);
    }

    private SpringTransitions() {
    }

}

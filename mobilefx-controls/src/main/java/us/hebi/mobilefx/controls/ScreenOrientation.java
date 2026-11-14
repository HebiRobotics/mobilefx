package us.hebi.mobilefx.controls;

/**
 * The orientations a page keeps the phone to, see {@link Page#orientationLockProperty()}; mobilefx-host maps it to the
 * phone's lock.
 */
public enum ScreenOrientation {
    /**
     * As the phone is held, within the orientations the app declares
     */
    ANY,
    PORTRAIT,
    LANDSCAPE,
    /**
     * Every orientation as the phone is held, upside down too
     */
    ALL
}

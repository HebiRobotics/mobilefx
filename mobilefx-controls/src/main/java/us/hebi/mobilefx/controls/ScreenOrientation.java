package us.hebi.mobilefx.controls;

import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The orientations a page keeps the phone to, see {@link Page#orientationLockProperty()}; mobilefx-host maps it to the
 * phone's lock.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public enum ScreenOrientation {
    /**
     * As the phone is held, within the orientations the app declares
     */
    ANY,
    PORTRAIT,
    /**
     * Left or right as the phone is held
     */
    LANDSCAPE,
    /**
     * The phone turned a quarter to the left, its top edge at the left
     */
    LANDSCAPE_LEFT,
    /**
     * Every orientation as the phone is held, upside down too
     */
    ALL
}

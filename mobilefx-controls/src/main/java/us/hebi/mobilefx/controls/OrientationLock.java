package us.hebi.mobilefx.controls;

import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

/**
 * The orientations that the phone can rotate to while a page shows, see {@link Page#orientationLockProperty()}.
 * mobilefx-host applies them to the phone.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
@Reachable(condition = MobileFxml.class, memberAccess = MemberAccess.ALL_DECLARED_METHODS)
public enum OrientationLock {
    /**
     * Any orientation that the app declares, depending on how the phone is held
     */
    ANY,
    PORTRAIT,
    /**
     * Both landscape sides, depending on how the phone is held
     */
    LANDSCAPE,
    /**
     * Landscape with the phone turned a quarter to the left, so the top edge of the phone is at the left
     */
    LANDSCAPE_LEFT,
    /**
     * Every orientation including upside down, depending on how the phone is held
     */
    ALL
}

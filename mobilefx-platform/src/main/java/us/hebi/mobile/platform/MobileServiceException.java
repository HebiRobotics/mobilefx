package us.hebi.mobile.platform;

/**
 * Why a service could not do what was asked, for what the app cannot rule out before the call
 *
 * @author Florian Enner
 * @since 02 Dec 2026
 */
public class MobileServiceException extends RuntimeException {

    public enum Reason {
        /** the permission is not granted, checkPermission() says whether a request still asks */
        NOT_PERMITTED,
        /** the user switched it off in the system's settings, isEnabled() is false */
        DISABLED,
        /** this phone, OS version or the desktop does not have it, isAvailable() is false */
        UNAVAILABLE,
        /** the system tried and did not succeed, the message is the system's and only for a log */
        FAILED
    }

    public MobileServiceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public MobileServiceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    private final Reason reason;

}

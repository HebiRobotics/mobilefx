package us.hebi.mobile.platform;

/**
 * Why a service could not do what was asked, for failures the app cannot rule out before the call
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileServiceException extends RuntimeException {

    public enum Reason {
        /** the permission is not granted. checkPermission() tells whether a request still asks */
        NOT_PERMITTED,
        /** the user switched it off in the system's settings, so isEnabled() is false */
        DISABLED,
        /** this phone, OS version, or the desktop does not have it, so isAvailable() is false */
        UNAVAILABLE,
        /** the system tried and did not succeed. The message is the system's and only for a log */
        FAILED
    }

    /** A failure for the reason, with a message for a log */
    public MobileServiceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** A failure for the reason, caused by another exception */
    public MobileServiceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    /** Why the service did not do what was asked */
    public Reason getReason() {
        return reason;
    }

    private final Reason reason;
    private static final long serialVersionUID = 1L;

}

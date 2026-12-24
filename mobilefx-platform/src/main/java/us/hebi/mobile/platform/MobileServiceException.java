package us.hebi.mobile.platform;

/**
 * Reports why a service could not do what was asked, for failures that the app cannot rule out before the call
 *
 * @author Florian Enner
 * @since 2 Dec 2026
 */
public class MobileServiceException extends RuntimeException {

    public enum Reason {
        /** The permission is not granted. checkPermission() tells whether a request would still ask the user. */
        NOT_PERMITTED,
        /** the user turned it off in the system settings, so isEnabled() is false */
        DISABLED,
        /** this phone, this OS version, or the desktop does not have it, so isAvailable() is false */
        UNAVAILABLE,
        /** The system tried and failed. The message comes from the system and is only meant for a log. */
        FAILED
    }

    /** Creates an exception with a message for a log */
    public MobileServiceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** Creates an exception that was caused by another one */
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

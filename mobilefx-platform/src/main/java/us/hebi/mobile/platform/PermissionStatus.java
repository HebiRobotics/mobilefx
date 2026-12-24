package us.hebi.mobile.platform;

/**
 * The result of checking or requesting a permission
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public enum PermissionStatus {
    GRANTED,
    /** not granted, but a request asks the user */
    DENIED,
    /**
     * Not granted, and a request no longer asks the user. Only the page of the app in the system settings can change
     * it.
     */
    BLOCKED;

    /** Whether the app has the permission */
    public boolean isGranted() {
        return this == GRANTED;
    }

}

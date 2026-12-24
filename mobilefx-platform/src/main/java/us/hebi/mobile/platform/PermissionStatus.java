package us.hebi.mobile.platform;

/**
 * The results of the permission checks and requests
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public enum PermissionStatus {
    GRANTED,
    /** not granted, a request asks the user */
    DENIED,
    /** not granted, and no question shows any more. Only the app's page in the settings can change it */
    BLOCKED;

    /** Whether the app has the permission */
    public boolean isGranted() {
        return this == GRANTED;
    }

}

package us.hebi.mobile.platform;

/**
 * What the permission checks and requests answer
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public enum PermissionStatus {
    GRANTED,
    /** not granted, a request asks the user */
    DENIED,
    /** not granted and no question shows any more, only the app's page of the settings changes it */
    BLOCKED
}

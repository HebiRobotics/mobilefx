package us.hebi.mobilefx.web;

/**
 * What a page can ask for in a WebPermissionEvent
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public enum WebPermission {

    /** The camera for getUserMedia */
    CAMERA,

    /** The microphone for getUserMedia */
    MICROPHONE,

    /**
     * The location for navigator.geolocation. This is only requested on Android, because WebKit asks the user on iOS.
     */
    LOCATION

}

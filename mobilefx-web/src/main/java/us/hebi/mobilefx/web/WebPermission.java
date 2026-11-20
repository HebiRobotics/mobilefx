package us.hebi.mobilefx.web;

/**
 * WebPermission: what a page asks for in a WebPermissionEvent. Not in JavaFX
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public enum WebPermission {

    /** The camera for getUserMedia */
    CAMERA,

    /** The microphone for getUserMedia */
    MICROPHONE,

    /** The location for navigator.geolocation, never asked on iOS, where WebKit asks the user itself */
    LOCATION

}

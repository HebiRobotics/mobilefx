package us.hebi.mobilefx.media;

/**
 * MediaException: why a Media or MediaPlayer failed, after JavaFX's MediaException. Departure from JavaFX: the
 * types are cut to the six that AVPlayer and media3 ExoPlayer tell apart, and every one is fatal to the player.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaException extends RuntimeException {

    /** The kind of failure, in the order of the natives' codes */
    public enum Type {
        UNKNOWN,
        /** Not found, not reachable or not allowed, e.g. cleartext http */
        MEDIA_INACCESSIBLE,
        /** A container or codec the platform does not play */
        MEDIA_UNSUPPORTED,
        /** Unreadable content of a known format */
        MEDIA_CORRUPTED,
        /** Any other failure while playing */
        PLAYBACK_ERROR,
        /** No media player on the desktop */
        OPERATION_UNSUPPORTED
    }

    MediaException(Type type, String message) {
        this(type, message, null);
    }

    MediaException(Type type, String message, Throwable cause) {
        super(message, cause);
        this.type = type;
    }

    public Type getType() {
        return type;
    }

    @Override
    public String toString() {
        return "MediaException: " + type + " : " + getMessage();
    }

    // the type of a native's code, UNKNOWN for one out of range
    static Type type(int code) {
        Type[] types = Type.values();
        return code >= 0 && code < types.length ? types[code] : Type.UNKNOWN;
    }

    private final Type type;

}

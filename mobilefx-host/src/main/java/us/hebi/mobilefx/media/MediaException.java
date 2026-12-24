package us.hebi.mobilefx.media;

/**
 * Describes why a MediaPlayer failed. The types are the failures that AVPlayer and media3 ExoPlayer can tell apart.
 * Every failure is fatal to the player.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class MediaException extends RuntimeException {

    /** The kind of failure */
    public enum Type {
        UNKNOWN,
        /** Not found, not reachable, or not allowed, e.g., cleartext http */
        MEDIA_INACCESSIBLE,
        /** A container or codec that the platform can't play */
        MEDIA_UNSUPPORTED,
        /** Unreadable content of a known format */
        MEDIA_CORRUPTED,
        /** Any other failure while playing */
        PLAYBACK_ERROR,
        /** There is no media player on the desktop */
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

    // the type of a native code, UNKNOWN if the code is out of range
    static Type toType(int code) {
        Type[] types = Type.values();
        return code >= 0 && code < types.length ? types[code] : Type.UNKNOWN;
    }

    private final Type type;

}

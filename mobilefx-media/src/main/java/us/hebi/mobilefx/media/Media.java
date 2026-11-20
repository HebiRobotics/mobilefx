package us.hebi.mobilefx.media;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.util.Duration;

/**
 * Media as AVPlayerItem's asset and media3's MediaItem: a source of audio or video, after JavaFX's Media. The source
 * is a URI with a scheme: file: (Path.toUri()), http: or https: for progressive files and HLS, or a classpath resource
 * as JavaFX's idiom getClass().getResource("clip.mp4").toExternalForm(), which a MediaPlayer copies into the cache
 * directory once. Android recognizes HLS by an .m3u8 path, and both systems block cleartext http by default. The
 * metadata arrives when a MediaPlayer of it becomes ready, also before it plays. Departures from JavaFX: no tracks,
 * metadata map, markers or onError.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class Media {

    /** @throws IllegalArgumentException for null, a malformed URI or one without a scheme, such as a plain file path */
    public Media(String source) {
        this.source = MediaSources.check(source);
    }

    public String getSource() {
        return source;
    }

    public Duration getDuration() {
        return duration.get();
    }

    /** UNKNOWN until a player is ready, INDEFINITE for a live stream */
    public ReadOnlyObjectProperty<Duration> durationProperty() {
        return duration.getReadOnlyProperty();
    }

    public int getWidth() {
        return width.get();
    }

    /** The display width in pixels with rotation and pixel aspect applied, 0 until known and for audio */
    public ReadOnlyIntegerProperty widthProperty() {
        return width.getReadOnlyProperty();
    }

    public int getHeight() {
        return height.get();
    }

    /** The display height in pixels with rotation and pixel aspect applied, 0 until known and for audio */
    public ReadOnlyIntegerProperty heightProperty() {
        return height.getReadOnlyProperty();
    }

    public MediaException getError() {
        return error.get();
    }

    /** The error of the player that failed on it, null for none */
    public ReadOnlyObjectProperty<MediaException> errorProperty() {
        return error.getReadOnlyProperty();
    }

    void ready(Duration duration) {
        this.duration.set(duration);
    }

    void videoSize(int width, int height) {
        this.width.set(width);
        this.height.set(height);
    }

    void failed(MediaException error) {
        this.error.set(error);
    }

    private final String source;
    private final ReadOnlyObjectWrapper<Duration> duration = new ReadOnlyObjectWrapper<>(this, "duration", Duration.UNKNOWN);
    private final ReadOnlyIntegerWrapper width = new ReadOnlyIntegerWrapper(this, "width");
    private final ReadOnlyIntegerWrapper height = new ReadOnlyIntegerWrapper(this, "height");
    private final ReadOnlyObjectWrapper<MediaException> error = new ReadOnlyObjectWrapper<>(this, "error");

}

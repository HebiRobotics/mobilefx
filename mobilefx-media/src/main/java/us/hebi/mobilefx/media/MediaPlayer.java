package us.hebi.mobilefx.media;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.util.Duration;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.ObjectHandle;
import org.graalvm.nativeimage.Platform.ANDROID;
import org.graalvm.nativeimage.Platform.IOS;
import org.graalvm.nativeimage.Platforms;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.function.CFunction;
import org.graalvm.nativeimage.c.type.CCharPointer;
import org.graalvm.nativeimage.c.type.CTypeConversion;
import us.hebi.mobile.platform.MobileNatives;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobile.platform.MobilePlatform.AppState;
import us.hebi.mobile.platform.internal.NativeHandles;
import us.hebi.mobilefx.host.MobileFx;

import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

/**
 * MediaPlayer as AVPlayer and media3 ExoPlayer: plays audio or video from a source. The source is a URI with a scheme:
 * file: (Path.toUri()), http: or https: for progressive files and HLS, or a classpath resource's URL from
 * getClass().getResource("clip.mp4").toExternalForm(). Android recognizes HLS by an .m3u8 path, and both systems block
 * cleartext http by default. Use it from the FX thread only, other threads get an IllegalStateException. The
 * constructor prepares the media at once, paused, and copies a classpath source into the cache directory first. A
 * play() before the media is ready starts it once ready. Ready, playing and buffering follow the platform's player
 * rather than the calls, so a pause by the system (audio focus, a call, headphones unplugged) ends playing.
 * The player pauses when the app goes to the background, and at the end unless looping, where play() starts over. A
 * player stays open until close(). On the desktop it plays nothing and fails with OPERATION_UNSUPPORTED right after
 * construction.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class MediaPlayer implements AutoCloseable {

    /**
     * @throws IllegalArgumentException for null, a malformed URI or one without a scheme, such as a plain file path
     * @throws MediaException MEDIA_INACCESSIBLE when a classpath source cannot be copied
     */
    public MediaPlayer(String source) {
        this(source, Map.of());
    }

    /**
     * With HTTP request headers, such as a token for a protected stream, sent with every http and https request of the
     * media, HLS playlists and segments included. File and classpath sources ignore them
     *
     * @throws IllegalArgumentException for a source as above, null names or values, names that are not HTTP tokens, or
     *                                  values with a CR, LF or NUL
     * @throws NullPointerException for null headers
     * @throws MediaException MEDIA_INACCESSIBLE when a classpath source cannot be copied
     */
    public MediaPlayer(String source, Map<String, String> headers) {
        checkThread();
        MediaSources.check(source);
        this.headers = MediaSources.checkHeaders(headers);
        String url = toUrl(source);
        this.source = source;
        ObjectHandle player = PLAYERS.create(this);
        try (var url0 = MobileNatives.toCString(url);
             var headers0 = MobileNatives.toCString(MediaSources.headerLines(this.headers))) {
            id = create0(player, url0.get(), headers0.get());
        }
        if (id == 0) {
            PLAYERS.destroy(player);
            Platform.runLater(() -> failed(MediaException.Type.OPERATION_UNSUPPORTED.ordinal(), "no media player on the desktop"));
        }
    }

    public String getSource() {
        return source;
    }

    /** The request headers as given, unmodifiable */
    public Map<String, String> getHeaders() {
        return headers;
    }

    /** Plays from the current time, from the start once the media ended without looping */
    public void play() {
        checkThread();
        if (!usable()) {
            return;
        }
        if (ended) {
            ended = false;
            seekTo(0);
        }
        play0(id);
    }

    public void pause() {
        checkThread();
        if (!usable()) {
            return;
        }
        pause0(id);
    }

    /**
     * Seeks exactly to the time clamped to the media's duration, which currentTime shows at once. Nothing for null,
     * UNKNOWN or a live stream
     */
    public void seek(Duration time) {
        checkThread();
        if (!usable() || time == null || time.isUnknown() || getDuration().isIndefinite()) {
            return;
        }
        double millis = time.toMillis();
        Duration duration = getDuration();
        if (!duration.isUnknown()) {
            millis = Math.min(millis, duration.toMillis());
        } else if (time.isIndefinite()) {
            return;
        }
        ended = false;
        seekTo(Math.max(0, millis));
    }

    /** Stops and frees the native player, later calls and events do nothing. Idempotent */
    @Override
    public void close() {
        checkThread();
        if (closed) {
            return;
        }
        closed = true;
        rested();
        if (id != 0) {
            close0(id);
        }
        updateState();
    }

    /** Whether close() ran */
    public boolean isClosed() {
        return closed;
    }

    public double getRate() {
        return rate.get();
    }

    public void setRate(double value) {
        rate.set(value);
    }

    /** The playback speed, at most 8. NaN and values not above zero are ignored */
    public DoubleProperty rateProperty() {
        return rate;
    }

    public double getVolume() {
        return volume.get();
    }

    public void setVolume(double value) {
        volume.set(value);
    }

    /** The volume from 0 to 1, clamped, relative to the system's */
    public DoubleProperty volumeProperty() {
        return volume;
    }

    public boolean isMuted() {
        return muted.get();
    }

    public void setMuted(boolean value) {
        muted.set(value);
    }

    /** Silent without changing the volume */
    public BooleanProperty mutedProperty() {
        return muted;
    }

    public boolean isLooping() {
        return looping.get();
    }

    public void setLooping(boolean value) {
        looping.set(value);
    }

    /** Starts over at the end instead of pausing there */
    public BooleanProperty loopingProperty() {
        return looping;
    }

    public boolean isMixWithOthers() {
        return mixWithOthers.get();
    }

    public void setMixWithOthers(boolean value) {
        mixWithOthers.set(value);
    }

    /** Plays without taking the audio from other apps */
    public BooleanProperty mixWithOthersProperty() {
        return mixWithOthers;
    }

    public boolean isReady() {
        return ready.get();
    }

    /** The duration and size are known and seek works, false again after an error or close() */
    public ReadOnlyBooleanProperty readyProperty() {
        return ready.getReadOnlyProperty();
    }

    public boolean isPlaying() {
        return playing.get();
    }

    /** The time advances, which a pause by the system ends as well */
    public ReadOnlyBooleanProperty playingProperty() {
        return playing.getReadOnlyProperty();
    }

    public boolean isBuffering() {
        return buffering.get();
    }

    /** Wants to play and waits for data, also before ready */
    public ReadOnlyBooleanProperty bufferingProperty() {
        return buffering.getReadOnlyProperty();
    }

    public Duration getDuration() {
        return duration.get();
    }

    /** UNKNOWN until ready, INDEFINITE for a live stream */
    public ReadOnlyObjectProperty<Duration> durationProperty() {
        return duration.getReadOnlyProperty();
    }

    public int getVideoWidth() {
        return videoWidth.get();
    }

    /** The display width in pixels with rotation and pixel aspect applied, 0 until known and for audio */
    public ReadOnlyIntegerProperty videoWidthProperty() {
        return videoWidth.getReadOnlyProperty();
    }

    public int getVideoHeight() {
        return videoHeight.get();
    }

    /** The display height in pixels with rotation and pixel aspect applied, 0 until known and for audio */
    public ReadOnlyIntegerProperty videoHeightProperty() {
        return videoHeight.getReadOnlyProperty();
    }

    public Duration getCurrentTime() {
        return currentTime.get();
    }

    /** The position the platform's player last reported, every 100 ms while playing and after a seek */
    public ReadOnlyObjectProperty<Duration> currentTimeProperty() {
        return currentTime.getReadOnlyProperty();
    }

    public Duration getBufferedTime() {
        return bufferedTime.get();
    }

    /** How far the media is buffered */
    public ReadOnlyObjectProperty<Duration> bufferedTimeProperty() {
        return bufferedTime.getReadOnlyProperty();
    }

    public MediaException getError() {
        return error.get();
    }

    /** The error that stopped the player for good, null for none */
    public ReadOnlyObjectProperty<MediaException> errorProperty() {
        return error.getReadOnlyProperty();
    }

    public Runnable getOnEndOfMedia() {
        return onEndOfMedia.get();
    }

    public void setOnEndOfMedia(Runnable value) {
        onEndOfMedia.set(value);
    }

    /** At every end, also while looping */
    public ObjectProperty<Runnable> onEndOfMediaProperty() {
        return onEndOfMedia;
    }

    // with the id of a native player, a made up one in tests
    MediaPlayer(String source, int id) {
        this.source = source;
        this.headers = Map.of();
        this.id = id;
    }

    int getId() {
        return id;
    }

    void ready(long durationMs) {
        if (closed || prepared) {
            return;
        }
        prepared = true;
        duration.set(durationMs == -2 ? Duration.INDEFINITE : durationMs < 0 ? Duration.UNKNOWN : Duration.millis(durationMs));
        updateState();
    }

    void videoSize(int width, int height) {
        if (!closed) {
            videoWidth.set(width);
            videoHeight.set(height);
        }
    }

    void stateChanged(int state) {
        if (closed) {
            return;
        }
        if (state != 0) {
            if (this.state == 0) {
                active = true;
                MobileFx.appStateProperty().addListener(background);
            }
        } else if (this.state != 0) {
            rested();
        }
        this.state = state;
        updateState();
    }

    void timeChanged(long positionMs) {
        if (!closed) {
            currentTime.set(Duration.millis(positionMs));
        }
    }

    void bufferChanged(long bufferedMs) {
        if (!closed) {
            bufferedTime.set(Duration.millis(bufferedMs));
        }
    }

    void ended() {
        if (closed) {
            return;
        }
        ended = !isLooping();
        run(onEndOfMedia.get());
    }

    void failed(int type, String message) {
        if (closed || error.get() != null) {
            return;
        }
        error.set(new MediaException(MediaException.type(type), message));
        rested();
        updateState();
    }

    static double nativeVolume(double volume, boolean muted) {
        return muted || !(volume > 0) ? 0 : Math.min(volume, 1);
    }

    static boolean sendsRate(double rate) {
        return rate > 0;
    }

    static void checkThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("Not on FX application thread; currentThread = " + Thread.currentThread().getName());
        }
    }

    private boolean usable() {
        return !closed && error.get() == null && id != 0;
    }

    private void seekTo(double millis) {
        currentTime.set(Duration.millis(millis));
        seek0(id, Math.round(millis));
    }

    // the player no longer makes sound, so it need not pause in the background
    private void rested() {
        if (active) {
            active = false;
            MobileFx.appStateProperty().removeListener(background);
        }
    }

    private void updateState() {
        boolean live = !closed && error.get() == null;
        ready.set(live && prepared);
        playing.set(live && state == 1);
        buffering.set(live && state == 2);
    }

    private void sendVolume() {
        checkThread();
        if (usable()) {
            setVolume0(id, nativeVolume(getVolume(), isMuted()));
        }
    }

    private static void run(Runnable handler) {
        if (handler != null) {
            handler.run();
        }
    }

    private static String toUrl(String source) {
        try {
            return MediaSources.toUrl(source, MobilePlatform.getCacheDirectory());
        } catch (IOException e) {
            throw new MediaException(MediaException.Type.MEDIA_INACCESSIBLE, "cannot copy " + source + ": " + e.getMessage(), e);
        }
    }

    private final String source;
    private final Map<String, String> headers;
    private final int id;
    private boolean closed;
    // whether the native reported ready
    private boolean prepared;
    private boolean ended;
    // the native's 0 resting, 1 playing, 2 waiting
    private int state;
    // whether it listens to the app state, from leaving rest until it rests again
    private boolean active;
    // the one MediaView that shows it, as ExoPlayer has one video surface
    MediaView view;
    private final ChangeListener<AppState> background = (obs, old, appState) -> {
        if (appState == AppState.BACKGROUND) {
            pause();
        }
    };

    private final DoubleProperty rate = new SimpleDoubleProperty(this, "rate", 1) {
        @Override
        protected void invalidated() {
            checkThread();
            if (usable() && sendsRate(get())) {
                setRate0(id, Math.min(get(), MAX_RATE));
            }
        }
    };
    private final DoubleProperty volume = new SimpleDoubleProperty(this, "volume", 1) {
        @Override
        protected void invalidated() {
            sendVolume();
        }
    };
    private final BooleanProperty muted = new SimpleBooleanProperty(this, "muted") {
        @Override
        protected void invalidated() {
            sendVolume();
        }
    };
    private final BooleanProperty looping = new SimpleBooleanProperty(this, "looping") {
        @Override
        protected void invalidated() {
            checkThread();
            if (usable()) {
                setLooping0(id, get() ? 1 : 0);
            }
        }
    };
    private final BooleanProperty mixWithOthers = new SimpleBooleanProperty(this, "mixWithOthers") {
        @Override
        protected void invalidated() {
            checkThread();
            if (usable()) {
                setMixWithOthers0(id, get() ? 1 : 0);
            }
        }
    };
    private final ReadOnlyBooleanWrapper ready = new ReadOnlyBooleanWrapper(this, "ready");
    private final ReadOnlyBooleanWrapper playing = new ReadOnlyBooleanWrapper(this, "playing");
    private final ReadOnlyBooleanWrapper buffering = new ReadOnlyBooleanWrapper(this, "buffering");
    private final ReadOnlyObjectWrapper<Duration> duration = new ReadOnlyObjectWrapper<>(this, "duration", Duration.UNKNOWN);
    private final ReadOnlyIntegerWrapper videoWidth = new ReadOnlyIntegerWrapper(this, "videoWidth");
    private final ReadOnlyIntegerWrapper videoHeight = new ReadOnlyIntegerWrapper(this, "videoHeight");
    private final ReadOnlyObjectWrapper<Duration> currentTime = new ReadOnlyObjectWrapper<>(this, "currentTime", Duration.ZERO);
    private final ReadOnlyObjectWrapper<Duration> bufferedTime = new ReadOnlyObjectWrapper<>(this, "bufferedTime", Duration.ZERO);
    private final ReadOnlyObjectWrapper<MediaException> error = new ReadOnlyObjectWrapper<>(this, "error");
    private final ObjectProperty<Runnable> onEndOfMedia = new SimpleObjectProperty<>(this, "onEndOfMedia");

    // the highest rate the players are asked for
    private static final double MAX_RATE = 8;
    private static final NativeHandles<MediaPlayer> PLAYERS = new NativeHandles<>("media player");

    // ================== UPCALLS ==================

    // On the OS's main thread, which is the FX thread on iOS
    private static void onFx(ObjectHandle handle, Consumer<MediaPlayer> event) {
        MediaPlayer player = PLAYERS.get(handle);
        onFx(() -> {
            if (!player.isClosed()) {
                event.accept(player);
            }
        });
    }

    static void onFx(Runnable deliver) {
        if (Platform.isFxApplicationThread()) {
            try {
                deliver.run();
            } catch (Throwable e) {
                Thread thread = Thread.currentThread();
                thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
            }
        } else {
            Platform.runLater(deliver);
        }
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_ready")
    static void onPlayerReady(IsolateThread thread, ObjectHandle handle, long durationMs) {
        onFx(handle, player -> player.ready(durationMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_video_size")
    static void onPlayerVideoSize(IsolateThread thread, ObjectHandle handle, int width, int height) {
        onFx(handle, player -> player.videoSize(width, height));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_state")
    static void onPlayerState(IsolateThread thread, ObjectHandle handle, int state) {
        onFx(handle, player -> player.stateChanged(state));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_time")
    static void onPlayerTime(IsolateThread thread, ObjectHandle handle, long positionMs) {
        onFx(handle, player -> player.timeChanged(positionMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_buffer")
    static void onPlayerBuffer(IsolateThread thread, ObjectHandle handle, long bufferedMs) {
        onFx(handle, player -> player.bufferChanged(bufferedMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_end")
    static void onPlayerEnd(IsolateThread thread, ObjectHandle handle) {
        onFx(handle, MediaPlayer::ended);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_error")
    static void onPlayerError(IsolateThread thread, ObjectHandle handle, int type, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        onFx(handle, player -> player.failed(type, message0));
    }

    // the native close's last step
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_unregister")
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        PLAYERS.destroy(handle);
    }

    // ================== NATIVE SECTION ==================

    // the id of a new player that passes the handle to its upcalls, 0 on the desktop. The headers are "Name: value"
    // lines, empty for none
    private static int create0(ObjectHandle handle, CCharPointer url, CCharPointer headers) {
        MobileNatives.missing();
        return 0;
    }

    private static void play0(int id) {
        MobileNatives.missing();
    }

    private static void pause0(int id) {
        MobileNatives.missing();
    }

    private static void seek0(int id, long positionMs) {
        MobileNatives.missing();
    }

    private static void setRate0(int id, double rate) {
        MobileNatives.missing();
    }

    private static void setVolume0(int id, double volume) {
        MobileNatives.missing();
    }

    private static void setLooping0(int id, int looping) {
        MobileNatives.missing();
    }

    private static void setMixWithOthers0(int id, int mix) {
        MobileNatives.missing();
    }

    private static void close0(int id) {
        MobileNatives.missing();
    }

}

// see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(MediaPlayer.class)
final class MediaPlayerSubstitutions {

    @Substitute
    @CFunction("mobilefx_media_player_create")
    private static native int create0(ObjectHandle handle, CCharPointer url, CCharPointer headers);

    @Substitute
    @CFunction("mobilefx_media_player_play")
    private static native void play0(int id);

    @Substitute
    @CFunction("mobilefx_media_player_pause")
    private static native void pause0(int id);

    @Substitute
    @CFunction("mobilefx_media_player_seek")
    private static native void seek0(int id, long positionMs);

    @Substitute
    @CFunction("mobilefx_media_player_set_rate")
    private static native void setRate0(int id, double rate);

    @Substitute
    @CFunction("mobilefx_media_player_set_volume")
    private static native void setVolume0(int id, double volume);

    @Substitute
    @CFunction("mobilefx_media_player_set_looping")
    private static native void setLooping0(int id, int looping);

    @Substitute
    @CFunction("mobilefx_media_player_set_mix_with_others")
    private static native void setMixWithOthers0(int id, int mix);

    @Substitute
    @CFunction("mobilefx_media_player_close")
    private static native void close0(int id);

}

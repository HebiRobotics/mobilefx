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
import us.hebi.mobilefx.host.internal.FxThread;

import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

import static us.hebi.mobilefx.host.internal.FxThread.checkThread;

/**
 * Plays audio or video from a source, with AVPlayer on iOS and media3 ExoPlayer on Android. The constructor starts to
 * prepare the media without playing it. If play() is called before the media is ready, it starts to play once it is
 * ready.
 * <p>
 * The source is a URI with a scheme:
 * <ul>
 * <li>file: for local files, such as from Path.toUri()
 * <li>http: or https: for progressive files and HLS. Android recognizes HLS by a path that ends in .m3u8, and both
 * systems block cleartext http by default
 * <li>the URL of a classpath resource from getClass().getResource("clip.mp4").toExternalForm(). The constructor
 * copies the resource into the cache directory first
 * </ul>
 * <p>
 * The properties ready, playing, and buffering show the state of the native player. For example, playing turns false if
 * the system pauses the player because of the audio focus, a call, or unplugged headphones. The player also pauses when
 * the app goes to the background, and at the end of the media unless it is looping. Calling play() at the end starts
 * over.
 * <p>
 * Use the player only on the FX thread, because other threads get an IllegalStateException. A player stays open until
 * close(). On the desktop it plays nothing and fails with OPERATION_UNSUPPORTED right after it was created.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class MediaPlayer implements AutoCloseable {

    /**
     * @throws IllegalArgumentException for null, a malformed URI, or a URI without a scheme, such as a plain file path
     * @throws MediaException MEDIA_INACCESSIBLE if a classpath source cannot be copied
     */
    public MediaPlayer(String source) {
        this(source, Map.of());
    }

    /**
     * Creates a player that sends HTTP headers with every http and https request of the media, such as a token for a
     * protected stream. This includes the playlists and segments of HLS. File and classpath sources ignore the headers.
     *
     * @throws IllegalArgumentException for null, a malformed URI, or a URI without a scheme, and for headers with null
     *                                  names or values, names that are not HTTP tokens, or values with a CR, LF, or NUL
     * @throws NullPointerException for null headers
     * @throws MediaException MEDIA_INACCESSIBLE if a classpath source cannot be copied
     */
    public MediaPlayer(String source, Map<String, String> headers) {
        checkThread();
        MediaSources.checkSource(source);
        this.headers = MediaSources.checkHeaders(headers);
        String url = toUrl(source);
        this.source = source;
        ObjectHandle player = PLAYERS.create(this);
        try (var url0 = MobileNatives.toCString(url);
             var headers0 = MobileNatives.toCString(MediaSources.formatHeaders(this.headers))) {
            id = create0(player, url0.get(), headers0.get());
        }
        if (id == 0) {
            PLAYERS.destroy(player);
            Platform.runLater(() -> handleFailed(MediaException.Type.OPERATION_UNSUPPORTED.ordinal(), "no media player on the desktop"));
        }
    }

    public String getSource() {
        return source;
    }

    /** The request headers as given, unmodifiable */
    public Map<String, String> getHeaders() {
        return headers;
    }

    /** Plays from the current time, or from the start if the media has ended */
    public void play() {
        checkThread();
        if (!isUsable()) {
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
        if (!isUsable()) {
            return;
        }
        pause0(id);
    }

    /**
     * Seeks to the exact time, clamped to the duration of the media. currentTime shows the new time right away. Does
     * nothing for null, UNKNOWN, or a live stream.
     */
    public void seek(Duration time) {
        checkThread();
        if (!isUsable() || time == null || time.isUnknown() || getDuration().isIndefinite()) {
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

    /** Stops and frees the native player. Later calls and events do nothing, including more calls to close(). */
    @Override
    public void close() {
        checkThread();
        if (closed) {
            return;
        }
        closed = true;
        removeBackgroundListener();
        if (id != 0) {
            close0(id);
        }
        updateState();
    }

    /** Whether the player has been closed */
    public boolean isClosed() {
        return closed;
    }

    public double getRate() {
        return rate.get();
    }

    public void setRate(double value) {
        rate.set(value);
    }

    /** The playback speed. The player uses at most 8, and it ignores NaN and values of zero or less. */
    public DoubleProperty rateProperty() {
        return rate;
    }

    public double getVolume() {
        return volume.get();
    }

    public void setVolume(double value) {
        volume.set(value);
    }

    /** The volume from 0 to 1, relative to the volume of the system. The player clamps other values. */
    public DoubleProperty volumeProperty() {
        return volume;
    }

    public boolean isMuted() {
        return muted.get();
    }

    public void setMuted(boolean value) {
        muted.set(value);
    }

    /** Whether the player is silent. This does not change the volume. */
    public BooleanProperty mutedProperty() {
        return muted;
    }

    public boolean isLooping() {
        return looping.get();
    }

    public void setLooping(boolean value) {
        looping.set(value);
    }

    /** Whether the media starts over at the end instead of pausing */
    public BooleanProperty loopingProperty() {
        return looping;
    }

    public boolean isMixWithOthers() {
        return mixWithOthers.get();
    }

    public void setMixWithOthers(boolean value) {
        mixWithOthers.set(value);
    }

    /** Whether other apps can keep playing audio at the same time */
    public BooleanProperty mixWithOthersProperty() {
        return mixWithOthers;
    }

    public boolean isReady() {
        return ready.get();
    }

    /** Whether the duration and size are known and seeking works. The value turns false after an error or close(). */
    public ReadOnlyBooleanProperty readyProperty() {
        return ready.getReadOnlyProperty();
    }

    public boolean isPlaying() {
        return playing.get();
    }

    /**
     * Whether the media is playing and the time advances. The value also turns false if the system pauses the player.
     */
    public ReadOnlyBooleanProperty playingProperty() {
        return playing.getReadOnlyProperty();
    }

    public boolean isBuffering() {
        return buffering.get();
    }

    /** Whether the player should play but is waiting for data, which can also be the case before it is ready */
    public ReadOnlyBooleanProperty bufferingProperty() {
        return buffering.getReadOnlyProperty();
    }

    public Duration getDuration() {
        return duration.get();
    }

    /** The duration of the media. The value is UNKNOWN until the player is ready, and INDEFINITE for a live stream. */
    public ReadOnlyObjectProperty<Duration> durationProperty() {
        return duration.getReadOnlyProperty();
    }

    public int getVideoWidth() {
        return videoWidth.get();
    }

    /**
     * The display width of the video in pixels, including rotation and pixel aspect ratio. 0 for audio or until known.
     */
    public ReadOnlyIntegerProperty videoWidthProperty() {
        return videoWidth.getReadOnlyProperty();
    }

    public int getVideoHeight() {
        return videoHeight.get();
    }

    /**
     * The display height of the video in pixels, including rotation and pixel aspect ratio. 0 for audio or until known.
     */
    public ReadOnlyIntegerProperty videoHeightProperty() {
        return videoHeight.getReadOnlyProperty();
    }

    public Duration getCurrentTime() {
        return currentTime.get();
    }

    /** The last position that the native player reported. It reports every 100 ms while playing, and after a seek. */
    public ReadOnlyObjectProperty<Duration> currentTimeProperty() {
        return currentTime.getReadOnlyProperty();
    }

    public Duration getBufferedTime() {
        return bufferedTime.get();
    }

    /** The position up to which the media is buffered */
    public ReadOnlyObjectProperty<Duration> bufferedTimeProperty() {
        return bufferedTime.getReadOnlyProperty();
    }

    public MediaException getError() {
        return error.get();
    }

    /** The error that stopped the player for good, or null for no error */
    public ReadOnlyObjectProperty<MediaException> errorProperty() {
        return error.getReadOnlyProperty();
    }

    public Runnable getOnEndOfMedia() {
        return onEndOfMedia.get();
    }

    public void setOnEndOfMedia(Runnable value) {
        onEndOfMedia.set(value);
    }

    /** Called whenever the media reaches the end, also while looping */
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

    void handlePrepared(long durationMs) {
        if (closed || prepared) {
            return;
        }
        prepared = true;
        duration.set(durationMs == -2 ? Duration.INDEFINITE : durationMs < 0 ? Duration.UNKNOWN : Duration.millis(durationMs));
        updateState();
    }

    void handleVideoSizeChanged(int width, int height) {
        if (!closed) {
            videoWidth.set(width);
            videoHeight.set(height);
        }
    }

    void handleStateChanged(int state) {
        if (closed) {
            return;
        }
        if (state != 0) {
            if (this.state == 0) {
                active = true;
                MobileFx.appStateProperty().addListener(background);
            }
        } else if (this.state != 0) {
            removeBackgroundListener();
        }
        this.state = state;
        updateState();
    }

    void handleTimeChanged(long positionMs) {
        if (!closed) {
            currentTime.set(Duration.millis(positionMs));
        }
    }

    void handleBufferChanged(long bufferedMs) {
        if (!closed) {
            bufferedTime.set(Duration.millis(bufferedMs));
        }
    }

    void handleEnded() {
        if (closed) {
            return;
        }
        ended = !isLooping();
        run(onEndOfMedia.get());
    }

    void handleFailed(int type, String message) {
        if (closed || error.get() != null) {
            return;
        }
        error.set(new MediaException(MediaException.toType(type), message));
        removeBackgroundListener();
        updateState();
    }

    static double computeNativeVolume(double volume, boolean muted) {
        return muted || !(volume > 0) ? 0 : Math.min(volume, 1);
    }

    static boolean isValidRate(double rate) {
        return rate > 0;
    }

    private boolean isUsable() {
        return !closed && error.get() == null && id != 0;
    }

    private void seekTo(double millis) {
        currentTime.set(Duration.millis(millis));
        seek0(id, Math.round(millis));
    }

    // the player no longer makes sound, so it does not need to pause in the background
    private void removeBackgroundListener() {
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
        if (isUsable()) {
            setVolume0(id, computeNativeVolume(getVolume(), isMuted()));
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
    // the state of the native player: 0 resting, 1 playing, 2 waiting
    private int state;
    // whether it listens to the app state. It does so while the player is not resting
    private boolean active;
    // The MediaView that shows the player. There can only be one, because ExoPlayer has one video surface.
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
            if (isUsable() && isValidRate(get())) {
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
            if (isUsable()) {
                setLooping0(id, get() ? 1 : 0);
            }
        }
    };
    private final BooleanProperty mixWithOthers = new SimpleBooleanProperty(this, "mixWithOthers") {
        @Override
        protected void invalidated() {
            checkThread();
            if (isUsable()) {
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

    // Called on the main thread of the OS, which is the FX thread on iOS
    private static void runOnFx(ObjectHandle handle, Consumer<MediaPlayer> event) {
        MediaPlayer player = PLAYERS.get(handle);
        FxThread.runOnFx(() -> {
            if (!player.isClosed()) {
                event.accept(player);
            }
        });
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerReady(IsolateThread thread, ObjectHandle handle, long durationMs) {
        runOnFx(handle, player -> player.handlePrepared(durationMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerVideoSize(IsolateThread thread, ObjectHandle handle, int width, int height) {
        runOnFx(handle, player -> player.handleVideoSizeChanged(width, height));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerState(IsolateThread thread, ObjectHandle handle, int state) {
        runOnFx(handle, player -> player.handleStateChanged(state));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerTime(IsolateThread thread, ObjectHandle handle, long positionMs) {
        runOnFx(handle, player -> player.handleTimeChanged(positionMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerBuffer(IsolateThread thread, ObjectHandle handle, long bufferedMs) {
        runOnFx(handle, player -> player.handleBufferChanged(bufferedMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerEnd(IsolateThread thread, ObjectHandle handle) {
        runOnFx(handle, MediaPlayer::handleEnded);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onPlayerError(IsolateThread thread, ObjectHandle handle, int type, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        runOnFx(handle, player -> player.handleFailed(type, message0));
    }

    // the last step of the native close
    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(include = CEntryPoint.NotIncludedAutomatically.class)
    static void onUnregister(IsolateThread thread, ObjectHandle handle) {
        PLAYERS.destroy(handle);
    }

    // ================== NATIVE SECTION ==================

    // the id of a new player that passes the handle to its upcalls, 0 on the desktop. The headers are "Name: value"
    // lines, empty for none
    private static int create0(ObjectHandle handle, CCharPointer url, CCharPointer headers) {
        MobileNatives.requireLinked();
        return 0;
    }

    private static void play0(int id) {
        MobileNatives.requireLinked();
    }

    private static void pause0(int id) {
        MobileNatives.requireLinked();
    }

    private static void seek0(int id, long positionMs) {
        MobileNatives.requireLinked();
    }

    private static void setRate0(int id, double rate) {
        MobileNatives.requireLinked();
    }

    private static void setVolume0(int id, double volume) {
        MobileNatives.requireLinked();
    }

    private static void setLooping0(int id, int looping) {
        MobileNatives.requireLinked();
    }

    private static void setMixWithOthers0(int id, int mix) {
        MobileNatives.requireLinked();
    }

    private static void close0(int id) {
        MobileNatives.requireLinked();
    }

}

// see META-INF/mobile/native/android/mobilefx_media.c and ios/mobilefx_media.m
@Platforms({ANDROID.class, IOS.class})
@TargetClass(MediaPlayer.class)
final class MediaPlayerSubstitutions {

    @Substitute
    private static int create0(ObjectHandle handle, CCharPointer url, CCharPointer headers) {
        return MediaPlayerUpcalls.create(handle, url, headers);
    }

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

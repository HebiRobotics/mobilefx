package us.hebi.mobilefx.media;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.util.Duration;
import org.graalvm.nativeimage.IsolateThread;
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
import us.hebi.mobilefx.host.MobileFx;

import java.io.IOException;
import java.lang.ref.Cleaner;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * MediaPlayer as AVPlayer and media3 ExoPlayer: plays a Media, after JavaFX's MediaPlayer. Use it from the FX thread
 * only, other threads get an IllegalStateException. The constructor prepares the media at once, paused, and copies a
 * classpath source into the cache directory first. The status follows the platform's player rather than the calls,
 * so a pause by the system (audio focus, a call) shows as PAUSED. The player pauses when the app goes to the
 * background. Departures from JavaFX: STALLED also while the first frames buffer after play(), PAUSED at the end of
 * the last cycle, where play() starts over, onEndOfMedia at the end of every cycle, close() for dispose(), and no
 * startTime, stopTime, balance, spectrum, equalizer, onStopped, onHalted or onRepeat. A player that plays is not
 * collected, one at rest that becomes unreachable is closed by a cleaner. On the desktop it plays nothing and halts
 * with OPERATION_UNSUPPORTED right after construction.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class MediaPlayer implements AutoCloseable {

    /** JavaFX's MediaPlayer.Status */
    public enum Status {
        UNKNOWN, READY, PAUSED, PLAYING, STOPPED, STALLED, HALTED, DISPOSED
    }

    /** The cycleCount that repeats until stopped */
    public static final int INDEFINITE = -1;

    /** @throws MediaException MEDIA_INACCESSIBLE when a classpath source cannot be copied */
    public MediaPlayer(Media media) {
        checkThread();
        this(media, create(Objects.requireNonNull(media, "media").getSource()));
        if (id == 0) {
            Platform.runLater(() -> failed(MediaException.Type.OPERATION_UNSUPPORTED.ordinal(), "no media player on the desktop"));
        }
    }

    public Media getMedia() {
        return media;
    }

    /** Plays from the current time, from the start once the last cycle ended */
    public void play() {
        checkThread();
        if (!usable()) {
            return;
        }
        requested = true;
        if (ended) {
            ended = false;
            currentCount.set(0);
            updateLooping();
            seekTo(0);
        }
        play0(id);
    }

    public void pause() {
        checkThread();
        if (!usable()) {
            return;
        }
        requested = true;
        pause0(id);
        rest = Status.PAUSED;
        updateStatus();
    }

    /** Pauses and seeks to the start */
    public void stop() {
        checkThread();
        if (!usable()) {
            return;
        }
        requested = true;
        pause0(id);
        rest = Status.STOPPED;
        ended = false;
        currentCount.set(0);
        updateLooping();
        seekTo(0);
        updateStatus();
    }

    /**
     * Seeks exactly to the time clamped to the media's duration, which currentTime shows at once. Nothing for null,
     * UNKNOWN or a live stream
     */
    public void seek(Duration time) {
        checkThread();
        if (!usable() || time == null || time.isUnknown() || media.getDuration().isIndefinite()) {
            return;
        }
        double millis = time.toMillis();
        Duration duration = media.getDuration();
        if (!duration.isUnknown()) {
            millis = Math.min(millis, duration.toMillis());
        } else if (time.isIndefinite()) {
            return;
        }
        ended = false;
        seekTo(Math.max(0, millis));
    }

    /** Stops and frees the native player, later calls and events do nothing. Idempotent */
    public void dispose() {
        checkThread();
        if (disposed) {
            return;
        }
        disposed = true;
        rested();
        if (id != 0) {
            players.remove(id);
            cleanable.clean();
        }
        updateStatus();
    }

    /** dispose() */
    @Override
    public void close() {
        dispose();
    }

    public boolean isAutoPlay() {
        return autoPlay.get();
    }

    public void setAutoPlay(boolean value) {
        autoPlay.set(value);
    }

    /** Plays once ready unless play, pause or stop came first */
    public BooleanProperty autoPlayProperty() {
        return autoPlay;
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

    public boolean isMute() {
        return mute.get();
    }

    public void setMute(boolean value) {
        mute.set(value);
    }

    public BooleanProperty muteProperty() {
        return mute;
    }

    public int getCycleCount() {
        return cycleCount.get();
    }

    public void setCycleCount(int value) {
        cycleCount.set(value);
    }

    /** How often the media plays, INDEFINITE to repeat until stopped, values below 1 count as 1 */
    public IntegerProperty cycleCountProperty() {
        return cycleCount;
    }

    public int getCurrentCount() {
        return currentCount.get();
    }

    /** The cycles that ended, reset by stop() and by play() after the last */
    public ReadOnlyIntegerProperty currentCountProperty() {
        return currentCount.getReadOnlyProperty();
    }

    public Status getStatus() {
        return status.get();
    }

    public ReadOnlyObjectProperty<Status> statusProperty() {
        return status.getReadOnlyProperty();
    }

    public Duration getCurrentTime() {
        return currentTime.get();
    }

    /** The position the platform's player last reported, every 100 ms while playing and after a seek */
    public ReadOnlyObjectProperty<Duration> currentTimeProperty() {
        return currentTime.getReadOnlyProperty();
    }

    public Duration getTotalDuration() {
        return totalDuration.get();
    }

    /** The media's duration times the cycleCount, INDEFINITE for INDEFINITE cycles */
    public ReadOnlyObjectProperty<Duration> totalDurationProperty() {
        return totalDuration.getReadOnlyProperty();
    }

    public Duration getBufferProgressTime() {
        return bufferProgressTime.get();
    }

    /** How far the media is buffered */
    public ReadOnlyObjectProperty<Duration> bufferProgressTimeProperty() {
        return bufferProgressTime.getReadOnlyProperty();
    }

    public MediaException getError() {
        return error.get();
    }

    /** The error that halted the player, null for none */
    public ReadOnlyObjectProperty<MediaException> errorProperty() {
        return error.getReadOnlyProperty();
    }

    public Runnable getOnReady() {
        return onReady.get();
    }

    public void setOnReady(Runnable value) {
        onReady.set(value);
    }

    public ObjectProperty<Runnable> onReadyProperty() {
        return onReady;
    }

    public Runnable getOnPlaying() {
        return onPlaying.get();
    }

    public void setOnPlaying(Runnable value) {
        onPlaying.set(value);
    }

    public ObjectProperty<Runnable> onPlayingProperty() {
        return onPlaying;
    }

    public Runnable getOnPaused() {
        return onPaused.get();
    }

    public void setOnPaused(Runnable value) {
        onPaused.set(value);
    }

    public ObjectProperty<Runnable> onPausedProperty() {
        return onPaused;
    }

    public Runnable getOnStalled() {
        return onStalled.get();
    }

    public void setOnStalled(Runnable value) {
        onStalled.set(value);
    }

    public ObjectProperty<Runnable> onStalledProperty() {
        return onStalled;
    }

    public Runnable getOnEndOfMedia() {
        return onEndOfMedia.get();
    }

    public void setOnEndOfMedia(Runnable value) {
        onEndOfMedia.set(value);
    }

    /** At the end of every cycle */
    public ObjectProperty<Runnable> onEndOfMediaProperty() {
        return onEndOfMedia;
    }

    public Runnable getOnError() {
        return onError.get();
    }

    public void setOnError(Runnable value) {
        onError.set(value);
    }

    public ObjectProperty<Runnable> onErrorProperty() {
        return onError;
    }

    // with the id of a native player, a made up one in tests
    MediaPlayer(Media media, int id) {
        this.media = media;
        this.id = id;
        cleanable = id == 0 ? null : CLEANER.register(this, new Closer(id));
        if (id != 0) {
            purgePlayers();
            players.put(id, new WeakReference<>(this));
        }
    }

    int getId() {
        return id;
    }

    // the player with that id, null for none
    static MediaPlayer lookup(int id) {
        WeakReference<MediaPlayer> player = players.get(id);
        if (player != null && player.get() == null) {
            purgePlayers();
        }
        return player == null ? null : player.get();
    }

    void ready(long durationMs) {
        if (disposed || ready) {
            return;
        }
        ready = true;
        media.ready(durationMs == -2 ? Duration.INDEFINITE : durationMs < 0 ? Duration.UNKNOWN : Duration.millis(durationMs));
        updateTotalDuration();
        updateStatus();
        run(onReady.get());
        if (isAutoPlay() && !requested) {
            play();
        }
    }

    void videoSize(int width, int height) {
        if (!disposed) {
            media.videoSize(width, height);
        }
    }

    void stateChanged(int state) {
        if (disposed) {
            return;
        }
        if (state != 0) {
            rest = Status.PAUSED;
            if (this.state == 0) {
                active.add(this);
                MobileFx.appStateProperty().addListener(background);
            }
        } else if (this.state != 0) {
            rested();
        }
        this.state = state;
        updateStatus();
    }

    void timeChanged(long positionMs) {
        if (!disposed) {
            currentTime.set(Duration.millis(positionMs));
        }
    }

    void bufferChanged(long bufferedMs) {
        if (!disposed) {
            bufferProgressTime.set(Duration.millis(bufferedMs));
        }
    }

    void ended() {
        if (disposed) {
            return;
        }
        currentCount.set(currentCount.get() + 1);
        ended = getCycleCount() != INDEFINITE && getCurrentCount() >= Math.max(getCycleCount(), 1);
        updateLooping();
        run(onEndOfMedia.get());
    }

    void failed(int type, String message) {
        if (disposed || error.get() != null) {
            return;
        }
        var exception = new MediaException(MediaException.type(type), message);
        error.set(exception);
        media.failed(exception);
        updateStatus();
    }

    static Status status(boolean disposed, boolean halted, boolean ready, int state, Status rest) {
        return disposed ? Status.DISPOSED
                : halted ? Status.HALTED
                : !ready ? Status.UNKNOWN
                : state == 1 ? Status.PLAYING
                : state == 2 ? Status.STALLED
                : rest;
    }

    // whether the native loops at the next end: while more than one cycle remains
    static boolean loops(int cycleCount, int currentCount) {
        return cycleCount == INDEFINITE || Math.max(cycleCount, 1) - currentCount > 1;
    }

    static double nativeVolume(double volume, boolean mute) {
        return mute || !(volume > 0) ? 0 : Math.min(volume, 1);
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
        return !disposed && error.get() == null && id != 0;
    }

    private void seekTo(double millis) {
        currentTime.set(Duration.millis(millis));
        seek0(id, Math.round(millis));
    }

    // the player no longer makes sound, so it may be collected and need not pause in the background
    private void rested() {
        if (active.remove(this)) {
            MobileFx.appStateProperty().removeListener(background);
        }
    }

    private void updateStatus() {
        Status next = status(disposed, error.get() != null, ready, state, rest);
        if (next == status.get()) {
            return;
        }
        status.set(next);
        switch (next) {
            case PLAYING -> run(onPlaying.get());
            case PAUSED -> run(onPaused.get());
            case STALLED -> run(onStalled.get());
            case HALTED -> run(onError.get());
            default -> {
            }
        }
    }

    private void updateLooping() {
        boolean on = loops(getCycleCount(), getCurrentCount());
        if (on != looping && usable()) {
            looping = on;
            setLooping0(id, on ? 1 : 0);
        }
    }

    private void updateTotalDuration() {
        Duration duration = media.getDuration();
        totalDuration.set(duration.isUnknown() || duration.isIndefinite() ? duration
                : getCycleCount() == INDEFINITE ? Duration.INDEFINITE
                : duration.multiply(Math.max(getCycleCount(), 1)));
    }

    private void sendVolume() {
        checkThread();
        if (usable()) {
            setVolume0(id, nativeVolume(getVolume(), isMute()));
        }
    }

    private static void run(Runnable handler) {
        if (handler != null) {
            handler.run();
        }
    }

    private static int create(String source) {
        String url;
        try {
            url = MediaSources.toUrl(source, MobilePlatform.getCacheDirectory());
        } catch (IOException e) {
            throw new MediaException(MediaException.Type.MEDIA_INACCESSIBLE, "cannot copy " + source + ": " + e.getMessage(), e);
        }
        try (var url0 = MobileNatives.toCString(url)) {
            return create0(url0.get());
        }
    }

    // Holds only the id, so the player can become unreachable
    private static final class Closer implements Runnable {

        Closer(int id) {
            this.id = id;
        }

        @Override
        public void run() {
            close0(id);
        }

        private final int id;

    }

    private final Media media;
    private final int id;
    private final Cleaner.Cleanable cleanable;
    private boolean disposed;
    private boolean ready;
    private boolean ended;
    private boolean looping;
    // whether play, pause or stop was called, which autoPlay leaves alone
    private boolean requested;
    // the native's 0 resting, 1 playing, 2 waiting
    private int state;
    // what state 0 shows as
    private Status rest = Status.READY;
    // the one MediaView that shows it, as ExoPlayer has one video surface
    MediaView view;
    private final ChangeListener<AppState> background = (obs, old, appState) -> {
        if (appState == AppState.BACKGROUND) {
            pause();
        }
    };

    private final BooleanProperty autoPlay = new SimpleBooleanProperty(this, "autoPlay");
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
    private final BooleanProperty mute = new SimpleBooleanProperty(this, "mute") {
        @Override
        protected void invalidated() {
            sendVolume();
        }
    };
    private final IntegerProperty cycleCount = new SimpleIntegerProperty(this, "cycleCount", 1) {
        @Override
        protected void invalidated() {
            checkThread();
            updateLooping();
            updateTotalDuration();
        }
    };
    private final ReadOnlyIntegerWrapper currentCount = new ReadOnlyIntegerWrapper(this, "currentCount");
    private final ReadOnlyObjectWrapper<Status> status = new ReadOnlyObjectWrapper<>(this, "status", Status.UNKNOWN);
    private final ReadOnlyObjectWrapper<Duration> currentTime = new ReadOnlyObjectWrapper<>(this, "currentTime", Duration.ZERO);
    private final ReadOnlyObjectWrapper<Duration> totalDuration = new ReadOnlyObjectWrapper<>(this, "totalDuration", Duration.UNKNOWN);
    private final ReadOnlyObjectWrapper<Duration> bufferProgressTime = new ReadOnlyObjectWrapper<>(this, "bufferProgressTime", Duration.ZERO);
    private final ReadOnlyObjectWrapper<MediaException> error = new ReadOnlyObjectWrapper<>(this, "error");
    private final ObjectProperty<Runnable> onReady = new SimpleObjectProperty<>(this, "onReady");
    private final ObjectProperty<Runnable> onPlaying = new SimpleObjectProperty<>(this, "onPlaying");
    private final ObjectProperty<Runnable> onPaused = new SimpleObjectProperty<>(this, "onPaused");
    private final ObjectProperty<Runnable> onStalled = new SimpleObjectProperty<>(this, "onStalled");
    private final ObjectProperty<Runnable> onEndOfMedia = new SimpleObjectProperty<>(this, "onEndOfMedia");
    private final ObjectProperty<Runnable> onError = new SimpleObjectProperty<>(this, "onError");

    // JavaFX's maximum
    private static final double MAX_RATE = 8;
    private static final Cleaner CLEANER = Cleaner.create();
    // the players by id, weak so an unreachable one at rest goes with its cleaner, FX thread only
    private static final Map<Integer, WeakReference<MediaPlayer>> players = new HashMap<>();
    // the players not at rest, held so a player that makes sound is not collected under it
    private static final Set<MediaPlayer> active = new HashSet<>();

    private static void purgePlayers() {
        players.values().removeIf(player -> player.get() == null);
    }

    // ================== UPCALLS ==================

    // On the OS's main thread, which is the FX thread on iOS
    private static void onFx(int id, Consumer<MediaPlayer> event) {
        Runnable deliver = () -> {
            MediaPlayer player = lookup(id);
            if (player != null) {
                event.accept(player);
            }
        };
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
    static void onPlayerReady(IsolateThread thread, int id, long durationMs) {
        onFx(id, player -> player.ready(durationMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_video_size")
    static void onPlayerVideoSize(IsolateThread thread, int id, int width, int height) {
        onFx(id, player -> player.videoSize(width, height));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_state")
    static void onPlayerState(IsolateThread thread, int id, int state) {
        onFx(id, player -> player.stateChanged(state));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_time")
    static void onPlayerTime(IsolateThread thread, int id, long positionMs) {
        onFx(id, player -> player.timeChanged(positionMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_buffer")
    static void onPlayerBuffer(IsolateThread thread, int id, long bufferedMs) {
        onFx(id, player -> player.bufferChanged(bufferedMs));
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_end")
    static void onPlayerEnd(IsolateThread thread, int id) {
        onFx(id, MediaPlayer::ended);
    }

    @Platforms({ANDROID.class, IOS.class})
    @CEntryPoint(name = "mobilefx_media_on_error")
    static void onPlayerError(IsolateThread thread, int id, int type, CCharPointer message) {
        String message0 = CTypeConversion.toJavaString(message);
        onFx(id, player -> player.failed(type, message0));
    }

    // ================== NATIVE SECTION ==================

    // the id of a new player, 0 on the desktop
    private static int create0(CCharPointer url) {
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
    private static native int create0(CCharPointer url);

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
    @CFunction("mobilefx_media_player_close")
    private static native void close0(int id);

}

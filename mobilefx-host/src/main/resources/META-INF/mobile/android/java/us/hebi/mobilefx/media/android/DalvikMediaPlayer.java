package us.hebi.mobilefx.media.android;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.CaptioningManager;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Holds an ExoPlayer for each media player of the image. The image calls this class through JNI (mobilefx_media.c) on
 * any thread, and the upcalls run on the main thread. Settings that arrive before the app has an activity are stored
 * and applied when the ExoPlayer gets built.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikMediaPlayer {

    // Creates a paused player and returns the id for the image. The upcalls pass the handle of the image. The headers
    // are "Name: value" lines, empty for none.
    static int create(long handle, final String url, String headers) {
        final State state = new State();
        state.id = lastId.incrementAndGet();
        state.handle = handle;
        state.url = url;
        state.headers = parseHeaders(headers);
        MAIN.post(() -> {
            states.put(state.id, state);
            build(state);
        });
        return state.id;
    }

    static void play(int id) {
        runWithState(id, state -> {
            state.playWhenReady = true;
            if (state.player != null) {
                state.player.play();
            }
        });
    }

    static void pause(int id) {
        runWithState(id, state -> {
            state.playWhenReady = false;
            if (state.player != null) {
                state.player.pause();
            }
        });
    }

    static void seek(int id, long positionMs) {
        runWithState(id, state -> {
            if (state.player != null) {
                state.player.seekTo(positionMs);
            } else {
                state.seekMs = positionMs;
            }
        });
    }

    // ExoPlayer can change the speed at rest without starting, so it is set right away
    static void setRate(int id, double rate) {
        runWithState(id, state -> {
            state.rate = rate;
            if (state.player != null) {
                state.player.setPlaybackParameters(new PlaybackParameters((float) rate));
            }
        });
    }

    static void setVolume(int id, double volume) {
        runWithState(id, state -> {
            state.volume = volume;
            if (state.player != null) {
                state.player.setVolume((float) volume);
            }
        });
    }

    static void setLooping(int id, boolean looping) {
        runWithState(id, state -> {
            state.looping = looping;
            if (state.player != null) {
                state.player.setRepeatMode(looping ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
            }
        });
    }

    // A player that mixes leaves the audio focus alone, so other apps keep playing
    static void setMixWithOthers(int id, boolean mix) {
        runWithState(id, state -> {
            state.mixWithOthers = mix;
            if (state.player != null) {
                state.player.setAudioAttributes(MEDIA, !mix);
            }
        });
    }

    // Ends with the upcall that releases the handle of the image. Nothing reaches the image for this player afterwards.
    static void close(int id) {
        MAIN.post(() -> {
            State state = states.remove(id);
            if (state == null) {
                return;
            }
            MAIN.removeCallbacks(state.tick);
            if (state.view != 0) {
                DalvikMediaView.clearPlayer(state.view, id);
            }
            detachFromView(state);
            if (state.player != null) {
                state.player.removeListener(state.listener);
                state.player.release();
                state.player = null;
            }
            nativeUnregister(state.handle);
        });
    }

    // On the UI thread: shows the player in a view and removes it from the view that showed it before
    static void bind(int id, int view) {
        State state = states.get(id);
        if (state == null || state.view == view) {
            return;
        }
        if (state.view != 0) {
            DalvikMediaView.clearPlayer(state.view, id);
        }
        detachFromView(state);
        state.view = view;
        attachToView(state);
    }

    // On the UI thread: takes the player out of the view. Does nothing if the player is in another view.
    static void unbind(int id, int view) {
        State state = states.get(id);
        if (state != null && state.view == view) {
            detachFromView(state);
            state.view = 0;
        }
    }

    // On the UI thread, before a view goes away with its activity: takes the player off the view but keeps the view id
    static void onViewLost(int id) {
        State state = states.get(id);
        if (state != null) {
            detachFromView(state);
        }
    }

    // On the UI thread, after a view was created: builds the player if the player waited for an activity,
    // and shows the player in the new view
    static void onViewCreated(int id) {
        State state = states.get(id);
        if (state != null) {
            build(state);
            attachToView(state);
        }
    }

    // Later on the UI thread: runs the action with the state of the player. Builds the ExoPlayer first if it is missing
    // and there is an activity. Skipped once the player is closed.
    private static void runWithState(int id, Consumer<State> action) {
        MAIN.post(() -> {
            State state = states.get(id);
            if (state != null) {
                build(state);
                action.accept(state);
            }
        });
    }

    // On the UI thread: builds and prepares the ExoPlayer with the stored settings, once the app has an activity
    private static void build(State state) {
        if (state.player != null) {
            return;
        }
        Activity activity = MobileHost.getCurrentActivity();
        if (activity == null) {
            return; // waits for a later call
        }
        Context context = activity.getApplicationContext();
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(state.headers);
        ExoPlayer player = new ExoPlayer.Builder(context)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(context, http)))
                .build();
        CaptioningManager captioning = (CaptioningManager) context.getSystemService(Context.CAPTIONING_SERVICE);
        if (captioning == null || !captioning.isEnabled()) {
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT) // forced tracks still show, as on AVPlayer
                    .build());
        }
        player.setAudioAttributes(MEDIA, !state.mixWithOthers);
        player.setHandleAudioBecomingNoisy(true); // pauses when the headphones go away, as AVPlayer does
        player.setRepeatMode(state.looping ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        player.setPlaybackParameters(new PlaybackParameters((float) state.rate));
        player.setVolume((float) state.volume);
        player.addListener(state.listener);
        player.setMediaItem(createMediaItem(state.url));
        if (state.seekMs >= 0) {
            player.seekTo(state.seekMs);
        }
        player.setPlayWhenReady(state.playWhenReady);
        player.prepare();
        state.player = player;
        attachToView(state);
    }

    // HLS by the .m3u8 path, everything else by what ExoPlayer finds in the stream
    private static MediaItem createMediaItem(String url) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(url);
        String path = Uri.parse(url).getPath();
        if (path != null && path.toLowerCase(Locale.ROOT).endsWith(".m3u8")) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        return builder.build();
    }

    // The "Name: value" lines of the image as the request properties of every http and https request
    private static Map<String, String> parseHeaders(String headers) {
        Map<String, String> map = new HashMap<>();
        for (String line : headers.split("\n")) {
            int colon = line.indexOf(": ");
            if (colon > 0) {
                map.put(line.substring(0, colon), line.substring(colon + 2));
            }
        }
        return map;
    }

    // On the UI thread: sets the player on the view, and keeps the screen on while the player is playing
    private static void attachToView(State state) {
        PlayerView view = DalvikMediaView.getPlayerView(state.view);
        if (state.player != null && view != null) {
            view.setPlayer(state.player);
            view.setKeepScreenOn(state.player.isPlaying());
        }
    }

    // On the UI thread: takes the player out of its view. The id of the view stays
    private static void detachFromView(State state) {
        PlayerView view = DalvikMediaView.getPlayerView(state.view);
        if (state.player != null && view != null) {
            view.setPlayer(null);
            view.setKeepScreenOn(false);
        }
    }

    // On the UI thread: the state for the image, 0 resting, 1 playing, 2 waiting to play
    private static int getPlaybackState(ExoPlayer player) {
        if (player.isPlaying()) {
            return 1;
        }
        return player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_BUFFERING ? 2 : 0;
    }

    // The error types of the image by the code ranges of PlaybackException: 2xxx io, 3xxx parsing, 4xxx decoding
    private static int getErrorType(int errorCode) {
        if (errorCode >= 2000 && errorCode < 3000) {
            return 1;
        } else if (errorCode >= 3000 && errorCode < 4000) {
            return 3;
        } else if (errorCode >= 4000 && errorCode < 5000) {
            return 2;
        }
        return 4;
    }

    // The settings of a player until the ExoPlayer exists, then also the ExoPlayer and the values last sent to the
    // image
    private static final class State {

        // On the UI thread: sends the position and the buffered position to the image, if they have changed or if
        // forced
        void sendTimes(boolean force) {
            long position = player.getCurrentPosition();
            if (force || position != lastPosition) {
                lastPosition = position;
                nativeTime(handle, position);
            }
            long buffered = player.getBufferedPosition();
            if (force || buffered != lastBuffered) {
                lastBuffered = buffered;
                nativeBuffer(handle, buffered);
            }
        }

        // On the UI thread: the video size in display pixels when known and changed
        void sendVideoSize(VideoSize size) {
            if (size.width <= 0 || size.height <= 0) {
                return;
            }
            int width = Math.round(size.width * size.pixelWidthHeightRatio);
            int height = size.height;
            if (width != lastWidth || height != lastHeight) {
                lastWidth = width;
                lastHeight = height;
                nativeVideoSize(handle, width, height);
            }
        }

        final Player.Listener listener = new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY && !ready) {
                    ready = true;
                    sendVideoSize(player.getVideoSize());
                    long duration = player.getDuration();
                    nativeReady(handle,
                            player.isCurrentMediaItemLive() ? -2 : duration == C.TIME_UNSET ? -1 : duration);
                } else if (playbackState == Player.STATE_ENDED) {
                    sendTimes(true);
                    nativeEnd(handle);
                    player.pause();
                }
            }

            @Override
            public void onPositionDiscontinuity(Player.PositionInfo oldPosition, Player.PositionInfo newPosition,
                    int reason) {
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
                    nativeEnd(handle); // a repeat, the only transition of one item
                }
                sendTimes(true);
            }

            @Override
            public void onVideoSizeChanged(VideoSize videoSize) {
                sendVideoSize(videoSize);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                nativeError(handle, getErrorType(error.errorCode), error.getErrorCodeName() + ": " + error.getMessage());
            }

            // Called after the separate callbacks of a change. Updates the state, keeps the screen on, and starts the
            // time loop.
            @Override
            public void onEvents(Player exoPlayer, Player.Events events) {
                int fact = getPlaybackState(player);
                if (fact != lastFact) {
                    lastFact = fact;
                    nativeState(handle, fact);
                    if (fact == 0) {
                        sendTimes(true);
                    }
                }
                PlayerView playerView = DalvikMediaView.getPlayerView(view);
                if (playerView != null) {
                    playerView.setKeepScreenOn(player.isPlaying());
                }
                if (!ticking && (player.isPlaying() || player.isLoading())) {
                    ticking = true;
                    MAIN.postDelayed(tick, TICK_MS);
                }
            }
        };

        // Every 100 ms while playing or loading, stopped at rest with a full buffer
        final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (player == null) {
                    ticking = false;
                    return;
                }
                sendTimes(false);
                if (player.isPlaying() || player.isLoading()) {
                    MAIN.postDelayed(this, TICK_MS);
                } else {
                    ticking = false;
                }
            }
        };

        int id;
        long handle; // the handle of the image, passed by every upcall
        String url;
        Map<String, String> headers;
        ExoPlayer player;
        boolean playWhenReady;
        long seekMs = -1; // until the player exists
        double rate = 1;
        double volume = 1;
        boolean looping;
        boolean mixWithOthers;
        int view; // the id of the view that shows the player, 0 for none
        boolean ready;
        boolean ticking;
        int lastFact;
        long lastPosition = -1;
        long lastBuffered = -1;
        int lastWidth;
        int lastHeight;

    }

    private static native void nativeReady(long handle, long durationMs);

    private static native void nativeVideoSize(long handle, int width, int height);

    private static native void nativeState(long handle, int state);

    private static native void nativeTime(long handle, long positionMs);

    private static native void nativeBuffer(long handle, long bufferedMs);

    private static native void nativeEnd(long handle);

    private static native void nativeError(long handle, int type, String message);

    private static native void nativeUnregister(long handle);

    private DalvikMediaPlayer() {
    }

    private static final AtomicInteger lastId = new AtomicInteger();
    private static final Map<Integer, State> states = new HashMap<>(); // UI thread only
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).build();
    private static final long TICK_MS = 100;

}

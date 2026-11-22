package us.hebi.mobilefx.media.android;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceView;
import android.view.accessibility.CaptioningManager;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import us.hebi.mobile.platform.android.MobileHost;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The ExoPlayers of the image's media players, called by the image through JNI (mobilefx_media.c) on any thread and
 * calling back on the main thread. What arrives before the app has an activity is kept and applied when the player
 * is built.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public final class DalvikMediaPlayer {

    // A new paused player, its id in the image, whose upcalls pass the image's handle. The headers are "Name: value"
    // lines, empty for none
    static int create(long handle, final String url, String headers) {
        final State state = new State();
        state.id = lastId.incrementAndGet();
        state.handle = handle;
        state.url = url;
        state.headers = headerMap(headers);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                states.put(state.id, state);
                build(state);
            }
        });
        return state.id;
    }

    static void play(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.playWhenReady = true;
                if (state.player != null) {
                    state.player.play();
                }
            }
        });
    }

    static void pause(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.playWhenReady = false;
                if (state.player != null) {
                    state.player.pause();
                }
            }
        });
    }

    static void seek(final int id, final long positionMs) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                if (state.player != null) {
                    state.player.seekTo(positionMs);
                } else {
                    state.seekMs = positionMs;
                }
            }
        });
    }

    // ExoPlayer keeps the speed at rest without starting, so it is set right away
    static void setRate(final int id, final double rate) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.rate = rate;
                if (state.player != null) {
                    state.player.setPlaybackParameters(new PlaybackParameters((float) rate));
                }
            }
        });
    }

    static void setVolume(final int id, final double volume) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.volume = volume;
                if (state.player != null) {
                    state.player.setVolume((float) volume);
                }
            }
        });
    }

    static void setLooping(final int id, final boolean looping) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.looping = looping;
                if (state.player != null) {
                    state.player.setRepeatMode(looping ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
                }
            }
        });
    }

    // A player that mixes leaves the audio focus alone, so other apps keep playing
    static void setMixWithOthers(final int id, final boolean mix) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = found(id);
                if (state == null) {
                    return;
                }
                state.mixWithOthers = mix;
                if (state.player != null) {
                    state.player.setAudioAttributes(MEDIA, !mix);
                }
            }
        });
    }

    // Ends with the upcall that releases the image's handle, after which nothing reaches the image for this player
    static void close(final int id) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                State state = states.remove(id);
                if (state == null) {
                    return;
                }
                MAIN.removeCallbacks(state.tick);
                if (state.view != 0) {
                    DalvikMediaView.forget(state.view, id);
                }
                hide(state);
                if (state.player != null) {
                    state.player.removeListener(state.listener);
                    state.player.release();
                    state.player = null;
                }
                nativeUnregister(state.handle);
            }
        });
    }

    // On the UI thread: shows the player in a view, which leaves the view that showed it before
    static void bind(int id, int view) {
        State state = states.get(id);
        if (state == null || state.view == view) {
            return;
        }
        if (state.view != 0) {
            DalvikMediaView.forget(state.view, id);
        }
        hide(state);
        state.view = view;
        show(state);
    }

    // On the UI thread: takes the player out of a view, nothing when it shows another one
    static void unbind(int id, int view) {
        State state = states.get(id);
        if (state != null && state.view == view) {
            hide(state);
            state.view = 0;
        }
    }

    // On the UI thread, before a view's surface goes with its activity: takes the player off it, the view keeps it
    static void viewLost(int id) {
        State state = states.get(id);
        if (state != null) {
            hide(state);
        }
    }

    // On the UI thread, after a view's surface was created: builds the player if it waited for an activity and
    // shows it there
    static void viewCreated(int id) {
        State state = states.get(id);
        if (state != null) {
            build(state);
            show(state);
        }
    }

    // On the UI thread: the state of a player that is not closed, with its ExoPlayer once there is an activity
    private static State found(int id) {
        State state = states.get(id);
        if (state != null) {
            build(state);
        }
        return state;
    }

    // On the UI thread: the ExoPlayer with the state's settings, prepared, once the app has an activity
    private static void build(State state) {
        if (state.player != null) {
            return;
        }
        Activity activity = MobileHost.current();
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
        player.setMediaItem(mediaItem(state.url));
        if (state.seekMs >= 0) {
            player.seekTo(state.seekMs);
        }
        player.setPlayWhenReady(state.playWhenReady);
        player.prepare();
        state.player = player;
        show(state);
    }

    // HLS by the .m3u8 path, everything else by what ExoPlayer finds in the stream
    private static MediaItem mediaItem(String url) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(url);
        String path = Uri.parse(url).getPath();
        if (path != null && path.toLowerCase(Locale.ROOT).endsWith(".m3u8")) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        return builder.build();
    }

    // The image's "Name: value" lines as the request properties of every http and https request
    private static Map<String, String> headerMap(String headers) {
        Map<String, String> map = new HashMap<>();
        for (String line : headers.split("\n")) {
            int colon = line.indexOf(": ");
            if (colon > 0) {
                map.put(line.substring(0, colon), line.substring(colon + 2));
            }
        }
        return map;
    }

    // On the UI thread: the player and its current captions on its view's surface, with its controls, the screen kept on
    // while it plays. The shutter stays until the player renders a frame there, which ExoPlayer also does for a paused player on a new
    // surface
    private static void show(State state) {
        SurfaceView surface = DalvikMediaView.surface(state.view);
        if (state.player != null && surface != null) {
            DalvikMediaView.setShutter(state.view, true);
            state.player.setVideoSurfaceView(surface);
            surface.setKeepScreenOn(state.player.isPlaying());
            DalvikMediaView.setCues(state.view, state.player.getCurrentCues().cues);
            DalvikMediaView.setControlsPlayer(state.view, state.player);
        }
    }

    // On the UI thread: the player, its captions and controls off its view's surface, the view's id stays
    private static void hide(State state) {
        SurfaceView surface = DalvikMediaView.surface(state.view);
        if (state.player != null && surface != null) {
            state.player.clearVideoSurfaceView(surface);
            surface.setKeepScreenOn(false);
            DalvikMediaView.setShutter(state.view, true);
            DalvikMediaView.setCues(state.view, null);
            DalvikMediaView.setControlsPlayer(state.view, null);
        }
    }

    // On the UI thread: the fact of state 0 resting, 1 playing, 2 waiting to play
    private static int fact(ExoPlayer player) {
        if (player.isPlaying()) {
            return 1;
        }
        return player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_BUFFERING ? 2 : 0;
    }

    // The image's error types by PlaybackException's code ranges: 2xxx io, 3xxx parsing, 4xxx decoding
    private static int errorType(int errorCode) {
        if (errorCode >= 2000 && errorCode < 3000) {
            return 1;
        } else if (errorCode >= 3000 && errorCode < 4000) {
            return 3;
        } else if (errorCode >= 4000 && errorCode < 5000) {
            return 2;
        }
        return 4;
    }

    // One player's settings until the ExoPlayer exists, then the ExoPlayer and what was last sent to the image
    private static final class State {

        // On the UI thread: position and buffered position to the image, each only when changed unless forced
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
            public void onRenderedFirstFrame() {
                DalvikMediaView.setShutter(view, false);
            }

            @Override
            public void onCues(CueGroup cueGroup) {
                DalvikMediaView.setCues(view, cueGroup.cues);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                nativeError(handle, errorType(error.errorCode), error.getErrorCodeName() + ": " + error.getMessage());
            }

            // After the single callbacks of a change: the state fact, the screen and the time loop
            @Override
            public void onEvents(Player exoPlayer, Player.Events events) {
                int fact = fact(player);
                if (fact != lastFact) {
                    lastFact = fact;
                    nativeState(handle, fact);
                    if (fact == 0) {
                        sendTimes(true);
                    }
                }
                SurfaceView surface = DalvikMediaView.surface(view);
                if (surface != null) {
                    surface.setKeepScreenOn(player.isPlaying());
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
        long handle; // the image's, passed by every upcall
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

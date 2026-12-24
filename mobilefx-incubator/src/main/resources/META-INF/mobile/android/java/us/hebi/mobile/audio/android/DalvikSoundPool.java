package us.hebi.mobile.audio.android;

import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.SoundPool;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

/**
 * The SoundPool shared by all SoundClips. The image calls it through JNI (mobile_sound_clip.c) on any thread.
 * Plays and stops run on the sound thread. SoundPool does not report the end of a stream, so the end is
 * estimated from the duration of the sound.
 *
 * @author Florian Enner
 * @since 9 Dec 2026
 */
public final class DalvikSoundPool {

    // Blocks until the sound is decoded, since a play before that fails. Returns 0 if it could not be decoded
    static int load(String path) {
        SoundPool pool = getPool();
        int sound = pool.load(path, 1);
        if (sound == 0) {
            Log.w(TAG, "SoundPool did not load " + path);
            return 0;
        }
        int status;
        boolean interrupted = false;
        synchronized (lock) {
            while (!statuses.containsKey(sound)) {
                try {
                    lock.wait();
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            status = statuses.remove(sound);
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        if (status != 0) {
            Log.w(TAG, "SoundPool did not decode " + path + ", status " + status);
            pool.unload(sound);
            return 0;
        }
        long duration = readDurationMillis(path);
        synchronized (lock) {
            durations.put(sound, duration);
        }
        return sound;
    }

    // SoundPool's play takes milliseconds, so it runs on the sound thread. Plays start in the order of the calls
    static void play(int sound, double left, double right, int priority, int loop, double rate) {
        SoundPool pool = getPool();
        int stopped;
        synchronized (lock) {
            pending.merge(sound, 1, Integer::sum);
            stopped = stops.getOrDefault(sound, 0);
        }
        handler.post(() -> start(pool, sound, stopped, left, right, priority, loop, rate));
    }

    // Runs on the sound thread. Does not play if the sound was stopped after the play call
    private static void start(SoundPool pool, int sound, int stopped, double left, double right, int priority, int loop, double rate) {
        synchronized (lock) {
            if (stops.getOrDefault(sound, 0) != stopped) {
                return;
            }
        }
        int stream = pool.play(sound, (float) left, (float) right, priority, loop, (float) rate);
        boolean stop;
        synchronized (lock) {
            stop = stops.getOrDefault(sound, 0) != stopped;
            if (!stop) {
                pending.merge(sound, -1, Integer::sum);
                if (stream != 0) {
                    long now = SystemClock.uptimeMillis();
                    long end = loop < 0 ? Long.MAX_VALUE : now + (long) (durations.getOrDefault(sound, 0L) * (loop + 1) / rate);
                    List<Stream> playing = streams.computeIfAbsent(sound, key -> new ArrayList<>());
                    playing.removeIf(remembered -> remembered.end <= now);
                    if (playing.size() == MAX_STREAMS) {
                        playing.remove(0);
                    }
                    playing.add(new Stream(stream, end));
                }
            }
        }
        if (stream == 0) {
            Log.w(TAG, "SoundPool did not play sound " + sound);
        } else if (stop) {
            pool.stop(stream);
        }
    }

    // isPlaying is false right away. The streams stop on the sound thread, after the plays queued earlier
    static void stop(int sound) {
        SoundPool pool = getPool();
        List<Stream> playing = forget(sound);
        if (playing != null) {
            handler.post(() -> {
                for (Stream stream : playing) {
                    pool.stop(stream.id);
                }
            });
        }
    }

    // Also true for a play that is still queued
    static boolean isPlaying(int sound) {
        synchronized (lock) {
            if (pending.getOrDefault(sound, 0) > 0) {
                return true;
            }
            List<Stream> playing = streams.get(sound);
            if (playing == null) {
                return false;
            }
            long now = SystemClock.uptimeMillis();
            playing.removeIf(stream -> stream.end <= now);
            return !playing.isEmpty();
        }
    }

    static void unload(int sound) {
        SoundPool pool = getPool();
        List<Stream> playing = forget(sound);
        synchronized (lock) {
            durations.remove(sound);
        }
        handler.post(() -> {
            if (playing != null) {
                for (Stream stream : playing) {
                    pool.stop(stream.id);
                }
            }
            pool.unload(sound);
            synchronized (lock) {
                stops.remove(sound);
            }
        });
    }

    // Returns the remembered streams of a sound, or null. Plays that are still queued will not start
    private static List<Stream> forget(int sound) {
        synchronized (lock) {
            stops.merge(sound, 1, Integer::sum);
            pending.remove(sound);
            return streams.remove(sound);
        }
    }

    // Called on the sound thread
    private static void onLoaded(SoundPool pool, int sound, int status) {
        synchronized (lock) {
            statuses.put(sound, status);
            lock.notifyAll();
        }
    }

    // In milliseconds, 0 if the file has no duration
    private static long readDurationMillis(String path) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(path);
            String duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return duration == null ? 0 : Long.parseLong(duration);
        } catch (RuntimeException e) {
            Log.w(TAG, "no duration of " + path, e);
            return 0;
        } finally {
            try {
                retriever.release();
            } catch (IOException e) {
                Log.w(TAG, "MediaMetadataRetriever did not release", e);
            }
        }
    }

    // SoundPool reports a finished load on the Looper of the thread that set the listener, or on the main Looper.
    // A load on Android's main thread would then wait for itself, so the listener is set on the sound thread
    private static synchronized SoundPool getPool() {
        if (pool != null) {
            return pool;
        }
        SoundPool created = new SoundPool.Builder()
                .setMaxStreams(MAX_STREAMS)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        HandlerThread thread = new HandlerThread("mobile-sound");
        thread.start();
        CountDownLatch listening = new CountDownLatch(1);
        Handler posts = new Handler(thread.getLooper());
        posts.post(() -> {
            created.setOnLoadCompleteListener(DalvikSoundPool::onLoaded);
            listening.countDown();
        });
        boolean interrupted = false;
        while (listening.getCount() > 0) {
            try {
                listening.await();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        handler = posts;
        pool = created;
        return created;
    }

    private static final class Stream {

        Stream(int id, long end) {
            this.id = id;
            this.end = end;
        }

        final int id;
        final long end; // on uptimeMillis, Long.MAX_VALUE for a loop

    }

    private DalvikSoundPool() {
    }

    private static final int MAX_STREAMS = 16;
    private static final String TAG = "mobile-sound";
    private static final Object lock = new Object();
    private static SoundPool pool; // made by pool()
    private static volatile Handler handler; // of the sound thread, made by pool()
    private static final Map<Integer, Integer> pending = new HashMap<>(); // queued plays per sound
    private static final Map<Integer, Integer> stops = new HashMap<>(); // number of stops per sound
    private static final Map<Integer, Integer> statuses = new HashMap<>(); // finished loads that load has not read yet
    private static final Map<Integer, Long> durations = new HashMap<>();
    private static final Map<Integer, List<Stream>> streams = new HashMap<>(); // started streams per sound

}

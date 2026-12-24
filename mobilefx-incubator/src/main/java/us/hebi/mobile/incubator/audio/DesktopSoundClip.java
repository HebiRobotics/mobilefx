package us.hebi.mobile.incubator.audio;

import javafx.scene.media.AudioClip;
import us.hebi.mobile.platform.MobileServiceException;
import us.hebi.mobile.platform.MobileServiceException.Reason;

import java.io.IOException;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The desktop implementation of SoundClip. Each handle is an AudioClip of javafx-media. Phone images substitute
 * the native methods of SoundClip, so they never reach this class.
 *
 * @author Florian Enner
 * @since 9 Dec 2026
 */
final class DesktopSoundClip {

    static long load(URL source) throws IOException {
        Player player = players.open(source);
        long sound = handles.getAndIncrement();
        loaded.put(sound, player);
        return sound;
    }

    static void play(long sound, double volume, double balance, double rate, double pan, int cycleCount, int priority) {
        Player player = loaded.get(sound);
        if (player != null) {
            player.play(volume, balance, rate, pan, cycleCount, priority);
        }
    }

    static void stop(long sound) {
        Player player = loaded.get(sound);
        if (player != null) {
            player.stop();
        }
    }

    static boolean isPlaying(long sound) {
        Player player = loaded.get(sound);
        return player != null && player.isPlaying();
    }

    static void close(long sound) {
        Player player = loaded.remove(sound);
        if (player != null) {
            player.stop();
        }
    }

    private static Player openAudioClip(URL source) throws IOException {
        try {
            return AudioClipPlayer.open(source);
        } catch (NoClassDefFoundError e) {
            throw new MobileServiceException(Reason.UNAVAILABLE, "SoundClip needs javafx-media on the desktop");
        } catch (RuntimeException e) {
            throw new IOException(source + ": " + e.getMessage(), e);
        }
    }

    private DesktopSoundClip() {
    }

    // A loaded sound. Tests use a fake
    interface Player {

        void play(double volume, double balance, double rate, double pan, int cycleCount, int priority);

        void stop();

        boolean isPlaying();

    }

    // Opens an AudioClip. Tests use a fake
    interface PlayerFactory {

        Player open(URL source) throws IOException;

    }

    static PlayerFactory players = DesktopSoundClip::openAudioClip;

    private static final AtomicLong handles = new AtomicLong(1);
    private static final Map<Long, Player> loaded = new ConcurrentHashMap<>();

    // The only class that uses AudioClip, so a missing javafx-media fails here
    private static final class AudioClipPlayer implements Player {

        static Player open(URL source) {
            return new AudioClipPlayer(new AudioClip(source.toExternalForm()));
        }

        @Override
        public void play(double volume, double balance, double rate, double pan, int cycleCount, int priority) {
            clip.setCycleCount(cycleCount);
            clip.play(volume, balance, rate, pan, priority);
        }

        @Override
        public void stop() {
            clip.stop();
        }

        @Override
        public boolean isPlaying() {
            return clip.isPlaying();
        }

        private AudioClipPlayer(AudioClip clip) {
            this.clip = clip;
        }

        private final AudioClip clip;

    }

}

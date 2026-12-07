package us.hebi.mobilefx.media;

/**
 * Players with a made up native id, which follow only the events handed in, for pages that show one
 *
 * @author Florian Enner
 * @since 7 Dec 2026
 */
public final class FakeMediaPlayers {

    public static MediaPlayer create(String source) {
        return new MediaPlayer(source, 1000);
    }

    public static void ready(MediaPlayer player, long durationMs) {
        player.ready(durationMs);
    }

    public static void time(MediaPlayer player, long positionMs) {
        player.timeChanged(positionMs);
    }

    private FakeMediaPlayers() {
    }

}

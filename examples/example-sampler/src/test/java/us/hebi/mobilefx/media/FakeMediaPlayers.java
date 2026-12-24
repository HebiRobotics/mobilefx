package us.hebi.mobilefx.media;

/**
 * Creates players with a made up native id for tests of pages that show a player. The players only follow the events
 * that a test passes in.
 *
 * @author Florian Enner
 * @since 7 Dec 2026
 */
public final class FakeMediaPlayers {

    public static MediaPlayer create(String source) {
        return new MediaPlayer(source, 1000);
    }

    public static void reportReady(MediaPlayer player, long durationMs) {
        player.handlePrepared(durationMs);
    }

    public static void time(MediaPlayer player, long positionMs) {
        player.handleTimeChanged(positionMs);
    }

    private FakeMediaPlayers() {
    }

}

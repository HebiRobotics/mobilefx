package us.hebi.mobilefx.sampler.apps.video;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Slider;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icon;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.media.MediaPlayer;
import us.hebi.mobilefx.media.MediaView;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Function;

/**
 * Plays the bundled clip (clip.mp4), Apple's HLS sample, or a recording in the video player of the platform
 * (video.css). When the page opens, the bundled clip starts right away, but a recording is paused.
 * <ul>
 * <li>The controls are a play button, a position slider that seeks on release, the time, and a full-screen button. A
 * spinner shows while the video buffers.
 * <li>The overflow menu selects the source, loops the video, and replaces these controls with the native ones.
 * <li>If the video can't be played, the error message shows on top of the video.
 * </ul>
 */
@Reachable(resources = {"video.css", "clip.mp4", "clip-thumb.jpg"})
public final class VideoPage extends Page {

    public VideoPage() {
        this("Video", CLIP, MediaPlayer::new);
        player.play();
    }

    /**
     * Opens a video file of the app, such as a recording from the Native Camera
     */
    public VideoPage(Path file) {
        this("Recording", file.toUri().toString(), MediaPlayer::new);
    }

    // tests pass a different function to create the players
    VideoPage(String title, String source, Function<String, MediaPlayer> players) {
        super(title);
        this.players = players;
        var group = new ToggleGroup();
        bundled.setToggleGroup(group);
        hls.setToggleGroup(group);
        bundled.setSelected(source.equals(CLIP));
        bundled.setOnAction(event -> open(CLIP));
        hls.setOnAction(event -> open(HLS));
        loop.selectedProperty().addListener(obs -> player.setLooping(loop.isSelected()));
        mix.selectedProperty().addListener(obs -> player.setMixWithOthers(mix.isSelected()));
        nativeControls.selectedProperty().addListener(obs -> {
            view.setNativeControls(nativeControls.isSelected());
            view.setInteractive(nativeControls.isSelected());
            controls.setVisible(!nativeControls.isSelected());
        });
        fullscreen.setOnAction(event -> view.enterFullScreen());
        getTopAppBar().getOverflowItems().addAll(bundled, hls, new SeparatorMenuItem(), loop, mix,
                nativeControls, fullscreen, new SeparatorMenuItem(), fit(MediaView.ContentMode.FIT, "Fit"),
                fit(MediaView.ContentMode.CROP, "Crop"), fit(MediaView.ContentMode.STRETCH, "Stretch"));

        // The slider follows the player unless it is dragged. It seeks once it is released, and also after a tap on the
        // track.
        position.valueProperty().addListener(obs -> {
            if (!following && !position.isValueChanging()) {
                player.seek(Duration.seconds(position.getValue()));
            }
            updateTime();
        });
        position.valueChangingProperty().addListener((obs, old, changing) -> {
            if (!changing) {
                player.seek(Duration.seconds(position.getValue()));
            }
        });
        HBox.setHgrow(position, Priority.ALWAYS);
        time.setMinWidth(Region.USE_PREF_SIZE);
        controls.getStyleClass().addAll("video-controls", Styles.DARK_SCHEME, Styles.ON_MEDIA);
        controls.setMaxHeight(Region.USE_PREF_SIZE);
        controls.disableProperty().bind(failed.visibleProperty());
        StackPane.setAlignment(controls, Pos.BOTTOM_CENTER);
        StackPane.setMargin(controls, new Insets(16));

        buffering.getStyleClass().add(Styles.DARK_SCHEME);
        buffering.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        buffering.setMouseTransparent(true);
        buffering.setVisible(false);

        failed.setIcon(Icons.WARNING);
        failed.setTitle("Cannot play");
        failed.setVisible(false);
        view.setContentMode(MediaView.ContentMode.FIT);
        view.setAccessibleText("Video");
        open(source);

        content.getStyleClass().add("video");
        content.getStylesheets().add(STYLESHEET);
        setContent(content);
    }

    @Override
    public void onRemoved() {
        player.close();
        view.close();
    }

    MediaView getView() {
        return view;
    }

    MediaPlayer getPlayer() {
        return player;
    }

    IconButton getPlay() {
        return play;
    }

    Slider getPosition() {
        return position;
    }

    Label getTime() {
        return time;
    }

    IconButton getFullscreen() {
        return fullscreenButton;
    }

    ProgressIndicator getBuffering() {
        return buffering;
    }

    EmptyState getFailed() {
        return failed;
    }

    private RadioMenuItem fit(MediaView.ContentMode fit, String text) {
        var item = new RadioMenuItem(text);
        item.setToggleGroup(fits);
        item.setSelected(fit == view.getContentMode());
        item.setOnAction(event -> view.setContentMode(fit));
        return item;
    }

    // replaces the player with a new one for this source
    private void open(String source) {
        if (player != null) {
            player.playingProperty().removeListener(playingChanged);
            player.bufferingProperty().removeListener(playingChanged);
            player.errorProperty().removeListener(errorChanged);
            player.currentTimeProperty().removeListener(timeChanged);
            player.durationProperty().removeListener(durationChanged);
            player.close();
        }
        player = players.apply(source);
        player.setLooping(loop.isSelected());
        player.setMixWithOthers(mix.isSelected());
        player.playingProperty().addListener(playingChanged);
        player.bufferingProperty().addListener(playingChanged);
        player.errorProperty().addListener(errorChanged);
        player.currentTimeProperty().addListener(timeChanged);
        player.durationProperty().addListener(durationChanged);
        view.setMediaPlayer(player);
        playingChanged.invalidated(null);
        errorChanged.invalidated(null);
        durationChanged.invalidated(null);
        timeChanged.invalidated(null);
    }

    private boolean isPlaying() {
        return player.isPlaying() || player.isBuffering();
    }

    private void updateTime() {
        time.setText(format(position.getValue()) + " / " + format(position.getMax()));
    }

    private static String format(double seconds) {
        int whole = (int) seconds;
        return whole / 60 + ":" + String.format(Locale.ROOT, "%02d", whole % 60);
    }

    private static final String STYLESHEET = VideoPage.class.getResource("video.css").toExternalForm();
    private static final String CLIP = VideoPage.class.getResource("clip.mp4").toExternalForm();
    // The fullscreen icon of Material with the four corners. It is at the end of the video controls on both platforms.
    private static final Icon FULLSCREEN = Icon.ofPath("fullscreen", "Full screen", "M5 9V5h4M15 5h4v4M19 15v4h-4M9 19H5v-4");
    // Apple's public HLS sample
    private static final String HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_16x9/bipbop_16x9_variant.m3u8";

    private final Function<String, MediaPlayer> players;
    private MediaPlayer player;
    private boolean following;
    private final MediaView view = new MediaView();
    private final IconButton play = new IconButton(Icons.PLAY, () -> {
        if (isPlaying()) {
            player.pause();
        } else {
            player.play();
        }
    });
    private final Slider position = new Slider(0, 0, 0);
    private final Label time = new Label();
    private final IconButton fullscreenButton = new IconButton(FULLSCREEN, () -> view.enterFullScreen());
    private final HBox controls = new HBox(play, position, time, fullscreenButton);
    private final ProgressIndicator buffering = new ProgressIndicator();
    private final EmptyState failed = new EmptyState();
    private final StackPane content = new StackPane(view, buffering, failed, controls);
    private final RadioMenuItem bundled = new RadioMenuItem("Bundled clip");
    private final RadioMenuItem hls = new RadioMenuItem("HLS stream");
    private final CheckMenuItem loop = new CheckMenuItem("Loop");
    private final CheckMenuItem mix = new CheckMenuItem("Mix with other audio");
    private final CheckMenuItem nativeControls = new CheckMenuItem("Native controls");
    private final MenuItem fullscreen = new MenuItem("Fullscreen");
    private final ToggleGroup fits = new ToggleGroup();
    private final InvalidationListener playingChanged = obs -> {
        play.setIcon(isPlaying() ? Icons.PAUSE : Icons.PLAY);
        buffering.setVisible(player.isBuffering());
    };
    private final InvalidationListener errorChanged = obs -> {
        var error = player.getError();
        if (error != null) {
            failed.setText(error.getMessage());
        }
        failed.setVisible(error != null);
    };
    private final InvalidationListener durationChanged = obs -> {
        var duration = player.getDuration();
        boolean known = !duration.isUnknown() && !duration.isIndefinite();
        following = true;
        position.setDisable(!known);
        position.setMax(known ? duration.toSeconds() : 0);
        following = false;
        updateTime();
    };
    // Always reads the time, because an invalidation listener gets no more events until the value has been read.
    private final InvalidationListener timeChanged = obs -> {
        double seconds = player.getCurrentTime().toSeconds();
        if (!position.isValueChanging()) {
            following = true;
            position.setValue(seconds);
            following = false;
        }
    };

}

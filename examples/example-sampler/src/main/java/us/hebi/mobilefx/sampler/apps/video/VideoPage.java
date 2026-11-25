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
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.media.MediaPlayer;
import us.hebi.mobilefx.media.MediaView;

import java.nio.file.Path;
import java.util.Locale;

/**
 * A clip of the app's own (clip.mp4) or Apple's HLS sample in the platform's video player, with a play button, a
 * position slider that seeks on release and the time over it (video.css), and a spinner while it buffers. The overflow
 * menu picks the source, loops it and swaps these controls for the platform's, and an error shows its message over the
 * video
 */
@Reachable(resources = {"video.css", "clip.mp4", "clip-thumb.jpg"})
public final class VideoPage extends Page {

    public VideoPage() {
        this("Video", CLIP);
    }

    /**
     * A recording of the app's own, e.g. the Native Camera's
     */
    public VideoPage(Path file) {
        this("Recording", file.toUri().toString());
    }

    private VideoPage(String title, String source) {
        super(title);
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
        fullscreen.setOnAction(event -> view.enterFullscreen());
        getTopAppBar().getOverflowItems().addAll(bundled, hls, new SeparatorMenuItem(), loop, mix,
                nativeControls, fullscreen, new SeparatorMenuItem(), fit(MediaView.Fit.FIT, "Fit"),
                fit(MediaView.Fit.CROP, "Crop"), fit(MediaView.Fit.STRETCH, "Stretch"));

        // follows the player while not dragged and seeks once let go, also after a tap on the track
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
        view.setFit(MediaView.Fit.FIT);
        view.setAccessibleText("Video");
        open(source);

        content.getStyleClass().add("video");
        content.getStylesheets().add(STYLESHEET);
        // the player and the view close with the page, which the sampler makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                player.close();
                view.close();
            }
        });
        setContent(content);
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

    ProgressIndicator getBuffering() {
        return buffering;
    }

    EmptyState getFailed() {
        return failed;
    }

    private RadioMenuItem fit(MediaView.Fit fit, String text) {
        var item = new RadioMenuItem(text);
        item.setToggleGroup(fits);
        item.setSelected(fit == view.getFit());
        item.setOnAction(event -> view.setFit(fit));
        return item;
    }

    // a new player for the source in place of the old one
    private void open(String source) {
        if (player != null) {
            player.playingProperty().removeListener(playingChanged);
            player.bufferingProperty().removeListener(playingChanged);
            player.errorProperty().removeListener(errorChanged);
            player.currentTimeProperty().removeListener(timeChanged);
            player.durationProperty().removeListener(durationChanged);
            player.close();
        }
        player = new MediaPlayer(source);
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
    // Apple's public HLS sample
    private static final String HLS = "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_16x9/bipbop_16x9_variant.m3u8";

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
    private final HBox controls = new HBox(play, position, time);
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
    private final InvalidationListener timeChanged = obs -> {
        if (!position.isValueChanging()) {
            following = true;
            position.setValue(player.getCurrentTime().toSeconds());
            following = false;
        }
    };

}

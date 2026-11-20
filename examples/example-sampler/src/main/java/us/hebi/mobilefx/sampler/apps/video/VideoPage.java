package us.hebi.mobilefx.sampler.apps.video;

import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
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
import us.hebi.mobilefx.media.Media;
import us.hebi.mobilefx.media.MediaPlayer;
import us.hebi.mobilefx.media.MediaView;

import java.util.Locale;

/**
 * A clip of the app's own (clip.mp4) or Apple's HLS sample in the platform's video player, with a play button, a
 * position slider that seeks on release and the time over it (video.css). The overflow menu picks the source and
 * loops it, and an error shows its message over the video
 */
@Reachable(resources = {"video.css", "clip.mp4"})
public final class VideoPage extends Page {

    VideoPage() {
        super("Native Video");
        var group = new ToggleGroup();
        bundled.setToggleGroup(group);
        hls.setToggleGroup(group);
        bundled.setSelected(true);
        bundled.setOnAction(event -> open(CLIP));
        hls.setOnAction(event -> open(HLS));
        loop.selectedProperty().addListener(obs -> player.setCycleCount(loop.isSelected() ? MediaPlayer.INDEFINITE : 1));
        getTopAppBar().getOverflowItems().addAll(bundled, hls, new SeparatorMenuItem(), loop);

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
        controls.getStyleClass().addAll("video-controls", Styles.DARK_SCHEME);
        controls.setMaxHeight(Region.USE_PREF_SIZE);
        controls.disableProperty().bind(failed.visibleProperty());
        StackPane.setAlignment(controls, Pos.BOTTOM_CENTER);
        StackPane.setMargin(controls, new Insets(16));

        failed.setIcon(Icons.WARNING);
        failed.setTitle("Cannot play");
        failed.setVisible(false);
        view.setPreserveRatio(true);
        open(CLIP);

        content.getStyleClass().add("video");
        content.getStylesheets().add(STYLESHEET);
        // the player and the view close with the page, which the sampler makes anew for each visit
        content.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                player.dispose();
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

    EmptyState getFailed() {
        return failed;
    }

    // a new player for the source in place of the old one
    private void open(String source) {
        if (player != null) {
            player.statusProperty().removeListener(statusChanged);
            player.currentTimeProperty().removeListener(timeChanged);
            player.getMedia().durationProperty().removeListener(durationChanged);
            player.dispose();
        }
        player = new MediaPlayer(new Media(source));
        player.setCycleCount(loop.isSelected() ? MediaPlayer.INDEFINITE : 1);
        player.setOnError(() -> {
            failed.setText(player.getError().getMessage());
            failed.setVisible(true);
        });
        player.statusProperty().addListener(statusChanged);
        player.currentTimeProperty().addListener(timeChanged);
        player.getMedia().durationProperty().addListener(durationChanged);
        view.setMediaPlayer(player);
        failed.setVisible(false);
        statusChanged.invalidated(null);
        durationChanged.invalidated(null);
        timeChanged.invalidated(null);
    }

    private boolean isPlaying() {
        var status = player.getStatus();
        return status == MediaPlayer.Status.PLAYING || status == MediaPlayer.Status.STALLED;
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
    private final EmptyState failed = new EmptyState();
    private final StackPane content = new StackPane(view, failed, controls);
    private final RadioMenuItem bundled = new RadioMenuItem("Bundled clip");
    private final RadioMenuItem hls = new RadioMenuItem("HLS stream");
    private final CheckMenuItem loop = new CheckMenuItem("Loop");
    private final InvalidationListener statusChanged = obs -> play.setIcon(isPlaying() ? Icons.PAUSE : Icons.PLAY);
    private final InvalidationListener durationChanged = obs -> {
        var duration = player.getMedia().getDuration();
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

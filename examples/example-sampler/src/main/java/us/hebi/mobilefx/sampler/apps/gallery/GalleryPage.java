package us.hebi.mobilefx.sampler.apps.gallery;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobile.files.MobileFiles;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Album;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Photo;
import us.hebi.mobilefx.sampler.apps.video.VideoPage;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * The Photos & Video demo: the pictures and videos as square thumbnails by album or all in one grid, three columns on
 * a phone and more on wider screens, a video marked with a play badge (gallery.css). A tapped one shows full screen in
 * the PhotoViewer among the others of its grid, a video as its poster with a play button that opens the VideoPage,
 * from which back returns to the poster. The grid runs under the status bar and the home indicator as the Photos
 * app's, the albums or all switch in a menu in the bar
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "gallery.css")
public final class GalleryPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Photos & Video", Icons.IMAGE, new GalleryPage());
        return shell;
    }

    GalleryPage() {
        super("Photos & Video");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var group = new ToggleGroup();
        albums.setToggleGroup(group);
        all.setToggleGroup(group);
        albums.setSelected(true);
        group.selectedToggleProperty().addListener(obs -> fill());
        fill();
        var menu = new MenuButton(null, Icons.FILTER.create(), albums, all);
        menu.getStyleClass().add(Styles.BUTTON_ICON);
        menu.setAccessibleText("Show albums or all");
        getTopAppBar().getActions().add(menu);
        sections.getStylesheets().add(STYLESHEET);
        var scroller = Page.scrollPane(sections);
        setContent(scroller);
        setScroller(scroller);
        setExtendsUnderSystemBars(true);
    }

    RadioMenuItem getAll() {
        return all;
    }

    VBox getSections() {
        return sections;
    }

    PhotoViewer getViewer() {
        return viewer;
    }

    // back from the video, which closed the viewer, on its poster again
    @Override
    public void onShow() {
        if (playing) {
            playing = false;
            viewer.show(sections);
        }
    }

    // a header and a grid for each album, or one grid of all pictures
    private void fill() {
        sections.getChildren().clear();
        if (all.isSelected()) {
            sections.getChildren().add(grid(Albums.photos()));
            return;
        }
        for (Album album : Albums.all()) {
            var header = TextRole.TITLE_3.label(album.name());
            header.setPadding(new Insets(16, 16, 8, 16));
            sections.getChildren().addAll(header, grid(album.photos()));
        }
    }

    // the viewer pages through all of the grid's pictures and videos
    private SquareGrid grid(List<Photo> photos) {
        var grid = new SquareGrid();
        for (int i = 0; i < photos.size(); i++) {
            var photo = photos.get(i);
            var thumbnail = new ImageRegion(photo.thumbnail());
            thumbnail.setAccessibleText(photo.caption());
            Node tile = thumbnail;
            if (photo.video() != null) {
                var badge = new StackPane(Icons.PLAY.create());
                badge.getStyleClass().add("gallery-play");
                tile = new StackPane(thumbnail, badge);
            }
            int index = i;
            var from = tile;
            Gestures.target(tile).onTap(() -> open(photos, index, from));
            grid.getChildren().add(tile);
        }
        return grid;
    }

    // a video as its poster, the only size it has
    private void open(List<Photo> photos, int index, Node from) {
        viewer = new PhotoViewer(photos.stream().map(Photo::full).toList());
        viewer.getStylesheets().add(STYLESHEET);
        viewer.setCaptionFactory(i -> photos.get(i).caption());
        viewer.setOverlayFactory(i -> photos.get(i).video() == null ? null : playButton());
        viewer.setTopBar(bar(viewer, photos));
        viewer.setSelectedIndex(index);
        viewer.show(from);
    }

    // round over the poster; the push closes the viewer, which no page goes over, and back shows it again
    private Node playButton() {
        var play = new IconButton(Icons.PLAY, () -> {
            playing = true;
            getShell().push(new VideoPage());
        });
        play.getStyleClass().add("gallery-viewer-play");
        play.setAccessibleText("Play");
        return play;
    }

    // a close button and the picture's place, as Google Photos' bar has them, and share where the phone has it
    private Node bar(PhotoViewer viewer, List<Photo> photos) {
        var place = new Label();
        place.getStyleClass().add(TextRole.SUBHEADLINE.getStyleClass());
        place.textProperty().bind(Bindings.createStringBinding(
                () -> (viewer.getSelectedIndex() + 1) + " of " + viewer.getImages().size(), viewer.selectedIndexProperty()));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var bar = new HBox(8, new IconButton(Icons.CLOSE, viewer::hide), place, spacer);
        bar.setAlignment(Pos.CENTER_LEFT);
        if (MobileFiles.isAvailable()) {
            var share = new IconButton(Icons.SHARE, () -> share(photos.get(viewer.getSelectedIndex())));
            share.setAccessibleText("Share");
            bar.getChildren().add(share);
        }
        return bar;
    }

    // the picture's or the video's file, copied to the cache where it is one of the app's resources
    private void share(Photo photo) {
        try {
            var url = photo.video() != null ? photo.video() : photo.full().getUrl();
            Path file;
            if (url.startsWith("file:")) {
                file = Path.of(URI.create(url));
            } else {
                file = MobilePlatform.getCacheDirectory().resolve(url.substring(url.lastIndexOf('/') + 1));
                try (var in = URI.create(url).toURL().openStream()) {
                    Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            MobileFiles.shareFiles(List.of(file), photo.caption());
        } catch (IOException | IllegalArgumentException e) {
            new Snackbar("Cannot share: " + e.getMessage()).show(getShell());
        }
    }

    private static final String STYLESHEET = GalleryPage.class.getResource("gallery.css").toExternalForm();
    private final RadioMenuItem albums = new RadioMenuItem("Albums");
    private final RadioMenuItem all = new RadioMenuItem("All");
    private final VBox sections = new VBox();
    private PhotoViewer viewer;
    // the viewer's video plays, back returns to it
    private boolean playing;

}

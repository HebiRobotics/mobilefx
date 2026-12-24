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
 * The Photos &amp; Video pattern: pictures and videos as square thumbnails, either by album or all in one grid
 * (gallery.css).
 * <ul>
 * <li>The grid has three columns on a phone and more on wider screens. Videos have a play badge.
 * <li>A tap opens the picture in a full-screen PhotoViewer, which pages through the other pictures of the same grid.
 * <li>A video shows the poster with a play button that opens the VideoPage. Navigating back returns to the poster.
 * <li>A menu in the app bar switches between the albums and all pictures.
 * </ul>
 * The grid also covers the area under the status bar and the home indicator, like in the Photos app.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@Reachable(resources = "gallery.css")
public final class GalleryPage extends Page {

    public GalleryPage() {
        super("Photos");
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
        var scroller = Page.createScrollPane(sections);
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

    // the video page closed the viewer, so this shows the poster again after navigating back
    @Override
    public void onShow() {
        if (playing) {
            playing = false;
            viewer.show(sections);
        }
    }

    // fills the page with a header and a grid for each album, or with one grid of all pictures
    private void fill() {
        sections.getChildren().clear();
        if (all.isSelected()) {
            sections.getChildren().add(createGrid(Albums.getPhotos()));
            return;
        }
        for (Album album : Albums.getAll()) {
            var header = TextRole.TITLE_3.createLabel(album.name());
            header.setPadding(new Insets(16, 16, 8, 16));
            sections.getChildren().addAll(header, createGrid(album.photos()));
        }
    }

    // the viewer pages through all pictures and videos of the grid
    private SquareGrid createGrid(List<Photo> photos) {
        var grid = new SquareGrid();
        for (int i = 0; i < photos.size(); i++) {
            var photo = photos.get(i);
            var thumbnail = new ImageRegion(photo.getThumbnail());
            thumbnail.setAccessibleText(photo.getCaption());
            Node tile = thumbnail;
            if (photo.getVideo() != null) {
                var badge = new StackPane(Icons.PLAY.create());
                badge.getStyleClass().add("gallery-play");
                tile = new StackPane(thumbnail, badge);
            }
            int index = i;
            var from = tile;
            Gestures.install(tile).onTap(() -> open(photos, index, from));
            grid.getChildren().add(tile);
        }
        return grid;
    }

    // opens the viewer at this picture. Videos only have a poster image.
    private void open(List<Photo> photos, int index, Node from) {
        viewer = new PhotoViewer(photos.stream().map(Photo::getFullImage).toList());
        viewer.getStylesheets().add(STYLESHEET);
        viewer.setCaptionFactory(i -> photos.get(i).getCaption());
        viewer.setOverlayFactory(i -> photos.get(i).getVideo() == null ? null : createPlayButton());
        viewer.setTopBar(createTopBar(viewer, photos));
        viewer.setSelectedIndex(index);
        viewer.show(from);
    }

    // The round play button over the poster. A pushed page can't cover the viewer, so the push closes the viewer, and
    // navigating back opens it again.
    private Node createPlayButton() {
        var play = new IconButton(Icons.PLAY, () -> {
            playing = true;
            getShell().push(new VideoPage());
        });
        play.getStyleClass().add("gallery-viewer-play");
        play.setAccessibleText("Play");
        return play;
    }

    // a close button, the position of the picture as in Google Photos, and a share button if the platform can share
    // files
    private Node createTopBar(PhotoViewer viewer, List<Photo> photos) {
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

    // shares the file of the picture or the video. Files inside the app resources are copied to the cache first.
    private void share(Photo photo) {
        try {
            var url = photo.getVideo() != null ? photo.getVideo() : photo.getFullImage().getUrl();
            Path file;
            if (url.startsWith("file:")) {
                file = Path.of(URI.create(url));
            } else {
                file = MobilePlatform.getCacheDirectory().resolve(url.substring(url.lastIndexOf('/') + 1));
                try (var in = URI.create(url).toURL().openStream()) {
                    Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            MobileFiles.shareFiles(List.of(file), photo.getCaption());
        } catch (IOException | IllegalArgumentException e) {
            new Snackbar("Cannot share: " + e.getMessage()).show(getShell());
        }
    }

    private static final String STYLESHEET = GalleryPage.class.getResource("gallery.css").toExternalForm();
    private final RadioMenuItem albums = new RadioMenuItem("Albums");
    private final RadioMenuItem all = new RadioMenuItem("All");
    private final VBox sections = new VBox();
    private PhotoViewer viewer;
    // whether a video from the viewer is playing, so navigating back opens the viewer again
    private boolean playing;

}

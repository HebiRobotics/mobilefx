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
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Album;
import us.hebi.mobilefx.sampler.apps.gallery.Albums.Photo;

import java.util.List;

/**
 * The Gallery demo: the pictures as square thumbnails by album or all in one grid, three columns on a phone and more
 * on wider screens, and a tapped one full screen in the PhotoViewer among the others of its grid. The grid runs under
 * the status bar and the home indicator as the Photos app's, the albums or all switch in a menu in the bar
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public final class GalleryPage extends Page {

    public static Shell create() {
        var shell = new Shell();
        shell.addTab("Photo Viewer", Icons.IMAGE, new GalleryPage());
        return shell;
    }

    GalleryPage() {
        super("Photo Viewer");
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

    private SquareGrid grid(List<Photo> photos) {
        var grid = new SquareGrid();
        for (int i = 0; i < photos.size(); i++) {
            int index = i;
            var thumbnail = new ImageRegion(photos.get(i).thumbnail());
            thumbnail.setAccessibleText(photos.get(i).caption());
            Gestures.target(thumbnail).onTap(() -> open(photos, index, thumbnail));
            grid.getChildren().add(thumbnail);
        }
        return grid;
    }

    private void open(List<Photo> photos, int index, Node from) {
        viewer = new PhotoViewer(photos.stream().map(Photo::full).toList());
        viewer.setCaptionFactory(i -> photos.get(i).caption());
        viewer.setTopBar(bar(viewer));
        viewer.setSelectedIndex(index);
        viewer.show(from);
    }

    // a close button and the picture's place, as Google Photos' bar has them
    private static Node bar(PhotoViewer viewer) {
        var place = new Label();
        place.getStyleClass().add(TextRole.SUBHEADLINE.getStyleClass());
        place.textProperty().bind(Bindings.createStringBinding(
                () -> (viewer.getSelectedIndex() + 1) + " of " + viewer.getImages().size(), viewer.selectedIndexProperty()));
        var bar = new HBox(8, new IconButton(Icons.CLOSE, viewer::hide), place);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private final RadioMenuItem albums = new RadioMenuItem("Albums");
    private final RadioMenuItem all = new RadioMenuItem("All");
    private final VBox sections = new VBox();
    private PhotoViewer viewer;

}

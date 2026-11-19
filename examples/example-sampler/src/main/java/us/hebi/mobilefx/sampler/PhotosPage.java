package us.hebi.mobilefx.sampler;

import javafx.beans.binding.Bindings;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import us.hebi.mobilefx.controls.Gestures;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ImageRegion;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.PhotoViewer;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.TextRole;

import static us.hebi.mobilefx.sampler.SamplerPages.column;
import static us.hebi.mobilefx.sampler.SamplerPages.section;

/**
 * Thumbnails and a zoomable photo viewer
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class PhotosPage {

    // Thumbnails that open the viewer over the whole sampler, and one viewer in a root of its own on the second photo,
    // so the snapshots show it
    static Region create() {
        var photos = SamplePhotos.all();
        var full = new PhotoViewer(photos);
        full.setTopBar(photoBar(full));
        full.setBottomBar(photoActions());
        full.setCaptionFactory(SamplePhotos.captions()::get);
        var grid = new FlowPane(4, 4);
        for (int i = 0; i < photos.size(); i++) {
            int index = i;
            var thumbnail = new ImageRegion(SamplePhotos.thumbnails().get(i));
            thumbnail.setPrefSize(86, 86);
            thumbnail.setStyle("-color-image-region-bg: -color-surface-container-high;");
            thumbnail.setAccessibleText(SamplePhotos.captions().get(i));
            Gestures.target(thumbnail).onTap(() -> {
                full.setSelectedIndex(index);
                full.show(thumbnail);
            });
            grid.getChildren().add(thumbnail);
        }
        full.setThumbnailLookup(grid.getChildren()::get);
        // the viewer over the sampler would stay over the page that comes next
        grid.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                full.hide();
            }
        });
        var shown = new PhotoViewer(photos);
        shown.setTopBar(photoBar(shown));
        shown.setBottomBar(photoActions());
        shown.setCaptionFactory(SamplePhotos.captions()::get);
        shown.setSelectedIndex(1);
        var host = new MobileRoot(new Region());
        host.setPrefHeight(560);
        // a drag down is the viewer's, not the page's
        Scrolling.ownsDrags(host, Orientation.VERTICAL);
        shown.show(host);
        return column(section("Thumbnails"), grid, section("PhotoViewer"), host);
    }

    // a close button and the photo's place, as QLPreviewController's and Google Photos' bars have them
    private static Node photoBar(PhotoViewer viewer) {
        var place = new Label();
        place.getStyleClass().add(TextRole.SUBHEADLINE.getStyleClass());
        place.textProperty().bind(Bindings.createStringBinding(
                () -> (viewer.getSelectedIndex() + 1) + " of " + viewer.getImages().size(), viewer.selectedIndexProperty()));
        var bar = new HBox(8, new IconButton(Icons.CLOSE, viewer::hide), place);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // share at the leading edge and delete at the trailing one, as iOS Photos' toolbar has them
    private static Node photoActions() {
        var space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        return new HBox(new IconButton(Icons.SHARE, () -> {
        }), space, new IconButton(Icons.DELETE, () -> {
        }));
    }

    private PhotosPage() {
    }

}

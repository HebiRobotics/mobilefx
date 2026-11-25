package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * The layers of an open demo while showing: the shell gets the style class show-layers and an overlay with a dashed
 * outline around each native view and a tag on the first JavaFX surface over them, made in events and placed after
 * each layout (catalog-apps.css)
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class ShowLayers {

    ShowLayers(Shell shell, List<String> surfaces) {
        this.shell = shell;
        this.surfaces = surfaces;
        overlay.getStyleClass().add("layers");
        overlay.getStylesheets().add(CatalogApps.STYLESHEET);
        overlay.setMouseTransparent(true);
        showing.addListener((obs, old, on) -> show(on));
    }

    BooleanProperty showingProperty() {
        return showing;
    }

    private void show(boolean on) {
        if (on) {
            scene = shell.getScene();
            shell.getStyleClass().add(SHOW_LAYERS);
            var tag = tag("JavaFX");
            tag.setManaged(false);
            overlay.getChildren().add(tag);
            grow();
            shell.getChildren().add(overlay);
            shell.sceneProperty().addListener(left);
            scene.addPostLayoutPulseListener(place);
        } else {
            scene.removePostLayoutPulseListener(place);
            shell.sceneProperty().removeListener(left);
            shell.getChildren().remove(overlay);
            shell.getStyleClass().remove(SHOW_LAYERS);
            overlay.getChildren().clear();
            outlines.clear();
            scene = null;
        }
    }

    // an outline for each native view shown, made outside the layout that places them
    private void grow() {
        growing = false;
        for (int i = outlines.size(), shown = views().size(); i < shown; i++) {
            var outline = new StackPane(tag("Native view"));
            outline.getStyleClass().add("layers-native-view");
            outline.setManaged(false);
            overlay.getChildren().add(outline);
            outlines.add(outline);
        }
    }

    private void place() {
        var views = views();
        if (views.size() > outlines.size() && !growing) {
            // e.g. the Native Camera's preview, shown while the layers are, outlined from the next pulse
            growing = true;
            Platform.runLater(() -> {
                if (scene != null) {
                    grow();
                }
            });
        }
        for (int i = 0; i < outlines.size(); i++) {
            var outline = outlines.get(i);
            outline.setVisible(i < views.size());
            if (i < views.size()) {
                var bounds = bounds(views.get(i));
                outline.resizeRelocate(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
                outline.layout();
            }
        }
        // one tag for all the JavaFX surfaces, on the first one inside its top-left as on a native view
        var surface = surfaces.stream().flatMap(style -> shell.lookupAll("." + style).stream()).filter(this::shown)
                .findFirst().orElse(null);
        var tag = overlay.getChildren().getFirst();
        tag.setVisible(surface != null);
        if (surface != null) {
            var bounds = bounds(surface);
            tag.autosize();
            tag.relocate(bounds.getMinX() + TAG_INSET, bounds.getMinY() + TAG_INSET);
        }
    }

    private List<Node> views() {
        return shell.lookupAll(".native-view").stream().filter(this::shown).toList();
    }

    private Bounds bounds(Node node) {
        return overlay.sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    // visible up to the shell, not on a page behind the current one
    private boolean shown(Node node) {
        for (; node != null && node != shell; node = node.getParent()) {
            if (!node.isVisible()) {
                return false;
            }
        }
        return node == shell;
    }

    private static Tag tag(String text) {
        var tag = new Tag(Tag.Kind.MUTED, text);
        tag.getStyleClass().add("layers-tag");
        return tag;
    }

    private final Shell shell;
    private final List<String> surfaces;
    private final BooleanProperty showing = new SimpleBooleanProperty();
    private final Pane overlay = new Pane();
    private final List<StackPane> outlines = new ArrayList<>();
    private final Runnable place = this::place;
    private final InvalidationListener left = obs -> showing.set(false);
    private Scene scene;
    private boolean growing;

    private static final String SHOW_LAYERS = "show-layers";
    private static final double TAG_INSET = 6;

}

package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Affine;
import javafx.scene.transform.NonInvertibleTransformException;
import javafx.scene.transform.Transform;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The layers of an open demo or pattern while showing. An overlay over the shell has a dashed outline around each
 * native view, and a solid one around each JavaFX surface over them that hugs its visible background or border. A tag
 * marks the first of each kind. The outlines are made in events and placed after each layout (catalog-apps.css).
 * Nothing of it exists while off.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class ShowLayers {

    ShowLayers(Shell shell, List<String> surfaces) {
        this(() -> shell, null, surfaces);
    }

    // a pattern's, in what its shell shows while the page is on it and its tab selected, beside a list or pushed, also
    // under a page it pushed
    ShowLayers(Page page, List<String> surfaces) {
        this(page::getShell, page, surfaces);
    }

    private ShowLayers(Supplier<Shell> shell, Page page, List<String> surfaces) {
        this.shellOf = shell;
        this.page = page;
        this.surfaces = surfaces;
        overlay.getStyleClass().add("layers");
        overlay.getStylesheets().add(CatalogApps.STYLESHEET);
        overlay.setMouseTransparent(true);
        tag.setManaged(false);
        showing.addListener((obs, old, on) -> show(on));
    }

    BooleanProperty showingProperty() {
        return showing;
    }

    private void show(boolean on) {
        if (on) {
            shell = shellOf.get();
            tab = shell.getSelectedTab();
            scene = shell.getScene();
            overlay.getChildren().add(tag);
            grow();
            shell.getChildren().add(overlay);
            shell.sceneProperty().addListener(left);
            scene.addPostLayoutPulseListener(place);
        } else {
            scene.removePostLayoutPulseListener(place);
            shell.sceneProperty().removeListener(left);
            shell.getChildren().remove(overlay);
            overlay.getChildren().clear();
            outlines.clear();
            surfaceOutlines.clear();
            scene = null;
            tab = null;
            shell = null;
        }
    }

    // an outline for each native view and surface shown, made outside the layout that places them, the surfaces' under
    // the tags
    private void grow() {
        growing = false;
        var list = listPane();
        for (int i = outlines.size(), shown = views(list).size(); i < shown; i++) {
            var outline = new StackPane(tag("Native view"));
            outline.getStyleClass().add("layers-native-view");
            outline.setManaged(false);
            overlay.getChildren().add(outline);
            outlines.add(outline);
        }
        for (int i = surfaceOutlines.size(), shown = surfaces(list).size(); i < shown; i++) {
            var outline = new Rectangle();
            outline.getStyleClass().add("layers-surface");
            outline.getTransforms().add(new Affine());
            outline.setManaged(false);
            overlay.getChildren().addFirst(outline);
            surfaceOutlines.add(outline);
        }
    }

    private void place() {
        if (page != null && (page.getShell() != shell || shell.getSelectedTab() != tab)) {
            showing.set(false);
            return;
        }
        var list = listPane();
        var views = views(list);
        var shownSurfaces = surfaces(list);
        if ((views.size() > outlines.size() || shownSurfaces.size() > surfaceOutlines.size()) && !growing) {
            // e.g. the Native Camera's preview or the video's controls, shown while the layers are, outlined from the
            // next pulse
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
        for (int i = 0; i < surfaceOutlines.size(); i++) {
            var outline = surfaceOutlines.get(i);
            outline.setVisible(i < shownSurfaces.size() && hug(outline, shownSurfaces.get(i)));
        }
        // one tag for all the JavaFX surfaces, on the first one inside its top-left as on a native view
        tag.setVisible(!shownSurfaces.isEmpty());
        if (!shownSurfaces.isEmpty()) {
            var bounds = bounds(shownSurfaces.getFirst());
            tag.autosize();
            tag.relocate(bounds.getMinX() + TAG_INSET, bounds.getMinY() + TAG_INSET);
        }
    }

    // Just outside what the surface shows: the largest visible background or border in it, which a skin may draw on a
    // part, else its bounds. It turns with the node, e.g. the camera's horizon. False where nothing of it can be shown.
    private boolean hug(Rectangle outline, Node surface) {
        var shape = new double[5];
        var bounds = surface.getLayoutBounds();
        shape[0] = bounds.getMinX();
        shape[1] = bounds.getMinY();
        shape[2] = bounds.getWidth();
        shape[3] = bounds.getHeight();
        var shaped = new Node[]{surface};
        largestShape(surface, shape, new double[]{-1}, shaped);
        Transform turn;
        try {
            turn = overlay.getLocalToSceneTransform().createInverse().createConcatenation(shaped[0].getLocalToSceneTransform());
        } catch (NonInvertibleTransformException e) {
            return false;
        }
        // changed only when it moved, else every pulse would ask for another
        var affine = (Affine) outline.getTransforms().getFirst();
        if (!sameIn2d(affine, turn)) {
            affine.setToTransform(turn);
        }
        double width = shape[2];
        double height = shape[3];
        // around it, or along a hairline such as a grid's as one solid line
        double outX = width < 2 * OUTLINE_WIDTH ? 0 : OUTLINE_WIDTH / 2;
        double outY = height < 2 * OUTLINE_WIDTH ? 0 : OUTLINE_WIDTH / 2;
        outline.setX(shape[0] - outX);
        outline.setY(shape[1] - outY);
        outline.setWidth(width + 2 * outX);
        outline.setHeight(height + 2 * outY);
        // a pill's radius beyond half its height would make the rectangle an ellipse
        double arc = Math.min(2 * (shape[4] + OUTLINE_WIDTH / 2), Math.min(outline.getWidth(), outline.getHeight()));
        outline.setArcWidth(arc);
        outline.setArcHeight(arc);
        return true;
    }

    // Finds the largest visible background or border in the node. shape gets its x, y, width, height, and corner
    // radius [px] in the coordinates of the region that draws it, area the largest area so far, and shaped that region.
    private void largestShape(Node node, double[] shape, double[] area, Node[] shaped) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Region region) {
            var fill = region.getBackground() == null ? null : region.getBackground().getFills().stream()
                    .filter(candidate -> !Color.TRANSPARENT.equals(candidate.getFill())).findFirst().orElse(null);
            var stroke = region.getBorder() == null ? null : region.getBorder().getStrokes().stream()
                    .filter(candidate -> !Color.TRANSPARENT.equals(candidate.getTopStroke())).findFirst().orElse(null);
            Insets insets = fill != null ? fill.getInsets() : stroke != null ? stroke.getInsets() : null;
            CornerRadii radii = fill != null ? fill.getRadii() : stroke != null ? stroke.getRadii() : null;
            if (insets != null) {
                var bounds = region.getLayoutBounds();
                double width = Math.max(0, bounds.getWidth() - insets.getLeft() - insets.getRight());
                double height = Math.max(0, bounds.getHeight() - insets.getTop() - insets.getBottom());
                if (width * height > area[0]) {
                    area[0] = width * height;
                    shaped[0] = region;
                    shape[0] = bounds.getMinX() + insets.getLeft();
                    shape[1] = bounds.getMinY() + insets.getTop();
                    shape[2] = width;
                    shape[3] = height;
                    shape[4] = radii.getTopLeftHorizontalRadius();
                }
            }
        }
        if (node instanceof Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                largestShape(child, shape, area, shaped);
            }
        }
    }

    private static boolean sameIn2d(Transform a, Transform b) {
        return a.getMxx() == b.getMxx() && a.getMxy() == b.getMxy() && a.getTx() == b.getTx()
                && a.getMyx() == b.getMyx() && a.getMyy() == b.getMyy() && a.getTy() == b.getTy();
    }

    private List<Node> views(Node list) {
        return shell.lookupAll(".native-view").stream().filter(node -> shown(node, list)).toList();
    }

    // the outermost of nested ones, e.g. a control and its skin's part of the same class
    private List<Node> surfaces(Node list) {
        var shown = surfaces.stream().flatMap(style -> shell.lookupAll("." + style).stream()).distinct().filter(node -> shown(node, list)).toList();
        return shown.stream().filter(node -> {
            for (var parent = node.getParent(); parent != null && parent != shell; parent = parent.getParent()) {
                if (shown.contains(parent)) {
                    return false;
                }
            }
            return true;
        }).toList();
    }

    // the list beside a pattern, null without one or for a demo's shell
    private Node listPane() {
        return page != null && shell.getCurrentPage() instanceof ListDetailPage split ? split.getList().getTopAppBar().getParent() : null;
    }

    private Bounds bounds(Node node) {
        return overlay.sceneToLocal(Nodes.sceneBounds(node));
    }

    // visible up to the shell, not on a page behind the current one nor in the list beside a pattern
    private boolean shown(Node node, Node list) {
        for (; node != null && node != shell; node = node.getParent()) {
            if (!node.isVisible() || node == list) {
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

    private final Supplier<Shell> shellOf;
    // a pattern's, null for a demo's shell
    private final Page page;
    private final List<String> surfaces;
    private final BooleanProperty showing = new SimpleBooleanProperty();
    private final Pane overlay = new Pane();
    private final Tag tag = tag("JavaFX");
    private final List<StackPane> outlines = new ArrayList<>();
    private final List<Rectangle> surfaceOutlines = new ArrayList<>();
    private final Runnable place = this::place;
    private final InvalidationListener left = obs -> showing.set(false);
    // while showing: the shell that gets the overlay and whose native views and surfaces it outlines
    private Shell shell;
    private Shell.Tab tab;
    private Scene scene;
    private boolean growing;

    // [px] the tag's inset into a surface or view
    private static final double TAG_INSET = 6;
    // [px] a surface's outline, as layers-surface's stroke
    private static final double OUTLINE_WIDTH = 2;

}

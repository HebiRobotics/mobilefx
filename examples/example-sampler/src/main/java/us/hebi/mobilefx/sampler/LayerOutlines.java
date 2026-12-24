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
 * Shows the layers of an open demo or pattern in an overlay above the shell (catalog-apps.css). Each native view gets a
 * dashed outline with a tag. Each JavaFX surface above the native views gets a solid outline around the visible
 * background or border, and the first one also gets a tag.
 * <p>
 * The outlines are created in events and positioned after each layout. The overlay only exists while the layers are
 * showing.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
final class LayerOutlines {

    LayerOutlines(Shell shell, List<String> surfaces) {
        this(() -> shell, null, surfaces);
    }

    // For a pattern. Outlines what the shell around the page shows. The layers stay on while the page is in the shell
    // and the tab is selected, also if the page is beside a list or has pushed another page.
    LayerOutlines(Page page, List<String> surfaces) {
        this(page::getShell, page, surfaces);
    }

    private LayerOutlines(Supplier<Shell> shell, Page page, List<String> surfaces) {
        this.shellOf = shell;
        this.page = page;
        this.surfaces = surfaces;
        overlay.getStyleClass().add("layers");
        overlay.getStylesheets().add(DemoCards.STYLESHEET);
        overlay.setMouseTransparent(true);
        tag.setManaged(false);
        showing.addListener((obs, old, on) -> {
            if (on) {
                addOverlay();
            } else {
                removeOverlay();
            }
        });
    }

    BooleanProperty showingProperty() {
        return showing;
    }

    private void addOverlay() {
        shell = shellOf.get();
        tab = shell.getSelectedTab();
        scene = shell.getScene();
        overlay.getChildren().add(tag);
        addMissingOutlines();
        shell.getChildren().add(overlay);
        shell.sceneProperty().addListener(left);
        scene.addPostLayoutPulseListener(place);
    }

    private void removeOverlay() {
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

    // Adds the missing outlines for the native views and surfaces that are shown. This happens outside of the layout
    // that positions them. The outlines of the surfaces are below the tags.
    private void addMissingOutlines() {
        growing = false;
        var list = findListPane();
        for (int i = outlines.size(), shown = findNativeViews(list).size(); i < shown; i++) {
            var outline = new StackPane(createTag("Native view"));
            outline.getStyleClass().add("layers-native-view");
            outline.setManaged(false);
            overlay.getChildren().add(outline);
            outlines.add(outline);
        }
        for (int i = surfaceOutlines.size(), shown = findSurfaces(list).size(); i < shown; i++) {
            var outline = new Rectangle();
            outline.getStyleClass().add("layers-surface");
            outline.getTransforms().add(new Affine());
            outline.setManaged(false);
            overlay.getChildren().addFirst(outline);
            surfaceOutlines.add(outline);
        }
    }

    private void placeOutlines() {
        if (page != null && (page.getShell() != shell || shell.getSelectedTab() != tab)) {
            showing.set(false);
            return;
        }
        var list = findListPane();
        var views = findNativeViews(list);
        var shownSurfaces = findSurfaces(list);
        if ((views.size() > outlines.size() || shownSurfaces.size() > surfaceOutlines.size()) && !growing) {
            // views that appear later, such as the preview of the Native Camera or the controls of the video, get an
            // outline in the next pulse
            growing = true;
            Platform.runLater(() -> {
                if (scene != null) {
                    addMissingOutlines();
                }
            });
        }
        for (int i = 0; i < outlines.size(); i++) {
            var outline = outlines.get(i);
            outline.setVisible(i < views.size());
            if (i < views.size()) {
                var bounds = computeBounds(views.get(i));
                outline.resizeRelocate(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
                outline.layout();
            }
        }
        for (int i = 0; i < surfaceOutlines.size(); i++) {
            var outline = surfaceOutlines.get(i);
            outline.setVisible(i < shownSurfaces.size() && fitOutline(outline, shownSurfaces.get(i)));
        }
        // a single tag for all JavaFX surfaces, inside the top left corner of the first one like on a native view
        tag.setVisible(!shownSurfaces.isEmpty());
        if (!shownSurfaces.isEmpty()) {
            var bounds = computeBounds(shownSurfaces.getFirst());
            tag.autosize();
            tag.relocate(bounds.getMinX() + TAG_INSET, bounds.getMinY() + TAG_INSET);
        }
    }

    // Places the outline just outside of what the surface shows. This is the largest visible background or border
    // inside the node, because a skin may draw it on a child, or the bounds if there is none. The outline rotates with
    // the node, e.g., the horizon of the camera. Returns false if nothing can be shown.
    private boolean fitOutline(Rectangle outline, Node surface) {
        var shape = new double[5];
        var bounds = surface.getLayoutBounds();
        shape[0] = bounds.getMinX();
        shape[1] = bounds.getMinY();
        shape[2] = bounds.getWidth();
        shape[3] = bounds.getHeight();
        var shaped = new Node[]{surface};
        findLargestShape(surface, shape, new double[]{-1}, shaped);
        Transform turn;
        try {
            turn = overlay.getLocalToSceneTransform().createInverse().createConcatenation(shaped[0].getLocalToSceneTransform());
        } catch (NonInvertibleTransformException e) {
            return false;
        }
        // only changed if it has moved, because every change requests another pulse
        var affine = (Affine) outline.getTransforms().getFirst();
        if (!isSameIn2d(affine, turn)) {
            affine.setToTransform(turn);
        }
        double width = shape[2];
        double height = shape[3];
        // around the shape, or directly on a hairline such as in a grid, so it becomes a single solid line
        double outX = width < 2 * OUTLINE_WIDTH ? 0 : OUTLINE_WIDTH / 2;
        double outY = height < 2 * OUTLINE_WIDTH ? 0 : OUTLINE_WIDTH / 2;
        outline.setX(shape[0] - outX);
        outline.setY(shape[1] - outY);
        outline.setWidth(width + 2 * outX);
        outline.setHeight(height + 2 * outY);
        // a radius of more than half the height, e.g., of a pill, would turn the rectangle into an ellipse
        double arc = Math.min(2 * (shape[4] + OUTLINE_WIDTH / 2), Math.min(outline.getWidth(), outline.getHeight()));
        outline.setArcWidth(arc);
        outline.setArcHeight(arc);
        return true;
    }

    // Finds the largest visible background or border in the node. shape gets the x, y, width, height, and corner radius
    // [px] in the coordinates of the region that draws it. area holds the largest area so far, and shaped holds that
    // region.
    private void findLargestShape(Node node, double[] shape, double[] area, Node[] shaped) {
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
                findLargestShape(child, shape, area, shaped);
            }
        }
    }

    private static boolean isSameIn2d(Transform a, Transform b) {
        return a.getMxx() == b.getMxx() && a.getMxy() == b.getMxy() && a.getTx() == b.getTx()
                && a.getMyx() == b.getMyx() && a.getMyy() == b.getMyy() && a.getTy() == b.getTy();
    }

    private List<Node> findNativeViews(Node list) {
        return shell.lookupAll(".native-view").stream().filter(node -> isShown(node, list)).toList();
    }

    // only the outermost of nested surfaces, e.g., a control and a part of the skin with the same style class
    private List<Node> findSurfaces(Node list) {
        var shown = surfaces.stream().flatMap(style -> shell.lookupAll("." + style).stream()).distinct().filter(node -> isShown(node, list)).toList();
        return shown.stream().filter(node -> {
            for (var parent = node.getParent(); parent != null && parent != shell; parent = parent.getParent()) {
                if (shown.contains(parent)) {
                    return false;
                }
            }
            return true;
        }).toList();
    }

    // the list beside a pattern, or null if there is no list or for the shell of a demo
    private Node findListPane() {
        return page != null && shell.getCurrentPage() instanceof ListDetailPage split ? split.getList().getTopAppBar().getParent() : null;
    }

    private Bounds computeBounds(Node node) {
        return overlay.sceneToLocal(Nodes.getSceneBounds(node));
    }

    // visible up to the shell, but neither on a page behind the current one nor in the list beside a pattern
    private boolean isShown(Node node, Node list) {
        for (; node != null && node != shell; node = node.getParent()) {
            if (!node.isVisible() || node == list) {
                return false;
            }
        }
        return node == shell;
    }

    private static Tag createTag(String text) {
        var tag = new Tag(Tag.Kind.MUTED, text);
        tag.getStyleClass().add("layers-tag");
        return tag;
    }

    private final Supplier<Shell> shellOf;
    // null for the shell of a demo
    private final Page page;
    private final List<String> surfaces;
    private final BooleanProperty showing = new SimpleBooleanProperty();
    private final Pane overlay = new Pane();
    private final Tag tag = createTag("JavaFX");
    private final List<StackPane> outlines = new ArrayList<>();
    private final List<Rectangle> surfaceOutlines = new ArrayList<>();
    private final Runnable place = this::placeOutlines;
    private final InvalidationListener left = obs -> showing.set(false);
    // only set while showing. The shell gets the overlay and contains the outlined views and surfaces.
    private Shell shell;
    private Shell.Tab tab;
    private Scene scene;
    private boolean growing;

    // [px] the distance of the tag from the corner of a surface or view
    private static final double TAG_INSET = 6;
    // [px] the width of the outline of a surface, same as the stroke of layers-surface
    private static final double OUTLINE_WIDTH = 2;

}

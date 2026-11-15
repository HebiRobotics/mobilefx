package us.hebi.mobilefx.sampler;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.SlowPaths.SlowPath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Outlines what the root shows that a phone draws by a per-frame Prism slow path ({@link SlowPaths}), each with its
 * rule, a debug aid of the settings. It looks again once a page or an overlay that showed, or what a tap moved, stopped
 * moving, never at rest. Outlines stay where the nodes were, e.g. while a page scrolls.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
final class SlowPathsOverlay extends Region {

    SlowPathsOverlay(MobileRoot root) {
        this.root = root;
        getStyleClass().add("slow-paths-overlay");
        setMouseTransparent(true);
        setManaged(false);
        showing.addListener((obs, old, on) -> show(on));
    }

    BooleanProperty showingProperty() {
        return showing;
    }

    private void show(boolean on) {
        var scene = root.getScene();
        if (on) {
            root.showOverlay(this);
            scene.addEventFilter(MouseEvent.MOUSE_RELEASED, released);
            layers().forEach(layer -> layer.getChildrenUnmodifiable().addListener(changed));
            scanAfterLayout();
        } else {
            scene.removeEventFilter(MouseEvent.MOUSE_RELEASED, released);
            layers().forEach(layer -> layer.getChildrenUnmodifiable().removeListener(changed));
            watched.forEach(page -> page.removeListener(changed));
            watched.clear();
            getChildren().clear();
            root.hideOverlay(this);
        }
    }

    // the root's overlay layers, all its children but the app
    private List<Parent> layers() {
        return root.getChildrenUnmodifiable().stream()
                .filter(child -> child != root.getContent() && child instanceof Parent)
                .map(Parent.class::cast)
                .toList();
    }

    // after the layout once what shows stopped moving, e.g. a page that slides or fades in, one pulse after its end
    private void scanAfterLayout() {
        var scene = root.getScene();
        if (scanning || scene == null) {
            return;
        }
        scanning = true;
        scene.addPostLayoutPulseListener(new Runnable() {
            @Override
            public void run() {
                var now = placement();
                if (!now.equals(placed)) {
                    placed = now;
                    Platform.requestNextPulse();
                    return;
                }
                scene.removePostLayoutPulseListener(this);
                scanning = false;
                if (showing.get()) {
                    outline();
                }
            }

            private List<Object> placed;

        });
        Platform.requestNextPulse();
    }

    // where the shells' pages and the overlays are and how opaque they show
    private List<Object> placement() {
        var shown = new ArrayList<Node>();
        watched.forEach(page -> shown.add(page.getValue() == null ? null : page.getValue().getContent()));
        layers().forEach(layer -> shown.addAll(layer.getChildrenUnmodifiable()));
        var placement = new ArrayList<Object>();
        for (Node node : shown) {
            if (node != null && node != this) {
                double opacity = 1;
                for (Node parent = node; parent != null; parent = parent.getParent()) {
                    opacity *= parent.isVisible() ? parent.getOpacity() : 0;
                }
                placement.add(node.localToScene(node.getLayoutBounds()));
                placement.add(opacity);
            }
        }
        return placement;
    }

    // the root's content and overlays, without this one
    private void outline() {
        var hits = new ArrayList<SlowPath>();
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child == getParent()) {
                for (Node overlay : getParent().getChildrenUnmodifiable()) {
                    if (overlay != this) {
                        hits.addAll(SlowPaths.find(overlay));
                    }
                }
            } else {
                hits.addAll(SlowPaths.find(child));
            }
        }
        getChildren().clear();
        for (SlowPath hit : hits) {
            var bounds = shown(hit.node());
            if (bounds == null) {
                continue;
            }
            var local = sceneToLocal(bounds);
            var box = new Rectangle(local.getMinX(), local.getMinY(), local.getWidth(), local.getHeight());
            box.setFill(Color.TRANSPARENT);
            box.setStroke(OUTLINE);
            box.setStrokeWidth(1);
            box.setManaged(false);
            var label = new Label(hit.rule());
            label.setStyle("-fx-font-size: 10px; -fx-text-fill: white; -fx-background-color: #D32F2F; -fx-padding: 0 3 0 3;");
            label.setManaged(false);
            label.relocate(local.getMinX(), local.getMinY());
            getChildren().addAll(box, label);
        }
        watch(root);
    }

    // the node's bounds in the scene within the scroll panes above it, null where they hide all of it
    private static Bounds shown(Node node) {
        var bounds = node.localToScene(node.getLayoutBounds());
        for (Node parent = node.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollPane) {
                var viewport = parent.localToScene(parent.getLayoutBounds());
                double minX = Math.max(bounds.getMinX(), viewport.getMinX()), maxX = Math.min(bounds.getMaxX(), viewport.getMaxX());
                double minY = Math.max(bounds.getMinY(), viewport.getMinY()), maxY = Math.min(bounds.getMaxY(), viewport.getMaxY());
                if (minX >= maxX || minY >= maxY) {
                    return null;
                }
                bounds = new BoundingBox(minX, minY, maxX - minX, maxY - minY);
            }
        }
        return bounds;
    }

    // the shells' and splits' pages, which show without a tap too, e.g. from the code
    private void watch(Node node) {
        if (node == this) {
            return;
        }
        if (node instanceof Shell shell) {
            watch(shell.currentPageProperty());
            if (shell.getCurrentPage() instanceof ListDetailPage split) {
                watch(split.detailProperty());
            }
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(this::watch);
        }
    }

    private void watch(ObservableValue<? extends Page> page) {
        if (watched.add(page)) {
            page.addListener(changed);
        }
    }

    @Override
    protected void layoutChildren() {
        for (Node child : getChildren()) {
            if (child instanceof Label label) {
                label.autosize();
            }
        }
    }

    // the outlines are not for a screen reader
    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.CHILDREN) {
            return FXCollections.emptyObservableList();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    private final MobileRoot root;
    private final BooleanProperty showing = new SimpleBooleanProperty(this, "showing");
    private final InvalidationListener changed = obs -> scanAfterLayout();
    private final EventHandler<MouseEvent> released = event -> scanAfterLayout();
    private final Set<ObservableValue<? extends Page>> watched = Collections.newSetFromMap(new WeakHashMap<>());
    private boolean scanning;

    private static final Color OUTLINE = Color.web("#D32F2F");

}

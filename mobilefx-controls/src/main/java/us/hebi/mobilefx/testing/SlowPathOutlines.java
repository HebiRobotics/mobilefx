package us.hebi.mobilefx.testing;

import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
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
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.SlowPaths.SlowPath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Draws an outline around each slow path on the screen and labels it with the name of the rule ({@link SlowPaths}).
 * This is a debugging aid, for example for the developer settings of an app.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public final class SlowPathOutlines {

    /** Creates the outlines for a root. They are hidden until {@link #setShowing} turns them on. */
    public static SlowPathOutlines install(MobileRoot root) {
        return new SlowPathOutlines(root);
    }

    private SlowPathOutlines(MobileRoot root) {
        this.root = root;
        showing.addListener((obs, old, on) -> showOutlines(on));
    }

    /**
     * Whether the outlines are shown. They are redrawn after a tap, and after a page or an overlay stops moving. The
     * outlines stay in place while something moves, and nothing runs while the app is at rest.
     */
    public BooleanProperty showingProperty() {
        return showing;
    }

    public boolean isShowing() {
        return showing.get();
    }

    public void setShowing(boolean value) {
        showing.set(value);
    }

    private void showOutlines(boolean on) {
        if (on) {
            root.showOverlay(layer);
            root.addEventFilter(MouseEvent.MOUSE_RELEASED, released);
            root.contentProperty().addListener(changed);
            root.sceneProperty().addListener(moved);
            layers = findLayers();
            layers.forEach(layer -> layer.getChildrenUnmodifiable().addListener(changed));
            scanAfterLayout();
        } else {
            stopWaiting();
            root.removeEventFilter(MouseEvent.MOUSE_RELEASED, released);
            root.contentProperty().removeListener(changed);
            root.sceneProperty().removeListener(moved);
            layers.forEach(layer -> layer.getChildrenUnmodifiable().removeListener(changed));
            layers = List.of();
            watched.forEach(value -> value.removeListener(changed));
            watched.clear();
            pages.clear();
            scrolled.clear();
            layer.getChildren().clear();
            root.hideOverlay(layer);
        }
    }

    // every child of the root except its content
    private List<Parent> findLayers() {
        return root.getChildrenUnmodifiable().stream()
                .filter(child -> child != root.getContent() && child instanceof Parent)
                .map(Parent.class::cast)
                .toList();
    }

    // Scans one pulse after everything stops moving, such as a page sliding in or a list flinging.
    private void scanAfterLayout() {
        var scene = root.getScene();
        if (waiting != null || scene == null) {
            return;
        }
        waiting = new Runnable() {
            @Override
            public void run() {
                var now = capturePlacement();
                if (!now.equals(placed)) {
                    placed = now;
                    Platform.requestNextPulse();
                    return;
                }
                stopWaiting();
                updateOutlines();
            }

            private List<Object> placed;

        };
        waitingIn = scene;
        scene.addPostLayoutPulseListener(waiting);
        Platform.requestNextPulse();
    }

    private void stopWaiting() {
        if (waiting != null) {
            waitingIn.removePostLayoutPulseListener(waiting);
            waiting = null;
            waitingIn = null;
        }
    }

    // What is compared between pulses: the bounds and opacity of the content, the shell pages, the scroll pane content,
    // and the overlays, plus the list positions
    private List<Object> capturePlacement() {
        var shown = new ArrayList<Node>();
        shown.add(root.getContent());
        pages.forEach(page -> shown.add(page.getValue() == null ? null : page.getValue().getContent()));
        findLayers().forEach(layer -> shown.addAll(layer.getChildrenUnmodifiable()));
        var placement = new ArrayList<Object>();
        for (Node node : scrolled) {
            if (node instanceof ScrollPane pane) {
                shown.add(pane.getContent());
            } else if (node instanceof VirtualFlow<?> list) {
                placement.add(list.getPosition());
            }
        }
        for (Node node : shown) {
            if (node != null && node != layer) {
                double opacity = 1;
                for (Node parent = node; parent != null; parent = parent.getParent()) {
                    opacity *= parent.isVisible() ? parent.getOpacity() : 0;
                }
                placement.add(Nodes.getSceneBounds(node));
                placement.add(opacity);
            }
        }
        return placement;
    }

    // finds the slow paths in the content and in the other overlays
    private void updateOutlines() {
        var hits = new ArrayList<SlowPath>();
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child == layer.getParent()) {
                for (Node overlay : layer.getParent().getChildrenUnmodifiable()) {
                    if (overlay != layer) {
                        hits.addAll(SlowPaths.find(overlay));
                    }
                }
            } else {
                hits.addAll(SlowPaths.find(child));
            }
        }
        layer.getChildren().clear();
        scrolled.clear();
        for (SlowPath hit : hits) {
            var bounds = computeVisibleBounds(hit.node());
            if (bounds == null) {
                continue;
            }
            var local = layer.sceneToLocal(bounds);
            var box = new Rectangle(local.getMinX(), local.getMinY(), local.getWidth(), local.getHeight());
            box.setFill(Color.TRANSPARENT);
            box.setStroke(OUTLINE);
            box.setStrokeWidth(1);
            box.setManaged(false);
            var label = new Label(hit.rule());
            label.setManaged(false);
            label.relocate(local.getMinX(), local.getMinY());
            layer.getChildren().addAll(box, label);
        }
        addListeners(root);
        // a full-screen cover hides what is behind it once it is in place
        root.getChildrenUnmodifiable().forEach(child -> addListener(child.visibleProperty()));
        layers.forEach(layer -> layer.getChildrenUnmodifiable().forEach(overlay -> addListener(overlay.visibleProperty())));
    }

    // the scene bounds of the node clipped to the lists and scroll panes around it, or null when it is out of view
    private static Bounds computeVisibleBounds(Node node) {
        var bounds = Nodes.getSceneBounds(node);
        for (Node parent = node.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof ScrollPane || parent instanceof VirtualFlow<?>) {
                var viewport = Nodes.getSceneBounds(parent);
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

    // Shells and split pages can change pages from code without a tap. Lists and scroll panes keep moving after a
    // release.
    private void addListeners(Node node) {
        if (node == layer) {
            return;
        }
        if (node instanceof ScrollPane || node instanceof VirtualFlow<?>) {
            scrolled.add(node);
        }
        if (node instanceof Shell shell) {
            addPageListener(shell.currentPageProperty());
            if (shell.getCurrentPage() instanceof ListDetailPage split) {
                addPageListener(split.detailProperty());
            }
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(this::addListeners);
        }
    }

    private void addPageListener(ObservableValue<? extends Page> page) {
        pages.add(page);
        addListener(page);
    }

    private void addListener(Observable value) {
        if (watched.add(value)) {
            value.addListener(changed);
        }
    }

    private final MobileRoot root;
    private final Outlines layer = new Outlines();
    private final BooleanProperty showing = new SimpleBooleanProperty(this, "showing");
    private final InvalidationListener changed = obs -> scanAfterLayout();
    private final EventHandler<MouseEvent> released = event -> scanAfterLayout();
    private final InvalidationListener moved = obs -> {
        stopWaiting();
        scanAfterLayout();
    };
    private final Set<Observable> watched = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<ObservableValue<? extends Page>> pages = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<Node> scrolled = new HashSet<>();
    private List<Parent> layers = List.of();
    private Runnable waiting;
    private Scene waitingIn;

    private static final Color OUTLINE = Color.web("#D32F2F");

    private static final class Outlines extends Pane {

        Outlines() {
            getStyleClass().add("slow-path-outlines");
            setMouseTransparent(true);
            setManaged(false);
        }

        @Override
        protected void layoutChildren() {
            for (Node child : getChildren()) {
                if (child instanceof Label label) {
                    label.autosize();
                }
            }
        }

        // screen readers skip the outlines
        @Override
        public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
            if (attribute == AccessibleAttribute.CHILDREN) {
                return FXCollections.emptyObservableList();
            }
            return super.queryAccessibleAttribute(attribute, parameters);
        }

    }

}

package us.hebi.mobile.ui.controls;

import javafx.beans.DefaultProperty;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.SimpleStyleableBooleanProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Skeleton as SwiftUI's redacted(reason: .placeholder): while it is loading, each line of text and each image or icon
 * of its content shows as a rounded fill ("placeholder", with "line" or "image") in its place, and the rest of the
 * content, e.g. cards, rows and separators, as it is. Compose has none, the Android theme adds the shimmer of
 * accompanist's placeholder and Facebook's Shimmer: a highlight ("shimmer") that sweeps over the fills, never under
 * reduced motion. The content stays as it is underneath, so the app fills in placeholder data while loading and
 * the real data after.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Skeleton extends Region {

    public Skeleton() {
        getStyleClass().add("skeleton");
        layer.getStyleClass().add("placeholders");
        layer.setManaged(false);
        layer.setMouseTransparent(true);
        layer.setVisible(false);
        band.getStyleClass().add("shimmer");
        band.setManaged(false);
        band.setVisible(false);
        band.setClip(bandClip);
        layer.getChildren().add(band);
        getChildren().add(layer);
        ObservableValue<Boolean> reducedMotion = sceneProperty()
                .flatMap(scene -> scene.getPreferences().reducedMotionProperty())
                .orElse(false);
        BooleanBinding shimmering = Bindings.createBooleanBinding(() -> isLoading() && isShimmer() && !reducedMotion.getValue(),
                loading, shimmer, reducedMotion);
        loop = new ProgressLoop(this, shimmering, Motion.SHIMMER_CYCLE, this::placeBand);
    }

    public Skeleton(Node content) {
        this();
        setContent(content);
    }

    public final ObjectProperty<Node> contentProperty() {
        return content;
    }

    public final Node getContent() {
        return content.get();
    }

    public final void setContent(Node value) {
        content.set(value);
    }

    /**
     * Whether the content shows as placeholders
     */
    public final BooleanProperty loadingProperty() {
        return loading;
    }

    public final boolean isLoading() {
        return loading.get();
    }

    public final void setLoading(boolean value) {
        loading.set(value);
    }

    /**
     * Whether a highlight sweeps over the placeholders while loading, -mobile-shimmer, by default on Android and not
     * on iOS. Never under reduced motion.
     */
    public final BooleanProperty shimmerProperty() {
        return shimmer;
    }

    public final boolean isShimmer() {
        return shimmer.get();
    }

    public final void setShimmer(boolean value) {
        shimmer.set(value);
    }

    public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
        return CSS_META_DATA;
    }

    @Override
    protected double computeMinWidth(double height) {
        var node = getContent();
        return snappedLeftInset() + (node == null ? 0 : node.minWidth(height)) + snappedRightInset();
    }

    @Override
    protected double computeMinHeight(double width) {
        var node = getContent();
        return snappedTopInset() + (node == null ? 0 : node.minHeight(width)) + snappedBottomInset();
    }

    @Override
    protected double computePrefWidth(double height) {
        var node = getContent();
        return snappedLeftInset() + (node == null ? 0 : node.prefWidth(height)) + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        var node = getContent();
        return snappedTopInset() + (node == null ? 0 : node.prefHeight(width)) + snappedBottomInset();
    }

    // the placeholders after the content, whose text and images are only placed once its own layout ran
    @Override
    protected void layoutChildren() {
        var node = getContent();
        if (node != null) {
            layoutInArea(node, snappedLeftInset(), snappedTopInset(), getWidth() - snappedLeftInset() - snappedRightInset(),
                    getHeight() - snappedTopInset() - snappedBottomInset(), 0, HPos.LEFT, VPos.TOP);
        }
        layer.resizeRelocate(0, 0, getWidth(), getHeight());
        if (isLoading() && node instanceof Parent parent) {
            parent.layout();
        }
        redact();
        band.resize(snapSizeX(Skins.width(band)), getHeight());
        placeBand();
    }

    private void redact() {
        var redacting = new IdentityHashMap<Node, Boolean>();
        var lines = new ArrayList<Bounds>();
        var images = new ArrayList<Bounds>();
        if (isLoading() && getContent() != null) {
            collect(getContent(), redacting, lines, images);
        }
        for (Node node : redacted.keySet()) {
            if (!redacting.containsKey(node)) {
                node.pseudoClassStateChanged(REDACTED, false);
            }
        }
        for (Node node : redacting.keySet()) {
            node.pseudoClassStateChanged(REDACTED, true);
        }
        redacted = redacting;

        int count = lines.size() + images.size();
        while (placeholders.size() < count) {
            var placeholder = new Region();
            placeholder.getStyleClass().add("placeholder");
            placeholder.setManaged(false);
            placeholders.add(placeholder);
            layer.getChildren().add(layer.getChildren().size() - 1, placeholder);
        }
        while (placeholders.size() > count) {
            layer.getChildren().remove(placeholders.remove(placeholders.size() - 1));
        }
        for (int i = 0; i < count; i++) {
            boolean line = i < lines.size();
            var placeholder = placeholders.get(i);
            placeholder.getStyleClass().setAll("placeholder", line ? "line" : "image");
            var bounds = line ? lines.get(i) : images.get(i - lines.size());
            placeholder.resizeRelocate(bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
        }
        // the theme's insets and radii of the fills for the sweep's clip, in this pass already
        layer.applyCss();
        var shapes = new ArrayList<Node>(count);
        for (Region placeholder : placeholders) {
            var drawn = Skins.drawn(placeholder);
            var shape = new Rectangle(placeholder.getLayoutX() + drawn.getMinX(), placeholder.getLayoutY() + drawn.getMinY(),
                    drawn.getWidth(), drawn.getHeight());
            double radius = radius(placeholder, drawn);
            shape.setArcWidth(2 * radius);
            shape.setArcHeight(2 * radius);
            shapes.add(shape);
        }
        bandClip.getChildren().setAll(shapes);
        layer.setVisible(isLoading() && count > 0);
        pseudoClassStateChanged(LOADING, isLoading());
    }

    // the fill's corner within the drawn box, a capsule's at most half its height
    private static double radius(Region placeholder, Bounds drawn) {
        var background = placeholder.getBackground();
        if (background == null || background.getFills().isEmpty()) {
            return 0;
        }
        double radius = background.getFills().get(0).getRadii().getTopLeftHorizontalRadius();
        return Math.min(radius, Math.min(drawn.getWidth(), drawn.getHeight()) / 2);
    }

    // text by its lines, images and icons by their boxes, what is hidden not at all
    private void collect(Node node, Map<Node, Boolean> redacting, List<Bounds> lines, List<Bounds> images) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Text text) {
            String value = text.getText();
            if (value != null && !value.isBlank()) {
                for (Bounds line : lines(text.rangeShape(0, value.length()))) {
                    lines.add(sceneToLocal(text.localToScene(line)));
                }
                redacting.put(node, Boolean.TRUE);
            }
        } else if (node instanceof ImageView || node.getStyleClass().contains("icon")) {
            images.add(sceneToLocal(node.localToScene(node.getLayoutBounds())));
            redacting.put(node, Boolean.TRUE);
        } else if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, redacting, lines, images);
            }
        }
    }

    // the box of each line in a text's range, which starts with a move
    private static List<Bounds> lines(PathElement[] range) {
        var lines = new ArrayList<Bounds>();
        double minX = 0, minY = 0, maxX = 0, maxY = 0;
        boolean open = false;
        for (PathElement element : range) {
            double x, y;
            if (element instanceof MoveTo move) {
                if (open) {
                    lines.add(new BoundingBox(minX, minY, maxX - minX, maxY - minY));
                }
                open = true;
                minX = maxX = move.getX();
                minY = maxY = move.getY();
                continue;
            } else if (element instanceof LineTo to) {
                x = to.getX();
                y = to.getY();
            } else {
                continue;
            }
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        if (open) {
            lines.add(new BoundingBox(minX, minY, maxX - minX, maxY - minY));
        }
        lines.removeIf(line -> line.getWidth() <= 0 || line.getHeight() <= 0);
        return lines;
    }

    // from before the start to past the end in the first part of the cycle, then out of sight until the next
    private void placeBand() {
        boolean running = loop != null && loop.isRunning();
        band.setVisible(running);
        if (running) {
            double sweep = Math.min(1, loop.fraction() / SWEEP_FRACTION);
            band.setTranslateX(-band.getWidth() + sweep * (getWidth() + band.getWidth()));
        }
    }

    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content") {
        private Node old;

        @Override
        protected void invalidated() {
            if (old != null) {
                getChildren().remove(old);
            }
            old = get();
            if (old != null) {
                getChildren().add(0, old);
            }
        }
    };
    private final BooleanProperty loading = new SimpleBooleanProperty(this, "loading") {
        @Override
        protected void invalidated() {
            requestLayout();
        }
    };
    private final StyleableBooleanProperty shimmer = new SimpleStyleableBooleanProperty(SHIMMER, this, "shimmer");
    private final Pane layer = new Pane();
    private final List<Region> placeholders = new ArrayList<>();
    private final Region band = new Region();
    private final Group bandClip = new Group();
    private final ProgressLoop loop;
    private Map<Node, Boolean> redacted = Collections.emptyMap();

    // of the cycle that the highlight takes to cross
    private static final double SWEEP_FRACTION = Motion.SHIMMER.toMillis() / Motion.SHIMMER_CYCLE.toMillis();
    private static final PseudoClass LOADING = PseudoClass.getPseudoClass("loading");
    private static final PseudoClass REDACTED = PseudoClass.getPseudoClass("redacted");

    private static final CssMetaData<Skeleton, Boolean> SHIMMER = new CssMetaData<>("-mobile-shimmer",
            StyleConverter.getBooleanConverter(), false) {
        @Override
        public boolean isSettable(Skeleton skeleton) {
            return !skeleton.shimmer.isBound();
        }

        @Override
        public StyleableProperty<Boolean> getStyleableProperty(Skeleton skeleton) {
            return skeleton.shimmer;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(SHIMMER);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

}

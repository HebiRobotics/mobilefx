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
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.SimpleStyleableObjectProperty;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableBooleanProperty;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableObjectProperty;
import javafx.css.StyleableProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Text;
import us.hebi.graalvm.reachability.annotations.MemberAccess;
import us.hebi.graalvm.reachability.annotations.Reachable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Skeleton as SwiftUI's redacted(reason: .placeholder): while it is loading, each line of text and each image or icon
 * of its content shows as a rounded fill (-mobile-placeholder-fill) in its place, and the rest of the content, e.g.
 * cards, rows and separators, as it is. A line's fill leaves -mobile-line-inset above and below and has corners of
 * -mobile-line-radius, an image's -mobile-image-radius. Compose has none, the Android theme adds the shimmer of
 * accompanist's placeholder and Facebook's Shimmer: a highlight of -mobile-shimmer-color, -mobile-shimmer-width
 * wide and at -mobile-shimmer-opacity, that sweeps over the fills, never under reduced motion. The fills and the
 * shimmer are drawn on a canvas after the layout pass. The content stays as it is underneath, so the app fills in
 * placeholder data while loading and the real data after.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
@DefaultProperty("content")
@Reachable(condition = MobileFXML.class, memberAccess = {MemberAccess.ALL_PUBLIC_CONSTRUCTORS, MemberAccess.ALL_PUBLIC_METHODS})
public class Skeleton extends Region {

    public Skeleton() {
        getStyleClass().add("skeleton");
        canvas.setManaged(false);
        canvas.setMouseTransparent(true);
        canvas.setVisible(false);
        getChildren().add(canvas);
        ObservableValue<Boolean> reducedMotion = sceneProperty()
                .flatMap(scene -> scene.getPreferences().reducedMotionProperty())
                .orElse(false);
        BooleanBinding shimmering = Bindings.createBooleanBinding(() -> isLoading() && isShimmer() && !reducedMotion.getValue(),
                loading, shimmer, reducedMotion);
        loop = new ProgressLoop(this, shimmering, Motion.SHIMMER_CYCLE, this::onFrame);
        LayoutHooks.install(this, this::beforeCss, this::afterLayout);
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

    // the placeholders are drawn after the layout pass, once the content placed its text and images
    @Override
    protected void layoutChildren() {
        var node = getContent();
        if (node != null) {
            layoutInArea(node, snappedLeftInset(), snappedTopInset(), getWidth() - snappedLeftInset() - snappedRightInset(),
                    getHeight() - snappedTopInset() - snappedBottomInset(), 0, HPos.LEFT, VPos.TOP);
        }
        dirty = true;
    }

    // the content's text and images fade before this pulse's CSS pass, those of a skin that it creates in the pass after
    private void beforeCss() {
        if (marking || isLoading() && getContent() instanceof Parent parent && parent.isNeedsLayout()) {
            marking = false;
            redact(collect(null, null));
        }
    }

    private void afterLayout() {
        if (dirty) {
            dirty = false;
            redraw = true;
            place();
        }
        // scrolling moves the skeleton without laying it out
        if (isLoading() && measureVisible()) {
            redraw = true;
        }
        if (redraw) {
            redraw = false;
            draw();
        }
    }

    // The skeleton's part within the scene and the clips above it, e.g. a scroll pane's viewport, in whole pixels, and
    // the size it can grow to there. Whether the part changed.
    private boolean measureVisible() {
        var scene = getScene();
        var bounds = localToScene(getLayoutBounds());
        double minX = 0, minY = 0, maxX = scene.getWidth(), maxY = scene.getHeight();
        for (Node node = this; node != null; node = node.getParent()) {
            if (node.getClip() != null) {
                var clip = node.localToScene(node.getClip().getBoundsInParent());
                minX = Math.max(minX, clip.getMinX());
                minY = Math.max(minY, clip.getMinY());
                maxX = Math.min(maxX, clip.getMaxX());
                maxY = Math.min(maxY, clip.getMaxY());
            }
        }
        var reach = sceneToLocal(new BoundingBox(minX, minY, Math.max(0, maxX - minX), Math.max(0, maxY - minY)));
        reachWidth = Math.min(Math.ceil(reach.getWidth()), Math.ceil(getWidth()));
        reachHeight = Math.min(Math.ceil(reach.getHeight()), Math.ceil(getHeight()));
        minX = Math.max(minX, bounds.getMinX());
        minY = Math.max(minY, bounds.getMinY());
        maxX = Math.min(maxX, bounds.getMaxX());
        maxY = Math.min(maxY, bounds.getMaxY());
        Bounds part = EMPTY;
        if (minX < maxX && minY < maxY) {
            var local = sceneToLocal(new BoundingBox(minX, minY, maxX - minX, maxY - minY));
            double x = Math.max(0, Math.floor(local.getMinX()));
            double y = Math.max(0, Math.floor(local.getMinY()));
            part = new BoundingBox(x, y, Math.ceil(local.getMaxX()) - x, Math.ceil(local.getMaxY()) - y);
        }
        if (part.equals(visible)) {
            return false;
        }
        visible = part;
        return true;
    }

    private void place() {
        var lines = new ArrayList<Bounds>();
        var images = new ArrayList<Bounds>();
        var before = redacted;
        var redacting = collect(lines, images);
        redact(redacting);
        // text and images that came after the CSS pass, e.g. a skin's text or a list's new cells, hide in this frame
        for (Node node : redacting.keySet()) {
            if (!before.containsKey(node)) {
                node.applyCss();
            }
        }
        placeholders.clear();
        double inset = lineInset.get();
        for (Bounds line : lines) {
            placeholders.add(new BoundingBox(line.getMinX(), line.getMinY() + inset, line.getWidth(), line.getHeight() - 2 * inset));
        }
        lineCount = lines.size();
        placeholders.addAll(images);
    }

    // the walk where the content is final, the visible text and images of a loading skeleton
    private Map<Node, Boolean> collect(List<Bounds> lines, List<Bounds> images) {
        var redacting = new IdentityHashMap<Node, Boolean>();
        if (isLoading() && getContent() != null) {
            collect(getContent(), redacting, lines, images);
        }
        return redacting;
    }

    private void redact(Map<Node, Boolean> redacting) {
        for (Node node : redacted.keySet()) {
            if (!redacting.containsKey(node)) {
                node.pseudoClassStateChanged(REDACTED, false);
            }
        }
        for (Node node : redacting.keySet()) {
            node.pseudoClassStateChanged(REDACTED, true);
        }
        redacted = redacting;
    }

    // On a canvas over the visible part only, which a long list would otherwise make many times the screen's size. It
    // grows to what can show at once and keeps that, so scrolling only moves it, and is released when loaded.
    private void draw() {
        var graphics = canvas.getGraphicsContext2D();
        sweeping = isLoading() && loop.isRunning();
        if (!isLoading()) {
            canvas.setWidth(0);
            canvas.setHeight(0);
            visible = EMPTY;
            return;
        }
        canvas.setWidth(Math.max(canvas.getWidth(), Math.max(reachWidth, visible.getWidth())));
        canvas.setHeight(Math.max(canvas.getHeight(), Math.max(reachHeight, visible.getHeight())));
        double left = Math.max(0, Math.min(visible.getMinX(), Math.ceil(getWidth()) - canvas.getWidth()));
        double top = Math.max(0, Math.min(visible.getMinY(), Math.ceil(getHeight()) - canvas.getHeight()));
        canvas.relocate(left, top);
        graphics.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        graphics.save();
        graphics.translate(-left, -top);
        graphics.setFill(placeholderFill.get());
        fillPlaceholders();
        if (sweeping) {
            // from before the start to past the end in the first part of the cycle, then out of sight until the next
            double width = snapSizeX(shimmerWidth.get());
            double sweep = Math.min(1, loop.fraction() / SWEEP_FRACTION);
            double x = -width + sweep * (getWidth() + width);
            graphics.save();
            graphics.setGlobalAlpha(shimmerOpacity.get());
            graphics.setFill(new LinearGradient(x, 0, x + width, 0, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.TRANSPARENT), new Stop(0.5, shimmerColor.get()), new Stop(1, Color.TRANSPARENT)));
            fillPlaceholders();
            graphics.restore();
        }
        graphics.restore();
    }

    // a capsule's corner at most half its height, those off the canvas skipped
    private void fillPlaceholders() {
        var graphics = canvas.getGraphicsContext2D();
        double minX = canvas.getLayoutX(), minY = canvas.getLayoutY();
        double maxX = minX + canvas.getWidth(), maxY = minY + canvas.getHeight();
        for (int i = 0; i < placeholders.size(); i++) {
            var box = placeholders.get(i);
            if (box.getMaxX() < minX || box.getMinX() > maxX || box.getMaxY() < minY || box.getMinY() > maxY) {
                continue;
            }
            double radius = Math.min(i < lineCount ? lineRadius.get() : imageRadius.get(), Math.min(box.getWidth(), box.getHeight()) / 2);
            graphics.fillRoundRect(box.getMinX(), box.getMinY(), box.getWidth(), box.getHeight(), 2 * radius, 2 * radius);
        }
    }

    // text by its lines, images and icons by their boxes, what is hidden not at all; only the nodes without lists
    private void collect(Node node, Map<Node, Boolean> redacting, List<Bounds> lines, List<Bounds> images) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof Text text) {
            String value = text.getText();
            if (value != null && !value.isBlank()) {
                if (lines != null) {
                    for (Bounds line : lines(text.rangeShape(0, value.length()))) {
                        lines.add(sceneToLocal(text.localToScene(line)));
                    }
                }
                redacting.put(node, Boolean.TRUE);
            }
        } else if (node instanceof ImageView || node.getStyleClass().contains("icon")) {
            if (images != null) {
                images.add(sceneToLocal(node.localToScene(node.getLayoutBounds())));
            }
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

    // every frame of the sweep while it runs, whose pulses run the hooks, and once when it starts or stops
    private void onFrame() {
        redraw = true;
        if (loop == null || !loop.isRunning() || !sweeping) {
            requestLayout();
        }
    }

    // a style that changes the drawing, after the pass that set it
    private void restyled() {
        dirty = true;
        requestLayout();
    }

    // the fills as drawn, lines first, for tests
    List<Bounds> placeholders() {
        return isLoading() ? List.copyOf(placeholders) : List.of();
    }

    int lineCount() {
        return isLoading() ? lineCount : 0;
    }

    boolean isSweeping() {
        return isLoading() && sweeping;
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
            canvas.setVisible(get());
            pseudoClassStateChanged(LOADING, get());
            marking = true;
            restyled();
        }
    };
    private final StyleableBooleanProperty shimmer = new SimpleStyleableBooleanProperty(SHIMMER, this, "shimmer");
    private final StyleableObjectProperty<Paint> placeholderFill = new SimpleStyleableObjectProperty<>(PLACEHOLDER_FILL, this,
            "placeholderFill", Color.GRAY) {
        @Override
        protected void invalidated() {
            restyled();
        }
    };
    private final StyleableDoubleProperty lineInset = new Drawn(LINE_INSET, "lineInset");
    private final StyleableDoubleProperty lineRadius = new Drawn(LINE_RADIUS, "lineRadius");
    private final StyleableDoubleProperty imageRadius = new Drawn(IMAGE_RADIUS, "imageRadius");
    private final StyleableDoubleProperty shimmerWidth = new Drawn(SHIMMER_WIDTH, "shimmerWidth");
    private final StyleableDoubleProperty shimmerOpacity = new Drawn(SHIMMER_OPACITY, "shimmerOpacity");
    private final StyleableObjectProperty<Color> shimmerColor = new SimpleStyleableObjectProperty<>(SHIMMER_COLOR, this,
            "shimmerColor", Color.WHITE) {
        @Override
        protected void invalidated() {
            restyled();
        }
    };
    private final Canvas canvas = new Canvas();
    private final List<Bounds> placeholders = new ArrayList<>();
    private final ProgressLoop loop;
    private int lineCount;
    private Bounds visible = EMPTY;
    private double reachWidth, reachHeight;
    private boolean dirty; // the content was laid out or restyled
    private boolean redraw;
    private boolean marking;
    private boolean sweeping;
    private Map<Node, Boolean> redacted = Collections.emptyMap();

    // a size or opacity that the drawing takes from the theme
    private final class Drawn extends SimpleStyleableDoubleProperty {

        Drawn(CssMetaData<Skeleton, Number> metaData, String name) {
            super(metaData, Skeleton.this, name, metaData.getInitialValue(Skeleton.this).doubleValue());
        }

        @Override
        protected void invalidated() {
            restyled();
        }

    }

    // of the cycle that the highlight takes to cross
    private static final double SWEEP_FRACTION = Motion.SHIMMER.toMillis() / Motion.SHIMMER_CYCLE.toMillis();
    private static final Bounds EMPTY = new BoundingBox(0, 0, 0, 0);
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
    private static final CssMetaData<Skeleton, Paint> PLACEHOLDER_FILL = new CssMetaData<>("-mobile-placeholder-fill",
            StyleConverter.getPaintConverter(), Color.GRAY) {
        @Override
        public boolean isSettable(Skeleton skeleton) {
            return !skeleton.placeholderFill.isBound();
        }

        @Override
        public StyleableProperty<Paint> getStyleableProperty(Skeleton skeleton) {
            return skeleton.placeholderFill;
        }
    };
    private static final CssMetaData<Skeleton, Number> LINE_INSET = size("-mobile-line-inset", 3, skeleton -> skeleton.lineInset);
    private static final CssMetaData<Skeleton, Number> LINE_RADIUS = size("-mobile-line-radius", 4, skeleton -> skeleton.lineRadius);
    private static final CssMetaData<Skeleton, Number> IMAGE_RADIUS = size("-mobile-image-radius", 4, skeleton -> skeleton.imageRadius);
    private static final CssMetaData<Skeleton, Number> SHIMMER_WIDTH = size("-mobile-shimmer-width", 160, skeleton -> skeleton.shimmerWidth);
    private static final CssMetaData<Skeleton, Number> SHIMMER_OPACITY = size("-mobile-shimmer-opacity", 0.75, skeleton -> skeleton.shimmerOpacity);
    private static final CssMetaData<Skeleton, Color> SHIMMER_COLOR = new CssMetaData<>("-mobile-shimmer-color",
            StyleConverter.getColorConverter(), Color.WHITE) {
        @Override
        public boolean isSettable(Skeleton skeleton) {
            return !skeleton.shimmerColor.isBound();
        }

        @Override
        public StyleableProperty<Color> getStyleableProperty(Skeleton skeleton) {
            return skeleton.shimmerColor;
        }
    };
    private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

    static {
        var list = new ArrayList<>(Region.getClassCssMetaData());
        list.add(SHIMMER);
        list.add(PLACEHOLDER_FILL);
        list.add(LINE_INSET);
        list.add(LINE_RADIUS);
        list.add(IMAGE_RADIUS);
        list.add(SHIMMER_WIDTH);
        list.add(SHIMMER_OPACITY);
        list.add(SHIMMER_COLOR);
        CSS_META_DATA = Collections.unmodifiableList(list);
    }

    private static CssMetaData<Skeleton, Number> size(String property, double initial,
                                                     Function<Skeleton, StyleableDoubleProperty> field) {
        return new CssMetaData<>(property, StyleConverter.getSizeConverter(), initial) {
            @Override
            public boolean isSettable(Skeleton skeleton) {
                return !field.apply(skeleton).isBound();
            }

            @Override
            public StyleableProperty<Number> getStyleableProperty(Skeleton skeleton) {
                return field.apply(skeleton);
            }
        };
    }

}

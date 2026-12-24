package us.hebi.mobilefx.testing;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.BlendMode;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import us.hebi.mobilefx.controls.MobileTheme;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Finds nodes that are slow to draw on every frame, as described in docs/performance.md. The nodes are checked on the
 * JVM, but the rules match how the phones draw, including the fixes in the native images (RegionEdgeRadii in
 * jfx-static-feature). CSS and layout have to run first. FX thread only.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public final class SlowPaths {

    /**
     * A node that matches a rule. The text is "rule | identity". The identity is the node after the nearest two
     * ancestors that have an ID or a style class.
     */
    public record SlowPath(String rule, Node node) {

        @Override
        public String toString() {
            return rule + " | " + describeNode(node);
        }

    }

    /**
     * Finds the slow paths of the node and the nodes below it, in the order of the scene graph. This covers everything
     * visible in the window and the complete content of scroll panes, also the parts that are scrolled out of view. A
     * node can be in the list several times.
     */
    public static List<SlowPath> find(Node from) {
        if (from.getScene() == null) {
            throw new IllegalStateException("the node is not in a scene, show it and let CSS and layout run first: " + from);
        }
        var hits = new ArrayList<SlowPath>();
        walk(from, from.getScene(), false, false, false, hits);
        return hits;
    }

    /**
     * The names of the rules, each with a description of what the rule catches
     */
    public static Map<String, String> getRules() {
        return RULES;
    }

    /**
     * Throws an AssertionError that lists each slow path and its rule, if there are any
     */
    public static void assertNone(Node from) {
        var hits = find(from);
        if (!hits.isEmpty()) {
            throw new AssertionError("slow paths, see docs/performance.md" + hits.stream()
                    .map(hit -> "\n" + hit + "  (" + RULES.get(hit.rule()) + ")")
                    .collect(Collectors.joining()));
        }
    }

    // Walks what the window shows and the complete content of scroll panes. A node inside a cache that stays still only
    // costs something when the cache is rebuilt. The viewport cache of a scroll pane is rebuilt on every scrolled
    // frame.
    private static void walk(Node node, Scene scene, boolean scrolled, boolean cached, boolean effect, List<SlowPath> hits) {
        if (!node.isVisible() || node.getOpacity() == 0) {
            return;
        }
        if (!scrolled && !node.localToScene(node.getBoundsInLocal()).intersects(0, 0, scene.getWidth(), scene.getHeight())) {
            return;
        }
        boolean viewport = node.getStyleClass().contains("viewport");
        // ScrollingScrollPaneSkin drops the viewport cache on an iPhone. The skin checks the OS, here it is the theme.
        boolean cache = node.isCache() && !(viewport && MobileTheme.getPlatform().isIos());
        boolean still = cached || node.isCache() && !viewport;
        // as in NGNode.renderOpacity, where an effect, a cache, or a clip already applies the opacity
        if (!still && node.getOpacity() < 1 && node.getEffect() == null && node.getClip() == null && overlaps(node)) {
            addHit(hits, "opacity", node);
        }
        if (!cached && node.getBlendMode() != null && node.getBlendMode() != BlendMode.SRC_OVER) {
            addHit(hits, "blend-mode", node);
        }
        if (cache && effect) {
            addHit(hits, "cache-under-effect", node);
        }
        if (!still) {
            if (node.getEffect() != null) {
                addHit(hits, "effect", node);
            }
            var clip = node.getClip();
            if (clip != null && !(clip instanceof Rectangle r && r.getArcWidth() == 0 && r.getArcHeight() == 0)) {
                addHit(hits, "clip", node);
            }
            if (node instanceof Region region) {
                checkRegion(region, hits);
            } else if (node instanceof Text text) {
                if (text.getFont().getSize() * SCALE > FONT_SIZE_LIMIT && !text.getText().isEmpty()) {
                    addHit(hits, "large-text", node);
                }
            } else if (node instanceof Shape shape) {
                checkShape(shape, hits);
            }
        }
        if (node instanceof Parent parent) {
            boolean under = effect || node.getEffect() != null && !still;
            for (Node child : parent.getChildrenUnmodifiable()) {
                walk(child, scene, scrolled || node instanceof ScrollPane, still, under, hits);
            }
        }
    }

    // same as NGNode.hasOverlappingContents. NGRegion returns true for any region
    private static boolean overlaps(Node node) {
        if (node instanceof Region) {
            return true;
        } else if (node instanceof Shape shape) {
            return shape.getFill() != null && shape.getStroke() != null;
        } else if (node instanceof ImageView) {
            return false;
        } else if (node instanceof Parent parent) {
            var children = parent.getChildrenUnmodifiable();
            return children.size() == 1 ? overlaps(children.getFirst()) : !children.isEmpty();
        }
        return true;
    }

    private static void checkRegion(Region region, List<SlowPath> hits) {
        double width = region.getWidth(), height = region.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        var fills = region.getBackground() == null ? List.<BackgroundFill>of() : region.getBackground().getFills();
        for (var fill : fills) {
            var insets = fill.getInsets();
            double w = width - insets.getLeft() - insets.getRight(), h = height - insets.getTop() - insets.getBottom();
            // the native images skip transparent fills (RegionEdgeRadii)
            if (w <= 0 || h <= 0 || fill.getFill() instanceof Color color && color.getOpacity() == 0) {
                continue;
            }
            var radii = normalize(fill.getRadii(), insets, width, height);
            if (region.getShape() == null && !radii.isUniform() && !canDrawAsBands(fill.getFill(), radii, w, h, region)) {
                addHit(hits, "fill-radii", region);
            }
            checkGradientStops(fill.getFill(), region, hits);
        }
        var strokes = region.getBorder() == null ? List.<BorderStroke>of() : region.getBorder().getStrokes().stream()
                .filter(stroke -> !isInvisible(stroke)).toList();
        if (region.getShape() != null) {
            if (!strokes.isEmpty() || !region.isCacheShape() || !fills.stream().allMatch(fill -> fill.getFill() instanceof Color)) {
                addHit(hits, "shape-region", region);
            }
            return;
        }
        for (BorderStroke stroke : strokes) {
            var radii = normalize(stroke.getRadii(), stroke.getInsets(), width, height);
            boolean square = radii.isUniform() && radii.getTopLeftHorizontalRadius() == 0;
            if (isDashed(stroke)) {
                addHit(hits, "dashed-stroke", region);
            } else if (stroke.isStrokeUniform() && !radii.isUniform()) {
                addHit(hits, "border-radii", region);
            } else if (!stroke.isStrokeUniform() && !square) {
                addHit(hits, "per-side-border", region);
            }
        }
    }

    // RegionEdgeRadii draws opaque colors as two overlapping bands if the corners match at the top and at the bottom,
    // or on the left and on the right. If the region is too short for that, the bands are clipped at the seam, which
    // only works while the region is not rotated or skewed.
    private static boolean canDrawAsBands(Paint paint, CornerRadii radii, double w, double h, Region region) {
        if (!(paint instanceof Color color) || color.getOpacity() < 1) {
            return false;
        }
        var tx = region.getLocalToSceneTransform();
        boolean aligned = tx.getMxy() == 0 && tx.getMyx() == 0;
        double top = radii.getTopLeftHorizontalRadius(), bottom = radii.getBottomLeftHorizontalRadius();
        if (isCircular(radii, top, top, bottom, bottom) && 2 * Math.max(top, bottom) <= w && top + bottom <= h
                && (2 * top + bottom <= h && top + 2 * bottom <= h || Math.min(top, bottom) > 0 && aligned)) {
            return true;
        }
        double left = top, right = radii.getTopRightHorizontalRadius();
        return isCircular(radii, left, right, right, left) && 2 * Math.max(left, right) <= h && left + right <= w
                && (2 * left + right <= w && left + 2 * right <= w || Math.min(left, right) > 0 && aligned);
    }

    private static boolean isCircular(CornerRadii radii, double topLeft, double topRight, double bottomRight, double bottomLeft) {
        return radii.getTopLeftHorizontalRadius() == topLeft && radii.getTopLeftVerticalRadius() == topLeft
                && radii.getTopRightHorizontalRadius() == topRight && radii.getTopRightVerticalRadius() == topRight
                && radii.getBottomRightHorizontalRadius() == bottomRight && radii.getBottomRightVerticalRadius() == bottomRight
                && radii.getBottomLeftHorizontalRadius() == bottomLeft && radii.getBottomLeftVerticalRadius() == bottomLeft;
    }

    // the radii that NGRegion draws, as in Region.normalize: percentages of the size, scaled down to fit
    private static CornerRadii normalize(CornerRadii radii, Insets insets, double width, double height) {
        width -= insets.getLeft() + insets.getRight();
        height -= insets.getTop() + insets.getBottom();
        if (width <= 0 || height <= 0) {
            return CornerRadii.EMPTY;
        }
        double tlh = radii.getTopLeftHorizontalRadius() * (radii.isTopLeftHorizontalRadiusAsPercentage() ? width : 1);
        double tlv = radii.getTopLeftVerticalRadius() * (radii.isTopLeftVerticalRadiusAsPercentage() ? height : 1);
        double trv = radii.getTopRightVerticalRadius() * (radii.isTopRightVerticalRadiusAsPercentage() ? height : 1);
        double trh = radii.getTopRightHorizontalRadius() * (radii.isTopRightHorizontalRadiusAsPercentage() ? width : 1);
        double brh = radii.getBottomRightHorizontalRadius() * (radii.isBottomRightHorizontalRadiusAsPercentage() ? width : 1);
        double brv = radii.getBottomRightVerticalRadius() * (radii.isBottomRightVerticalRadiusAsPercentage() ? height : 1);
        double blv = radii.getBottomLeftVerticalRadius() * (radii.isBottomLeftVerticalRadiusAsPercentage() ? height : 1);
        double blh = radii.getBottomLeftHorizontalRadius() * (radii.isBottomLeftHorizontalRadiusAsPercentage() ? width : 1);
        double scale = Math.min(1, Math.min(Math.min(width / (tlh + trh), width / (blh + brh)),
                Math.min(height / (tlv + blv), height / (trv + brv))));
        return new CornerRadii(tlh * scale, tlv * scale, trv * scale, trh * scale, brh * scale, brv * scale, blv * scale, blh * scale,
                false, false, false, false, false, false, false, false);
    }

    private static void checkShape(Shape shape, List<SlowPath> hits) {
        // Prism draws these directly, and all others as a path that CachingShapeRep keeps as a mask
        boolean direct = shape instanceof Rectangle || shape instanceof Circle || shape instanceof Ellipse;
        if (direct && shape.getStroke() != null && !shape.getStrokeDashArray().isEmpty()) {
            addHit(hits, "dashed-stroke", shape);
        } else if (!direct && !canBeMasked(shape)) {
            addHit(hits, "shape-node", shape);
        }
        checkGradientStops(shape.getFill(), shape, hits);
        checkGradientStops(shape.getStroke(), shape, hits);
    }

    // CachingShapeRep.MaskCache.hasRoom: up to 512 device px a side, with the default prism.cacheshapes=complex
    private static boolean canBeMasked(Shape shape) {
        var bounds = shape.localToScene(shape.getBoundsInLocal());
        return bounds.getWidth() * SCALE <= MAX_MASK_DIM && bounds.getHeight() * SCALE <= MAX_MASK_DIM;
    }

    private static void checkGradientStops(Paint paint, Node node, List<SlowPath> hits) {
        int stops = paint instanceof LinearGradient l ? l.getStops().size() : paint instanceof RadialGradient r ? r.getStops().size() : 0;
        if (stops > 12) {
            addHit(hits, "gradient-stops", node);
        }
    }

    private static boolean isInvisible(BorderStroke stroke) {
        return isClear(stroke.getTopStroke(), stroke.getTopStyle()) && isClear(stroke.getRightStroke(), stroke.getRightStyle())
                && isClear(stroke.getBottomStroke(), stroke.getBottomStyle()) && isClear(stroke.getLeftStroke(), stroke.getLeftStyle());
    }

    private static boolean isClear(Paint paint, BorderStrokeStyle style) {
        return style == BorderStrokeStyle.NONE || paint instanceof Color c && c.getOpacity() == 0;
    }

    private static boolean isDashed(BorderStroke stroke) {
        return Stream.of(stroke.getTopStyle(), stroke.getRightStyle(), stroke.getBottomStyle(), stroke.getLeftStyle())
                .anyMatch(style -> style != BorderStrokeStyle.NONE && !style.getDashArray().isEmpty());
    }

    private static void addHit(List<SlowPath> hits, String rule, Node node) {
        hits.add(new SlowPath(rule, node));
    }

    // the class, style classes, and id of the node, after the nearest two ancestors with a style class or an id
    private static String describeNode(Node node) {
        var name = new StringBuilder(node.getClass().getSimpleName());
        node.getStyleClass().forEach(style -> name.append('.').append(style));
        if (node.getId() != null) {
            name.append('#').append(node.getId());
        }
        int ancestors = 0;
        for (Node parent = node.getParent(); parent != null && ancestors < 2; parent = parent.getParent()) {
            if (parent.getId() != null || !parent.getStyleClass().isEmpty()) {
                name.insert(0, (parent.getId() != null ? "#" + parent.getId() : "." + parent.getStyleClass().getFirst()) + " ");
                ancestors++;
            }
        }
        return name.toString();
    }

    private SlowPaths() {
    }

    // the render scale of a phone, prism.fontSizeLimit from MobileFxLauncher, and MAX_MASK_DIM of CachingShapeRep
    private static final double SCALE = 3;
    private static final double FONT_SIZE_LIMIT = 200;
    private static final double MAX_MASK_DIM = 512;

    private static final Map<String, String> RULES = Map.ofEntries(
            Map.entry("fill-radii", "background fills with unequal corner radii that do not pair up as bands"),
            Map.entry("shape-region", "-fx-shape regions with a border, or a fill that is not a color"),
            Map.entry("border-radii", "borders with unequal radii"),
            Map.entry("per-side-border", "per-side styles/colors/widths with rounded corners"),
            Map.entry("dashed-stroke", "dashed or dotted strokes"),
            Map.entry("shape-node", "SVGPath, Path, Polygon, Arc, Line, curves as nodes above 512 device px a side"),
            Map.entry("clip", "clips that are not plain rectangles"),
            Map.entry("effect", "effects on nodes that redraw"),
            Map.entry("cache-under-effect", "cached nodes under an uncached effect"),
            Map.entry("opacity", "opacity < 1 on any region, a parent of several nodes, or a filled and stroked shape"),
            Map.entry("blend-mode", "non-default blend modes"),
            Map.entry("gradient-stops", "gradients with more than 12 stops"),
            Map.entry("large-text", "text above prism.fontSizeLimit device px"));

}

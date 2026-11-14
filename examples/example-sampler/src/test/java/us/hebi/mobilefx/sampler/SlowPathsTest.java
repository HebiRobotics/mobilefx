package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.BlendMode;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Shell;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The nodes that the sampler's pages draw by a per-frame Prism slow path of render-cost.md, after CSS and layout,
 * against the accepted ones in slow-paths.txt, rewritten with -DupdateReference=true. A port of the scene walk of the
 * B.70 census probe.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SlowPathsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(Animations.OFF);
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void noNewSlowPaths() throws Exception {
        var findings = new TreeSet<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
            String os = platform.name().toLowerCase();
            // the tab bar and the catalog once, a page's bar once, then each page's content
            findings.addAll(walk(os, "Catalog", root));
            var split = CatalogTest.split(root);
            var pages = SamplerPages.all();
            for (var page : pages) {
                var detail = FxPlatform.runAndWait(() -> {
                    var shown = Sampler.detail(page);
                    split.showDetail(shown);
                    return shown;
                });
                settle();
                if (page == pages.getFirst()) {
                    findings.addAll(walk(os, "Page bar", detail.getTopAppBar()));
                }
                findings.addAll(walk(os, page.getName(), detail.getContent()));
                if (!page.isDemo()) {
                    continue;
                }
                var demo = FxPlatform.runAndWait(() -> page.openDemo(detail.getScroller()));
                settle();
                findings.addAll(walk(os, page.getName() + " - demo", demo));
                for (Node tab : FxPlatform.runAndWait(() -> furtherTabs(demo))) {
                    String name = page.getName() + " - " + FxPlatform.runAndWait(() -> ((Label) tab.lookup(".label")).getText());
                    FxPlatform.runAndWait(() -> tab.executeAccessibleAction(AccessibleAction.FIRE));
                    settle();
                    findings.addAll(walk(os, name, demo));
                }
                FxPlatform.runAndWait(() -> MobileRoot.of(demo).hideFullScreen(demo));
                settle();
            }
            FxPlatform.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
            settle();
            findings.addAll(walk(os, "Settings", FxPlatform.runAndWait(() -> ((Shell) root.getContent()).getCurrentPage().getContent())));
        }

        Path file = Path.of("src", "test", "resources", "us", "hebi", "mobilefx", "sampler", "slow-paths.txt");
        if (Boolean.getBoolean("updateReference")) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join(System.lineSeparator(), findings) + System.lineSeparator(), StandardCharsets.UTF_8);
            return;
        }
        var accepted = new TreeSet<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        accepted.remove("");
        var added = new TreeSet<>(findings);
        added.removeAll(accepted);
        var gone = new TreeSet<>(accepted);
        gone.removeAll(findings);
        if (!added.isEmpty() || !gone.isEmpty()) {
            fail("slow paths differ from slow-paths.txt, see render-cost.md, rewrite with -DupdateReference=true once accepted"
                    + added.stream().map(line -> "\n+ " + line + "  (" + RULES.get(line.split(" \\| ")[2]) + ")").collect(Collectors.joining())
                    + gone.stream().map(line -> "\n- " + line).collect(Collectors.joining()));
        }
    }

    private static List<String> walk(String platform, String page, Node from) {
        return FxPlatform.runAndWait(() -> {
            var hits = new TreeMap<String, Integer>();
            walk(from, from.getScene(), false, false, false, hits);
            var lines = new ArrayList<String>();
            hits.forEach((hit, count) -> lines.add(platform + " | " + page + " | " + hit + (count > 1 ? " x " + count : "")));
            return lines;
        });
    }

    // what the window shows, and all of a scroll pane's content; a node in a still cache costs only when it rebuilds,
    // a scroll pane's viewport cache rebuilds every scrolled frame
    private static void walk(Node node, Scene scene, boolean scrolled, boolean cached, boolean effect, Map<String, Integer> hits) {
        if (!node.isVisible() || node.getOpacity() == 0) {
            return;
        }
        if (!scrolled && !node.localToScene(node.getBoundsInLocal()).intersects(0, 0, scene.getWidth(), scene.getHeight())) {
            return;
        }
        boolean still = cached || node.isCache() && !node.getStyleClass().contains("viewport");
        if (!cached && node instanceof Parent parent && node.getOpacity() < 1 && !parent.getChildrenUnmodifiable().isEmpty()) {
            hit(hits, "group-opacity", node);
        }
        if (!cached && node.getBlendMode() != null && node.getBlendMode() != BlendMode.SRC_OVER) {
            hit(hits, "blend-mode", node);
        }
        if (node.isCache() && effect) {
            hit(hits, "cache-under-effect", node);
        }
        if (!still) {
            if (node.getEffect() != null) {
                hit(hits, "effect", node);
            }
            var clip = node.getClip();
            if (clip != null && !(clip instanceof Rectangle r && r.getArcWidth() == 0 && r.getArcHeight() == 0)) {
                hit(hits, "clip", node);
            }
            if (node instanceof Region region) {
                region(region, hits);
            } else if (node instanceof Text text) {
                if (text.getFont().getSize() * SCALE > FONT_SIZE_LIMIT && !text.getText().isEmpty()) {
                    hit(hits, "large-text", node);
                }
            } else if (node instanceof Shape shape) {
                shape(shape, hits);
            }
        }
        if (node instanceof Parent parent) {
            boolean under = effect || node.getEffect() != null && !still;
            for (Node child : parent.getChildrenUnmodifiable()) {
                walk(child, scene, scrolled || node instanceof ScrollPane, still, under, hits);
            }
        }
    }

    private static void region(Region region, Map<String, Integer> hits) {
        if (region.getWidth() <= 0 || region.getHeight() <= 0) {
            return;
        }
        var fills = region.getBackground() == null ? List.<BackgroundFill>of() : region.getBackground().getFills();
        for (var fill : fills) {
            if (fill.getFill() instanceof Color color && color.getOpacity() == 0) {
                hit(hits, "transparent-fill", region);
            } else if (region.getShape() == null && !fill.getRadii().isUniform()) {
                hit(hits, "fill-radii", region);
            }
            stops(fill.getFill(), region, hits);
        }
        var strokes = region.getBorder() == null ? List.<BorderStroke>of() : region.getBorder().getStrokes().stream()
                .filter(stroke -> !invisible(stroke)).toList();
        if (region.getShape() != null) {
            if (!strokes.isEmpty() || !region.isCacheShape() || !fills.stream().allMatch(fill -> fill.getFill() instanceof Color)) {
                hit(hits, "shape-region", region);
            }
            return;
        }
        for (BorderStroke stroke : strokes) {
            var radii = stroke.getRadii();
            boolean square = radii.isUniform() && radii.getTopLeftHorizontalRadius() == 0;
            if (dashed(stroke)) {
                hit(hits, "dashed-stroke", region);
            } else if (stroke.isStrokeUniform() && !radii.isUniform()) {
                hit(hits, "border-radii", region);
            } else if (!stroke.isStrokeUniform() && !square) {
                hit(hits, "per-side-border", region);
            }
        }
    }

    private static void shape(Shape shape, Map<String, Integer> hits) {
        boolean simple = shape instanceof Rectangle || shape instanceof Circle || shape instanceof Ellipse || shape instanceof Line;
        if (shape.getStroke() != null && !shape.getStrokeDashArray().isEmpty()) {
            hit(hits, "dashed-stroke", shape);
        } else if (!simple) {
            hit(hits, "shape-node", shape);
        }
        stops(shape.getFill(), shape, hits);
        stops(shape.getStroke(), shape, hits);
    }

    private static void stops(Paint paint, Node node, Map<String, Integer> hits) {
        int stops = paint instanceof LinearGradient l ? l.getStops().size() : paint instanceof RadialGradient r ? r.getStops().size() : 0;
        if (stops > 12) {
            hit(hits, "gradient-stops", node);
        }
    }

    private static boolean invisible(BorderStroke stroke) {
        return clear(stroke.getTopStroke(), stroke.getTopStyle()) && clear(stroke.getRightStroke(), stroke.getRightStyle())
                && clear(stroke.getBottomStroke(), stroke.getBottomStyle()) && clear(stroke.getLeftStroke(), stroke.getLeftStyle());
    }

    private static boolean clear(Paint paint, BorderStrokeStyle style) {
        return style == BorderStrokeStyle.NONE || paint instanceof Color c && c.getOpacity() == 0;
    }

    private static boolean dashed(BorderStroke stroke) {
        return Stream.of(stroke.getTopStyle(), stroke.getRightStyle(), stroke.getBottomStyle(), stroke.getLeftStyle())
                .anyMatch(style -> style != BorderStrokeStyle.NONE && !style.getDashArray().isEmpty());
    }

    private static void hit(Map<String, Integer> hits, String rule, Node node) {
        hits.merge(rule + " | " + identity(node), 1, Integer::sum);
    }

    // the node's class, style classes and id, after the nearest two ancestors with a style class or an id
    private static String identity(Node node) {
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

    private static List<Node> furtherTabs(Shell shell) {
        return Stream.of(".tab-bar .tab", ".rail .tab")
                .flatMap(selector -> shell.lookupAll(selector).stream())
                .skip(1)
                .toList();
    }

    private static void settle() {
        FxPlatform.runAndWait(FxPlatform::finishTransitions);
        FxPlatform.waitForEvents();
    }

    // a phone's render scale, and the launcher's prism.fontSizeLimit (3aef792d)
    private static final double SCALE = 3;
    private static final double FONT_SIZE_LIMIT = 200;

    private static final Map<String, String> RULES = Map.ofEntries(
            Map.entry("transparent-fill", "a transparent fill: -fx-background-color: #{\"null\"}"),
            Map.entry("fill-radii", "background fills with unequal corner radii"),
            Map.entry("shape-region", "-fx-shape regions with a border, or a fill that is not a color"),
            Map.entry("border-radii", "borders with unequal radii"),
            Map.entry("per-side-border", "per-side styles/colors/widths with rounded corners"),
            Map.entry("dashed-stroke", "dashed or dotted strokes"),
            Map.entry("shape-node", "SVGPath, Path, Polygon, Arc, curves as nodes"),
            Map.entry("clip", "clips that are not plain rectangles"),
            Map.entry("effect", "effects on nodes that redraw"),
            Map.entry("cache-under-effect", "no cached children under an uncached effect"),
            Map.entry("group-opacity", "opacity < 1 on a parent"),
            Map.entry("blend-mode", "non-default blend modes"),
            Map.entry("gradient-stops", "gradients with more than 12 stops"),
            Map.entry("large-text", "text above prism.fontSizeLimit device px"));

}

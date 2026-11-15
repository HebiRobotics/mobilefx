package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SceneDialog;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.Find;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The nodes that the sampler's pages draw by a per-frame Prism slow path of docs/performance.md, after CSS and layout,
 * against the accepted ones in slow-paths.txt, rewritten with -DupdateReference=true. Each page also pressed, selected,
 * focused and disabled, and with the dialogs, sheets and menus that it opens, by the lines that these add. The rules
 * follow the phones' pipeline, so the native substitutions count (RegionEdgeRadii). A port of the scene walk of the
 * B.70 census probe.
 *
 * @author Florian Enner
 * @since 14 Nov 2026
 */
public class SlowPathsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void noNewSlowPaths() throws Exception {
        var findings = new TreeSet<String>();
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
            var root = CatalogTest.startSampler(SamplerPages.PHONE_WIDTH, 852);
            String os = platform.name().toLowerCase();
            // the tab bar and the catalog once, a page's bar once, then each page's content
            findings.addAll(walkInStates(os, "Catalog", root));
            var split = CatalogTest.split(root);
            var pages = SamplerPages.all();
            for (var page : pages) {
                var detail = FxTester.runAndWait(() -> {
                    var shown = Sampler.detail(page);
                    split.showDetail(shown);
                    return shown;
                });
                settle();
                if (page == pages.getFirst()) {
                    findings.addAll(walkInStates(os, "Page bar", detail.getTopAppBar()));
                }
                var content = detail.getContent();
                findings.addAll(walkInStates(os, page.getName(), content));
                findings.addAll(overlays(os, page.getName(), root, content));
                if (!page.isDemo()) {
                    continue;
                }
                var demo = FxTester.runAndWait(() -> page.openDemo(detail.getScroller()));
                settle();
                findings.addAll(walkInStates(os, page.getName() + " - demo", demo));
                findings.addAll(overlays(os, page.getName() + " - demo", root, demo));
                for (Node tab : FxTester.runAndWait(() -> furtherTabs(demo))) {
                    String name = page.getName() + " - " + FxTester.runAndWait(() -> ((Label) tab.lookup(".label")).getText());
                    FxTester.runAndWait(() -> tab.executeAccessibleAction(AccessibleAction.FIRE));
                    settle();
                    findings.addAll(walkInStates(os, name, demo));
                }
                FxTester.runAndWait(() -> MobileRoot.of(demo).hideFullScreen(demo));
                settle();
            }
            FxTester.runAndWait(() -> root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE));
            settle();
            findings.addAll(walkInStates(os, "Settings", FxTester.runAndWait(() -> ((Shell) root.getContent()).getCurrentPage().getContent())));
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
            fail("slow paths differ from slow-paths.txt, see docs/performance.md, rewrite with -DupdateReference=true once accepted"
                    + added.stream().map(line -> "\n+ " + line + "  (" + RULES.getOrDefault(line.split(" \\| ")[2], "an overlay the gate opens") + ")").collect(Collectors.joining())
                    + gone.stream().map(line -> "\n- " + line).collect(Collectors.joining()));
        }
    }

    // one node per rule, each firing its own rule only, beside nodes that the phones draw directly
    @Test
    public void everyRuleFires() throws Exception {
        var scene = FxTester.showScene(() -> new Scene(fixture()), SamplerPages.PHONE_WIDTH, 852);
        FxTester.waitForEvents();
        var hits = FxTester.runAndWait(() -> hits(scene.getRoot(), scene));
        FxTester.runAndWait(() -> scene.getWindow().hide());
        var fired = new TreeSet<String>();
        hits.forEach((hit, count) -> {
            String rule = hit.split(" \\| ")[0];
            assertTrue(hit.endsWith("#" + rule), "only the node named after it fires a rule: " + hit);
            fired.add(rule);
        });
        assertEquals(new TreeSet<>(RULES.keySet()), fired);
    }

    private static Region fixture() {
        var fixture = new FlowPane(8, 8);
        fixture.setId("fixture");
        // fills
        fixture.getChildren().add(filled("fill-radii", Color.RED, new CornerRadii(10, 0, 10, 0, false)));
        fixture.getChildren().add(filled("free-bands", Color.RED, new CornerRadii(16, 16, 4, 4, false)));
        fixture.getChildren().add(filled("free-transparent", Color.TRANSPARENT, new CornerRadii(10, 0, 10, 0, false)));
        fixture.getChildren().add(filled("free-pill", Color.RED, new CornerRadii(999)));
        var stops = IntStream.range(0, 13).mapToObj(i -> new Stop(i / 12.0, i % 2 == 0 ? Color.RED : Color.BLUE)).toList();
        fixture.getChildren().add(filled("gradient-stops", new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE, stops), CornerRadii.EMPTY));
        // borders
        fixture.getChildren().add(stroked("border-radii", new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID,
                new CornerRadii(10, 0, 10, 0, false), BorderWidths.DEFAULT)));
        fixture.getChildren().add(stroked("per-side-border", new BorderStroke(Color.BLACK, Color.BLUE, Color.BLACK, Color.BLUE,
                BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID,
                new CornerRadii(8), BorderWidths.DEFAULT, Insets.EMPTY)));
        fixture.getChildren().add(stroked("free-square-sides", new BorderStroke(Color.BLACK, Color.BLUE, Color.BLACK, Color.BLUE,
                BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID, BorderStrokeStyle.SOLID,
                CornerRadii.EMPTY, BorderWidths.DEFAULT, Insets.EMPTY)));
        fixture.getChildren().add(stroked("dashed-stroke", new BorderStroke(Color.BLACK, BorderStrokeStyle.DASHED,
                CornerRadii.EMPTY, BorderWidths.DEFAULT)));
        var shaped = stroked("shape-region", new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, BorderWidths.DEFAULT));
        shaped.setShape(new Circle(10));
        fixture.getChildren().add(shaped);
        var shapedFree = filled("free-shape", Color.RED, CornerRadii.EMPTY);
        shapedFree.setShape(new Circle(10));
        fixture.getChildren().add(shapedFree);
        // shape nodes, a path above 512 device px a side and one the mask cache keeps
        fixture.getChildren().add(path("shape-node", "M0 0 L200 0 L200 20"));
        fixture.getChildren().add(path("free-small-path", "M0 0 L20 0 L20 20"));
        // offscreen passes
        var clipped = filled("clip", Color.RED, CornerRadii.EMPTY);
        clipped.setClip(new Circle(20, 20, 20));
        fixture.getChildren().add(clipped);
        var effect = new StackPane(filled("cache-under-effect", Color.RED, CornerRadii.EMPTY));
        effect.getChildren().getFirst().setCache(true);
        effect.setId("effect");
        effect.setEffect(new DropShadow());
        fixture.getChildren().add(effect);
        var leaf = filled("opacity", Color.RED, CornerRadii.EMPTY);
        leaf.setOpacity(0.5);
        fixture.getChildren().add(leaf);
        var single = new Group(new Rectangle(40, 40, Color.RED));
        single.setId("free-single-child");
        single.setOpacity(0.5);
        fixture.getChildren().add(single);
        var cached = filled("free-cached-opacity", Color.RED, CornerRadii.EMPTY);
        cached.setOpacity(0.5);
        cached.setCache(true);
        fixture.getChildren().add(cached);
        var blended = filled("blend-mode", Color.RED, CornerRadii.EMPTY);
        blended.setBlendMode(BlendMode.MULTIPLY);
        fixture.getChildren().add(blended);
        var large = new Text("Large");
        large.setFont(Font.font(80));
        large.setId("large-text");
        fixture.getChildren().add(large);
        return fixture;
    }

    private static Region filled(String id, Paint paint, CornerRadii radii) {
        var region = new Region();
        region.setId(id);
        region.setPrefSize(100, 40);
        region.setBackground(new Background(new BackgroundFill(paint, radii, Insets.EMPTY)));
        return region;
    }

    private static Region stroked(String id, BorderStroke stroke) {
        var region = new Region();
        region.setId(id);
        region.setPrefSize(100, 40);
        region.setBorder(new Border(stroke));
        return region;
    }

    private static SVGPath path(String id, String content) {
        var path = new SVGPath();
        path.setId(id);
        path.setContent(content);
        path.setFill(null);
        path.setStroke(Color.BLACK);
        return path;
    }

    // The node in its normal look, then in each state by the nodes that this adds, once for all pages as their
    // styles are the same on each
    private static List<String> walkInStates(String platform, String page, Node from) {
        var normal = FxTester.runAndWait(() -> hits(from, from.getScene()));
        var lines = lines(platform, page, normal);
        for (State state : State.values()) {
            var shown = FxTester.runAndWait(() -> {
                var undo = state.apply(from);
                FxTester.layoutPulse(from.getScene());
                var hits = hits(from, from.getScene());
                undo.run();
                return hits;
            });
            added(normal, shown).keySet().forEach(hit -> lines.add(platform + " | [" + state.name().toLowerCase() + "] | " + hit));
        }
        settle();
        return lines;
    }

    // As pseudo-classes for every node of the page at once, which is what the styles see; disabled as itself on the
    // innermost controls but labels, as an app disables a button or a field and not its text or the scroll pane
    private enum State {
        PRESSED("armed", "pressed"),
        SELECTED("selected", "checked"),
        FOCUSED("focused", "focus-visible"),
        DISABLED;

        State(String... pseudoClasses) {
            this.pseudoClasses = Stream.of(pseudoClasses).map(PseudoClass::getPseudoClass).toList();
        }

        Runnable apply(Node from) {
            var undo = new ArrayList<Runnable>();
            apply(from, undo);
            return () -> undo.forEach(Runnable::run);
        }

        // whether the node is or holds a control other than a label
        private boolean apply(Node node, List<Runnable> undo) {
            for (PseudoClass pseudoClass : pseudoClasses) {
                if (!node.getPseudoClassStates().contains(pseudoClass)) {
                    node.pseudoClassStateChanged(pseudoClass, true);
                    undo.add(() -> node.pseudoClassStateChanged(pseudoClass, false));
                }
            }
            boolean holds = false;
            if (node instanceof Parent parent) {
                for (Node child : parent.getChildrenUnmodifiable()) {
                    holds |= apply(child, undo);
                }
            }
            boolean control = node instanceof Control && !(node instanceof Label);
            if (this == DISABLED && control && !holds && !node.isDisable() && !node.disableProperty().isBound()) {
                node.setDisable(true);
                undo.add(() -> node.setDisable(false));
            }
            return holds || control;
        }

        private final List<PseudoClass> pseudoClasses;

    }

    // The overlays that a page opens by its buttons or that the library shows from it, a line each that the gate
    // opened them, so a renamed page or button shows as a missing line
    private static List<String> overlays(String platform, String page, MobileRoot root, Node content) {
        var lines = new ArrayList<String>();
        switch (page) {
            case "Dialogs and snackbars" -> {
                lines.addAll(overlay(platform, page + " + alert", root, () -> fire(content, "Open an alert")));
                lines.addAll(overlay(platform, page + " + prompt", root, () -> fire(content, "Rename")));
                lines.addAll(overlay(platform, page + " + choice dialog", root, () -> SceneDialog.choose(content, "Choose",
                        List.of("One", "Two", "Three"), choice -> {
                        })));
                lines.addAll(overlay(platform, page + " + sheet", root, () -> fire(content, "Chips in a sheet")));
            }
            case "Menus" -> {
                lines.addAll(overlay(platform, page + " + menu", root, () -> ((MenuButton) content.lookup(".list-item .menu-button")).show()));
                lines.addAll(overlay(platform, page + " + context menu", root, () -> fire(content, "Show the menu")));
            }
            case "Shell navigation - demo" -> {
                lines.addAll(overlay(platform, page + " + action sheet", root, () -> fire(content, "Action sheet without a source")));
                lines.addAll(overlay(platform, page + " + bar actions", root, () -> fire(content, "Actions")));
            }
            case "Stacked overlays - demo" -> {
                lines.addAll(overlay(platform, page + " + popover", root, () -> fire(content, "Popover")));
                lines.addAll(overlay(platform, page + " + side sheet", root, () -> fire(content, "Side sheet")));
                lines.addAll(overlay(platform, page + " + dialog with field", root, () -> fire(content, "Dialog with field")));
            }
            default -> {
            }
        }
        var opens = FxTester.runAndWait(() -> content.lookup("#" + SamplerPages.OPEN));
        if (opens != null) {
            lines.addAll(overlay(platform, page + " + popup", root, () -> open(opens)));
        }
        return lines;
    }

    // the whole window with the overlay, by what it adds to the window without it, then closed
    private static List<String> overlay(String platform, String scene, MobileRoot root, Runnable show) {
        var without = FxTester.runAndWait(() -> hits(root, root.getScene()));
        long nodes = FxTester.runAndWait(() -> count(root));
        FxTester.runAndWait(show);
        settle();
        var with = FxTester.runAndWait(() -> {
            assertTrue(!popups().isEmpty() || count(root) > nodes, scene + " shows");
            var all = hits(root, root.getScene());
            for (PopupWindow popup : popups()) {
                hits(popup.getScene().getRoot(), popup.getScene()).forEach((hit, count) -> all.merge(hit, count, Integer::sum));
            }
            return all;
        });
        FxTester.runAndWait(() -> {
            var popups = popups();
            if (popups.isEmpty()) {
                root.back();
            }
            popups.forEach(PopupWindow::hide);
        });
        settle();
        var lines = lines(platform, scene, added(without, with));
        lines.add(platform + " | " + scene + " | opened");
        return lines;
    }

    private static List<PopupWindow> popups() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(PopupWindow.class::cast)
                .toList();
    }

    private static long count(Node node) {
        return 1 + (node instanceof Parent parent ? parent.getChildrenUnmodifiable().stream().mapToLong(SlowPathsTest::count).sum() : 0);
    }

    // the button or row with the text, as a tap or a screen reader fires it
    private static void fire(Node scope, String text) {
        Node node = Find.byText(scope, text);
        while (!(node instanceof ButtonBase || node instanceof ListItem)) {
            node = node.getParent();
        }
        node.executeAccessibleAction(AccessibleAction.FIRE);
    }

    private static void open(Node node) {
        if (node instanceof ComboBoxBase<?> box) {
            box.show();
        } else if (node instanceof ChoiceBox<?> box) {
            box.show();
        } else if (node instanceof MenuButton button) {
            button.show();
        } else {
            throw new IllegalArgumentException("cannot open " + node);
        }
    }

    private static Map<String, Integer> added(Map<String, Integer> before, Map<String, Integer> after) {
        var added = new TreeMap<String, Integer>();
        after.forEach((hit, count) -> {
            if (count > before.getOrDefault(hit, 0)) {
                added.put(hit, count);
            }
        });
        return added;
    }

    private static List<String> lines(String platform, String page, Map<String, Integer> hits) {
        var lines = new ArrayList<String>();
        hits.forEach((hit, count) -> lines.add(platform + " | " + page + " | " + hit + (count > 1 ? " x " + count : "")));
        return lines;
    }

    private static Map<String, Integer> hits(Node from, Scene scene) {
        var hits = new TreeMap<String, Integer>();
        walk(from, scene, false, false, false, hits);
        return hits;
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
        boolean viewport = node.getStyleClass().contains("viewport");
        // ScrollingScrollPaneSkin drops the viewport cache on an iPhone, by OS rather than theme
        boolean cache = node.isCache() && !(viewport && MobileTheme.getPlatform() == MobileOs.IOS);
        boolean still = cached || node.isCache() && !viewport;
        // NGNode.renderOpacity: an effect, a cache or a clip takes the opacity along
        if (!still && node.getOpacity() < 1 && node.getEffect() == null && node.getClip() == null && overlaps(node)) {
            hit(hits, "opacity", node);
        }
        if (!cached && node.getBlendMode() != null && node.getBlendMode() != BlendMode.SRC_OVER) {
            hit(hits, "blend-mode", node);
        }
        if (cache && effect) {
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

    // NGNode.hasOverlappingContents, which NGRegion answers true for any region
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

    private static void region(Region region, Map<String, Integer> hits) {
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
            var radii = normalized(fill.getRadii(), insets, width, height);
            if (region.getShape() == null && !radii.isUniform() && !bands(fill.getFill(), radii, w, h)) {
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
            var radii = normalized(stroke.getRadii(), stroke.getInsets(), width, height);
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

    // RegionEdgeRadii: opaque colors whose radii pair up top and bottom, or left and right, as overlapping bands
    private static boolean bands(Paint paint, CornerRadii radii, double w, double h) {
        if (!(paint instanceof Color color) || color.getOpacity() < 1) {
            return false;
        }
        double top = radii.getTopLeftHorizontalRadius(), bottom = radii.getBottomLeftHorizontalRadius();
        if (circular(radii, top, top, bottom, bottom) && 2 * Math.max(top, bottom) <= w && 2 * top + bottom <= h && top + 2 * bottom <= h) {
            return true;
        }
        double left = top, right = radii.getTopRightHorizontalRadius();
        return circular(radii, left, right, right, left) && 2 * Math.max(left, right) <= h && 2 * left + right <= w && left + 2 * right <= w;
    }

    private static boolean circular(CornerRadii radii, double topLeft, double topRight, double bottomRight, double bottomLeft) {
        return radii.getTopLeftHorizontalRadius() == topLeft && radii.getTopLeftVerticalRadius() == topLeft
                && radii.getTopRightHorizontalRadius() == topRight && radii.getTopRightVerticalRadius() == topRight
                && radii.getBottomRightHorizontalRadius() == bottomRight && radii.getBottomRightVerticalRadius() == bottomRight
                && radii.getBottomLeftHorizontalRadius() == bottomLeft && radii.getBottomLeftVerticalRadius() == bottomLeft;
    }

    // Region.normalize, the radii that NGRegion draws: percentages of the size, scaled down to fit it
    private static CornerRadii normalized(CornerRadii radii, Insets insets, double width, double height) {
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

    private static void shape(Shape shape, Map<String, Integer> hits) {
        // Prism draws these directly, all others as a path that CachingShapeRep keeps as a mask
        boolean direct = shape instanceof Rectangle || shape instanceof Circle || shape instanceof Ellipse;
        if (direct && shape.getStroke() != null && !shape.getStrokeDashArray().isEmpty()) {
            hit(hits, "dashed-stroke", shape);
        } else if (!direct && !masked(shape)) {
            hit(hits, "shape-node", shape);
        }
        stops(shape.getFill(), shape, hits);
        stops(shape.getStroke(), shape, hits);
    }

    // CachingShapeRep.MaskCache.hasRoom: up to 512 device px a side, with the default prism.cacheshapes=complex
    private static boolean masked(Shape shape) {
        var bounds = shape.localToScene(shape.getBoundsInLocal());
        return bounds.getWidth() * SCALE <= MAX_MASK_DIM && bounds.getHeight() * SCALE <= MAX_MASK_DIM;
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
        FxTester.runAndWait(FxTester::finishTransitions);
        FxTester.waitForEvents();
    }

    // a phone's render scale, the launcher's prism.fontSizeLimit (3aef792d) and CachingShapeRep's MAX_MASK_DIM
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
            Map.entry("cache-under-effect", "no cached children under an uncached effect"),
            Map.entry("opacity", "opacity < 1 on any region, a parent of several nodes or a filled and stroked shape"),
            Map.entry("blend-mode", "non-default blend modes"),
            Map.entry("gradient-stops", "gradients with more than 12 stops"),
            Map.entry("large-text", "text above prism.fontSizeLimit device px"));

}

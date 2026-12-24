package us.hebi.mobilefx.sampler;

import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.SlowPaths;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The outlines of the slow paths from the settings. Every slow path of the visible nodes has an outline with the name
 * of the rule. They update once a page or an overlay shows and after a tap, and need no pulses at rest.
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class SlowPathOutlinesTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.FULL));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void outlinesEachSlowPathOfWhatShows() throws Exception {
        var root = CatalogPageTest.startSampler(Samples.PHONE_WIDTH, 852);
        var scene = root.getScene();
        assertNull(root.lookup(".slow-path-outlines"), "none while off");
        toggle(root);
        var split = CatalogPageTest.components(root);

        // pushed, after the page slid in
        var first = slow("clip", "fill-radii");
        split.showDetail(Sampler.createDetailPage(new SamplerPage(Samples.CHECKS, "Slow", "", () -> first)));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("clip", "fill-radii"), rules(first));
        assertEquals(rules(first), outlined(root, first));
        assertEquals(labels(root).size(), boxes(root), "a box per label");

        // at rest no pulse runs
        int[] pulses = {0};
        Runnable counted = () -> pulses[0]++;
        scene.addPostLayoutPulseListener(counted);
        FxTestToolkit.advance(Duration.seconds(2));
        scene.removePostLayoutPulseListener(counted);
        assertEquals(0, pulses[0]);
        assertTrue(FxTestToolkit.isIdle(scene));

        // the page in its place, without a tap
        var second = slow("dashed-stroke");
        split.showDetail(Sampler.createDetailPage(new SamplerPage(Samples.CHECKS, "Slower", "", () -> second)));
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("dashed-stroke"), outlined(root, second));
        assertTrue(labels(root).stream().noneMatch(label -> label.getText().equals("clip")), "the first page's are gone");

        // a change from the code shows after the next tap
        second.getChildren().add(slow("fill-radii").getChildren().getFirst());
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("dashed-stroke"), outlined(root, second));
        FakeTouch.tap(second.getChildren().getFirst());
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("dashed-stroke", "fill-radii"), outlined(root, second));

        // after it moved up from the bottom
        var cover = slow("border-radii");
        root.showFullScreen(cover);
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("border-radii"), outlined(root, cover));
        root.hideFullScreen(cover);
        FxTestToolkit.waitForIdle(scene);

        // an overlay of the app beside the one with the outlines
        var overlay = new Pane(slow("clip"));
        overlay.setPickOnBounds(false);
        root.showOverlay(overlay);
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of("clip"), outlined(root, overlay.getChildren().getFirst()));
        root.hideOverlay(overlay);
        FxTestToolkit.waitForIdle(scene);
        assertEquals(List.of(), outlined(root, overlay.getChildren().getFirst()));

        toggle(root);
        assertNull(root.lookup(".slow-path-outlines"));
        scene.getWindow().hide();
    }

    // fires the switch of the row on the Settings tab, and goes back to the Components tab
    private static void toggle(MobileRoot root) {
        root.lookup("#tab-settings").executeAccessibleAction(AccessibleAction.FIRE);
        FxTestToolkit.waitForIdle(root.getScene());
        var row = SamplerTests.row(root, "Outline slow paths");
        ((Switch) row.getTrailing()).fire();
        root.lookup("#tab-components").executeAccessibleAction(AccessibleAction.FIRE);
        FxTestToolkit.waitForIdle(root.getScene());
    }

    // a region per rule, named after it
    private static VBox slow(String... rules) {
        var regions = new VBox(8);
        for (String rule : rules) {
            var region = new Region();
            region.setId(rule);
            region.setPrefSize(100, 40);
            var radii = rule.equals("fill-radii") ? new CornerRadii(10, 0, 10, 0, false) : CornerRadii.EMPTY;
            region.setBackground(new Background(new BackgroundFill(Color.RED, radii, Insets.EMPTY)));
            if (rule.equals("border-radii")) {
                region.setBorder(new Border(new BorderStroke(Color.BLACK, BorderStrokeStyle.SOLID, new CornerRadii(10, 0, 10, 0, false), BorderWidths.DEFAULT)));
            } else if (rule.equals("dashed-stroke")) {
                region.setBorder(new Border(new BorderStroke(Color.BLACK, BorderStrokeStyle.DASHED, CornerRadii.EMPTY, BorderWidths.DEFAULT)));
            } else if (rule.equals("clip")) {
                region.setClip(new Circle(20, 20, 20));
            }
            regions.getChildren().add(region);
        }
        return regions;
    }

    private static List<String> rules(Node node) {
        return SlowPaths.find(node).stream().map(SlowPaths.SlowPath::rule).sorted().toList();
    }

    // the rules of the outlines whose label is over the node
    private static List<String> outlined(MobileRoot root, Node node) {
        var overlay = root.lookup(".slow-path-outlines");
        var area = overlay.sceneToLocal(Nodes.getSceneBounds(node));
        return labels(root).stream()
                .filter(label -> area.contains(label.getLayoutX(), label.getLayoutY()))
                .map(Label::getText).sorted().toList();
    }

    private static List<Label> labels(MobileRoot root) {
        return ((Parent) root.lookup(".slow-path-outlines")).getChildrenUnmodifiable().stream()
                .filter(Label.class::isInstance).map(Label.class::cast).toList();
    }

    private static long boxes(MobileRoot root) {
        return ((Parent) root.lookup(".slow-path-outlines")).getChildrenUnmodifiable().stream().filter(Rectangle.class::isInstance).count();
    }

}

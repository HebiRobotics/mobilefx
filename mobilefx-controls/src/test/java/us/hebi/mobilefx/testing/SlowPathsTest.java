package us.hebi.mobilefx.testing;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.DropShadow;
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
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;

import java.util.TreeSet;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Finds each rule's slow path on a node made for it, and none on the nodes that the phones draw directly
 *
 * @author Florian Enner
 * @since 15 Nov 2026
 */
public class SlowPathsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    // one node per rule, each firing its own rule only, beside nodes that the phones draw directly
    @Test
    public void everyRuleFires() throws Exception {
        var scene = FxTester.showScene(() -> new Scene(fixture()), 393, 852);
        FxTester.waitForEvents();
        var hits = FxTester.runAndWait(() -> SlowPaths.find(scene.getRoot()));
        FxTester.runAndWait(() -> scene.getWindow().hide());
        var fired = new TreeSet<String>();
        for (var hit : hits) {
            assertTrue(hit.toString().endsWith("#" + hit.rule()), "only the node named after it fires a rule: " + hit);
            fired.add(hit.rule());
        }
        assertEquals(new TreeSet<>(SlowPaths.rules().keySet()), fired);
    }

    @Test
    public void assertNoneListsEachSlowPath() throws Exception {
        var plain = FxTester.showScene(() -> new Scene(new VBox(8, new Label("Label"), new Button("Button"))), 393, 852);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> SlowPaths.assertNone(plain.getRoot()));
        FxTester.runAndWait(() -> plain.getWindow().hide());

        var slow = FxTester.showScene(() -> new Scene(fixture()), 393, 852);
        FxTester.waitForEvents();
        var error = FxTester.runAndWait(() -> assertThrows(AssertionError.class, () -> SlowPaths.assertNone(slow.getRoot())));
        FxTester.runAndWait(() -> slow.getWindow().hide());
        assertTrue(error.getMessage().contains("\nclip | #fixture Region#clip  (clips that are not plain rectangles)"), error.getMessage());
    }

    @Test
    public void nodeOutsideASceneThrows() {
        var error = assertThrows(IllegalStateException.class, () -> SlowPaths.assertNone(new Label("Label")));
        assertTrue(error.getMessage().startsWith("the node is not in a scene"), error.getMessage());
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

}

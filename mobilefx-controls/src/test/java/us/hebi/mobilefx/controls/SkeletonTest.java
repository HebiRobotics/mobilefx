package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lines of text and images under fills while loading and the content as it was after, the shimmer only on Android's
 * theme, not under reduced motion, a skeleton at rest once it is hidden, removed or loaded, and taps that go through
 * to the content
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class SkeletonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void fillsStandInForTextAndImages() throws Exception {
        var content = new Content();
        var skeleton = FxTester.runAndWait(() -> new Skeleton(content.box));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.IOS, false, skeleton);
        FxTester.runAndWait(() -> {
            var lines = placeholders(skeleton, "line");
            var images = placeholders(skeleton, "image");
            assertEquals(1 + 2, lines.size(), "the title's line and the two of the wrapped text");
            assertEquals(2, images.size(), "the image and the icon");
            var title = bounds(skeleton, text(content.title));
            assertEquals(title.getMinX(), lines.get(0).getMinX(), 0.5);
            assertEquals(title.getMinY() + 3, lines.get(0).getMinY(), 0.5, "the theme's inset above");
            assertEquals(title.getWidth(), lines.get(0).getWidth(), 0.5, "as wide as the text");
            assertTrue(lines.get(2).getWidth() < lines.get(1).getWidth(), "the last line of a paragraph is shorter");
            assertTrue(lines.get(2).getMinY() > lines.get(1).getMaxY() - 0.5, "below it");
            var image = bounds(skeleton, content.image);
            assertEquals(image.getMinX(), images.get(0).getMinX(), 0.5);
            assertEquals(image.getMinY(), images.get(0).getMinY(), 0.5);
            assertEquals(48, images.get(0).getWidth(), 0.5);
            assertEquals(48, images.get(0).getHeight(), 0.5);

            for (Node node : List.of(text(content.title), text(content.body), content.image, content.icon)) {
                assertTrue(node.getPseudoClassStates().contains(REDACTED), node.toString());
                assertEquals(0, node.getOpacity(), node.toString());
            }
            assertEquals(1, content.box.getOpacity(), "the rest as it is");
            assertFalse(skeleton.isSweeping(), "no shimmer on iOS");
        });
    }

    @FxTest
    public void loadedRestoresTheContent() throws Exception {
        var content = new Content();
        var skeleton = FxTester.runAndWait(() -> new Skeleton(content.box));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.ANDROID, false, skeleton);
        FxTester.runAndWait(() -> assertEquals(5, placeholders(skeleton, null).size()));
        FxTester.runAndWait(() -> skeleton.setLoading(false));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            assertFalse(canvas(skeleton).isVisible());
            assertEquals(List.of(), placeholders(skeleton, null));
            for (Node node : List.of(text(content.title), text(content.body), content.image, content.icon)) {
                assertFalse(node.getPseudoClassStates().contains(REDACTED), node.toString());
                assertEquals(1, node.getOpacity(), node.toString());
            }
        });
        // and back, also for text that changed while loaded
        FxTester.runAndWait(() -> {
            content.title.setText("A much longer title");
            skeleton.setLoading(true);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals(bounds(skeleton, text(content.title)).getWidth(),
                placeholders(skeleton, "line").get(0).getWidth(), 0.5));
    }

    // the text a label's skin creates in the CSS pass of the frame its label arrives in
    @FxTest
    public void lateTextHiddenInItsFirstFrame() throws Exception {
        var skeleton = FxTester.runAndWait(() -> new Skeleton(new Content().box));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.IOS, true, skeleton);
        var label = new Label("Arm");
        skeleton.setContent(label);
        FxTester.advance(Duration.millis(1));
        assertTrue(text(label).getPseudoClassStates().contains(REDACTED));
        assertEquals(0, text(label).getOpacity(), "hidden in the first frame");
    }

    @Test
    public void shimmerOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var skeleton = FxTester.runAndWait(() -> new Skeleton(new Content().box));
            FxTester.runAndWait(() -> skeleton.setLoading(true));
            var scene = show(platform, false, skeleton);
            boolean android = platform == MobileOs.ANDROID;
            FxTester.runAndWait(() -> assertEquals(android, skeleton.isShimmer(), platform.name()));
            if (android) {
                assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "shimmers");
            } else {
                // past what the scene's first frames start
                Pulses.waitForRest(scene);
            }
            FxTester.runAndWait(() -> assertEquals(android, skeleton.isSweeping(), platform.name()));
        }
    }

    // one animation, which stops for a hidden, removed or loaded skeleton and starts again when it shows
    @Test
    public void shimmerRestsWhenNotShown() throws Exception {
        var skeleton = FxTester.runAndWait(() -> new Skeleton(new Content().box));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, false, skeleton);
        var holder = FxTester.runAndWait(() -> (StackPane) skeleton.getParent());
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "shimmers");

        FxTester.runAndWait(() -> holder.setVisible(false));
        Pulses.waitForRest(scene);
        FxTester.runAndWait(() -> holder.setVisible(true));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "again when shown");

        FxTester.runAndWait(() -> holder.getChildren().clear());
        Pulses.waitForRest(scene);
        FxTester.runAndWait(() -> holder.getChildren().add(skeleton));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "again when back in the scene");

        FxTester.runAndWait(() -> skeleton.setLoading(false));
        Pulses.waitForRest(scene);
        FxTester.runAndWait(() -> assertFalse(skeleton.isSweeping()));
    }

    @Test
    public void reducedMotionStill() throws Exception {
        var skeleton = FxTester.runAndWait(() -> new Skeleton(new Content().box));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, true, skeleton);
        Pulses.waitForRest(scene);
        FxTester.runAndWait(() -> {
            assertTrue(skeleton.isShimmer());
            assertFalse(skeleton.isSweeping());
            assertEquals(5, placeholders(skeleton, null).size(), "the fills stay");
        });
        FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "with motion again");
    }

    @FxTest
    public void tapsReachTheContent() throws Exception {
        var content = new Content();
        var skeleton = FxTester.runAndWait(() -> new Skeleton(content.box));
        var pressed = new ArrayList<Object>();
        FxTester.runAndWait(() -> {
            content.title.setOnMousePressed(event -> pressed.add(event.getSource()));
            skeleton.setLoading(true);
        });
        var scene = show(MobileOs.ANDROID, true, skeleton);
        for (boolean loading : new boolean[]{true, false}) {
            FxTester.runAndWait(() -> skeleton.setLoading(loading));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                pressed.clear();
                var title = content.title.localToScene(content.title.getLayoutBounds());
                glass(scene, MouseEvent.MOUSE_PRESSED, title.getCenterX(), title.getCenterY());
                glass(scene, MouseEvent.MOUSE_RELEASED, title.getCenterX(), title.getCenterY());
                assertEquals(List.of(content.title), pressed, loading ? "through the fills" : "loaded");
            });
        }
    }

    // a canvas over the viewport and not the whole list, which keeps its size while it scrolls
    @FxTest
    public void canvasCoversTheViewportOnly() throws Exception {
        var skeleton = FxTester.runAndWait(() -> new Skeleton(rows(40)));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        var scroll = FxTester.runAndWait(() -> scroll(skeleton));
        show(MobileOs.IOS, true, scroll);
        var size = FxTester.runAndWait(() -> {
            var viewport = viewport(scroll, skeleton);
            assertTrue(skeleton.getHeight() > 5 * viewport.getHeight(), "a long list");
            assertCovers(skeleton, viewport);
            var canvas = canvas(skeleton);
            assertTrue(canvas.getWidth() <= Math.ceil(viewport.getWidth()) + 1, "as wide as the viewport: " + canvas.getWidth());
            assertTrue(canvas.getHeight() <= Math.ceil(viewport.getHeight()) + 1, "as tall as the viewport: " + canvas.getHeight());
            return new double[]{canvas.getWidth(), canvas.getHeight()};
        });
        for (double value : new double[]{0.13, 0.4, 0.41, 0.77, 1}) {
            FxTester.runAndWait(() -> scroll.setVvalue(value));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertCovers(skeleton, viewport(scroll, skeleton));
                assertEquals(size[0], canvas(skeleton).getWidth(), "same width at " + value);
                assertEquals(size[1], canvas(skeleton).getHeight(), "same height at " + value);
            });
        }
        FxTester.runAndWait(() -> skeleton.setLoading(false));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals(0, canvas(skeleton).getWidth() * canvas(skeleton).getHeight(), "released"));
    }

    // what the canvas shows after a scroll, which moves the skeleton without laying it out
    @FxTest
    public void fillsFollowAScroll() throws Exception {
        var skeleton = FxTester.runAndWait(() -> new Skeleton(rows(40)));
        FxTester.runAndWait(() -> skeleton.setLoading(true));
        var scroll = FxTester.runAndWait(() -> scroll(skeleton));
        show(MobileOs.IOS, true, scroll);
        FxTester.runAndWait(() -> scroll.setVvalue(0.5));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var viewport = viewport(scroll, skeleton);
            var canvas = canvas(skeleton);
            var params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            var pixels = canvas.snapshot(params, null).getPixelReader();
            int checked = 0;
            for (Bounds box : skeleton.placeholders()) {
                if (!viewport.contains(box)) {
                    continue;
                }
                double x = box.getCenterX() - canvas.getLayoutX(), y = box.getCenterY() - canvas.getLayoutY();
                assertTrue(x >= 0 && x < canvas.getWidth() && y >= 0 && y < canvas.getHeight(), box + " on " + canvas.getBoundsInParent());
                assertTrue(pixels.getColor((int) x, (int) y).getOpacity() > 0, "filled at " + box + " on " + canvas.getBoundsInParent());
                // past the end of a line, at its height
                x = box.getMaxX() + 8 - canvas.getLayoutX();
                if (x < canvas.getWidth() && skeleton.placeholders().stream().noneMatch(other -> other.contains(box.getMaxX() + 8, box.getCenterY()))) {
                    assertEquals(0, pixels.getColor((int) x, (int) y).getOpacity(), "clear beside " + box);
                }
                checked++;
            }
            assertTrue(checked > 10, "the fills in view: " + checked);
        });
    }

    private static void assertCovers(Skeleton skeleton, Bounds viewport) {
        var canvas = canvas(skeleton).getBoundsInParent();
        assertTrue(canvas.getMinX() <= viewport.getMinX() + 0.5 && canvas.getMaxX() >= viewport.getMaxX() - 0.5
                && canvas.getMinY() <= viewport.getMinY() + 0.5 && canvas.getMaxY() >= viewport.getMaxY() - 0.5,
                canvas + " covers " + viewport);
    }

    // the scroll pane's viewport in the skeleton's coordinates
    private static Bounds viewport(ScrollPane scroll, Skeleton skeleton) {
        var viewport = scroll.lookup(".viewport");
        return skeleton.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
    }

    private static ScrollPane scroll(Skeleton skeleton) {
        var scroll = new ScrollPane(skeleton);
        scroll.setFitToWidth(true);
        return scroll;
    }

    private static VBox rows(int count) {
        var rows = new VBox(16);
        for (int i = 0; i < count; i++) {
            rows.getChildren().add(new Content().box);
        }
        return rows;
    }

    private static void glass(Scene scene, EventType<MouseEvent> type, double x, double y) {
        double screenX = scene.getWindow().getX() + scene.getX() + x;
        double screenY = scene.getWindow().getY() + scene.getY() + y;
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, x, y, screenX, screenY, MouseButton.PRIMARY, 1,
                false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false, true, false, false, null));
    }

    private static Scene show(MobileOs platform, boolean reducedMotion, Node content) throws Exception {
        var scene = FxTester.showScene(() -> {
            var themed = new Scene(new MobileRoot(new StackPane(content)));
            themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return themed;
        }, 393, 600);
        FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, reducedMotion ? MobileTheme.Animations.REDUCED
                : MobileTheme.Animations.FULL));
        FxTester.waitForEvents();
        return scene;
    }

    // the drawn fills of lines or images, all for null
    private static List<Bounds> placeholders(Skeleton skeleton, String kind) {
        var all = skeleton.placeholders();
        int lines = skeleton.lineCount();
        return kind == null ? all : "line".equals(kind) ? all.subList(0, lines) : all.subList(lines, all.size());
    }

    private static Canvas canvas(Skeleton skeleton) {
        return (Canvas) skeleton.getChildrenUnmodifiable().get(skeleton.getChildrenUnmodifiable().size() - 1);
    }

    private static Text text(Label label) {
        return (Text) label.lookup(".text");
    }

    private static Bounds bounds(Skeleton skeleton, Node node) {
        return skeleton.sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    // a row of a list as an app fills it with placeholder data while it loads
    private static final class Content {

        Content() {
            body.setWrapText(true);
            body.setMaxWidth(220);
            image.setFitWidth(48);
            image.setFitHeight(48);
            box = new VBox(8, image, title, body, icon);
        }

        final Label title = new Label("Arm");
        final Label body = new Label("Three modules on the bench, waiting for firmware");
        final ImageView image = new ImageView(new WritableImage(48, 48));
        final Node icon = Icons.CHECK.create();
        final VBox box;

    }

    private static final PseudoClass REDACTED = PseudoClass.getPseudoClass("redacted");

}

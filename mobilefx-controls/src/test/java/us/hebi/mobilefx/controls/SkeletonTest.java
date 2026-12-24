package us.hebi.mobilefx.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Skeleton: fills cover the text lines and images while loading, and the content comes back unchanged. Only the Android
 * theme shimmers, and not with reduced motion. A hidden, removed, or loaded skeleton stops its animation, and taps go
 * through to the content.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class SkeletonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void fillsStandInForTextAndImages() throws Exception {
        var content = new Content();
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(content.box));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.IOS, false, skeleton);
        FxTestToolkit.runAndWait(() -> {
            var lines = placeholders(skeleton, "line");
            var images = placeholders(skeleton, "image");
            var title = bounds(skeleton, text(content.title));
            long wrapped = Math.round(text(content.body).getLayoutBounds().getHeight() / title.getHeight());
            assertTrue(wrapped >= 2, "the text wraps with the platform's font");
            assertEquals(1 + wrapped, lines.size(), "the title's line and each of the wrapped text");
            assertEquals(2, images.size(), "the image and the icon");
            assertEquals(title.getMinX(), lines.get(0).getMinX(), 0.5);
            assertEquals(title.getMinY() + 3, lines.get(0).getMinY(), 0.5, "the theme's inset above");
            assertEquals(title.getWidth(), lines.get(0).getWidth(), 0.5, "as wide as the text");
            var last = lines.getLast();
            assertTrue(last.getWidth() < lines.get(1).getWidth(), "the last line of a paragraph is shorter");
            assertTrue(last.getMinY() > lines.get(lines.size() - 2).getMaxY() - 0.5, "below it");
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
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(content.box));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.ANDROID, false, skeleton);
        FxTestToolkit.runAndWait(() -> assertEquals(5, placeholders(skeleton, null).size()));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(false));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertFalse(canvas(skeleton).isVisible());
            assertEquals(List.of(), placeholders(skeleton, null));
            for (Node node : List.of(text(content.title), text(content.body), content.image, content.icon)) {
                assertFalse(node.getPseudoClassStates().contains(REDACTED), node.toString());
                assertEquals(1, node.getOpacity(), node.toString());
            }
        });
        // and back, also for text that changed while loaded
        FxTestToolkit.runAndWait(() -> {
            content.title.setText("A much longer title");
            skeleton.setLoading(true);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(bounds(skeleton, text(content.title)).getWidth(),
                placeholders(skeleton, "line").get(0).getWidth(), 0.5));
    }

    // a label creates its text in the first CSS pass after it was added, and that text has to be hidden in the same
    // frame
    @FxTest
    public void lateTextHiddenInItsFirstFrame() throws Exception {
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(new Content().box));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.IOS, true, skeleton);
        var label = new Label("Arm");
        skeleton.setContent(label);
        FxTestToolkit.advance(Duration.millis(1));
        assertTrue(text(label).getPseudoClassStates().contains(REDACTED));
        assertEquals(0, text(label).getOpacity(), "hidden in the first frame");
    }

    @FxTest
    public void shimmerOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(new Content().box));
            FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
            var scene = show(platform, false, skeleton);
            boolean android = platform.isAndroid();
            FxTestToolkit.runAndWait(() -> assertEquals(android, skeleton.isShimmer(), platform.name()));
            if (android) {
                assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "shimmers");
            } else {
                // waits until the activity from the first frames of the scene is over
                Pulses.waitUntilNoPulses(scene);
            }
            FxTestToolkit.runAndWait(() -> assertEquals(android, skeleton.isSweeping(), platform.name()));
        }
    }

    // one animation, which stops for a hidden, removed or loaded skeleton and starts again when it shows
    @FxTest
    public void shimmerStopsWhenNotShown() throws Exception {
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(new Content().box));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, false, skeleton);
        var holder = FxTestToolkit.runAndWait(() -> (StackPane) skeleton.getParent());
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "shimmers");

        FxTestToolkit.runAndWait(() -> holder.setVisible(false));
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> holder.setVisible(true));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "again when shown");

        FxTestToolkit.runAndWait(() -> holder.getChildren().clear());
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> holder.getChildren().add(skeleton));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "again when back in the scene");

        FxTestToolkit.runAndWait(() -> skeleton.setLoading(false));
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> assertFalse(skeleton.isSweeping()));
    }

    @FxTest
    public void reducedMotionDoesNotSweep() throws Exception {
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(new Content().box));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, true, skeleton);
        Pulses.waitUntilNoPulses(scene);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(skeleton.isShimmer());
            assertFalse(skeleton.isSweeping());
            assertEquals(5, placeholders(skeleton, null).size(), "the fills stay");
        });
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.FULL));
        assertTrue(Pulses.countPulses(scene, Duration.millis(300)) > 0, "with motion again");
    }

    @FxTest
    public void tapsReachTheContent() throws Exception {
        var content = new Content();
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(content.box));
        var pressed = new ArrayList<Object>();
        FxTestToolkit.runAndWait(() -> {
            content.title.setOnMousePressed(event -> pressed.add(event.getSource()));
            skeleton.setLoading(true);
        });
        var scene = show(MobileOs.ANDROID, true, skeleton);
        for (boolean loading : new boolean[]{true, false}) {
            FxTestToolkit.runAndWait(() -> skeleton.setLoading(loading));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                pressed.clear();
                var title = Nodes.getSceneBounds(content.title);
                FakeTouch.tap(scene, title.getCenterX(), title.getCenterY());
                assertEquals(List.of(content.title), pressed, loading ? "through the fills" : "loaded");
            });
        }
    }

    // the canvas covers only the viewport of a long list, and its size does not change during scrolling
    @FxTest
    public void canvasCoversTheViewportOnly() throws Exception {
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(rows(40)));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        var scroll = FxTestToolkit.runAndWait(() -> scroll(skeleton));
        show(MobileOs.IOS, true, scroll);
        var size = FxTestToolkit.runAndWait(() -> {
            var viewport = viewport(scroll, skeleton);
            assertTrue(skeleton.getHeight() > 5 * viewport.getHeight(), "a long list");
            assertCovers(skeleton, viewport);
            var canvas = canvas(skeleton);
            assertTrue(canvas.getWidth() <= Math.ceil(viewport.getWidth()) + 1, "as wide as the viewport: " + canvas.getWidth());
            assertTrue(canvas.getHeight() <= Math.ceil(viewport.getHeight()) + 1, "as tall as the viewport: " + canvas.getHeight());
            return new double[]{canvas.getWidth(), canvas.getHeight()};
        });
        for (double value : new double[]{0.13, 0.4, 0.41, 0.77, 1}) {
            FxTestToolkit.runAndWait(() -> scroll.setVvalue(value));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertCovers(skeleton, viewport(scroll, skeleton));
                assertEquals(size[0], canvas(skeleton).getWidth(), "same width at " + value);
                assertEquals(size[1], canvas(skeleton).getHeight(), "same height at " + value);
            });
        }
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(false));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(0, canvas(skeleton).getWidth() * canvas(skeleton).getHeight(), "released"));
    }

    // scrolling moves the skeleton without a layout, so the canvas has to draw the new area
    @FxTest
    public void fillsFollowAScroll() throws Exception {
        var skeleton = FxTestToolkit.runAndWait(() -> new Skeleton(rows(40)));
        FxTestToolkit.runAndWait(() -> skeleton.setLoading(true));
        var scroll = FxTestToolkit.runAndWait(() -> scroll(skeleton));
        show(MobileOs.IOS, true, scroll);
        FxTestToolkit.runAndWait(() -> scroll.setVvalue(0.5));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var viewport = viewport(scroll, skeleton);
            var canvas = canvas(skeleton);
            var params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            var pixels = canvas.snapshot(params, null).getPixelReader();
            int checked = 0;
            for (Bounds box : skeleton.getPlaceholders()) {
                if (!viewport.contains(box)) {
                    continue;
                }
                double x = box.getCenterX() - canvas.getLayoutX(), y = box.getCenterY() - canvas.getLayoutY();
                assertTrue(x >= 0 && x < canvas.getWidth() && y >= 0 && y < canvas.getHeight(), box + " on " + canvas.getBoundsInParent());
                assertTrue(pixels.getColor((int) x, (int) y).getOpacity() > 0, "filled at " + box + " on " + canvas.getBoundsInParent());
                // past the end of a line, at its height
                x = box.getMaxX() + 8 - canvas.getLayoutX();
                if (x < canvas.getWidth() && skeleton.getPlaceholders().stream().noneMatch(other -> other.contains(box.getMaxX() + 8, box.getCenterY()))) {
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

    // the viewport of the scroll pane in the coordinates of the skeleton
    private static Bounds viewport(ScrollPane scroll, Skeleton skeleton) {
        var viewport = scroll.lookup(".viewport");
        return skeleton.sceneToLocal(Nodes.getSceneBounds(viewport));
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

    private static Scene show(MobileOs platform, boolean reducedMotion, Node content) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var themed = new Scene(new MobileRoot(new StackPane(content)));
            themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return themed;
        }, 393, 600);
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, reducedMotion ? MobileTheme.Animations.REDUCED
                : MobileTheme.Animations.FULL));
        FxTestToolkit.waitForEvents();
        return scene;
    }

    // the drawn fills of lines or images, all for null
    private static List<Bounds> placeholders(Skeleton skeleton, String kind) {
        var all = skeleton.getPlaceholders();
        int lines = skeleton.getLineCount();
        return kind == null ? all : "line".equals(kind) ? all.subList(0, lines) : all.subList(lines, all.size());
    }

    private static Canvas canvas(Skeleton skeleton) {
        return (Canvas) skeleton.getChildrenUnmodifiable().get(skeleton.getChildrenUnmodifiable().size() - 1);
    }

    private static Text text(Label label) {
        return (Text) label.lookup(".text");
    }

    private static Bounds bounds(Skeleton skeleton, Node node) {
        return skeleton.sceneToLocal(Nodes.getSceneBounds(node));
    }

    // a typical row with placeholder data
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

package us.hebi.mobile.ui.controls;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lines of text and images under fills while loading and the content as it was after, the shimmer only on Android's
 * theme, not under reduced motion, and a skeleton at rest once it is hidden, removed or loaded
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class SkeletonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void fillsStandInForTextAndImages() throws Exception {
        var content = new Content();
        var skeleton = FxPlatform.runAndWait(() -> new Skeleton(content.box));
        FxPlatform.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.IOS, false, skeleton);
        FxPlatform.runAndWait(() -> {
            var lines = placeholders(skeleton, "line");
            var images = placeholders(skeleton, "image");
            assertEquals(1 + 2, lines.size(), "the title's line and the two of the wrapped text");
            assertEquals(2, images.size(), "the image and the icon");
            var title = bounds(skeleton, text(content.title));
            assertEquals(title.getMinX(), lines.get(0).getBoundsInParent().getMinX(), 0.5);
            assertEquals(title.getMinY(), lines.get(0).getBoundsInParent().getMinY(), 0.5);
            assertEquals(title.getWidth(), lines.get(0).getWidth(), 0.5, "as wide as the text");
            assertTrue(lines.get(2).getWidth() < lines.get(1).getWidth(), "the last line of a paragraph is shorter");
            assertTrue(lines.get(2).getBoundsInParent().getMinY() > lines.get(1).getBoundsInParent().getMaxY() - 0.5, "below it");
            var image = bounds(skeleton, content.image);
            assertEquals(image.getMinX(), images.get(0).getBoundsInParent().getMinX(), 0.5);
            assertEquals(image.getMinY(), images.get(0).getBoundsInParent().getMinY(), 0.5);
            assertEquals(48, images.get(0).getWidth(), 0.5);
            assertEquals(48, images.get(0).getHeight(), 0.5);

            for (Node node : List.of(text(content.title), text(content.body), content.image, content.icon)) {
                assertTrue(node.getPseudoClassStates().contains(REDACTED), node.toString());
                assertEquals(0, node.getOpacity(), node.toString());
            }
            assertEquals(1, content.box.getOpacity(), "the rest as it is");
            assertFalse(skeleton.lookup(".shimmer").isVisible(), "no shimmer on iOS");
        });
    }

    @Test
    public void loadedRestoresTheContent() throws Exception {
        var content = new Content();
        var skeleton = FxPlatform.runAndWait(() -> new Skeleton(content.box));
        FxPlatform.runAndWait(() -> skeleton.setLoading(true));
        show(MobileOs.ANDROID, false, skeleton);
        FxPlatform.runAndWait(() -> assertEquals(5, placeholders(skeleton, null).size()));
        FxPlatform.runAndWait(() -> skeleton.setLoading(false));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertFalse(skeleton.lookup(".placeholders").isVisible());
            assertEquals(List.of(), placeholders(skeleton, null));
            for (Node node : List.of(text(content.title), text(content.body), content.image, content.icon)) {
                assertFalse(node.getPseudoClassStates().contains(REDACTED), node.toString());
                assertEquals(1, node.getOpacity(), node.toString());
            }
        });
        // and back, also for text that changed while loaded
        FxPlatform.runAndWait(() -> {
            content.title.setText("A much longer title");
            skeleton.setLoading(true);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertEquals(bounds(skeleton, text(content.title)).getWidth(),
                placeholders(skeleton, "line").get(0).getWidth(), 0.5));
    }

    @Test
    public void shimmerOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var skeleton = FxPlatform.runAndWait(() -> new Skeleton(new Content().box));
            FxPlatform.runAndWait(() -> skeleton.setLoading(true));
            var scene = show(platform, false, skeleton);
            boolean android = platform == MobileOs.ANDROID;
            FxPlatform.runAndWait(() -> assertEquals(android, skeleton.isShimmer(), platform.name()));
            if (android) {
                assertTrue(FxPlatform.countPulses(scene, Duration.millis(300)) > 0, "shimmers");
            } else {
                // past what the scene's first frames start
                FxPlatform.waitForRest(scene);
            }
            FxPlatform.runAndWait(() -> assertEquals(android, skeleton.lookup(".shimmer").isVisible(), platform.name()));
        }
    }

    // one animation, which stops for a hidden, removed or loaded skeleton and starts again when it shows
    @Test
    public void shimmerRestsWhenNotShown() throws Exception {
        var skeleton = FxPlatform.runAndWait(() -> new Skeleton(new Content().box));
        FxPlatform.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, false, skeleton);
        var holder = FxPlatform.runAndWait(() -> (StackPane) skeleton.getParent());
        assertTrue(FxPlatform.countPulses(scene, Duration.millis(300)) > 0, "shimmers");

        FxPlatform.runAndWait(() -> holder.setVisible(false));
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> holder.setVisible(true));
        assertTrue(FxPlatform.countPulses(scene, Duration.millis(300)) > 0, "again when shown");

        FxPlatform.runAndWait(() -> holder.getChildren().clear());
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> holder.getChildren().add(skeleton));
        assertTrue(FxPlatform.countPulses(scene, Duration.millis(300)) > 0, "again when back in the scene");

        FxPlatform.runAndWait(() -> skeleton.setLoading(false));
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> assertFalse(skeleton.lookup(".shimmer").isVisible()));
    }

    @Test
    public void reducedMotionStill() throws Exception {
        var skeleton = FxPlatform.runAndWait(() -> new Skeleton(new Content().box));
        FxPlatform.runAndWait(() -> skeleton.setLoading(true));
        var scene = show(MobileOs.ANDROID, true, skeleton);
        FxPlatform.waitForRest(scene);
        FxPlatform.runAndWait(() -> {
            assertTrue(skeleton.isShimmer());
            assertFalse(skeleton.lookup(".shimmer").isVisible());
            assertEquals(5, placeholders(skeleton, null).size(), "the fills stay");
        });
        FxPlatform.runAndWait(() -> FxPlatform.setAnimations(scene, MobileTheme.Animations.FULL));
        assertTrue(FxPlatform.countPulses(scene, Duration.millis(300)) > 0, "with motion again");
    }

    private static Scene show(MobileOs platform, boolean reducedMotion, Skeleton skeleton) throws Exception {
        var scene = FxPlatform.showScene(() -> {
            var themed = new Scene(new MobileRoot(new StackPane(skeleton)));
            themed.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return themed;
        }, 393, 600);
        FxPlatform.runAndWait(() -> FxPlatform.setAnimations(scene, reducedMotion ? MobileTheme.Animations.REDUCED
                : MobileTheme.Animations.FULL));
        FxPlatform.waitForEvents();
        return scene;
    }

    private static List<Region> placeholders(Skeleton skeleton, String kind) {
        return skeleton.lookupAll(".placeholder").stream()
                .filter(node -> node.isVisible() && node.getParent().isVisible() && (kind == null || node.getStyleClass().contains(kind)))
                .map(Region.class::cast)
                .toList();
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

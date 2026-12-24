package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.css.PseudoClass;
import javafx.geometry.BoundingBox;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ButtonSkin;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Buttons on Android get the ripple, and buttons on iOS keep the skin of Button. The ripple follows the timing of
 * Android 16 and renders at the opacity of the theme. With reduced motion it is a plain press layer.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class RippleButtonSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void onlyAndroidRipples() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var android = new Button("Android");
            layOut(new StackPane(android), MobileOs.ANDROID);
            assertInstanceOf(RippleButtonSkin.class, android.getSkin());
            var ios = new Button("iOS");
            layOut(new StackPane(ios), MobileOs.IOS);
            assertEquals(ButtonSkin.class, ios.getSkin().getClass());
        });
    }

    @FxTest
    public void elevatedIsCachedWithItsShadow() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var elevated = new Button("Elevated");
            elevated.getStyleClass().add("elevated");
            var tonal = new Button("Tonal");
            tonal.getStyleClass().add("tonal");
            var cached = new Button("Cached");
            cached.getStyleClass().add("elevated");
            cached.setCache(true);
            var reskinned = new Button("Reskinned");
            reskinned.getStyleClass().add("elevated");
            var root = new StackPane(new VBox(elevated, tonal, cached, reskinned));
            layOut(root, MobileOs.ANDROID);
            assertInstanceOf(DropShadow.class, elevated.getEffect());
            assertTrue(elevated.isCache(), "elevated");
            assertNull(tonal.getEffect());
            assertFalse(tonal.isCache(), "tonal");

            elevated.getStyleClass().remove("elevated");
            cached.getStyleClass().remove("elevated");
            root.applyCss();
            assertNull(elevated.getEffect());
            assertFalse(elevated.isCache(), "no longer elevated");
            assertTrue(cached.isCache(), "cached by the app");

            // another skin, e.g. iOS's after the platform switched, gets the button as it was, the shadow still on
            assertTrue(reskinned.isCache(), "elevated");
            reskinned.setSkin(new ButtonSkin(reskinned));
            assertInstanceOf(DropShadow.class, reskinned.getEffect());
            assertFalse(reskinned.isCache(), "another skin");
            cached.setSkin(new ButtonSkin(cached));
            assertTrue(cached.isCache(), "still cached by the app");
        });
    }

    @FxTest
    public void pressLayerWithoutMotion() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Button");
            layOut(new StackPane(button), MobileOs.ANDROID);
            var wave = wave(button);
            assertEquals(0, wave.getOpacity());
            button.arm();
            assertEquals(1, wave.getOpacity());
            assertTrue(wave.getRadius() >= Math.hypot(button.getWidth(), button.getHeight()) / 2);
            button.disarm();
            assertEquals(0, wave.getOpacity());
        });
    }

    @FxTest
    public void idleRippleIsNotRendered() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Button");
            var root = new StackPane(button);
            layOut(root, MobileOs.ANDROID);
            var ripple = button.lookup(".ripple");
            assertEquals(0, ripple.getOpacity());
            button.arm();
            root.applyCss();
            assertEquals(0.1, ripple.getOpacity(), 1e-6);
            button.disarm();
            root.applyCss();
            assertEquals(0, ripple.getOpacity());
        });
    }

    @FxTest
    public void pressLayerRendersAtItsOpacity() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var filled = new Button("Filled");
            filled.setDefaultButton(true);
            var controls = new ButtonBase[]{new Button("Tonal"), filled, new ToggleButton("Toggle"),
                    new FloatingActionButton(Icons.ADD, () -> {
                    })};
            var root = new StackPane(new VBox(controls));
            layOut(root, MobileOs.ANDROID);
            for (ButtonBase control : controls) {
                String name = control.getClass().getSimpleName() + " " + control.getText();
                var rest = fill(root, control);
                control.arm();
                root.applyCss();
                var ripple = control.lookup(".ripple");
                var wave = (Circle) control.lookup(".wave");
                assertEquals(0.1, ripple.getOpacity() * wave.getOpacity(), 1e-6, name);
                assertEquals(0.1, share(rest, fill(root, control), (Color) wave.getFill()), 0.02, name + " as rendered");
                control.disarm();
            }
        });
    }

    @FxTest
    public void staysBehindTheLabel() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Button");
            var root = new StackPane(button);
            layOut(root, MobileOs.ANDROID);
            button.setGraphic(new Label("graphic"));
            root.applyCss();
            root.layout();
            assertInstanceOf(Ripple.class, button.getChildrenUnmodifiable().get(0));
            assertEquals(3, button.getChildrenUnmodifiable().size());
        });
    }

    @FxTest
    public void clipFollowsEachCorner() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var ripple = new Ripple();
            double width = 200;
            double height = 60;
            double[] radii = {16, 8, 4, 2};
            ripple.cover(width, height, new Background(new BackgroundFill(Color.GRAY,
                    new CornerRadii(radii[0], radii[1], radii[2], radii[3], false), new Insets(1))));
            var clip = ripple.getClip();
            assertTrue(clip.contains(width / 2, height / 2));
            for (int corner = 0; corner < 4; corner++) {
                // the arc cuts the diagonal of a corner at 0.29 of the radius
                double[] out = corner(corner, 1 + 0.2 * radii[corner], width, height);
                double[] in = corner(corner, 1 + 0.4 * radii[corner], width, height);
                assertFalse(clip.contains(out[0], out[1]), "outside corner " + corner);
                assertTrue(clip.contains(in[0], in[1]), "inside corner " + corner);
            }
            assertTrue(ripple.isCache());
        });
    }

    @FxTest
    public void uniformClipIsARoundedRectangle() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var ripple = new Ripple();
            ripple.cover(100, 40, new Background(new BackgroundFill(Color.GRAY, new CornerRadii(100), new Insets(1))));
            var clip = (Rectangle) ripple.getClip();
            assertEquals(new BoundingBox(1, 1, 98, 38), clip.getLayoutBounds());
            assertEquals(38, clip.getArcWidth());
            assertEquals(38, clip.getArcHeight());
            assertTrue(ripple.isCache());
            ripple.cover(100, 40, null);
            assertEquals(0, clip.getArcWidth());
            assertFalse(ripple.isCache());
        });
    }

    // a point at this distance from both edges of a corner, clockwise from the top left
    private static double[] corner(int corner, double distance, double width, double height) {
        double x = corner == 0 || corner == 3 ? distance : width - distance;
        double y = corner < 2 ? distance : height - distance;
        return new double[]{x, y};
    }

    @FxTest
    public void tapWithMotion() throws Exception {
        var button = new Button("Button");
        var samples = new ArrayList<double[]>();
        var timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                var wave = wave(button);
                samples.add(new double[]{now / 1e6, wave.getOpacity(), wave.getRadius()});
            }
        };
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(button));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 300, 200);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            timer.start();
            button.arm();
            button.disarm();
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
            return !samples.isEmpty() && samples.get(samples.size() - 1)[1] == 0
                    && samples.stream().anyMatch(sample -> sample[1] > 0);
        }));
        FxTestToolkit.runAndWait(timer::stop);
        var showing = PseudoClass.getPseudoClass("showing");
        assertFalse(FxTestToolkit.runAndWait(() -> button.lookup(".ripple").getPseudoClassStates().contains(showing)), "idle after the exit");
        double radius = Math.hypot(button.getWidth() / 2, button.getHeight() / 2);
        List<double[]> visible = samples.stream().filter(sample -> sample[1] > 0).toList();
        // the first frame with the wave is about one frame into the enter
        double start = visible.get(0)[0] - 1000.0 / 60;
        double end = visible.get(visible.size() - 1)[0] - start;
        for (double[] sample : visible) {
            double millis = sample[0] - start;
            if (millis > 120 && millis < 430) {
                assertEquals(1, sample[1], 0.01, "faded in, not yet out at " + millis);
            }
            if (millis > 280) {
                assertEquals(radius, sample[2], 0.5, "spread at " + millis);
            }
        }
        // out after 450 + 375 ms
        assertEquals(825, end, 50);
    }

    private static void layOut(StackPane root, MobileOs platform) {
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Circle wave(Button button) {
        return (Circle) button.lookup(".wave");
    }

    // the fill of the control 10 px from the left edge, as the root renders it
    private static Color fill(StackPane root, ButtonBase control) {
        var bounds = root.sceneToLocal(Nodes.getSceneBounds(control));
        var parameters = new SnapshotParameters();
        parameters.setViewport(new Rectangle2D(0, 0, root.getWidth(), root.getHeight()));
        return root.snapshot(parameters, null).getPixelReader().getColor((int) bounds.getMinX() + 10, (int) bounds.getCenterY());
    }

    // how much of the layer color the pressed fill took on, by the channel in which the layer and the fill at rest
    // differ most
    private static double share(Color rest, Color pressed, Color layer) {
        double red = layer.getRed() - rest.getRed();
        double green = layer.getGreen() - rest.getGreen();
        double blue = layer.getBlue() - rest.getBlue();
        if (Math.abs(red) >= Math.abs(green) && Math.abs(red) >= Math.abs(blue)) {
            return (pressed.getRed() - rest.getRed()) / red;
        }
        return Math.abs(green) >= Math.abs(blue) ? (pressed.getGreen() - rest.getGreen()) / green
                : (pressed.getBlue() - rest.getBlue()) / blue;
    }

}

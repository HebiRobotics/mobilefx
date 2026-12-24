package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.application.ColorScheme;
import javafx.beans.InvalidationListener;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.PerspectiveCamera;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Pane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 3D viewer demo. The T8 loads with its materials. A finger turns the model within the range of the elevation, the
 * wheel and a pinch zoom within the range of the distance, and a double tap goes back home. The presets turn the model
 * without changing the distance and stay selected until a finger turns it. The turntable spins the model until anything
 * else moves it. The summary opens the specs, a drag on the controls does not move the model, and nothing moves at
 * rest.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class ViewerPageTest {

    @Test
    public void loadsTheActuatorPerMaterial() {
        var parts = FxTestToolkit.runAndWait(() -> MeshLoader.load(ViewerPage.class, "t8-actuator.mesh"));
        assertEquals(10, parts.size());
        assertEquals("orange", parts.get(0).getId());
        assertEquals(7731, MeshLoader.countTriangles(parts.get(0)));
        assertEquals(11121, parts.stream().mapToInt(MeshLoader::countTriangles).sum());
    }

    // Material keeps a floating toolbar 16 dp from the sides. It also has to fit a 360 dp phone with the tilt button,
    // which only shows on devices with sensors
    @Test
    public void toolbarFitsASmallAndroidPhone() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.LIGHT);
        try {
            var page = show();
            FxTestToolkit.runAndWait(() -> {
                var toolbar = page.getFloatingToolbar();
                if (!toolbar.getItems().contains(page.getTilt())) {
                    toolbar.getItems().add(page.getTilt());
                }
                root.applyCss();
                root.layout();
                assertTrue(toolbar.prefWidth(-1) <= 360 - 2 * 16, "its width " + toolbar.prefWidth(-1));
                for (var segment : page.getPresets().getSegments()) {
                    assertEquals(segment.getText(), ((Text) segment.lookup(".text")).getText(), "the whole label");
                }
            });
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the capsules of a UIToolbar are 28 pt above the bottom of the screen with the 34 pt safe area of an iPhone
    @Test
    public void toolbarAboveTheHomeIndicator() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            page.getShell().setSafeArea(new Insets(47, 0, 34, 0));
            root.applyCss();
            root.layout();
            var container = page.getFloatingToolbar().lookup(".container");
            double bottom = Nodes.getSceneBounds(container).getMaxY();
            assertEquals(28, HEIGHT - bottom, 0.5);
        });
    }

    @Test
    public void aFingerTurnsWithinTheElevation() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            double azimuth = orbit.getAzimuth();
            double elevation = orbit.getElevation();
            drag(page, 60, 30);
            assertNotEquals(azimuth, orbit.getAzimuth());
            assertTrue(orbit.getElevation() > elevation, "down looks from higher up");
            drag(page, 0, 1000);
            assertEquals(OrbitCamera.MAX_ELEVATION, orbit.getElevation());
            drag(page, 0, -2000);
            assertEquals(OrbitCamera.MIN_ELEVATION, orbit.getElevation());
        });
    }

    @Test
    public void theWheelAndAPinchZoomWithinTheDistance() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            double distance = orbit.getDistance();
            scroll(page, 40);
            assertTrue(orbit.getDistance() < distance, "up comes closer");
            scroll(page, -100_000);
            assertEquals(OrbitCamera.MAX_DISTANCE, orbit.getDistance());

            orbit.reset();
            var pivot = orbit.getPivot();
            distance = orbit.getDistance();
            double azimuth = orbit.getAzimuth();
            pinch(page, 40, 60);
            assertEquals(distance / 1.5, orbit.getDistance(), 1e-6, "1.5 times the spread, 1/1.5 the distance");
            assertNotEquals(pivot, orbit.getPivot(), "the fingers' middle moved");
            assertEquals(azimuth, orbit.getAzimuth(), "the first finger did not turn it");
            pinch(page, 10, 400);
            assertEquals(OrbitCamera.MIN_DISTANCE, orbit.getDistance());
        });
    }

    @Test
    public void aDoubleTapGoesBackHome() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var pivot = orbit.getPivot();
            double azimuth = orbit.getAzimuth();
            double elevation = orbit.getElevation();
            double distance = orbit.getDistance();
            drag(page, 500, 40);
            orbit.pan(30, 10, 390);
            scroll(page, 80);
            doubleTap(page);
            assertEquals(pivot, orbit.getPivot());
            assertEquals(azimuth, orbit.getAzimuth(), 1e-9);
            assertEquals(elevation, orbit.getElevation());
            assertEquals(distance, orbit.getDistance());
        });
    }

    @Test
    public void theFieldOfViewIsTheShorterSides() throws Exception {
        var page = show();
        var camera = (PerspectiveCamera) page.getOrbit().getCamera();
        assertFalse(camera.isVerticalFieldOfView(), "upright");
        FxTestToolkit.runAndWait(() -> {
            root.getScene().getWindow().setWidth(HEIGHT);
            root.getScene().getWindow().setHeight(WIDTH);
        });
        FxTestToolkit.waitFor(() -> page.getView().getWidth() > page.getView().getHeight());
        FxTestToolkit.waitForEvents();
        assertTrue(camera.isVerticalFieldOfView(), "on its side the model would pass the height");
    }

    @Test
    public void thePresetsTurnItUntilAFingerDoes() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var presets = page.getPresets();
            assertEquals(2, presets.getSelectedIndex(), "Iso is the home view");
            var pivot = orbit.getPivot();
            orbit.pan(30, 10, 390);
            scroll(page, 80);
            double distance = orbit.getDistance();
            FakeTouch.tap(presets.getSegments().get(1));
            assertEquals(0, orbit.getAzimuth(), 1e-9);
            assertEquals(OrbitCamera.MAX_ELEVATION, orbit.getElevation());
            assertEquals(distance, orbit.getDistance(), "the presets keep the distance");
            assertEquals(pivot, orbit.getPivot());
            FakeTouch.tap(presets.getSegments().get(0));
            assertEquals(0, orbit.getAzimuth(), 1e-9);
            assertEquals(0, orbit.getElevation());
            assertEquals(0, presets.getSelectedIndex());

            drag(page, 60, 30);
            assertEquals(-1, presets.getSelectedIndex(), "a turn by hand is no preset");
            doubleTap(page);
            assertEquals(2, presets.getSelectedIndex());
        });
    }

    @Test
    public void theTurntableSpinsUntilAnythingElseMovesIt() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var turntable = page.getTurntable();
            turntable.fire();
            assertTrue(orbit.spinningProperty().get());
            assertEquals(-1, page.getPresets().getSelectedIndex(), "a spin is no preset");
            turntable.fire();
            assertFalse(orbit.spinningProperty().get());
            assertFalse(orbit.isAnimating());

            turntable.fire();
            drag(page, 60, 30);
            assertFalse(orbit.spinningProperty().get(), "a finger stops it");
            assertFalse(turntable.isSelected());

            turntable.fire();
            FakeTouch.tap(page.getPresets().getSegments().get(0));
            assertFalse(orbit.spinningProperty().get(), "a preset stops it");
            assertFalse(turntable.isSelected());

            turntable.fire();
            doubleTap(page);
            assertFalse(orbit.spinningProperty().get(), "going home stops it");

            turntable.fire();
            ((Pane) page.getView().getParent()).getChildren().remove(page.getView());
            assertFalse(orbit.isAnimating(), "leaving the page stops it");
        });
    }

    @Test
    public void tiltTurnsItWithThePhoneUntilAnythingElseMovesIt() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var tilt = page.getTilt();
            page.getTurntable().fire();
            tilt.fire();
            assertTrue(tilt.isSelected());
            assertFalse(page.getTurntable().isSelected(), "tilt stops the turntable");
            assertFalse(orbit.isAnimating());
            assertEquals(-1, page.getPresets().getSelectedIndex(), "a tilt is no preset");

            // Held upright, the view is from the side. It glides there from the previous elevation and keeps the
            // azimuth
            double azimuth = orbit.getAzimuth();
            double elevation = orbit.getElevation();
            double[] maxStep = {0};
            page.applyTiltSample(0, UPRIGHT[0], UPRIGHT[1], UPRIGHT[2], UPRIGHT[3]);
            assertEquals(azimuth, orbit.getAzimuth(), 1e-9, "no turn when tilt goes on");
            assertEquals(0.75 * elevation, orbit.getElevation(), 1e-9, "a glide, no jump");
            var q = turn(page, UPRIGHT, 0, 0, 1, 0, false, maxStep);
            assertEquals(0, orbit.getElevation(), 0.05);

            // 10 degrees to the left (around y of the upright phone) looks from a lower azimuth
            q = turn(page, q, 10, 0, 1, 0, false, maxStep);
            assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
            assertEquals(0, orbit.getElevation(), 0.05);

            // 10 degrees flatter (the top tilts away around x of the phone) looks from higher up
            q = turn(page, q, -10, 1, 0, 0, false, maxStep);
            assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
            assertEquals(10, orbit.getElevation(), 0.05);

            // a phone at rest moves nothing
            int[] invalidations = {0};
            InvalidationListener counter = obs -> invalidations[0]++;
            double[] rest = q;
            assertEquals(0, invalidations(orbit, () -> {
                for (int i = 0; i < 10; i++) {
                    page.applyTiltSample(0, rest[0], rest[1], rest[2], rest[3]);
                }
            }));

            drag(page, 60, 30);
            assertFalse(tilt.isSelected(), "a finger ends it");
            tilt.fire();
            FakeTouch.tap(page.getPresets().getSegments().get(0));
            assertFalse(tilt.isSelected(), "a preset ends it");
            tilt.fire();
            doubleTap(page);
            assertFalse(tilt.isSelected(), "going home ends it");
            tilt.fire();
            page.getTurntable().fire();
            assertFalse(tilt.isSelected(), "the turntable ends it");
            assertTrue(orbit.spinningProperty().get());
            tilt.fire();
            ((Pane) page.getView().getParent()).getChildren().remove(page.getView());
            assertFalse(tilt.isSelected(), "leaving the page ends it");
        });
    }

    // the phone is a window onto the model, with the elevation from gravity and the azimuth from turns around the
    // vertical
    @Test
    public void tiltLooksWhereThePhoneLooksInAnyPoseWithoutJumps() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            page.getTilt().fire();
            double azimuth = orbit.getAzimuth();
            double[] maxStep = {0};
            var q = turn(page, UPRIGHT, 0, 0, 1, 0, false, maxStep);
            maxStep[0] = 0;

            // 50 degrees flatter. A roll in the plane of the screen then also rolls the view, so the model stays level
            q = turn(page, q, -50, 1, 0, 0, false, maxStep);
            assertEquals(azimuth, orbit.getAzimuth(), 1e-9);
            assertEquals(50, orbit.getElevation(), 0.06);
            q = turn(page, q, 40, 0, 0, 1, false, maxStep);
            assertEquals(azimuth, orbit.getAzimuth(), 0.06);
            assertEquals(50, orbit.getElevation(), 0.06);
            assertEquals(-40, orbit.getRoll(), 0.06);

            // a turn to the right around the vertical (clockwise from above) circles to a higher azimuth, and the turn
            // back returns
            q = turn(page, q, -30, 0, 0, 1, true, maxStep);
            assertEquals(azimuth + 30, orbit.getAzimuth(), 0.06);
            assertEquals(50, orbit.getElevation(), 0.06);
            q = turn(page, q, 30, 0, 0, 1, true, maxStep);
            assertEquals(azimuth, orbit.getAzimuth(), 0.06);

            // Flat on a table and without the roll, it looks straight down. A turn to the right still circles to a
            // higher azimuth
            q = turn(page, q, -40, 0, 0, 1, false, maxStep);
            q = turn(page, q, -40, 1, 0, 0, false, maxStep);
            assertHeading(azimuth, orbit);
            assertEquals(90, orbit.getElevation(), 0.06);
            q = turn(page, q, -20, 0, 0, 1, true, maxStep);
            assertHeading(azimuth + 20, orbit);
            assertEquals(90, orbit.getElevation(), 0.06);

            // further over the top it looks from the other side, and then it goes back
            q = turn(page, q, -60, 1, 0, 0, false, maxStep);
            assertHeading(azimuth + 200, orbit);
            assertEquals(30, orbit.getElevation(), 0.06);
            q = turn(page, q, 60, 1, 0, 0, false, maxStep);

            // back past upright the screen faces down, and the view goes below the floor
            q = turn(page, q, 130, 1, 0, 0, false, maxStep);
            assertHeading(azimuth + 20, orbit);
            assertTrue(orbit.getElevation() < -5, "below the floor: " + orbit.getElevation());
            assertTrue(maxStep[0] <= 5 + 1e-9, "a step of 5 degrees moved the view by " + maxStep[0]);
        });
    }

    // when tilt ends, the view loses the roll but still looks from the same place
    @Test
    public void theViewLevelsWhenTiltEnds() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var tilt = page.getTilt();
            tilt.fire();
            double azimuth = orbit.getAzimuth();
            var q = turn(page, UPRIGHT, -30, 1, 0, 0, false, new double[1]);
            q = turn(page, q, 25, 0, 0, 1, false, new double[1]);
            assertEquals(-25, orbit.getRoll(), 0.06);
            tilt.fire();
            assertFalse(tilt.isSelected());
            assertEquals(0, orbit.getRoll());
            assertEquals(azimuth, orbit.getAzimuth(), 0.06);
            assertEquals(30, orbit.getElevation(), 0.06);

            // from straight down, the view goes to the maximum elevation of the turntable and faces where the top of
            // the screen pointed
            tilt.fire();
            q = turn(page, q, -25, 0, 0, 1, false, new double[1]);
            q = turn(page, q, -60, 1, 0, 0, false, new double[1]);
            q = turn(page, q, -15, 0, 0, 1, true, new double[1]);
            tilt.fire();
            assertEquals(0, orbit.getRoll());
            assertEquals(azimuth + 15, orbit.getAzimuth(), 0.06);
            assertEquals(OrbitCamera.MAX_ELEVATION, orbit.getElevation());
        });
    }

    // in landscape the interface turns against the phone, so the top of the view stays at the top of the screen like in
    // portrait
    @Test
    public void tiltFollowsTheScreenInLandscape() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            var tilt = page.getTilt();
            for (int rotation : new int[]{90, 270}) {
                tilt.fire();
                double azimuth = orbit.getAzimuth();

                // Upright with the screen to the user, then a quarter turn in the plane of the screen: to the left
                // for 90, with the top edge at the left, and to the right for 270. The view is level and from the side
                var q = multiply(UPRIGHT, about(rotation, 0, 0, 1));
                settle(page, rotation, q);
                assertEquals(azimuth, orbit.getAzimuth(), 0.05);
                assertEquals(0, orbit.getElevation(), 0.05);
                assertEquals(0, orbit.getRoll(), 0.05);

                // 10 degrees to the left around the vertical looks from a lower azimuth
                q = multiply(about(10, 0, 0, 1), q);
                settle(page, rotation, q);
                assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
                assertEquals(0, orbit.getElevation(), 0.05);

                // 10 degrees flatter looks from higher up. The top of the screen tilts away around the horizontal axis
                // of the screen, which is -y of the phone at 90 and y at 270
                double radians = Math.toRadians(rotation);
                q = multiply(q, about(-10, Math.cos(radians), -Math.sin(radians), 0));
                settle(page, rotation, q);
                assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
                assertEquals(10, orbit.getElevation(), 0.05);
                assertEquals(0, orbit.getRoll(), 0.05);
                tilt.fire();
            }
        });
    }

    // q and -q are the same pose, and a sensor may report either
    @Test
    public void aFlippedSignMovesNothing() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            page.getTilt().fire();
            double[] q = turn(page, UPRIGHT, 0, 0, 1, 0, false, new double[1]);
            double azimuth = orbit.getAzimuth();
            double elevation = orbit.getElevation();
            page.applyTiltSample(0, -q[0], -q[1], -q[2], -q[3]);
            assertEquals(azimuth, orbit.getAzimuth());
            assertEquals(elevation, orbit.getElevation());

            // a turn of 10 degrees around y of the upright phone works the same if the sign alternates between the
            // steps
            for (int i = 1; i <= 60; i++) {
                double half = Math.toRadians(Math.min(i, 2) * 5) / 2;
                double sign = i % 2 == 0 ? 1 : -1;
                double w = q[0] * Math.cos(half) - q[2] * Math.sin(half);
                double x = q[1] * Math.cos(half) - q[3] * Math.sin(half);
                double y = q[2] * Math.cos(half) + q[0] * Math.sin(half);
                double z = q[3] * Math.cos(half) + q[1] * Math.sin(half);
                page.applyTiltSample(0, sign * w, sign * x, sign * y, sign * z);
            }
            assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
            assertEquals(elevation, orbit.getElevation(), 0.05);
        });
    }

    // a zero or NaN sample, first or later, is skipped and the next one still turns the view
    @Test
    public void aBrokenSampleIsSkipped() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            page.getTilt().fire();
            page.applyTiltSample(0, 0, 0, 0, 0);
            double[] q = turn(page, UPRIGHT, 0, 0, 1, 0, false, new double[1]);
            double azimuth = orbit.getAzimuth();
            page.applyTiltSample(0, Double.NaN, 0, 0, 0);
            page.applyTiltSample(0, 0, 0, 0, 0);
            assertEquals(azimuth, orbit.getAzimuth());
            turn(page, q, 10, 0, 1, 0, false, new double[1]);
            assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
        });
    }

    @Test
    public void theSummaryOpensTheSpecs() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> page.getSummary().fire());
        FxTestToolkit.waitForEvents();
        assertTrue(FxTestToolkit.runAndWait(() -> page.getSpecs().isShowing()));
        FxTestToolkit.runAndWait(() -> page.getSpecs().hide());
        FxTestToolkit.waitForEvents();
    }

    // Drags from the middle of each control instead of the middle of the toolbar. On iOS the items are in separate
    // capsules, and a finger in the gap between them turns the model
    @Test
    public void aDragOnTheControlsLeavesItAlone() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var orbit = page.getOrbit();
            double azimuth = orbit.getAzimuth();
            for (Node control : List.of(page.getPresets(), page.getSummary())) {
                var at = control.localToScene(control.getLayoutBounds().getCenterX(), control.getLayoutBounds().getCenterY());
                FakeTouch.press(control.getScene(), at.getX(), at.getY());
                FakeTouch.moveTo(control.getScene(), at.getX() + 60, at.getY());
                FakeTouch.release(control.getScene(), at.getX() + 60, at.getY());
            }
            assertEquals(azimuth, orbit.getAzimuth());
            assertEquals(2, page.getPresets().getSelectedIndex());
        });
    }

    @Test
    public void nothingMovesAtRest() throws Exception {
        var page = show();
        FxTestToolkit.runAndWait(() -> {
            var scene = page.getView().getScene();
            FxTestToolkit.waitForIdle(scene);
            var orbit = page.getOrbit();
            double azimuth = orbit.getAzimuth();
            drag(page, 40, 20);
            FxTestToolkit.waitForIdle(scene);
            MobileTheme.animationsProperty().set(Animations.FULL);
            try {
                doubleTap(page);
                assertTrue(orbit.isAnimating(), "the way back home is animated");
                FxTestToolkit.waitForIdle(scene);
                assertFalse(orbit.isAnimating());
                assertEquals(azimuth, orbit.getAzimuth(), 1e-9);
            } finally {
                MobileTheme.animationsProperty().set(Animations.OFF);
            }
        });
    }

    @Test
    public void snapshotInEveryTheme() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"))) {
            snapshots.setScale(1);
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (ColorScheme scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    show();
                    String name = "viewer3d-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name, root.getScene().getRoot()));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static ViewerPage show() throws Exception {
        var shell = FxTestToolkit.runAndWait(ViewerPage::create);
        root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, WIDTH, HEIGHT);
        FxTestToolkit.waitForEvents();
        return FxTestToolkit.runAndWait(() -> (ViewerPage) shell.getCurrentPage());
    }

    // a finger down in the middle of the view, moved by the distance in two steps, and lifted
    private static void drag(ViewerPage page, double dx, double dy) {
        var view = page.getView();
        var center = view.localToScene(view.getWidth() / 2, view.getHeight() / 2);
        FakeTouch.press(view.getScene(), center.getX(), center.getY());
        FakeTouch.moveTo(view.getScene(), center.getX() + dx / 2, center.getY() + dy / 2);
        FakeTouch.moveTo(view.getScene(), center.getX() + dx, center.getY() + dy);
        FakeTouch.release(view.getScene(), center.getX() + dx, center.getY() + dy);
    }

    // in the middle of the view, clear of the controls
    private static void doubleTap(ViewerPage page) {
        var view = page.getView();
        FakeTouch.doubleTap(view, view.getWidth() / 2, view.getHeight() / 2);
    }

    // Turns the phone in steps of about 5 degrees and holds it until the view comes to rest. The axis is one of the
    // phone, or of the world if set. w stays positive like in the rotation vector of Android. maxStep gets the largest
    // move of the view per sample [deg]
    private static double[] turn(ViewerPage page, double[] q, double degrees, double axisX, double axisY, double axisZ,
                                 boolean world, double[] maxStep) {
        var orbit = page.getOrbit();
        int steps = Math.max(1, (int) Math.round(Math.abs(degrees) / 5));
        double half = Math.toRadians(degrees / steps) / 2;
        double[] step = {Math.cos(half), axisX * Math.sin(half), axisY * Math.sin(half), axisZ * Math.sin(half)};
        for (int i = 0; i < steps + 60; i++) {
            if (i < steps) {
                q = world ? multiply(step, q) : multiply(q, step);
                double sign = q[0] < 0 ? -1 : 1;
                q = new double[]{sign * q[0], sign * q[1], sign * q[2], sign * q[3]};
            }
            var view = orbit.getOrientation();
            page.applyTiltSample(0, q[0], q[1], q[2], q[3]);
            maxStep[0] = Math.max(maxStep[0], view.computeAngleDegrees(orbit.getOrientation()));
        }
        return q;
    }

    // the phone held still until the view comes to rest
    private static void settle(ViewerPage page, int rotation, double[] q) {
        for (int i = 0; i < 80; i++) {
            page.applyTiltSample(rotation, q[0], q[1], q[2], q[3]);
        }
    }

    private static void assertHeading(double expected, OrbitCamera orbit) {
        assertEquals(0, Math.IEEEremainder(OrbitCamera.computeHeading(orbit.getOrientation()) - expected, 360), 0.06);
    }

    private static int invalidations(OrbitCamera orbit, Runnable action) {
        int[] invalidations = {0};
        InvalidationListener counter = obs -> invalidations[0]++;
        var angles = List.of(orbit.azimuthProperty(), orbit.elevationProperty(), orbit.rollProperty());
        angles.forEach(angle -> angle.addListener(counter));
        action.run();
        angles.forEach(angle -> angle.removeListener(counter));
        return invalidations[0];
    }

    private static double[] about(double degrees, double axisX, double axisY, double axisZ) {
        double half = Math.toRadians(degrees) / 2;
        return new double[]{Math.cos(half), axisX * Math.sin(half), axisY * Math.sin(half), axisZ * Math.sin(half)};
    }

    private static double[] multiply(double[] p, double[] q) {
        return new double[]{
                p[0] * q[0] - p[1] * q[1] - p[2] * q[2] - p[3] * q[3],
                p[0] * q[1] + p[1] * q[0] + p[2] * q[3] - p[3] * q[2],
                p[0] * q[2] - p[1] * q[3] + p[2] * q[0] + p[3] * q[1],
                p[0] * q[3] + p[1] * q[2] - p[2] * q[1] + p[3] * q[0]};
    }

    private static void scroll(ViewerPage page, double deltaY) {
        var view = page.getView();
        Event.fireEvent(view, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false, false, false,
                0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE,
                0, 0, null));
    }

    // two fingers, first apart by the first distance around the middle of the view, then by the second distance around
    // a point 20 px lower
    private static void pinch(ViewerPage page, double from, double to) {
        var view = page.getView();
        var center = view.localToScene(view.getWidth() / 2, view.getHeight() / 2);
        double x = center.getX();
        double y = center.getY();
        touch(view, TouchEvent.TOUCH_PRESSED, 1, point(1, TouchPoint.State.PRESSED, x - from / 2, y));
        touch(view, TouchEvent.TOUCH_PRESSED, 2, point(1, TouchPoint.State.STATIONARY, x - from / 2, y),
                point(2, TouchPoint.State.PRESSED, x + from / 2, y));
        touch(view, TouchEvent.TOUCH_MOVED, 3, point(1, TouchPoint.State.MOVED, x - to / 2, y + 20),
                point(2, TouchPoint.State.MOVED, x + to / 2, y + 20));
        touch(view, TouchEvent.TOUCH_RELEASED, 4, point(1, TouchPoint.State.RELEASED, x - to / 2, y + 20),
                point(2, TouchPoint.State.STATIONARY, x + to / 2, y + 20));
        touch(view, TouchEvent.TOUCH_RELEASED, 5, point(2, TouchPoint.State.RELEASED, x + to / 2, y + 20));
    }

    private static TouchPoint point(int id, TouchPoint.State state, double x, double y) {
        return new TouchPoint(id, state, x, y, x, y, null, new PickResult(null, x, y));
    }

    private static void touch(javafx.scene.Node target, javafx.event.EventType<TouchEvent> type, int set, TouchPoint... points) {
        var changed = points[points.length - 1];
        Event.fireEvent(target, new TouchEvent(type, changed, List.of(points), set, false, false, false, false));
    }

    private static MobileRoot root;
    // upright in portrait and facing the user: the y axis of the phone points up, and the z axis is level
    private static final double[] UPRIGHT = {Math.sqrt(0.5), Math.sqrt(0.5), 0, 0};
    private static final double WIDTH = 390;
    private static final double HEIGHT = 844;

}

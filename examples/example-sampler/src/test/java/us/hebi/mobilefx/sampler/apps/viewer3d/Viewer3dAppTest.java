package us.hebi.mobilefx.sampler.apps.viewer3d;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.beans.InvalidationListener;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TouchEvent;
import javafx.scene.input.TouchPoint;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 3D viewer demo: the T8 loads with its materials, a finger turns it within the elevation's range, the wheel and
 * a pinch zoom within the distance's, a double tap goes back home, the presets turn it at its distance until a finger
 * does, the turntable spins it until anything else moves it, the summary opens the specs, a drag on the controls
 * leaves it alone, and nothing moves at rest
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class Viewer3dAppTest {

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
    public void loadsTheActuatorPerMaterial() {
        var parts = FxTester.runAndWait(() -> MeshFile.load(ViewerPage.class, "t8-actuator.mesh"));
        assertEquals(10, parts.size());
        assertEquals("orange", parts.get(0).getId());
        assertEquals(7731, MeshFile.triangles(parts.get(0)));
        assertEquals(11121, parts.stream().mapToInt(MeshFile::triangles).sum());
    }

    // UIToolbar's capsules 28 pt above the screen's bottom with the iPhone's 34 pt safe area
    @Test
    public void toolbarAboveTheHomeIndicator() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            page.getShell().setSafeArea(new Insets(47, 0, 34, 0));
            root.applyCss();
            root.layout();
            var container = page.getFloatingToolbar().lookup(".container");
            double bottom = container.localToScene(container.getLayoutBounds()).getMaxY();
            assertEquals(28, HEIGHT - bottom, 0.5);
        });
    }

    @Test
    public void aFingerTurnsWithinTheElevation() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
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
            pinch(page, 40, 80);
            assertEquals(distance / 2, orbit.getDistance(), 1e-6, "twice the spread, half the distance");
            assertNotEquals(pivot, orbit.getPivot(), "the fingers' middle moved");
            assertEquals(azimuth, orbit.getAzimuth(), "the first finger did not turn it");
            pinch(page, 10, 400);
            assertEquals(OrbitCamera.MIN_DISTANCE, orbit.getDistance());
        });
    }

    @Test
    public void aDoubleTapGoesBackHome() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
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
    public void thePresetsTurnItUntilAFingerDoes() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var orbit = page.getOrbit();
            var presets = page.getPresets();
            assertEquals(2, presets.getSelectedIndex(), "Iso is the home view");
            var pivot = orbit.getPivot();
            orbit.pan(30, 10, 390);
            scroll(page, 80);
            double distance = orbit.getDistance();
            Touch.tap(presets.getSegments().get(1));
            assertEquals(0, orbit.getAzimuth(), 1e-9);
            assertEquals(OrbitCamera.MAX_ELEVATION, orbit.getElevation());
            assertEquals(distance, orbit.getDistance(), "the presets keep the distance");
            assertEquals(pivot, orbit.getPivot());
            Touch.tap(presets.getSegments().get(0));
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
        FxTester.runAndWait(() -> {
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
            Touch.tap(page.getPresets().getSegments().get(0));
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
        FxTester.runAndWait(() -> {
            var orbit = page.getOrbit();
            var tilt = page.getTilt();
            page.getTurntable().fire();
            tilt.fire();
            assertTrue(tilt.isSelected());
            assertFalse(page.getTurntable().isSelected(), "tilt stops the turntable");
            assertFalse(orbit.isAnimating());
            assertEquals(-1, page.getPresets().getSelectedIndex(), "a tilt is no preset");

            // from where it was held, 10 degrees about the phone's y moves to the model's right: a lower azimuth
            double azimuth = orbit.getAzimuth();
            double elevation = orbit.getElevation();
            page.applyTiltSample(1, 0, 0, 0);
            assertEquals(azimuth, orbit.getAzimuth(), "no jump when tilt goes on");
            assertEquals(elevation, orbit.getElevation());
            for (int i = 0; i < 60; i++) {
                page.applyTiltSample(Math.cos(Math.toRadians(5)), 0, Math.sin(Math.toRadians(5)), 0);
            }
            assertEquals(azimuth - 10, orbit.getAzimuth(), 0.05);
            assertEquals(elevation, orbit.getElevation(), 1e-9);

            // and from there 10 degrees flatter, about the phone's x, looks from higher up
            tilt.fire();
            tilt.fire();
            azimuth = orbit.getAzimuth();
            page.applyTiltSample(1, 0, 0, 0);
            for (int i = 0; i < 60; i++) {
                page.applyTiltSample(Math.cos(Math.toRadians(5)), -Math.sin(Math.toRadians(5)), 0, 0);
            }
            assertEquals(azimuth, orbit.getAzimuth(), 1e-9);
            assertEquals(elevation + 10, orbit.getElevation(), 0.05);

            // a phone at rest moves nothing
            int[] invalidations = {0};
            InvalidationListener counter = obs -> invalidations[0]++;
            orbit.azimuthProperty().addListener(counter);
            orbit.elevationProperty().addListener(counter);
            for (int i = 0; i < 10; i++) {
                page.applyTiltSample(Math.cos(Math.toRadians(5)), -Math.sin(Math.toRadians(5)), 0, 0);
            }
            assertEquals(0, invalidations[0]);
            orbit.azimuthProperty().removeListener(counter);
            orbit.elevationProperty().removeListener(counter);

            drag(page, 60, 30);
            assertFalse(tilt.isSelected(), "a finger ends it");
            tilt.fire();
            Touch.tap(page.getPresets().getSegments().get(0));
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

    @Test
    public void theSummaryOpensTheSpecs() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.getSummary().fire());
        FxTester.waitForEvents();
        assertTrue(FxTester.runAndWait(() -> page.getSpecs().isShowing()));
        FxTester.runAndWait(() -> page.getSpecs().hide());
        FxTester.waitForEvents();
    }

    @Test
    public void aDragOnTheControlsLeavesItAlone() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var orbit = page.getOrbit();
            double azimuth = orbit.getAzimuth();
            for (Node control : List.of(page.getPresets().getParent(), page.getSummary())) {
                var at = control.localToScene(control.getLayoutBounds().getCenterX(), control.getLayoutBounds().getCenterY());
                Touch.press(control.getScene(), at.getX(), at.getY());
                Touch.drag(control.getScene(), at.getX() + 60, at.getY());
                Touch.release(control.getScene(), at.getX() + 60, at.getY());
            }
            assertEquals(azimuth, orbit.getAzimuth());
            assertEquals(2, page.getPresets().getSelectedIndex());
        });
    }

    @Test
    public void nothingMovesAtRest() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var scene = page.getView().getScene();
            FxTester.settle(scene);
            var orbit = page.getOrbit();
            double azimuth = orbit.getAzimuth();
            drag(page, 40, 20);
            FxTester.settle(scene);
            MobileTheme.animationsProperty().set(Animations.FULL);
            try {
                doubleTap(page);
                assertTrue(orbit.isAnimating(), "the way back home is animated");
                FxTester.settle(scene);
                assertFalse(orbit.isAnimating());
                assertEquals(azimuth, orbit.getAzimuth(), 1e-9);
            } finally {
                MobileTheme.animationsProperty().set(Animations.OFF);
            }
        });
    }

    @Test
    public void snapshotInEveryTheme() throws Exception {
        var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots", "apps"));
        snapshots.setScale(1);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (ColorScheme scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    show();
                    String name = "viewer3d-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTester.runAndWait(() -> snapshots.write(name, root.getScene().getRoot()));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static ViewerPage show() throws Exception {
        var shell = FxTester.runAndWait(Viewer3dApp::create);
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, WIDTH, HEIGHT);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (ViewerPage) shell.getCurrentPage());
    }

    // a finger down on the view's middle, moved by the distance in two steps and lifted
    private static void drag(ViewerPage page, double dx, double dy) {
        var view = page.getView();
        var center = view.localToScene(view.getWidth() / 2, view.getHeight() / 2);
        Touch.press(view.getScene(), center.getX(), center.getY());
        Touch.drag(view.getScene(), center.getX() + dx / 2, center.getY() + dy / 2);
        Touch.drag(view.getScene(), center.getX() + dx, center.getY() + dy);
        Touch.release(view.getScene(), center.getX() + dx, center.getY() + dy);
    }

    // on the view's middle, clear of the controls
    private static void doubleTap(ViewerPage page) {
        var view = page.getView();
        Touch.doubleTap(view, view.getWidth() / 2, view.getHeight() / 2);
    }

    private static void scroll(ViewerPage page, double deltaY) {
        var view = page.getView();
        Event.fireEvent(view, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, false, false, false, false, false,
                0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE,
                0, 0, null));
    }

    // two fingers apart by the first spread around the view's middle, then by the second around a point 20 px lower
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
    private static final double WIDTH = 390;
    private static final double HEIGHT = 844;

}

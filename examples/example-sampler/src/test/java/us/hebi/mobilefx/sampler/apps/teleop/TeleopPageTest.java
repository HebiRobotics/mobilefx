package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.application.ColorScheme;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.DeviceKind;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.OrientationLock;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopPage.SpeedMode;
import us.hebi.mobilefx.sampler.apps.teleop.TeleopPage.ViewMode;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.SystemServices;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Robot Teleop pattern: landscape orientation lock on phones, a portrait tablet layout, Sim mode default with
 * desktop Camera fallback, Slow | Normal velocity scaling, emergency STOP latch, and zero-drift idle state.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class TeleopPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.DARK);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @Test
    public void opensInLandscapeSimModeAtRest() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(OrientationLock.LANDSCAPE, page.getOrientationLock());
            assertTrue(page.isKeepScreenOn());
            assertFalse(page.isTopAppBarVisible());
            assertFalse(page.isTabBarVisible());
            assertTrue(page.isExtendsUnderSystemBars());
            assertEquals(Appearance.DARK, page.getSystemBarsAppearance());
            assertNotNull(page.getContent().lookup(".close-button"));
            assertNotNull(page.getContent().lookup(".info-button"));
            assertEquals(ViewMode.SIM, page.getViewMode());
            assertEquals(SpeedMode.NORMAL, page.getSpeedMode());
            assertFalse(page.isEmergencyStopped());
            assertEquals("0.00 m/s", page.getDriveReadout().getText());
            assertEquals("0.00 rad/s", page.getSteerReadout().getText());
            assertEquals("Hold sticks to drive", page.getDeadmanLabel().getText());
        });
    }

    @Test
    public void speedModeScalesLinearAndAngularVelocity() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            page.setCommand(0.5, 0.5);
            assertEquals(0.60, page.getLinearVelocity(), 1e-3);
            assertEquals(-0.75, page.getAngularVelocity(), 1e-3);
            assertEquals("0.60 m/s", page.getDriveReadout().getText());
            assertEquals("-0.75 rad/s", page.getSteerReadout().getText());

            page.setCommand(0.5, 0.001);
            assertEquals("0.00 rad/s", page.getSteerReadout().getText(), "no sign on a zero");
            assertEquals("Driving · Normal", page.getDeadmanLabel().getText());

            page.getSpeedModeControl().setSelectedIndex(SpeedMode.SLOW.ordinal());
            page.setCommand(0.5, 0.5);
            assertEquals(SpeedMode.SLOW, page.getSpeedMode());
            assertTrue(page.getLinearVelocity() < 0.30);
            assertEquals("Driving · Slow", page.getDeadmanLabel().getText());

            page.setCommand(0, 0);
            assertEquals(0.0, page.getLinearVelocity(), 1e-6);
            assertEquals(0.0, page.getAngularVelocity(), 1e-6);
        });
    }

    @Test
    public void emergencyStopZeroesVelocityAndResetsCleanly() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            page.setCommand(1.0, -0.5);
            assertTrue(page.getLinearVelocity() > 0.5);

            page.getStopButton().fire();
            assertTrue(page.isEmergencyStopped());
            assertEquals("RESET", page.getStopButton().getText());
            assertEquals(0.0, page.getLinearVelocity(), 1e-6);
            assertEquals(0.0, page.getAngularVelocity(), 1e-6);

            // Commands while stopped stay zeroed
            page.setCommand(1.0, 1.0);
            assertEquals(0.0, page.getLinearVelocity(), 1e-6);

            // Tapping RESET clears E-STOP
            page.getStopButton().fire();
            assertFalse(page.isEmergencyStopped());
            assertEquals("STOP", page.getStopButton().getText());
        });
    }

    @FxTest
    public void rightSteerCurvesRight() throws Exception {
        var page = page(show());
        page.setCommand(1.0, 0.5);
        FxTestToolkit.advance(Duration.seconds(1));
        assertTrue(page.getAngularVelocity() < 0, "a right turn is negative rad/s");
        assertTrue(page.getNorthMeters() > 0.5, "drives forward");
        assertTrue(page.getEastMeters() > 0.05, "to the right of its start heading");
        assertTrue(page.getRoverRotation() > 10, "the rover turns clockwise on the north-up screen");

        var xs = new double[31];
        var ys = new double[31];
        page.computePreviewPath(xs, ys);
        assertTrue(ys[30] < -20, "the preview leads up the screen");
        assertTrue(xs[30] > 20, "and bends right");
        page.setCommand(0, 0);
    }

    @FxTest
    public void trailAgesWithDrivingAndRestsWithTheRover() throws Exception {
        var page = page(show());
        page.setCommand(1.0, 0.5);
        FxTestToolkit.advance(Duration.seconds(1));
        int length = page.getTrailSampleCount();
        double driven = page.getDriveTime();
        assertTrue(length > 10, "samples the path while driving");

        page.setCommand(0, 0);
        FxTestToolkit.advance(Duration.seconds(1));
        assertEquals(length, page.getTrailSampleCount());
        assertEquals(driven, page.getDriveTime(), 1e-9, "the trail does not age at rest");
        assertTrue(FxTestToolkit.isIdle(page.getContent().getScene()), "nothing redraws at rest");
    }

    @FxTest
    public void snapshotsWhileDriving() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double scale : new double[]{1, 1.3}) {
                    FxTestToolkit.useTheme(platform, ColorScheme.DARK);
                    FxTestToolkit.runAndWait(() -> SystemServices.setSystemFontScale(new SimpleDoubleProperty(scale)));
                    var page = page(show());
                    page.setCommand(0.8, 0.6);
                    FxTestToolkit.advance(Duration.seconds(3));
                    String name = "teleop-driving-" + MobileTheme.getName() + (scale == 1 ? "" : "-text-" + scale);
                    snapshots.write(name + ".png", page.getContent().getScene().getRoot());
                    page.setCommand(0, 0);
                }
            }
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemFontScale(null));
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.DARK);
        }
    }

    @Test
    public void worldZoomScalesWithViewportHeight() {
        assertEquals(1.0, TeleopPage.computeWorldZoom(852, 393), 1e-6, "phone baseline");
        assertEquals(1.0, TeleopPage.computeWorldZoom(720, 360), 1e-6, "never shrinks on smaller phones");
        assertEquals(2.0, TeleopPage.computeWorldZoom(1180, 820), 1e-6, "iPad landscape caps at 2x");
        assertTrue(TeleopPage.computeWorldZoom(1000, 600) > 1.4 && TeleopPage.computeWorldZoom(1000, 600) < 1.6, "intermediate tablet scales smoothly");
    }

    @Test
    public void locksLandscapeExceptOnTablets() {
        assertEquals(OrientationLock.LANDSCAPE, TeleopPage.getOrientationLockFor(Optional.empty()), "desktop");
        assertEquals(OrientationLock.LANDSCAPE, TeleopPage.getOrientationLockFor(Optional.of(DeviceKind.PHONE)));
        assertNull(TeleopPage.getOrientationLockFor(Optional.of(DeviceKind.TABLET)), "iPadOS refuses the lock");
    }

    @Test
    public void controlsFitAPortraitTablet() throws Exception {
        var shell = SamplerTests.show(TeleopPage::create, 834, 1194, new Insets(24, 0, 20, 0));
        var page = page(shell);
        FxTestToolkit.runAndWait(() -> {
            var scene = page.getContent().getScene();
            var safeArea = new BoundingBox(0, 24, scene.getWidth(), scene.getHeight() - 24 - 20);
            var hudBar = (Parent) page.getContent().lookup(".teleop-hud-bar");
            var bottomRow = (Parent) page.getContent().lookup(".teleop-bottom");
            var controls = new ArrayList<Node>();
            controls.addAll(hudBar.getParent().getChildrenUnmodifiable());
            controls.addAll(hudBar.getChildrenUnmodifiable());
            controls.addAll(bottomRow.getChildrenUnmodifiable());
            controls.removeIf(node -> node.getClass() == Region.class);
            controls.remove(hudBar);
            for (var node : controls) {
                var bounds = node.localToScene(node.getLayoutBounds());
                assertTrue(safeArea.contains(bounds), node + " inside the safe area at " + bounds);
            }
            assertNoOverlap(hudBar.getParent().getChildrenUnmodifiable());
            assertNoOverlap(hudBar.getChildrenUnmodifiable());
            assertNoOverlap(bottomRow.getChildrenUnmodifiable());
            var top = hudBar.getParent().localToScene(hudBar.getParent().getLayoutBounds());
            var bottom = bottomRow.localToScene(bottomRow.getLayoutBounds());
            assertTrue(top.getMaxY() <= bottom.getMinY(), "the top row above the sticks");
        });
    }

    @Test
    public void sticksStayInPlaceWhenTheReadoutsTurnNegative() throws Exception {
        var shell = show();
        var page = page(shell);
        var scene = FxTestToolkit.runAndWait(() -> page.getContent().getScene());
        var before = FxTestToolkit.runAndWait(() -> stickBounds(page));
        assertEquals(2, before.size(), "drive and steer");
        FxTestToolkit.runAndWait(() -> page.setCommand(-1, 1));
        FxTestToolkit.runLayoutPulse(scene);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(page.getDriveReadout().getText().startsWith("-"), page.getDriveReadout().getText());
            assertTrue(page.getSteerReadout().getText().startsWith("-"), page.getSteerReadout().getText());
            assertEquals(before, stickBounds(page));
        });
    }

    private static List<Bounds> stickBounds(TeleopPage page) {
        var bounds = new ArrayList<Bounds>();
        for (var stick : page.getContent().lookupAll(".joystick")) {
            bounds.add(stick.localToScene(stick.getLayoutBounds()));
        }
        return bounds;
    }

    @Test
    public void cameraToggleFallsBackToSimOnDesktop() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            page.getViewModeControl().setSelectedIndex(ViewMode.CAMERA.ordinal());
            assertEquals(ViewMode.SIM, page.getViewMode(), "falls back to Sim on desktop without MobileCamera");
        });
    }

    private static void assertNoOverlap(List<Node> nodes) {
        for (int i = 0; i < nodes.size(); i++) {
            for (int j = i + 1; j < nodes.size(); j++) {
                var a = nodes.get(i).localToScene(nodes.get(i).getLayoutBounds());
                var b = nodes.get(j).localToScene(nodes.get(j).getLayoutBounds());
                boolean overlap = Math.min(a.getMaxX(), b.getMaxX()) > Math.max(a.getMinX(), b.getMinX())
                        && Math.min(a.getMaxY(), b.getMaxY()) > Math.max(a.getMinY(), b.getMinY());
                assertFalse(overlap,
                        nodes.get(i) + " at " + a + " overlaps " + nodes.get(j) + " at " + b);
            }
        }
    }

    private static Shell show() throws Exception {
        return SamplerTests.show(TeleopPage::create, 852, 393);
    }

    private static TeleopPage page(Shell shell) {
        return FxTestToolkit.runAndWait(() -> (TeleopPage) shell.getCurrentPage());
    }

}

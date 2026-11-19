package us.hebi.mobilefx.sampler.apps.teleop;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.Joystick;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.ScreenOrientation;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Teleop demo: the left stick raises the mast and the right one moves the picture, both back at rest on release, stop holds both
 * sticks until play resumes them, the page keeps the phone in landscape and its picture runs under the system bars. On the live camera the
 * right stick moves a ring over it instead, Photo | Camera shows only where there is a camera, the battery only where the phone tells
 * its level, the screen stays on, the right stick turns the heading
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class TeleopAppTest {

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
    public void theLeftStickRaisesTheMastWhileHeld() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertEquals(Joystick.Axis.VERTICAL, page.getMastStick().getAxis());
            assertEquals("Mast 1.2 m", page.getMast().getText());
            push(page.getMastStick(), 0, -40);
            assertTrue(Double.parseDouble(page.getMast().getText().split(" ")[1]) > 1.2, page.getMast().getText());
            release(page.getMastStick());
            assertEquals("Mast 1.2 m", page.getMast().getText(), "at rest on release");
        });
    }

    @Test
    public void theRightStickMovesThePictureBothWays() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            var picture = page.getPicture();
            push(page.getCamera(), 30, -30);
            assertTrue(picture.getTranslateX() < 0, "right turns the view right: " + picture.getTranslateX());
            assertTrue(picture.getTranslateY() > 0, "up tilts the view up: " + picture.getTranslateY());
            release(page.getCamera());
            assertEquals(0, picture.getTranslateX(), 1e-9);
            assertEquals(0, picture.getTranslateY(), 1e-9);
        });
    }

    @Test
    public void onTheLiveCameraTheRightStickMovesTheRingUpToTheEdges() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.setLive(true));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var content = page.<Region>getContent().getChildrenUnmodifiable();
            assertInstanceOf(NativeView.class, content.getFirst(), "the camera in place of the picture");
            assertSame(page.getRing(), content.get(1), "the ring over the camera, under the controls");
            var ring = page.getRing();
            push(page.getCamera(), 30, -30);
            assertTrue(ring.getTranslateX() > 0, "right moves the ring right: " + ring.getTranslateX());
            assertTrue(ring.getTranslateY() < 0, "up moves the ring up: " + ring.getTranslateY());
            release(page.getCamera());
            push(page.getCamera(), 400, 0);
            assertEquals((WIDTH - ring.getWidth()) / 2, ring.getTranslateX(), 1e-9, "at the edge at full deflection");
            release(page.getCamera());
            assertEquals(0, ring.getTranslateX(), 1e-9);
            assertEquals(0, ring.getTranslateY(), 1e-9);
        });
    }

    @Test
    public void backOnThePictureTheRightStickPansItAgain() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.setLive(true));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            page.setLive(false);
            var content = page.<Region>getContent().getChildrenUnmodifiable();
            assertSame(page.getPicture(), content.getFirst());
            assertFalse(content.contains(page.getRing()));
            push(page.getCamera(), 30, -30);
            assertTrue(page.getPicture().getTranslateX() < 0, "pans: " + page.getPicture().getTranslateX());
            release(page.getCamera());
        });
    }

    @Test
    public void leavingTheSceneGoesBackToThePicture() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.setLive(true));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var handle = page.getPreviewHandle();
            root.getScene().setRoot(new Group());
            assertFalse(page.isLive());
            assertEquals(0, page.getLive().getSelectedIndex(), "back on Photo");
            assertSame(page.getPicture(), page.<Region>getContent().getChildrenUnmodifiable().getFirst());
            assertTrue(handle.isClosed(), "the camera's view closed");
            assertNull(page.getPreviewHandle());
        });
    }

    @Test
    public void photoClosesTheCameraForANewOneNextTime() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> page.setLive(true));
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var first = page.getPreviewHandle();
            var view = page.<Region>getContent().getChildrenUnmodifiable().getFirst();
            page.getLive().setSelectedIndex(0);
            assertTrue(first.isClosed(), "closed on Photo");
            assertNull(page.getPreviewHandle());
            page.setLive(true);
            assertNotSame(first, page.getPreviewHandle());
            assertFalse(page.getPreviewHandle().isClosed());
            assertNotSame(view, page.<Region>getContent().getChildrenUnmodifiable().getFirst(), "a new view for it");
        });
    }

    @Test
    public void theSegmentsFollowTheLiveCamera() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertEquals(0, page.getLive().getSelectedIndex(), "Photo at first");
            page.setLive(true);
            assertEquals(1, page.getLive().getSelectedIndex());
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            page.getLive().setSelectedIndex(0);
            assertFalse(page.isLive(), "Photo goes back to the picture");
            assertSame(page.getPicture(), page.<Region>getContent().getChildrenUnmodifiable().getFirst());
        });
    }

    @Test
    public void noSegmentsWithoutACamera() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertFalse(page.getLive().isVisible());
            assertFalse(page.getLive().isManaged());
            assertFalse(page.isLive());
        });
    }

    @Test
    public void theShutterIsHiddenInPhotoModeAndFailsWithASnackbarWithoutAPreview() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertFalse(page.getShutter().isVisible());
            assertFalse(page.getShutter().isManaged());
            page.takeStill();
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals("No still: the camera is not running",
                ((Snackbar) root.getScene().getRoot().lookup(".snackbar")).getMessage()));
    }

    @Test
    public void noBatteryWhileTheLevelIsUnknown() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertTrue(Double.isNaN(MobilePlatform.getBatteryLevel()), "the JVM does not tell");
            assertFalse(page.getBattery().isVisible());
            assertFalse(page.getBattery().isManaged());
        });
    }

    @Test
    public void theBatteryGoesBeforeTheCompass() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            page.updateBattery(80);
            var battery = page.getBattery();
            assertSame(page.getDot().getParent(), battery.getParent(), "in the status pill");
            var bar = (BorderPane) ((BorderPane) page.<Region>getContent().lookup(".teleop-overlay")).getTop();
            boolean withoutBatteryWithCompass = false;
            for (double width = WIDTH; width >= 300; width -= 10) {
                bar.resize(width, bar.getHeight());
                bar.requestLayout();
                bar.layout();
                if (!bar.getCenter().isVisible()) {
                    assertFalse(battery.isVisible(), "the battery before the compass at " + width);
                }
                withoutBatteryWithCompass |= !battery.isVisible() && bar.getCenter().isVisible();
            }
            assertTrue(withoutBatteryWithCompass, "a width without the battery but with the compass");
        });
    }

    @Test
    public void keepsTheScreenOn() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> assertTrue(page.isKeepScreenOn()));
    }

    @Test
    public void stopHoldsBothSticksUntilResume() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertEquals("Connected", page.getDot().getAccessibleText());
            assertEquals(Icons.STOP, page.getStop().getIcon());
            assertEquals("Stop", page.getStop().getAccessibleText());
            page.getStop().fire();
            assertTrue(page.getMastStick().isDisabled());
            assertTrue(page.getCamera().isDisabled());
            assertTrue(page.getRing().isDisabled(), "the ring held with the stick");
            assertEquals("Stopped", page.getDot().getAccessibleText());
            assertEquals(Icons.PLAY, page.getStop().getIcon());
            assertEquals("Resume", page.getStop().getAccessibleText());
            page.getStop().fire();
            assertFalse(page.getMastStick().isDisabled());
            assertFalse(page.getCamera().isDisabled());
            assertFalse(page.getRing().isDisabled());
            assertEquals("Connected", page.getDot().getAccessibleText());
            assertEquals(Icons.STOP, page.getStop().getIcon());
            assertEquals("Stop", page.getStop().getAccessibleText());
        });
    }

    @Test
    public void theRightStickTurnsTheHeading() throws Exception {
        var page = show();
        FxTester.runAndWait(() -> {
            assertEquals("300°", page.getHeading().getText());
            push(page.getCamera(), 400, 0);
            assertEquals("0°", page.getHeading().getText(), "wraps at full deflection");
            release(page.getCamera());
            assertEquals("300°", page.getHeading().getText());
        });
    }

    @Test
    public void asksForLandscapeWhileShown() throws Exception {
        show();
        FxTester.runAndWait(() -> assertEquals(ScreenOrientation.LANDSCAPE, MobileTheme.getAppliedOrientationLock()));
    }

    @Test
    public void lightStatusBarIconsOverThePicture() throws Exception {
        var told = new ArrayList<Appearance>();
        FxTester.runAndWait(() -> MobileTheme.Host.setSystemAppearance(told::add));
        try {
            show();
            FxTester.runAndWait(() -> assertEquals(Appearance.DARK, told.getLast()));
        } finally {
            FxTester.runAndWait(() -> MobileTheme.Host.setSystemAppearance(null));
        }
    }

    @Test
    public void pictureUnderTheSystemBarsAndTheControlsOutOfThem() throws Exception {
        var page = show(SAFE_AREA);
        FxTester.runAndWait(() -> {
            Region content = page.getContent();
            assertEquals(new BoundingBox(0, 0, WIDTH, HEIGHT), inScene(content));
            var picture = (Region) content.getChildrenUnmodifiable().getFirst();
            assertEquals(WIDTH, picture.getWidth());
            assertEquals(HEIGHT, picture.getHeight());
            assertEquals(new BoundingBox(59, 0, WIDTH - 2 * 59, HEIGHT - 21), inScene(content.lookup(".teleop-overlay")));
        });
    }

    // the top bar ran off both ends on the iPhone 14 Pro and the S20 in landscape with the segments, the battery and
    // the shutter in it, so close and STOP were out of reach (phones round 93edc7a08)
    @Test
    public void theBarsButtonsAreOnTheScreen() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTester.useTheme(platform, ColorScheme.LIGHT);
                boolean ios = platform == MobileOs.IOS;
                double width = ios ? 852 : 800;
                var safeArea = ios ? new Insets(0, 59, 21, 59) : new Insets(24, 48, 0, 24);
                var page = show(safeArea, width, ios ? 393 : 360);
                FxTester.runAndWait(() -> {
                    page.getLive().setVisible(true);
                    page.getLive().setManaged(true);
                    page.updateBattery(100);
                    page.setLive(true);
                });
                FxTester.waitForEvents();
                FxTester.runAndWait(() -> {
                    var bar = ((BorderPane) page.<Region>getContent().lookup(".teleop-overlay")).getTop();
                    var buttons = new ArrayList<Node>();
                    collect(bar, buttons);
                    assertEquals(6, buttons.size(), platform + " close, Photo, Camera, the shutter, stop and the gear");
                    for (var button : buttons) {
                        var at = inScene(button);
                        assertTrue(at.getMinX() >= safeArea.getLeft() && at.getMaxX() <= width - safeArea.getRight(),
                                platform + " " + button + " at " + at);
                    }
                    // the intro's gear at the top right (phones nvd5)
                    var gear = inScene(page.getSettings());
                    assertTrue(buttons.stream().allMatch(button -> inScene(button).getMaxX() <= gear.getMaxX()),
                            platform + " the rightmost at " + gear);
                    assertTrue(gear.getMaxY() <= safeArea.getTop() + 80, platform + " at the top at " + gear);
                    assertEquals(Icons.SETTINGS, page.getSettings().getIcon(), platform + " a gear");
                    var sides = ((BorderPane) bar).getChildren().stream().filter(Node::isManaged)
                            .map(TeleopAppTest::inScene).sorted(Comparator.comparingDouble(Bounds::getMinX)).toList();
                    for (int i = 1; i < sides.size(); i++) {
                        assertTrue(sides.get(i - 1).getMaxX() <= sides.get(i).getMinX(), platform + " apart " + sides);
                    }
                });
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    // the controls a tap fires, the icon buttons among them
    private static void collect(Node node, List<Node> buttons) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof ButtonBase || node instanceof IconButton) {
            buttons.add(node);
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, buttons));
        }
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
                    String name = "teleop-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTester.runAndWait(() -> snapshots.write(name, root.getScene().getRoot()));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static TeleopPage show() throws Exception {
        return show(null);
    }

    // on a phone with the safe area, null for none
    private static TeleopPage show(Insets safeArea) throws Exception {
        return show(safeArea, WIDTH, HEIGHT);
    }

    private static TeleopPage show(Insets safeArea, double width, double height) throws Exception {
        var shell = FxTester.runAndWait(TeleopApp::create);
        FxTester.runAndWait(() -> shell.setSafeArea(safeArea));
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, width, height);
        FxTester.waitForEvents();
        return FxTester.runAndWait(() -> (TeleopPage) shell.getCurrentPage());
    }

    private static Bounds inScene(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }

    // a finger down on the stick's middle and moved by the distance
    private static void push(Joystick stick, double dx, double dy) {
        var center = stick.localToScene(stick.getWidth() / 2, stick.getHeight() / 2);
        Touch.press(stick);
        Touch.drag(stick.getScene(), center.getX() + dx / 2, center.getY() + dy / 2);
        Touch.drag(stick.getScene(), center.getX() + dx, center.getY() + dy);
    }

    private static void release(Joystick stick) {
        var center = stick.localToScene(stick.getWidth() / 2, stick.getHeight() / 2);
        Touch.release(stick.getScene(), center.getX(), center.getY());
    }

    private static MobileRoot root;
    private static final double WIDTH = 844;
    private static final double HEIGHT = 390;
    // the iPhone 14 Pro's in landscape
    private static final Insets SAFE_AREA = new Insets(0, 59, 21, 59);

}

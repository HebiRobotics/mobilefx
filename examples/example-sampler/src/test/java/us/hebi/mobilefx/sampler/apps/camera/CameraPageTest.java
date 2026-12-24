package us.hebi.mobilefx.sampler.apps.camera;

import javafx.application.ColorScheme;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.NativeView;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.SegmentedControl;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.Samples;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Native Camera demo. The desktop says that it runs on the phone. The viewfinder shows the camera under the grid,
 * the level, and the controls, and the top bar fits the width of a phone. The grid, fill, Photo | Video, and the
 * microphone can be switched. The level turns with gravity, and it turns yellow with one haptic tick when level.
 * Leaving closes the view and stops the accelerometer, and nothing redraws at rest.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class CameraPageTest {

    @FxTest
    public void theDesktopSaysItRunsOnThePhone() throws Exception {
        var page = show();
        assertFalse(page.isLive());
        assertTrue(page.isTopAppBarVisible(), "the page's bar for close, the look and the intro");
        var empty = assertInstanceOf(EmptyState.class, page.getContent());
        assertEquals("Runs on the phone", empty.getTitle());
        assertNull(page.getPreview());
        assertFalse(page.isSensing());
        FxTestToolkit.waitForIdle(scene(page));
        assertTrue(FxTestToolkit.isIdle(scene(page)));
    }

    @FxTest
    public void liveTheCameraIsUnderTheGridTheLevelAndTheControls() throws Exception {
        var page = show();
        page.setLive(true);
        var children = page.<Region>getContent().getChildrenUnmodifiable();
        assertInstanceOf(NativeView.class, children.getFirst(), "the camera at the bottom");
        assertSame(page.getPreview(), children.getFirst());
        assertEquals(List.of(page.getGrid(), page.getLevel()), children.subList(1, 3));
        assertSame(page.getOverlay(), children.getLast(), "the controls on top");
        assertFalse(page.isTopAppBarVisible());
        assertTrue(page.isExtendsUnderSystemBars());
        assertTrue(page.isKeepScreenOn());
        assertEquals(Appearance.DARK, page.getSystemBarsAppearance());
        assertTrue(page.isSensing(), "the accelerometer for the level");
        assertNull(page.getOrientationLock(), "turns with the phone");
        FxTestToolkit.waitForIdle(scene(page));
        assertTrue(FxTestToolkit.isIdle(scene(page)), "nothing redraws without a sample");
    }

    @FxTest
    public void theGridAndFillToggle() throws Exception {
        var page = show();
        page.setLive(true);
        assertTrue(page.getGrid().isVisible(), "the grid on at first");
        page.getGridButton().fire();
        assertFalse(page.getGrid().isVisible());
        page.getGridButton().fire();
        assertTrue(page.getGrid().isVisible());
        assertTrue(page.getFill().isSelected(), "fill at first");
        page.getFill().fire();
        assertFalse(page.getFill().isSelected(), "fit");
    }

    @FxTest
    public void videoShowsTheMicrophoneWhichToggles() throws Exception {
        var page = show();
        page.setLive(true);
        assertEquals(0, page.getMode().getSelectedIndex(), "Photo at first");
        assertFalse(page.getMic().isVisible(), "a spacer in its place");
        assertEquals("Take photo", page.getShutter().getAccessibleText());
        page.getMode().setSelectedIndex(1);
        assertTrue(page.getMic().isVisible());
        assertEquals("Record video", page.getShutter().getAccessibleText());
        assertTrue(page.getShutter().getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("video")));
        assertTrue(page.getMic().isSelected(), "sound on at first");
        page.getMic().fire();
        assertFalse(page.getMic().isSelected());
        assertEquals(Icons.MIC_OFF, page.getMic().getIcon());
        FxTestToolkit.waitForIdle(scene(page));
        assertEquals(scene(page).getWidth() / 2, Nodes.getSceneBounds(page.getShutter()).getCenterX(), 1, "the shutter in the middle");
        page.getMode().setSelectedIndex(0);
        assertFalse(page.getMic().isVisible());
    }

    // close, grid, fill, look, and info on the iPhone 14 Pro and the S20 in portrait
    @Test
    public void theTopBarFitsAPhonesWidth() throws Exception {
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                FxTestToolkit.useTheme(platform, ColorScheme.LIGHT);
                boolean ios = platform.isIos();
                double width = ios ? 393 : 360;
                var safeArea = ios ? new Insets(59, 0, 34, 0) : new Insets(24, 0, 48, 0);
                var page = show(safeArea, width, ios ? 852 : 800);
                FxTestToolkit.runAndWait(() -> page.setLive(true));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var buttons = new ArrayList<Node>();
                    collect(page.getOverlay().getTop(), buttons);
                    assertEquals(5, buttons.size(), platform + " close, grid, fill, look and info " + buttons);
                    var sorted = buttons.stream().map(Nodes::getSceneBounds).sorted(Comparator.comparingDouble(Bounds::getMinX)).toList();
                    for (int i = 0; i < sorted.size(); i++) {
                        var at = sorted.get(i);
                        assertTrue(at.getMinX() >= 0 && at.getMaxX() <= width && at.getMinY() >= safeArea.getTop(), platform + " at " + at);
                        assertTrue(i == 0 || sorted.get(i - 1).getMaxX() <= at.getMinX(), platform + " apart " + sorted);
                    }
                });
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    @FxTest
    public void theLevelTurnsWithGravityAndTicksOnceWhenLevel() throws Exception {
        var page = show();
        page.setLive(true);
        var haptics = new AtomicInteger();
        page.setOnLevel(haptics::incrementAndGet);
        for (int i = 0; i < 3; i++) {
            page.updateHorizon(0, 9.81, 0);
        }
        assertEquals("0.0°", page.getReadout().getText());
        assertEquals(0, page.getHorizon().getRotate(), 1e-9);
        assertTrue(isLevel(page), "level upright");
        assertEquals(1, haptics.get(), "one tick on getting level");

        // tilted by 30 degrees, so the horizon turns the other way to stay with the real one
        for (int i = 0; i < 90; i++) {
            page.updateHorizon(4.9, 8.5, 0);
        }
        assertEquals(30, page.getHorizon().getRotate(), 0.2);
        assertEquals("30.0°", page.getReadout().getText());
        assertFalse(isLevel(page));
        assertEquals(1, haptics.get());

        // stays level within a degree after the tick, without another tick
        for (int i = 0; i < 60; i++) {
            page.updateHorizon(0, 9.81, 0);
        }
        assertEquals(2, haptics.get(), "level again");
        for (int i = 0; i < 30; i++) {
            page.updateHorizon(9.81 * Math.sin(Math.toRadians(0.8)), 9.81 * Math.cos(Math.toRadians(0.8)), 0);
        }
        assertTrue(isLevel(page), "0.8 degrees is still level");
        for (int i = 0; i < 30; i++) {
            page.updateHorizon(0, 9.81, 0);
        }
        assertEquals(2, haptics.get(), "no tick within the band");

        // flat on a table the level holds still
        double rotate = page.getHorizon().getRotate();
        page.updateHorizon(0.3, -0.4, 9.8);
        assertEquals(rotate, page.getHorizon().getRotate());
        assertTrue(page.getLevel().getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("flat")));
    }

    @FxTest
    public void aPhoneAtRestRedrawsNothingAndATurnThroughAFullCircleEndsLevel() throws Exception {
        var page = show();
        page.setLive(true);
        for (int i = 0; i < 60; i++) {
            page.updateHorizon(4.9, 8.5, 0);
        }
        // at rest the same samples change neither the rotation nor the text
        var rotate = page.getHorizon().rotateProperty();
        var text = page.getReadout().textProperty();
        var changes = new AtomicInteger();
        rotate.addListener((observable, before, after) -> changes.incrementAndGet());
        text.addListener((observable, before, after) -> changes.incrementAndGet());
        for (int i = 0; i < 60; i++) {
            page.updateHorizon(4.9, 8.5, 0);
        }
        assertEquals(0, changes.get(), "no redraw at rest");

        // turned once around in steps of 30 degrees, then held upright
        for (int step = 1; step <= 12; step++) {
            double angle = Math.toRadians(30 + 30 * step);
            for (int i = 0; i < 20; i++) {
                page.updateHorizon(9.81 * Math.sin(angle), 9.81 * Math.cos(angle), 0);
            }
        }
        for (int i = 0; i < 60; i++) {
            page.updateHorizon(0, 9.81, 0);
        }
        assertEquals(0, page.getHorizon().getRotate(), 0.1);
        assertTrue(isLevel(page), "level after a full turn");
    }

    @FxTest
    public void leavingClosesTheViewAndStopsTheAccelerometer() throws Exception {
        var page = show();
        page.setLive(true);
        var preview = page.getPreview();
        scene(page).setRoot(new StackPane());
        assertTrue(preview.isClosed(), "the camera's view closed");
        assertNull(page.getPreview());
        assertFalse(page.isSensing());
    }

    @Test
    public void theLiveInfoButtonShowsTheIntro() throws Exception {
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new StackPane()));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 852);
        var demo = Samples.getAll().stream().filter(page -> page.getName().equals("Native Camera")).findFirst().orElseThrow();
        var shell = FxTestToolkit.runAndWait(() -> demo.openDemo(root.getContent()));
        FxTestToolkit.waitForEvents();
        // the theme is light, but the intro and the sheet of the look menu are dark like the controls that open them
        for (String button : List.of(".info-button", ".look-menu")) {
            FxTestToolkit.runAndWait(() -> {
                var page = (CameraPage) shell.getCurrentPage();
                page.setLive(true);
                page.getOverlay().lookup(button).executeAccessibleAction(AccessibleAction.FIRE);
                FxTestToolkit.waitForIdle();
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var sheet = (BottomSheet) root.lookupAll(".bottom-sheet").stream()
                        .filter(node -> ((BottomSheet) node).isShowing()).findFirst().orElseThrow(() -> new AssertionError(button));
                // on the modal wrapper that holds the sheet
                var classes = new ArrayList<String>();
                for (Node node = sheet; node != null; node = node.getParent()) {
                    classes.addAll(node.getStyleClass());
                }
                assertTrue(classes.contains(Styles.DARK_SCHEME), button + " " + classes);
                sheet.hide();
                FxTestToolkit.waitForIdle();
            });
            FxTestToolkit.waitForEvents();
        }
        FxTestToolkit.runAndWait(() -> scene.getWindow().hide());
    }

    @FxTest
    public void snapshotInEveryTheme() throws Exception {
        try (var snapshots = SnapshotWriter.toDirectory(Path.of("target", "snapshots"))) {
            snapshots.setScale(1);
            snapshots.setDirectory("apps");
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (ColorScheme scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    String name = "camera-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    var page = show();
                    FxTestToolkit.waitForIdle(scene(page));
                    snapshots.write(name + ".png", scene(page).getRoot());
                    page.setLive(true);
                    page.getMode().setSelectedIndex(1);
                    page.updateHorizon(1.2, 9.7, 0);
                    FxTestToolkit.waitForIdle(scene(page));
                    snapshots.write(name + "-live.png", scene(page).getRoot());
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static boolean isLevel(CameraPage page) {
        return page.getLevel().getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("level"));
    }

    // the controls a tap fires, the icon buttons among them
    private static void collect(Node node, List<Node> buttons) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof ButtonBase || node instanceof IconButton || node instanceof SegmentedControl) {
            buttons.add(node);
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collect(child, buttons));
        }
    }

    private static Scene scene(CameraPage page) {
        return page.<Node>getContent().getScene();
    }

    private static CameraPage show() throws Exception {
        var page = show(null, 393, 852);
        FxTestToolkit.waitForEvents();
        return page;
    }

    // on a phone of the size with the safe area, null for none
    private static CameraPage show(Insets safeArea, double width, double height) throws Exception {
        var shell = FxTestToolkit.runAndWait(CameraPage::create);
        FxTestToolkit.runAndWait(() -> shell.setSafeArea(safeArea));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, width, height);
        return FxTestToolkit.runAndWait(() -> (CameraPage) shell.getCurrentPage());
    }

}

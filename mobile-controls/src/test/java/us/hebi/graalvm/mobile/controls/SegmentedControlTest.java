package us.hebi.graalvm.mobile.controls;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Equal segments at the theme's height, the indicator under the selection, springing on iOS and
 * jumping on Android, and a selection that a tap cannot clear
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SegmentedControlTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void partsAndSizesFromTheThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.select(0);
                layOut(platform, true, control);
                assertInstanceOf(SegmentedControlSkin.class, control.getSkin(), platform.name());
                assertEquals(platform == MobileOs.IOS ? 32 : 40, control.getHeight(), platform.name());
                assertEquals(2, control.lookupAll(".separator").size(), platform.name());
                var segments = control.getSegments();
                for (var segment : segments) {
                    assertTrue(segment.getStyleClass().contains("segment"));
                    assertEquals(segments.get(0).getWidth(), segment.getWidth(), 1, platform.name());
                }
                assertEquals(control.snappedTopInset(), segments.get(0).getLayoutY(), platform.name());
            });
        }
    }

    @Test
    public void indicatorUnderTheSelection() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.select(1);
            layOut(MobileOs.IOS, true, control);
            var indicator = indicator(control);
            var selected = control.getSegments().get(1);
            assertEquals(selected.getLayoutX(), indicator.getLayoutX());
            assertEquals(selected.getLayoutY(), indicator.getLayoutY());
            assertEquals(selected.getWidth(), indicator.getWidth());
            assertEquals(selected.getHeight(), indicator.getHeight());
            assertFalse(hasState(indicator, "first"));
            assertFalse(hasState(indicator, "last"));
            control.select(2);
            control.layout();
            assertEquals(control.getSegments().get(2).getLayoutX(), indicator.getLayoutX());
            assertTrue(hasState(indicator, "last"));
            var separators = control.lookupAll(".separator").toArray(Node[]::new);
            assertFalse(hasState(separators[0], "beside-selected"));
            assertTrue(hasState(separators[1], "beside-selected"));
            // the indicator follows its segment when one before it goes
            control.getSegments().remove(0);
            control.layout();
            assertEquals(control.getSegments().get(1).getLayoutX(), indicator.getLayoutX());
        });
    }

    @Test
    public void springsOnIosJumpsOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.select(0);
                layOut(platform, false, control);
                control.select(2);
                control.layout();
                double target = control.getSegments().get(2).getLayoutX();
                if (platform == MobileOs.IOS) {
                    assertTrue(indicator(control).getLayoutX() < target, "still on its way");
                } else {
                    assertEquals(target, indicator(control).getLayoutX());
                }
            });
        }
    }

    @Test
    public void selectionStays() throws Exception {
        FxPlatform.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two");
            assertEquals(-1, control.getSelectedIndex());
            control.select(0);
            control.getSegments().get(0).fire();
            assertEquals(0, control.getSelectedIndex());
            control.getSegments().get(1).fire();
            assertEquals(1, control.getSelectedIndex());
            var removed = control.getSegments().remove(1);
            assertEquals(-1, control.getSelectedIndex());
            assertNull(removed.getToggleGroup());
            assertFalse(removed.getStyleClass().contains("segment"));
        });
    }

    private static void layOut(MobileOs platform, boolean reducedMotion, Node node) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(reducedMotion);
        // the first pass creates the skin
        root.applyCss();
        root.applyCss();
        root.layout();
    }

    private static Region indicator(SegmentedControl control) {
        return (Region) control.lookup(".indicator");
    }

    private static boolean hasState(Node node, String pseudoClass) {
        return node.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals(pseudoClass));
    }

}

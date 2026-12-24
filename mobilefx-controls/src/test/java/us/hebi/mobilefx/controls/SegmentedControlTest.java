package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleIntegerProperty;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Equal segments at the height of the theme with an indicator under the selection. The indicator springs on iOS. On
 * Android it jumps, and the selected label has a check in front. A tap can't clear the selection. On iOS a drag of the
 * selected segment takes the indicator along and selects where it lifts, while a drag from another segment leaves the
 * indicator in place until the lift. With several selected, each segment toggles separately and is filled without the
 * indicator.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class SegmentedControlTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void partsAndSizesFromTheThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(0);
                layOut(platform, true, control);
                assertInstanceOf(SegmentedControlSkin.class, control.getSkin(), platform.name());
                assertEquals(platform.isIos() ? 32 : 40, control.getHeight(), platform.name());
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

    // Material's outline runs from edge to edge between two segments, also in a taller row. The iOS separator stays
    // short.
    @FxTest
    public void separatorsInATallerRow() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.getSegments().forEach(segment -> segment.setStyle("-fx-min-height: 48"));
                control.setSelectedIndex(0);
                layOut(platform, true, control);
                var segment = control.getSegments().get(0);
                assertEquals(48, segment.getHeight(), platform.name());
                for (var separator : control.lookupAll(".separator")) {
                    var region = (Region) separator;
                    assertEquals(platform.isIos() ? 16 : 48, region.getHeight(), platform.name());
                    assertEquals(segment.getLayoutY() + (platform.isIos() ? 16 : 0), region.getLayoutY(), platform.name());
                }
            });
        }
    }

    @FxTest
    public void indicatorUnderTheSelection() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(1);
            layOut(MobileOs.IOS, true, control);
            var indicator = indicator(control);
            var selected = control.getSegments().get(1);
            assertEquals(selected.getLayoutX(), indicator.getLayoutX());
            assertEquals(selected.getLayoutY(), indicator.getLayoutY());
            assertEquals(selected.getWidth(), indicator.getWidth());
            assertEquals(selected.getHeight(), indicator.getHeight());
            assertFalse(hasState(indicator, "first"));
            assertFalse(hasState(indicator, "last"));
            control.setSelectedIndex(2);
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

    // UISegmentedControl at noSegment and Compose's SegmentedButton with none selected show no fill
    @FxTest
    public void noIndicatorWithoutSelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(2);
                layOut(platform, true, control);
                var indicator = indicator(control);
                // laid out first, so that the clear itself does not cause a layout
                control.layout();
                control.setSelectedIndex(-1);
                control.layout();
                assertFalse(indicator.isVisible(), platform.name());
                assertFalse(control.lookupAll(".check").stream().anyMatch(Node::isVisible), platform.name());
                control.setSelectedIndex(0);
                control.layout();
                assertTrue(indicator.isVisible(), platform.name());
                assertTrue(hasState(indicator, "first"), platform.name());
                assertEquals(control.getSegments().get(0).getLayoutX(), indicator.getLayoutX(), platform.name());
            });
        }
    }

    // after a clear the indicator appears in place and does not slide in from the segment that was selected before
    @FxTest
    public void indicatorPlacedAfterAClear() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(0);
                layOut(platform, false, control);
                control.setSelectedIndex(-1);
                control.layout();
                control.setSelectedIndex(2);
                control.layout();
                assertTrue(indicator(control).isVisible(), platform.name());
                assertEquals(control.getSegments().get(2).getLayoutX(), indicator(control).getLayoutX(), platform.name());

                // if nothing is selected at the start, it does not slide in from the first segment either
                var empty = new SegmentedControl("One", "Two", "Three");
                layOut(platform, false, empty);
                empty.setSelectedIndex(2);
                empty.layout();
                assertEquals(empty.getSegments().get(2).getLayoutX(), indicator(empty).getLayoutX(), platform.name() + " starts empty");
            });
        }
    }

    @FxTest
    public void pressedSegmentDims() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(1);
                layOut(platform, true, control);
                boolean ios = platform.isIos();
                for (int i = 0; i < 3; i++) {
                    var segment = control.getSegments().get(i);
                    String name = platform.name() + " " + segment.getText();
                    assertEquals(i == 0, hasState(segment, "first"), name);
                    assertEquals(i == 2, hasState(segment, "last"), name);
                    assertFalse(isFilled(segment), name + " at rest");
                    segment.arm();
                    control.applyCss();
                    if (ios) {
                        // UIKit only dims the label, and only for segments that are not selected
                        assertFalse(isFilled(segment), name);
                        assertEquals(i != 1, ((Color) segment.getTextFill()).getOpacity() < 1, name + " label");
                        assertEquals(1, segment.getOpacity(), name + " by its color, not the node's opacity");
                    } else {
                        assertTrue(isFilled(segment), name);
                        var radii = segment.getBackground().getFills().get(0).getRadii();
                        assertEquals(i == 0, radii.getTopLeftHorizontalRadius() > 0, name + " rounded at the control's end");
                        assertEquals(i == 2, radii.getTopRightHorizontalRadius() > 0, name + " rounded at the control's end");
                    }
                    segment.disarm();
                    control.applyCss();
                    assertFalse(isFilled(segment), name + " released");
                    assertEquals(1, segment.getOpacity(), name + " released");
                }
            });
        }
    }

    @FxTest
    public void springsOnIosJumpsOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(0);
                layOut(platform, false, control);
                control.setSelectedIndex(2);
                control.layout();
                double target = control.getSegments().get(2).getLayoutX();
                if (platform.isIos()) {
                    assertTrue(indicator(control).getLayoutX() < target, "still on its way");
                } else {
                    assertEquals(target, indicator(control).getLayoutX());
                }
            });
        }
    }

    // UISegmentedControl under Reduce Motion as measured on iOS 27: no slide, the indicator fades in at the new
    // segment in about 0.15 s. Material's jumps with and without it.
    @FxTest
    public void iosIndicatorDissolvesUnderReducedMotion() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var control = FxTestToolkit.runAndWait(() -> {
                var created = new SegmentedControl("One", "Two", "Three");
                created.setSelectedIndex(0);
                layOut(platform, true, created);
                MotionScenes.setAnimations(created.getScene(), MobileTheme.Animations.REDUCED);
                return created;
            });
            FxTestToolkit.runAndWait(() -> {
                assertEquals(1, indicator(control).getOpacity(), platform + " as laid out");
                control.setSelectedIndex(2);
                control.layout();
                assertEquals(control.getSegments().get(2).getLayoutX(), indicator(control).getLayoutX(), platform + " no slide");
                assertEquals(platform.isIos() ? 0 : 1, indicator(control).getOpacity(), platform + " right after the change");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> indicator(control).getOpacity() == 1));

            // an indicator that a finger dragged to a segment is already in place
            FxTestToolkit.runAndWait(() -> {
                var segments = control.getSegments();
                var last = segments.get(2);
                double y = middleY(last);
                fire(last, MouseEvent.MOUSE_PRESSED, middleX(last), y);
                fire(last, MouseEvent.MOUSE_DRAGGED, middleX(segments.get(0)), y);
                fire(last, MouseEvent.MOUSE_RELEASED, middleX(segments.get(0)), y);
                assertEquals(platform.isIos() ? 0 : 2, control.getSelectedIndex(), platform.name());
                assertEquals(1, indicator(control).getOpacity(), platform + " after a drag");
            });
        }

        // with motion it slides
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            layOut(MobileOs.IOS, false, control);
            control.setSelectedIndex(2);
            assertEquals(1, indicator(control).getOpacity(), "no fade on the slide");
        });
    }

    // SegmentedButton in Compose has an 18 dp check 8 dp before the selected label. The label moves aside by half of
    // that room, and every segment is wide enough for the check. iOS has none.
    @FxTest
    public void androidCheckBeforeTheSelectedLabel() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(0);
                layOut(platform, true, control);
                var check = (Region) control.lookup(".check");
                var segments = control.getSegments();
                if (platform.isIos()) {
                    assertFalse(check.isVisible());
                    for (var segment : segments) {
                        assertEquals(0, label(segment).getTranslateX(), segment.getText());
                    }
                    return;
                }
                assertTrue(check.isVisible());
                assertEquals(18, check.getWidth());
                assertEquals(18, check.getHeight());
                assertCheckBefore(control, 0);
                for (var segment : segments) {
                    double label = label(segment).getLayoutBounds().getWidth();
                    assertTrue(segment.getWidth() >= 12 + 26 + label + 12, segment.getText() + " room for the check");
                }

                control.setSelectedIndex(2);
                control.layout();
                assertCheckBefore(control, 2);
                assertEquals(0, label(segments.get(0)).getTranslateX(), "back in the middle");
                assertEquals(0, label(segments.get(1)).getTranslateX());

                control.getSegments().remove(2);
                control.layout();
                assertFalse(check.isVisible(), "without a selection");
            });
        }
    }

    // In Compose the check of a SegmentedButton is 12 dp inside the widest segment, which is the content padding. This
    // also has to work after a switch from iOS, where the segments have the stock skins.
    @FxTest
    public void androidCheckInsideTheWidestSegment() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var single = new SegmentedControl("Day", "Week", "Month");
            single.setSelectedIndex(2);
            var multiple = new SegmentedControl("Charts", "3D", "Video");
            multiple.setSelectionMode(SelectionMode.MULTIPLE);
            multiple.getSegments().get(0).setSelected(true);
            var root = new VBox(single, multiple);
            layOut(MobileOs.IOS, true, root);
            root.getScene().setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.applyCss();
            root.layout();
            for (var control : List.of(single, multiple)) {
                var segment = control.getSegments().get(control == single ? 2 : 0);
                var check = control.lookupAll(".check").stream().filter(Node::isVisible).findFirst().orElseThrow();
                assertEquals(12, check.getLayoutX() - segment.getLayoutX(), 0.5, segment.getText());
                assertEquals(13, label(segment).getTranslateX(), segment.getText() + " aside");
            }
        });
    }

    // A segment that is too narrow for the check and the whole label only shows the label in the middle. A wide one
    // shows the check before the label.
    @FxTest
    public void androidLabelInsideANarrowSegment() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var narrow = new SegmentedControl("Loaded", "Loading", "Offline", "Error");
            narrow.setMaxWidth(Double.MAX_VALUE);
            narrow.setSelectedIndex(1);
            var wide = new SegmentedControl("Day", "Week", "Month");
            wide.setMaxWidth(Double.MAX_VALUE);
            wide.setSelectedIndex(2);
            var box = new VBox(narrow, wide);
            box.setMaxWidth(328);
            layOut(MobileOs.ANDROID, true, box);
            var segment = narrow.getSegments().get(1);
            var label = (Text) label(segment);
            assertEquals(82, segment.getWidth(), 1);
            assertEquals("Loading", label.getText(), "not cut short");
            assertEquals(0, label.getTranslateX(), "not aside");
            assertEquals(segment.getWidth() / 2, label.getBoundsInParent().getCenterX(), 0.5, "in the middle");
            assertFalse(narrow.lookup(".check").isVisible(), "no check");
            assertCheckBefore(wide, 2);
        });
    }

    // with several selected, a narrow segment shows its label alone while a wide one keeps its check
    @FxTest
    public void androidMultipleInsideANarrowSegment() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("Day", "Loading", "Offline", "Error");
            control.setMaxWidth(Double.MAX_VALUE);
            control.setSelectionMode(SelectionMode.MULTIPLE);
            control.getSegments().get(0).setSelected(true);
            control.getSegments().get(1).setSelected(true);
            var box = new VBox(control);
            box.setMaxWidth(328);
            layOut(MobileOs.ANDROID, true, box);
            var segments = control.getSegments();
            assertEquals(13, label(segments.get(0)).getTranslateX(), "aside");
            assertEquals(0, label(segments.get(1)).getTranslateX(), "not aside");
            assertEquals(1, control.lookupAll(".check").stream().filter(Node::isVisible).count());
        });
    }

    // The label that lost the check moves back, and the label of the narrow segment stays in the middle. On the way
    // back, the label of the wide segment moves aside again.
    @FxTest
    public void androidCheckMovesBetweenAWideAndANarrowSegment() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("Day", "Loading", "Offline", "Error");
            control.setMaxWidth(Double.MAX_VALUE);
            control.setSelectedIndex(0);
            var box = new VBox(control);
            box.setMaxWidth(328);
            layOut(MobileOs.ANDROID, false, box);
            var segments = control.getSegments();
            var check = control.lookup(".check");
            control.setSelectedIndex(1);
            control.layout();
            assertEquals(13, label(segments.get(0)).getTranslateX(), "still aside");
            assertEquals(0, label(segments.get(1)).getTranslateX(), "not aside");
            assertFalse(check.isVisible(), "no check");

            control.getScene().getPreferences().setReducedMotion(true);
            control.setSelectedIndex(0);
            control.layout();
            assertEquals(0, label(segments.get(1)).getTranslateX(), "still not aside");
            assertCheckBefore(control, 0);
            control.setSelectedIndex(1);
            control.layout();
            assertEquals(0, label(segments.get(0)).getTranslateX(), "back in the middle");
            assertFalse(check.isVisible(), "no check");
        });
    }

    // An unstretched control at the render scale of a phone shows the check in every segment, also in the widest one.
    // The width of that segment is computed separately from the room for the check and the label, and the two can
    // differ by up to a device pixel.
    @FxTest
    public void androidCheckInEachSegmentAtFractionalRenderScales() throws Exception {
        var control = new SegmentedControl("Day", "Week", "Month");
        var root = new StackPane(control);
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 200);
        try {
            FxTestToolkit.runAndWait(() -> {
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                scene.getPreferences().setReducedMotion(true);
                var stage = (Stage) scene.getWindow();
                for (double scale : new double[]{2.625, 2.75, 3, 3.5}) {
                    stage.setRenderScaleX(scale);
                    stage.setRenderScaleY(scale);
                    root.applyCss();
                    root.applyCss();
                    root.layout();
                    for (int i = 0; i < control.getSegments().size(); i++) {
                        control.setSelectedIndex(i);
                        control.layout();
                        assertTrue(control.lookup(".check").isVisible(), scale + "x " + control.getSegments().get(i).getText());
                    }
                }
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                var stage = (Stage) scene.getWindow();
                stage.setRenderScaleX(1);
                stage.setRenderScaleY(1);
            });
        }
    }

    // SegmentedButton in Compose dims the outline of a disabled segment to 12 %, and the label and the check to 38 %. A
    // disabled control dims as a whole.
    @FxTest
    public void androidDisabledSegmentDimsItsOutlineAndCheck() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(1);
            control.getSegments().get(1).setDisable(true);
            layOut(MobileOs.ANDROID, true, control);
            var check = (Region) control.lookup(".check");
            var segments = control.getSegments();
            assertTrue(hasState(segments.get(1), "dimmed"));
            assertTrue(hasState(check, "dimmed"));
            assertFalse(hasState(segments.get(2), "dimmed"));
            assertTrue(hasState(control, "has-dimmed"));
            assertEquals(0, ((Color) control.getBorder().getStrokes().getFirst().getTopStroke()).getOpacity(), "the control's outline");
            assertEquals(0.12, outline(segments.get(1)).getOpacity(), 0.01, "dimmed outline");
            assertEquals(1, outline(segments.get(2)).getOpacity(), "enabled outline");
            assertEquals(0.38, ((Color) segments.get(1).getTextFill()).getOpacity(), 0.01, "dimmed label");
            assertEquals(1, segments.get(1).getOpacity(), "the label by its color, the outline not twice");
            assertEquals(0.38, ((Color) check.getBorder().getStrokes().get(0).getTopStroke()).getOpacity(), 0.01, "dimmed check");

            control.setSelectedIndex(2);
            assertFalse(hasState(check, "dimmed"), "the check on an enabled segment");
            control.setDisable(true);
            assertFalse(hasState(segments.get(1), "dimmed"), "in a disabled control");
            control.setDisable(false);
            segments.get(1).setDisable(false);
            assertFalse(hasState(segments.get(1), "dimmed"), "enabled again");
        });
    }

    // the control has one uniform outline unless a segment is dimmed, because rounded ends per segment need a path per
    // frame
    @FxTest
    public void androidOutlineIsTheControlsWithoutADimmedSegment() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.getSegments().get(1).setDisable(true);
            layOut(MobileOs.ANDROID, true, control);
            control.getSegments().get(1).setDisable(false);
            control.applyCss();
            assertFalse(hasState(control, "has-dimmed"), "enabled again");
            var outline = control.getBorder().getStrokes().getFirst();
            assertTrue(outline.isStrokeUniform() && ((Color) outline.getTopStroke()).getOpacity() == 1, "the control's outline");
            for (var segment : control.getSegments()) {
                assertTrue(segment.getBorder() == null || segment.getBorder().getStrokes().stream()
                        .allMatch(stroke -> stroke.getWidths().equals(BorderWidths.EMPTY)), segment.getText());
            }
        });
    }

    // A disabled control and one with every segment disabled keep the single outline of the control. The outline and
    // the separators are at 12 % like in Compose. The labels are at 38 % through the color and not the opacity.
    @FxTest
    public void androidDisabledControlKeepsOneOutline() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var allDisabled = new SegmentedControl("One", "Two", "Three");
            allDisabled.getSegments().forEach(segment -> segment.setDisable(true));
            var disabled = new SegmentedControl("One", "Two", "Three");
            disabled.setDisable(true);
            layOut(MobileOs.ANDROID, true, new VBox(allDisabled, disabled));
            assertTrue(hasState(allDisabled, "dimmed"));
            assertFalse(hasState(allDisabled, "has-dimmed"));
            for (var control : List.of(allDisabled, disabled)) {
                var outline = control.getBorder().getStrokes().getFirst();
                assertTrue(outline.isStrokeUniform(), "the control's outline");
                assertEquals(0.12, ((Color) outline.getTopStroke()).getOpacity(), 0.01, "the control's outline");
                assertEquals(1, control.getOpacity());
                for (var separator : control.lookupAll(".separator")) {
                    assertEquals(0.12, ((Color) ((Region) separator).getBackground().getFills().getFirst().getFill()).getOpacity(),
                            0.01, "a separator");
                }
                for (var segment : control.getSegments()) {
                    assertTrue(segment.getBorder() == null || segment.getBorder().getStrokes().stream()
                            .allMatch(stroke -> stroke.getWidths().equals(BorderWidths.EMPTY)), segment.getText());
                    assertEquals(0.38, ((Color) segment.getTextFill()).getOpacity(), 0.01, segment.getText());
                    assertEquals(1, segment.getOpacity(), segment.getText());
                }
            }
        });
    }

    // The check grows and fades in on the springs of the scheme, while the new label moves aside and the old one moves
    // back. The Views scheme has no check, like MaterialButtonToggleGroup in Views.
    @FxTest
    public void androidCheckGrowsIn() throws Exception {
        for (var scheme : MobileTheme.AndroidMotion.values()) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectedIndex(0);
                layOut(MobileOs.ANDROID, false, control);
                MotionScenes.setAndroidMotion(control.getScene(), scheme);
                control.getScene().getRoot().applyCss();
                control.setSelectedIndex(2);
                control.layout();
                var check = (Region) control.lookup(".check");
                var segments = control.getSegments();
                var scale = (Scale) check.getTransforms().get(0);
                if (scheme == MobileTheme.AndroidMotion.VIEWS) {
                    assertFalse(check.isVisible(), scheme.name());
                    for (var segment : segments) {
                        assertEquals(0, label(segment).getTranslateX(), scheme + " " + segment.getText());
                    }
                } else {
                    assertTrue(check.isVisible(), scheme.name());
                    assertEquals(0, scale.getX(), scheme.name() + " grows from nothing");
                    assertEquals(check.getHeight(), scale.getPivotY(), scheme.name() + " from its lower left corner");
                    assertEquals(0, check.getOpacity(), scheme.name());
                    assertEquals(0, label(segments.get(2)).getTranslateX(), scheme.name() + " still in the middle");
                    assertEquals(13, label(segments.get(0)).getTranslateX(), scheme.name() + " still aside");
                }
            });
        }
    }

    // Compose's SegmentedButton with an empty icon has no check and keeps the selected label in the middle, as the
    // Views scheme does. This also holds with several selected.
    @FxTest
    public void androidWithoutTheCheck() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var single = new SegmentedControl("One", "Two", "Three");
            single.setSelectedIndex(0);
            var multiple = new SegmentedControl("Charts", "3D", "Video");
            multiple.setSelectionMode(SelectionMode.MULTIPLE);
            multiple.getSegments().get(0).setSelected(true);
            single.setStyle("-mobile-segment-checkmark: false");
            multiple.setStyle("-mobile-segment-checkmark: false");
            var root = new VBox(single, multiple);
            layOut(MobileOs.ANDROID, false, root);
            MotionScenes.setAndroidMotion(root.getScene(), MobileTheme.AndroidMotion.STANDARD);
            root.applyCss();
            single.setSelectedIndex(2);
            root.layout();
            for (var control : List.of(single, multiple)) {
                assertFalse(control.lookupAll(".check").stream().anyMatch(Node::isVisible), "no check");
                for (var segment : control.getSegments()) {
                    assertEquals(0, label(segment).getTranslateX(), segment.getText());
                    assertEquals(segment.getWidth() / 2, label(segment).getBoundsInParent().getCenterX(), 0.5, segment.getText() + " in the middle");
                }
            }
        });
    }

    // The check replaces the icon like with SegmentedButtonDefaults.Icon in Compose. The labels stay where they are,
    // and no segment has extra room for a check. On iOS the icons stay as they are.
    @FxTest
    public void androidCheckTakesTheIconsPlace() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var control = new SegmentedControl();
                for (String text : List.of("One", "Two", "Three")) {
                    control.getSegments().add(new ToggleButton(text, Icons.ADD.create()));
                }
                control.setSelectedIndex(0);
                layOut(platform, true, control);
                var check = (Region) control.lookup(".check");
                var segments = control.getSegments();
                for (var segment : segments) {
                    assertEquals(18, ((Region) segment.getGraphic()).getWidth(), platform.name());
                    assertEquals(0, label(segment).getTranslateX(), platform + " " + segment.getText());
                }
                if (platform.isIos()) {
                    assertFalse(check.isVisible());
                    segments.forEach(segment -> assertEquals(1, segment.getGraphic().getOpacity()));
                    return;
                }
                assertCheckOver(control, 0);
                assertEquals(1, segments.get(1).getGraphic().getOpacity());
                assertEquals(1, ((Scale) check.getTransforms().get(0)).getX(), "fades in without growing");
                double widest = segments.stream().mapToDouble(segment -> segment.prefWidth(-1)).max().orElseThrow();
                assertEquals(3 * Math.ceil(widest) + control.snappedLeftInset() + control.snappedRightInset(), control.prefWidth(-1), 0.5,
                        "no room for a check beside the icons");

                control.setSelectedIndex(2);
                control.layout();
                assertCheckOver(control, 2);
                assertEquals(1, segments.get(0).getGraphic().getOpacity(), "the icon back");

                control.setSelectionMode(SelectionMode.MULTIPLE);
                segments.get(0).setSelected(true);
                control.layout();
                assertEquals(0, segments.get(0).getGraphic().getOpacity());
                assertEquals(0, segments.get(2).getGraphic().getOpacity());
                assertEquals(1, segments.get(1).getGraphic().getOpacity());
                var marks = control.lookupAll(".check").stream().filter(Node::isVisible).toList();
                assertEquals(2, marks.size());
                for (var segment : segments) {
                    assertEquals(0, label(segment).getTranslateX(), segment.getText());
                }
            });
        }
    }

    // the check fades in while the icon below it fades out, and the icon of the old selection comes back
    @FxTest
    public void androidIconsCrossfadeWithTheCheck() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl();
            for (String text : List.of("One", "Two", "Three")) {
                control.getSegments().add(new ToggleButton(text, Icons.ADD.create()));
            }
            control.setSelectedIndex(0);
            layOut(MobileOs.ANDROID, false, control);
            MotionScenes.setAndroidMotion(control.getScene(), MobileTheme.AndroidMotion.STANDARD);
            control.getScene().getRoot().applyCss();
            control.setSelectedIndex(2);
            control.layout();
            var check = (Region) control.lookup(".check");
            var segments = control.getSegments();
            assertTrue(check.isVisible());
            assertEquals(0, check.getOpacity());
            assertEquals(1, segments.get(2).getGraphic().getOpacity(), "fades out from here");
            assertEquals(0, segments.get(0).getGraphic().getOpacity(), "fades back from nothing");
            assertEquals(1, segments.get(1).getGraphic().getOpacity());
        });
    }

    // An icon without text is the label of the segment. The selected segment keeps it and gets no check, also with
    // several selected.
    @FxTest
    public void androidIconOnlySegmentKeepsItsIcon() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl(Icons.ADD, Icons.CLOSE, Icons.SEARCH);
            control.getSegments().add(new ToggleButton("Labeled", Icons.ADD.create()));
            control.setSelectedIndex(0);
            layOut(MobileOs.ANDROID, true, control);
            var segments = control.getSegments();
            assertFalse(control.lookupAll(".check").stream().anyMatch(Node::isVisible), "no check over the icon");
            segments.forEach(segment -> assertEquals(1, segment.getGraphic().getOpacity(), String.valueOf(segment.getText())));

            control.setSelectedIndex(3);
            control.layout();
            assertCheckOver(control, 3);

            control.setSelectionMode(SelectionMode.MULTIPLE);
            segments.get(1).setSelected(true);
            control.layout();
            assertEquals(1, segments.get(1).getGraphic().getOpacity());
            assertEquals(0, segments.get(3).getGraphic().getOpacity());
            assertEquals(1, control.lookupAll(".check").stream().filter(Node::isVisible).count(), "only the labeled one");
        });
    }

    @FxTest
    public void iconSegmentsReadTheirIconsText() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl(Icons.ADD, Icons.SEARCH);
            assertEquals(2, control.getSegments().size());
            var segment = control.getSegments().get(1);
            assertNull(segment.getText());
            assertNotNull(segment.getGraphic());
            assertEquals(Icons.SEARCH.getText(), segment.getAccessibleText());
        });
    }

    // in the middle of the icon, which it hides
    private static void assertCheckOver(SegmentedControl control, int index) {
        var check = (Region) control.lookup(".check");
        var segment = control.getSegments().get(index);
        var bounds = segment.getGraphic().getBoundsInParent();
        assertTrue(check.isVisible());
        assertEquals(segment.getLayoutX() + bounds.getCenterX(), check.getLayoutX() + check.getWidth() / 2, 0.5, segment.getText());
        assertEquals(segment.getLayoutY() + bounds.getCenterY(), check.getLayoutY() + check.getHeight() / 2, 0.5, segment.getText());
        assertEquals(0, segment.getGraphic().getOpacity(), segment.getText());
        assertEquals(1, check.getOpacity());
    }

    // the check ends one gap before the label, which moved aside for it
    private static void assertCheckBefore(SegmentedControl control, int index) {
        var check = (Region) control.lookup(".check");
        var segment = control.getSegments().get(index);
        var label = label(segment);
        assertTrue(check.isVisible());
        assertEquals(13, label.getTranslateX(), segment.getText() + " aside");
        double labelLeft = segment.getLayoutX() + label.getBoundsInParent().getMinX();
        assertEquals(labelLeft - 8, check.getLayoutX() + check.getWidth(), 0.5, segment.getText());
        assertEquals(segment.getLayoutY() + segment.getHeight() / 2, check.getLayoutY() + check.getHeight() / 2, 0.5);
    }

    private static Node label(ToggleButton segment) {
        return segment.lookup(".text");
    }

    @FxTest
    public void selectedIndexBothWays() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            var seen = new ArrayList<Integer>();
            control.selectedIndexProperty().addListener((obs, old, index) -> seen.add(index.intValue()));
            control.setSelectedIndex(1);
            assertTrue(control.getSegments().get(1).isSelected());
            control.getSegments().get(2).fire();
            assertEquals(2, control.getSelectedIndex());
            control.getSegments().addFirst(new ToggleButton("Zero"));
            assertEquals(3, control.getSelectedIndex(), "moved with its segment");
            control.setSelectedIndex(7);
            assertEquals(3, control.getSelectedIndex(), "none that far, the selection stays");
            control.setSelectedIndex(-1);
            assertNull(control.getToggleGroup().getSelectedToggle());
            assertEquals(List.of(1, 2, 3, -1), seen, "no change for the index that went back");

            // one past the segments until it is added
            var pending = new SegmentedControl();
            pending.setSelectedIndex(1);
            pending.getSegments().add(new ToggleButton("One"));
            assertNull(pending.getToggleGroup().getSelectedToggle());
            pending.getSegments().add(new ToggleButton("Two"));
            assertTrue(pending.getSegments().get(1).isSelected());
        });
    }

    // with an index bound to a model, a tap only fires the action of the segment and the selection follows the model
    @FxTest
    public void boundIndexFiresOnly() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            var model = new SimpleIntegerProperty(0);
            control.selectedIndexProperty().bind(model);
            layOut(MobileOs.IOS, true, control);
            var segments = control.getSegments();
            var actions = new AtomicInteger();
            segments.forEach(segment -> segment.setOnAction(event -> actions.incrementAndGet()));
            var second = segments.get(1);
            var last = segments.get(2);
            double y = middleY(second);
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(second), y);
            assertEquals(1, actions.get());
            assertSame(segments.get(0), control.getToggleGroup().getSelectedToggle());
            // a lift on another segment, where the skin fires the action
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(second) + 20, y + 2);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(last), y);
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(last), y);
            assertEquals(2, actions.get());
            assertSame(segments.get(0), control.getToggleGroup().getSelectedToggle());
            last.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(3, actions.get(), "the reader's tap too");
            assertSame(segments.get(0), control.getToggleGroup().getSelectedToggle());
            model.set(2);
            assertSame(last, control.getToggleGroup().getSelectedToggle());
            model.set(-1);
            assertNull(control.getToggleGroup().getSelectedToggle());
        });
    }

    @FxTest
    public void selectionStays() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two");
            assertEquals(-1, control.getSelectedIndex());
            control.setSelectedIndex(0);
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

    @FxTest
    public void multipleTogglesEachAndAllowsNone() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectionMode(SelectionMode.MULTIPLE);
            var segments = control.getSegments();
            for (var segment : segments) {
                assertNull(segment.getToggleGroup(), segment.getText());
            }
            segments.get(2).fire();
            assertEquals(2, control.getSelectedIndex());
            segments.get(0).fire();
            assertTrue(segments.get(2).isSelected(), "stays with another one");
            assertEquals(0, control.getSelectedIndex(), "the lowest");
            segments.get(0).fire();
            assertEquals(2, control.getSelectedIndex());
            segments.get(2).fire();
            assertFalse(segments.get(2).isSelected(), "none");
            assertEquals(-1, control.getSelectedIndex());

            // the index selects one more and -1 clears them all
            control.setSelectedIndex(2);
            control.setSelectedIndex(1);
            assertTrue(segments.get(1).isSelected());
            assertTrue(segments.get(2).isSelected());
            control.setSelectedIndex(2);
            assertEquals(1, control.getSelectedIndex(), "still the lowest");
            control.setSelectedIndex(-1);
            for (var segment : segments) {
                assertFalse(segment.isSelected(), segment.getText());
            }
        });
    }

    @FxTest
    public void backToSingleKeepsTheFirst() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            control.setSelectionMode(SelectionMode.MULTIPLE);
            assertTrue(control.getSegments().get(0).isSelected(), "kept going to several");
            assertEquals(0, control.getSelectedIndex());
            control.getSegments().get(0).fire();
            control.getSegments().get(1).fire();
            control.getSegments().get(2).fire();
            control.setSelectionMode(SelectionMode.SINGLE);
            var segments = control.getSegments();
            assertFalse(segments.get(0).isSelected());
            assertTrue(segments.get(1).isSelected());
            assertFalse(segments.get(2).isSelected());
            assertEquals(1, control.getSelectedIndex());
            assertSame(segments.get(1), control.getToggleGroup().getSelectedToggle());
            segments.get(1).fire();
            assertEquals(1, control.getSelectedIndex(), "a tap cannot clear it again");
        });
    }

    @FxTest
    public void addedSegmentJoinsTheMode() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two");
            control.setSelectionMode(SelectionMode.MULTIPLE);
            control.setSelectedIndex(0);
            var added = new ToggleButton("Three");
            control.getSegments().add(added);
            assertNull(added.getToggleGroup());
            assertEquals(AccessibleRole.TOGGLE_BUTTON, added.getAccessibleRole());
            added.fire();
            assertTrue(control.getSegments().get(0).isSelected());
            assertEquals(0, control.getSelectedIndex());
            control.getSegments().get(0).fire();
            assertEquals(2, control.getSelectedIndex(), "followed once added");

            control.setSelectionMode(SelectionMode.SINGLE);
            var another = new ToggleButton("Four");
            control.getSegments().add(another);
            assertSame(control.getToggleGroup(), another.getToggleGroup());
            assertEquals(AccessibleRole.RADIO_BUTTON, another.getAccessibleRole());
        });
    }

    // A segment has the role of a radio button, like in UISegmentedControl and MaterialButtonToggleGroup. With several
    // selected it is a toggle button, like the toggles of UIButton and the non-single mode of
    // MaterialButtonToggleGroup.
    @FxTest
    public void accessibleRolePerMode() {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two");
            for (var segment : control.getSegments()) {
                assertEquals(AccessibleRole.RADIO_BUTTON, segment.getAccessibleRole(), segment.getText());
            }
            control.setSelectionMode(SelectionMode.MULTIPLE);
            for (var segment : control.getSegments()) {
                assertEquals(AccessibleRole.TOGGLE_BUTTON, segment.getAccessibleRole(), segment.getText());
            }
            control.setSelectionMode(SelectionMode.SINGLE);
            for (var segment : control.getSegments()) {
                assertEquals(AccessibleRole.RADIO_BUTTON, segment.getAccessibleRole(), segment.getText());
            }
        });
    }

    // There is no indicator with several selected. On Android each selected segment is filled and has a check, and on
    // iOS each one has a separate thumb.
    @FxTest
    public void multipleInBothThemes() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                String name = platform.name();
                var control = new SegmentedControl("One", "Two", "Three");
                control.setSelectionMode(SelectionMode.MULTIPLE);
                control.setSelectedIndex(0);
                control.setSelectedIndex(1);
                layOut(platform, true, control);
                assertTrue(control.getStyleClass().contains("multiple"), name);
                assertFalse(indicator(control).isVisible(), name);
                var segments = control.getSegments();
                assertTrue(isFilled(segments.get(0)), name);
                assertTrue(isFilled(segments.get(1)), name);
                assertFalse(isFilled(segments.get(2)), name);
                var separators = control.lookupAll(".separator").toArray(Node[]::new);
                assertTrue(hasState(separators[0], "beside-selected"), name);
                assertTrue(hasState(separators[1], "beside-selected"), name);
                var checks = control.lookupAll(".check").stream().filter(Node::isVisible).toList();
                if (platform.isIos()) {
                    assertEquals(0, checks.size());
                    assertEquals(1, segments.get(0).getBackground().getFills().get(0).getInsets().getLeft(), "a thumb of its own");
                } else {
                    assertEquals(2, checks.size());
                    assertEquals(13, label(segments.get(0)).getTranslateX());
                    assertEquals(13, label(segments.get(1)).getTranslateX());
                    assertEquals(0, label(segments.get(2)).getTranslateX());
                    var radii = segments.get(0).getBackground().getFills().get(0).getRadii();
                    assertTrue(radii.getTopLeftHorizontalRadius() > 0, "rounded at the control's end");
                    assertEquals(0, radii.getTopRightHorizontalRadius());
                }

                // selecting and deselecting shows at once
                segments.get(0).fire();
                segments.get(1).fire();
                segments.get(2).fire();
                control.getScene().getRoot().applyCss();
                control.layout();
                assertFalse(isFilled(segments.get(1)), name);
                assertTrue(isFilled(segments.get(2)), name);
                assertFalse(hasState(separators[0], "beside-selected"), name);
                assertTrue(hasState(separators[1], "beside-selected"), name);
                if (platform.isAndroid()) {
                    assertEquals(0, label(segments.get(0)).getTranslateX());
                    assertEquals(13, label(segments.get(2)).getTranslateX());
                    assertEquals(1, control.lookupAll(".check").stream().filter(Node::isVisible).count());
                }

                // Back to a single selection. The skin still has to use the motion of the theme, which it would lose
                // if "multiple" was a pseudo-class instead of a style class.
                segments.get(0).fire();
                control.setSelectionMode(SelectionMode.SINGLE);
                control.getScene().getRoot().applyCss();
                control.layout();
                assertTrue(indicator(control).isVisible(), name);
                assertEquals(segments.get(0).getLayoutX(), indicator(control).getLayoutX(), name);
                assertFalse(isFilled(segments.get(0)), name + " under the indicator");
                if (platform.isAndroid()) {
                    assertCheckBefore(control, 0);
                    assertEquals(0, label(segments.get(2)).getTranslateX());
                    assertEquals(1, control.lookupAll(".check").stream().filter(Node::isVisible).count());
                }
            });
        }
    }

    // the indicator does not slide in or out with several, nor does a drag take one along
    @FxTest
    public void iosMultipleWithoutTheSlide() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(1);
            layOut(MobileOs.IOS, false, control);
            control.setSelectionMode(SelectionMode.MULTIPLE);
            var segments = control.getSegments();
            segments.get(1).fire();
            control.setSelectedIndex(2);
            control.setSelectedIndex(0);
            control.layout();
            assertFalse(indicator(control).isVisible());
            var first = segments.get(0);
            double y = middleY(first);
            fire(first, MouseEvent.MOUSE_PRESSED, middleX(first), y);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(segments.get(1)), y);
            assertFalse(indicator(control).isVisible(), "no indicator to take along");
            assertTrue(segments.get(2).isSelected());
            control.setSelectionMode(SelectionMode.SINGLE);
            control.layout();
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX(), "placed, not slid");
        });
    }

    @FxTest
    public void iosDragTakesTheIndicatorAlong() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            layOut(MobileOs.IOS, true, control);
            var segments = control.getSegments();
            var first = segments.get(0);
            double y = middleY(first);
            fire(first, MouseEvent.MOUSE_PRESSED, middleX(first), y);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(first) + 20, y + 2);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(segments.get(1)), y);
            assertEquals(segments.get(1).getLayoutX(), indicator(control).getLayoutX(), "under the finger");
            assertEquals(0, control.getSelectedIndex(), "until it lifts");
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(segments.get(2)) + 400, y + 30);
            assertEquals(segments.get(2).getLayoutX(), indicator(control).getLayoutX(), "the last one past the end");
            fire(first, MouseEvent.MOUSE_RELEASED, middleX(segments.get(2)), y);
            assertEquals(2, control.getSelectedIndex());
            assertFalse(first.isArmed());

            // back where it started selects nothing new
            var last = segments.get(2);
            fire(last, MouseEvent.MOUSE_PRESSED, middleX(last), y);
            fire(last, MouseEvent.MOUSE_DRAGGED, middleX(segments.get(0)), y);
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX());
            fire(last, MouseEvent.MOUSE_DRAGGED, middleX(last), y);
            fire(last, MouseEvent.MOUSE_RELEASED, middleX(last), y);
            assertEquals(2, control.getSelectedIndex());
            assertEquals(last.getLayoutX(), indicator(control).getLayoutX());

            // a vertical drag belongs to the page
            fire(last, MouseEvent.MOUSE_PRESSED, middleX(last), y);
            fire(last, MouseEvent.MOUSE_DRAGGED, middleX(last) - 5, y + 40);
            fire(last, MouseEvent.MOUSE_DRAGGED, middleX(first), y + 40);
            assertEquals(last.getLayoutX(), indicator(control).getLayoutX(), "vertical");
            fire(last, MouseEvent.MOUSE_RELEASED, middleX(first), y + 40);
            assertEquals(2, control.getSelectedIndex(), "vertical");
        });
    }

    // UISegmentedControl selects the segment under the finger at touch up, wherever it went down
    @FxTest
    public void iosLiftOnAnotherSegmentSelectsIt() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            layOut(MobileOs.IOS, true, control);
            var segments = control.getSegments();
            var first = segments.get(0);
            var second = segments.get(1);
            var last = segments.get(2);
            double y = middleY(first);
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            assertTrue(second.isArmed());
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(second) + 20, y + 2);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(last), y);
            assertFalse(second.isArmed(), "the pressed segment lets go");
            assertEquals(0, control.getSelectedIndex(), "until it lifts");
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(last), y);
            assertEquals(2, control.getSelectedIndex());
            assertEquals(last.getLayoutX(), indicator(control).getLayoutX());
            assertFalse(last.isArmed(), "fired by the skin, not the button");

            // lifted on the selected one selects nothing new
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(last), y);
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(last), y);
            assertEquals(2, control.getSelectedIndex());

            // a finger that slipped on the segment it pressed
            fire(first, MouseEvent.MOUSE_PRESSED, middleX(first), y);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(first) + 20, y);
            fire(first, MouseEvent.MOUSE_RELEASED, middleX(first) + 20, y);
            assertEquals(0, control.getSelectedIndex());
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX());
        });
    }

    // UISegmentedControl leaves the indicator where it is until the lift and dims the label under the finger
    @FxTest
    public void iosDragFromAnotherSegmentMovesTheIndicatorAtTheLift() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("Day", "Week", "Month");
            control.setSelectedIndex(1);
            layOut(MobileOs.IOS, true, control);
            var day = control.getSegments().get(0);
            var week = control.getSegments().get(1);
            var month = control.getSegments().get(2);
            double y = middleY(day);
            fire(day, MouseEvent.MOUSE_PRESSED, middleX(day), y);
            assertTrue(hasState(day, "armed"), "pressed");
            fire(day, MouseEvent.MOUSE_DRAGGED, middleX(day) + 20, y + 2);
            assertTrue(hasState(day, "armed"), "under the finger as the drag starts");
            fire(day, MouseEvent.MOUSE_DRAGGED, middleX(week), y);
            assertTrue(hasState(week, "armed"), "moves with the finger");
            assertFalse(hasState(day, "armed"));
            // below the control too
            fire(day, MouseEvent.MOUSE_DRAGGED, middleX(month), y + 60);
            assertTrue(hasState(month, "armed"));
            assertFalse(hasState(week, "armed"));
            control.applyCss();
            control.layout();
            assertTrue(((Color) month.getTextFill()).getOpacity() < 1, "the label under the finger dims");
            assertFalse(isFilled(month));
            assertEquals(week.getLayoutX(), indicator(control).getLayoutX(), "the indicator stays");
            assertEquals(1, control.getSelectedIndex(), "until it lifts");
            fire(day, MouseEvent.MOUSE_RELEASED, middleX(month), y + 60);
            assertEquals(2, control.getSelectedIndex());
            control.applyCss();
            control.layout();
            assertEquals(month.getLayoutX(), indicator(control).getLayoutX());
            for (var segment : control.getSegments()) {
                assertFalse(hasState(segment, "armed"), segment.getText() + " after the lift");
                assertEquals(1, segment.getOpacity(), segment.getText() + " after the lift");
            }

            // another gesture takes the finger on its way
            fire(day, MouseEvent.MOUSE_PRESSED, middleX(day), y);
            fire(day, MouseEvent.MOUSE_DRAGGED, middleX(week), y);
            assertTrue(hasState(week, "armed"));
            Event.fireEvent(day, new Event(Gestures.CANCELED));
            assertFalse(hasState(week, "armed"), "canceled");
            fire(day, MouseEvent.MOUSE_RELEASED, middleX(week), y);
            assertEquals(2, control.getSelectedIndex(), "canceled");
        });
    }

    // UISegmentedControl never selects a disabled segment by a drag, the indicator goes back where it started
    @FxTest
    public void iosIndicatorDraggedOntoADisabledSegmentGoesBack() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            control.getSegments().get(1).setDisable(true);
            layOut(MobileOs.IOS, true, control);
            var first = control.getSegments().get(0);
            var second = control.getSegments().get(1);
            double y = middleY(first);
            fire(first, MouseEvent.MOUSE_PRESSED, middleX(first), y);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(first) + 20, y + 2);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(second), y);
            fire(first, MouseEvent.MOUSE_RELEASED, middleX(second), y);
            assertEquals(0, control.getSelectedIndex());
            assertFalse(second.isSelected());
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX(), "back where it started");
        });
    }

    // a drag from another segment does not arm a disabled one, and a lift there changes nothing
    @FxTest
    public void iosLiftOnADisabledSegmentSelectsNothing() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            control.getSegments().get(2).setDisable(true);
            layOut(MobileOs.IOS, true, control);
            var first = control.getSegments().get(0);
            var second = control.getSegments().get(1);
            var last = control.getSegments().get(2);
            double y = middleY(first);
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(second) + 20, y + 2);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(last), y);
            assertFalse(last.isArmed(), "not armed under the finger");
            assertFalse(second.isArmed());
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(last), y);
            assertEquals(0, control.getSelectedIndex());
            assertFalse(last.isSelected());
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX());
            for (var segment : control.getSegments()) {
                assertFalse(segment.isArmed(), segment.getText() + " after the lift");
            }
        });
    }

    @FxTest
    public void androidDragLeavesTheIndicator() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var control = new SegmentedControl("One", "Two", "Three");
            control.setSelectedIndex(0);
            layOut(MobileOs.ANDROID, true, control);
            var first = control.getSegments().get(0);
            double y = middleY(first);
            fire(first, MouseEvent.MOUSE_PRESSED, middleX(first), y);
            fire(first, MouseEvent.MOUSE_DRAGGED, middleX(control.getSegments().get(2)), y);
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX());
            fire(first, MouseEvent.MOUSE_RELEASED, middleX(control.getSegments().get(2)), y);
            assertNotEquals(2, control.getSelectedIndex());
            // the same from a segment that is not selected
            var second = control.getSegments().get(1);
            fire(second, MouseEvent.MOUSE_PRESSED, middleX(second), y);
            fire(second, MouseEvent.MOUSE_DRAGGED, middleX(control.getSegments().get(2)), y);
            assertTrue(second.isArmed(), "the stock button's own press");
            assertEquals(first.getLayoutX(), indicator(control).getLayoutX());
            fire(second, MouseEvent.MOUSE_RELEASED, middleX(control.getSegments().get(2)), y);
            assertNotEquals(2, control.getSelectedIndex());
        });
    }

    private static double middleX(ToggleButton segment) {
        return segment.localToScene(segment.getWidth() / 2, 0).getX();
    }

    private static double middleY(ToggleButton segment) {
        return segment.localToScene(0, segment.getHeight() / 2).getY();
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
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

    private static Color outline(ToggleButton segment) {
        return (Color) segment.getBorder().getStrokes().get(0).getTopStroke();
    }

    private static boolean isFilled(ToggleButton segment) {
        return ((Color) segment.getBackground().getFills().get(0).getFill()).getOpacity() > 0;
    }

}

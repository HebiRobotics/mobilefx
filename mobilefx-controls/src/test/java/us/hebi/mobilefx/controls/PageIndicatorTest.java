package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A PageIndicator shows the pages of a Carousel and moves it. There is one dot for each page that the carousel can rest
 * on. A tap beside the current dot moves one page in that direction. A finger along the dots moves one page per dot,
 * with a selection tick. For many pages it shows a window of dots with smaller ones at the edges, which follows the
 * current page.
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class PageIndicatorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void followsAndMovesACarousel() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var carousel = FxTestToolkit.runAndWait(() -> {
                var created = new Carousel();
                for (int i = 0; i < 8; i++) {
                    var item = new Region();
                    item.setPrefHeight(100);
                    created.getItems().add(item);
                }
                return created;
            });
            var indicator = FxTestToolkit.runAndWait(() -> new PageIndicator(carousel));
            var scene = show(platform, carousel, indicator);
            FxTestToolkit.runAndWait(() -> {
                assertTrue(carousel.getPageCount() > 1 && carousel.getPageCount() < 8, platform + " the last items rest together " + carousel.getPageCount());
                assertEquals(carousel.getPageCount(), indicator.getPageCount(), platform.name());
                assertEquals(Math.min(7, carousel.getPageCount()), dots(indicator).size(), platform + " a dot a page");
                carousel.setSelectedIndex(2);
                assertEquals(2, indicator.getSelectedIndex(), platform + " follows the carousel");
                assertEquals(List.of(2), selected(indicator), platform.name());
            });

            tap(scene, indicator, FxTestToolkit.runAndWait(() -> center(dots(indicator).get(2)) + 20));
            FxTestToolkit.runAndWait(() -> {
                assertEquals(3, indicator.getSelectedIndex(), platform + " a tap to the right, a page on");
                assertEquals(3, carousel.getSelectedIndex(), platform + " moves the carousel");
            });
            tap(scene, indicator, FxTestToolkit.runAndWait(() -> center(dots(indicator).get(3)) - 20));
            FxTestToolkit.runAndWait(() -> assertEquals(2, indicator.getSelectedIndex(), platform + " a tap to the left, a page back"));
        }
    }

    @FxTest
    public void fingerAlongTheDotsMovesPageByPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var indicator = FxTestToolkit.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(5);
                return created;
            });
            var scene = show(platform, indicator);
            var haptics = new ArrayList<MobileTheme.Haptic>();
            FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(haptics::add));
            try {
                double pitch = FxTestToolkit.runAndWait(() -> dots(indicator).get(0).getWidth());
                double from = FxTestToolkit.runAndWait(() -> center(dots(indicator).get(0)));
                FxTestToolkit.runAndWait(() -> {
                    FakeTouch.press(scene, from, row(indicator));
                    FakeTouch.moveTo(scene, from + pitch, row(indicator));
                    assertTrue(indicator.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform + " the capsule while scrubbing");
                    FakeTouch.moveTo(scene, from + 3 * pitch, row(indicator));
                    assertEquals(3, indicator.getSelectedIndex(), platform + " a page per pitch");
                    FakeTouch.moveTo(scene, from + 9 * pitch, row(indicator));
                    assertEquals(4, indicator.getSelectedIndex(), platform + " up to the last page");
                    FakeTouch.moveTo(scene, from + 2 * pitch, row(indicator));
                    FakeTouch.release(scene, from + 2 * pitch, row(indicator));
                    assertEquals(2, indicator.getSelectedIndex(), platform + " the release steps no further");
                    assertTrue(indicator.getPseudoClassStates().stream().noneMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform.name());
                    assertEquals(List.of(MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION,
                            MobileTheme.Haptic.SELECTION), haptics, platform + " a tick at each change: 1, 3, 4, 2");
                });
            } finally {
                FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(null));
            }
        }
    }

    @FxTest
    public void manyPagesShowAWindowThatFollows() throws Exception {
        for (MobileOs platform : List.of(MobileOs.ANDROID)) {
            var indicator = FxTestToolkit.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(20);
                return created;
            });
            show(platform, indicator);
            FxTestToolkit.runAndWait(() -> {
                assertEquals(7, dots(indicator).size(), platform + " a window of dots");
                assertEquals(List.of(0), selected(indicator), platform.name());
                assertEquals(List.of(1.0, 1.0, 1.0, 1.0, 1.0, 0.75, 0.5), scales(indicator), platform + " more pages to the right");

                indicator.setSelectedIndex(10);
                int at = selected(indicator).get(0);
                assertTrue(at >= 2 && at <= 4, platform + " off the shrunk edges " + at);
                assertEquals(List.of(0.5, 0.75, 1.0, 1.0, 1.0, 0.75, 0.5), scales(indicator), platform + " pages on both sides");

                indicator.setSelectedIndex(19);
                assertEquals(List.of(6), selected(indicator), platform + " the last page at the end");
                assertEquals(List.of(0.5, 0.75, 1.0, 1.0, 1.0, 1.0, 1.0), scales(indicator), platform.name());
            });
        }
    }

    @FxTest
    public void iosShowsUIPageControlsWindowOfEight() throws Exception {
        var indicator = FxTestToolkit.runAndWait(() -> {
            var created = new PageIndicator();
            created.setPageCount(12);
            return created;
        });
        show(MobileOs.IOS, indicator);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(8, dots(indicator).size(), "at most 8 dots");
            assertEquals(List.of(0), selected(indicator));
            assertEquals(List.of(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 0.75, 0.4125), scales(indicator), "6 and 3.3 pt to the right");

            indicator.setSelectedIndex(5);
            assertEquals(List.of(5), selected(indicator), "the window stays at the start");
            assertEquals(List.of(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 0.75, 0.4125), scales(indicator));

            indicator.setSelectedIndex(6);
            assertEquals(List.of(5), selected(indicator), "the window slides");
            assertEquals(List.of(0.4125, 0.75, 1.0, 1.0, 1.0, 1.0, 0.75, 0.4125), scales(indicator), "pages on both sides");

            indicator.setSelectedIndex(10);
            assertEquals(List.of(6), selected(indicator), "the last page in view");
            assertEquals(List.of(0.4125, 0.75, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0), scales(indicator));

            indicator.setSelectedIndex(11);
            assertEquals(List.of(7), selected(indicator));
            assertEquals(List.of(0.4125, 0.75, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0), scales(indicator));
        });
    }

    @FxTest
    public void adjustableForAScreenReader() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var indicator = new PageIndicator();
            indicator.setPageCount(5);
            assertEquals(Messages.format("page.position", 1, 5), indicator.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            indicator.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(1, indicator.getSelectedIndex());
            indicator.executeAccessibleAction(AccessibleAction.DECREMENT);
            indicator.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(0, indicator.getSelectedIndex(), "not before the first");
        });
    }

    private static Scene show(MobileOs platform, Node... nodes) throws Exception {
        var scene = FxTestToolkit.showScene(() -> {
            var created = new Scene(new VBox(nodes), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, 393, 700);
        // after the show, because an installed MobileTheme sets the motion of the scene there
        FxTestToolkit.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
        FxTestToolkit.waitForEvents();
        return scene;
    }

    private static List<Region> dots(PageIndicator indicator) {
        return indicator.lookupAll(".dot").stream().map(Region.class::cast).toList();
    }

    private static List<Integer> selected(PageIndicator indicator) {
        var dots = dots(indicator);
        var selected = new ArrayList<Integer>();
        for (int i = 0; i < dots.size(); i++) {
            if (dots.get(i).getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("selected"))) {
                selected.add(i);
            }
        }
        return selected;
    }

    private static List<Double> scales(PageIndicator indicator) {
        return dots(indicator).stream().map(Node::getScaleX).toList();
    }

    // the x of the node center in the scene
    private static double center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY()).getX();
    }

    private static void tap(Scene scene, PageIndicator indicator, double sceneX) {
        FxTestToolkit.runAndWait(() -> {
            FakeTouch.tap(scene, sceneX, row(indicator));
        });
        FxTestToolkit.waitForEvents();
    }

    // the y of the middle of the indicator in the scene
    private static double row(PageIndicator indicator) {
        return Nodes.getSceneBounds(indicator).getCenterY();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}

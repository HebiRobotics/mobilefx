package us.hebi.mobilefx.controls;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A PageIndicator shows a Carousel's pages and moves it: a dot per page it comes to rest on, a tap beside the
 * current dot a page that way, a finger along the dots a page per pitch with a selection tick, and for many pages a
 * window of dots with shrunk edges that follows the current page
 *
 * @author Florian Enner
 * @since 16 Oct 2026
 */
public class PageIndicatorTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void followsAndMovesACarousel() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var carousel = FxTester.runAndWait(() -> {
                var created = new Carousel();
                for (int i = 0; i < 8; i++) {
                    var item = new Region();
                    item.setPrefHeight(100);
                    created.getItems().add(item);
                }
                return created;
            });
            var indicator = FxTester.runAndWait(() -> new PageIndicator(carousel));
            var scene = show(platform, carousel, indicator);
            FxTester.runAndWait(() -> {
                assertTrue(carousel.getPageCount() > 1 && carousel.getPageCount() < 8, platform + " the last items rest together " + carousel.getPageCount());
                assertEquals(carousel.getPageCount(), indicator.getPageCount(), platform.name());
                assertEquals(Math.min(7, carousel.getPageCount()), dots(indicator).size(), platform + " a dot a page");
                carousel.setSelectedIndex(2);
                assertEquals(2, indicator.getSelectedIndex(), platform + " follows the carousel");
                assertEquals(List.of(2), selected(indicator), platform.name());
            });

            tap(scene, indicator, FxTester.runAndWait(() -> center(dots(indicator).get(2)) + 20));
            FxTester.runAndWait(() -> {
                assertEquals(3, indicator.getSelectedIndex(), platform + " a tap to the right, a page on");
                assertEquals(3, carousel.getSelectedIndex(), platform + " moves the carousel");
            });
            tap(scene, indicator, FxTester.runAndWait(() -> center(dots(indicator).get(3)) - 20));
            FxTester.runAndWait(() -> assertEquals(2, indicator.getSelectedIndex(), platform + " a tap to the left, a page back"));
        }
    }

    @FxTest
    public void fingerAlongTheDotsMovesPageByPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var indicator = FxTester.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(5);
                return created;
            });
            var scene = show(platform, indicator);
            var haptics = new ArrayList<MobileTheme.Haptic>();
            FxTester.runAndWait(() -> MobileTheme.Host.setSystemHaptics(haptics::add));
            try {
                double pitch = FxTester.runAndWait(() -> dots(indicator).get(0).getWidth());
                double from = FxTester.runAndWait(() -> center(dots(indicator).get(0)));
                FxTester.runAndWait(() -> {
                    Touch.press(scene, from, row(indicator));
                    Touch.drag(scene, from + pitch, row(indicator));
                    assertTrue(indicator.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform + " the capsule while scrubbing");
                    Touch.drag(scene, from + 3 * pitch, row(indicator));
                    assertEquals(3, indicator.getSelectedIndex(), platform + " a page per pitch");
                    Touch.drag(scene, from + 9 * pitch, row(indicator));
                    assertEquals(4, indicator.getSelectedIndex(), platform + " up to the last page");
                    Touch.drag(scene, from + 2 * pitch, row(indicator));
                    Touch.release(scene, from + 2 * pitch, row(indicator));
                    assertEquals(2, indicator.getSelectedIndex(), platform + " the release steps no further");
                    assertTrue(indicator.getPseudoClassStates().stream().noneMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform.name());
                    assertEquals(List.of(MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION,
                            MobileTheme.Haptic.SELECTION), haptics, platform + " a tick at each change: 1, 3, 4, 2");
                });
            } finally {
                FxTester.runAndWait(() -> MobileTheme.Host.setSystemHaptics(null));
            }
        }
    }

    @FxTest
    public void manyPagesShowAWindowThatFollows() throws Exception {
        for (MobileOs platform : List.of(MobileOs.ANDROID)) {
            var indicator = FxTester.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(20);
                return created;
            });
            show(platform, indicator);
            FxTester.runAndWait(() -> {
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
        var indicator = FxTester.runAndWait(() -> {
            var created = new PageIndicator();
            created.setPageCount(12);
            return created;
        });
        show(MobileOs.IOS, indicator);
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
            var indicator = new PageIndicator();
            indicator.setPageCount(5);
            assertEquals(Strings.format("page.position", 1, 5), indicator.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING));
            indicator.executeAccessibleAction(AccessibleAction.INCREMENT);
            assertEquals(1, indicator.getSelectedIndex());
            indicator.executeAccessibleAction(AccessibleAction.DECREMENT);
            indicator.executeAccessibleAction(AccessibleAction.DECREMENT);
            assertEquals(0, indicator.getSelectedIndex(), "not before the first");
        });
    }

    private static Scene show(MobileOs platform, Node... nodes) throws Exception {
        var scene = FxTester.showScene(() -> {
            var created = new Scene(new VBox(nodes), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, 393, 700);
        // after the show, where an installed MobileTheme sets the scene's own
        FxTester.runAndWait(() -> MotionScenes.setAnimations(scene, MobileTheme.Animations.OFF));
        FxTester.waitForEvents();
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

    // the scene x of the node's center
    private static double center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY()).getX();
    }

    private static void tap(Scene scene, PageIndicator indicator, double sceneX) {
        FxTester.runAndWait(() -> {
            Touch.tap(scene, sceneX, row(indicator));
        });
        FxTester.waitForEvents();
    }

    // the indicator's middle row in the scene
    private static double row(PageIndicator indicator) {
        return indicator.localToScene(indicator.getLayoutBounds()).getCenterY();
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}

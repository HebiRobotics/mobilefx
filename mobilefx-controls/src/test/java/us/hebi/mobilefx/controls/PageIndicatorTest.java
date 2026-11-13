package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;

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
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void followsAndMovesACarousel() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var carousel = FxPlatform.runAndWait(() -> {
                var created = new Carousel();
                for (int i = 0; i < 8; i++) {
                    var item = new Region();
                    item.setPrefHeight(100);
                    created.getItems().add(item);
                }
                return created;
            });
            var indicator = FxPlatform.runAndWait(() -> new PageIndicator(carousel));
            var scene = show(platform, carousel, indicator);
            FxPlatform.runAndWait(() -> {
                assertTrue(carousel.getPageCount() > 1 && carousel.getPageCount() < 8, platform + " the last items rest together " + carousel.getPageCount());
                assertEquals(carousel.getPageCount(), indicator.getPageCount(), platform.name());
                assertEquals(Math.min(7, carousel.getPageCount()), dots(indicator).size(), platform + " a dot a page");
                carousel.setSelectedIndex(2);
                assertEquals(2, indicator.getSelectedIndex(), platform + " follows the carousel");
                assertEquals(List.of(2), selected(indicator), platform.name());
            });

            tap(scene, indicator, FxPlatform.runAndWait(() -> center(dots(indicator).get(2)) + 20));
            FxPlatform.runAndWait(() -> {
                assertEquals(3, indicator.getSelectedIndex(), platform + " a tap to the right, a page on");
                assertEquals(3, carousel.getSelectedIndex(), platform + " moves the carousel");
            });
            tap(scene, indicator, FxPlatform.runAndWait(() -> center(dots(indicator).get(3)) - 20));
            FxPlatform.runAndWait(() -> assertEquals(2, indicator.getSelectedIndex(), platform + " a tap to the left, a page back"));
        }
    }

    @TestFx
    public void fingerAlongTheDotsMovesPageByPage() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var indicator = FxPlatform.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(5);
                return created;
            });
            var scene = show(platform, indicator);
            var haptics = new ArrayList<MobileTheme.Haptic>();
            FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemHaptics(haptics::add));
            try {
                double pitch = FxPlatform.runAndWait(() -> dots(indicator).get(0).getWidth());
                double from = FxPlatform.runAndWait(() -> center(dots(indicator).get(0)));
                FxPlatform.runAndWait(() -> {
                    mouse(scene, indicator, MouseEvent.MOUSE_PRESSED, from);
                    mouse(scene, indicator, MouseEvent.MOUSE_DRAGGED, from + pitch);
                    assertTrue(indicator.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform + " the capsule while scrubbing");
                    mouse(scene, indicator, MouseEvent.MOUSE_DRAGGED, from + 3 * pitch);
                    assertEquals(3, indicator.getSelectedIndex(), platform + " a page per pitch");
                    mouse(scene, indicator, MouseEvent.MOUSE_DRAGGED, from + 9 * pitch);
                    assertEquals(4, indicator.getSelectedIndex(), platform + " up to the last page");
                    mouse(scene, indicator, MouseEvent.MOUSE_DRAGGED, from + 2 * pitch);
                    mouse(scene, indicator, MouseEvent.MOUSE_RELEASED, from + 2 * pitch);
                    assertEquals(2, indicator.getSelectedIndex(), platform + " the release steps no further");
                    assertTrue(indicator.getPseudoClassStates().stream().noneMatch(state -> state.getPseudoClassName().equals("scrubbing")),
                            platform.name());
                    assertEquals(List.of(MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION,
                            MobileTheme.Haptic.SELECTION), haptics, platform + " a tick at each change: 1, 3, 4, 2");
                });
            } finally {
                FxPlatform.runAndWait(() -> MobileTheme.Host.setSystemHaptics(null));
            }
        }
    }

    @TestFx
    public void manyPagesShowAWindowThatFollows() throws Exception {
        for (MobileOs platform : PLATFORMS) {
            var indicator = FxPlatform.runAndWait(() -> {
                var created = new PageIndicator();
                created.setPageCount(20);
                return created;
            });
            show(platform, indicator);
            FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void adjustableForAScreenReader() throws Exception {
        FxPlatform.runAndWait(() -> {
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
        var scene = FxPlatform.showScene(() -> {
            var created = new Scene(new VBox(nodes), 393, 700);
            created.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            return created;
        }, 393, 700);
        // after the show, where an installed MobileTheme sets the scene's own
        FxPlatform.runAndWait(() -> FxPlatform.setAnimations(scene, MobileTheme.Animations.OFF));
        FxPlatform.waitForEvents();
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
        FxPlatform.runAndWait(() -> {
            mouse(scene, indicator, MouseEvent.MOUSE_PRESSED, sceneX);
            mouse(scene, indicator, MouseEvent.MOUSE_RELEASED, sceneX);
        });
        FxPlatform.waitForEvents();
    }

    // through the scene at the indicator's middle row
    private static void mouse(Scene scene, PageIndicator indicator, EventType<MouseEvent> type, double sceneX) {
        var bounds = indicator.localToScene(indicator.getLayoutBounds());
        double sceneY = bounds.getCenterY();
        double screenX = scene.getWindow().getX() + scene.getX() + sceneX;
        double screenY = scene.getWindow().getY() + scene.getY() + sceneY;
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, sceneX, sceneY, screenX, screenY,
                MouseButton.PRIMARY, 1, false, false, false, false,
                type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};

}

package us.hebi.graalvm.mobile.controls;

import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator under the selected label on Android, at least 24 px wide, over the whole tab on iOS on
 * the track behind the tabs, sliding with the emphasized curve or springing, jumping under reduced
 * motion, Android's tabs sharing the header's width, the ripple of a pressed tab on Android, its selection when the finger lifts, and on Android a sideways swipe on the content to the
 * next or previous tab that the indicator follows, which leaves vertical drags and controls that follow a
 * finger alone
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class IndicatorTabPaneSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void androidIndicatorUnderTheLabel() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> {
            assertInstanceOf(IndicatorTabPaneSkin.class, tabs.getSkin());
            assertEquals(48, header(tabs, 0).getHeight());
            var indicator = indicator(tabs);
            Bounds label = labelText(tabs, 0);
            Bounds bounds = inHeaderArea(tabs, indicator);
            assertEquals(3, bounds.getHeight());
            assertEquals(inHeaderArea(tabs, header(tabs, 0)).getMaxY(), bounds.getMaxY(), 1);
            assertEquals(label.getMinX(), bounds.getMinX(), 1);
            assertEquals(label.getWidth(), bounds.getWidth(), 1);
            tabs.getSelectionModel().select(2);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            // "A" is narrower than the indicator's minimum
            Bounds label = labelText(tabs, 2);
            Bounds bounds = inHeaderArea(tabs, indicator(tabs));
            assertTrue(label.getWidth() < 24);
            assertEquals(24, bounds.getWidth(), 1);
            assertEquals(label.getCenterX(), bounds.getCenterX(), 1);
        });
    }

    @Test
    public void followsARenamedAndANewTab() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> tabs.getTabs().getFirst().setText("A much longer first"));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            Bounds label = labelText(tabs, 0);
            assertEquals(label.getWidth(), inHeaderArea(tabs, indicator(tabs)).getWidth(), 1, "renamed");
            tabs.getTabs().add(new Tab("Fourth"));
            tabs.getSelectionModel().select(3);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            Bounds label = labelText(tabs, 3);
            Bounds bounds = inHeaderArea(tabs, indicator(tabs));
            assertEquals(label.getMinX(), bounds.getMinX(), 1, "new");
            assertEquals(label.getWidth(), bounds.getWidth(), 1, "new");
        });
    }

    @Test
    public void iosIndicatorOverTheTab() throws Exception {
        var tabs = tabPane();
        show(MobileOs.IOS, true, tabs);
        FxPlatform.runAndWait(() -> tabs.getSelectionModel().select(1));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(32, header(tabs, 1).getHeight());
            assertBounds(inHeaderArea(tabs, header(tabs, 1)), inHeaderArea(tabs, indicator(tabs)));
            var headers = (Region) tabs.lookup(".headers-region");
            assertBounds(inHeaderArea(tabs, headers), inHeaderArea(tabs, tabs.lookup(".tab-header-area > .track")));
        });
    }

    // Material's fixed tabs, which TabPaneSkin's header must not take as too many for its width
    @Test
    public void androidTabsShareTheWidth() throws Exception {
        var tabs = tabPane();
        FxPlatform.runAndWait(() -> tabs.setMaxWidth(360));
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> {
            assertEquals(360, tabs.getWidth());
            assertShares(tabs, 120);
            assertEquals(60, labelText(tabs, 0).getCenterX(), 1, "the label in the middle");
            assertEquals(labelText(tabs, 0).getWidth(), inHeaderArea(tabs, indicator(tabs)).getWidth(), 1);
            assertEquals(60, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1);
            tabs.getSelectionModel().select(2);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertShares(tabs, 120);
            assertEquals(300, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1, "under the last label");
            tabs.getTabs().add(new Tab("Fourth"));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertShares(tabs, 90);
            tabs.getTabs().remove(0, 2);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertShares(tabs, 180);
            assertEquals(90, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1, "\"A\" is the first now");
            tabs.setMaxWidth(300);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> assertShares(tabs, 150));
    }

    @Test
    public void scrollableTabsKeepTheirWidths() throws Exception {
        var segments = tabPane();
        show(MobileOs.IOS, true, segments);
        FxPlatform.runAndWait(() -> assertHugs(segments, "iOS"));

        var tabs = tabPane();
        FxPlatform.runAndWait(() -> tabs.setStyle("-mobile-tab-mode: scrollable;"));
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> assertHugs(tabs, "inline"));
    }

    @Test
    public void givesTheWidthsBack() throws Exception {
        var tabs = tabPane();
        FxPlatform.runAndWait(() -> {
            tabs.setMaxWidth(360);
            tabs.setTabMinWidth(20);
            tabs.setTabMaxWidth(200);
        });
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> {
            assertShares(tabs, 120);
            tabs.setStyle("-mobile-tab-mode: scrollable;");
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(20, tabs.getTabMinWidth(), "scrollable");
            assertEquals(200, tabs.getTabMaxWidth(), "scrollable");
            assertTrue(header(tabs, 0).getWidth() < 120, "as wide as its label");
            tabs.setStyle(null);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertShares(tabs, 120);
            tabs.setSkin(null);
            assertEquals(20, tabs.getTabMinWidth(), "disposed");
            assertEquals(200, tabs.getTabMaxWidth(), "disposed");
        });
    }

    @Test
    public void slidesWithTheEmphasizedCurve() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, false, tabs);
        var samples = sample(tabs, 1);
        double end = FxPlatform.runAndWait(() -> labelText(tabs, 1).getCenterX() - indicator(tabs).getWidth() / 2);
        assertEquals(end, samples.get(samples.size() - 1)[1], 1, "under the label");
        // over several pulses without going back, not timed, a busy machine drops pulses
        assertTrue(samples.size() > 4, samples.size() + " pulses");
        for (int i = 1; i < samples.size(); i++) {
            assertTrue(samples.get(i)[1] >= samples.get(i - 1)[1], "only to the right");
        }
        assertTrue(onItsWay(samples), "on its way");
    }

    @Test
    public void springsOnIos() throws Exception {
        var tabs = tabPane();
        show(MobileOs.IOS, false, tabs);
        var samples = sample(tabs, 2);
        double end = FxPlatform.runAndWait(() -> inHeaderArea(tabs, header(tabs, 2)).getMinX());
        assertEquals(end, samples.get(samples.size() - 1)[1], 1, "over the tab");
        assertTrue(onItsWay(samples), "on its way");
    }

    @Test
    public void jumpsUnderReducedMotion() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        var samples = sample(tabs, 2);
        assertEquals(2, samples.size(), "from the start to the end in one pulse");
    }

    @Test
    public void rippleOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var tabs = tabPane();
            show(platform, true, tabs);
            FxPlatform.runAndWait(() -> {
                var tab = header(tabs, 1);
                tab.fireEvent(mouse(tab, MouseEvent.MOUSE_PRESSED));
                var ripple = tabs.lookup(".tab-header-area > .ripple");
                boolean android = platform == MobileOs.ANDROID;
                assertEquals(android, ripple.isVisible(), platform.name());
                assertEquals(android ? 1 : 0, ripple.lookup(".wave").getOpacity(), platform.name() + " pressed");
                if (android) {
                    assertEquals(inHeaderArea(tabs, tab).getMinX(), ripple.getLayoutX(), 1, platform.name());
                }
                tab.fireEvent(mouse(tab, MouseEvent.MOUSE_RELEASED));
                assertEquals(0, ripple.lookup(".wave").getOpacity(), platform.name() + " released");
                assertEquals(1, tabs.getSelectionModel().getSelectedIndex(), platform.name());
            });
        }
    }

    // TabLayout's tab is selected when the finger lifts on it, not where it slid off it or a scroller took the finger
    @Test
    public void androidTabIsSelectedAtTheLift() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxPlatform.runAndWait(() -> {
            var tab = header(tabs, 1);
            var at = tab.localToScene(tab.getWidth() / 2, tab.getHeight() / 2);
            fire(tab, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), "held");
            fire(tab, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
            assertEquals(1, tabs.getSelectionModel().getSelectedIndex(), "lifted");
            tabs.getSelectionModel().select(0);

            fire(tab, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            fire(tab, MouseEvent.MOUSE_DRAGGED, at.getX(), at.getY() + 100);
            fire(tab, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY() + 100);
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), "lifted beside the tab");

            fire(tab, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            Event.fireEvent(tab, new Event(Gestures.CANCELED));
            fire(tab, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), "taken by a scroller");
        });
        var segments = tabPane();
        show(MobileOs.IOS, true, segments);
        FxPlatform.runAndWait(() -> {
            var tab = header(segments, 1);
            var at = tab.localToScene(tab.getWidth() / 2, tab.getHeight() / 2);
            fire(tab, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            assertEquals(1, segments.getSelectionModel().getSelectedIndex(), "iOS at the press");
            fire(tab, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
        });
    }

    @Test
    public void androidSwipeGoesToTheNeighbour() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        var content = FxPlatform.runAndWait(() -> content(tabs));
        // a frame between the events, unless held still
        long[] nanos = {0};
        FxPlatform.runAndWait(() -> ((IndicatorTabPaneSkin) tabs.getSkin()).nanoTime = () -> nanos[0] += FRAME_NANOS);
        FxPlatform.runAndWait(() -> {
            double first = indicator(tabs).getLayoutX();
            double second = labelText(tabs, 1).getCenterX() - indicator(tabs).getWidth() / 2;
            fire(content, MouseEvent.MOUSE_PRESSED, 300, 200);
            fire(content, MouseEvent.MOUSE_DRAGGED, 290, 201);
            fire(content, MouseEvent.MOUSE_DRAGGED, 200, 202);
            double between = indicator(tabs).getLayoutX();
            assertTrue(between > first + 1 && between < second - 1, first + " < " + between + " < " + second);
            fire(content, MouseEvent.MOUSE_DRAGGED, 60, 202);
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), "until it lifts");
            // held still, so it goes to the nearer one
            nanos[0] += STILL_NANOS;
            fire(content, MouseEvent.MOUSE_RELEASED, 60, 202);
            assertEquals(1, tabs.getSelectionModel().getSelectedIndex());
        });
        FxPlatform.waitForEvents();
        var second = FxPlatform.runAndWait(() -> content(tabs));
        FxPlatform.runAndWait(() -> {
            assertEquals(labelText(tabs, 1).getCenterX(), indicator(tabs).getLayoutX() + indicator(tabs).getWidth() / 2, 1);
            // a short flick goes on that way
            fire(second, MouseEvent.MOUSE_PRESSED, 300, 200);
            fire(second, MouseEvent.MOUSE_DRAGGED, 290, 200);
            fire(second, MouseEvent.MOUSE_DRAGGED, 240, 200);
            fire(second, MouseEvent.MOUSE_RELEASED, 240, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "flicked");
        });
        FxPlatform.waitForEvents();
        var third = FxPlatform.runAndWait(() -> content(tabs));
        FxPlatform.runAndWait(() -> {
            // past the last one there is none
            fire(third, MouseEvent.MOUSE_PRESSED, 300, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 290, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 50, 200);
            fire(third, MouseEvent.MOUSE_RELEASED, 50, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "the last one");
            // a short way back held still stays
            fire(third, MouseEvent.MOUSE_PRESSED, 100, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 110, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 150, 200);
            nanos[0] += STILL_NANOS;
            fire(third, MouseEvent.MOUSE_RELEASED, 150, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "short of halfway");
            assertEquals(labelText(tabs, 2).getCenterX(), indicator(tabs).getLayoutX() + indicator(tabs).getWidth() / 2, 1, "back");
        });
    }

    @Test
    public void swipeLeavesOthersAlone() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var taps = new AtomicInteger();
            var tabs = tabPane();
            var button = FxPlatform.runAndWait(() -> {
                var created = new Button("Tap");
                created.setOnAction(event -> taps.incrementAndGet());
                var slider = new Region();
                slider.setPrefSize(300, 40);
                Drag.mark(slider);
                var wheel = new Region();
                wheel.setPrefSize(300, 40);
                Scrolling.leaveAlone(wheel, Orientation.HORIZONTAL);
                tabs.getTabs().get(0).setContent(new VBox(created, slider, wheel));
                return created;
            });
            show(platform, true, tabs);
            FxPlatform.runAndWait(() -> {
                var box = (VBox) tabs.getTabs().get(0).getContent();
                for (Node node : box.getChildren()) {
                    var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
                    fire(node, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
                    fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 20, at.getY());
                    fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 150, at.getY());
                    fire(node, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
                    int expected = platform == MobileOs.ANDROID && node == button ? 1 : 0;
                    assertEquals(expected, tabs.getSelectionModel().getSelectedIndex(), platform + " " + node);
                    tabs.getSelectionModel().select(0);
                }
                if (platform == MobileOs.ANDROID) {
                    assertEquals(0, taps.get(), "a swipe over a button taps nothing");
                    assertFalse(button.isArmed());
                }

                // a vertical drag is the content's
                var at = button.localToScene(button.getWidth() / 2, button.getHeight() / 2);
                fire(button, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
                fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 5, at.getY() + 20);
                fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 150, at.getY() + 20);
                fire(button, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY() + 20);
                assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), platform + " vertical");
            });
        }
    }

    // the selected tab's content area
    private static Node content(TabPane tabs) {
        return tabs.lookupAll(".tab-content-area").stream().filter(Node::isVisible).findFirst().orElseThrow();
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // [millis, layoutX] in every pulse after selecting the tab, from the last at the start to the first at the end
    private static List<double[]> sample(TabPane tabs, int index) throws Exception {
        var samples = new ArrayList<double[]>();
        var timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                samples.add(new double[]{now / 1e6, indicator(tabs).getLayoutX()});
            }
        };
        FxPlatform.runAndWait(() -> {
            timer.start();
            tabs.getSelectionModel().select(index);
        });
        // at rest for ten pulses
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> {
            int count = samples.size();
            return count > 20 && samples.subList(count - 10, count).stream().allMatch(sample -> sample[1] == samples.get(count - 1)[1]);
        }));
        FxPlatform.runAndWait(timer::stop);
        return FxPlatform.runAndWait(() -> {
            int first = 0;
            while (first + 1 < samples.size() && samples.get(first + 1)[1] == samples.get(0)[1]) {
                first++;
            }
            double end = samples.get(samples.size() - 1)[1];
            int last = samples.size() - 1;
            while (last > first && samples.get(last - 1)[1] == end) {
                last--;
            }
            return List.copyOf(samples.subList(first, last + 1));
        });
    }

    private static boolean onItsWay(List<double[]> samples) {
        double start = samples.get(0)[1];
        double end = samples.get(samples.size() - 1)[1];
        return samples.stream().anyMatch(sample -> Math.abs(sample[1] - start) > 1 && Math.abs(sample[1] - end) > 1);
    }

    private static TabPane tabPane() {
        return FxPlatform.runAndWait(() -> {
            var tabs = new TabPane(new Tab("First", new Label("first")), new Tab("Second", new Label("second")), new Tab("A"));
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            return tabs;
        });
    }

    private static void show(MobileOs platform, boolean reducedMotion, TabPane tabs) throws Exception {
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(tabs));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setReducedMotion(reducedMotion);
            return scene;
        }, 393, 300);
        FxPlatform.waitForEvents();
    }

    private static Region indicator(TabPane tabs) {
        return (Region) tabs.lookup(".tab-header-area > .indicator");
    }

    private static Region header(TabPane tabs, int index) {
        return (Region) ((Parent) tabs.lookup(".headers-region")).getChildrenUnmodifiable().get(index);
    }

    // the label's text without its padding
    private static Bounds labelText(TabPane tabs, int index) {
        var label = (Region) header(tabs, index).lookup(".tab-label");
        var text = new BoundingBox(label.snappedLeftInset(), 0, label.getWidth() - label.snappedLeftInset() - label.snappedRightInset(), 0);
        var area = tabs.lookup(".tab-header-area");
        return area.sceneToLocal(label.localToScene(text));
    }

    private static Bounds inHeaderArea(TabPane tabs, Node node) {
        return tabs.lookup(".tab-header-area").sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    // every tab that wide from the header's start to its end, without the header's menu of tabs
    private static void assertShares(TabPane tabs, double width) {
        int count = tabs.getTabs().size();
        for (int i = 0; i < count; i++) {
            Bounds tab = inHeaderArea(tabs, header(tabs, i));
            assertEquals(width, tab.getWidth(), "tab " + i);
            assertEquals(i * width, tab.getMinX(), "tab " + i);
        }
        assertEquals(count * width, tabs.getWidth());
        assertFalse(tabs.lookup(".control-buttons-tab").isVisible(), "menu of tabs");
    }

    // the pane's own widths, every tab as wide as its label and padding
    private static void assertHugs(TabPane tabs, String message) {
        assertEquals(0, tabs.getTabMinWidth(), message);
        assertEquals(Double.MAX_VALUE, tabs.getTabMaxWidth(), message);
        for (int i = 0; i < tabs.getTabs().size(); i++) {
            var tab = header(tabs, i);
            assertEquals(labelText(tabs, i).getWidth() + tab.snappedLeftInset() + tab.snappedRightInset(), tab.getWidth(), 1, message + " tab " + i);
        }
    }

    private static void assertBounds(Bounds expected, Bounds actual) {
        assertEquals(expected.getMinX(), actual.getMinX(), 1);
        assertEquals(expected.getMinY(), actual.getMinY(), 1);
        assertEquals(expected.getWidth(), actual.getWidth(), 1);
        assertEquals(expected.getHeight(), actual.getHeight(), 1);
    }

    private static MouseEvent mouse(Node node, javafx.event.EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static final long FRAME_NANOS = 16_000_000;
    // past the skin's 100 ms
    private static final long STILL_NANOS = 150_000_000;

}

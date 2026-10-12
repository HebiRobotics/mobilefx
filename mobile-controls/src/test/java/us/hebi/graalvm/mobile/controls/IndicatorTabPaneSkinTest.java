package us.hebi.graalvm.mobile.controls;

import javafx.animation.AnimationTimer;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator under the selected label on Android, at least 24 px wide, over the whole tab on iOS on
 * the track behind the tabs, sliding with the emphasized curve or springing, jumping under reduced
 * motion, and the ripple of a pressed tab on Android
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

}

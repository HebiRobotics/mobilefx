package us.hebi.mobilefx.controls;

import javafx.animation.AnimationTimer;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The indicator of the selected tab, the widths of the tabs, and the sideways swipe between tabs on Android. On Android
 * the indicator is under the label, at least 24 px wide, drawn 2 px inside both ends, and moves with the emphasized
 * curve. On iOS it covers the whole tab on the track behind the tabs and moves with a spring. With reduced motion it
 * jumps. The swipe goes on by the speed of the touch samples, and leaves vertical drags and controls that follow a
 * finger alone.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class IndicatorTabPaneSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void androidIndicatorUnderTheLabel() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            assertInstanceOf(IndicatorTabPaneSkin.class, tabs.getSkin());
            assertEquals(48, header(tabs, 0).getHeight());
            var indicator = indicator(tabs);
            Bounds label = labelText(tabs, 0);
            Bounds bounds = inHeaderArea(tabs, indicator);
            assertEquals(3, bounds.getHeight());
            assertEquals(inHeaderArea(tabs, header(tabs, 0)).getMaxY(), bounds.getMaxY(), 1);
            assertEquals(label.getMinX(), bounds.getMinX(), 1);
            assertEquals(label.getWidth(), bounds.getWidth(), 1);
            // drawn 2 dp inside both ends of the label like in TabLayout, with the bottom corners outside the clip of
            // the header area
            assertEquals(new Insets(0, 2, -3, 2), indicator.getBackground().getFills().getFirst().getInsets());
            assertEquals(tabs.lookup(".tab-header-area").getClip().getBoundsInLocal().getMaxY(), bounds.getMaxY());
            tabs.getSelectionModel().select(2);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            // "A" is narrower than the minimum width of the indicator
            Bounds label = labelText(tabs, 2);
            Bounds bounds = inHeaderArea(tabs, indicator(tabs));
            assertTrue(label.getWidth() < 24);
            assertEquals(24, bounds.getWidth(), 1);
            assertEquals(label.getCenterX(), bounds.getCenterX(), 1);
        });
    }

    @FxTest
    public void followsARenamedAndANewTab() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> tabs.getTabs().getFirst().setText("A much longer first"));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Bounds label = labelText(tabs, 0);
            assertEquals(label.getWidth(), inHeaderArea(tabs, indicator(tabs)).getWidth(), 1, "renamed");
            tabs.getTabs().add(new Tab("Fourth"));
            tabs.getSelectionModel().select(3);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Bounds label = labelText(tabs, 3);
            Bounds bounds = inHeaderArea(tabs, indicator(tabs));
            assertEquals(label.getMinX(), bounds.getMinX(), 1, "new");
            assertEquals(label.getWidth(), bounds.getWidth(), 1, "new");
        });
    }

    @FxTest
    public void iosIndicatorOverTheTab() throws Exception {
        var tabs = tabPane();
        show(MobileOs.IOS, true, tabs);
        FxTestToolkit.runAndWait(() -> tabs.getSelectionModel().select(1));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(32, header(tabs, 1).getHeight());
            assertBounds(inHeaderArea(tabs, header(tabs, 1)), inHeaderArea(tabs, indicator(tabs)));
            assertEquals(new Insets(2), indicator(tabs).getBackground().getFills().getFirst().getInsets(), "from the track's edge");
            var headers = (Region) tabs.lookup(".headers-region");
            assertBounds(inHeaderArea(tabs, headers), inHeaderArea(tabs, tabs.lookup(".tab-header-area > .track")));
        });
    }

    // the fixed tabs of Material, which the header of TabPaneSkin must not treat as too many for the width
    @FxTest
    public void androidTabsShareTheWidth() throws Exception {
        var tabs = tabPane();
        FxTestToolkit.runAndWait(() -> tabs.setMaxWidth(360));
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(360, tabs.getWidth());
            assertShares(tabs, 120);
            assertEquals(60, labelText(tabs, 0).getCenterX(), 1, "the label in the middle");
            assertEquals(labelText(tabs, 0).getWidth(), inHeaderArea(tabs, indicator(tabs)).getWidth(), 1);
            assertEquals(60, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1);
            tabs.getSelectionModel().select(2);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertShares(tabs, 120);
            assertEquals(300, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1, "under the last label");
            tabs.getTabs().add(new Tab("Fourth"));
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertShares(tabs, 90);
            tabs.getTabs().remove(0, 2);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertShares(tabs, 180);
            assertEquals(90, inHeaderArea(tabs, indicator(tabs)).getCenterX(), 1, "\"A\" is the first now");
            tabs.setMaxWidth(300);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertShares(tabs, 150));
    }

    @FxTest
    public void scrollableTabsKeepTheirWidths() throws Exception {
        var segments = tabPane();
        show(MobileOs.IOS, true, segments);
        FxTestToolkit.runAndWait(() -> assertHugs(segments, "iOS"));

        // Compose's ScrollableTabRow: 52 dp before the first tab, each at least 90 dp wide with its padding
        var tabs = tabPane();
        FxTestToolkit.runAndWait(() -> tabs.setStyle("-mobile-tab-mode: scrollable;"));
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(Double.MAX_VALUE, tabs.getTabMaxWidth());
            double left = 52;
            for (int i = 0; i < tabs.getTabs().size(); i++) {
                var tab = header(tabs, i);
                double hug = labelText(tabs, i).getWidth() + tab.snappedLeftInset() + tab.snappedRightInset();
                assertEquals(Math.max(90, hug), tab.getWidth(), 1, "tab " + i);
                assertEquals(left, tab.localToScene(0, 0).getX(), 1, "tab " + i);
                left += tab.getWidth();
            }
        });
    }

    // Compose's ScrollableTabRow scrolls the selected tab to the middle as far as the row goes, on DefaultSpatial
    @FxTest
    public void androidScrollableRowCentersTheSelection() throws Exception {
        var tabs = manyTabs();
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            assertEquals(52, header(tabs, 0).localToScene(0, 0).getX(), 1, "at the start");
            tabs.getSelectionModel().select(4);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var tab = header(tabs, 4);
            assertEquals(393 / 2.0, tab.localToScene(tab.getWidth() / 2, 0).getX(), 1, "in the middle");
            var indicator = indicator(tabs);
            assertEquals(labelText(tabs, 4).getCenterX(), inHeaderArea(tabs, indicator).getCenterX(), 1, "the indicator with it");
            tabs.getSelectionModel().select(7);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var last = header(tabs, 7);
            assertEquals(393 - 52, last.localToScene(last.getWidth(), 0).getX(), 1, "the row's end");
            // a finger scrolls the row
            var area = tabs.lookup(".tab-header-area");
            double before = last.localToScene(0, 0).getX();
            Event.fireEvent(area, new ScrollEvent(ScrollEvent.SCROLL, 100, 20, 100, 20, false, false, false, false, true, false,
                    40, 0, 40, 0, ScrollEvent.HorizontalTextScrollUnits.NONE, 0, ScrollEvent.VerticalTextScrollUnits.NONE, 0, 1,
                    null));
            assertEquals(before + 40, last.localToScene(0, 0).getX(), 1, "dragged");
            tabs.getSelectionModel().select(0);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> assertEquals(52, header(tabs, 0).localToScene(0, 0).getX(), 1, "back at the start"));

        var moving = manyTabs();
        show(MobileOs.ANDROID, false, moving);
        FxTestToolkit.runAndWait(() -> moving.getSelectionModel().select(4));
        // the pulse after the selection starts the spring
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var scroll = ((IndicatorTabPaneSkin) moving.getSkin()).scroll;
            scroll.stop();
            var tab = header(moving, 4);
            SpringTransitions.interpolate(scroll, 0.05);
            assertTrue(tab.localToScene(tab.getWidth() / 2, 0).getX() > 393 / 2.0 + 10, "on its way");
            SpringTransitions.interpolate(scroll, 1);
            assertEquals(393 / 2.0, tab.localToScene(tab.getWidth() / 2, 0).getX(), 1, "there");
        });
    }

    // Compose's SecondaryTabRow: the indicator 3 dp tall under the whole tab
    @FxTest
    public void androidSecondaryIndicatorUnderTheTab() throws Exception {
        var tabs = tabPane();
        FxTestToolkit.runAndWait(() -> tabs.getStyleClass().add("secondary"));
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> tabs.getSelectionModel().select(1));
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Bounds tab = inHeaderArea(tabs, header(tabs, 1));
            Bounds bounds = inHeaderArea(tabs, indicator(tabs));
            assertEquals(tab.getMinX(), bounds.getMinX(), 1);
            assertEquals(tab.getWidth(), bounds.getWidth(), 1);
            assertEquals(tab.getMaxY(), bounds.getMaxY(), 1);
            assertEquals(3, bounds.getHeight(), 1);
            assertEquals(Insets.EMPTY, indicator(tabs).getBackground().getFills().getFirst().getInsets());
        });
    }

    private static TabPane manyTabs() {
        return FxTestToolkit.runAndWait(() -> {
            var tabs = new TabPane();
            for (String name : new String[]{"Today", "Tomorrow", "Weekend", "Next week", "Later", "Someday", "Archive", "Trash"}) {
                tabs.getTabs().add(new Tab(name, new Label(name)));
            }
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            tabs.setStyle("-mobile-tab-mode: scrollable;");
            return tabs;
        });
    }

    @FxTest
    public void restoresTheTabWidthsAfterTheStyleGoes() throws Exception {
        var tabs = tabPane();
        FxTestToolkit.runAndWait(() -> {
            tabs.setMaxWidth(360);
            tabs.setTabMinWidth(20);
            tabs.setTabMaxWidth(200);
        });
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            assertShares(tabs, 120);
            tabs.setStyle("-mobile-tab-mode: scrollable;");
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            // Compose's 90 dp without the 16 dp padding each side
            assertEquals(58, tabs.getTabMinWidth(), "scrollable");
            assertEquals(200, tabs.getTabMaxWidth(), "scrollable");
            assertTrue(header(tabs, 0).getWidth() < 120, "as wide as its label");
            tabs.setStyle(null);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertShares(tabs, 120);
            tabs.setSkin(null);
            assertEquals(20, tabs.getTabMinWidth(), "disposed");
            assertEquals(200, tabs.getTabMaxWidth(), "disposed");
        });
    }

    @FxTest
    public void slidesWithTheEmphasizedCurve() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, false, tabs);
        var samples = sample(tabs, 1);
        double end = FxTestToolkit.runAndWait(() -> labelText(tabs, 1).getCenterX() - indicator(tabs).getWidth() / 2);
        assertEquals(end, samples.get(samples.size() - 1)[1], 1, "under the label");
        // Checks only the direction over several pulses. The times would fail on a busy machine that drops pulses.
        assertTrue(samples.size() > 4, samples.size() + " pulses");
        for (int i = 1; i < samples.size(); i++) {
            assertTrue(samples.get(i)[1] >= samples.get(i - 1)[1], "only to the right");
        }
        assertTrue(onItsWay(samples), "on its way");
    }

    @FxTest
    public void springsOnIos() throws Exception {
        var tabs = tabPane();
        show(MobileOs.IOS, false, tabs);
        var samples = sample(tabs, 2);
        double end = FxTestToolkit.runAndWait(() -> inHeaderArea(tabs, header(tabs, 2)).getMinX());
        assertEquals(end, samples.get(samples.size() - 1)[1], 1, "over the tab");
        assertTrue(onItsWay(samples), "on its way");
    }

    @FxTest
    public void jumpsUnderReducedMotion() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        var samples = sample(tabs, 2);
        assertEquals(2, samples.size(), "from the start to the end in one pulse");
    }

    @FxTest
    public void rippleOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var tabs = tabPane();
            show(platform, true, tabs);
            FxTestToolkit.runAndWait(() -> {
                var tab = header(tabs, 1);
                tab.fireEvent(mouse(tab, MouseEvent.MOUSE_PRESSED));
                var ripple = tabs.lookup(".tab-header-area > .ripple");
                boolean android = platform.isAndroid();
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

    // A touch on a tab selects it, but the focus and the keyboard stay with the field, like with a UISegmentedControl.
    // A mouse press focuses the pane, which is the stock behavior.
    @FxTest
    public void touchOnATabKeepsTheFieldFocused() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
        var tabs = tabPane();
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new VBox(field, tabs));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 300);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            var tab = header(tabs, 1);
            tab.fireEvent(mouse(tab, MouseEvent.MOUSE_PRESSED));
            tab.fireEvent(mouse(tab, MouseEvent.MOUSE_RELEASED));
            assertSame(field, tabs.getScene().getFocusOwner(), "after a tap");
            assertEquals(1, tabs.getSelectionModel().getSelectedIndex(), "selected");

            tab = header(tabs, 2);
            var center = tab.localToScene(tab.getLayoutBounds().getCenterX(), tab.getLayoutBounds().getCenterY());
            tab.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, center.getX(), center.getY(), center.getX(), center.getY(),
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, false, null));
            assertSame(tabs, tabs.getScene().getFocusOwner(), "after a mouse press");
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "selected at the press");
        });
    }

    // A touch on blank content leaves the focus and the keyboard with the field. A field inside the content still takes
    // the focus.
    @FxTest
    public void touchOnBlankContentKeepsTheFieldFocused() throws Exception {
        for (var platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
            var inner = FxTestToolkit.runAndWait(() -> new TextField("Grace"));
            var tabs = FxTestToolkit.runAndWait(() -> {
                var pane = new TabPane(new Tab("First", new VBox(inner)), new Tab("Second", new Label("second")));
                pane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
                VBox.setVgrow(pane, Priority.ALWAYS);
                return pane;
            });
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(new VBox(field, tabs));
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 300);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var scene = tabs.getScene();
                field.requestFocus();
                var blank = content(tabs).localToScene(content(tabs).getLayoutBounds());
                FakeTouch.tap(scene, blank.getCenterX(), blank.getMaxY() - 10);
                assertSame(field, scene.getFocusOwner(), platform + " after a tap on blank content");

                var at = Nodes.getSceneBounds(inner);
                FakeTouch.tap(scene, at.getCenterX(), at.getCenterY());
                assertSame(inner, scene.getFocusOwner(), platform + " after a tap on the field in it");
            });
        }
    }

    // like in TabLayout, a tab is selected when the finger lifts on it, but not after the finger slid off or a scroller
    // took it
    @FxTest
    public void androidTabIsSelectedAtTheLift() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            var tab = header(segments, 1);
            var at = tab.localToScene(tab.getWidth() / 2, tab.getHeight() / 2);
            fire(tab, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
            assertEquals(1, segments.getSelectionModel().getSelectedIndex(), "iOS at the press");
            fire(tab, MouseEvent.MOUSE_RELEASED, at.getX(), at.getY());
        });
    }

    @FxTest
    public void androidSwipeGoesToTheNeighbor() throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        var content = FxTestToolkit.runAndWait(() -> content(tabs));
        // a frame between the events, unless held still
        long[] nanos = {0};
        FxTestToolkit.runAndWait(() -> ((IndicatorTabPaneSkin) tabs.getSkin()).nanoTime = () -> nanos[0] += FRAME_NANOS);
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.waitForEvents();
        var second = FxTestToolkit.runAndWait(() -> content(tabs));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(labelText(tabs, 1).getCenterX(), indicator(tabs).getLayoutX() + indicator(tabs).getWidth() / 2, 1);
            // a short flick goes on that way
            fire(second, MouseEvent.MOUSE_PRESSED, 300, 200);
            fire(second, MouseEvent.MOUSE_DRAGGED, 290, 200);
            fire(second, MouseEvent.MOUSE_DRAGGED, 240, 200);
            fire(second, MouseEvent.MOUSE_RELEASED, 240, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "flicked");
        });
        FxTestToolkit.waitForEvents();
        var third = FxTestToolkit.runAndWait(() -> content(tabs));
        FxTestToolkit.runAndWait(() -> {
            // there is no tab after the last one
            fire(third, MouseEvent.MOUSE_PRESSED, 300, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 290, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 50, 200);
            fire(third, MouseEvent.MOUSE_RELEASED, 50, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "the last one");
            // a short drag back that is held still stays on the tab
            fire(third, MouseEvent.MOUSE_PRESSED, 100, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 110, 200);
            fire(third, MouseEvent.MOUSE_DRAGGED, 150, 200);
            nanos[0] += STILL_NANOS;
            fire(third, MouseEvent.MOUSE_RELEASED, 150, 200);
            assertEquals(2, tabs.getSelectionModel().getSelectedIndex(), "short of halfway");
            assertEquals(labelText(tabs, 2).getCenterX(), indicator(tabs).getLayoutX() + indicator(tabs).getWidth() / 2, 1, "back");
        });
    }

    @FxTest
    public void swipeLeavesOthersAlone() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var taps = new AtomicInteger();
            var tabs = tabPane();
            var button = FxTestToolkit.runAndWait(() -> {
                var created = new Button("Tap");
                created.setOnAction(event -> taps.incrementAndGet());
                var slider = new Region();
                slider.setPrefSize(300, 40);
                Drag.markDraggable(slider);
                var wheel = new Region();
                wheel.setPrefSize(300, 40);
                Scrolling.claimDrags(wheel, Orientation.HORIZONTAL);
                tabs.getTabs().get(0).setContent(new VBox(created, slider, wheel));
                return created;
            });
            show(platform, true, tabs);
            FxTestToolkit.runAndWait(() -> {
                var box = (VBox) tabs.getTabs().get(0).getContent();
                for (Node node : box.getChildren()) {
                    var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
                    fire(node, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
                    FxTestToolkit.advance(Duration.millis(16));
                    fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 20, at.getY());
                    FxTestToolkit.advance(Duration.millis(16));
                    fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 150, at.getY());
                    FxTestToolkit.advance(Duration.millis(16));
                    fire(node, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
                    int expected = platform.isAndroid() && node == button ? 1 : 0;
                    assertEquals(expected, tabs.getSelectionModel().getSelectedIndex(), platform + " " + node);
                    tabs.getSelectionModel().select(0);
                }
                if (platform.isAndroid()) {
                    assertEquals(0, taps.get(), "a swipe over a button taps nothing");
                    assertFalse(button.isArmed());
                }

                // a vertical drag belongs to the content
                var at = button.localToScene(button.getWidth() / 2, button.getHeight() / 2);
                fire(button, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
                FxTestToolkit.advance(Duration.millis(16));
                fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 5, at.getY() + 20);
                FxTestToolkit.advance(Duration.millis(16));
                fire(button, MouseEvent.MOUSE_DRAGGED, at.getX() - 150, at.getY() + 20);
                FxTestToolkit.advance(Duration.millis(16));
                fire(button, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY() + 20);
                assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), platform + " vertical");
            });
        }
    }

    // PagerSnapHelper goes on in the direction of a fling of 50 dp/s or more. A slower finger goes to the nearer tab.
    @FxTest
    public void androidSwipeDecidesByTheSpeedOfTheRelease() throws Exception {
        for (double[] release : RELEASES) {
            assertEquals(release[2], swipe(release[0], (int) release[1], 1, 0), release[0] + " px/s");
        }
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void swipesTheSameWhenThreeDragsArriveInOneFrame() throws Exception {
        for (double[] release : RELEASES) {
            for (long gapNanos : new long[]{0, 20_000}) {
                assertEquals(release[2], swipe(release[0], (int) release[1], 3, gapNanos),
                        release[0] + " px/s, three drags a frame, " + gapNanos + " ns apart");
            }
        }
    }

    @FxTest
    public void swipesAtTheSpeedOfTheSystemsSamples() throws Exception {
        double[] slow = RELEASES[0];
        double[] fast = RELEASES[1];
        // a quick release whose drags are all handled with the last one tells the handlers no speed
        assertEquals(0, swipe(fast[0], (int) fast[1], (int) fast[1], 0), "by the handlers' times");

        var touch = new TouchSamples[1];
        try {
            SystemServices.setSystemTouchSamples(() -> touch[0]);
            touch[0] = sampled(fast[0], (int) fast[1], 0);
            assertEquals(1, swipe(fast[0], (int) fast[1], (int) fast[1], 0), "by the system's samples");

            // drags handled 20 us apart look like a fling, the system saw a slow finger
            touch[0] = sampled(slow[0], (int) slow[1], 0);
            assertEquals(0, swipe(slow[0], (int) slow[1], 3, 20_000), "a slow finger by the system's samples");

            // the handlers see the quick release, the system a finger that rested for 50 ms before it lifted
            touch[0] = sampled(fast[0], (int) fast[1], 50_000_000);
            assertEquals(0, swipe(fast[0], (int) fast[1], 1, 0), "after a rest");

            // another finger went down since, so its samples are not from this release and the times of the handlers
            // count
            touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
            assertEquals(1, swipe(fast[0], (int) fast[1], 1, 0), "with another finger down");
        } finally {
            SystemServices.setSystemTouchSamples(null);
        }
    }

    /**
     * Presses the content of the first tab and drags it to the left at a steady speed, which the screen reports every
     * 8 ms, then lifts with the last drag
     *
     * @param batch    number of drags that the skin handles together, at the time of the last one
     * @param gapNanos between the drags of a batch
     * @return the tab that it leaves selected
     */
    private static int swipe(double pixelsPerSecond, int drags, int batch, long gapNanos) throws Exception {
        var tabs = tabPane();
        show(MobileOs.ANDROID, true, tabs);
        return FxTestToolkit.runAndWait(() -> {
            long[] nanos = {0};
            ((IndicatorTabPaneSkin) tabs.getSkin()).nanoTime = () -> nanos[0];
            var content = content(tabs);
            fire(content, MouseEvent.MOUSE_PRESSED, finger(pixelsPerSecond, 0), 200);
            for (int i = 1; i <= drags; i++) {
                int last = Math.min(drags, (i + batch - 1) / batch * batch);
                nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
                fire(content, MouseEvent.MOUSE_DRAGGED, finger(pixelsPerSecond, i), 200);
            }
            nanos[0] += gapNanos;
            fire(content, MouseEvent.MOUSE_RELEASED, finger(pixelsPerSecond, drags), 200);
            return tabs.getSelectionModel().getSelectedIndex();
        });
    }

    // [scene px] where the finger of a swipe is after a number of drags
    private static double finger(double pixelsPerSecond, int drags) {
        return 300 - pixelsPerSecond * drags * TOUCH_NANOS * 1E-9;
    }

    /**
     * The samples that the system reports for the finger of {@link #swipe}, on a separate clock
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(double pixelsPerSecond, int drags, long restNanos) {
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = finger(pixelsPerSecond, i);
            y[i] = 200;
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // the content area of the selected tab
    private static Node content(TabPane tabs) {
        return tabs.lookupAll(".tab-content-area").stream().filter(Node::isVisible).findFirst().orElseThrow();
    }

    // synthesized, as JavaFX makes them from touch
    private static void fire(Node target, EventType<MouseEvent> type, double sceneX, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, sceneX, sceneY, sceneX, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // [millis, layoutX] in every pulse after selecting the tab, from the first move of the indicator to the last
    private static List<double[]> sample(TabPane tabs, int index) throws Exception {
        var samples = new ArrayList<double[]>();
        var timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                samples.add(new double[]{now / 1e6, indicator(tabs).getLayoutX()});
            }
        };
        FxTestToolkit.runAndWait(() -> {
            timer.start();
            tabs.getSelectionModel().select(index);
        });
        // at rest for ten pulses
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> {
            int count = samples.size();
            return count > 20 && samples.subList(count - 10, count).stream().allMatch(sample -> sample[1] == samples.get(count - 1)[1]);
        }));
        FxTestToolkit.runAndWait(timer::stop);
        return FxTestToolkit.runAndWait(() -> {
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

    // as on Android, a list in the tab scrolls as far as it goes before the tab swipe takes over
    @FxTest
    public void androidListInATabHandsTheSwipeOnAtItsEnd() throws Exception {
        var tabs = tabPane();
        var wide = new Region();
        var list = FxTestToolkit.runAndWait(() -> {
            wide.setMinSize(1200, 40);
            var created = new ScrollPane(wide);
            created.setPrefSize(300, 40);
            FingerScroller.installHorizontal(created);
            tabs.getTabs().get(0).setContent(new VBox(created));
            return created;
        });
        show(MobileOs.ANDROID, true, tabs);
        FxTestToolkit.runAndWait(() -> {
            swipeLeft(wide);
            assertTrue(list.getHvalue() > 0, "the list scrolled");
            assertEquals(0, tabs.getSelectionModel().getSelectedIndex(), "the tab stayed");
            FxTestToolkit.waitForIdle();

            list.setHvalue(1);
            list.layout();
            swipeLeft(wide);
            assertEquals(1, tabs.getSelectionModel().getSelectedIndex(), "on from the list's end");
        });
    }

    private static void swipeLeft(Node node) {
        var at = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        fire(node, MouseEvent.MOUSE_PRESSED, at.getX(), at.getY());
        FxTestToolkit.advance(Duration.millis(16));
        fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 20, at.getY());
        FxTestToolkit.advance(Duration.millis(16));
        fire(node, MouseEvent.MOUSE_DRAGGED, at.getX() - 150, at.getY());
        FxTestToolkit.advance(Duration.millis(16));
        fire(node, MouseEvent.MOUSE_RELEASED, at.getX() - 150, at.getY());
    }

    private static TabPane tabPane() {
        return FxTestToolkit.runAndWait(() -> {
            var tabs = new TabPane(new Tab("First", new Label("first")), new Tab("Second", new Label("second")), new Tab("A"));
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            return tabs;
        });
    }

    private static void show(MobileOs platform, boolean reducedMotion, TabPane tabs) throws Exception {
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(tabs));
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            scene.getPreferences().setReducedMotion(reducedMotion);
            return scene;
        }, 393, 300);
        FxTestToolkit.waitForEvents();
    }

    private static Region indicator(TabPane tabs) {
        return (Region) tabs.lookup(".tab-header-area > .indicator");
    }

    private static Region header(TabPane tabs, int index) {
        return (Region) ((Parent) tabs.lookup(".headers-region")).getChildrenUnmodifiable().get(index);
    }

    // the bounds of the label text without the padding
    private static Bounds labelText(TabPane tabs, int index) {
        var label = (Region) header(tabs, index).lookup(".tab-label");
        var text = new BoundingBox(label.snappedLeftInset(), 0, label.getWidth() - label.snappedLeftInset() - label.snappedRightInset(), 0);
        var area = tabs.lookup(".tab-header-area");
        return area.sceneToLocal(label.localToScene(text));
    }

    private static Bounds inHeaderArea(TabPane tabs, Node node) {
        return tabs.lookup(".tab-header-area").sceneToLocal(Nodes.getSceneBounds(node));
    }

    // every tab has this width from the start of the header to the end, and the tab menu of the header is hidden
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

    // the default widths of the pane, so every tab is as wide as its label and padding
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
    // longer than the 100 ms after which the skin treats a finger as still
    private static final long STILL_NANOS = 150_000_000;
    // between two drags of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    // [ns] when the finger went down, on the touch clock of the system, which is not the clock of the skin
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // [px/s, drags of 8 ms, the tab it leaves selected] of swipes that end less than a tenth of the way to the second tab
    private static final double[][] RELEASES = {{45, 60, 0}, {120, 30, 1}};

}

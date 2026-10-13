package us.hebi.graalvm.mobile.controls;

import com.sun.glass.events.KeyEvent;
import com.sun.glass.events.TouchEvent;
import com.sun.glass.ui.View;
import com.sun.javafx.stage.WindowHelper;
import com.sun.javafx.tk.quantum.WindowStage;
import javafx.application.Application;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.IndexRange;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sun.glass.events.MouseEvent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A finger held past iOS's long press, with the calls that iOS's glass makes for it: a right press and a menu
 * request while the finger is down and no mouse release when it lifts. The controls act at the lift like after
 * a tap, where it lifts, a drag after the hold stays with the pressed control, as does the touch after it, and
 * the long presses of the text controls and of Android's tooltips keep working.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class TouchHoldTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void buttonFiresOnceAtTheLift() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        var scene = show(MobileOs.IOS, button);
        FxPlatform.runAndWait(() -> {
            var finger = new Finger(scene);
            finger.down(center(button));
            assertTrue(button.isArmed());
            finger.longPress();
            assertTrue(button.isArmed(), "armed while held");
            assertTrue(button.isPressed(), "pressed while held");
            assertEquals(0, fired.get(), "not before the lift");
            finger.lift();
            assertEquals(1, fired.get());
            assertFalse(button.isArmed());
            assertFalse(button.isPressed());
        });
    }

    @Test
    public void noRightClickAndNoContextMenu() throws Exception {
        var rightPresses = new AtomicInteger();
        var requests = new AtomicInteger();
        var button = button(new AtomicInteger());
        var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("Item")));
        var scene = show(MobileOs.IOS, button);
        FxPlatform.runAndWait(() -> {
            button.setContextMenu(menu);
            scene.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (event.getButton() != MouseButton.PRIMARY) {
                    rightPresses.incrementAndGet();
                }
            });
            scene.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, event -> requests.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            finger.longPress();
            finger.lift();
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertEquals(0, rightPresses.get());
            assertEquals(0, requests.get());
            assertFalse(menu.isShowing());
        });
    }

    // the release is the pressed button's wherever the finger lifts, which then fires only on the button
    @Test
    public void firesWhereItLifts() throws Exception {
        var fired = new AtomicInteger();
        var releases = new AtomicInteger();
        var button = button(fired);
        var other = button(fired);
        var scene = show(MobileOs.IOS, button, other);
        FxPlatform.runAndWait(() -> {
            button.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> releases.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            finger.longPress();
            finger.move(center(other));
            assertFalse(button.isArmed(), "off the button");
            finger.lift();
            assertEquals(1, releases.get(), "released off the button");
            assertEquals(0, fired.get(), "neither button fires");
            assertFalse(button.isPressed());

            finger.down(center(button));
            finger.longPress();
            finger.move(center(other));
            finger.move(center(button));
            assertTrue(button.isArmed(), "back on the button");
            finger.lift();
            assertEquals(1, fired.get(), "lifted on the button");
        });
    }

    // the scene has no press-drag-release of its own for the touch after one that glass did not release
    @Test
    public void nextTouchStaysWithItsButton() throws Exception {
        var fired = new AtomicInteger();
        var otherFired = new AtomicInteger();
        var otherReleases = new AtomicInteger();
        var button = button(fired);
        var other = button(otherFired);
        var scene = show(MobileOs.IOS, button, other);
        FxPlatform.runAndWait(() -> {
            other.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> otherReleases.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            finger.longPress();
            finger.lift();
            assertEquals(1, fired.get());

            finger.down(center(button));
            finger.move(center(other));
            finger.lift();
            assertEquals(1, fired.get(), "lifted off the button");
            assertEquals(0, otherReleases.get(), "the release is the pressed button's");
            assertFalse(button.isPressed());
            assertFalse(button.isArmed());

            finger.down(center(other));
            finger.lift();
            assertEquals(1, otherFired.get(), "a tap after them");
        });
    }

    // without a long press the scene's targets stand, e.g. after a press whose release went to another window
    @Test
    public void leavesOtherTouchesAlone() throws Exception {
        var drags = new AtomicInteger();
        var releases = new AtomicInteger();
        var otherDrags = new AtomicInteger();
        var otherReleases = new AtomicInteger();
        var button = button(new AtomicInteger());
        var other = button(new AtomicInteger());
        var scene = show(MobileOs.IOS, button, other);
        FxPlatform.runAndWait(() -> {
            // a tap first, the stage is the one of the test before, which may have ended in a hold
            var finger = new Finger(scene);
            finger.down(center(other));
            finger.lift();
            button.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> drags.incrementAndGet());
            button.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> releases.incrementAndGet());
            other.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> otherDrags.incrementAndGet());
            other.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> otherReleases.incrementAndGet());
            fire(button, MouseEvent.MOUSE_PRESSED);
            fire(other, MouseEvent.MOUSE_DRAGGED);
            fire(other, MouseEvent.MOUSE_RELEASED);
            assertEquals(1, otherDrags.get());
            assertEquals(1, otherReleases.get());
            assertEquals(0, drags.get());
            assertEquals(0, releases.get());
        });
    }

    // the scene stays without its press-drag-release over a second hold, until the tap's release from glass
    @Test
    public void twoHoldsThenATap() throws Exception {
        var fired = new AtomicInteger();
        var otherFired = new AtomicInteger();
        var otherDrags = new AtomicInteger();
        var button = button(fired);
        var other = button(otherFired);
        var scene = show(MobileOs.IOS, button, other);
        FxPlatform.runAndWait(() -> {
            other.addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> otherDrags.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            finger.longPress();
            finger.lift();
            assertEquals(1, fired.get());

            finger.down(center(other));
            finger.longPress();
            finger.move(center(button));
            assertEquals(1, otherDrags.get(), "the second hold's drag stays with its button");
            finger.move(center(other));
            finger.lift();
            assertEquals(1, otherFired.get());
            assertFalse(other.isPressed());

            finger.down(center(button));
            finger.lift();
            assertEquals(2, fired.get(), "the tap");
            assertFalse(button.isArmed());
            assertFalse(button.isPressed());

            // glass released, so the scene's targets stand again
            fire(button, MouseEvent.MOUSE_PRESSED);
            fire(other, MouseEvent.MOUSE_DRAGGED);
            assertEquals(3, otherDrags.get(), "left alone after the tap");
        });
    }

    @Test
    public void toggleButtonAndChipToggleAtTheLift() throws Exception {
        var toggle = FxPlatform.runAndWait(() -> new ToggleButton("Toggle"));
        var chip = FxPlatform.runAndWait(() -> new Chip("Chip"));
        var scene = show(MobileOs.IOS, toggle, chip);
        FxPlatform.runAndWait(() -> {
            var finger = new Finger(scene);
            for (ToggleButton control : List.of(toggle, chip)) {
                String what = control.getText();
                finger.down(center(control));
                finger.longPress();
                assertFalse(control.isSelected(), what + " not before the lift");
                finger.lift();
                assertTrue(control.isSelected(), what);
                assertFalse(control.isArmed(), what);
                assertFalse(control.isPressed(), what);
            }
        });
    }

    @Test
    public void switchTogglesAtTheLift() throws Exception {
        var control = FxPlatform.runAndWait(Switch::new);
        var scene = show(MobileOs.IOS, control);
        FxPlatform.runAndWait(() -> {
            var finger = new Finger(scene);
            finger.down(center(control));
            finger.longPress();
            assertTrue(control.isArmed(), "the knob stays stretched");
            finger.lift();
            assertTrue(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    // the finger leaves the switch on its way, as a finger does
    @Test
    public void switchKnobDragAfterTheHoldCommits() throws Exception {
        var control = FxPlatform.runAndWait(Switch::new);
        var scene = show(MobileOs.IOS, control);
        FxPlatform.runAndWait(() -> {
            var thumb = control.lookup(".thumb");
            Point2D start = center(thumb);
            var finger = new Finger(scene);
            finger.down(start);
            finger.longPress();
            finger.move(start.add(10, 0));
            double near = thumb.getTranslateX();
            assertTrue(near > 0, "the knob follows");
            finger.move(start.add(60, 50));
            assertTrue(thumb.getTranslateX() > near, "also off the switch");
            assertFalse(control.isSelected(), "not before the lift");
            finger.lift();
            assertTrue(control.isSelected());
            assertFalse(control.isArmed());
        });
    }

    @Test
    public void segmentSelectsAtTheLift() throws Exception {
        var control = FxPlatform.runAndWait(() -> new SegmentedControl("One", "Two", "Three"));
        var scene = show(MobileOs.IOS, control);
        FxPlatform.runAndWait(() -> {
            control.select(0);
            var segments = control.getSegments();
            var finger = new Finger(scene);
            finger.down(center(segments.get(1)));
            finger.longPress();
            assertEquals(0, control.getSelectedIndex(), "not before the lift");
            finger.lift();
            assertEquals(1, control.getSelectedIndex());
            assertFalse(segments.get(1).isArmed());

            // held on the selected segment, then dragged to the last one and below the control
            finger.down(center(segments.get(1)));
            finger.longPress();
            finger.move(center(segments.get(1)).add(20, 0));
            finger.move(center(segments.get(2)).add(0, 60));
            assertEquals(segments.get(2).getLayoutX(), control.lookup(".indicator").getLayoutX(), 0.5, "the indicator follows");
            assertEquals(1, control.getSelectedIndex(), "not before the lift");
            finger.lift();
            assertEquals(2, control.getSelectedIndex());

            // held on a segment that is not selected, then dragged to the next one
            finger.down(center(segments.get(0)));
            finger.longPress();
            finger.move(center(segments.get(0)).add(20, 0));
            finger.move(center(segments.get(1)).add(0, 60));
            assertEquals(2, control.getSelectedIndex(), "not before the lift");
            assertEquals(segments.get(2).getLayoutX(), control.lookup(".indicator").getLayoutX(), 0.5, "the indicator waits");
            assertTrue(segments.get(1).isArmed(), "under the finger");
            finger.lift();
            assertEquals(1, control.getSelectedIndex(), "from another segment");
            assertFalse(segments.get(0).isArmed());
            assertFalse(segments.get(1).isArmed());

            // the same without the hold
            finger.down(center(segments.get(2)));
            finger.move(center(segments.get(2)).add(-20, 0));
            finger.move(center(segments.get(0)));
            finger.lift();
            assertEquals(0, control.getSelectedIndex(), "from another segment at once");
        });
    }

    // The phone's sequence in a page that scrolls: the knob dragged across, then the finger leaves the switch
    // upward by more than it went sideways, which the page's scroller takes for a scroll
    @Test
    public void switchKnobDragInAScrollingPageCommits() throws Exception {
        for (boolean held : new boolean[]{false, true}) {
            String what = held ? "held" : "at once";
            var control = FxPlatform.runAndWait(() -> {
                var on = new Switch();
                on.setSelected(true);
                return on;
            });
            var scene = showScrolling(control);
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) scene.getRoot();
                var thumb = control.lookup(".thumb");
                Point2D on = center(thumb);
                var finger = new Finger(scene);
                finger.down(on);
                if (held) {
                    finger.longPress();
                }
                finger.move(on.add(-30, 0));
                assertEquals(0, thumb.getTranslateX(), what + " the knob follows to the off side");
                finger.move(on.add(-30, -38));
                finger.move(on.add(-30, -60));
                assertTrue(control.isArmed(), what + " still the switch's");
                assertEquals(0, Scrolling.getOffset(scroll), what + " the page stays");
                assertTrue(control.isSelected(), what + " not before the lift");
                finger.lift();
                assertFalse(control.isSelected(), what);
                assertFalse(control.isArmed(), what);
                assertEquals(0, thumb.getTranslateX(), what + " the knob where the track is");

                // and back by a short drag that leaves the same way
                Point2D off = center(thumb);
                finger.down(off);
                finger.move(off.add(30, 0));
                finger.move(off.add(30, -38));
                finger.lift();
                assertTrue(control.isSelected(), what + " back on");
                assertTrue(thumb.getTranslateX() > 0, what + " the knob where the track is");
            });
        }
    }

    // a scroll that starts on the switch is the page's
    @Test
    public void scrollFromASwitchLeavesIt() throws Exception {
        var control = FxPlatform.runAndWait(Switch::new);
        var scene = showScrolling(control);
        FxPlatform.runAndWait(() -> {
            var scroll = (ScrollPane) scene.getRoot();
            // stands still, so the finger did not rest on the switch
            Scrolling.install(scroll).nanoTime = () -> 0;
            var thumb = control.lookup(".thumb");
            Point2D start = center(thumb);
            var finger = new Finger(scene);
            finger.down(start);
            finger.move(start.add(0, -40));
            finger.move(start.add(0, -80));
            assertTrue(Scrolling.getOffset(scroll) > 0, "the page scrolls");
            assertFalse(control.isArmed(), "the switch lets go");
            finger.lift();
            assertFalse(control.isSelected());
            assertEquals(0, thumb.getTranslateX());
        });
    }

    // UIScrollView leaves a finger that rested 0.10 s on a control to it, by the scroller's clock, which is the test's
    @Test
    public void restedButtonInAScrollingPageKeepsTheTouch() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        var scene = showScrolling(button);
        FxPlatform.runAndWait(() -> {
            var scroll = (ScrollPane) scene.getRoot();
            long[] nanos = {0};
            Scrolling.install(scroll).nanoTime = () -> nanos[0];
            Point2D start = center(button);
            var finger = new Finger(scene);
            finger.down(start);
            nanos[0] += 120_000_000;
            finger.move(start.add(0, -40));
            finger.move(start.add(0, -80));
            assertEquals(0, Scrolling.getOffset(scroll), "the page stays");
            assertTrue(button.isPressed(), "still the button's");
            assertFalse(button.isArmed(), "off the button, as a stock button");
            finger.move(start);
            assertTrue(button.isArmed(), "back on it");
            finger.lift();
            assertEquals(1, fired.get(), "at the lift");

            // a finger that moves on sooner scrolls the page
            finger.down(start);
            nanos[0] += 50_000_000;
            finger.move(start.add(0, -40));
            finger.move(start.add(0, -80));
            assertTrue(Scrolling.getOffset(scroll) > 0, "the page scrolls");
            assertFalse(button.isArmed(), "the button lets go");
            finger.lift();
            assertEquals(1, fired.get(), "no action after a scroll");
        });
    }

    // A stock button that is still pressed arms again when the finger comes back over it. Steps of nearly half
    // the control: the finger is on it when the scroll starts, off it at the next step until the content has
    // followed, and on it again at the lift. Past the top the content stays behind and the finger comes back to it.
    @Test
    public void scrollFromAButtonFiresNothing() throws Exception {
        // the rubber band and the stretch need motion
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.ON));
        try {
            scrollFromAButton();
        } finally {
            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        }
    }

    private void scrollFromAButton() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var fired = new AtomicInteger();
            List<ButtonBase> controls = FxPlatform.runAndWait(() -> {
                var grouped = new ToggleButton("Grouped");
                grouped.setToggleGroup(new ToggleGroup());
                List<ButtonBase> all = List.of(new Button("Button"), new ToggleButton("Toggle"), new RadioButton("Radio"),
                        grouped, new CheckBox("Check"));
                all.forEach(control -> control.setOnAction(event -> fired.incrementAndGet()));
                return all;
            });
            var scene = showScrolling(platform, controls.toArray(Node[]::new));
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) scene.getRoot();
                // stands still, so the finger did not rest on the control
                Scrolling.install(scroll).nanoTime = () -> 0;
                var finger = new Finger(scene);
                for (ButtonBase control : controls) {
                    String what = platform + " " + control.getText();
                    scroll.setVvalue(0);
                    scroll.layout();
                    Point2D start = center(control);
                    double step = Math.floor(control.getHeight() / 2) - 2;
                    assertTrue(step > Gestures.TOUCH_SLOP, what + " is tall enough for the steps");
                    finger.down(start);
                    assertTrue(control.isArmed(), what + " armed by the press");
                    finger.move(start.add(0, -step));
                    assertFalse(control.isArmed(), what + " lets go as the page takes the touch");
                    finger.move(start.add(0, -2 * step));
                    assertEquals(step, Scrolling.getOffset(scroll), 0.5, what + " the page scrolls");
                    finger.move(start.add(0, -2 * step));
                    assertFalse(control.isArmed(), what + " back under the finger");
                    finger.lift();
                    assertEquals(0, fired.get(), what + " no action after a scroll");
                    assertFalse(control.isArmed(), what);
                    assertFalse(control.isPressed(), what);

                    finger.down(center(control));
                    finger.lift();
                    assertEquals(1, fired.getAndSet(0), what + " a tap after it");
                    assertFalse(control.isArmed(), what);
                    assertFalse(control.isPressed(), what);

                    scroll.setVvalue(0);
                    scroll.layout();
                    Point2D top = center(control);
                    finger.down(top);
                    finger.move(top.add(0, 10));
                    assertFalse(control.isArmed(), what + " lets go at the top too");
                    finger.move(top.add(0, 70));
                    assertEquals(0, Scrolling.getOffset(scroll), what + " the page is at its top");
                    finger.move(top.add(0, 10));
                    assertFalse(control.isArmed(), what + " back from past the top");
                    finger.lift();
                    assertEquals(0, fired.get(), what + " no action after a pull past the top");
                    assertFalse(control.isArmed(), what);
                    assertFalse(control.isPressed(), what);
                }
            });
        }
    }

    // the segments are stock toggle buttons: a finger that moved on 50 ms after the press, sooner than UIScrollView
    // leaves it to the control, scrolls the page and is back over the segment at the lift
    @Test
    public void scrollFromASegmentSelectsNothing() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var control = FxPlatform.runAndWait(() -> new SegmentedControl("Day", "Week", "Month"));
            var scene = showScrolling(platform, control);
            FxPlatform.runAndWait(() -> {
                var scroll = (ScrollPane) scene.getRoot();
                long[] nanos = {0};
                Scrolling.install(scroll).nanoTime = () -> nanos[0];
                control.select(1);
                var segments = control.getSegments();
                var day = segments.get(0);
                Point2D start = center(day);
                double step = Math.floor(day.getHeight() / 2) - 2;
                assertTrue(step > Gestures.TOUCH_SLOP, platform + " is tall enough for the steps");
                var finger = new Finger(scene);
                finger.down(start);
                assertTrue(day.isArmed(), platform + " armed by the press");
                nanos[0] += 50_000_000;
                finger.move(start.add(0, -step));
                finger.move(start.add(0, -2 * step));
                assertEquals(step, Scrolling.getOffset(scroll), 0.5, platform + " the page scrolls");
                finger.move(start.add(0, -2 * step));
                assertTrue(segments.stream().noneMatch(ToggleButton::isArmed), platform + " back under the finger");
                // at rest by the lift, a fling would take the tap after it
                nanos[0] += 500_000_000;
                finger.lift();
                assertEquals(1, control.getSelectedIndex(), platform + " no selection after a scroll");
                assertTrue(segments.stream().noneMatch(ToggleButton::isArmed), platform.name());
                assertFalse(day.isPressed(), platform.name());

                finger.down(center(day));
                finger.lift();
                assertEquals(0, control.getSelectedIndex(), platform + " a tap after it");
            });
        }
    }

    // the library's own tap, and its long press, which comes before glass's and is no tap
    @Test
    public void gesturesTapAtTheLift() throws Exception {
        var taps = new AtomicInteger();
        var longPresses = new AtomicInteger();
        var row = FxPlatform.runAndWait(() -> Gestures.buttonLabel("Row"));
        var held = FxPlatform.runAndWait(() -> Gestures.buttonLabel("Held"));
        var scene = show(MobileOs.IOS, row, held);
        var finger = FxPlatform.runAndWait(() -> new Finger(scene));
        FxPlatform.runAndWait(() -> {
            Gestures.install(row).onTap(taps::incrementAndGet);
            Gestures.install(held).onTap(taps::incrementAndGet).onLongPress(longPresses::incrementAndGet);
            finger.down(center(row));
            finger.longPress();
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "active while held");
            finger.lift();
            assertEquals(1, taps.get());
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE));
            finger.down(center(held));
        });
        FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> longPresses.get() > 0);
        FxPlatform.runAndWait(() -> {
            finger.longPress();
            finger.lift();
            assertEquals(1, taps.get(), "a long press is no tap");
            assertEquals(1, longPresses.get());
        });
    }

    // StepperSkin's hold starts over on a press and stops only on a release, on the skin's clock, which is the test's
    @Test
    public void stepperRepeatsUntilTheLift() throws Exception {
        var spinner = FxPlatform.runAndWait(() -> new Spinner<Integer>(0, 1_000_000, 0));
        var scene = show(MobileOs.IOS, spinner);
        var finger = FxPlatform.runAndWait(() -> new Finger(scene));
        var increment = FxPlatform.runAndWait(() -> spinner.lookup(".increment-arrow-button"));
        FxPlatform.runAndWait(() -> {
            var skin = (StepperSkin<?>) spinner.getSkin();
            long[] nanos = {0};
            skin.nanoTime = () -> nanos[0];
            finger.down(center(increment));
            assertEquals(0, spinner.getValue(), "UIStepper has no step at the press");
            nanos[0] = (long) (Motion.STEPPER_HOLD.toMillis() * 1E6);
            skin.held();
            assertEquals(1, spinner.getValue(), "held");
            finger.longPress();
            assertEquals(1, spinner.getValue(), "no step of the long press's own");
            assertTrue(increment.isPressed(), "pressed while held");
            nanos[0] += (long) (Motion.STEPPER_REPEAT.toMillis() * 1E6);
            skin.held();
            assertEquals(2, spinner.getValue(), "on at its pace, the long press did not start it over");
            finger.lift();
            assertFalse(increment.isPressed());
            assertEquals(2, spinner.getValue(), "no step for the lift after a hold");
            nanos[0] += (long) (10 * Motion.STEPPER_REPEAT.toMillis() * 1E6);
            skin.held();
            assertEquals(2, spinner.getValue(), "stopped at the lift");
        });
    }

    // the release that glass leaves out after its long press is the tap's, which UIStepper steps on
    @Test
    public void stepperStepsAtTheLiftOfAHeldTap() throws Exception {
        var spinner = FxPlatform.runAndWait(() -> new Spinner<Integer>(0, 10, 3));
        var scene = show(MobileOs.IOS, spinner);
        var finger = FxPlatform.runAndWait(() -> new Finger(scene));
        var increment = FxPlatform.runAndWait(() -> spinner.lookup(".increment-arrow-button"));
        FxPlatform.runAndWait(() -> {
            // stands still, so the hold has not come to its first step
            ((StepperSkin<?>) spinner.getSkin()).nanoTime = () -> 0;
            finger.down(center(increment));
            finger.longPress();
            assertEquals(3, spinner.getValue());
            finger.lift();
            assertEquals(4, spinner.getValue());
        });
    }

    // TextTouch's own long press comes first, its menu comes up at the lift and takes the click that follows
    @Test
    public void textLongPressKeepsItsMenu() throws Exception {
        var clicks = new AtomicInteger();
        var longPresses = new AtomicInteger();
        var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
        var button = button(new AtomicInteger());
        var scene = show(MobileOs.IOS, field, button);
        var finger = FxPlatform.runAndWait(() -> new Finger(scene));
        FxPlatform.runAndWait(() -> {
            scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> clicks.incrementAndGet());
            // which its long press makes the scrollers around it let go with
            field.addEventHandler(Gestures.CANCELED, event -> longPresses.incrementAndGet());
            finger.down(center(field));
        });
        FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> longPresses.get() > 0);
        FxPlatform.runAndWait(() -> {
            finger.longPress();
            finger.lift();
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(isTextMenuShowing(), "the edit menu at the lift");
            assertEquals(0, clicks.get(), "the long press is no tap");
            finger.down(center(button));
            finger.lift();
            assertEquals(1, clicks.get(), "the next tap's click");
        });
    }

    // a finger that rests on a selection handle before it drags, and leaves the field on its way
    @Test
    public void selectionHandleDragsAfterTheHold() throws Exception {
        var field = FxPlatform.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = show(MobileOs.IOS, field);
        FxPlatform.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(4, 8);
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            Point2D grab = center(field.lookup(".text-handle.end").lookup(".target"));
            var finger = new Finger(scene);
            finger.down(grab);
            finger.longPress();
            finger.move(grab.add(200, 70));
            assertEquals(new IndexRange(4, 12), field.getSelection(), "the end follows below the field");
            finger.lift();
            assertEquals(new IndexRange(4, 12), field.getSelection());
        });
        FxPlatform.waitForEvents();
        assertTrue(FxPlatform.runAndWait(TouchHoldTest::isTextMenuShowing), "the edit menu at the lift");
    }

    // an iPhone that shows the Android theme
    @Test
    public void tooltipStaysThroughTheLongPress() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        FxPlatform.runAndWait(() -> button.setTooltip(new Tooltip("A tooltip")));
        var scene = show(MobileOs.ANDROID, button);
        var finger = FxPlatform.runAndWait(() -> new Finger(scene));
        FxPlatform.runAndWait(() -> finger.down(center(button)));
        FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> button.getTooltip().isShowing()));
        FxPlatform.runAndWait(() -> {
            finger.longPress();
            assertTrue(button.getTooltip().isShowing(), "through glass's long press");
            finger.lift();
            assertEquals(0, fired.get(), "the long press does not fire");
            assertTrue(button.getTooltip().isShowing(), "until a while after the release");
        });
        FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !button.getTooltip().isShowing()));
    }

    private static Button button(AtomicInteger fired) {
        return FxPlatform.runAndWait(() -> {
            var button = new Button("Button");
            button.setOnAction(event -> fired.incrementAndGet());
            return button;
        });
    }

    // synthesized, as JavaFX makes them from touch, in the node's middle and straight to it, past the scene's picking
    private static void fire(Node target, EventType<MouseEvent> type) {
        Point2D at = center(target);
        Event.fireEvent(target, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static boolean isTextMenuShowing() {
        return Window.getWindows().stream().anyMatch(window -> window instanceof Popup popup && popup.isShowing()
                && !popup.getContent().isEmpty() && popup.getContent().get(0).getStyleClass().contains("text-menu"));
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    private static Scene show(MobileOs platform, Node... nodes) throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
        var root = FxPlatform.runAndWait(() -> {
            var box = new VBox(24, nodes);
            box.setPadding(new Insets(100, 40, 40, 40));
            return box;
        });
        var scene = FxPlatform.showScene(() -> new Scene(root), 393, 500);
        FxPlatform.waitForEvents();
        return scene;
    }

    // in a page taller than the window, which the theme's scroller moves, as the sampler's pages
    private static Scene showScrolling(Node... nodes) throws Exception {
        return showScrolling(MobileOs.IOS, nodes);
    }

    private static Scene showScrolling(MobileOs platform, Node... nodes) throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
        var page = FxPlatform.runAndWait(() -> {
            var box = new VBox(24, nodes);
            box.setPadding(new Insets(100, 40, 40, 40));
            box.setMinHeight(2000);
            var scroll = new ScrollPane(box);
            scroll.setFitToWidth(true);
            return scroll;
        });
        var scene = FxPlatform.showScene(() -> new Scene(page), 393, 500);
        FxPlatform.waitForEvents();
        return scene;
    }

    /**
     * One finger as iOS's glass reports it to the toolkit (GlassViewDelegate.m): the touch, and the mouse that
     * follows it with a left button. The long press recognizer adds a right press with a menu request after
     * 0.5 s on a finger that stayed within 10 pt, and takes the mouse off the touch when it ends, so that the
     * lift sends no release and no exit.
     */
    static final class Finger {

        Finger(Scene scene) {
            this.scene = scene;
            view = ((WindowStage) WindowHelper.getPeer(scene.getWindow())).getPlatformWindow().getView();
        }

        // touchesBegan
        void down(Point2D to) {
            at = to;
            longPressed = false;
            touch(TouchEvent.TOUCH_PRESSED);
            mouse(ENTER, BUTTON_NONE);
            mouse(DOWN, BUTTON_LEFT);
        }

        // handleLongPressGesture
        void longPress() {
            mouse(ENTER, BUTTON_NONE);
            mouse(DOWN, BUTTON_RIGHT);
            longPressed = true;
        }

        // touchesMoved
        void move(Point2D to) {
            at = to;
            touch(TouchEvent.TOUCH_MOVED);
            mouse(DRAG, BUTTON_LEFT);
        }

        // touchesEnded
        void lift() {
            touch(TouchEvent.TOUCH_RELEASED);
            if (!longPressed) {
                mouse(UP, BUTTON_LEFT);
                mouse(EXIT, BUTTON_NONE);
            }
        }

        private void touch(int state) {
            view.notifyBeginTouchEvent(0, true, 1);
            view.notifyNextTouchEvent(state, TOUCH_ID, x(), y(), screenX(), screenY());
            view.notifyEndTouchEvent();
        }

        // sendJavaMouseEvent
        private void mouse(int type, int button) {
            int modifiers = type == UP ? 0
                    : button == BUTTON_LEFT ? KeyEvent.MODIFIER_BUTTON_PRIMARY
                    : button == BUTTON_RIGHT ? KeyEvent.MODIFIER_BUTTON_SECONDARY : 0;
            boolean popupTrigger = type == DOWN && button == BUTTON_RIGHT;
            view.getEventHandler().handleMouseEvent(view, System.nanoTime(), type, button, x(), y(), screenX(), screenY(),
                    modifiers, popupTrigger, true);
            if (popupTrigger) {
                view.getEventHandler().handleMenuEvent(view, x(), y(), screenX(), screenY(), false);
            }
        }

        private int x() {
            return (int) at.getX();
        }

        private int y() {
            return (int) at.getY();
        }

        private int screenX() {
            return (int) (scene.getWindow().getX() + scene.getX() + at.getX());
        }

        private int screenY() {
            return (int) (scene.getWindow().getY() + scene.getY() + at.getY());
        }

        private final Scene scene;
        private final View view;
        // [scene px]
        private Point2D at;
        private boolean longPressed;

        private static final long TOUCH_ID = 1;

    }

}

package us.hebi.mobilefx.controls;

import com.sun.glass.events.KeyEvent;
import com.sun.glass.events.TouchEvent;
import com.sun.glass.ui.View;
import com.sun.javafx.stage.WindowHelper;
import com.sun.javafx.tk.quantum.WindowStage;
import javafx.application.ColorScheme;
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
import javafx.scene.control.Hyperlink;
import javafx.scene.control.IndexRange;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.stage.Popup;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sun.glass.events.MouseEvent.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A finger held past the long press of iOS, with the same calls that glass makes there: a right press and a menu
 * request while the finger is down, and no mouse release when it lifts. The controls still act at the lift like after a
 * tap. A drag after the hold and the touch after it stay with the pressed control. The long presses of the text
 * controls and of the Android tooltips keep working.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
@Tag("theme-install")
public class LongPressRepairTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterEach
    public void hidePopups() {
        FxTestToolkit.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void buttonFiresOnceAtTheLift() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        var scene = show(MobileOs.IOS, button);
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void touchTakenByTheSystemCancelsThePress() throws Exception {
        var fired = new AtomicInteger();
        var canceled = new AtomicInteger();
        var button = button(fired);
        var scene = show(MobileOs.IOS, button);
        FxTestToolkit.runAndWait(() -> {
            button.addEventHandler(Gestures.CANCELED, event -> canceled.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            liftWithSamples(finger, true);
            assertEquals(1, canceled.get());
            assertEquals(0, fired.get());
            assertFalse(button.isArmed());
            assertFalse(button.isPressed());
        });
    }

    @FxTest
    public void touchLiftedWithSamplesFires() throws Exception {
        var fired = new AtomicInteger();
        var canceled = new AtomicInteger();
        var button = button(fired);
        var scene = show(MobileOs.IOS, button);
        FxTestToolkit.runAndWait(() -> {
            button.addEventHandler(Gestures.CANCELED, event -> canceled.incrementAndGet());
            var finger = new Finger(scene);
            finger.down(center(button));
            liftWithSamples(finger, false);
            assertEquals(0, canceled.get());
            assertEquals(1, fired.get());
        });
    }

    // natively a canceled touch is never a tap
    @FxTest
    public void touchTakenByTheSystemDoesNotClick() throws Exception {
        var clicks = new AtomicInteger();
        var node = FxTestToolkit.runAndWait(() -> {
            var region = new Region();
            region.setMinSize(100, 100);
            region.setOnMouseClicked(event -> clicks.incrementAndGet());
            return region;
        });
        var scene = show(MobileOs.IOS, node);
        FxTestToolkit.runAndWait(() -> {
            var finger = new Finger(scene);
            finger.down(center(node));
            liftWithSamples(finger, true);
            assertEquals(0, clicks.get(), "canceled");
            finger.down(center(node));
            liftWithSamples(finger, false);
            assertEquals(1, clicks.get(), "a tap after it");
        });
    }

    @FxTest
    public void noRightClickAndNoContextMenu() throws Exception {
        var rightPresses = new AtomicInteger();
        var requests = new AtomicInteger();
        var button = button(new AtomicInteger());
        var menu = FxTestToolkit.runAndWait(() -> new ContextMenu(new MenuItem("Item")));
        var scene = show(MobileOs.IOS, button);
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(0, rightPresses.get());
            assertEquals(0, requests.get());
            assertFalse(menu.isShowing());
        });
    }

    // The pressed button gets the release wherever the finger lifts. It only fires on the button or close to it, and
    // the other button is outside the band of UIControl.
    @FxTest
    public void firesWhereItLifts() throws Exception {
        var fired = new AtomicInteger();
        var releases = new AtomicInteger();
        var button = button(fired);
        var other = button(fired);
        var scene = show(MobileOs.IOS, button, gap(), other);
        FxTestToolkit.runAndWait(() -> {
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

    // the scene has no press-drag-release gesture for the next touch if glass did not release the one before
    @FxTest
    public void nextTouchStaysWithItsButton() throws Exception {
        var fired = new AtomicInteger();
        var otherFired = new AtomicInteger();
        var otherReleases = new AtomicInteger();
        var button = button(fired);
        var other = button(otherFired);
        var scene = show(MobileOs.IOS, button, gap(), other);
        FxTestToolkit.runAndWait(() -> {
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

    // without a long press the scene keeps the targets, e.g. after a press whose release went to another window
    @FxTest
    public void leavesOtherTouchesAlone() throws Exception {
        var drags = new AtomicInteger();
        var releases = new AtomicInteger();
        var otherDrags = new AtomicInteger();
        var otherReleases = new AtomicInteger();
        var button = button(new AtomicInteger());
        var other = button(new AtomicInteger());
        var scene = show(MobileOs.IOS, button, other);
        FxTestToolkit.runAndWait(() -> {
            // a tap first, because the stage is the one of the previous test, which may have ended in a hold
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

    // the scene has no press-drag-release gesture during a second hold either, until glass sends the release of a tap
    @FxTest
    public void twoHoldsThenATap() throws Exception {
        var fired = new AtomicInteger();
        var otherFired = new AtomicInteger();
        var otherDrags = new AtomicInteger();
        var button = button(fired);
        var other = button(otherFired);
        var scene = show(MobileOs.IOS, button, other);
        FxTestToolkit.runAndWait(() -> {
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

            // glass sent a release, so the scene keeps the targets again
            fire(button, MouseEvent.MOUSE_PRESSED);
            fire(other, MouseEvent.MOUSE_DRAGGED);
            assertEquals(3, otherDrags.get(), "left alone after the tap");
        });
    }

    @FxTest
    public void toggleButtonAndChipToggleAtTheLift() throws Exception {
        var toggle = FxTestToolkit.runAndWait(() -> new ToggleButton("Toggle"));
        var chip = FxTestToolkit.runAndWait(() -> new FilterChip("Chip"));
        var scene = show(MobileOs.IOS, toggle, chip);
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void switchTogglesAtTheLift() throws Exception {
        var control = FxTestToolkit.runAndWait(Switch::new);
        var scene = show(MobileOs.IOS, control);
        FxTestToolkit.runAndWait(() -> {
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
    @FxTest
    public void switchKnobDragAfterTheHoldCommits() throws Exception {
        var control = FxTestToolkit.runAndWait(Switch::new);
        var scene = show(MobileOs.IOS, control);
        FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void segmentSelectsAtTheLift() throws Exception {
        var control = FxTestToolkit.runAndWait(() -> new SegmentedControl("One", "Two", "Three"));
        var scene = show(MobileOs.IOS, control);
        FxTestToolkit.runAndWait(() -> {
            control.setSelectedIndex(0);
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

    // The same sequence as on a phone, in a page that scrolls. The finger drags the knob across and then leaves the
    // switch upward, further than it moved sideways. The scroller of the page would take that for a scroll.
    @Test
    public void switchKnobDragInAScrollingPageCommits() throws Exception {
        for (boolean held : new boolean[]{false, true}) {
            String what = held ? "held" : "at once";
            var control = FxTestToolkit.runAndWait(() -> {
                var on = new Switch();
                on.setSelected(true);
                return on;
            });
            var scene = showScrolling(control);
            FxTestToolkit.runAndWait(() -> {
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
                assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page stays");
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

    // a scroll that starts on the switch belongs to the page
    @Test
    public void scrollFromASwitchLeavesIt() throws Exception {
        var control = FxTestToolkit.runAndWait(Switch::new);
        var scene = showScrolling(control);
        FxTestToolkit.runAndWait(() -> {
            var scroll = (ScrollPane) scene.getRoot();
            // the clock stands still, so the finger did not rest on the switch
            FingerScroller.install(scroll).nanoTime = () -> 0;
            var thumb = control.lookup(".thumb");
            Point2D start = center(thumb);
            var finger = new Finger(scene);
            finger.down(start);
            finger.move(start.add(0, -40));
            finger.move(start.add(0, -80));
            assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "the page scrolls");
            assertFalse(control.isArmed(), "the switch lets go");
            finger.lift();
            assertFalse(control.isSelected());
            assertEquals(0, thumb.getTranslateX());
        });
    }

    // After a finger rested on a control for 0.10 s, UIScrollView leaves the touch to the control. The test sets the
    // clock of the scroller. The control then has the band of UIControl around it.
    @Test
    public void restedButtonInAScrollingPageKeepsTheTouch() throws Exception {
        var fired = new ArrayList<String>();
        var controls = stockButtons(fired);
        var scene = showScrolling(controls.toArray(Node[]::new));
        FxTestToolkit.runAndWait(() -> {
            var scroll = (ScrollPane) scene.getRoot();
            long[] nanos = {0};
            FingerScroller.install(scroll).nanoTime = () -> nanos[0];
            var finger = new Finger(scene);
            for (ButtonBase control : controls) {
                String what = control.getText();
                scroll.setVvalue(0);
                scroll.layout();
                Point2D start = center(control);
                finger.down(start);
                nanos[0] += 120_000_000;
                finger.move(below(control, 20));
                finger.move(below(control, 60));
                assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page stays");
                assertTrue(control.isPressed(), what + " still the control's");
                assertTrue(control.isArmed(), what + " shows its press 60 px below it");
                finger.move(below(control, 100));
                assertFalse(control.isArmed(), what + " lets go beyond the band");
                finger.lift();
                assertEquals(List.of(), fired, what + " no action at a lift beyond the band");
                assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page stays");

                finger.down(start);
                nanos[0] += 120_000_000;
                finger.move(below(control, 100));
                finger.move(below(control, 60));
                assertTrue(control.isArmed(), what + " back in the band");
                finger.lift();
                assertEquals(List.of(what), fired, what + " at the lift");
                assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page stays");
                fired.clear();

                // a finger that moves on sooner scrolls the page
                finger.down(start);
                nanos[0] += 50_000_000;
                finger.move(start.add(0, -40));
                finger.move(start.add(0, -80));
                assertTrue(Scrolling.getVerticalOffset(scroll) > 0, what + " the page scrolls");
                assertFalse(control.isArmed(), what + " lets go");
                // at rest by the lift, a fling would take the press after it
                nanos[0] += 500_000_000;
                finger.lift();
                assertEquals(List.of(), fired, what + " no action after a scroll");
            }
        });
    }

    // The band of UIControl. A button shows its press and acts while the finger is within about 70 pt of it, and the
    // button under the finger does not. This is tested right after the press and after the long press of glass, where
    // LongPressRepair sends the drags and the release.
    @FxTest
    public void buttonActsAtALiftInTheBand() throws Exception {
        for (boolean held : new boolean[]{false, true}) {
            var fired = new ArrayList<String>();
            var controls = stockButtons(fired);
            var scene = show(MobileOs.IOS, controls.toArray(Node[]::new));
            FxTestToolkit.runAndWait(() -> {
                var finger = new Finger(scene);
                for (ButtonBase control : controls) {
                    String what = control.getText() + (held ? " held" : " at once");
                    press(finger, control, held);
                    finger.move(below(control, 40));
                    assertTrue(control.isArmed(), what + " shows its press 40 px below it");
                    assertEquals(List.of(control), controls.stream().filter(ButtonBase::isArmed).toList(), what + " and no other");
                    finger.lift();
                    assertEquals(List.of(control.getText()), fired, what + " acts at a lift in the band");
                    assertFalse(control.isArmed(), what);
                    assertFalse(control.isPressed(), what);
                    fired.clear();

                    press(finger, control, held);
                    finger.move(below(control, 90));
                    assertFalse(control.isArmed(), what + " lets go 90 px below it");
                    assertTrue(control.isPressed(), what + " still the control's");
                    finger.lift();
                    assertEquals(List.of(), fired, what + " no action at a lift beyond the band");
                    assertFalse(control.isPressed(), what);

                    press(finger, control, held);
                    finger.move(below(control, 90));
                    finger.move(below(control, 40));
                    assertTrue(control.isArmed(), what + " back in the band");
                    finger.lift();
                    assertEquals(List.of(control.getText()), fired, what + " acts after it came back");
                    fired.clear();
                }

                // the band goes around the bounds
                var button = controls.get(0);
                var bounds = Nodes.getSceneBounds(button);
                String what = held ? "held" : "at once";
                press(finger, button, held);
                finger.move(new Point2D(bounds.getMaxX() + 40, bounds.getMinY() - 40));
                assertTrue(button.isArmed(), what + " beside and above it");
                finger.move(new Point2D(bounds.getMaxX() + 90, bounds.getCenterY()));
                assertFalse(button.isArmed(), what + " 90 px beside it");
                finger.lift();
                assertEquals(List.of(), fired, what);
            });
        }
    }

    // a touch that the scroller of the page took no longer belongs to the button, not even in the band around it
    @Test
    public void scrollFromAButtonLeavesTheBandOff() throws Exception {
        var fired = new ArrayList<String>();
        var controls = stockButtons(fired);
        var scene = showScrolling(controls.toArray(Node[]::new));
        FxTestToolkit.runAndWait(() -> {
            var scroll = (ScrollPane) scene.getRoot();
            // the clock stands still, so the finger did not rest on the control
            FingerScroller.install(scroll).nanoTime = () -> 0;
            var finger = new Finger(scene);
            for (ButtonBase control : controls) {
                String what = control.getText();
                // down at the top, where the page stays under the finger
                finger.down(center(control));
                finger.move(center(control).add(0, 10));
                assertFalse(control.isArmed(), what + " lets go as the page takes the touch");
                finger.move(below(control, 40));
                assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page is at its top");
                assertFalse(control.isArmed(), what + " 40 px below it");
                finger.lift();
                assertEquals(List.of(), fired, what + " no action after a scroll");
                assertFalse(control.isPressed(), what);

                finger.down(center(control));
                finger.lift();
                assertEquals(List.of(what), fired, what + " a tap after it");
                fired.clear();
            }
        });
    }

    // A row that swipes takes the touch like a scroller. A stock button in the row moves along under the finger, so on
    // iOS the finger stays in the band around the button wherever it goes.
    @FxTest
    public void swipeFromAButtonInARowFiresNothing() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var fired = new ArrayList<String>();
            var controls = stockButtons(fired);
            List<SwipeRow> rows = FxTestToolkit.runAndWait(() -> controls.stream().map(control -> {
                var row = new SwipeRow(new StackPane(control)).addAction(Icons.CLOSE, "Delete", () -> {
                }, ActionStyle.DESTRUCTIVE);
                // the clock stands still, so the finger did not rest on the control
                row.nanoTime = () -> 0;
                return row;
            }).toList());
            var scene = show(platform, rows.toArray(Node[]::new));
            FxTestToolkit.runAndWait(() -> {
                var finger = new Finger(scene);
                for (int i = 0; i < controls.size(); i++) {
                    var control = controls.get(i);
                    var row = rows.get(i);
                    String what = platform + " " + control.getText();
                    finger.down(center(control));
                    finger.lift();
                    assertEquals(List.of(control.getText()), fired, what + " a tap");
                    fired.clear();

                    Point2D start = center(control);
                    finger.down(start);
                    assertTrue(control.isArmed(), what + " armed by the press");
                    finger.move(start.add(-20, 0));
                    assertFalse(control.isArmed(), what + " lets go as the row takes the touch");
                    finger.move(start.add(-60, 0));
                    assertEquals(start.getX() - 60, center(control).getX(), 0.5, what + " moves along with the row");
                    finger.move(start.add(-60, 40));
                    assertFalse(control.isArmed(), what + " 40 px below it");
                    finger.move(start.add(-60, 0));
                    assertFalse(control.isArmed(), what + " back over it");
                    finger.lift();
                    assertEquals(List.of(), fired, what + " no action after a swipe");
                    assertFalse(control.isPressed(), what);
                    assertEquals(platform.isIos(), row.isOpen(), what + " the row is open, Material's went back");
                    row.reset();
                }
            });
        }
    }

    // Only the stock buttons have the band. The skins of a switch and a segmented control follow the finger, a
    // MenuButton has MenuTouch, and a text field only takes a tap.
    @FxTest
    public void bandLeavesTheOtherControlsAlone() throws Exception {
        var fired = new ArrayList<String>();
        var first = button(new AtomicInteger());
        var toggle = FxTestToolkit.runAndWait(Switch::new);
        var segmented = FxTestToolkit.runAndWait(() -> new SegmentedControl("Day", "Week", "Month"));
        var split = FxTestToolkit.runAndWait(() -> {
            var created = new SplitMenuButton(new MenuItem("Item"));
            created.setText("Split");
            created.setOnAction(event -> fired.add("Split"));
            return created;
        });
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var scene = show(MobileOs.IOS, first, toggle, segmented, split, field);
        FxTestToolkit.runAndWait(() -> {
            var finger = new Finger(scene);
            Point2D knob = center(toggle.lookup(".thumb"));
            finger.down(knob);
            finger.move(knob.add(30, 0));
            finger.move(knob.add(30, 150));
            assertTrue(toggle.isArmed(), "the knob stays with a finger far below the switch");
            finger.lift();
            assertTrue(toggle.isSelected(), "and commits there");
            finger.down(center(toggle));
            finger.move(below(toggle, 40));
            finger.lift();
            assertTrue(toggle.isSelected(), "a drag off the switch is no tap");

            segmented.setSelectedIndex(1);
            var day = segmented.getSegments().get(0);
            finger.down(center(day));
            finger.move(below(day, 40));
            assertTrue(segmented.getSegments().stream().noneMatch(ToggleButton::isArmed), "no segment armed below the control");
            finger.lift();
            assertEquals(1, segmented.getSelectedIndex(), "a drag down off a segment selects nothing");

            finger.down(center(split.lookup(".label")));
            finger.move(below(split, 40));
            assertFalse(split.isArmed(), "a split button lets go at its edge");
            finger.lift();
            assertEquals(List.of(), fired, "and does not act below it");
            assertFalse(split.isShowing());

            assertFalse(field.isFocused());
            finger.down(center(field));
            finger.move(below(field, 40));
            finger.lift();
            assertFalse(field.isFocused(), "a drag off a text field is no tap");
        });
    }

    // the close icon is a separate target, so the chip stays unarmed even though the scene keeps it pressed
    @FxTest
    public void inputChipCloseLeavesTheChipAlone() throws Exception {
        var closes = new AtomicInteger();
        var chip = FxTestToolkit.runAndWait(() -> new InputChip("Ada", closes::incrementAndGet));
        var scene = show(MobileOs.IOS, chip);
        FxTestToolkit.runAndWait(() -> {
            var finger = new Finger(scene);
            Point2D close = center(chip.lookup(".close"));
            finger.down(close);
            finger.move(close.add(2, 0));
            assertFalse(chip.isArmed(), "under the finger");
            finger.lift();
            assertEquals(1, closes.get());
            assertFalse(chip.isArmed(), "after the lift");
        });
    }

    // A lift that lets go of the press sets :released for the CSS pass, but a lift beyond the band or a state set by
    // code does not. The menu of a MenuButton takes the touch at the press, so the button gets :released when the menu
    // closes.
    @Test
    public void liftGivesTheReleaseFade() throws Exception {
        var controls = FxTestToolkit.runAndWait(() -> {
            var split = new SplitMenuButton(new MenuItem("Item"));
            split.setText("Split");
            return List.<ButtonBase>of(new Button("Button"), new ToggleButton("Toggle"), new Hyperlink("Link"), split);
        });
        var scene = show(MobileOs.IOS, controls.toArray(Node[]::new));
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        for (ButtonBase control : controls) {
            String what = control.getText();
            FxTestToolkit.runAndWait(() -> {
                finger.down(center(control instanceof SplitMenuButton ? control.lookup(".label") : control));
                assertFalse(isReleased(control), what + " while held");
                finger.lift();
                assertTrue(isReleased(control), what);
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !isReleased(control)));
        }

        var split = (SplitMenuButton) controls.get(3);
        var menu = FxTestToolkit.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("Item")));
        FxTestToolkit.runAndWait(() -> ((VBox) split.getParent()).getChildren().add(menu));
        FxTestToolkit.waitForEvents();
        for (MenuButton opener : List.of(menu, split)) {
            String what = opener.getText();
            FxTestToolkit.runAndWait(() -> {
                finger.down(center(opener instanceof SplitMenuButton ? opener.lookup(".arrow-button") : opener));
                finger.lift();
                assertTrue(opener.isShowing(), what);
                assertFalse(isReleased(opener), what + " while its menu shows");
                opener.hide();
                assertTrue(isReleased(opener), what + " once its menu goes");
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !isReleased(opener)));
        }

        var button = controls.get(0);
        var toggle = (ToggleButton) controls.get(1);
        FxTestToolkit.runAndWait(() -> {
            finger.down(center(button));
            finger.move(below(button, 90));
            finger.lift();
            assertFalse(isReleased(button), "a lift beyond the band");
            toggle.setSelected(true);
            toggle.setSelected(false);
            button.setDisable(true);
            button.setDisable(false);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> controls.forEach(control -> assertFalse(isReleased(control), control.getText() + " set by code")));
    }

    // a style that the action sets shows at once without a fade, like the configuration of a UIButton, e.g. a stop
    // button that resets
    @FxTest
    public void styleSetAtTheLiftChangesAtOnce() throws Exception {
        MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL);
        try {
            var button = new Button("Stop");
            button.getStyleClass().add(Styles.DESTRUCTIVE);
            button.setOnAction(event -> {
                button.getStyleClass().remove(Styles.DESTRUCTIVE);
                button.getStyleClass().add(Styles.SUCCESS);
            });
            var dark = new StackPane(button);
            dark.getStyleClass().add(Styles.DARK_SCHEME);
            var scene = show(MobileOs.IOS, dark);
            var finger = new Finger(scene);
            finger.down(center(button));
            FxTestToolkit.waitForEvents();
            var pressed = fill(button);
            finger.lift();
            var fills = new ArrayList<Paint>();
            for (int i = 0; i < 18; i++) {
                FxTestToolkit.advance(Duration.millis(16));
                fills.add(fill(button));
            }
            var success = fill(button);
            assertEquals(List.of(success), fills.stream().distinct().toList(), "from " + pressed);

            button.setOnAction(null);
            finger.down(center(button));
            FxTestToolkit.waitForEvents();
            finger.lift();
            FxTestToolkit.advance(Duration.millis(100));
            assertNotEquals(success, fill(button), "a plain lift still fades");
            FxTestToolkit.waitForIdle();
            assertEquals(success, fill(button));
        } finally {
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        }
    }

    private static Paint fill(Region region) {
        var fills = region.getBackground().getFills();
        return fills.get(fills.size() - 1).getFill();
    }

    // a View on Android loses the press once the finger leaves it
    @FxTest
    public void androidButtonLosesThePressAtItsEdge() throws Exception {
        var fired = new ArrayList<String>();
        var controls = stockButtons(fired);
        var scene = show(MobileOs.ANDROID, controls.toArray(Node[]::new));
        FxTestToolkit.runAndWait(() -> {
            var finger = new Finger(scene);
            for (ButtonBase control : controls) {
                String what = control.getText();
                finger.down(center(control));
                assertTrue(control.isArmed(), what + " armed by the press");
                finger.move(below(control, 40));
                assertFalse(control.isArmed(), what + " 40 px below it");
                finger.lift();
                assertEquals(List.of(), fired, what + " no action at a lift off it");
                assertFalse(control.isPressed(), what);
            }
        });
    }

    // A stock button that is still pressed arms again when the finger comes back over it. The steps are nearly half the
    // height of the control. The finger is on the control when the scroll starts, off it at the next step until the
    // content has followed, and on it again at the lift. Past the top the content stays behind, and the finger comes
    // back to it.
    @Test
    public void scrollFromAButtonFiresNothing() throws Exception {
        // the rubber band and the stretch need motion
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.FULL));
        try {
            assertScrollFromAButtonFiresNothing();
        } finally {
            FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
        }
    }

    private void assertScrollFromAButtonFiresNothing() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var fired = new AtomicInteger();
            List<ButtonBase> controls = FxTestToolkit.runAndWait(() -> {
                var grouped = new ToggleButton("Grouped");
                grouped.setToggleGroup(new ToggleGroup());
                List<ButtonBase> all = List.of(new Button("Button"), new ToggleButton("Toggle"), new RadioButton("Radio"),
                        grouped, new CheckBox("Check"));
                all.forEach(control -> control.setOnAction(event -> fired.incrementAndGet()));
                return all;
            });
            var scene = showScrolling(platform, controls.toArray(Node[]::new));
            FxTestToolkit.runAndWait(() -> {
                var scroll = (ScrollPane) scene.getRoot();
                // the clock stands still, so the finger did not rest on the control
                FingerScroller.install(scroll).nanoTime = () -> 0;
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
                    assertEquals(step, Scrolling.getVerticalOffset(scroll), 0.5, what + " the page scrolls");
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
                    assertEquals(0, Scrolling.getVerticalOffset(scroll), what + " the page is at its top");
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

    // The segments are stock toggle buttons. The finger moves on 50 ms after the press, before UIScrollView would leave
    // it to the control, so it scrolls the page. At the lift it is back over the segment.
    @Test
    public void scrollFromASegmentSelectsNothing() throws Exception {
        for (MobileOs platform : List.of(MobileOs.IOS, MobileOs.ANDROID)) {
            var control = FxTestToolkit.runAndWait(() -> new SegmentedControl("Day", "Week", "Month"));
            var scene = showScrolling(platform, control);
            FxTestToolkit.runAndWait(() -> {
                var scroll = (ScrollPane) scene.getRoot();
                long[] nanos = {0};
                FingerScroller.install(scroll).nanoTime = () -> nanos[0];
                control.setSelectedIndex(1);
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
                assertEquals(step, Scrolling.getVerticalOffset(scroll), 0.5, platform + " the page scrolls");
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

    // The tap and the long press of the library. The long press comes before the one of glass and is not a tap.
    @FxTest
    public void gesturesTapAtTheLift() throws Exception {
        var taps = new AtomicInteger();
        var longPresses = new AtomicInteger();
        var row = FxTestToolkit.runAndWait(() -> Gestures.createButtonLabel("Row"));
        var held = FxTestToolkit.runAndWait(() -> Gestures.createButtonLabel("Held"));
        var scene = show(MobileOs.IOS, row, held);
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        FxTestToolkit.runAndWait(() -> {
            Gestures.install(row).onTap(taps::incrementAndGet);
            Gestures.install(held).onTap(taps::incrementAndGet).onLongPress(at -> longPresses.incrementAndGet());
            finger.down(center(row));
            finger.longPress();
            assertTrue(row.getPseudoClassStates().contains(Gestures.ACTIVE), "active while held");
            finger.lift();
            assertEquals(1, taps.get());
            assertFalse(row.getPseudoClassStates().contains(Gestures.ACTIVE));
            finger.down(center(held));
        });
        FxTestToolkit.waitFor(() -> longPresses.get() > 0);
        FxTestToolkit.runAndWait(() -> {
            finger.longPress();
            finger.lift();
            assertEquals(1, taps.get(), "a long press is no tap");
            assertEquals(1, longPresses.get());
        });
    }

    // The hold of StepperSkin starts over on a press and only stops on a release. The test sets the clock of the skin.
    @FxTest
    public void stepperRepeatsUntilTheLift() throws Exception {
        var spinner = FxTestToolkit.runAndWait(() -> new Spinner<Integer>(0, 1_000_000, 0));
        var scene = show(MobileOs.IOS, spinner);
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        var increment = FxTestToolkit.runAndWait(() -> spinner.lookup(".increment-arrow-button"));
        FxTestToolkit.runAndWait(() -> {
            var skin = (StepperSkin<?>) spinner.getSkin();
            long[] nanos = {0};
            skin.nanoTime = () -> nanos[0];
            finger.down(center(increment));
            assertEquals(0, spinner.getValue(), "UIStepper has no step at the press");
            nanos[0] = (long) (Motion.STEPPER_HOLD.toMillis() * 1E6);
            skin.stepIfDue();
            assertEquals(1, spinner.getValue(), "held");
            finger.longPress();
            assertEquals(1, spinner.getValue(), "no step of the long press's own");
            assertTrue(increment.isPressed(), "pressed while held");
            nanos[0] += (long) (Motion.STEPPER_REPEAT.toMillis() * 1E6);
            skin.stepIfDue();
            assertEquals(2, spinner.getValue(), "on at its pace, the long press did not start it over");
            finger.lift();
            assertFalse(increment.isPressed());
            assertEquals(2, spinner.getValue(), "no step for the lift after a hold");
            nanos[0] += (long) (10 * Motion.STEPPER_REPEAT.toMillis() * 1E6);
            skin.stepIfDue();
            assertEquals(2, spinner.getValue(), "stopped at the lift");
        });
    }

    // Glass leaves out the release after a long press. The tap still needs it, because UIStepper steps on the release.
    @FxTest
    public void stepperStepsAtTheLiftOfAHeldTap() throws Exception {
        var spinner = FxTestToolkit.runAndWait(() -> new Spinner<Integer>(0, 10, 3));
        var scene = show(MobileOs.IOS, spinner);
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        var increment = FxTestToolkit.runAndWait(() -> spinner.lookup(".increment-arrow-button"));
        FxTestToolkit.runAndWait(() -> {
            // the clock stands still, so the hold has not reached the first step
            ((StepperSkin<?>) spinner.getSkin()).nanoTime = () -> 0;
            finger.down(center(increment));
            finger.longPress();
            assertEquals(3, spinner.getValue());
            finger.lift();
            assertEquals(4, spinner.getValue());
        });
    }

    // The long press of TextTouch comes first. The menu opens at the lift and takes the click that follows.
    @FxTest
    public void textLongPressKeepsItsMenu() throws Exception {
        var clicks = new AtomicInteger();
        var longPresses = new AtomicInteger();
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        var button = button(new AtomicInteger());
        var scene = show(MobileOs.IOS, field, button);
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        FxTestToolkit.runAndWait(() -> {
            scene.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> clicks.incrementAndGet());
            // sent by the long press, so that the scrollers around the field let go
            field.addEventHandler(Gestures.CANCELED, event -> longPresses.incrementAndGet());
            // The finger goes down after the text while the caret is at the end. The hold leaves the caret there and
            // shows the menu.
            field.requestFocus();
            field.positionCaret(field.getLength());
            finger.down(center(field));
        });
        FxTestToolkit.waitFor(() -> longPresses.get() > 0);
        FxTestToolkit.runAndWait(() -> {
            finger.longPress();
            finger.lift();
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            assertTrue(isTextMenuShowing(), "the edit menu at the lift");
            assertEquals(0, clicks.get(), "the long press is no tap");
            finger.down(center(button));
            finger.lift();
            assertEquals(1, clicks.get(), "the next tap's click");
        });
    }

    // a finger that rests on a selection handle before it drags, and leaves the field on its way
    @FxTest
    public void selectionHandleDragsAfterTheHold() throws Exception {
        var field = FxTestToolkit.runAndWait(() -> new TextField("Ada Lovelace"));
        // under a root, which has the text handles
        var scene = show(MobileOs.IOS, FxTestToolkit.runAndWait(() -> new MobileRoot(field)));
        FxTestToolkit.runAndWait(() -> {
            field.requestFocus();
            field.selectRange(4, 8);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            Point2D grab = center(scene.getRoot().lookup(".text-handle.end").lookup(".target"));
            var finger = new Finger(scene);
            finger.down(grab);
            finger.longPress();
            finger.move(grab.add(200, 70));
            assertEquals(new IndexRange(4, 12), field.getSelection(), "the end follows below the field");
            finger.lift();
            assertEquals(new IndexRange(4, 12), field.getSelection());
        });
        FxTestToolkit.waitForEvents();
        assertTrue(FxTestToolkit.runAndWait(LongPressRepairTest::isTextMenuShowing), "the edit menu at the lift");
    }

    // an iPhone that shows the Android theme
    @FxTest
    public void tooltipStaysThroughTheLongPress() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        FxTestToolkit.runAndWait(() -> button.setTooltip(new Tooltip("A tooltip")));
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(new VBox(button)));
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 500);
        FxTestToolkit.waitForEvents();
        var tooltips = FxTestToolkit.runAndWait(() -> root.getLayer(MobileRoot.Layer.TOOLTIP).getNodes());
        var finger = FxTestToolkit.runAndWait(() -> new Finger(scene));
        FxTestToolkit.runAndWait(() -> finger.down(center(button)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !tooltips.isEmpty()));
        FxTestToolkit.runAndWait(() -> {
            finger.longPress();
            assertFalse(tooltips.isEmpty(), "through glass's long press");
            finger.lift();
            assertEquals(0, fired.get(), "the long press does not fire");
            assertFalse(tooltips.isEmpty(), "until a while after the release");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(tooltips::isEmpty));
    }

    private static Button button(AtomicInteger fired) {
        return FxTestToolkit.runAndWait(() -> {
            var button = new Button("Button");
            button.setOnAction(event -> fired.incrementAndGet());
            return button;
        });
    }

    // the stock buttons, which share ButtonBehavior, each adds its text when it acts
    private static List<ButtonBase> stockButtons(List<String> fired) {
        return FxTestToolkit.runAndWait(() -> {
            List<ButtonBase> all = List.of(new Button("Button"), new ToggleButton("Toggle"), new CheckBox("Check"), new RadioButton("Radio"));
            all.forEach(control -> control.setOnAction(event -> fired.add(control.getText())));
            return all;
        });
    }

    // between two controls, so that one is outside the UIControl band of the other
    private static Region gap() {
        return FxTestToolkit.runAndWait(() -> {
            var gap = new Region();
            gap.setMinHeight(Gestures.LIFT_BAND);
            return gap;
        });
    }

    private static void press(Finger finger, Node node, boolean held) {
        finger.down(center(node));
        if (held) {
            finger.longPress();
        }
    }

    // with host samples that come before the glass release, as for a lift or a touch taken away by the system
    private static void liftWithSamples(Finger finger, boolean canceled) {
        var samples = new TouchSamples(1, canceled, new long[]{0}, new double[]{0}, new double[]{0});
        SystemServices.setSystemTouchSamples(() -> samples);
        try {
            finger.lift();
        } finally {
            SystemServices.setSystemTouchSamples(null);
        }
    }

    // [scene px] below the middle of the bottom edge of the node
    private static Point2D below(Node node, double distance) {
        var bounds = Nodes.getSceneBounds(node);
        return new Point2D(bounds.getCenterX(), bounds.getMaxY() + distance);
    }

    // Synthesized like the mouse events that JavaFX makes from touch. The event is in the middle of the node and goes
    // straight to the node, so the scene does not pick a target.
    private static void fire(Node target, EventType<MouseEvent> type) {
        Point2D at = center(target);
        Event.fireEvent(target, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    // in a Popup, or on the menu layer of a root
    private static boolean isTextMenuShowing() {
        return Window.getWindows().stream().anyMatch(window -> window instanceof Popup popup && popup.isShowing()
                && !popup.getContent().isEmpty() && popup.getContent().get(0).getStyleClass().contains("text-menu")
                || window.isShowing() && window.getScene().getRoot().lookup(".mobile-root") != null
                && window.getScene().getRoot().lookup(".text-menu") != null);
    }

    private static boolean isReleased(Node node) {
        return node.getPseudoClassStates().contains(ButtonTouch.RELEASED);
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    private static Scene show(MobileOs platform, Node... nodes) throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        var root = FxTestToolkit.runAndWait(() -> {
            var box = new VBox(24, nodes);
            box.setPadding(new Insets(100, 40, 40, 40));
            return box;
        });
        var scene = FxTestToolkit.showScene(() -> new Scene(root), 393, 500);
        FxTestToolkit.waitForEvents();
        return scene;
    }

    // in a page that is taller than the window and scrolls with the scroller of the theme, same as the sampler pages
    private static Scene showScrolling(Node... nodes) throws Exception {
        return showScrolling(MobileOs.IOS, nodes);
    }

    private static Scene showScrolling(MobileOs platform, Node... nodes) throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        var page = FxTestToolkit.runAndWait(() -> {
            var box = new VBox(24, nodes);
            box.setPadding(new Insets(100, 40, 40, 40));
            box.setMinHeight(2000);
            var scroll = new ScrollPane(box);
            scroll.setFitToWidth(true);
            return scroll;
        });
        var scene = FxTestToolkit.showScene(() -> new Scene(page), 393, 500);
        FxTestToolkit.waitForEvents();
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

package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Orientation;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Transform;
import javafx.scene.transform.Translate;
import javafx.util.Duration;
import us.hebi.mobilefx.controls.motion.SpringTransition;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Scrolling by finger. It covers the curves past an edge (the rubber band of UIScrollView and its inverse, and the
 * stretch of Android 12) and the springs that bring the content back. A flicked page moves as far and as long as a
 * UIScrollView on iOS and a RecyclerView on Android, based on the speed of the touch samples. A scroll cancels the
 * press on a control, but on iOS a control keeps the press after the finger rested on it. A drag that scrolls a page
 * hides the keyboard. The tests control the clock of the scroller and step through the flings.
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class ScrollingTest {

    @FxTest
    public void rubberBandLikeUIScrollView() {
        double height = 800;
        assertEquals(0, Scrolling.computeRubberBand(0, height), 0);
        // (1 - 1 / (x * 0.55 / d + 1)) * d
        assertEquals(51.46, Scrolling.computeRubberBand(100, height), 0.01);
        assertEquals(-51.46, Scrolling.computeRubberBand(-100, height), 0.01, "the same past the top");
        assertEquals(283.87, Scrolling.computeRubberBand(height, height), 0.01, "a whole screen of finger moves it a third");
        assertTrue(Scrolling.computeRubberBand(1E6, height) < height, "never a whole viewport");

        // slower than the finger from the first pixel on, and slower still the farther out
        double h = 1E-3;
        assertEquals(0.55, Scrolling.computeRubberBand(h, height) / h, 1E-3);
        double previous = Double.MAX_VALUE;
        for (double x = 0; x < 2000; x += 50) {
            double slope = (Scrolling.computeRubberBand(x + 1, height) - Scrolling.computeRubberBand(x, height));
            assertTrue(slope > 0 && slope < previous, "slope " + slope + " at " + x);
            previous = slope;
        }

        for (double x : new double[]{-1500, -300, -1, 0, 1, 42, 300, 1500}) {
            assertEquals(x, Scrolling.computeRubberBandOvershoot(Scrolling.computeRubberBand(x, height), height), 1E-6, "inverse at " + x);
        }
    }

    @FxTest
    public void stretchLikeEdgeEffect() {
        double height = 800;
        assertEquals(0, Scrolling.computeStretch(0, height), 0);
        // dampStretchVector: 0.016 * d + 0.016 * (1 - exp(-d * e / 0.33)) for d pulled viewports
        assertEquals(0.0123, Scrolling.computeStretch(100, height), 1E-4);
        assertEquals(0.0320, Scrolling.computeStretch(height, height), 1E-4);
        assertEquals(Scrolling.computeStretch(height, height), Scrolling.computeStretch(5 * height, height), 0, "stops at a pulled viewport");
        assertEquals(Scrolling.computeStretch(200, height), Scrolling.computeStretch(-200, height), 0, "the same at either edge");
        assertEquals(0, Scrolling.computeStretch(100, 0), 0, "before the first layout");

        double previous = -1;
        for (double pulled = 0; pulled <= height; pulled += 20) {
            double stretch = Scrolling.computeStretch(pulled, height);
            assertTrue(stretch > previous, "grows with the pull at " + pulled);
            previous = stretch;
        }
    }

    @FxTest
    public void stretchKeepsThePulledEdge() {
        double height = 800, range = 1200;
        double scale = 1 + Scrolling.computeStretch(-200, height);

        // pulled down at the top, the first row stays at the top and the rest moves down
        var top = new Scale(1, scale, 0, Scrolling.getStretchPivot(-200, 0, height));
        assertEquals(0, top.transform(0, 0).getY(), 1E-9);
        assertTrue(top.transform(0, 400).getY() > 400, "moves toward the finger");

        // pulled up at the bottom, the last row stays at the bottom and the rest moves up
        var bottom = new Scale(1, scale, 0, Scrolling.getStretchPivot(200, range, height));
        assertEquals(range + height, bottom.transform(0, range + height).getY(), 1E-9);
        assertTrue(bottom.transform(0, range + 400).getY() < range + 400, "moves toward the finger");

        // the same sideways, scrolled into the middle
        var left = new Scale(scale, 1, Scrolling.getStretchPivot(-200, 300, height), 0);
        assertEquals(300, left.transform(300, 0).getX(), 1E-9);
        assertTrue(left.transform(700, 0).getX() > 700);
        var right = new Scale(scale, 1, Scrolling.getStretchPivot(200, 300, height), 0);
        assertEquals(1100, right.transform(1100, 0).getX(), 1E-9);
        assertTrue(right.transform(700, 0).getX() < 700);
    }

    @FxTest
    public void skinDoesNotPanAlong() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setPrefSize(300, 400);
            new Scene(scroll);
            FingerScroller.install(scroll);
            scroll.applyCss();
            scroll.layout();
            scroll.setVvalue(scroll.getVmax());

            // With INPUT_TOUCH the stock skin pans past the edges by itself. On the S20 this moved the end of the page
            // along with the finger.
            int[] skinDrags = new int[1];
            scroll.lookup(".viewport").addEventHandler(MouseEvent.MOUSE_DRAGGED, event -> skinDrags[0]++);
            var last = rows.getChildren().get(rows.getChildren().size() - 1);
            fire(last, MouseEvent.MOUSE_PRESSED, 300);
            for (double y = 290; y >= 100; y -= 10) {
                fire(last, MouseEvent.MOUSE_DRAGGED, y);
            }
            fire(last, MouseEvent.MOUSE_RELEASED, 100);
            assertEquals(0, skinDrags[0], "drags that reached the skin");
            assertEquals(scroll.getVmax(), scroll.getVvalue(), 0);

            // Next to content that is narrower than the viewport, the finger is on the pane of the skin that holds the
            // content. With INPUT_TOUCH the skin panned that one a second time, and past the end.
            var beside = rows.getParent();
            fire(beside, MouseEvent.MOUSE_PRESSED, 300);
            for (double y = 290; y >= 100; y -= 10) {
                fire(beside, MouseEvent.MOUSE_DRAGGED, y);
            }
            fire(beside, MouseEvent.MOUSE_RELEASED, 100);
            assertEquals(0, skinDrags[0], "drags beside the content that reached the skin");
            assertEquals(scroll.getVmax(), scroll.getVvalue(), 0);
        });
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    @FxTest
    public void scrollCancelsThePress() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            int[] taps = new int[1];
            int[] fired = new int[1];
            var row = new ListItem();
            row.setTitle("Row");
            row.useGestures().onTap(() -> taps[0]++);
            var button = new Button("Button");
            button.setOnAction(event -> fired[0]++);
            var buttonRow = new ListItem();
            buttonRow.setTitle("Button row");
            buttonRow.setTrailing(button);
            var rows = new VBox(row, buttonRow);
            for (int i = 0; i < 40; i++) {
                rows.getChildren().add(new ListItem());
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(scroll, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            FingerScroller.install(scroll);
            scroll.applyCss();
            scroll.applyCss();
            scroll.layout();

            // a press on the title of a row, and a press on a button inside a row
            for (var target : new Node[]{row.getTitleLabel(), button}) {
                var pressable = target == button ? button : row;
                double y = centerY(target);
                fire(target, MouseEvent.MOUSE_PRESSED, y);
                fire(target, MouseEvent.MOUSE_DRAGGED, y - Gestures.TOUCH_SLOP / 2);
                assertTrue(isPressed(pressable), pressable + " pressed within the slop");
                assertTrue(isRippling(pressable), pressable + " ripples within the slop");
                for (double to = y - 10; to >= y - 60; to -= 10) {
                    fire(target, MouseEvent.MOUSE_DRAGGED, to);
                }
                assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "scrolled");
                assertFalse(isPressed(pressable), pressable + " pressed while scrolling");
                assertFalse(isRippling(pressable), pressable + " ripples while scrolling");
                fire(target, MouseEvent.MOUSE_RELEASED, y - 60);
                // the drags came all at once, a press catches the fling they started
                fire(rows, MouseEvent.MOUSE_PRESSED, y);
                fire(rows, MouseEvent.MOUSE_RELEASED, y);
                scroll.setVvalue(0);
                scroll.layout();
            }
            assertEquals(0, taps[0], "row taps after a scroll");
            assertEquals(0, fired[0], "button actions after a scroll");

            // a tap in place still shows the press and acts
            for (var target : new Node[]{row.getTitleLabel(), button}) {
                var pressable = target == button ? button : row;
                double y = centerY(target);
                fire(target, MouseEvent.MOUSE_PRESSED, y);
                assertTrue(isPressed(pressable), pressable + " pressed by a tap");
                fire(target, MouseEvent.MOUSE_RELEASED, y);            }
            assertEquals(1, taps[0], "row taps");
            assertEquals(1, fired[0], "button actions");
        });
    }

    // Measured in UIScrollView: after a rest of 0.10 s the page does not scroll and the control acts at the release.
    // After 0.05 s the page scrolls.
    @FxTest
    public void restedPressStaysWithAControlOnIos() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (long restMillis : new long[]{50, 120}) {
                    String name = platform + " after " + restMillis + " ms";
                    boolean kept = platform.isIos() && restMillis == 120;
                    int[] fired = new int[1];
                    var button = new Button("Button");
                    button.setOnAction(event -> fired[0]++);
                    // tall enough that the finger lifts on it
                    button.setMinHeight(200);
                    var scroll = page(platform, button);
                    long[] nanos = clock(scroll);
                    double y = centerY(button);
                    fire(button, MouseEvent.MOUSE_PRESSED, y);
                    nanos[0] += restMillis * 1_000_000;
                    for (double to = y - 10; to >= y - 80; to -= 10) {
                        fire(button, MouseEvent.MOUSE_DRAGGED, to);
                    }
                    assertEquals(kept, Scrolling.getVerticalOffset(scroll) == 0, name + " the page stays at " + Scrolling.getVerticalOffset(scroll));
                    assertEquals(kept, button.isArmed(), name + " armed");
                    fire(button, MouseEvent.MOUSE_RELEASED, y - 80);
                    assertEquals(kept ? 1 : 0, fired[0], name + " fires at the lift");
                }
            }
        });
    }

    // the times of the handlers are bunched up while the FX thread is busy, so the rest of a finger is measured by the
    // system samples
    @FxTest
    public void restedPressBySystemSamples() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var touch = new TouchSamples[1];
            try {
                SystemServices.setSystemTouchSamples(() -> touch[0]);
                // [ms] how long the finger rests by the times of the handlers, and by the touch samples of the system
                for (long[] rest : new long[][]{{120, 40}, {50, 120}}) {
                    String name = rest[0] + " ms by the handlers, " + rest[1] + " ms by the samples";
                    boolean kept = rest[1] >= 100;
                    var button = new Button("Button");
                    button.setMinHeight(200);
                    var scroll = page(MobileOs.IOS, button);
                    long[] nanos = clock(scroll);
                    double y = centerY(button);
                    fire(button, MouseEvent.MOUSE_PRESSED, y);
                    nanos[0] += rest[0] * 1_000_000;
                    // a finger that is still down and left the slop after its rest
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS, UPTIME_NANOS + rest[1] * 1_000_000},
                            new double[]{150, 150}, new double[]{y, y - 10});
                    for (double to = y - 10; to >= y - 80; to -= 10) {
                        fire(button, MouseEvent.MOUSE_DRAGGED, to);
                    }
                    assertEquals(kept, Scrolling.getVerticalOffset(scroll) == 0, name + " the page stays at " + Scrolling.getVerticalOffset(scroll));
                    assertEquals(kept, button.isArmed(), name + " armed");
                    fire(button, MouseEvent.MOUSE_RELEASED, y - 80);
                }
            } finally {
                SystemServices.setSystemTouchSamples(null);
            }
        });
    }

    @FxTest
    public void restedPressOnARowScrolls() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            int[] taps = new int[1];
            var row = new ListItem();
            row.setTitle("Row");
            row.useGestures().onTap(() -> taps[0]++);
            var scroll = page(MobileOs.IOS, row);
            long[] nanos = clock(scroll);
            double y = centerY(row.getTitleLabel());
            fire(row.getTitleLabel(), MouseEvent.MOUSE_PRESSED, y);
            nanos[0] += 120_000_000;
            for (double to = y - 10; to >= y - 80; to -= 10) {
                fire(row.getTitleLabel(), MouseEvent.MOUSE_DRAGGED, to);
            }
            assertTrue(Scrolling.getVerticalOffset(scroll) > 0, "scrolled");
            assertFalse(isPressed(row));
            fire(row.getTitleLabel(), MouseEvent.MOUSE_RELEASED, y - 80);
            assertEquals(0, taps[0]);
        });
    }

    // A slider in a tappable row keeps the press and the drag inside a scroller. On iOS it also keeps a vertical drag
    // after a rest, like a UISlider in a UIScrollView.
    @FxTest
    public void sliderInARowKeepsThePress() throws Exception {
        FxTestToolkit.ensureStarted();
        for (MobileOs platform : PLATFORMS) {
            FxTestToolkit.runAndWait(() -> {
                int[] actions = new int[1];
                var row = new ListItem();
                row.setTitle("Volume");
                row.setOnAction(event -> actions[0]++);
                var slider = new Slider(0, 100, 50);
                row.setContent(slider);
                var scroll = page(platform, row);
                long[] nanos = clock(scroll);
                var thumb = slider.lookup(".thumb");
                var at = thumb.localToScene(thumb.getLayoutBounds().getCenterX(), thumb.getLayoutBounds().getCenterY());
                fire(thumb, MouseEvent.MOUSE_PRESSED, at);
                assertFalse(isPressed(row), platform.name());
                assertFalse(isRippling(row), platform.name());
                nanos[0] += 120_000_000;
                fire(thumb, MouseEvent.MOUSE_DRAGGED, at.add(40, 0));
                fire(thumb, MouseEvent.MOUSE_RELEASED, at.add(40, 0));
                assertTrue(slider.getValue() > 50, platform + " " + slider.getValue());
                assertEquals(0, actions[0], platform.name());
                assertEquals(0, Scrolling.getVerticalOffset(scroll), platform.name());
                if (platform.isIos()) {
                    at = thumb.localToScene(thumb.getLayoutBounds().getCenterX(), thumb.getLayoutBounds().getCenterY());
                    fire(thumb, MouseEvent.MOUSE_PRESSED, at);
                    nanos[0] += 120_000_000;
                    for (double dy = 10; dy <= 80; dy += 10) {
                        fire(thumb, MouseEvent.MOUSE_DRAGGED, at.add(0, -dy));
                    }
                    assertEquals(0, Scrolling.getVerticalOffset(scroll), "kept by the slider");
                    fire(thumb, MouseEvent.MOUSE_RELEASED, at.add(0, -80));
                    assertEquals(0, actions[0]);
                }
            });
        }
    }

    @FxTest
    public void controlsThatKeepARestedPress() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var segments = new SegmentedControl("One", "Two");
            var spinner = new Spinner<Integer>(0, 10, 3);
            var row = new ListItem();
            var inRow = new CheckBox();
            row.setTrailing(inRow);
            var area = new TextArea("Area");
            var scroll = page(MobileOs.IOS, new Button("Button"), new ToggleButton("Toggle"), new CheckBox("Check"),
                    new RadioButton("Radio"), new MenuButton("Menu"), new FilterChip("Chip"), new Switch(), segments, spinner, new TextField("Field"), new PasswordField(), row, area,
                    new Label("Label"), new Slider(), new RangeSlider());
            long rest = Gestures.CONTROL_REST_NANOS;
            for (Node node : ((VBox) scroll.getContent()).getChildren()) {
                boolean control = node instanceof ButtonBase || node instanceof TextField || node instanceof Slider || node instanceof RangeSlider
                        || node == segments || node == spinner;
                assertEquals(control, Gestures.isKeptByControl(node, scroll, rest), node.toString());
                assertFalse(Gestures.isKeptByControl(node, scroll, rest - 1), "sooner " + node);
            }
            for (Node part : new Node[]{segments.getSegments().get(1), spinner.lookup(".increment-arrow-button"),
                    spinner.lookup(".decrement-arrow-button"), spinner.getEditor(), inRow}) {
                assertTrue(Gestures.isKeptByControl(part, scroll, rest), part.toString());
            }
            assertFalse(Gestures.isKeptByControl(row.getTitleLabel(), scroll, rest), "a row's own press");
            assertNotNull(area.lookup(".content"));
            assertFalse(Gestures.isKeptByControl(area.lookup(".content"), scroll, rest), "inside a text area");
            assertFalse(Gestures.isKeptByControl(scroll.getContent(), scroll, rest), "the page");
        });
    }

    // UIScrollView: tau is 0.4995 s at every speed, and the fling ends at about 10 pt/s. RecyclerView: the spline of
    // OverScroller, which ends at rest. The content follows the position on the curve in every frame, so no error adds
    // up.
    @FxTest
    public void flingGoesAsFarAsThePlatforms() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            assertEquals(494.5, nativeDistance(MobileOs.IOS, 1000), 0.05);
            assertEquals(2.30, nativeSeconds(MobileOs.IOS, 1000), 0.005);
            assertEquals(194.3, nativeDistance(MobileOs.ANDROID, 1000), 0.05);
            assertEquals(0.555, nativeSeconds(MobileOs.ANDROID, 1000), 0.0005);
            for (MobileOs platform : PLATFORMS) {
                for (double speed : new double[]{500, 1000, 3000, 8000, -1000}) {
                    String name = platform + " at " + speed + " px/s";
                    var scroll = longPage(platform);
                    scrollTo(scroll, 10000);
                    var fling = flick(scroll, speed, 16, 1, 0).fling;
                    double released = Scrolling.getVerticalOffset(scroll);
                    assertEquals(Animation.Status.RUNNING, fling.getStatus(), name);
                    double seconds = fling.getCycleDuration().toSeconds();
                    assertEquals(nativeSeconds(platform, speed), seconds, 1E-3, name);

                    // from the speed of the release, slower with every frame
                    double previous = released, step = Double.MAX_VALUE;
                    for (double t = FRAME_SECONDS; t < seconds; t += FRAME_SECONDS) {
                        fling.interpolate(t / seconds);
                        double moved = (Scrolling.getVerticalOffset(scroll) - previous) * Math.signum(speed);
                        assertTrue(moved > 0 && moved < step, name + " after " + t + " s: " + moved);
                        if (step == Double.MAX_VALUE) {
                            double first = Math.abs(speed) * FRAME_SECONDS;
                            assertEquals(first, moved, 0.05 * first, name + " in the first frame");
                        }
                        step = moved;
                        previous = Scrolling.getVerticalOffset(scroll);
                    }
                    fling.interpolate(1);
                    assertEquals(released + nativeDistance(platform, speed), Scrolling.getVerticalOffset(scroll), WAY_TOLERANCE, name);
                    assertEquals(platform.isIos() ? 10 : 0, Math.abs(fling.velocity), platform.isIos() ? 0.05 : 1,
                            name + " at the end");
                    assertEquals(Animation.Status.STOPPED, fling.getStatus(), name);
                    assertFalse(fling.running, name);
                }
            }
        });
    }

    @FxTest
    public void flingRestsInThePulses() throws Exception {
        var scene = FxTestToolkit.showScene(() -> longPage(MobileOs.ANDROID).getScene(), 300, 400);
        FxTestToolkit.waitForEvents();
        var scroll = (ScrollPane) scene.getRoot();
        var fling = FxTestToolkit.runAndWait(() -> FingerScroller.install(scroll).fling);
        double released = FxTestToolkit.runAndWait(() -> {
            flick(scroll, 1000, 16, 1, 0);
            assertTrue(fling.running, "flung");
            return Scrolling.getVerticalOffset(scroll);
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !fling.running));
        FxTestToolkit.runAndWait(() -> {
            assertEquals(Animation.Status.STOPPED, fling.getStatus());
            assertEquals(released + nativeDistance(MobileOs.ANDROID, 1000), Scrolling.getVerticalOffset(scroll), WAY_TOLERANCE);
        });
    }

    // a fling stops where the curve ends, or at the end of the content if it gets there first
    @FxTest
    public void flingRestsWhereItEnds() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = longPage(platform);
                var shell = new Shell();
                scroll.getScene().setRoot(shell);
                shell.getChildren().add(scroll);
                shell.applyCss();
                shell.layout();
                var scrolling = flick(scroll, 3000, 16, 1, 0);
                double released = Scrolling.getVerticalOffset(scroll);
                assertTrue(scrolling.fling.running, platform + " flung");
                FxTestToolkit.waitForIdle();
                assertFalse(scrolling.fling.running, platform.name());
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                assertEquals(nativeDistance(platform, 3000), Scrolling.getVerticalOffset(scroll) - released, WAY_TOLERANCE, platform + " where it ends");

                double range = scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
                // released 100 px before the end
                scrollTo(scroll, range - 100 - 3000 * 16 * TOUCH_NANOS * 1E-9);
                flick(scroll, 3000, 16, 1, 0);
                assertTrue(scrolling.fling.running, platform + " flung");
                FxTestToolkit.waitForIdle();
                assertFalse(scrolling.fling.running, platform.name());
                assertEquals(Animation.Status.STOPPED, scrolling.bounce.getStatus(), platform + " at rest");
                assertEquals(range, Scrolling.getVerticalOffset(scroll), 1E-6, platform + " at the end");
                assertEquals(0, pastTheEdge(scroll.getContent()), 0, platform.name());
            }
        });
    }

    // UIScrollView was not measured below 304 pt/s. ViewConfiguration: 50 to 8000 dp/s, as measured on the S20.
    @FxTest
    public void flingsWithinThePlatformsSpeeds() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                boolean ios = platform.isIos();
                var scroll = longPage(platform);
                var fling = flick(scroll, ios ? 80 : 40, 40, 1, 0).fling;
                assertTrue(Scrolling.getVerticalOffset(scroll) > 0, platform + " scrolled under the finger");
                assertEquals(Animation.Status.STOPPED, fling.getStatus(), platform + " stays after a slow release");

                flick(scroll, ios ? 400 : 200, 16, 1, 0);
                assertEquals(ios ? 194.8 : 11.9, playFlingToEnd(scroll), 0.05, platform + " goes on after a faster one");
            }
            var scroll = longPage(MobileOs.ANDROID);
            flick(scroll, 12000, 16, 1, 0);
            assertEquals(nativeDistance(MobileOs.ANDROID, 8000), playFlingToEnd(scroll), WAY_TOLERANCE, "no faster than 8000 px/s");
        });
    }

    // JavaFX delivers several touch samples of the screen in one frame, so their handlers run back to back
    @FxTest
    public void queuedDragsFlingAsFar() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                long[] gaps = {0, 0, 20_000};
                for (int i = 0; i < gaps.length; i++) {
                    var scroll = longPage(platform);
                    flick(scroll, 1000, 18, i == 0 ? 1 : 3, gaps[i]);
                    assertEquals(nativeDistance(platform, 1000), playFlingToEnd(scroll), WAY_TOLERANCE,
                            platform + ", " + (i == 0 ? "a drag" : "three drags") + " a frame, " + gaps[i] + " ns apart");
                }
            }
        });
    }

    @FxTest
    public void flingsAtTheSpeedOfTheSystemsSamples() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                // a flick at 1000 px/s whose drags are all handled with the last one tells the handlers no speed
                var bunched = longPage(platform);
                var stays = flick(bunched, 1000, 18, 18, 0).fling;
                assertEquals(Animation.Status.STOPPED, stays.getStatus(), platform + " by the handlers' times");

                var touch = new TouchSamples[1];
                try {
                    SystemServices.setSystemTouchSamples(() -> touch[0]);
                    var scroll = longPage(platform);
                    touch[0] = sampled(false, 1000, 18, 0);
                    flick(scroll, 1000, 18, 18, 0);
                    assertEquals(nativeDistance(platform, 1000), playFlingToEnd(scroll), WAY_TOLERANCE, platform + " by the system's samples");

                    // the handlers see the flick, the system a finger that rested for 50 ms before it lifted
                    touch[0] = sampled(false, 1000, 18, 50_000_000);
                    var rested = flick(scroll, 1000, 18, 1, 0).fling;
                    assertEquals(Animation.Status.STOPPED, rested.getStatus(), platform + " after a rest");

                    // the only sample is from a new touch, so the speed comes from the times of the handlers
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    flick(scroll, 1000, 18, 1, 0);
                    assertEquals(nativeDistance(platform, 1000), playFlingToEnd(scroll), WAY_TOLERANCE, platform + " with another finger down");

                    // the mouse events of the device console after a real finger lifted at 1000 px/s
                    touch[0] = sampled(false, 1000, 18, 0);
                    var console = longPage(platform);
                    long[] nanos = clock(console);
                    fire(console.getContent(), MouseEvent.MOUSE_PRESSED, finger(false, 500, 0), false);
                    for (int i = 1; i <= 16; i++) {
                        nanos[0] = i * TOUCH_NANOS;
                        fire(console.getContent(), MouseEvent.MOUSE_DRAGGED, finger(false, 500, i), false);
                    }
                    fire(console.getContent(), MouseEvent.MOUSE_RELEASED, finger(false, 500, 16), false);
                    assertEquals(nativeDistance(platform, 500), playFlingToEnd(console), WAY_TOLERANCE, platform + " without a touch");

                    // a row of chips takes the x of the samples, whose y stands still
                    var chips = widePage(platform);
                    touch[0] = sampled(true, 1000, 18, 0);
                    var sideways = flick(chips, chips.getContent(), true, 1000, 18, 18, 0).fling;
                    assertEquals(Animation.Status.RUNNING, sideways.getStatus(), platform + " sideways");
                    double released = chips.getHvalue();
                    sideways.interpolate(1);
                    double range = chips.getContent().getLayoutBounds().getWidth() - chips.getViewportBounds().getWidth();
                    assertEquals(nativeDistance(platform, 1000), (chips.getHvalue() - released) * range, WAY_TOLERANCE, platform + " sideways");
                } finally {
                    SystemServices.setSystemTouchSamples(null);
                }
            }
        });
    }

    // a list moves its cells by the pixels of every frame, at the end of a fling by parts of one
    @FxTest
    public void listFlingsAsFarAsAPage() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 500).mapToObj(i -> "Row " + i).toList()));
                var scene = new Scene(list, 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(false);
                list.applyCss();
                list.applyCss();
                list.layout();
                var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
                var fling = flick(flow, flow, false, 1000, 16, 1, 0).fling;
                list.layout();
                double released = offset(flow);
                assertTrue(released > 100, platform + " scrolled under the finger: " + released);
                assertEquals(Animation.Status.RUNNING, fling.getStatus(), platform.name());
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; t < seconds; t += FRAME_SECONDS) {
                    fling.interpolate(t / seconds);
                    assertEquals(Animation.Status.RUNNING, fling.getStatus(), platform + " after " + t + " s");
                }
                fling.interpolate(1);
                list.layout();
                // the cells lie on whole pixels
                assertEquals(released + nativeDistance(platform, 1000), offset(flow), 1, platform.name());
            }
        });
    }

    // the content of a page and the cells of a list lie on whole pixels in every frame of a fling, else 1 px lines flicker
    @FxTest
    public void movesByWholePixels() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = longPage(platform);
                var content = scroll.getContent();
                assertWholeInFlight(platform + " page", flick(scroll, 1010, 16, 1, 0).fling, scroll,
                        () -> content.localToScene(0, 0).getY());

                var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 500).mapToObj(i -> "Row " + i).toList()));
                var scene = new Scene(list, 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(false);
                list.applyCss();
                list.applyCss();
                list.layout();
                var flow = (VirtualFlow<?>) list.lookup(".virtual-flow");
                assertWholeInFlight(platform + " list", flick(flow, flow, false, 1010, 16, 1, 0).fling, list,
                        () -> flow.getFirstVisibleCell().getLayoutY());
            }
        });
    }

    private static void assertWholeInFlight(String name, FingerScroller.FlingTransition fling, Parent scroller, DoubleSupplier y) {
        assertEquals(Animation.Status.RUNNING, fling.getStatus(), name + " flung");
        double seconds = fling.getCycleDuration().toSeconds();
        double start = y.getAsDouble();
        for (double t = FRAME_SECONDS; t < seconds; t += FRAME_SECONDS) {
            fling.interpolate(t / seconds);
            scroller.layout();
            assertEquals(Math.rint(y.getAsDouble()), y.getAsDouble(), 1E-6, name + " after " + t + " s");
        }
        assertNotEquals(start, y.getAsDouble(), name + " moved");
        fling.interpolate(1);
        scroller.layout();
        assertEquals(Math.rint(y.getAsDouble()), y.getAsDouble(), 0, name + " at rest");
    }

    // On iOS the handlers get two samples of a slow finger in one frame and none in the next. The frames move the
    // content evenly, to the position of the finger a little before each frame. The release moves it to the last
    // sample. Without system samples each drag moves the content directly. The same goes for Android, which already
    // resamples the touches.
    @FxTest
    public void resamplesASlowDragToTheFrames() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            double[] resampled = slowDrag(true, true, false);
            double[] android = slowDrag(false, true, false);
            double[] desktop = slowDrag(true, false, false);
            int moving = 0;
            while (android[moving] == 0) {
                moving++;
            }
            for (int frame = moving + 1; frame < SLOW_FRAMES; frame++) {
                assertEquals(SLOW_STEP, resampled[frame], 1E-9, "resampled in frame " + frame);
                assertEquals(frame % 2 == 0 ? 0 : 2 * SLOW_STEP, android[frame], 1E-9, "android in frame " + frame);
                assertEquals(android[frame], desktop[frame], 0, "without samples in frame " + frame);
            }
            // the last frame showed the finger 2 ms before its last sample
            double framed = IntStream.range(0, SLOW_FRAMES).mapToDouble(frame -> resampled[frame]).sum();
            assertEquals(SLOW_STEP * 2 * MILLI / FRAME_NANOS, resampled[SLOW_FRAMES] - framed, 1E-9, "the lift's step to the last sample");
            assertEquals(android[SLOW_FRAMES], resampled[SLOW_FRAMES], SLOW_STEP, "about the way of each drag");
            assertEquals(android[SLOW_FRAMES], desktop[SLOW_FRAMES], 0, "the same way without samples");
        });
    }

    // A pulse starts up to 3 ms before or after the time of its frame. On iOS the display link has the exact time of
    // the frame.
    @FxTest
    public void resamplesAtTheSystemsFrameTimes() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            double[] resampled = slowDrag(true, true, true);
            int moving = 0;
            while (resampled[moving] == 0) {
                moving++;
            }
            for (int frame = moving + 1; frame < SLOW_FRAMES; frame++) {
                assertEquals(SLOW_STEP, resampled[frame], 1E-9, "resampled in frame " + frame);
            }
        });
    }

    // On iOS the newest sample is 12 to 15 ms older than the time of the display link, and sometimes a sample arrives
    // one frame late. The frames show the finger between two samples, and predict a little if a sample is late.
    @FxTest
    public void resamplesBehindLateSamples() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var scroll = longPage(MobileOs.IOS);
            var scrolling = FingerScroller.install(scroll);
            var content = scroll.getContent();
            long[] nanos = {MILLI};
            scrolling.nanoTime = () -> nanos[0];
            scrolling.resamples = true;
            // [ms] between each sample and its 120 Hz frame, repeated every seven samples
            double[] jitter = {0, 1.5, -1, 0.5, -1.5, 1, -0.5};
            long[] times = new long[SLOW_FRAMES + 1];
            double[] x = new double[SLOW_FRAMES + 1];
            double[] y = new double[SLOW_FRAMES + 1];
            for (int i = 0; i <= SLOW_FRAMES; i++) {
                times[i] = UPTIME_NANOS + i * FRAME_NANOS + (long) (jitter[i % jitter.length] * MILLI);
                x[i] = 150;
                y[i] = FINGER - SLOW_STEP * (times[i] - times[0]) / FRAME_NANOS;
            }
            var touch = new TouchSamples[]{new TouchSamples(0, new long[]{times[0]}, new double[]{x[0]}, new double[]{y[0]})};
            SystemServices.setSystemTouchSamples(() -> touch[0]);
            long[] vsync = {0};
            SystemServices.setSystemFrameNanos(() -> vsync[0]);
            try {
                fire(content, MouseEvent.MOUSE_PRESSED, new Point2D(x[0], y[0]));
                double[] steps = new double[SLOW_FRAMES];
                int delivered = 1;
                for (int frame = 1; frame <= SLOW_FRAMES; frame++) {
                    double before = Scrolling.getVerticalOffset(scroll);
                    nanos[0] = frame * FRAME_NANOS + MILLI;
                    // every 8th sample arrives together with the next one
                    for (; frame % 8 != 0 && delivered <= frame; delivered++) {
                        touch[0] = new TouchSamples(0, Arrays.copyOf(times, delivered + 1), Arrays.copyOf(x, delivered + 1),
                                Arrays.copyOf(y, delivered + 1));
                        fire(content, MouseEvent.MOUSE_DRAGGED, new Point2D(x[delivered], y[delivered]));
                    }
                    vsync[0] = UPTIME_NANOS + frame * FRAME_NANOS + 13 * MILLI;
                    nanos[0] = frame * FRAME_NANOS + 4 * MILLI;
                    scrolling.scrollToResampledFinger(nanos[0]);
                    steps[frame - 1] = Scrolling.getVerticalOffset(scroll) - before;
                }
                fire(content, MouseEvent.MOUSE_RELEASED, new Point2D(x[SLOW_FRAMES], y[SLOW_FRAMES]));
                int moving = 0;
                while (steps[moving] == 0) {
                    moving++;
                }
                for (int frame = moving + 1; frame < SLOW_FRAMES; frame++) {
                    assertEquals(SLOW_STEP, steps[frame], 0.2, "in frame " + frame);
                }
            } finally {
                SystemServices.setSystemTouchSamples(null);
                SystemServices.setSystemFrameNanos(null);
            }
        });
    }

    /**
     * Drags a page up at a slow 60 px/s and lifts. The finger is sampled in every frame of a 120 Hz screen. The
     * handlers get the samples of an odd frame and the next even one together, 1 ms after the even one was taken. Each
     * frame starts 4 ms after its sample.
     *
     * @param resamples    whether the platform hands the samples over out of phase with the frames, as iOS
     * @param systemTouch  whether the app passes the touch samples of the system to the controls
     * @param systemFrames whether the app passes the frame times of the system to the controls, while the pulses start
     *                     3 ms early and late in turn
     * @return [px] the content moved in each frame, and last in all, once the finger lifted
     */
    private static double[] slowDrag(boolean resamples, boolean systemTouch, boolean systemFrames) {
        var scroll = longPage(MobileOs.IOS);
        var scrolling = FingerScroller.install(scroll);
        var content = scroll.getContent();
        long[] nanos = {MILLI};
        scrolling.nanoTime = () -> nanos[0];
        scrolling.resamples = resamples;
        long[] times = new long[SLOW_FRAMES + 1];
        double[] x = new double[SLOW_FRAMES + 1];
        double[] y = new double[SLOW_FRAMES + 1];
        for (int i = 0; i <= SLOW_FRAMES; i++) {
            times[i] = UPTIME_NANOS + i * FRAME_NANOS;
            x[i] = 150;
            y[i] = FINGER - i * SLOW_STEP;
        }
        var touch = new TouchSamples[]{new TouchSamples(0, new long[]{times[0]}, new double[]{x[0]}, new double[]{y[0]})};
        SystemServices.setSystemTouchSamples(systemTouch ? () -> touch[0] : null);
        // [ns] the time of the frame on the touch clock, where the pulse would start without the wobble
        long[] vsync = {0};
        SystemServices.setSystemFrameNanos(systemFrames ? () -> vsync[0] : null);
        try {
            fire(content, MouseEvent.MOUSE_PRESSED, new Point2D(x[0], y[0]));
            double pressed = Scrolling.getVerticalOffset(scroll);
            double[] steps = new double[SLOW_FRAMES + 1];
            for (int frame = 1; frame <= SLOW_FRAMES; frame++) {
                double before = Scrolling.getVerticalOffset(scroll);
                if (frame % 2 == 0) {
                    nanos[0] = frame * FRAME_NANOS + MILLI;
                    for (int i = frame - 1; i <= frame; i++) {
                        int count = i + 1;
                        touch[0] = new TouchSamples(0, Arrays.copyOf(times, count), Arrays.copyOf(x, count), Arrays.copyOf(y, count));
                        fire(content, MouseEvent.MOUSE_DRAGGED, new Point2D(x[i], y[i]));
                    }
                }
                nanos[0] = frame * FRAME_NANOS + 4 * MILLI;
                if (systemFrames) {
                    vsync[0] = times[frame] + 3 * MILLI;
                    nanos[0] += frame % 2 == 0 ? 3 * MILLI : -3 * MILLI;
                }
                scrolling.scrollToResampledFinger(nanos[0]);
                steps[frame - 1] = Scrolling.getVerticalOffset(scroll) - before;
            }
            nanos[0] = SLOW_FRAMES * FRAME_NANOS + 5 * MILLI;
            touch[0] = new TouchSamples(times[SLOW_FRAMES] + 4 * MILLI, times, x, y);
            fire(content, MouseEvent.MOUSE_RELEASED, new Point2D(x[SLOW_FRAMES], y[SLOW_FRAMES]));
            assertFalse(scrolling.fling.running, "no fling");
            steps[SLOW_FRAMES] = Scrolling.getVerticalOffset(scroll) - pressed;
            return steps;
        } finally {
            SystemServices.setSystemTouchSamples(null);
            SystemServices.setSystemFrameNanos(null);
        }
    }

    // [px] a list of rows of one height is scrolled
    private static double offset(VirtualFlow<?> flow) {
        var first = flow.getFirstVisibleCell();
        return first.getIndex() * first.getHeight() - first.getLayoutY();
    }

    // A press stops a fling in the same frame and does not count as a tap (measured on both platforms). If the page
    // barely moves anymore, the press goes to the node under the finger.
    @FxTest
    public void pressCatchesAFling() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                int[] taps = new int[1];
                var row = new ListItem();
                row.setTitle("Row");
                row.useGestures().onTap(() -> taps[0]++);
                var scroll = longPage(platform, row);
                var scrolling = flick(scroll, 1000, 16, 1, 0);
                scrolling.fling.interpolate(0.1);
                assertTrue(scrolling.fling.velocity > 300, platform + " still at " + scrolling.fling.velocity + " px/s");
                double caught = Scrolling.getVerticalOffset(scroll);
                // the layout puts the row where the fling moved it, so the synthesized press hits it
                scroll.layout();
                double y = centerY(row.getTitleLabel());
                fire(row.getTitleLabel(), MouseEvent.MOUSE_PRESSED, y);
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                assertTrue(scrolling.hasScrolledSincePress(), platform.name());
                fire(row.getTitleLabel(), MouseEvent.MOUSE_RELEASED, y);
                assertEquals(caught, Scrolling.getVerticalOffset(scroll), 0, platform + " where the press caught it");
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                assertEquals(0, taps[0], platform + " taps of the press that stopped it");

                flick(scroll, 1000, 16, 1, 0);
                scrolling.fling.interpolate(0.9);
                assertTrue(scrolling.fling.velocity < 100, platform + " down to " + scrolling.fling.velocity + " px/s");
                scroll.layout();
                y = centerY(row.getTitleLabel());
                fire(row.getTitleLabel(), MouseEvent.MOUSE_PRESSED, y);
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                fire(row.getTitleLabel(), MouseEvent.MOUSE_RELEASED, y);
                assertEquals(1, taps[0], platform + " taps of a press on a page that is nearly at rest");
            }
        });
    }

    // a press on a node that claims its drags also stops a flinging page. UIKit and Compose stop the page on
    // touch-down, whatever is under the finger. The page then follows that finger, as their scroll views keep the
    // touch that stopped them
    @FxTest
    public void pressOnAPanCatchesAFling() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                int[] pans = new int[1];
                var plot = new Region();
                plot.setMinHeight(200);
                var scroll = longPage(platform, plot);
                Gestures.installUnstyled(plot).onPan(pan -> pans[0]++);
                var scrolling = flick(scroll, 1000, 16, 1, 0);
                scrolling.fling.interpolate(0.1);
                assertTrue(scrolling.fling.velocity > 300, platform + " still at " + scrolling.fling.velocity + " px/s");
                double caught = Scrolling.getVerticalOffset(scroll);
                fire(plot, MouseEvent.MOUSE_PRESSED, 200);
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                for (int dy = 10; dy <= 80; dy += 10) {
                    fire(plot, MouseEvent.MOUSE_DRAGGED, 200 - dy);
                }
                fire(plot, MouseEvent.MOUSE_RELEASED, 120);
                assertTrue(Scrolling.getVerticalOffset(scroll) > caught + 40, platform + " at " + Scrolling.getVerticalOffset(scroll)
                        + ", caught at " + caught);
                assertEquals(0, pans[0], platform + " pans");

                scrollTo(scroll, 400);
                scrolling = flick(scroll, -2000, 16, 1, 0);
                var fling = scrolling.fling;
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    fling.interpolate(t / seconds);
                }
                var bounce = scrolling.bounce;
                SpringTransitions.interpolate(bounce, 0.1);
                double past = pastTheEdge(scroll.getContent());
                assertTrue(past > 0, platform + " past the top");
                fire(plot, MouseEvent.MOUSE_PRESSED, 200);
                assertEquals(Animation.Status.STOPPED, bounce.getStatus(), platform + " caught past the top");
                for (int dy = 10; dy <= 30; dy += 10) {
                    fire(plot, MouseEvent.MOUSE_DRAGGED, 200 + dy);
                }
                assertEquals(Animation.Status.STOPPED, bounce.getStatus(), platform + " held by the finger");
                assertTrue(scrolling.isDragged(), platform + " dragged");
                fire(plot, MouseEvent.MOUSE_RELEASED, 230);
                assertEquals(0, pans[0], platform + " pans");
            }
        });
    }

    // a press on a wheel picker that stops a flinging page drags the page, and the wheel does not turn
    @FxTest
    public void pressOnAWheelCatchesAFling() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var wheel = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f", "g"));
                wheel.setSelectedIndex(3);
                var scroll = longPage(platform, wheel);
                var skin = (WheelPickerSkin<?>) wheel.getSkin();
                double turned = skin.offset.getValue();
                var scrolling = flick(scroll, 1000, 16, 1, 0);
                scrolling.fling.interpolate(0.1);
                assertTrue(scrolling.fling.velocity > 300, platform + " still at " + scrolling.fling.velocity + " px/s");
                double caught = Scrolling.getVerticalOffset(scroll);
                fire(wheel, MouseEvent.MOUSE_PRESSED, 200);
                assertEquals(Animation.Status.STOPPED, scrolling.fling.getStatus(), platform.name());
                for (int dy = 10; dy <= 80; dy += 10) {
                    fire(wheel, MouseEvent.MOUSE_DRAGGED, 200 - dy);
                }
                fire(wheel, MouseEvent.MOUSE_RELEASED, 120);
                assertTrue(Scrolling.getVerticalOffset(scroll) > caught + 40, platform + " at " + Scrolling.getVerticalOffset(scroll)
                        + ", caught at " + caught);
                assertEquals(turned, skin.offset.getValue(), 0, platform + " wheel");
                assertEquals(3, wheel.getSelectedIndex(), platform.name());
            }
        });
    }

    // The content goes past the end with the remaining speed of the fling. In UIScrollView it moves out and back on a
    // spring that starts at that speed. On Android, onAbsorb of EdgeEffect uses 13 times the speed for the stretch.
    @FxTest
    public void flingIntoTheEndCarriesItsSpeed() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                boolean ios = platform.isIos();
                var scroll = page(platform);
                var content = scroll.getContent();
                double viewport = scroll.getViewportBounds().getHeight();
                double range = content.getLayoutBounds().getHeight() - viewport;
                scrollTo(scroll, range - 400);
                var scrolling = flick(scroll, 2000, 16, 1, 0);
                var fling = scrolling.fling;
                double left = range - Scrolling.getVerticalOffset(scroll);
                assertTrue(left > 100 && left < Math.abs(nativeDistance(platform, 2000)), platform + " released " + left + " px before the end");

                double seconds = fling.getCycleDuration().toSeconds();
                double before = Scrolling.getVerticalOffset(scroll), frame = 0;
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    assertTrue(t < seconds, platform + " reaches the end");
                    frame = Scrolling.getVerticalOffset(scroll) - before;
                    before = Scrolling.getVerticalOffset(scroll);
                    fling.interpolate(t / seconds);
                }
                assertEquals(range, Scrolling.getVerticalOffset(scroll), 0, platform + " at the end");
                // The speed in the previous frame. A fling loses up to 3 % of its speed per frame.
                assertEquals(frame / FRAME_SECONDS, fling.velocity, 0.05 * fling.velocity, platform + " at the speed it has there");
                assertTrue(fling.velocity < 1900, platform + " slower than the release: " + fling.velocity);

                var bounce = scrolling.bounce;
                assertEquals(Animation.Status.RUNNING, bounce.getStatus(), platform + " goes on past the end");
                var spring = ios ? Motion.ABSORB : Motion.STRETCH;
                double handed = ios ? fling.velocity : fling.velocity * FingerScroller.ABSORB_VELOCITY_FACTOR;
                double cycle = bounce.getCycleDuration().toSeconds();
                double peak = 0, expected = 0;
                for (double s = 0; s < cycle; s += 0.001) {
                    SpringTransitions.interpolate(bounce, s / cycle);
                    peak = Math.max(peak, pastTheEdge(content));
                    expected = Math.max(expected, spring.computeDisplacement(0, handed, s));
                }
                if (ios) {
                    assertEquals(expected, peak, 1E-6, "the content's way past the end");
                } else {
                    assertEquals(Scrolling.computeStretch(Math.min(expected, viewport), viewport), peak, 1E-6, "the stretch");
                }
                assertTrue(peak > 0, platform.name());
                SpringTransitions.interpolate(bounce, 1);
                assertEquals(0, pastTheEdge(content), 0, platform + " back at the end");
                assertEquals(range, Scrolling.getVerticalOffset(scroll), 0, platform.name());
                bounce.stop();
            }
        });
    }

    // A drag at the top pulls, but a fling still goes past the top like past any other edge (from memory of
    // UIRefreshControl and SwipeRefreshLayout, not measured)
    @FxTest
    public void flingIntoAPulledTopGoesPastIt() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = page(platform);
                var content = scroll.getContent();
                var pulls = new ArrayList<Double>();
                FingerScroller.install(scroll).setPullHandler(new FingerScroller.PullHandler() {
                    @Override
                    public void onPulled(double pixels) {
                        pulls.add(pixels);
                    }

                    @Override
                    public void onReleased(double pixels, double pixelsPerSecond) {
                        pulls.add(pixels);
                    }
                });
                scrollTo(scroll, 400);
                var scrolling = flick(scroll, -2000, 16, 1, 0);
                var fling = scrolling.fling;
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    assertTrue(t < seconds, platform + " reaches the top");
                    fling.interpolate(t / seconds);
                }
                assertEquals(0, Scrolling.getVerticalOffset(scroll), 0, platform + " at the top");
                var bounce = scrolling.bounce;
                assertEquals(Animation.Status.RUNNING, bounce.getStatus(), platform + " goes on past the top");
                double cycle = bounce.getCycleDuration().toSeconds(), peak = 0;
                for (double s = 0; s < cycle; s += 0.001) {
                    SpringTransitions.interpolate(bounce, s / cycle);
                    peak = Math.max(peak, pastTheEdge(content));
                }
                // [px] of the rubber band on iOS, the additional scale of the stretch on Android
                assertTrue(peak > (platform.isIos() ? 10 : 0.01), platform + " past the top: " + peak);
                SpringTransitions.interpolate(bounce, 1);
                bounce.stop();
                assertEquals(0, pastTheEdge(content), 0, platform + " back at the top");
                assertEquals(List.of(), pulls, platform + " without the pull");
            }
        });
    }

    // a step up past the emptied pull scrolls the rest (PullToRefresh.kt:377-380, androidx 0fdef378)
    @FxTest
    public void stepUpPastTheEmptiedPullScrollsTheRest() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = page(platform);
                var content = scroll.getContent();
                double[] pulled = {0};
                FingerScroller.install(scroll).setPullHandler(new FingerScroller.PullHandler() {
                    @Override
                    public void onPulled(double pixels) {
                        pulled[0] = pixels;
                    }

                    @Override
                    public void onReleased(double pixels, double pixelsPerSecond) {
                    }
                });
                long[] nanos = {1_000_000_000L};
                dragWithoutRelease(content, nanos, 40);
                double held = pulled[0];
                assertTrue(held > 0, platform + " pulled");
                nanos[0] += TOUCH_NANOS;
                fire(content, MouseEvent.MOUSE_DRAGGED, FINGER + 40 - 140);
                assertEquals(140 - held, Scrolling.getVerticalOffset(scroll), 1, platform + " the rest of the step after the pull is empty");
                fire(content, MouseEvent.MOUSE_RELEASED, FINGER + 40 - 140);
            }
        });
    }

    // A finger can catch the content while it is past the top. Dragging further down then pulls. In Compose the pull
    // takes what a drag leaves at the top (PullToRefresh.kt:335-353, androidx 0fdef378) while the stretch recedes
    // (AndroidOverscroll.android.kt:626-646). UIRefreshControl continues from the offset of the caught bounce.
    @FxTest
    public void dragDuringTheStretchAtAPulledTopPulls() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = page(platform);
                var content = scroll.getContent();
                var released = new ArrayList<Double>();
                FingerScroller.install(scroll).setPullHandler(new FingerScroller.PullHandler() {
                    @Override
                    public void onPulled(double pixels) {
                    }

                    @Override
                    public void onReleased(double pixels, double pixelsPerSecond) {
                        released.add(pixels);
                    }
                });
                scrollTo(scroll, 400);
                var scrolling = flick(scroll, -2000, 16, 1, 0);
                var fling = scrolling.fling;
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    fling.interpolate(t / seconds);
                }
                var bounce = scrolling.bounce;
                SpringTransitions.interpolate(bounce, 0.03 / bounce.getCycleDuration().toSeconds());
                assertTrue(pastTheEdge(content) > 0, platform + " past the top");

                long[] nanos = {1_000_000_000L};
                scrolling.nanoTime = () -> nanos[0];
                dragWithoutRelease(content, nanos, 150);
                if (platform.isAndroid()) {
                    assertEquals(Animation.Status.RUNNING, bounce.getStatus(), "the stretch recedes under the pull");
                } else {
                    assertTrue(pastTheEdge(content) > 0, "the rubber band stays under the finger");
                }
                nanos[0] += 1_000_000_000L;
                fire(content, MouseEvent.MOUSE_RELEASED, FINGER + 150);
                assertEquals(1, released.size(), platform + " pulled");
                assertEquals(150, released.get(0), 20, platform + " by the drag");
                SpringTransitions.interpolate(bounce, 1);
                bounce.stop();
                assertEquals(0, pastTheEdge(content), 0, platform + " back at the top");
                assertEquals(0, Scrolling.getVerticalOffset(scroll), 0, platform.name());
            }
        });
    }

    // UIScrollView of iOS 27 after a fling into the edge goes past it by 0.033 s times the speed it had at the edge, at
    // about 90 ms, within 3 %. A release past the edge from rest still springs back with BOUNCE.
    @FxTest
    public void iosFlingIntoTheEndPeaksLikeUIScrollView() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            // about 1200 and 2400 pt/s at the end, 400 px after the release of 16 drags
            for (double release : new double[]{2000, 3200}) {
                var scroll = page(MobileOs.IOS);
                var content = scroll.getContent();
                double range = content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
                scrollTo(scroll, range - 400 - release * 16 * TOUCH_NANOS * 1E-9);
                var scrolling = flick(scroll, release, 16, 1, 0);
                var fling = scrolling.fling;
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    fling.interpolate(t / seconds);
                }
                double edge = fling.velocity;
                assertEquals(release - 800, edge, 100, release + " px/s at the end");

                var bounce = scrolling.bounce;
                double cycle = bounce.getCycleDuration().toSeconds(), peak = 0, peakSeconds = 0;
                for (double t = 0; t < cycle; t += 0.001) {
                    SpringTransitions.interpolate(bounce, t / cycle);
                    if (pastTheEdge(content) > peak) {
                        peak = pastTheEdge(content);
                        peakSeconds = t;
                    }
                }
                assertEquals(0.033 * edge, peak, 0.03 * 0.033 * edge, edge + " px/s past the end");
                assertEquals(0.09, peakSeconds, 0.005, edge + " px/s at its peak");
                SpringTransitions.interpolate(bounce, 1);
                bounce.stop();
            }

            var scroll = page(MobileOs.IOS);
            var content = scroll.getContent();
            double range = content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
            scrollTo(scroll, range - 100);
            long[] nanos = clock(scroll);
            fire(content, MouseEvent.MOUSE_PRESSED, FINGER);
            for (double dy = 10; dy <= 180; dy += 10) {
                nanos[0] += TOUCH_NANOS;
                fire(content, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
            }
            nanos[0] += 1_000_000_000L;
            fire(content, MouseEvent.MOUSE_RELEASED, FINGER - 180);
            double from = pastTheEdge(content);
            assertTrue(from > 10, "past the end at the release: " + from);
            var bounce = FingerScroller.install(scroll).bounce;
            double cycle = bounce.getCycleDuration().toSeconds();
            assertEquals(Motion.BOUNCE.computeSettleTime(from, 0, 0.5), cycle, 1E-9, "the release's bounce");
            for (double t = 0; t < cycle; t += 0.01) {
                SpringTransitions.interpolate(bounce, t / cycle);
                assertEquals(Motion.BOUNCE.computeDisplacement(from, 0, t), pastTheEdge(content), 1E-6, "the release's bounce at " + t + " s");
            }
            SpringTransitions.interpolate(bounce, 1);
            bounce.stop();
        });
    }

    // a row that the same event added, before the layout that gives it its place
    @FxTest
    public void revealsARowJustAdded() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                rows.getChildren().add(new ListItem());
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            var row = new ListItem();
            row.setTitle("Added");
            rows.getChildren().add(row);
            Scrolling.reveal(scroll, row);
            FxTestToolkit.runLayoutPulse(scene);
            var bounds = rows.sceneToLocal(Nodes.getSceneBounds(row));
            double offset = Scrolling.getVerticalOffset(scroll);
            assertTrue(offset > 0, "scrolled");
            assertEquals(offset + scroll.getViewportBounds().getHeight(), bounds.getMaxY(), 0.5, "the row at the bottom");
        });
    }

    // e.g. a log whose text grew in the same event, before the layout that gives it its height
    @FxTest
    public void revealsTheEndOfTextJustSet() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var log = new Label("first line");
            log.setWrapText(true);
            var scroll = new ScrollPane(log);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            log.setText(String.join("\n", Collections.nCopies(100, "a line")));
            Scrolling.scrollToEnd(scroll);
            FxTestToolkit.runLayoutPulse(scene);
            double offset = Scrolling.getVerticalOffset(scroll);
            assertTrue(offset > 0, "scrolled");
            double end = log.getHeight() - scroll.getViewportBounds().getHeight();
            assertEquals(end, offset, 0.5, "the last line at the bottom");
        });
    }

    // e.g. a feed that loads the next page of items, similar to onEndReached in React Native
    @FxTest
    public void pageReachesItsEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setMinHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnEndReached(scroll, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(0, reached.get(), "at the top");

            double viewport = scroll.getViewportBounds().getHeight();
            double end = rows.getHeight() - viewport;
            scrollTo(scroll, end - viewport + 50);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "within a viewport of the end");
            scrollTo(scroll, end);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "on inside that range");

            var more = new Region();
            more.setMinHeight(50);
            rows.getChildren().add(more);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(2, reached.get(), "after the content got longer");

            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "back after it left the range");

            Scrolling.setOnEndReached(scroll, null);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "removed");

            var shorter = new ScrollPane(new Label("first page"));
            var shortScene = new Scene(new MobileRoot(shorter), 300, 400);
            shortScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var shortReached = new AtomicInteger();
            Scrolling.setOnEndReached(shorter, shortReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(shortScene);
            FxTestToolkit.runLayoutPulse(shortScene);
            assertEquals(1, shortReached.get(), "content shorter than the pane, once it is laid out");
        });
    }

    @FxTest
    public void listReachesItsEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
            var list = new ListView<>(items);
            var scene = new Scene(new MobileRoot(list), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnEndReached(list, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            assertInstanceOf(ScrollingListViewSkin.class, list.getSkin());
            assertEquals(0, reached.get(), "at the top");

            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "at the end");
            flow.scrollPixels(-20);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "on inside that range");

            items.add("Row " + items.size());
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(2, reached.get(), "after more items came in");

            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "back after it left the range");

            Scrolling.setOnEndReached(list, null);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "removed");

            var shorter = new ListView<>(FXCollections.observableArrayList("Row 0", "Row 1"));
            var shortScene = new Scene(new MobileRoot(shorter), 300, 400);
            shortScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var shortReached = new AtomicInteger();
            Scrolling.setOnEndReached(shorter, shortReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(shortScene);
            FxTestToolkit.runLayoutPulse(shortScene);
            assertEquals(1, shortReached.get(), "rows shorter than the list, once they are laid out");
        });
    }

    // e.g. a chat that loads older messages above
    @FxTest
    public void pageReachesItsStart() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setMinHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(scroll, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(0, reached.get(), "at the top without a scroll");

            double viewport = scroll.getViewportBounds().getHeight();
            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(0, reached.get(), "at the end");
            scrollTo(scroll, viewport - 50);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "within a viewport of the start");
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "on inside that range");

            var older = new Region();
            older.setMinHeight(50);
            rows.getChildren().addFirst(older);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(2, reached.get(), "after the content got longer");

            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "back after it left the range");

            Scrolling.setOnStartReached(scroll, null);
            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(3, reached.get(), "removed");

            var shorter = new ScrollPane(new Label("first page"));
            var shortScene = new Scene(new MobileRoot(shorter), 300, 400);
            shortScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var shortReached = new AtomicInteger();
            Scrolling.setOnStartReached(shorter, shortReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(shortScene);
            FxTestToolkit.runLayoutPulse(shortScene);
            assertEquals(0, shortReached.get(), "content shorter than the pane, at rest");
        });
    }

    // e.g. a chat that loads older messages, which come in above the visible rows
    @FxTest
    public void listReachesItsStart() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (boolean stackFromEnd : new boolean[]{false, true}) {
                String where = stackFromEnd ? "from the end " : "";
                var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
                var list = new ListView<>(items);
                Scrolling.setStackFromEnd(list, stackFromEnd);
                var scene = new Scene(new MobileRoot(list), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                var reached = new AtomicInteger();
                Scrolling.setOnStartReached(list, reached::incrementAndGet);
                FxTestToolkit.runLayoutPulse(scene);
                FxTestToolkit.runLayoutPulse(scene);
                assertInstanceOf(ScrollingListViewSkin.class, list.getSkin());
                assertEquals(0, reached.get(), where + "at rest");

                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                list.scrollTo(items.size() - 1);
                FxTestToolkit.runLayoutPulse(scene);
                list.scrollTo(0);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(1, reached.get(), where + "at the start");
                flow.scrollPixels(20);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(1, reached.get(), where + "on inside that range");

                items.addFirst("Older");
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(2, reached.get(), where + "after more items came in above");

                list.scrollTo(items.size() - 1);
                FxTestToolkit.runLayoutPulse(scene);
                list.scrollTo(0);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(3, reached.get(), where + "back after it left the range");

                Scrolling.setOnStartReached(list, null);
                list.scrollTo(items.size() - 1);
                FxTestToolkit.runLayoutPulse(scene);
                list.scrollTo(0);
                FxTestToolkit.runLayoutPulse(scene);
                assertEquals(3, reached.get(), where + "removed");

                var shorter = new ListView<>(FXCollections.observableArrayList("Row 0", "Row 1"));
                Scrolling.setStackFromEnd(shorter, stackFromEnd);
                var shortScene = new Scene(new MobileRoot(shorter), 300, 400);
                shortScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                var shortReached = new AtomicInteger();
                Scrolling.setOnStartReached(shorter, shortReached::incrementAndGet);
                FxTestToolkit.runLayoutPulse(shortScene);
                FxTestToolkit.runLayoutPulse(shortScene);
                assertEquals(stackFromEnd ? 1 : 0, shortReached.get(), where + "rows shorter than the list, once laid out");
            }
        });
    }

    // a scroll that comes back within a viewport of the start never left it
    @FxTest
    public void startCountsAsLeftPastAViewport() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setMinHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(scroll, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            double viewport = scroll.getViewportBounds().getHeight();
            scrollTo(scroll, 1);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(0, reached.get(), "a pane scrolled by a pixel");
            scrollTo(scroll, viewport + 50);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "a pane back from past a viewport");

            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
            var list = new ListView<>(items);
            var listScene = new Scene(new MobileRoot(list), 300, 400);
            listScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var listReached = new AtomicInteger();
            Scrolling.setOnStartReached(list, listReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(listScene);
            FxTestToolkit.runLayoutPulse(listScene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            flow.scrollPixels(1);
            FxTestToolkit.runLayoutPulse(listScene);
            flow.scrollPixels(-1);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(0, listReached.get(), "a list scrolled by a pixel");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(listScene);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "a list back from past a viewport");

            list.setItems(FXCollections.observableArrayList(IntStream.range(0, 200).mapToObj(i -> "Other " + i).toList()));
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "more new items at the start");
            flow.scrollPixels(1);
            FxTestToolkit.runLayoutPulse(listScene);
            flow.scrollPixels(-1);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "new items scrolled by a pixel");
        });
    }

    // e.g. a refresh that sets the rows anew on the same list
    @FxTest
    public void rowsSetAnewStartOverAtTheStart() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
            var list = new ListView<>(items);
            var scene = new Scene(new MobileRoot(list), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(list, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "at the start");

            items.setAll(IntStream.range(0, 200).mapToObj(i -> "Other " + i).toList());
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "set anew at the start");
            flow.scrollPixels(1);
            FxTestToolkit.runLayoutPulse(scene);
            flow.scrollPixels(-1);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "set anew and scrolled by a pixel");

            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(2, reached.get(), "back at the start");
            items.clear();
            items.addAll(IntStream.range(0, 300).mapToObj(i -> "Newer " + i).toList());
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(2, reached.get(), "cleared and filled at the start");
        });
    }

    // A chat that replaces all rows with older rows and the current ones. The older rows are shorter than a viewport.
    @FxTest
    public void olderRowsSetAboveTheTopRowPageOn() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
            var list = new ListView<>(items);
            list.setFixedCellSize(44);
            var scene = new Scene(new MobileRoot(list), 300, 600);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(list, () -> {
                int batch = reached.incrementAndGet();
                var older = IntStream.range(0, 10).mapToObj(i -> "Older " + batch + "." + i).toList();
                items.setAll(Stream.concat(older.stream(), items.stream()).toList());
            });
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            assertTrue(10 * 44 < flow.getViewportLength(), "a batch shorter than a viewport");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(0);
            for (int i = 0; i < 4; i++) {
                FxTestToolkit.runLayoutPulse(scene);
            }
            assertEquals(2, reached.get(), "the next batch after a short one, until a viewport off the start");
            assertEquals("Row 0", flow.getFirstVisibleCell().getItem(), "the rows in view");
        });
    }

    // A horizontal list that replaces all cards with older cards and the current ones. The older cards are shorter than
    // a viewport.
    @FxTest
    public void olderColumnsSetBeforeTheFirstPageOn() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Card " + i).toList());
            var list = new ListView<>(items);
            list.setOrientation(Orientation.HORIZONTAL);
            list.setFixedCellSize(44);
            var scene = new Scene(new MobileRoot(list), 600, 300);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(list, () -> {
                int batch = reached.incrementAndGet();
                var older = IntStream.range(0, 10).mapToObj(i -> "Older " + batch + "." + i).toList();
                items.setAll(Stream.concat(older.stream(), items.stream()).toList());
            });
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            assertTrue(10 * 44 < flow.getViewportLength(), "a batch shorter than a viewport");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(0);
            for (int i = 0; i < 4; i++) {
                FxTestToolkit.runLayoutPulse(scene);
            }
            assertEquals(2, reached.get(), "the next batch after a short one, until a viewport off the start");
            assertEquals("Card 0", flow.getFirstVisibleCell().getItem(), "the cards in view");
        });
    }

    // e.g. a chat with one and a half screens of history
    @FxTest
    public void shortContentLeavesTheStartAtItsEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 12; i++) {
                var row = new Region();
                row.setMinHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(scroll, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            double viewport = scroll.getViewportBounds().getHeight();
            assertTrue(rows.getHeight() > viewport && rows.getHeight() < 2 * viewport, "between one and two viewports");
            scrollTo(scroll, rows.getHeight() - viewport);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "a pane at its end, within a viewport of the start");
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "a pane on to its start");

            var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 12).mapToObj(i -> "Row " + i).toList()));
            list.setFixedCellSize(50);
            var listScene = new Scene(new MobileRoot(list), 300, 400);
            listScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var listReached = new AtomicInteger();
            Scrolling.setOnStartReached(list, listReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(listScene);
            FxTestToolkit.runLayoutPulse(listScene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            assertTrue(flow.getDistanceToEnd() > 0 && flow.getDistanceToEnd() < flow.getViewportLength(), "between one and two viewports");
            list.scrollTo(11);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "a list at its end, within a viewport of the start");
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "a list on to its start");
        });
    }

    // e.g. rows at a font scale of 1.3 on a 3x screen, whose end the estimates reach only to a fraction of a pixel
    @FxTest
    public void fractionalContentLeavesTheStartAtItsEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 14; i++) {
                var row = new Region();
                row.setMinHeight(44.1);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(new MobileRoot(scroll), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(scroll, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            double viewport = scroll.getViewportBounds().getHeight();
            assertTrue(rows.getHeight() > viewport && rows.getHeight() < 2 * viewport, "between one and two viewports");
            scrollTo(scroll, rows.getHeight() - viewport - 1 / 3.0);
            FxTestToolkit.runLayoutPulse(scene);
            scrollTo(scroll, 0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "a pane back from a third of a pixel short of its end");

            var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, 14).mapToObj(i -> "Row " + i).toList()));
            list.setFixedCellSize(44.1);
            var listScene = new Scene(new MobileRoot(list), 300, 400);
            listScene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var listReached = new AtomicInteger();
            Scrolling.setOnStartReached(list, listReached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(listScene);
            FxTestToolkit.runLayoutPulse(listScene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            assertTrue(flow.getDistanceToEnd() > 0 && flow.getDistanceToEnd() < flow.getViewportLength(), "between one and two viewports");
            list.scrollTo(13);
            FxTestToolkit.runLayoutPulse(listScene);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(listScene);
            assertEquals(1, listReached.get(), "a list back from its end");
        });
    }

    // VirtualFlow leaves the position above 1 for a row in the last viewport. The list then showed one row too few or
    // jumped to the top.
    @FxTest
    public void scrollToTheLastFractionalRowShowsTheEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (double[] rows : new double[][]{{43.7, 10}, {43.7, 11}, {33.3, 21}, {44.4, 17}}) {
                int count = (int) rows[1];
                var list = new ListView<>(FXCollections.observableArrayList(IntStream.range(0, count).mapToObj(i -> "Row " + i).toList()));
                list.setFixedCellSize(rows[0]);
                var scene = new Scene(new MobileRoot(list), 300, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
                FxTestToolkit.runLayoutPulse(scene);
                list.scrollTo(count - 1);
                FxTestToolkit.runLayoutPulse(scene);
                var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
                var last = flow.getLastVisibleCell();
                String at = rows[0] + " px x " + count;
                assertEquals(count - 1, last.getIndex(), at);
                assertEquals(flow.getViewportLength(), last.getLayoutY() + last.getHeight(), 0.5, at);
            }
        });
    }

    // Older messages that load while the list is at the very start must not move the visible rows. A list without a
    // handler for the start, such as a feed after a refresh, shows the new rows instead.
    @FxTest
    public void listAtItsStartKeepsItsRowsAsOlderOnesComeIn() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var items = FXCollections.observableArrayList(IntStream.range(0, 100).mapToObj(i -> "Row " + i).toList());
            var list = new ListView<>(items);
            var scene = new Scene(new MobileRoot(list), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            var reached = new AtomicInteger();
            Scrolling.setOnStartReached(list, reached::incrementAndGet);
            FxTestToolkit.runLayoutPulse(scene);
            FxTestToolkit.runLayoutPulse(scene);
            var flow = (ScrollingVirtualFlow<?>) list.lookup(".virtual-flow");
            list.scrollTo(items.size() - 1);
            FxTestToolkit.runLayoutPulse(scene);
            list.scrollTo(0);
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals(1, reached.get(), "at the start");

            items.addAll(0, IntStream.range(0, 20).mapToObj(i -> "Older " + i).toList());
            FxTestToolkit.runLayoutPulse(scene);
            assertEquals("Row 0", flow.getFirstVisibleCell().getItem(), "the rows in view");
            assertEquals(1, reached.get(), "no longer at the start");
        });
    }

    // e.g. a pane that replaces its content after a pull past the edge
    @FxTest
    public void contentAtRestKeepsNoTransform() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = page(platform);
                var content = scroll.getContent();
                long[] nanos = clock(scroll);
                fire(content, MouseEvent.MOUSE_PRESSED, FINGER);
                for (double dy = 10; dy <= 100; dy += 10) {
                    nanos[0] += TOUCH_NANOS;
                    fire(content, MouseEvent.MOUSE_DRAGGED, FINGER + dy);
                }
                assertTrue(pastTheEdge(content) > 0, platform + " past the top");
                nanos[0] += 1_000_000_000L;
                fire(content, MouseEvent.MOUSE_RELEASED, FINGER + 100);
                var bounce = FingerScroller.install(scroll).bounce;
                SpringTransitions.interpolate(bounce, 1);
                bounce.stop();
                assertEquals(List.of(), transforms(content), platform + " back at the top");
            }
        });
    }

    // also at the turn of the bounce, where the content stands still past the end
    @FxTest
    public void pressCatchesContentPastAnEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var scroll = page(platform);
                var content = scroll.getContent();
                double range = content.getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight();
                scrollTo(scroll, range - 400);
                var scrolling = flick(scroll, 2000, 16, 1, 0);
                var fling = scrolling.fling;
                double seconds = fling.getCycleDuration().toSeconds();
                for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                    fling.interpolate(t / seconds);
                }
                var bounce = scrolling.bounce;
                assertEquals(Animation.Status.RUNNING, bounce.getStatus(), platform + " goes on past the end");
                double cycle = bounce.getCycleDuration().toSeconds();
                double s = 0.001;
                SpringTransitions.interpolate(bounce, s / cycle);
                while (Math.abs(bounce.getVelocity()) > 50) {
                    s += 0.001;
                    assertTrue(s < cycle, platform + " turns");
                    SpringTransitions.interpolate(bounce, s / cycle);
                }
                assertTrue(pastTheEdge(content) > 0, platform + " past the end at its turn");
                fire(content, MouseEvent.MOUSE_PRESSED, 200);
                assertTrue(scrolling.hasScrolledSincePress(), platform + " is no tap");
                fire(content, MouseEvent.MOUSE_RELEASED, 200);
            }
        });
    }

    // A pull without a release, for example because the app went to the background, goes back at the next press and
    // does not refresh. UIRefreshControl and SwipeRefreshLayout do the same after a canceled touch.
    @FxTest
    public void nextPressCancelsAPull() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var refreshes = new AtomicInteger();
                var pull = pulledPastTheThreshold(platform, refreshes);
                var content = ((ScrollPane) pull.getChildren().getFirst()).getContent();
                fire(content, MouseEvent.MOUSE_PRESSED, new Point2D(150, 300));
                assertWentBack(pull, refreshes, platform.name());
                fire(content, MouseEvent.MOUSE_RELEASED, new Point2D(150, 300));
                assertEquals(0, refreshes.get(), platform + ", also at the lift");
            }
        });
    }

    // a pull also goes back without a refresh if another gesture takes over, for example the edge swipe of the shell
    @FxTest
    public void canceledTouchCancelsAPull() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                var refreshes = new AtomicInteger();
                var pull = pulledPastTheThreshold(platform, refreshes);
                var content = ((ScrollPane) pull.getChildren().getFirst()).getContent();
                Event.fireEvent(content, new Event(Gestures.CANCELED));
                assertWentBack(pull, refreshes, platform.name());
                fire(content, MouseEvent.MOUSE_RELEASED, new Point2D(150, 250));
                fire(content, MouseEvent.MOUSE_PRESSED, new Point2D(150, 300));
                fire(content, MouseEvent.MOUSE_RELEASED, new Point2D(150, 300));
                assertEquals(0, refreshes.get(), platform + ", also at the lift and the next press");
                assertEquals(Animation.Status.STOPPED, pull.motion.getStatus(), platform + ", once");
            }
        });
    }

    // rows under a pull to refresh, pulled 140 px from where the drag left the touch slop, 70 px after the resistance
    private static PullToRefresh pulledPastTheThreshold(MobileOs platform, AtomicInteger refreshes) {
        var rows = new VBox();
        for (int i = 0; i < 40; i++) {
            rows.getChildren().add(new ListItem());
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var pull = new PullToRefresh(scroll, () -> refreshes.incrementAndGet() > 0);
        var scene = new Scene(pull, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(false);
        pull.applyCss();
        pull.applyCss();
        pull.layout();
        long[] nanos = clock(scroll);
        fire(rows, MouseEvent.MOUSE_PRESSED, new Point2D(150, 100));
        for (int dy = 10; dy <= 150; dy += 10) {
            nanos[0] += TOUCH_NANOS;
            fire(rows, MouseEvent.MOUSE_DRAGGED, new Point2D(150, 100 + dy));
        }
        assertTrue(pull.lookup(".pull-indicator").getPseudoClassStates().contains(ARMED), platform + " armed");
        nanos[0] += 1_000_000_000L;
        return pull;
    }

    private static void assertWentBack(PullToRefresh pull, AtomicInteger refreshes, String message) {
        var indicator = pull.lookup(".pull-indicator");
        assertEquals(0, refreshes.get(), message + " without a refresh");
        assertFalse(indicator.getPseudoClassStates().contains(ARMED), message + " no longer armed");
        assertEquals(Animation.Status.RUNNING, pull.motion.getStatus(), message + " on its way back");
        pull.motion.jumpTo(pull.motion.getCycleDuration());
        // above the list, where a refresh holds it at 64 - 40
        assertEquals(-40, indicator.getTranslateY(), 1E-9, message + " indicator back");
        pull.motion.stop();
    }

    // A drag on a nested scroller that goes past its end. On an iPhone 14 Pro (iOS 27) an inner UIScrollView shows a
    // rubber band based on its viewport, springs back after the release, and the page stays (measured). In Compose the
    // list hands the rest to the page (ScrollingLogic.performScroll, and the onPostScroll of the page without
    // overscroll). The list only stretches if the page can't move either. This is the same in every scheme.
    @FxTest
    public void nestedPaneGoesPastItsEnd() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    boolean compose = isCompose(platform);
                    var inner = lines();
                    var page = withScheme(page(platform, inner), scheme);
                    long[] nanos = clock(inner);
                    var lines = inner.getContent();
                    double viewport = inner.getViewportBounds().getHeight();
                    double range = lines.getLayoutBounds().getHeight() - viewport;
                    double pageRange = page.getContent().getLayoutBounds().getHeight() - page.getViewportBounds().getHeight();
                    var line = ((VBox) lines).getChildren().get(10);
                    var bounce = ((FingerScroller) inner.getProperties().get(Scrolling.class)).bounce;

                    // the first drag passes the slop, the next 100 px reach the end
                    scrollTo(inner, range - 100);
                    dragUp(line, nanos, 180);
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " at its end");
                    if (compose) {
                        assertEquals(70, Scrolling.getVerticalOffset(page), 1E-6, what + " the page takes the rest");
                        assertEquals(0, pastTheEdge(lines), 0, what + " inside its edges");
                        assertEquals(0, pastTheEdge(page.getContent()), 0, what + " the page too");
                        nanos[0] += 1_000_000_000L;
                        fire(line, MouseEvent.MOUSE_RELEASED, FINGER - 180);
                        assertEquals(Animation.Status.STOPPED, bounce.getStatus(), what + " nothing to spring back");

                        // with the page at its end only the inner one stretches
                        scrollTo(page, pageRange);
                        scrollTo(inner, range - 100);
                        dragUp(line, nanos, 180);
                        assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " at its end");
                        assertEquals(pageRange, Scrolling.getVerticalOffset(page), 1E-6, what + " the page at its end");
                    }
                    if (platform.isIos()) {
                        assertEquals(Scrolling.computeRubberBand(70, viewport), pastTheEdge(lines), 1E-6, what + " past its end");
                    } else {
                        assertEquals(Scrolling.computeStretch(70, viewport), pastTheEdge(lines), 1E-6, what + " stretched");
                    }
                    double pageAt = compose ? pageRange : 0;
                    assertEquals(pageAt, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                    assertEquals(0, pastTheEdge(page.getContent()), 0, what + " the page stays inside its edges");

                    // held, then lifted
                    nanos[0] += 1_000_000_000L;
                    fire(line, MouseEvent.MOUSE_RELEASED, FINGER - 180);
                    assertEquals(Animation.Status.RUNNING, bounce.getStatus(), what + " springs back");
                    SpringTransitions.interpolate(bounce, 1);
                    assertEquals(0, pastTheEdge(lines), 0, what + " back at its end");
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what);
                    assertEquals(pageAt, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                    bounce.stop();
                }
            }
        });
    }

    // presses the line and drags it up by the pixels in steps of 10 on the clock
    private static void dragUp(Node line, long[] nanos, double pixels) {
        fire(line, MouseEvent.MOUSE_PRESSED, FINGER);
        for (double dy = 10; dy <= pixels; dy += 10) {
            nanos[0] += TOUCH_NANOS;
            fire(line, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
        }
    }

    // A fling on a nested scroller into either end. On iOS the inner one bounces past the end and the page stays. In
    // Compose the page continues the fling (onPostFling), but does not go past its edge. The speed that is left comes
    // back to the inner one as a stretch (applyToFling).
    @FxTest
    public void nestedPaneBouncesAtItsEnds() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    boolean compose = isCompose(platform);
                    for (double speed : new double[]{1200, -1200}) {
                        var what = platform + " " + scheme + (speed > 0 ? " at its end" : " at its top");
                        var inner = lines();
                        var page = withScheme(page(platform, inner), scheme);
                        var lines = inner.getContent();
                        double range = lines.getLayoutBounds().getHeight() - inner.getViewportBounds().getHeight();
                        double pageRange = page.getContent().getLayoutBounds().getHeight() - page.getViewportBounds().getHeight();
                        // Compose's page 30 px short of its edge, which the fling that goes on reaches
                        double pageAt = compose && speed > 0 ? pageRange : 0;
                        scrollTo(page, compose ? (speed > 0 ? pageRange - 30 : 30) : 0);
                        scrollTo(inner, speed > 0 ? range - 150 : 150);
                        var line = ((VBox) lines).getChildren().get(10);
                        var scrolling = flick(inner, line, false, speed, 4, 1, 0);
                        var fling = scrolling.fling;
                        assertEquals(Animation.Status.RUNNING, fling.getStatus(), what + " flung");
                        double seconds = fling.getCycleDuration().toSeconds();
                        for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                            assertTrue(t < seconds, what + " reaches it");
                            fling.interpolate(t / seconds);
                        }
                        assertEquals(speed > 0 ? range : 0, Scrolling.getVerticalOffset(inner), 1E-6, what);

                        var bounce = scrolling.bounce;
                        var outer = (FingerScroller) page.getProperties().get(Scrolling.class);
                        if (compose) {
                            assertEquals(Animation.Status.STOPPED, bounce.getStatus(), what + " not past it yet");
                            assertEquals(Animation.Status.RUNNING, outer.fling.getStatus(), what + " the page goes on");
                            play(outer.fling);
                            assertEquals(Animation.Status.STOPPED, outer.bounce.getStatus(), what + " the page does not go past its edge");
                        }
                        assertEquals(Animation.Status.RUNNING, bounce.getStatus(), what + " goes on past it");
                        double cycle = bounce.getCycleDuration().toSeconds(), peak = 0;
                        for (double s = 0; s < cycle; s += 0.001) {
                            SpringTransitions.interpolate(bounce, s / cycle);
                            peak = Math.max(peak, pastTheEdge(lines));
                            assertEquals(pageAt, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                            assertEquals(0, pastTheEdge(page.getContent()), 0, what + " the page stays inside its edges");
                        }
                        // pixels on iOS, a part of the length on Android
                        assertTrue(peak > (platform.isIos() ? 10 : 0), what + " bounced " + peak + " past it");
                        SpringTransitions.interpolate(bounce, 1);
                        assertEquals(0, pastTheEdge(lines), 0, what + " back");
                        bounce.stop();
                    }
                }
            }
        });
    }

    // A drag that starts while the inner scroller is at its end moves the page. UIScrollView hands over the touch at
    // the start, so the page also moves back when the finger turns around. In Compose the list keeps the drag and the
    // page takes the rest (onPostScroll), so turning around moves the list first.
    @FxTest
    public void nestedPaneAtItsEndLeavesTheDragToThePage() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    var inner = lines();
                    var page = withScheme(longPage(platform, inner), scheme);
                    var lines = inner.getContent();
                    double range = lines.getLayoutBounds().getHeight() - inner.getViewportBounds().getHeight();
                    scrollTo(inner, range);
                    var line = ((VBox) lines).getChildren().get(10);
                    fire(line, MouseEvent.MOUSE_PRESSED, FINGER);
                    for (double dy = 10; dy <= 180; dy += 10) {
                        fire(line, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
                    }
                    assertEquals(170, Scrolling.getVerticalOffset(page), 1E-6, what + " the page follows the finger");
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " stays at its end");
                    assertEquals(0, pastTheEdge(lines), 0, what + " stays inside its edges");

                    for (double dy = 170; dy >= 130; dy -= 10) {
                        fire(line, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
                    }
                    if (isCompose(platform)) {
                        assertEquals(170, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                        assertEquals(range - 50, Scrolling.getVerticalOffset(inner), 1E-6, what + " the turn moves the list");
                    } else {
                        assertEquals(120, Scrolling.getVerticalOffset(page), 1E-6, what + " the turn moves the page");
                        assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " the list stays");
                    }
                    fire(line, MouseEvent.MOUSE_RELEASED, FINGER - 130);
                    ((FingerScroller) page.getProperties().get(Scrolling.class)).stop();
                    ((FingerScroller) inner.getProperties().get(Scrolling.class)).stop();
                }
            }
        });
    }

    // A list with a pull to refresh at its top, inside a scrolled page. A drag down moves the page and does not pull,
    // same as for a list without a pull. This was measured with a UIRefreshControl in a UIScrollView on an iPhone, and
    // with a SwipeRefreshLayout in a ScrollView on the S20. If the page is also at its top, the S20 pulls and the
    // iPhone moves the page past its top. In Compose the PullToRefreshBox is closer to the list than the page, so it
    // takes the rest of a drag down first (NestedScrollNode.onPostScroll asks its own connection first). It pulls no
    // matter where the page is, in every scheme.
    @FxTest
    public void nestedPullLeavesItsTopToThePage() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    var plain = lines();
                    var plainPage = withScheme(page(platform, plain), scheme);
                    scrollTo(plainPage, 150);
                    dragOnce(plainPage, plain, 100);
                    assertEquals(60, Scrolling.getVerticalOffset(plainPage), 1E-6, what + " a plain list leaves it to the page");
                    assertEquals(0, Scrolling.getVerticalOffset(plain), 0, what + " the plain list stays at its top");

                    var inner = lines();
                    var pull = new PullToRefresh(inner, () -> true);
                    var page = withScheme(page(platform, pull), scheme);
                    var indicator = pull.lookup(".pull-indicator");
                    scrollTo(page, 150);
                    dragOnce(page, inner, 100);
                    if (isCompose(platform)) {
                        assertEquals(150, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                        assertTrue(indicator.getTranslateY() > -40, what + " pulled");
                        pull.motion.jumpTo(pull.motion.getCycleDuration());
                        pull.motion.stop();
                    } else {
                        assertEquals(60, Scrolling.getVerticalOffset(page), 1E-6, what + " the page scrolls");
                        assertEquals(-40, indicator.getTranslateY(), 0, what + " not pulled");
                    }
                    assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " the list stays at its top");

                    scrollTo(page, 0);
                    dragOnce(page, inner, 100);
                    assertEquals(0, Scrolling.getVerticalOffset(page), 0, what + " the page stays at its top");
                    assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " the list stays at its top");
                    if (platform.isIos()) {
                        assertEquals(-40, indicator.getTranslateY(), 0, what + " not pulled with the page at its top");
                        assertTrue(pastTheEdge(page.getContent()) > 0, what + " the page goes past its top");
                        var bounce = ((FingerScroller) page.getProperties().get(Scrolling.class)).bounce;
                        SpringTransitions.interpolate(bounce, 1);
                        bounce.stop();
                    } else {
                        assertTrue(indicator.getTranslateY() > -40, what + " pulled with the page at its top");
                        assertEquals(0, pastTheEdge(page.getContent()), 0, what + " the page stays inside its edges");
                        pull.motion.jumpTo(pull.motion.getCycleDuration());
                        pull.motion.stop();
                    }

                    scrollTo(page, 150);
                    dragOnce(page, inner, -60);
                    assertEquals(50, Scrolling.getVerticalOffset(inner), 1E-6, what + " a drag up scrolls the list");
                    assertEquals(150, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                }
            }
        });
    }

    // A list at its top, inside a page with a pull to refresh. On the S20 (Android 13) a drag down on the list pulls
    // the page, because nested scrolling hands the rest to the parent. The list only stretches if there is no pull. On
    // the iPhone the page moves in both cases: it pulls, or goes past its top without a pull. In Compose the
    // PullToRefreshBox takes the rest as well (onPostScroll). If the finger turns around, it first reduces the pull
    // (onPreScroll) and then scrolls the list. Views on the S20 scroll the page instead. The controls do the same as
    // Compose in every scheme.
    @FxTest
    public void listAtItsTopLeavesADragDownToThePagesPull() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    var inner = lines();
                    var page = pulledPage(platform, scheme, inner);
                    var pull = (PullToRefresh) page.getProperties().get(PullToRefresh.class);
                    var indicator = page.getScene().getRoot().lookup(".pull-indicator");
                    dragOnce(page, inner, 100);
                    assertTrue(indicator.getTranslateY() > -40, what + " the page pulls");
                    assertEquals(0, pastTheEdge(inner.getContent()), 0, what + " the list stays inside its edges");
                    assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " the list stays at its top");
                    pull.motion.jumpTo(pull.motion.getCycleDuration());
                    pull.motion.stop();

                    if (platform.isAndroid()) {
                        // Down by 90 past the slop, then up by 160. The first 90 undo the pull, and the other 70 scroll
                        // the list.
                        var turned = lines();
                        var turnedPage = pulledPage(platform, scheme, turned);
                        long[] nanos = clock(turnedPage);
                        FingerScroller.install(turned).nanoTime = () -> nanos[0];
                        var line = ((VBox) turned.getContent()).getChildren().get(3);
                        fire(line, MouseEvent.MOUSE_PRESSED, FINGER);
                        for (double dy = 10; dy <= 100; dy += 10) {
                            nanos[0] += TOUCH_NANOS;
                            fire(line, MouseEvent.MOUSE_DRAGGED, FINGER + dy);
                        }
                        for (double dy = 90; dy >= -60; dy -= 10) {
                            nanos[0] += TOUCH_NANOS;
                            fire(line, MouseEvent.MOUSE_DRAGGED, FINGER + dy);
                        }
                        assertEquals(70, Scrolling.getVerticalOffset(turned), 1E-6, what + " the turn scrolls the list");
                        assertEquals(0, Scrolling.getVerticalOffset(turnedPage), 0, what + " the page stays at its top");
                        nanos[0] += 1_000_000_000L;
                        fire(line, MouseEvent.MOUSE_RELEASED, FINGER - 60);
                        var turnedPull = (PullToRefresh) turnedPage.getProperties().get(PullToRefresh.class);
                        turnedPull.motion.jumpTo(turnedPull.motion.getCycleDuration());
                        turnedPull.motion.stop();
                    }

                    var plain = lines();
                    var plainPage = withScheme(page(platform, plain), scheme);
                    dragOnce(plainPage, plain, 100);
                    if (platform.isIos()) {
                        assertTrue(pastTheEdge(plainPage.getContent()) > 0, what + " without a pull the page goes past its top");
                        var bounce = ((FingerScroller) plainPage.getProperties().get(Scrolling.class)).bounce;
                        SpringTransitions.interpolate(bounce, 1);
                        bounce.stop();
                    } else {
                        assertTrue(pastTheEdge(plain.getContent()) > 0, what + " without a pull the list stretches");
                        assertEquals(0, pastTheEdge(plainPage.getContent()), 0, what + " and the page stays");
                        var bounce = ((FingerScroller) plain.getProperties().get(Scrolling.class)).bounce;
                        SpringTransitions.interpolate(bounce, 1);
                        bounce.stop();
                    }
                }
            }
        });
    }

    // If a drag up empties the pull of the page, the rest of the step scrolls the list. In Compose the child gets what
    // onPreScroll of the parent did not consume (PullToRefresh.kt:377-380, androidx 0fdef378).
    @FxTest
    public void stepUpPastThePagesEmptiedPullScrollsTheList() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            var inner = lines();
            var page = page(MobileOs.ANDROID, inner);
            double[] pulled = {0};
            FingerScroller.install(page).setPullHandler(new FingerScroller.PullHandler() {
                @Override
                public void onPulled(double pixels) {
                    pulled[0] = pixels;
                }

                @Override
                public void onReleased(double pixels, double pixelsPerSecond) {
                }
            });
            long[] nanos = clock(page);
            FingerScroller.install(inner).nanoTime = () -> nanos[0];
            var line = ((VBox) inner.getContent()).getChildren().get(3);
            dragWithoutRelease(line, nanos, 40);
            double held = pulled[0];
            assertTrue(held > 0, "the page pulled");
            nanos[0] += TOUCH_NANOS;
            fire(line, MouseEvent.MOUSE_DRAGGED, FINGER + 40 - 140);
            assertEquals(0, Scrolling.getVerticalOffset(page), 0, "the page stays at its top");
            assertEquals(140 - held, Scrolling.getVerticalOffset(inner), 1, "the list scrolls the rest of the step");
            fire(line, MouseEvent.MOUSE_RELEASED, FINGER + 40 - 140);
        });
    }

    // A page with a pull to refresh. The test can get the pull from the properties of the page.
    private static ScrollPane pulledPage(MobileOs platform, MobileTheme.AndroidMotion scheme, Node... nodes) {
        var page = page(platform, nodes);
        var scene = page.getScene();
        scene.setRoot(new Region());
        var pull = new PullToRefresh(page, () -> true);
        page.getProperties().put(PullToRefresh.class, pull);
        scene.setRoot(pull);
        MotionScenes.setAndroidMotion(scene, scheme);
        pull.applyCss();
        pull.layout();
        return page;
    }

    // All schemes on Android. They have different curves and timings, but use the nested scrolling of Compose.
    private static List<MobileTheme.AndroidMotion> schemes(MobileOs platform) {
        return platform.isAndroid()
                ? List.of(MobileTheme.AndroidMotion.VIEWS, MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE)
                : List.of(MobileTheme.AndroidMotion.STANDARD);
    }

    // Compose's nested scrolling, UIKit's on iOS
    private static boolean isCompose(MobileOs platform) {
        return platform.isAndroid();
    }

    // Sets the Android motion scheme of the scene. It has no effect on iOS.
    private static ScrollPane withScheme(ScrollPane page, MobileTheme.AndroidMotion scheme) {
        MotionScenes.setAndroidMotion(page.getScene(), scheme);
        page.getScene().getRoot().applyCss();
        page.getScene().getRoot().layout();
        return page;
    }

    // A text area in a page, compared to a UITextView in a UIScrollView and a Compose text field in a verticalScroll. A
    // drag scrolls the text if the text can move in that direction. If the text is already at that end, the drag moves
    // the page, and on iOS also past the edge of the page. A drag that reaches the end of the text goes past it on the
    // iPhone. The Compose field hands the rest to the page (TextFieldScroll.kt, nested scrolling), and so does the
    // Views scheme here. An EditText in a ScrollView on the S20 never scrolls by finger, and the page takes every drag.
    @FxTest
    public void textAreaScrollsItsText() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    var area = new TextArea(String.join("\n", IntStream.rangeClosed(1, 40).mapToObj(i -> "Line " + i).toList()));
                    area.setMinHeight(112);
                    area.setMaxHeight(112);
                    var page = page(platform, area);
                    MotionScenes.setAndroidMotion(page.getScene(), scheme);
                    page.applyCss();
                    var inner = (ScrollPane) area.lookup(".scroll-pane");
                    var text = inner.getContent();
                    double range = text.getLayoutBounds().getHeight() - inner.getViewportBounds().getHeight();
                    assertTrue(range > 300, what + " the text overflows by " + range);
                    scrollTo(inner, 200);
                    scrollTo(page, 50);
                    dragArea(page, area, -60);
                    dragArea(page, area, 30);
                    assertEquals(200 + 50 - 20, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text follows the finger");
                    assertEquals(50, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");

                    scrollTo(page, 150);
                    scrollTo(inner, 0);
                    dragArea(page, area, 60);
                    assertEquals(150 - 50, Scrolling.getVerticalOffset(page), 1E-6, what + " the page takes a drag down from the text's top");
                    assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " the text stays at its top");

                    scrollTo(page, 0);
                    dragArea(page, area, 60);
                    assertEquals(0, Scrolling.getVerticalOffset(page), 0, what + " the page stays at its top");
                    assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " the text stays at its top");
                    assertEquals(0, pastTheEdge(text), 0, what + " the text inside its edges");
                    if (platform.isAndroid()) {
                        // Compose's text field has no overscroll of its own and a parent never stretches for it
                        assertEquals(0, pastTheEdge(page.getContent()), 0, what + " the page inside its edges");
                    } else {
                        assertTrue(pastTheEdge(page.getContent()) > 0, what + " goes past it");
                        var stretchBounce = ((FingerScroller) page.getProperties().get(Scrolling.class)).bounce;
                        SpringTransitions.interpolate(stretchBounce, 1);
                        stretchBounce.stop();
                    }

                    scrollTo(page, 50);
                    scrollTo(inner, range - 20);
                    long[] nanos = clock(page);
                    FingerScroller.install(inner).nanoTime = () -> nanos[0];
                    var on = area.lookup(".content");
                    double y = centerY(area);
                    fire(on, MouseEvent.MOUSE_PRESSED, y);
                    for (double dy = 10; dy <= 100; dy += 10) {
                        nanos[0] += TOUCH_NANOS;
                        fire(on, MouseEvent.MOUSE_DRAGGED, y - dy);
                    }
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text at its end");
                    if (platform.isAndroid()) {
                        assertEquals(0, pastTheEdge(text), 0, what + " and inside it");
                        assertEquals(50 + 90 - 20, Scrolling.getVerticalOffset(page), 1E-6, what + " the page takes the rest");
                        nanos[0] += 1_000_000_000L;
                        fire(on, MouseEvent.MOUSE_RELEASED, y - 100);
                        assertEquals(50 + 90 - 20, Scrolling.getVerticalOffset(page), 1E-6, what + " and stays");
                        continue;
                    }
                    assertTrue(pastTheEdge(text) > 0, what + " and past it");
                    assertEquals(50, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                    nanos[0] += 1_000_000_000L;
                    fire(on, MouseEvent.MOUSE_RELEASED, y - 100);
                    var bounce = ((FingerScroller) inner.getProperties().get(Scrolling.class)).bounce;
                    SpringTransitions.interpolate(bounce, 1);
                    bounce.stop();
                    assertEquals(0, pastTheEdge(text), 0, what + " back at its end");
                    assertEquals(50, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                }
            }
        });
    }

    // The nested scrolling of a Compose text field in a verticalScroll (TextFieldScroll.kt, ScrollableNode), in every
    // scheme on Android. The page takes what the text leaves at its end. If the page can't move either, the rest is
    // dropped, because neither the field nor onPostScroll of the page has an overscroll. If the finger turns around,
    // the text moves first. The page continues a fling that reaches the end of the text, and stops at its end without a
    // stretch. On the iPhone the UITextView shows a rubber band and bounces by itself, and the page stays.
    @FxTest
    public void textAreaHandsItsEdgesToThePageOnAndroid() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : PLATFORMS) {
                boolean compose = isCompose(platform);
                for (var scheme : schemes(platform)) {
                    var what = platform + " " + scheme;
                    var area = new TextArea(String.join("\n", IntStream.rangeClosed(1, 40).mapToObj(i -> "Line " + i).toList()));
                    area.setMinHeight(112);
                    area.setMaxHeight(112);
                    var page = page(platform, area);
                    MotionScenes.setAndroidMotion(page.getScene(), scheme);
                    page.applyCss();
                    var inner = (ScrollPane) area.lookup(".scroll-pane");
                    var text = inner.getContent();
                    var on = area.lookup(".content");
                    double range = text.getLayoutBounds().getHeight() - inner.getViewportBounds().getHeight();
                    double pageRange = page.getContent().getLayoutBounds().getHeight() - page.getViewportBounds().getHeight();
                    var outer = (FingerScroller) page.getProperties().get(Scrolling.class);

                    // up by 90 past the slop: 20 to the end of the text, 30 to the end of the page, and 40 past it
                    scrollTo(page, pageRange - 30);
                    scrollTo(inner, range - 20);
                    long[] nanos = clock(page);
                    var scrolling = FingerScroller.install(inner);
                    scrolling.nanoTime = () -> nanos[0];
                    double y = centerY(area);
                    fire(on, MouseEvent.MOUSE_PRESSED, y);
                    for (double dy = 10; dy <= 100; dy += 10) {
                        nanos[0] += TOUCH_NANOS;
                        fire(on, MouseEvent.MOUSE_DRAGGED, y - dy);
                    }
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text at its end");
                    if (compose) {
                        assertEquals(0, pastTheEdge(text), 0, what + " inside it");
                        assertEquals(pageRange, Scrolling.getVerticalOffset(page), 1E-6, what + " the page at its end");
                        assertEquals(0, pastTheEdge(page.getContent()), 0, what + " and inside it");
                    } else {
                        assertTrue(pastTheEdge(text) > 0, what + " past it");
                        assertEquals(pageRange - 30, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                        assertEquals(0, pastTheEdge(page.getContent()), 0, what + " inside its edges");
                    }

                    // back down by 60, which only moves the text
                    for (double dy = 90; dy >= 40; dy -= 10) {
                        nanos[0] += TOUCH_NANOS;
                        fire(on, MouseEvent.MOUSE_DRAGGED, y - dy);
                    }
                    if (compose) {
                        assertEquals(pageRange, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays at its end");
                        assertEquals(range - 60, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text follows the finger");
                    } else {
                        assertEquals(pageRange - 30, Scrolling.getVerticalOffset(page), 1E-6, what + " the page stays");
                    }
                    nanos[0] += 1_000_000_000L;
                    fire(on, MouseEvent.MOUSE_RELEASED, y - 40);

                    // A fling that reaches the end of the text. It is not tested on iOS, because the helper presses
                    // below the area. There the text sets its caret and scrolls it into view. The bounce of an inner
                    // scroller is covered by nestedPaneBouncesAtItsEnds.
                    if (!compose) {
                        assertEquals(Animation.Status.RUNNING, scrolling.bounce.getStatus(), what + " the text springs back");
                        SpringTransitions.interpolate(scrolling.bounce, 1);
                        scrolling.bounce.stop();
                        continue;
                    }
                    scrollTo(page, 50);
                    scrollTo(inner, range - 150);
                    flick(inner, on, false, 2000, 4, 1, 0);
                    var fling = scrolling.fling;
                    assertEquals(Animation.Status.RUNNING, fling.getStatus(), what + " flung");
                    double seconds = fling.getCycleDuration().toSeconds();
                    for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
                        assertTrue(t < seconds, what + " reaches its end");
                        fling.interpolate(t / seconds);
                    }
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text at its end");
                    assertEquals(Animation.Status.STOPPED, scrolling.bounce.getStatus(), what + " the text does not stretch");
                    assertEquals(Animation.Status.RUNNING, outer.fling.getStatus(), what + " the page goes on");
                    assertTrue(outer.fling.velocity > 0, what + " down the page at " + outer.fling.velocity);
                    assertTrue(playFlingToEnd(page) > 0, what + " the page moved on");

                    // the fling of the page stops at the end of the page, without a stretch
                    scrollTo(page, pageRange - 30);
                    scrollTo(inner, range - 150);
                    flick(inner, on, false, 2000, 4, 1, 0);
                    play(fling);
                    assertEquals(Animation.Status.RUNNING, outer.fling.getStatus(), what + " the page goes on to its end");
                    play(outer.fling);
                    assertEquals(pageRange, Scrolling.getVerticalOffset(page), 1E-6, what + " the page at its end");
                    assertEquals(Animation.Status.STOPPED, outer.bounce.getStatus(), what + " the page does not stretch");
                    assertEquals(Animation.Status.STOPPED, scrolling.bounce.getStatus(), what + " nor the text");

                    // if the page is already at its end, the fling stops at the end of the text
                    scrollTo(inner, range - 150);
                    flick(inner, on, false, 2000, 4, 1, 0);
                    play(fling);
                    assertEquals(range, Scrolling.getVerticalOffset(inner), 1E-6, what + " the text at its end again");
                    assertEquals(Animation.Status.STOPPED, outer.fling.getStatus(), what + " the page has no room");
                    assertEquals(Animation.Status.STOPPED, outer.bounce.getStatus(), what + " the page stays inside its edges");
                    assertEquals(Animation.Status.STOPPED, scrolling.bounce.getStatus(), what + " the text too");
                }
            }
        });
    }

    // A drag that scrolls the page moves the focus from a text field to the root, which hides the keyboard and keeps
    // the text. This is the default on iOS, as in SwiftUI since iOS 16. With NONE the field keeps the focus. This is
    // the default in UIKit, and on Android as in Compose.
    @FxTest
    public void scrollPutsTheKeyboardDown() throws Exception {
        FxTestToolkit.ensureStarted();
        for (MobileOs platform : PLATFORMS) {
            for (KeyboardDismissMode mode : new KeyboardDismissMode[]{null, KeyboardDismissMode.NONE, KeyboardDismissMode.ON_DRAG,
                    KeyboardDismissMode.INTERACTIVE}) {
                var what = platform + " " + mode;
                boolean dismiss = mode == null ? platform.isIos() : mode != KeyboardDismissMode.NONE;
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
                var page = FxTestToolkit.runAndWait(() -> page(platform, field));
                FxTestToolkit.showScene(page::getScene, 300, 400);
                var before = MobileTheme.getPlatform();
                FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
                try {
                    FxTestToolkit.runAndWait(() -> {
                        InputTraits.setKeyboardDismissMode(page, mode);
                        field.requestFocus();
                        long[] nanos = clock(page);
                        var row = ((VBox) page.getContent()).getChildren().get(3);
                        fire(row, MouseEvent.MOUSE_PRESSED, FINGER);
                        for (double dy = 10; dy <= 100; dy += 10) {
                            nanos[0] += TOUCH_NANOS;
                            fire(row, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
                        }
                        nanos[0] += 1_000_000_000L;
                        fire(row, MouseEvent.MOUSE_RELEASED, FINGER - 100);
                        assertTrue(Scrolling.getVerticalOffset(page) > 50, what + " scrolled to " + Scrolling.getVerticalOffset(page));
                        assertSame(dismiss ? page : field, page.getScene().getFocusOwner(), what);
                        assertEquals("Ada", field.getText(), what + " text");
                    });
                } finally {
                    FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(before));
                }
            }
        }
    }

    // INTERACTIVE hands the keyboard to the host once at the start of the drag, and the field keeps the focus until the
    // host closes the keyboard. ON_DRAG closes the keyboard right away, and so does INTERACTIVE if the host can't take
    // it.
    @FxTest
    public void interactiveScrollHandsTheKeyboardToTheFinger() throws Exception {
        FxTestToolkit.ensureStarted();
        for (MobileOs platform : PLATFORMS) {
            for (int run = 0; run < 3; run++) {
                var mode = run < 2 ? KeyboardDismissMode.INTERACTIVE : KeyboardDismissMode.ON_DRAG;
                boolean takes = run != 1;
                var what = platform + " " + mode + (takes ? "" : " declined");
                boolean follows = mode == KeyboardDismissMode.INTERACTIVE && takes;
                var field = FxTestToolkit.runAndWait(() -> new TextField("Ada"));
                var page = FxTestToolkit.runAndWait(() -> page(platform, field));
                FxTestToolkit.showScene(page::getScene, 300, 400);
                int[] handed = {0};
                FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardHandover(() -> {
                    handed[0]++;
                    return takes;
                }));
                try {
                    FxTestToolkit.runAndWait(() -> {
                        InputTraits.setKeyboardDismissMode(page, mode);
                        field.requestFocus();
                        long[] nanos = clock(page);
                        var row = ((VBox) page.getContent()).getChildren().get(3);
                        fire(row, MouseEvent.MOUSE_PRESSED, FINGER);
                        for (double dy = 10; dy <= 100; dy += 10) {
                            nanos[0] += TOUCH_NANOS;
                            fire(row, MouseEvent.MOUSE_DRAGGED, FINGER - dy);
                        }
                        nanos[0] += 1_000_000_000L;
                        fire(row, MouseEvent.MOUSE_RELEASED, FINGER - 100);
                        assertTrue(Scrolling.getVerticalOffset(page) > 50, what + " scrolled to " + Scrolling.getVerticalOffset(page));
                        assertEquals(mode == KeyboardDismissMode.INTERACTIVE ? 1 : 0, handed[0], what + " handed over");
                        assertSame(follows ? field : page, page.getScene().getFocusOwner(), what);
                    });
                } finally {
                    FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardHandover(null));
                }
            }
        }
    }

    // The host controls the keyboard during a drag. If the release never arrives, the control has to end when the
    // scroller stops or at the next press. Otherwise the keyboard would stay half open.
    @FxTest
    public void keyboardDragWithoutReleaseLetsGoOfTheKeyboard() throws Exception {
        FxTestToolkit.ensureStarted();
        double[] scrolled = {0};
        List<Double> released = new ArrayList<>();
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
            @Override
            public void moveBy(double pixels) {
                scrolled[0] += pixels;
            }

            @Override
            public void release(double pixelsPerSecond) {
                released.add(pixelsPerSecond);
            }

            @Override
            public double getShownOverlap() {
                return 200;
            }
        }));
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                long[] nanos = clock(page);
                var row = ((VBox) page.getContent()).getChildren().get(3);

                dragWithoutRelease(row, nanos, 100);
                assertEquals(-90, scrolled[0], 0.01, "down to the keyboard");
                fire(row, MouseEvent.MOUSE_PRESSED, FINGER);
                assertEquals(List.of(0.0), released, "the next press settles it");
                fire(row, MouseEvent.MOUSE_RELEASED, FINGER);
                assertEquals(List.of(0.0), released, "once");

                scrolled[0] = 0;
                released.clear();
                // the lift of the tap moved the focus to the pane
                field.requestFocus();
                dragWithoutRelease(row, nanos, 100);
                assertEquals(-90, scrolled[0], 0.01, "down to the keyboard again");
                ((FingerScroller) page.getProperties().get(Scrolling.class)).stop();
                assertEquals(List.of(0.0), released, "a stop settles it");

                released.clear();
                field.requestFocus();
                dragWithoutRelease(row, nanos, 100);
                ((FingerScroller) page.getProperties().get(Scrolling.class)).uninstall();
                assertEquals(List.of(0.0), released, "an uninstall settles it");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(null));
        }
    }

    // INTERACTIVE on Android works like imeNestedScroll in Compose. A drag down moves an open keyboard and the content
    // stays. A drag up at the end of the content opens the keyboard again for the focused field. Each release hands the
    // rest to the keyboard. ON_DRAG still closes it right away.
    @FxTest
    public void interactiveScrollMovesTheKeyboardOnAndroid() throws Exception {
        FxTestToolkit.ensureStarted();
        double[] scrolled = {0};
        List<Double> released = new ArrayList<>();
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
            @Override
            public void moveBy(double pixels) {
                scrolled[0] += pixels;
            }

            @Override
            public void release(double pixelsPerSecond) {
                released.add(pixelsPerSecond);
            }

            @Override
            public double getShownOverlap() {
                return 200;
            }
        }));
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                long[] nanos = clock(page);
                var row = ((VBox) page.getContent()).getChildren().get(3);

                drag(row, nanos, 100);
                assertEquals(-90, scrolled[0], 0.01, "down to the keyboard, from the slop on");
                assertEquals(0, Scrolling.getVerticalOffset(page), 0.01, "the content stays");
                assertEquals(List.of(0.0), released, "settles where it is nearer");
                assertSame(field, scene.getFocusOwner(), "keeps the focus");

                scrolled[0] = 0;
                released.clear();
                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                page.setVvalue(page.getVmax());
                FxTestToolkit.runLayoutPulse(scene);
                double end = Scrolling.getVerticalOffset(page);
                drag(row, nanos, -100);
                assertEquals(90, scrolled[0], 0.01, "up past the end to the keyboard");
                assertEquals(end, Scrolling.getVerticalOffset(page), 0.01, "the content stays at its end");
                assertEquals(1, released.size(), "released");

                scrolled[0] = 0;
                released.clear();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.ON_DRAG);
                drag(row, nanos, 100);
                assertEquals(0, scrolled[0], "ON_DRAG moves no keyboard");
                assertEquals(List.of(), released);
                assertSame(root, scene.getFocusOwner(), "ON_DRAG");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(null));
        }
    }

    // A drag up opens the keyboard to the height reported by the host. A rotation can shrink the keyboard without an
    // animation, and then the root still has the old height.
    @FxTest
    public void dragOpensTheKeyboardAsFarAsTheHostShowsIt() throws Exception {
        FxTestToolkit.ensureStarted();
        double[] scrolled = {0};
        FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
            @Override
            public void moveBy(double pixels) {
                scrolled[0] += pixels;
            }

            @Override
            public void release(double pixelsPerSecond) {
            }

            @Override
            public double getShownOverlap() {
                return 224;
            }
        }));
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(328, Duration.millis(250), Motion.STANDARD);
                root.setKeyboardOverlap(224, Duration.ZERO, Motion.STANDARD);
                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                page.setVvalue(page.getVmax());
                FxTestToolkit.runLayoutPulse(scene);
                long[] nanos = clock(page);
                var row = ((VBox) page.getContent()).getChildren().get(3);

                drag(row, nanos, -300);
                assertEquals(240, scrolled[0], 0.01, "up to the step that passes 224, the rest goes past the end");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> SystemServices.setSystemKeyboardScroll(null));
        }
    }

    // Like onPreFling and onPostFling of imeNestedScroll in Compose. A flick down closes an open keyboard, and a flick
    // up at the end of the content opens it. Otherwise the content keeps the speed. A canceled touch releases the
    // keyboard without speed.
    @FxTest
    public void releaseHandsTheKeyboardTheFlickOnAndroid() throws Exception {
        FxTestToolkit.ensureStarted();
        List<Double> released = new ArrayList<>();
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
                @Override
                public void moveBy(double pixels) {
                }

                @Override
                public void release(double pixelsPerSecond) {
                    released.add(pixelsPerSecond);
                }

                @Override
                public double getShownOverlap() {
                    return 200;
                }
            });
            ControlClock.setMode(ControlClock.Mode.MANUAL);
        });
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                page.setVvalue(page.getVmax());
                long[] nanos = clock(page);
                var fling = FingerScroller.install(page).fling;
                var row = ((VBox) page.getContent()).getChildren().get(3);
                double end = Scrolling.getVerticalOffset(page);

                flick(row, nanos, 100);
                assertEquals(1, released.size(), "released");
                assertTrue(released.get(0) < -1000, "toward hidden while up: " + released.get(0));
                assertNotEquals(Animation.Status.RUNNING, fling.getStatus(), "the content keeps none");
                assertEquals(end, Scrolling.getVerticalOffset(page), 0.01, "the content stays");

                released.clear();
                root.setKeyboardOverlap(0, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                page.setVvalue(page.getVmax());
                flick(row, nanos, -100);
                assertEquals(1, released.size(), "released");
                assertTrue(released.get(0) > 1000, "toward shown at the end: " + released.get(0));
                assertNotEquals(Animation.Status.RUNNING, fling.getStatus(), "the content keeps none at its end");

                released.clear();
                root.setKeyboardOverlap(50, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                page.setVvalue(page.getVmax());
                flick(row, nanos, 100);
                assertEquals(1, released.size(), "released");
                assertTrue(released.get(0) < -1000, "down past hidden: " + released.get(0));
                assertEquals(Animation.Status.RUNNING, fling.getStatus(), "the content keeps it once the keyboard is down");
                assertEquals(released.get(0), fling.velocity, 0.01, "all of it");
                fling.stop();

                released.clear();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                dragWithoutRelease(row, nanos, 100);
                Event.fireEvent(row, new Event(Gestures.CANCELED));
                assertEquals(List.of(0.0), released, "a canceled touch settles it");
                fire(row, MouseEvent.MOUSE_RELEASED, FINGER + 100);
                assertEquals(List.of(0.0), released, "once");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                ControlClock.setMode(ControlClock.Mode.SYSTEM);
                SystemServices.setSystemKeyboardScroll(null);
            });
        }
    }

    // Like onPreFling of imeNestedScroll in Compose: a flick down first closes the keyboard along the spline. The
    // content continues the fling once the keyboard is hidden, with the speed that is left on the spline.
    @FxTest
    public void flickThatClosesTheKeyboardFlingsTheListOnOnAndroid() throws Exception {
        FxTestToolkit.ensureStarted();
        List<Double> released = new ArrayList<>();
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
                @Override
                public void moveBy(double pixels) {
                }

                @Override
                public void release(double pixelsPerSecond) {
                    released.add(pixelsPerSecond);
                }

                @Override
                public double getShownOverlap() {
                    return 200;
                }
            });
            ControlClock.setMode(ControlClock.Mode.MANUAL);
        });
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                page.setVvalue(page.getVmax());
                FxTestToolkit.runLayoutPulse(scene);
                long[] nanos = clock(page);
                var fling = FingerScroller.install(page).fling;
                var content = page.getContent();

                fire(content, MouseEvent.MOUSE_PRESSED, FINGER);
                for (int i = 1; i <= 10; i++) {
                    nanos[0] += TOUCH_NANOS;
                    fire(content, MouseEvent.MOUSE_DRAGGED, FINGER + 10 * i);
                }
                fire(content, MouseEvent.MOUSE_RELEASED, FINGER + 100);
                assertEquals(1, released.size(), "released");
                double velocity = released.get(0);
                assertTrue(velocity < -1000, "toward hidden: " + velocity);
                assertNotEquals(Animation.Status.RUNNING, fling.getStatus(), "the keyboard takes the speed first");

                // the 200 less the 90 that the drag took, in steps of a millisecond
                double way = Motion.SCROLL_SPLINE.computeDistance(velocity);
                int millis = 0;
                while (-Motion.SCROLL_SPLINE.computePosition(way, millis / 1000.0) < 110) {
                    millis++;
                }
                double leftover = (Motion.SCROLL_SPLINE.computePosition(way, millis / 1000.0)
                        - Motion.SCROLL_SPLINE.computePosition(way, (millis - 1) / 1000.0)) * 1000;
                ControlClock.advance((millis - 2) * 1_000_000L);
                assertNotEquals(Animation.Status.RUNNING, fling.getStatus(), "while the keyboard goes down");
                ControlClock.advance(4_000_000L);
                assertEquals(Animation.Status.RUNNING, fling.getStatus(), "on once it is down");
                assertEquals(leftover, fling.velocity, Math.abs(leftover) * 0.01, "with the spline's speed at hidden");
                assertTrue(Math.abs(fling.velocity) < Math.abs(velocity), "slower than the release");

                fling.stop();
                root.setKeyboardOverlap(200, Duration.ZERO, Motion.STANDARD);
                flick(content, nanos, 100);
                fire(content, MouseEvent.MOUSE_PRESSED, FINGER);
                ControlClock.advance((millis + 2) * 1_000_000L);
                assertNotEquals(Animation.Status.RUNNING, fling.getStatus(), "a press while the keyboard goes down stops it");
                fire(content, MouseEvent.MOUSE_RELEASED, FINGER);
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                ControlClock.setMode(ControlClock.Mode.SYSTEM);
                SystemServices.setSystemKeyboardScroll(null);
            });
        }
    }

    // the same with the keyboard a fraction of a pixel from hidden, which the spline passes before a millisecond
    @FxTest
    public void flickThatClosesTheKeyboardAtOnceFlingsTheListOnWithItsSpeed() throws Exception {
        FxTestToolkit.ensureStarted();
        List<Double> released = new ArrayList<>();
        FxTestToolkit.runAndWait(() -> {
            SystemServices.setSystemKeyboardScroll(new SystemServices.KeyboardScroll() {
                @Override
                public void moveBy(double pixels) {
                }

                @Override
                public void release(double pixelsPerSecond) {
                    released.add(pixelsPerSecond);
                }

                @Override
                public double getShownOverlap() {
                    return 90.5;
                }
            });
            ControlClock.setMode(ControlClock.Mode.MANUAL);
        });
        try {
            FxTestToolkit.runAndWait(() -> {
                var field = new TextField("Ada");
                var page = page(MobileOs.ANDROID, field);
                var scene = page.getScene();
                var root = new MobileRoot(page);
                scene.setRoot(root);
                FxTestToolkit.runLayoutPulse(scene);
                InputTraits.setKeyboardDismissMode(page, KeyboardDismissMode.INTERACTIVE);
                field.requestFocus();
                root.setKeyboardOverlap(90.5, Duration.ZERO, Motion.STANDARD);
                FxTestToolkit.runLayoutPulse(scene);
                page.setVvalue(page.getVmax());
                long[] nanos = clock(page);
                var fling = FingerScroller.install(page).fling;
                var row = ((VBox) page.getContent()).getChildren().get(3);

                flick(row, nanos, 100);
                assertEquals(1, released.size(), "released");
                double velocity = released.get(0);
                assertTrue(velocity < -1000, "toward hidden: " + velocity);
                ControlClock.advance(1_000_000L);
                assertEquals(Animation.Status.RUNNING, fling.getStatus(), "on once it is down");
                assertEquals(velocity, fling.velocity, Math.abs(velocity) * 0.01, "with about the release's speed");
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                ControlClock.setMode(ControlClock.Mode.SYSTEM);
                SystemServices.setSystemKeyboardScroll(null);
            });
        }
    }

    // [px] drags down from the usual start of the finger, without a release
    private static void dragWithoutRelease(Node row, long[] nanos, double down) {
        fire(row, MouseEvent.MOUSE_PRESSED, FINGER);
        for (int i = 1; i <= 10; i++) {
            nanos[0] += TOUCH_NANOS;
            fire(row, MouseEvent.MOUSE_DRAGGED, FINGER + down * i / 10);
        }
    }

    // [px] drags down from the usual start of the finger, and releases a second later
    private static void drag(Node row, long[] nanos, double down) {
        dragWithoutRelease(row, nanos, down);
        nanos[0] += 1_000_000_000L;
        fire(row, MouseEvent.MOUSE_RELEASED, FINGER + down);
    }

    // [px] drags down from the usual start of the finger, and releases at once
    private static void flick(Node row, long[] nanos, double down) {
        dragWithoutRelease(row, nanos, down);
        fire(row, MouseEvent.MOUSE_RELEASED, FINGER + down);
    }

    // A text area follows every drag even if the caret scrolled it before, for example after a tap into the text. This
    // also works after the area got shorter because of a keyboard. UITextView and text fields in Compose do the same.
    // The skin of the area rounds the position through scrollTop, so a drag in the middle of the text could be slightly
    // past an edge. With the motion of UIKit this started a rubber band that took over the next drags (Android 16, Edit
    // menu page).
    @FxTest
    public void textAreaScrolledByTheCaretFollowsTheFinger() throws Exception {
        FxTestToolkit.ensureStarted();
        for (MobileOs platform : PLATFORMS) {
            for (var scheme : schemes(platform)) {
                var what = platform + " " + scheme;
                var area = FxTestToolkit.runAndWait(() -> new TextArea(String.join("\n", IntStream.rangeClosed(1, 60).mapToObj(i -> "Line " + i).toList())));
                var page = FxTestToolkit.runAndWait(() -> {
                    area.setMinHeight(112);
                    area.setMaxHeight(112);
                    var created = page(platform, area);
                    MotionScenes.setAndroidMotion(created.getScene(), scheme);
                    created.applyCss();
                    return created;
                });
                FxTestToolkit.showScene(page::getScene, 300, 400);
                FxTestToolkit.runAndWait(() -> {
                    area.requestFocus();
                    area.positionCaret(area.getText().indexOf("Line 50"));
                });
                // the skin scrolls the caret into view after the event
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var inner = (ScrollPane) area.lookup(".scroll-pane");
                    assertTrue(area.isFocused(), what + " focused");
                    assertTrue(Scrolling.getVerticalOffset(inner) > 800, what + " the caret scrolled the text to " + Scrolling.getVerticalOffset(inner));
                    assertFollowsTheFinger(what, page, area);

                    area.setMinHeight(90);
                    area.setMaxHeight(90);
                    page.layout();
                    assertFollowsTheFinger(what + " shorter", page, area);
                });
            }
        }
    }

    // If the text fits, a text area with one row that can grow to six rows stays where it is under a drag up or down. A
    // UITextView does not bounce in this case because alwaysBounceVertical is off, unlike in a list. A text field in
    // Compose does not move either.
    @FxTest
    public void textAreaThatFitsStaysUnderADrag() throws Exception {
        FxTestToolkit.ensureStarted();
        for (MobileOs platform : PLATFORMS) {
            for (String text : new String[]{"", "Hi"}) {
                var area = FxTestToolkit.runAndWait(() -> {
                    var created = new TextArea(text);
                    created.setWrapText(true);
                    created.setPrefRowCount(1);
                    InputTraits.setMaxRows(created, 6);
                    return created;
                });
                var scene = FxTestToolkit.showScene(() -> {
                    var created = new Scene(new VBox(area), 300, 400);
                    created.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1.0));
                    created.getPreferences().setReducedMotion(false);
                    return created;
                }, 300, 400);
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    var inner = (ScrollPane) area.lookup(".scroll-pane");
                    var content = inner.getContent();
                    var scrolling = (FingerScroller) inner.getProperties().get(Scrolling.class);
                    for (var scheme : schemes(platform)) {
                        var what = platform + " " + scheme + " '" + text + "'";
                        MotionScenes.setAndroidMotion(scene, scheme);
                        assertEquals(inner.getViewportBounds().getHeight(), content.getLayoutBounds().getHeight(), 0, what + " the text fits");
                        for (double pixels : new double[]{60, -60}) {
                            long[] nanos = {0};
                            scrolling.nanoTime = () -> nanos[0];
                            double y = centerY(area);
                            fire(content, MouseEvent.MOUSE_PRESSED, y);
                            for (double dy = 10; dy <= Math.abs(pixels); dy += 10) {
                                nanos[0] += TOUCH_NANOS;
                                fire(content, MouseEvent.MOUSE_DRAGGED, y + Math.signum(pixels) * dy);
                                assertEquals(0, pastTheEdge(content), 0, what + " by " + dy * Math.signum(pixels) + " stays");
                            }
                            nanos[0] += 1_000_000_000L;
                            fire(content, MouseEvent.MOUSE_RELEASED, y + pixels);
                            assertEquals(0, Scrolling.getVerticalOffset(inner), 0, what + " at its top");
                            assertEquals(Animation.Status.STOPPED, scrolling.bounce.getStatus(), what + " nothing to spring back");
                        }
                    }
                });
            }
        }
    }

    // repeats a drag down by 60 px and up by 40 px, which is 50 px and 30 px past the slop
    private static void assertFollowsTheFinger(String what, ScrollPane page, TextArea area) {
        var inner = (ScrollPane) area.lookup(".scroll-pane");
        var bounce = ((FingerScroller) inner.getProperties().get(Scrolling.class)).bounce;
        double pageAt = Scrolling.getVerticalOffset(page);
        for (int i = 0; i < 20; i++) {
            for (double pixels : new double[]{60, -40}) {
                double before = Scrolling.getVerticalOffset(inner);
                dragArea(page, area, pixels);
                var step = what + " " + i + " by " + pixels + " from " + before;
                assertEquals(before - pixels + Math.signum(pixels) * 10, Scrolling.getVerticalOffset(inner), 1E-6, step + " the text follows the finger");
                assertEquals(0, pastTheEdge(inner.getContent()), 0, step + " inside its edges");
                assertEquals(Animation.Status.STOPPED, bounce.getStatus(), step + " nothing to spring back");
                assertEquals(pageAt, Scrolling.getVerticalOffset(page), 0, step + " the page stays");
            }
        }
    }

    // plays a fling frame by frame until it stops, at an edge or at its end
    private static void play(FingerScroller.FlingTransition fling) {
        double seconds = fling.getCycleDuration().toSeconds();
        for (double t = FRAME_SECONDS; fling.getStatus() == Animation.Status.RUNNING; t += FRAME_SECONDS) {
            fling.interpolate(Math.min(1, t / seconds));
        }
    }

    // presses the middle of the area, drags it by the pixels in steps of 10, holds and lifts
    private static void dragArea(ScrollPane page, TextArea area, double pixels) {
        long[] nanos = clock(page);
        if (area.lookup(".scroll-pane").getProperties().get(Scrolling.class) instanceof FingerScroller inner) {
            inner.nanoTime = () -> nanos[0];
        }
        var on = area.lookup(".content");
        double y = centerY(area);
        fire(on, MouseEvent.MOUSE_PRESSED, y);
        for (double dy = 10; dy <= Math.abs(pixels); dy += 10) {
            nanos[0] += TOUCH_NANOS;
            fire(on, MouseEvent.MOUSE_DRAGGED, y + Math.signum(pixels) * dy);
        }
        nanos[0] += 1_000_000_000L;
        fire(on, MouseEvent.MOUSE_RELEASED, y + pixels);
    }

    // presses a line of the inner pane, drags it by the pixels in steps of 10, holds and lifts
    private static void dragOnce(ScrollPane page, ScrollPane inner, double pixels) {
        long[] nanos = clock(page);
        FingerScroller.install(inner).nanoTime = () -> nanos[0];
        var line = ((VBox) inner.getContent()).getChildren().get(3);
        fire(line, MouseEvent.MOUSE_PRESSED, FINGER);
        for (double dy = 10; dy <= Math.abs(pixels); dy += 10) {
            nanos[0] += TOUCH_NANOS;
            fire(line, MouseEvent.MOUSE_DRAGGED, FINGER + Math.signum(pixels) * dy);
        }
        nanos[0] += 1_000_000_000L;
        fire(line, MouseEvent.MOUSE_RELEASED, FINGER + pixels);
    }

    // 20 lines in a pane of 112 px, as in the sampler
    private static ScrollPane lines() {
        var lines = new VBox();
        for (int i = 1; i <= 20; i++) {
            lines.getChildren().add(new Label("Line " + i));
        }
        var scroll = new ScrollPane(lines);
        scroll.setMinHeight(112);
        scroll.setMaxHeight(112);
        return scroll;
    }

    /**
     * [px] the distance of a fling on the platform. For UIScrollView it is the measured formula, (speed - 10 px/s) *
     * 0.4995 s. For Android it is Scroller.getSplineFlingDistance at a density of 1 and at most 8000 px/s.
     */
    private static double nativeDistance(MobileOs platform, double pixelsPerSecond) {
        double speed = Math.abs(pixelsPerSecond);
        if (platform.isIos()) {
            return Math.signum(pixelsPerSecond) * (speed - 10) * 0.4995;
        }
        return Math.signum(pixelsPerSecond) * SPLINE_DECELERATION
                * Math.pow(0.35 * Math.min(speed, 8000) / SPLINE_DECELERATION, SPLINE_RATE / (SPLINE_RATE - 1));
    }

    // [s] the duration of a fling on the platform. For UIScrollView it is the time until the speed is down to 10 px/s.
    // For Android it is Scroller.getSplineFlingDuration.
    private static double nativeSeconds(MobileOs platform, double pixelsPerSecond) {
        double speed = Math.abs(pixelsPerSecond);
        return platform.isIos()
                ? 0.4995 * Math.log(speed / 10)
                : Math.pow(0.35 * Math.min(speed, 8000) / SPLINE_DECELERATION, 1 / (SPLINE_RATE - 1));
    }

    // a page in the scroller of the theme with the nodes at the top, long enough for any fling
    private static ScrollPane longPage(MobileOs platform, Node... nodes) {
        var filler = new Region();
        filler.setMinHeight(20000);
        var all = new Node[nodes.length + 1];
        System.arraycopy(nodes, 0, all, 0, nodes.length);
        all[nodes.length] = filler;
        return page(platform, all);
    }

    // a pane in the scroller of the theme that scrolls sideways, e.g. a row of chips
    private static ScrollPane widePage(MobileOs platform) {
        var wide = new Region();
        wide.setMinSize(20000, 100);
        var scroll = new ScrollPane(wide);
        var scene = new Scene(scroll, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(false);
        FingerScroller.installHorizontal(scroll);
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    private static void scrollTo(ScrollPane scroll, double offset) {
        scroll.setVvalue(offset / (scroll.getContent().getLayoutBounds().getHeight() - scroll.getViewportBounds().getHeight()));
        scroll.layout();
    }

    private static FingerScroller flick(ScrollPane scroll, double pixelsPerSecond, int drags, int batch, long gapNanos) {
        return flick(scroll, scroll.getContent(), false, pixelsPerSecond, drags, batch, gapNanos);
    }

    /**
     * Presses the target and drags it at a steady speed, which the screen reports every 8 ms, then lifts with
     * the last drag
     *
     * @param scroller        the pane or the flow of a list, with the clock the drags are handled by
     * @param pixelsPerSecond of the content toward its end, so of a finger that moves up or to the left
     * @param batch           drags that the scroller handles together, when the last of them happens
     * @param gapNanos        between the drags of a batch
     */
    private static FingerScroller flick(Node scroller, Node target, boolean sideways, double pixelsPerSecond, int drags, int batch, long gapNanos) {
        var scrolling = (FingerScroller) scroller.getProperties().get(Scrolling.class);
        long[] nanos = {0};
        scrolling.nanoTime = () -> nanos[0];
        fire(target, MouseEvent.MOUSE_PRESSED, finger(sideways, pixelsPerSecond, 0));
        for (int i = 1; i <= drags; i++) {
            int last = Math.min(drags, (i + batch - 1) / batch * batch);
            nanos[0] = last * TOUCH_NANOS - (last - i) * gapNanos;
            fire(target, MouseEvent.MOUSE_DRAGGED, finger(sideways, pixelsPerSecond, i));
        }
        nanos[0] += gapNanos;
        fire(target, MouseEvent.MOUSE_RELEASED, finger(sideways, pixelsPerSecond, drags));
        return scrolling;
    }

    // where in the scene the finger of a flick is after a number of drags
    private static Point2D finger(boolean sideways, double pixelsPerSecond, int drags) {
        double at = FINGER - pixelsPerSecond * drags * TOUCH_NANOS * 1E-9;
        return sideways ? new Point2D(at, 50) : new Point2D(150, at);
    }

    /**
     * The samples that the system reports for the finger of {@link #flick}, on a separate clock
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(boolean sideways, double pixelsPerSecond, int drags, long restNanos) {
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        for (int i = 0; i <= drags; i++) {
            var scene = finger(sideways, pixelsPerSecond, i);
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = scene.getX();
            y[i] = scene.getY();
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
    }

    // plays a fling to its end and returns the [px] that the page moved
    private static double playFlingToEnd(ScrollPane scroll) {
        var fling = ((FingerScroller) scroll.getProperties().get(Scrolling.class)).fling;
        assertEquals(Animation.Status.RUNNING, fling.getStatus(), "flung");
        double released = Scrolling.getVerticalOffset(scroll);
        fling.interpolate(1);
        assertEquals(Animation.Status.STOPPED, fling.getStatus(), "over");
        return Scrolling.getVerticalOffset(scroll) - released;
    }

    // [px] the distance of the rubber band past an edge, or the additional scale of the stretch. It is 0 at rest.
    private static double pastTheEdge(Node content) {
        double past = 0;
        for (var transform : transforms(content)) {
            if (transform instanceof Translate shift) {
                past += Math.abs(shift.getY());
            } else if (transform instanceof Scale stretch) {
                past += stretch.getY() - 1;
            }
        }
        return past;
    }

    // The transforms from the content up to the scroller. The stretch and the rubber band can be on any of them.
    private static List<Transform> transforms(Node content) {
        var transforms = new ArrayList<Transform>();
        for (Node node = content; node != null && !(node.getProperties().get(Scrolling.class) instanceof FingerScroller); node = node.getParent()) {
            transforms.addAll(node.getTransforms());
        }
        return transforms;
    }

    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene) {
        fire(target, type, scene, true);
    }

    /**
     * @param byTouch whether JavaFX synthesized the event from a touch, false for the events of the device console
     */
    private static void fire(Node target, EventType<MouseEvent> type, Point2D scene, boolean byTouch) {
        Event.fireEvent(target, new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, byTouch, false, false, null));
    }

    // a page in the scroller of the theme with the nodes at the top and rows below them to scroll
    private static ScrollPane page(MobileOs platform, Node... nodes) {
        var rows = new VBox(nodes);
        for (int i = 0; i < 40; i++) {
            rows.getChildren().add(new ListItem());
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var scene = new Scene(scroll, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(false);
        FingerScroller.install(scroll);
        // the first pass creates the skins
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    // the clock of the scroller, which stands still unless the test moves it
    private static long[] clock(ScrollPane scroll) {
        long[] nanos = new long[1];
        FingerScroller.install(scroll).nanoTime = () -> nanos[0];
        return nanos;
    }

    private static double centerY(Node node) {
        return node.localToScene(0, node.getLayoutBounds().getHeight() / 2).getY();
    }

    private static boolean isPressed(Node node) {
        return node instanceof ButtonBase button ? button.isArmed() : node.getPseudoClassStates().contains(Gestures.ACTIVE);
    }

    private static boolean isRippling(Node node) {
        return node.lookup(".ripple").getPseudoClassStates().contains(PseudoClass.getPseudoClass("showing"));
    }

    @FxTest
    public void absorbLikeEdgeEffect() {
        // onAbsorb passes 13 times the speed of the fling [px/s] to the spring, which peaks at
        // v / wd * exp(-zeta * w * t) * sin(wd * t) where tan(wd * t) = wd / (zeta * w)
        double w = 24.657, zeta = 0.98, wd = w * Math.sqrt(1 - zeta * zeta);
        double v = 2000 * FingerScroller.ABSORB_VELOCITY_FACTOR;
        double t = Math.atan(wd / (zeta * w)) / wd;
        double expected = v / wd * Math.exp(-zeta * w * t) * Math.sin(wd * t);
        double peak = 0;
        for (double s = 0; s < 0.5; s += 1E-4) {
            peak = Math.max(peak, Motion.STRETCH.computeDisplacement(0, v, s));
        }
        assertEquals(expected, peak, 0.5);
        assertEquals(393, peak, 1, "a 2000 px/s fling pulls about half of an 800 px screen");
        assertEquals(0.0236, Scrolling.computeStretch(peak, 800), 1E-4, "and stretches the content by 2.4 %");
    }

    @FxTest
    public void absorbStopsAtAViewport() throws Exception {
        FxTestToolkit.ensureStarted();
        FxTestToolkit.runAndWait(() -> {
            // as in FingerScroller.onBounced: updateSpring in EdgeEffect holds mDistance at 1 with no velocity
            double height = 800;
            double[] shown = new double[1];
            var bounce = new SpringTransition[1];
            bounce[0] = new SpringTransition(0.5, value -> {
                if (value > height) {
                    bounce[0].continueFrom(height, 0);
                    value = height;
                }
                shown[0] = value;
            });
            bounce[0].setValue(0);
            bounce[0].animateTo(0, Motion.STRETCH, 8000 * FingerScroller.ABSORB_VELOCITY_FACTOR);
            double cycle = bounce[0].getCycleDuration().toSeconds();
            double peak = 0, previous = Double.MAX_VALUE, at = 0;
            for (double s = 0; s < cycle; s += 0.001) {
                SpringTransitions.interpolate(bounce[0], s / cycle);
                peak = Math.max(peak, shown[0]);
                if (shown[0] == height) {
                    at = s;
                }
            }
            assertEquals(height, peak, 0, "never past a viewport");
            assertTrue(at > 0, "held at the viewport");

            // and recedes from rest at the viewport, as a fresh spring from the viewport would
            double later = at + 0.05;
            SpringTransitions.interpolate(bounce[0], later / cycle);
            assertEquals(Motion.STRETCH.computeDisplacement(height, 0, later - at), bounce[0].getValue(), 1);
            SpringTransitions.interpolate(bounce[0], (cycle - 0.001) / cycle);
            assertTrue(Math.abs(bounce[0].getValue()) < 0.5, "settled before the cycle ends: " + bounce[0].getValue());
            assertEquals(Animation.Status.RUNNING, bounce[0].getStatus(), "never restarted");
            bounce[0].stop();
        });
    }

    @FxTest
    public void springsBack() {
        // The bounce of UIScrollView creeps back to the edge without passing it. It was measured on iOS 27 as an
        // exponential with 106 ms that starts 8 ms after the release.
        double settle = Motion.BOUNCE.computeSettleTime(100, 0, 0.5);
        assertTrue(settle > 0.4 && settle < 0.6, "bounce settles in " + settle + " s");
        for (double t = 0; t < 2; t += 0.001) {
            assertTrue(Motion.BOUNCE.computeDisplacement(100, 0, t) >= 0, "passes the edge at " + t);
        }
        for (double t = 0.05; t < 1; t += 0.001) {
            assertEquals(100 * Math.exp(-(t - 0.008) / 0.106), Motion.BOUNCE.computeDisplacement(100, 0, t), 0.5, "the exponential at " + t);
        }

        // a release with the finger still going out goes farther and comes back, bounded by the velocity it hands over
        double peak = 0;
        for (double t = 0; t < 1; t += 0.001) {
            peak = Math.max(peak, Motion.BOUNCE.computeDisplacement(0, 4000, t));
        }
        assertTrue(peak > 20 && peak < 35, "peak of the fastest bounce " + peak);

        // updateSpring in EdgeEffect, 24.657 rad/s at a damping ratio of 0.98
        double omega = 24.657, zeta = 0.98, damped = omega * Math.sqrt(1 - zeta * zeta), t = 0.05;
        assertEquals(Math.exp(-zeta * omega * t) * (Math.cos(damped * t) + zeta * omega / damped * Math.sin(damped * t)),
                Motion.STRETCH.computeDisplacement(1, 0, t), 1E-9);
        double stretchSettle = Motion.STRETCH.computeSettleTime(400, 0, 0.5);
        assertTrue(stretchSettle > 0.2 && stretchSettle < 0.5, "stretch recedes in " + stretchSettle + " s");
    }

    private static final MobileOs[] PLATFORMS = {MobileOs.IOS, MobileOs.ANDROID};
    // between two drags and between two pulses of a 120 Hz screen
    private static final long TOUCH_NANOS = 8_000_000;
    private static final double FRAME_SECONDS = 1 / 120.0;
    private static final long FRAME_NANOS = 1_000_000_000L / 120;
    private static final long MILLI = 1_000_000;
    // frames of a slow drag and the [px] its finger moves in each, 60 px/s
    private static final int SLOW_FRAMES = 120;
    private static final double SLOW_STEP = 0.5;
    // [scene px] where a flick starts along its axis
    private static final double FINGER = 300;
    // [px] the speed is the slope through samples on a straight line, and the content is set to the position on the
    // curve. So a fling only misses the end by rounding errors of a few hundred steps.
    private static final double WAY_TOLERANCE = 1E-6;
    // the time on the touch clock of the system when the finger went down, a day and a half after the phone started
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // Scroller.java at a density of 1: mFlingFriction * mPhysicalCoeff [px/s2] and DECELERATION_RATE
    private static final double SPLINE_DECELERATION = 0.015 * 9.80665 * 39.37 * 160 * 0.84;
    private static final double SPLINE_RATE = Math.log(0.78) / Math.log(0.9);
    // set on the indicator of a pull to refresh once the pull is past the threshold
    private static final PseudoClass ARMED = PseudoClass.getPseudoClass("armed");

}

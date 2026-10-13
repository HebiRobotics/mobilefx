package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The curves past an edge: UIScrollView's rubber band and its inverse, Android 12's stretch, and
 * the springs that bring either back, and the press that a scroll cancels, or that a control which the finger
 * rested on keeps on iOS
 *
 * @author Florian Enner
 * @since 09 Oct 2026
 */
public class ScrollingTest {

    @Test
    public void rubberBandLikeUIScrollView() {
        double height = 800;
        assertEquals(0, Scrolling.rubberBand(0, height), 0);
        // (1 - 1 / (x * 0.55 / d + 1)) * d
        assertEquals(51.46, Scrolling.rubberBand(100, height), 0.01);
        assertEquals(-51.46, Scrolling.rubberBand(-100, height), 0.01, "the same past the top");
        assertEquals(283.87, Scrolling.rubberBand(height, height), 0.01, "a whole screen of finger moves it a third");
        assertTrue(Scrolling.rubberBand(1E6, height) < height, "never a whole viewport");

        // slower than the finger from the first pixel on, and slower still the farther out
        double h = 1E-3;
        assertEquals(0.55, Scrolling.rubberBand(h, height) / h, 1E-3);
        double previous = Double.MAX_VALUE;
        for (double x = 0; x < 2000; x += 50) {
            double slope = (Scrolling.rubberBand(x + 1, height) - Scrolling.rubberBand(x, height));
            assertTrue(slope > 0 && slope < previous, "slope " + slope + " at " + x);
            previous = slope;
        }

        for (double x : new double[]{-1500, -300, -1, 0, 1, 42, 300, 1500}) {
            assertEquals(x, Scrolling.rubberBandOvershoot(Scrolling.rubberBand(x, height), height), 1E-6, "inverse at " + x);
        }
    }

    @Test
    public void stretchLikeEdgeEffect() {
        double height = 800;
        assertEquals(0, Scrolling.stretch(0, height), 0);
        // dampStretchVector: 0.016 * d + 0.016 * (1 - exp(-d * e / 0.33)) for d pulled viewports
        assertEquals(0.0123, Scrolling.stretch(100, height), 1E-4);
        assertEquals(0.0320, Scrolling.stretch(height, height), 1E-4);
        assertEquals(Scrolling.stretch(height, height), Scrolling.stretch(5 * height, height), 0, "stops at a pulled viewport");
        assertEquals(Scrolling.stretch(200, height), Scrolling.stretch(-200, height), 0, "the same at either edge");
        assertEquals(0, Scrolling.stretch(100, 0), 0, "before the first layout");

        double previous = -1;
        for (double pulled = 0; pulled <= height; pulled += 20) {
            double stretch = Scrolling.stretch(pulled, height);
            assertTrue(stretch > previous, "grows with the pull at " + pulled);
            previous = stretch;
        }
    }

    @Test
    public void stretchKeepsThePulledEdge() {
        double height = 800, range = 1200;
        double scale = 1 + Scrolling.stretch(-200, height);

        // pulled down at the top, the first row stays at the top and the rest moves down
        var top = new Scale(1, scale, 0, Scrolling.stretchPivot(-200, 0, height));
        assertEquals(0, top.transform(0, 0).getY(), 1E-9);
        assertTrue(top.transform(0, 400).getY() > 400, "moves toward the finger");

        // pulled up at the bottom, the last row stays at the bottom and the rest moves up
        var bottom = new Scale(1, scale, 0, Scrolling.stretchPivot(200, range, height));
        assertEquals(range + height, bottom.transform(0, range + height).getY(), 1E-9);
        assertTrue(bottom.transform(0, range + 400).getY() < range + 400, "moves toward the finger");

        // the same sideways, scrolled into the middle
        var left = new Scale(scale, 1, Scrolling.stretchPivot(-200, 300, height), 0);
        assertEquals(300, left.transform(300, 0).getX(), 1E-9);
        assertTrue(left.transform(700, 0).getX() > 700);
        var right = new Scale(scale, 1, Scrolling.stretchPivot(200, 300, height), 0);
        assertEquals(1100, right.transform(1100, 0).getX(), 1E-9);
        assertTrue(right.transform(700, 0).getX() < 700);
    }

    @Test
    public void skinDoesNotPanAlong() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            var rows = new VBox();
            for (int i = 0; i < 40; i++) {
                var row = new Region();
                row.setPrefHeight(50);
                rows.getChildren().add(row);
            }
            var scroll = new ScrollPane(rows);
            scroll.setPrefSize(300, 400);
            new Scene(scroll);
            Scrolling.install(scroll);
            scroll.applyCss();
            scroll.layout();
            scroll.setVvalue(scroll.getVmax());

            // with INPUT_TOUCH the skin pans past the edges by itself, on the S20 the end moved up with the finger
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
        });
    }

    private static void fire(Node target, EventType<MouseEvent> type, double sceneY) {
        Event.fireEvent(target, new MouseEvent(type, 150, sceneY, 150, sceneY, MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    @Test
    public void scrollCancelsThePress() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            int[] taps = new int[1];
            int[] fired = new int[1];
            var row = new ListRow();
            row.getTitle().setText("Row");
            row.gestures().onTap(() -> taps[0]++);
            var button = new Button("Button");
            button.setOnAction(event -> fired[0]++);
            var buttonRow = new ListRow(false);
            buttonRow.getTitle().setText("Button row");
            buttonRow.getTrailing().getChildren().add(button);
            var rows = new VBox(row, buttonRow);
            for (int i = 0; i < 40; i++) {
                rows.getChildren().add(new ListRow());
            }
            var scroll = new ScrollPane(rows);
            scroll.setFitToWidth(true);
            var scene = new Scene(scroll, 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            Scrolling.install(scroll);
            scroll.applyCss();
            scroll.applyCss();
            scroll.layout();

            // the row's own press and a button's in a row, from its text
            for (var target : new Node[]{row.getTitle(), button}) {
                var pressable = target == button ? button : row;
                double y = centerY(target);
                fire(target, MouseEvent.MOUSE_PRESSED, y);
                fire(target, MouseEvent.MOUSE_DRAGGED, y - Gestures.TOUCH_SLOP / 2);
                assertTrue(isPressed(pressable), pressable + " pressed within the slop");
                assertTrue(isRippling(pressable), pressable + " ripples within the slop");
                for (double to = y - 10; to >= y - 60; to -= 10) {
                    fire(target, MouseEvent.MOUSE_DRAGGED, to);
                }
                assertTrue(Scrolling.getOffset(scroll) > 0, "scrolled");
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
            for (var target : new Node[]{row.getTitle(), button}) {
                var pressable = target == button ? button : row;
                double y = centerY(target);
                fire(target, MouseEvent.MOUSE_PRESSED, y);
                assertTrue(isPressed(pressable), pressable + " pressed by a tap");
                fire(target, MouseEvent.MOUSE_RELEASED, y);            }
            assertEquals(1, taps[0], "row taps");
            assertEquals(1, fired[0], "button actions");
        });
    }

    // UIScrollView: 0.0 pt of scroll and the control acts at the lift after a rest of 0.10 s, it scrolls after 0.05 s
    @Test
    public void restedPressStaysWithAControlOnIos() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (long restMillis : new long[]{50, 120}) {
                    String name = platform + " after " + restMillis + " ms";
                    boolean kept = platform == MobileOs.IOS && restMillis == 120;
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
                    assertEquals(kept, Scrolling.getOffset(scroll) == 0, name + " the page stays at " + Scrolling.getOffset(scroll));
                    assertEquals(kept, button.isArmed(), name + " armed");
                    fire(button, MouseEvent.MOUSE_RELEASED, y - 80);
                    assertEquals(kept ? 1 : 0, fired[0], name + " fires at the lift");
                }
            }
        });
    }

    @Test
    public void restedPressOnARowScrolls() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            int[] taps = new int[1];
            var row = new ListRow();
            row.getTitle().setText("Row");
            row.gestures().onTap(() -> taps[0]++);
            var scroll = page(MobileOs.IOS, row);
            long[] nanos = clock(scroll);
            double y = centerY(row.getTitle());
            fire(row.getTitle(), MouseEvent.MOUSE_PRESSED, y);
            nanos[0] += 120_000_000;
            for (double to = y - 10; to >= y - 80; to -= 10) {
                fire(row.getTitle(), MouseEvent.MOUSE_DRAGGED, to);
            }
            assertTrue(Scrolling.getOffset(scroll) > 0, "scrolled");
            assertFalse(isPressed(row));
            fire(row.getTitle(), MouseEvent.MOUSE_RELEASED, y - 80);
            assertEquals(0, taps[0]);
        });
    }

    @Test
    public void controlsThatKeepARestedPress() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            var segments = new SegmentedControl("One", "Two");
            var spinner = new Spinner<Integer>(0, 10, 3);
            var row = new ListRow();
            var inRow = new CheckBox();
            row.getTrailing().getChildren().add(inRow);
            var area = new TextArea("Area");
            var scroll = page(MobileOs.IOS, new Button("Button"), new ToggleButton("Toggle"), new CheckBox("Check"),
                    new RadioButton("Radio"), new MenuButton("Menu"), new Chip("Chip"), new Switch(), segments, spinner, new TextField("Field"), new PasswordField(), row, area,
                    new Label("Label"), new Slider());
            long rest = Gestures.CONTROL_REST_NANOS;
            for (Node node : ((VBox) scroll.getContent()).getChildren()) {
                boolean control = node instanceof ButtonBase || node instanceof TextField
                        || node == segments || node == spinner;
                assertEquals(control, Gestures.isKeptByControl(node, scroll, rest), node.toString());
                assertFalse(Gestures.isKeptByControl(node, scroll, rest - 1), "sooner " + node);
            }
            for (Node part : new Node[]{segments.getSegments().get(1), spinner.lookup(".increment-arrow-button"),
                    spinner.lookup(".decrement-arrow-button"), spinner.getEditor(), inRow}) {
                assertTrue(Gestures.isKeptByControl(part, scroll, rest), part.toString());
            }
            assertFalse(Gestures.isKeptByControl(row.getTitle(), scroll, rest), "a row's own press");
            assertNotNull(area.lookup(".content"));
            assertFalse(Gestures.isKeptByControl(area.lookup(".content"), scroll, rest), "inside a text area");
            assertFalse(Gestures.isKeptByControl(scroll.getContent(), scroll, rest), "the page");
        });
    }

    // the nodes and rows to scroll under them in the theme's scroller
    private static ScrollPane page(MobileOs platform, Node... nodes) {
        var rows = new VBox(nodes);
        for (int i = 0; i < 40; i++) {
            rows.getChildren().add(new ListRow());
        }
        var scroll = new ScrollPane(rows);
        scroll.setFitToWidth(true);
        var scene = new Scene(scroll, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(false);
        Scrolling.install(scroll);
        // the first pass creates the skins
        scroll.applyCss();
        scroll.applyCss();
        scroll.layout();
        return scroll;
    }

    // the scroller's clock, which stands still unless the test moves it
    private static long[] clock(ScrollPane scroll) {
        long[] nanos = new long[1];
        Scrolling.install(scroll).nanoTime = () -> nanos[0];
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

    @Test
    public void absorbLikeEdgeEffect() {
        // onAbsorb hands 13 times the fling's px/s to the spring, which peaks at
        // v / wd * exp(-zeta * w * t) * sin(wd * t) where tan(wd * t) = wd / (zeta * w)
        double w = 24.657, zeta = 0.98, wd = w * Math.sqrt(1 - zeta * zeta);
        double v = 2000 * Scrolling.ABSORB_VELOCITY_FACTOR;
        double t = Math.atan(wd / (zeta * w)) / wd;
        double expected = v / wd * Math.exp(-zeta * w * t) * Math.sin(wd * t);
        double peak = 0;
        for (double s = 0; s < 0.5; s += 1E-4) {
            peak = Math.max(peak, Motion.STRETCH.displacement(0, v, s));
        }
        assertEquals(expected, peak, 0.5);
        assertEquals(393, peak, 1, "a 2000 px/s fling pulls about half of an 800 px screen");
        assertEquals(0.0236, Scrolling.stretch(peak, 800), 1E-4, "and stretches the content by 2.4 %");
    }

    @Test
    public void absorbStopsAtAViewport() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            // as in Scrolling.bounced, EdgeEffect's updateSpring holds mDistance at 1 with no velocity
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
            bounce[0].set(0);
            bounce[0].animateTo(Motion.STRETCH, 0, 8000 * Scrolling.ABSORB_VELOCITY_FACTOR);
            double cycle = bounce[0].getCycleDuration().toSeconds();
            double peak = 0, previous = Double.MAX_VALUE, at = 0;
            for (double s = 0; s < cycle; s += 0.001) {
                bounce[0].interpolate(s / cycle);
                peak = Math.max(peak, shown[0]);
                if (shown[0] == height) {
                    at = s;
                }
            }
            assertEquals(height, peak, 0, "never past a viewport");
            assertTrue(at > 0, "held at the viewport");

            // and recedes from rest from there, as a fresh spring from the viewport would
            double later = at + 0.05;
            bounce[0].interpolate(later / cycle);
            assertEquals(Motion.STRETCH.displacement(height, 0, later - at), bounce[0].getValue(), 1);
            bounce[0].interpolate((cycle - 0.001) / cycle);
            assertTrue(Math.abs(bounce[0].getValue()) < 0.5, "settled before the cycle ends: " + bounce[0].getValue());
            assertEquals(Animation.Status.RUNNING, bounce[0].getStatus(), "never restarted");
            bounce[0].stop();
        });
    }

    @Test
    public void springsBack() {
        // UIScrollView's bounce is critical, it creeps back to the edge without passing it
        double settle = Motion.BOUNCE.settleTime(100, 0, 0.5);
        assertTrue(settle > 0.4 && settle < 0.6, "bounce settles in " + settle + " s");
        for (double t = 0; t < 2; t += 0.001) {
            assertTrue(Motion.BOUNCE.displacement(100, 0, t) >= 0, "passes the edge at " + t);
        }

        // a fling into the edge goes out and comes back, bounded by the velocity it hands over
        double peak = 0;
        for (double t = 0; t < 1; t += 0.001) {
            peak = Math.max(peak, Motion.BOUNCE.displacement(0, 4000, t));
        }
        assertTrue(peak > 80 && peak < 100, "peak of the fastest bounce " + peak);

        // EdgeEffect's updateSpring, 24.657 rad/s at 0.98
        double omega = 24.657, zeta = 0.98, damped = omega * Math.sqrt(1 - zeta * zeta), t = 0.05;
        assertEquals(Math.exp(-zeta * omega * t) * (Math.cos(damped * t) + zeta * omega / damped * Math.sin(damped * t)),
                Motion.STRETCH.displacement(1, 0, t), 1E-9);
        double stretchSettle = Motion.STRETCH.settleTime(400, 0, 0.5);
        assertTrue(stretchSettle > 0.2 && stretchSettle < 0.5, "stretch recedes in " + stretchSettle + " s");
    }

}

package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Seven rows of the theme's height, the selected one in the band, a drag by rows selects where it
 * lets go, a flick goes on like the platform's fling onto a row and a tap turns the tapped row into
 * the middle. The skin's clock is the test's and a flicked wheel is played by hand.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelPickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void rowsAndBand() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e"));
                picker.setSelectedIndex(2);
                layOut(platform, picker);
                assertEquals(7 * 34, picker.getHeight(), platform.name());
                var band = (Region) picker.lookup(".selection");
                var rows = picker.lookupAll(".item").toArray(Node[]::new);
                assertEquals(band.getLayoutY(), rows[2].getLayoutY(), 0.5, platform.name());
            });
        }
    }

    @Test
    public void dragAndTap() throws Exception {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            layOut(MobileOs.IOS, picker);
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            // two rows up, held still before letting go
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 34));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 68));
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 68));
            assertEquals(2, picker.getSelectedIndex());
            // the row below the middle
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 34));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 34));
            assertEquals(3, picker.getSelectedIndex());
            // a drag far past the end stops on the last row
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 500));
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 500));
            assertEquals("f", picker.getSelectedItem());
        });
    }

    @Test
    public void fewerItemsKeepASelection() throws Exception {
        FxPlatform.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            picker.setSelectedIndex(5);
            layOut(MobileOs.IOS, picker);
            picker.getItems().setAll("x", "y");
            assertEquals("y", picker.getSelectedItem());
        });
    }

    @Test
    public void selectsAtRest() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f")));
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 400);
        double middle = FxPlatform.runAndWait(() -> picker.getHeight() / 2);
        // a tap two rows down turns the wheel, the selection follows when it stops
        FxPlatform.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 68));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 68));
            assertEquals(0, picker.getSelectedIndex(), "still turning");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> picker.getSelectedIndex() == 2));
    }

    @Test
    public void velocityOverQueuedDrags() {
        // a finger at 1000 px/s that the screen reports every 4 ms
        double speed = 1000;
        var even = new DragVelocity();
        even.press(0, 0);
        for (int i = 1; i <= 36; i++) {
            even.add(i * TOUCH_NANOS, speed * i * TOUCH_NANOS * 1E-9);
        }
        assertEquals(speed, even.get(), 1E-6);

        // three of them handled back to back once the FX thread is free, at the same time or microseconds apart
        for (long gap : new long[]{0, 20_000}) {
            var queued = new DragVelocity();
            queued.press(0, 0);
            for (int i = 1; i <= 36; i++) {
                queued.add(handledNanos(i, 36, 3, gap), speed * i * TOUCH_NANOS * 1E-9);
            }
            assertEquals(speed, queued.get(), 1E-6, gap + " ns apart");
            // lifted with the last of them
            queued.add(36 * TOUCH_NANOS + gap, speed * 36 * TOUCH_NANOS * 1E-9);
            assertEquals(speed, queued.get(), 1E-6, gap + " ns apart, lifted");
        }

        // a whole drag that queued up tells no speed
        var stalled = new DragVelocity();
        stalled.press(0, 0);
        for (int i = 1; i <= 10; i++) {
            stalled.add(STILL_NANOS + i * 20_000, 20 * i);
        }
        assertEquals(0, stalled.get(), 0, "one sample");

        // slower the longer the finger rests before it lifts, none after the window
        even.add(36 * TOUCH_NANOS + 50_000_000, speed * 36 * TOUCH_NANOS * 1E-9);
        assertEquals(speed / 2, even.get(), 0.05 * speed, "rested for half the window");
        even.add(36 * TOUCH_NANOS + STILL_NANOS, speed * 36 * TOUCH_NANOS * 1E-9);
        assertEquals(0, even.get(), 0, "rested");
    }

    @Test
    public void queuedDragsFlingAsFar() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                int[] rows = new int[3];
                long[] gaps = {0, 0, 20_000};
                for (int i = 0; i < rows.length; i++) {
                    var picker = wheel(platform, 200, 0);
                    flick(picker, 1000, 30, i == 0 ? 1 : 3, gaps[i]);
                    rows[i] = land(picker);
                }
                assertEquals(expectedRow(platform, 0, 1000, 30), rows[0], platform.name());
                assertEquals(rows[0], rows[1], platform + ", three drags at the same time");
                assertEquals(rows[0], rows[2], platform + ", three drags within 40 us");
            });
        }
    }

    @Test
    public void flickLandsOnTheProjectedRow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var picker = wheel(platform, 200, 20);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 1000, 30, 1, 0);
                double released = skin.offset.getValue();
                assertEquals(20 + 120 / 34.0, released, 1E-9, platform + " under the finger");
                assertEquals(Animation.Status.RUNNING, skin.spin.getStatus(), platform.name());

                // decelerates all the way and leaves the selection alone until it rests
                double seconds = skin.spin.getCycleDuration().toSeconds();
                double previous = released, step = Double.MAX_VALUE;
                for (int i = 1; i < 100; i++) {
                    skin.spin.interpolate(i / 100.0);
                    double at = skin.offset.getValue();
                    assertTrue(at > previous && at - previous < step, platform + " at " + i + " %: " + at);
                    step = at - previous;
                    previous = at;
                    assertEquals(20, picker.getSelectedIndex(), platform + " while it spins");
                }
                // 990 px/s * 0.4995 s on iOS, Scroller's 194.3 px at NumberPicker's 1000 px/s on Android
                int expected = expectedRow(platform, 20, 1000, 30);
                assertEquals(platform == MobileOs.IOS ? 38 : 29, expected);
                assertTrue(previous < expected && previous > expected - 0.1, platform + " arrives slowly: " + previous);
                skin.spin.interpolate(1);
                assertEquals(expected, picker.getSelectedIndex(), platform.name());
                assertEquals(expected, skin.offset.getValue(), 0, platform + " on a whole row");
                assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), platform.name());
                assertEquals(platform == MobileOs.IOS ? 2.30 : 0.545, seconds, 0.01, platform.name());
            });
        }
    }

    @Test
    public void fartherTakesLonger() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                double[] speeds = {300, 600, 1000, 3000};
                double[] seconds = new double[speeds.length];
                int[] rows = new int[speeds.length];
                for (int i = 0; i < speeds.length; i++) {
                    var picker = wheel(platform, 200, 0);
                    flick(picker, speeds[i], 30, 1, 0);
                    seconds[i] = ((WheelPickerSkin<?>) picker.getSkin()).spin.getCycleDuration().toSeconds();
                    rows[i] = land(picker);
                }
                for (int i = 1; i < 3; i++) {
                    assertTrue(rows[i] > rows[i - 1], platform + " rows " + rows[i - 1] + " < " + rows[i]);
                    assertTrue(seconds[i] > seconds[i - 1] + 0.05, platform + " seconds " + seconds[i - 1] + " < " + seconds[i]);
                }
                if (platform == MobileOs.ANDROID) {
                    // NumberPicker flings at an eighth of the platform's maximum
                    assertEquals(seconds[2], seconds[3], 0.02, "no faster than 1000 px/s");
                } else {
                    assertTrue(seconds[3] > seconds[2] + 0.05 && rows[3] > 2 * rows[2], "no maximum on iOS: " + rows[3] + " rows");
                }
            });
        }
    }

    @Test
    public void slowDragFollowsTheFinger() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new WheelPicker<>(IntStream.range(0, 60).boxed().toList()));
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 400);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            for (int i = 1; i <= 80; i++) {
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - i));
                assertEquals(i / 34.0, skin.offset.getValue(), 1E-9, "a pixel for a pixel");
            }
            // rests at 2.35 rows, so that it lifts without a speed
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 80));
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling");
            assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "springs onto the row");
            assertEquals(0, picker.getSelectedIndex(), "still turning");
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> picker.getSelectedIndex() == 2));
    }

    @Test
    public void flickRestsInThePulses() throws Exception {
        var picker = FxPlatform.runAndWait(() -> new WheelPicker<>(IntStream.range(0, 60).boxed().toList()));
        FxPlatform.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 400);
        FxPlatform.waitForEvents();
        int expected = expectedRow(MobileOs.ANDROID, 0, 1000, 30);
        FxPlatform.runAndWait(() -> {
            flick(picker, 1000, 30, 1, 0);
            assertEquals(0, picker.getSelectedIndex(), "still spinning");
        });
        FxPlatform.waitFor(3, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> picker.getSelectedIndex() == expected));
        FxPlatform.runAndWait(() -> {
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus());
            assertEquals(expected, skin.offset.getValue(), 0);
        });
    }

    @Test
    public void stopsAtTheEndAndUnderAFinger() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                // into the last row, where the wheel stops without the rest of the way
                var picker = wheel(platform, 7, 0);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 1000, 30, 1, 0);
                double previous = skin.offset.getValue();
                for (int i = 1; skin.spin.getStatus() == Animation.Status.RUNNING; i++) {
                    assertTrue(i < 100, platform + " stops before the fling is over");
                    skin.spin.interpolate(i / 100.0);
                    assertTrue(skin.offset.getValue() >= previous && skin.offset.getValue() <= 6, platform.name());
                    previous = skin.offset.getValue();
                }
                assertEquals(6, picker.getSelectedIndex(), platform.name());
                assertEquals(6, skin.offset.getValue(), 0, platform.name());

                // a press catches a spinning wheel, which then settles where it is and not on the row under the finger
                var spinning = wheel(platform, 200, 0);
                var spinningSkin = (WheelPickerSkin<?>) spinning.getSkin();
                flick(spinning, 1000, 30, 1, 0);
                spinningSkin.spin.interpolate(0.2);
                double caught = spinningSkin.offset.getValue();
                double middle = spinning.getHeight() / 2;
                spinning.fireEvent(mouse(spinning, MouseEvent.MOUSE_PRESSED, middle + 68));
                assertEquals(Animation.Status.STOPPED, spinningSkin.spin.getStatus(), platform.name());
                assertEquals(caught, spinningSkin.offset.getValue(), 0, platform.name());
                spinning.fireEvent(mouse(spinning, MouseEvent.MOUSE_RELEASED, middle + 68));
                spinningSkin.offset.interpolate(1);
                assertEquals(Math.round(caught), spinningSkin.offset.getValue(), 0, platform.name());
                assertEquals(0, spinning.getSelectedIndex(), platform + " until the spring is there");
                spinningSkin.offset.stop();
            });
        }
    }

    @Test
    public void reducedMotionJumps() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var picker = new WheelPicker<>(IntStream.range(0, 200).boxed().toList());
                layOut(platform, picker);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 1000, 30, 1, 0);
                assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), platform.name());
                assertEquals(expectedRow(platform, 0, 1000, 30), picker.getSelectedIndex(), platform.name());
                assertEquals(picker.getSelectedIndex(), skin.offset.getValue(), 0, platform.name());
            });
        }
    }

    @Test
    public void wheelsOfTimeAndDateFlingAlike() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var time = new TimePicker(LocalTime.of(9, 10));
                time.setUse24Hour(true);
                layOut(platform, time, true);
                var minutes = TimePickerTest.wheels(time).get(1);
                assertEquals(10, minutes.getSelectedIndex());
                flick(minutes, 1000, 30, 1, 0);
                ((WheelPickerSkin<?>) minutes.getSkin()).spin.interpolate(0.5);
                assertEquals(LocalTime.of(9, 10), time.getValue(), platform + " while it spins");
                int minute = expectedRow(platform, 10, 1000, 30);
                assertEquals(minute, land(minutes), platform.name());
                assertEquals(LocalTime.of(9, minute), time.getValue(), platform.name());

                var date = new WheelDatePicker(LocalDate.of(2026, 10, 12));
                layOut(platform, date, true);
                var years = TimePickerTest.wheels(date).get(2);
                int row = years.getSelectedIndex();
                flick(years, 1000, 30, 1, 0);
                ((WheelPickerSkin<?>) years.getSkin()).spin.interpolate(0.5);
                assertEquals(LocalDate.of(2026, 10, 12), date.getValue(), platform + " while it spins");
                int flung = expectedRow(platform, row, 1000, 30) - row;
                assertEquals(row + flung, land(years), platform.name());
                assertEquals(LocalDate.of(2026 + flung, 10, 12), date.getValue(), platform.name());
            });
        }
    }

    // at rest on the selected row in a scene that animates
    private static WheelPicker<Integer> wheel(MobileOs platform, int rows, int selected) {
        var picker = new WheelPicker<>(IntStream.range(0, rows).boxed().toList());
        picker.setSelectedIndex(selected);
        layOut(platform, picker, true);
        return picker;
    }

    // the skin's clock, which stands still unless the test moves it
    private static long[] clock(WheelPicker<?> picker) {
        long[] nanos = {0};
        ((WheelPickerSkin<?>) picker.getSkin()).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Presses the middle and drags up at a steady speed, which the screen reports every 4 ms, then
     * lifts with the last drag
     *
     * @param batch    drags that the skin handles together, when the last of them happens
     * @param gapNanos between the drags of a batch
     */
    private static void flick(WheelPicker<?> picker, double pixelsPerSecond, int drags, int batch, long gapNanos) {
        long[] nanos = clock(picker);
        double middle = picker.getHeight() / 2;
        double y = middle;
        picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
        for (int i = 1; i <= drags; i++) {
            nanos[0] = handledNanos(i, drags, batch, gapNanos);
            y = middle - pixelsPerSecond * i * TOUCH_NANOS * 1E-9;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, y));
        }
        nanos[0] += gapNanos;
        picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, y));
    }

    // when the drag is handled that happened at index * 4 ms
    private static long handledNanos(int index, int drags, int batch, long gapNanos) {
        int last = Math.min(drags, (index + batch - 1) / batch * batch);
        return last * TOUCH_NANOS - (last - index) * gapNanos;
    }

    // plays the fling to its end
    private static int land(WheelPicker<?> picker) {
        var skin = (WheelPickerSkin<?>) picker.getSkin();
        assertEquals(Animation.Status.RUNNING, skin.spin.getStatus(), "flung");
        skin.spin.interpolate(1);
        assertEquals(picker.getSelectedIndex(), skin.offset.getValue(), 0, "on a whole row");
        return picker.getSelectedIndex();
    }

    /**
     * The row next to where the platform's fling ends: UIScrollView's decay, (v - 10 px/s) * 0.4995 s, and
     * Scroller's spline at no more than NumberPicker's 1000 px/s
     *
     * @param drags of 4 ms under the finger before it lifts
     */
    private static int expectedRow(MobileOs platform, int row, double pixelsPerSecond, int drags) {
        double dragged = pixelsPerSecond * drags * TOUCH_NANOS * 1E-9;
        double flung;
        if (pixelsPerSecond == 0) {
            flung = 0;
        } else if (platform == MobileOs.IOS) {
            flung = (pixelsPerSecond - 10) * 0.4995;
        } else {
            double deceleration = 0.015 * 9.80665 * 39.37 * 160 * 0.84;
            double rate = Math.log(0.78) / Math.log(0.9);
            flung = deceleration * Math.pow(0.35 * Math.min(pixelsPerSecond, 1000) / deceleration, rate / (rate - 1));
        }
        return (int) Math.round(row + (dragged + flung) / 34);
    }

    private static void layOut(MobileOs platform, Node node) {
        layOut(platform, node, false);
    }

    private static void layOut(MobileOs platform, Node node, boolean animated) {
        var root = new StackPane(node);
        var scene = new Scene(root, 393, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setReducedMotion(!animated);
        root.applyCss();
        root.layout();
    }

    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double y) {
        var scene = node.localToScene(node.getLayoutBounds().getWidth() / 2, y);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    // between two drags, and longer than a finger may rest before its lift still counts as a flick
    private static final long TOUCH_NANOS = 4_000_000;
    private static final long FRAME_NANOS = 8_000_000;
    private static final long STILL_NANOS = 150_000_000;

}

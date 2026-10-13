package us.hebi.graalvm.mobile.controls;

import javafx.animation.Animation;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Parent;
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
                assertEquals(band.getLayoutY(), rows[2].getLayoutY() + rows[2].getTranslateY(), 0.5, platform.name());
                assertEquals(band.getLayoutY() + 34 * Math.sin(Math.PI / 9) / (Math.PI / 9),
                        rows[3].getLayoutY() + rows[3].getTranslateY(), 0.5, platform + ", a row down the wheel");
            });
        }
    }

    @Test
    public void turnMovesOnlyTheRowsThatShow() {
        FxPlatform.runAndWait(() -> {
            var picker = wheel(MobileOs.IOS, 200, 100);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            var root = picker.getParent();
            root.layout();
            assertFalse(root.isNeedsLayout() || picker.isNeedsLayout(), "laid out");
            var rows = picker.lookupAll(".item").toArray(Node[]::new);
            assertEquals(200, rows.length);
            double rowY = rows[0].getLayoutY();
            var scales = new java.util.TreeSet<Double>();
            for (double at : new double[]{100.3, 101, 140.7, 3.2, 0, 199}) {
                skin.offset.set(at);
                // a relocated row would ask the picker and every parent above it for a layout
                assertFalse(root.isNeedsLayout() || picker.isNeedsLayout(), "no layout for a turn to " + at);
                int showing = 0;
                for (int i = 0; i < rows.length; i++) {
                    assertEquals(rowY, rows[i].getLayoutY(), 0, "row " + i + " at " + at);
                    assertEquals(Math.abs(i - at) < 4.5, rows[i].isVisible(), "row " + i + " at " + at);
                    if (rows[i].isVisible()) {
                        showing++;
                        double angle = (i - at) * Math.PI / 9;
                        assertEquals(34 * Math.sin(angle) / (Math.PI / 9), rows[i].getTranslateY(), 0.5, "row " + i + " at " + at);
                        // flattened at the nearest of the angles an eighth of a row apart, its own on a wheel at rest
                        assertEquals(Math.cos(angle), rows[i].getScaleY(), at == Math.rint(at) ? 0 : 0.03, "row " + i + " at " + at);
                        scales.add(rows[i].getScaleY());
                        // the text fades, a Region that is not opaque costs a render target of its own
                        assertEquals(1, rows[i].getOpacity(), 0, "row " + i + " at " + at);
                        var text = ((Parent) rows[i]).getChildrenUnmodifiable().get(0);
                        assertEquals(1 - Math.abs(angle) / (Math.PI / 2), text.getOpacity(), 1E-9, "row " + i + " at " + at);
                    }
                }
                assertTrue(showing >= 5 && showing <= 9, showing + " rows show at " + at);
            }
            // a turn meets the same few scales again, each of which costs Prism a set of glyphs
            for (int i = 0; i < 2000; i++) {
                skin.offset.set(100 + (i * 0.6180339887) % 20);
                for (int row = 90; row < 130; row++) {
                    if (rows[row].isVisible()) {
                        scales.add(rows[row].getScaleY());
                    }
                }
            }
            assertTrue(scales.size() <= 36, scales.size() + " scales");
            assertTrue(scales.first() > 0.04, "never flat: " + scales.first());
        });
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
    public void flingsAtTheSpeedOfTheSystemsSamples() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                // a flick at 1000 px/s whose drags are all handled with the last one tells the handlers no speed
                var bunched = wheel(platform, 200, 0);
                flick(bunched, 1000, 30, 30, 0);
                var bunchedSkin = (WheelPickerSkin<?>) bunched.getSkin();
                assertEquals(Animation.Status.STOPPED, bunchedSkin.spin.getStatus(), platform + " by the handlers' times");
                bunchedSkin.offset.stop();

                var touch = new TouchSamples[1];
                try {
                    MobileTheme.setSystemTouch(() -> touch[0]);
                    var picker = wheel(platform, 200, 0);
                    touch[0] = sampled(picker, 1000, 30, 0);
                    flick(picker, 1000, 30, 30, 0);
                    assertEquals(expectedRow(platform, 0, 1000, 30), land(picker), platform + " by the system's samples");

                    // the handlers see the flick, the system a finger that rested for 50 ms before it lifted
                    var rested = wheel(platform, 200, 0);
                    var restedSkin = (WheelPickerSkin<?>) rested.getSkin();
                    touch[0] = sampled(rested, 1000, 30, 50_000_000);
                    flick(rested, 1000, 30, 1, 0);
                    assertEquals(Animation.Status.STOPPED, restedSkin.spin.getStatus(), platform + " after a rest");
                    restedSkin.offset.interpolate(1);
                    assertEquals(Math.round(120 / 34.0), restedSkin.offset.getValue(), 0, platform + " onto the row it rested at");
                    restedSkin.offset.stop();

                    // a finger that went down since is not the one of this release, which leaves the handlers' times
                    var pressedAgain = wheel(platform, 200, 0);
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    flick(pressedAgain, 1000, 30, 1, 0);
                    assertEquals(expectedRow(platform, 0, 1000, 30), land(pressedAgain), platform + " with another finger down");
                } finally {
                    MobileTheme.setSystemTouch(null);
                }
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
    public void slowReleaseSnapsOnIos() {
        FxPlatform.runAndWait(() -> {
            // UIPickerView below about 270 pt/s: onto the row under the band, at rest 0.24 to 0.32 s after the lift
            for (int drags : SLOW_DRAGS) {
                var picker = wheel(MobileOs.IOS, 200, 0);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 200, drags, 1, 0);
                double lifted = skin.offset.getValue();
                assertEquals(0.8 * drags / 34, lifted, 1E-6);
                assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling from " + lifted);
                assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "snaps from " + lifted);
                double seconds = skin.offset.getCycleDuration().toSeconds();
                assertTrue(seconds < 0.45, "faster than the spring of a tap from " + lifted + ": " + seconds + " s");
                skin.offset.interpolate(0.32 / seconds);
                assertEquals(Math.round(lifted), skin.offset.getValue(), 0.5 / 34, "within half a pixel after 0.32 s from " + lifted);
                skin.offset.interpolate(1);
                assertEquals(Math.round(lifted), skin.offset.getValue(), 0, "the nearest row from " + lifted);
                skin.offset.stop();
            }
            // and flings from there on, 290 px/s * 0.4995 s
            var picker = wheel(MobileOs.IOS, 200, 0);
            flick(picker, 300, 30, 1, 0);
            assertEquals(5, expectedRow(MobileOs.IOS, 0, 300, 30));
            assertEquals(5, land(picker));
        });
    }

    @Test
    public void slowReleaseGoesOnOnAndroid() {
        FxPlatform.runAndWait(() -> {
            // Scroller flings from any speed, 11.9 px at 200 px/s, so a wheel past a third of a row goes on to the next
            int beyond = 0;
            for (int drags : SLOW_DRAGS) {
                var picker = wheel(MobileOs.ANDROID, 200, 0);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 200, drags, 1, 0);
                double lifted = skin.offset.getValue();
                int expected = expectedRow(MobileOs.ANDROID, 0, 200, drags);
                assertEquals(Math.round(lifted + 11.9 / 34), expected);
                if (expected == Math.round(lifted)) {
                    assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "springs from " + lifted);
                    skin.offset.interpolate(1);
                    assertEquals(expected, skin.offset.getValue(), 0, "from " + lifted);
                    skin.offset.stop();
                } else {
                    assertEquals(expected, land(picker), "from " + lifted);
                    beyond++;
                }
            }
            assertEquals(3, beyond, "releases that ended a row past the nearest");
        });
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

    /**
     * The system's samples of the finger of {@link #flick}, in the scene and on a clock of their own
     *
     * @param restNanos between its last move and its lift
     */
    private static TouchSamples sampled(WheelPicker<?> picker, double pixelsPerSecond, int drags, long restNanos) {
        long[] nanos = new long[drags + 1];
        double[] x = new double[drags + 1];
        double[] y = new double[drags + 1];
        double middle = picker.getHeight() / 2;
        for (int i = 0; i <= drags; i++) {
            var scene = picker.localToScene(picker.getWidth() / 2, middle - pixelsPerSecond * i * TOUCH_NANOS * 1E-9);
            nanos[i] = UPTIME_NANOS + i * TOUCH_NANOS;
            x[i] = scene.getX();
            y[i] = scene.getY();
        }
        return new TouchSamples(nanos[drags] + restNanos, nanos, x, y);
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
    // the system's clock for touches at a press, which is not the skin's
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // drags of 0.8 px at 200 px/s that lift 0.31, 0.47, 0.54, 0.71, 1.11, 1.46 and 1.53 rows from the start
    private static final int[] SLOW_DRAGS = {13, 20, 23, 30, 47, 62, 65};

}

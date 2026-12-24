package us.hebi.mobilefx.controls;

import javafx.animation.Animation;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.controls.motion.SpringTransitions;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wheel is seven rows tall with the selected row in the band. A drag selects the row where it is released, a flick
 * goes on like a fling of the platform until it rests on a row, and a tap turns the tapped row to the middle. The tests
 * set the clock of the skin and play flings by hand.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class WheelPickerTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void rowsAndBand() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e"));
                picker.setSelectedIndex(2);
                layOut(platform, picker);
                assertEquals(7 * 32, picker.getHeight(), platform.name());
                var band = (Region) picker.lookup(".selection");
                // the rows of UIPickerView are 32 pt under a band of 34 pt, which the theme draws around the middle row
                var drawn = band.getBackground().getFills().get(0).getInsets();
                assertEquals(34, band.getHeight() - drawn.getTop() - drawn.getBottom(), 0, platform.name());
                assertEquals(drawn.getTop(), drawn.getBottom(), 0, platform.name());
                // the band of UIPickerView is a capsule, with a radius of 17 pt for its 34 pt
                double radius = band.getBackground().getFills().get(0).getRadii().getTopLeftVerticalRadius();
                assertEquals(platform.isIos(), radius >= band.getHeight() / 2, platform + " band radius " + radius);
                var rows = picker.lookupAll(".item").toArray(Node[]::new);
                assertEquals(band.getLayoutY(), rows[2].getLayoutY() + rows[2].getTranslateY(), 0.5, platform.name());
                assertEquals(band.getLayoutY() + 32 * Math.sin(Math.PI / 9) / (Math.PI / 9),
                        rows[3].getLayoutY() + rows[3].getTranslateY(), 0.5, platform + ", a row down the wheel");
            });
        }
    }

    // On Android the rows grow with the text size of the system, like in NumberPicker. UIPickerView keeps the size of
    // the text and rows of 32 pt.
    @FxTest
    public void androidRowsGrowWithTheTextSize() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = new WheelPicker<>(List.of("a", "b", "c"));
                var date = new WheelDatePicker(LocalDate.of(2026, 10, 12));
                var root = new StackPane(new VBox(picker, date));
                var scene = new Scene(root, 393, 800);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 2));
                root.applyCss();
                root.layout();
                var row = (Label) picker.lookup(".item");
                double text = row.getChildrenUnmodifiable().get(0).getLayoutBounds().getHeight();
                if (platform.isIos()) {
                    assertEquals(32, row.getHeight(), platform.name());
                } else {
                    assertTrue(row.getHeight() > 32 && row.getHeight() >= text, platform + " row " + row.getHeight() + " text " + text);
                }
                assertEquals(7 * row.getHeight(), picker.getHeight(), 0.5, platform.name());
                // the band across the wheels of a date picker stays 2 pt taller than the rows
                var band = (Region) date.getChildrenUnmodifiable().stream()
                        .filter(child -> child.getStyleClass().contains("selection")).findFirst().orElseThrow();
                double dateRow = date.lookup(".wheel-picker").lookup(".item").getLayoutBounds().getHeight();
                var drawn = band.getBackground().getFills().get(0).getInsets();
                assertEquals(dateRow + 2, band.getHeight() - drawn.getTop() - drawn.getBottom(), 0.5, platform.name());
            });
        }
    }

    @FxTest
    public void turnMovesOnlyTheRowsThatShow() {
        FxTestToolkit.runAndWait(() -> {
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
                skin.offset.setValue(at);
                // a relocated row would ask the picker and every parent above it for a layout
                assertFalse(root.isNeedsLayout() || picker.isNeedsLayout(), "no layout for a turn to " + at);
                int showing = 0;
                for (int i = 0; i < rows.length; i++) {
                    assertEquals(rowY, rows[i].getLayoutY(), 0, "row " + i + " at " + at);
                    assertEquals(Math.abs(i - at) < 4.5, rows[i].isVisible(), "row " + i + " at " + at);
                    if (rows[i].isVisible()) {
                        showing++;
                        double angle = (i - at) * Math.PI / 9;
                        assertEquals(32 * Math.sin(angle) / (Math.PI / 9), rows[i].getTranslateY(), 0.5, "row " + i + " at " + at);
                        // the angle is rounded to an eighth of a row, but it is exact for a wheel at rest
                        assertEquals(Math.cos(angle), rows[i].getScaleY(), at == Math.rint(at) ? 1E-9 : 0.03, "row " + i + " at " + at);
                        assertEquals(1, rows[i].getScaleX(), 0, "row " + i + " at " + at);
                        scales.add(rows[i].getScaleY());
                        // only the text fades, because a Region that is not opaque needs a separate render target
                        assertEquals(1, rows[i].getOpacity(), 0, "row " + i + " at " + at);
                        var text = ((Parent) rows[i]).getChildrenUnmodifiable().get(0);
                        assertEquals(Math.min(1 - Math.abs(angle) / (Math.PI / 2), 0.35), text.getOpacity(), 1E-9,
                                "row " + i + " at " + at);
                    }
                }
                assertTrue(showing >= 5 && showing <= 9, showing + " rows show at " + at);
            }
            // A turn repeats the same few scales, because Prism needs a set of glyphs for each one. There are 36 for
            // the rows and 9 for the larger rows in the band, see bandShowsItsRowsLargerAndCutsThemAtItsEdgesOnIos.
            for (int i = 0; i < 2000; i++) {
                skin.offset.setValue(100 + (i * 0.6180339887) % 20);
                assertFalse(root.isNeedsLayout() || picker.isNeedsLayout(), "no layout for a new row in the band");
                for (int row = 90; row < 130; row++) {
                    if (rows[row].isVisible()) {
                        scales.add(rows[row].getScaleY());
                    }
                }
                for (Node row : picker.lookupAll(".selected-item")) {
                    if (row.isVisible()) {
                        scales.add(row.getScaleY());
                    }
                }
            }
            assertTrue(scales.size() <= 45, scales.size() + " scales");
            assertTrue(scales.first() > 0.04, "never flat: " + scales.first());
        });
    }

    @FxTest
    public void bandShowsItsRowsLargerAndCutsThemAtItsEdgesOnIos() {
        FxTestToolkit.runAndWait(() -> {
            // UIPickerView: 23.5 pt in the band, 21 pt at alpha 0.35 outside of it, lighter toward the edges
            var picker = wheel(MobileOs.IOS, 60, 30);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            var rows = picker.lookupAll(".item").stream()
                    .sorted(Comparator.comparingInt(row -> Integer.parseInt(((Label) row).getText()))).toArray(Node[]::new);
            // the rows in the band are cut to the middle row of 32 pt, 1 pt inside the 34 pt that the theme draws
            var band = picker.lookup(".selected-items").getBoundsInParent();
            var drawn = picker.lookup(".selection").getBoundsInParent();
            assertEquals(band.getMinY() - 1, drawn.getMinY(), 0, "the band's rows end inside its edges");
            assertEquals(band.getMaxY() + 1, drawn.getMaxY(), 0, "the band's rows end inside its edges");
            assertEquals(21, ((Label) rows[30]).getFont().getSize(), 0);
            assertEquals(32, rows[30].getLayoutBounds().getHeight(), 0, "the row stays as tall");
            var selected = (Label) selectedRow(picker, "30");
            assertEquals(21, selected.getFont().getSize(), 0, "larger by its scale");
            assertEquals(23.5 / 21, selected.getScaleX(), 1E-6, "in the band");
            assertEquals(23.5 / 21, selected.getScaleY(), 1E-6, "in the band");
            assertEquals(0, selected.getTranslateY(), 0, "in the band");
            assertEquals(1, textOpacity(selected), 0, "in the band");
            assertEquals(0, rows[30].getBoundsInParent().getHeight(), 0, "nothing of the row itself");
            for (int away = 1; away <= 4; away++) {
                for (Node row : new Node[]{rows[30 - away], rows[30 + away]}) {
                    assertEquals(1, row.getScaleX(), 0, away + " rows from the band");
                    assertEquals(Math.cos(away * Math.PI / 9), row.getScaleY(), 1E-9, away + " rows from the band");
                    assertEquals(Math.min(0.35, 1 - away / 4.5), textOpacity(row), 1E-6, away + " rows from the band");
                    // rows are on whole pixels, so the box of the row next to the band is 0.04 px over the edge
                    assertTrue(row.getBoundsInParent().getMaxY() <= band.getMinY() + 0.05 || row.getBoundsInParent().getMinY() >= band.getMaxY() - 0.05,
                            away + " rows from the band");
                }
            }
            // A row changes exactly at the edge of the band, as in UIPickerView. The part inside is large and strong,
            // and the part outside is small and light.
            for (double at : new double[]{30.5, 30.25, 30.9}) {
                skin.offset.setValue(at);
                var above = rows[30].getBoundsInParent();
                var below = rows[31].getBoundsInParent();
                assertEquals(band.getMinY(), above.getMaxY(), 0.02, "the row itself down to the band at " + at);
                assertEquals(band.getMaxY(), below.getMinY(), 0.02, "the row itself from the band on at " + at);
                assertTrue(above.getHeight() > 0 && below.getHeight() > 0, "at " + at);
                for (int row = 30; row <= 31; row++) {
                    var inBand = selectedRow(picker, String.valueOf(row));
                    assertEquals(rows[row].getTranslateY(), inBand.getTranslateY(), 0, "where the row is at " + at);
                    assertEquals(23.5 / 21, inBand.getScaleX(), 1E-6, "in the band at " + at);
                    assertEquals(23.5 / 21 * rows[row].getScaleY(), inBand.getScaleY(), 1E-6, "flattened like the row at " + at);
                    assertEquals(1, textOpacity(inBand), 0, "in the band at " + at);
                    assertEquals(1, rows[row].getScaleX(), 0, "outside of the band at " + at);
                    assertEquals(0.35, textOpacity(rows[row]), 1E-6, "outside of the band at " + at);
                }
                assertNull(rows[29].getClip(), "whole above the band at " + at);
                assertNull(rows[32].getClip(), "whole below the band at " + at);
            }
            // after more turning, other rows are in the band
            skin.offset.setValue(40.5);
            assertNull(rows[30].getClip());
            assertNull(rows[31].getClip());
            assertNull(selectedRow(picker, "30"));
            assertNotNull(selectedRow(picker, "40"));
            assertNotNull(selectedRow(picker, "41"));

            // on Android all rows have the same size and fade only with the angle, so the band has no separate rows
            var android = wheel(MobileOs.ANDROID, 60, 30);
            var androidSkin = (WheelPickerSkin<?>) android.getSkin();
            var androidRows = android.lookupAll(".item").stream()
                    .sorted(Comparator.comparingInt(row -> Integer.parseInt(((Label) row).getText()))).toArray(Node[]::new);
            assertEquals(24, ((Label) androidRows[30]).getFont().getSize(), 0, "Android");
            assertEquals(1, androidRows[30].getScaleX(), 0, "Android");
            assertEquals(1, androidRows[30].getScaleY(), 0, "Android");
            assertEquals(1 - 1 / 4.5, textOpacity(androidRows[31]), 1E-9, "Android");
            androidSkin.offset.setValue(30.5);
            assertEquals(1 - 0.5 / 4.5, textOpacity(androidRows[30]), 1E-9, "Android");
            assertNull(androidRows[30].getClip(), "Android");
            assertNull(androidRows[31].getClip(), "Android");
            assertTrue(android.lookupAll(".selected-item").stream().noneMatch(Node::isVisible), "Android");
        });
    }

    @FxTest
    public void dragAndTap() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            layOut(MobileOs.IOS, picker);
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            // two rows up, held still before letting go
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 32));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 64));
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 64));
            assertEquals(2, picker.getSelectedIndex());
            // the row below the middle
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 32));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 32));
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

    @FxTest
    public void ticksForEachRowUnderTheFingerOnIos() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var haptics = new ArrayList<MobileTheme.Haptic>();
                SystemServices.setOnPlayHaptic(haptics::add);
                try {
                    var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
                    layOut(platform, picker);
                    long[] nanos = clock(picker);
                    double middle = picker.getHeight() / 2;
                    double row = picker.lookup(".item").getLayoutBounds().getHeight();
                    picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
                    for (int i = 1; i <= 8; i++) {
                        nanos[0] += FRAME_NANOS;
                        picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - i * row / 4));
                    }
                    nanos[0] += STILL_NANOS;
                    picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 2 * row));
                    assertEquals(2, picker.getSelectedIndex(), platform.name());
                    // the selection feedback of UIPickerView, NumberPicker has none
                    var expected = platform.isIos() ? List.of(MobileTheme.Haptic.SELECTION, MobileTheme.Haptic.SELECTION) : List.of();
                    assertEquals(expected, haptics, platform.name());
                    // a selection from the app turns the wheel without a tick
                    picker.setSelectedIndex(5);
                    assertEquals(expected, haptics, platform.name());
                } finally {
                    SystemServices.setOnPlayHaptic(null);
                }
            });
        }
    }

    @FxTest
    public void tapOnARowTurnsToItWhereverItShows() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                // the rows lie on a curve, closer together toward the edges
                var picker = new WheelPicker<>(IntStream.range(0, 20).boxed().toList());
                picker.setSelectedIndex(10);
                layOut(platform, picker);
                var rows = picker.lookupAll(".item").stream()
                        .sorted(Comparator.comparingInt(row -> Integer.parseInt(((Label) row).getText()))).toArray(Node[]::new);
                for (int row = 6; row <= 14; row++) {
                    picker.setSelectedIndex(10);
                    assertTrue(rows[row].isVisible(), platform + " row " + row);
                    double middle = rows[row].getLayoutY() + rows[row].getTranslateY() + rows[row].getLayoutBounds().getHeight() / 2;
                    picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
                    picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle));
                    assertEquals(row, picker.getSelectedIndex(), platform + " a tap on the middle of row " + row + " at " + middle);
                }
                // a tap below the last visible row turns to that row
                picker.setSelectedIndex(10);
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, picker.getHeight() - 1));
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, picker.getHeight() - 1));
                assertEquals(14, picker.getSelectedIndex(), platform + " at the bottom edge");
                picker.setSelectedIndex(10);
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, 1));
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, 1));
                assertEquals(6, picker.getSelectedIndex(), platform + " at the top edge");
            });
        }
    }

    @FxTest
    public void fewerItemsKeepASelection() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var picker = new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f"));
            picker.setSelectedIndex(5);
            layOut(MobileOs.IOS, picker);
            picker.getItems().setAll("x", "y");
            assertEquals("y", picker.getSelectedItem());
        });
    }

    @FxTest
    public void selectsAtRest() throws Exception {
        var picker = FxTestToolkit.runAndWait(() -> new WheelPicker<>(List.of("a", "b", "c", "d", "e", "f")));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            return scene;
        }, 393, 400);
        double middle = FxTestToolkit.runAndWait(() -> picker.getHeight() / 2);
        // a tap two rows down turns the wheel, the selection follows when it stops
        FxTestToolkit.runAndWait(() -> {
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 64));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 64));
            assertEquals(0, picker.getSelectedIndex(), "still turning");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> picker.getSelectedIndex() == 2));
    }

    @FxTest
    public void queuedDragsFlingAsFar() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                int[] rows = new int[3];
                long[] gaps = {0, 0, 20_000};
                for (int i = 0; i < rows.length; i++) {
                    var picker = wheel(platform, 200, 0);
                    flick(picker, 1000, 30, i == 0 ? 1 : 3, gaps[i]);
                    rows[i] = playFlingToEnd(picker);
                }
                assertEquals(expectedRow(platform, 0, 1000, 30), rows[0], platform.name());
                assertEquals(rows[0], rows[1], platform + ", three drags at the same time");
                assertEquals(rows[0], rows[2], platform + ", three drags within 40 us");
            });
        }
    }

    @FxTest
    public void flingsAtTheSpeedOfTheSystemsSamples() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                // a flick at 1000 px/s whose drags are all handled with the last one tells the handlers no speed
                var bunched = wheel(platform, 200, 0);
                flick(bunched, 1000, 30, 30, 0);
                var bunchedSkin = (WheelPickerSkin<?>) bunched.getSkin();
                assertEquals(Animation.Status.STOPPED, bunchedSkin.spin.getStatus(), platform + " by the handlers' times");
                bunchedSkin.offset.stop();
                bunchedSkin.glide.stop();

                var touch = new TouchSamples[1];
                try {
                    SystemServices.setSystemTouchSamples(() -> touch[0]);
                    var picker = wheel(platform, 200, 0);
                    touch[0] = sampled(picker, 1000, 30, 0);
                    flick(picker, 1000, 30, 30, 0);
                    assertEquals(expectedRow(platform, 0, 1000, 30), playFlingToEnd(picker), platform + " by the system's samples");

                    // the handlers see the flick, the system a finger that rested for 50 ms before it lifted
                    var rested = wheel(platform, 200, 0);
                    var restedSkin = (WheelPickerSkin<?>) rested.getSkin();
                    touch[0] = sampled(rested, 1000, 30, 50_000_000);
                    flick(rested, 1000, 30, 1, 0);
                    assertEquals(Animation.Status.STOPPED, restedSkin.spin.getStatus(), platform + " after a rest");
                    assertEquals(platform.isIos(), restedSkin.offset.getStatus() == Animation.Status.RUNNING, platform + " snaps");
                    assertEquals(platform.isAndroid(), restedSkin.glide.getStatus() == Animation.Status.RUNNING, platform + " adjusts");
                    if (platform.isIos()) {
                        SpringTransitions.interpolate(restedSkin.offset, 1);
                    } else {
                        restedSkin.glide.interpolate(1);
                    }
                    assertEquals(Math.round((platform.isIos() ? 120 : 120 - 12) / 32.0), restedSkin.offset.getValue(), 0,
                            platform + " onto the row it rested at");
                    restedSkin.offset.stop();

                    // the samples are from a newer press, so the times of the handlers count
                    var pressedAgain = wheel(platform, 200, 0);
                    touch[0] = new TouchSamples(0, new long[]{UPTIME_NANOS}, new double[]{0}, new double[]{0});
                    flick(pressedAgain, 1000, 30, 1, 0);
                    assertEquals(expectedRow(platform, 0, 1000, 30), playFlingToEnd(pressedAgain), platform + " with another finger down");
                } finally {
                    SystemServices.setSystemTouchSamples(null);
                }
            });
        }
    }

    @FxTest
    public void flickEndsOnTheProjectedRow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = wheel(platform, 200, 20);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 1000, 30, 1, 0);
                double released = skin.offset.getValue();
                assertEquals(20 + (platform.isIos() ? 120 : 120 - 12) / 32.0, released, 1E-9, platform + " under the finger");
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
                // 990 px/s * 0.4995 s on iOS, and the 194.3 px of Scroller at the 1000 px/s of NumberPicker on Android
                int expected = expectedRow(platform, 20, 1000, 30);
                assertEquals(platform.isIos() ? 39 : 29, expected);
                if (platform.isIos()) {
                    assertTrue(previous < expected && previous > expected - 0.1, platform + " arrives slowly: " + previous);
                    skin.spin.interpolate(1);
                } else {
                    // the fling ends between two rows, see androidFollowsFromTheSlopAndAdjustsOntoTheRow
                    skin.spin.interpolate(1);
                    assertEquals(released + 194.3 / 32, skin.offset.getValue(), 0.001, "where Scroller's fling ends");
                    assertEquals(20, picker.getSelectedIndex(), "until it is on a row");
                    assertEquals(Animation.Status.RUNNING, skin.glide.getStatus(), "adjusts");
                    skin.glide.interpolate(1);
                }
                assertEquals(expected, picker.getSelectedIndex(), platform.name());
                assertEquals(expected, skin.offset.getValue(), 0, platform + " on a whole row");
                assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), platform.name());
                assertEquals(platform.isIos() ? 2.30 : 0.555, seconds, 0.01, platform.name());
            });
        }
    }

    @FxTest
    public void fartherTakesLonger() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                double[] speeds = {300, 600, 1000, 3000};
                double[] seconds = new double[speeds.length];
                int[] rows = new int[speeds.length];
                for (int i = 0; i < speeds.length; i++) {
                    var picker = wheel(platform, 200, 0);
                    flick(picker, speeds[i], 30, 1, 0);
                    seconds[i] = ((WheelPickerSkin<?>) picker.getSkin()).spin.getCycleDuration().toSeconds();
                    rows[i] = playFlingToEnd(picker);
                }
                for (int i = 1; i < 3; i++) {
                    assertTrue(rows[i] > rows[i - 1], platform + " rows " + rows[i - 1] + " < " + rows[i]);
                    assertTrue(seconds[i] > seconds[i - 1] + 0.05, platform + " seconds " + seconds[i - 1] + " < " + seconds[i]);
                }
                if (platform.isAndroid()) {
                    // NumberPicker flings with at most an eighth of the maximum speed of the platform
                    assertEquals(seconds[2], seconds[3], 0.02, "no faster than 1000 px/s");
                } else {
                    assertTrue(seconds[3] > seconds[2] + 0.05 && rows[3] > 2 * rows[2], "no maximum on iOS: " + rows[3] + " rows");
                }
            });
        }
    }

    @FxTest
    public void slowReleaseSnapsOnIos() {
        FxTestToolkit.runAndWait(() -> {
            // UIPickerView does not fling below about 270 pt/s. It moves to the row under the band and rests 0.24 to
            // 0.32 s after the lift.
            for (int drags : SLOW_DRAGS) {
                var picker = wheel(MobileOs.IOS, 200, 0);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 200, drags, 1, 0);
                double lifted = skin.offset.getValue();
                assertEquals(0.8 * drags / 32, lifted, 1E-6);
                assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling from " + lifted);
                assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "snaps from " + lifted);
                double seconds = skin.offset.getCycleDuration().toSeconds();
                assertTrue(seconds < 0.45, "faster than the spring of a tap from " + lifted + ": " + seconds + " s");
                SpringTransitions.interpolate(skin.offset, 0.32 / seconds);
                assertEquals(Math.round(lifted), skin.offset.getValue(), 0.5 / 32, "within half a pixel after 0.32 s from " + lifted);
                SpringTransitions.interpolate(skin.offset, 1);
                assertEquals(Math.round(lifted), skin.offset.getValue(), 0, "the nearest row from " + lifted);
                skin.offset.stop();
            }
            // and flings from there on, 290 px/s * 0.4995 s
            var picker = wheel(MobileOs.IOS, 200, 0);
            flick(picker, 300, 30, 1, 0);
            assertEquals(6, expectedRow(MobileOs.IOS, 0, 300, 30));
            assertEquals(6, playFlingToEnd(picker));
        });
    }

    @FxTest
    public void slowReleaseGoesOnOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            // Scroller flings at any speed, 11.9 px at 200 px/s. NumberPicker then goes on to the nearest row, so a
            // wheel past a third of a row ends on the next one.
            int beyond = 0;
            for (int drags : SLOW_DRAGS) {
                var picker = wheel(MobileOs.ANDROID, 200, 0);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 200, drags, 1, 0);
                double lifted = skin.offset.getValue();
                assertEquals((0.8 * drags - 8.8) / 32, lifted, 1E-6, "the first 11 drags are the touch slop");
                int expected = expectedRow(MobileOs.ANDROID, 0, 200, drags);
                assertEquals(Math.round(lifted + 11.9 / 32), expected);
                assertEquals(Animation.Status.RUNNING, skin.spin.getStatus(), "flings from " + lifted);
                skin.spin.interpolate(1);
                assertEquals(lifted + 11.9 / 32, skin.offset.getValue(), 0.005, "between two rows from " + lifted);
                assertEquals(Animation.Status.RUNNING, skin.glide.getStatus(), "adjusts from " + lifted);
                assertEquals(Animation.Status.STOPPED, skin.offset.getStatus(), "no spring from " + lifted);
                skin.glide.interpolate(1);
                assertEquals(expected, skin.offset.getValue(), 0, "from " + lifted);
                assertEquals(expected, picker.getSelectedIndex(), "from " + lifted);
                if (expected != Math.round(lifted)) {
                    beyond++;
                }
            }
            assertEquals(5, beyond, "releases that ended a row past the nearest");
        });
    }

    @FxTest
    public void androidFollowsFromTheSlopAndAdjustsOntoTheRow() {
        FxTestToolkit.runAndWait(() -> {
            var picker = wheel(MobileOs.ANDROID, 200, 20);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            // NumberPicker does not move for the 8 dp of touch slop and follows from the move that exceeds it
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            for (int i = 1; i <= 100; i++) {
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - i));
                assertEquals(20 + Math.max(0, i - 9) / 32.0, skin.offset.getValue(), 1E-9, "after " + i + " px");
            }
            // from rest onto the nearest row with DecelerateInterpolator(2.5) in a nominal 800 ms, 90 % of the way after 295 ms
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 100));
            double lifted = 20 + 91 / 32.0;
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling");
            assertEquals(Animation.Status.STOPPED, skin.offset.getStatus(), "no spring");
            assertEquals(Animation.Status.RUNNING, skin.glide.getStatus(), "adjusts");
            assertEquals(800, skin.glide.getCycleDuration().toMillis(), 0);
            skin.glide.interpolate(skin.glide.getInterpolator().interpolate(0.0, 1.0, 295 / 800.0));
            assertEquals(lifted + 0.9 * (23 - lifted), skin.offset.getValue(), 0.001, "after 295 ms");
            assertEquals(20, picker.getSelectedIndex(), "still turning");
            // and at rest once nothing of the way is left to see, which is before the 800 ms are over
            skin.glide.interpolate(skin.glide.getInterpolator().interpolate(0.0, 1.0, 600 / 800.0));
            assertEquals(Animation.Status.STOPPED, skin.glide.getStatus(), "after 600 ms");
            assertEquals(23, skin.offset.getValue(), 0);
            assertEquals(23, picker.getSelectedIndex());

            // a press during the adjustment holds the wheel between the rows, and the lift adjusts again from there
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 30));
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 40));
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 40));
            skin.glide.interpolate(0.5);
            double between = skin.offset.getValue();
            assertEquals(23 + 5 / 32.0, between, 1E-9);
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            assertEquals(Animation.Status.STOPPED, skin.glide.getStatus());
            assertEquals(between, skin.offset.getValue(), 0);
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 30));
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 30));
            assertEquals(between, skin.offset.getValue(), 0, "follows from the move that left the slop");
            assertEquals(Animation.Status.RUNNING, skin.glide.getStatus());
            skin.glide.interpolate(1);
            assertEquals(23, picker.getSelectedIndex());

            // on iOS the wheel follows from the first pixel and springs onto the row
            var ios = wheel(MobileOs.IOS, 200, 20);
            var iosSkin = (WheelPickerSkin<?>) ios.getSkin();
            long[] iosNanos = clock(ios);
            ios.fireEvent(mouse(ios, MouseEvent.MOUSE_PRESSED, middle));
            iosNanos[0] += FRAME_NANOS;
            ios.fireEvent(mouse(ios, MouseEvent.MOUSE_DRAGGED, middle - 5));
            assertEquals(20 + 5 / 32.0, iosSkin.offset.getValue(), 1E-9, "iOS");
            iosNanos[0] += FRAME_NANOS;
            ios.fireEvent(mouse(ios, MouseEvent.MOUSE_DRAGGED, middle - 20));
            iosNanos[0] += STILL_NANOS;
            ios.fireEvent(mouse(ios, MouseEvent.MOUSE_RELEASED, middle - 20));
            assertEquals(Animation.Status.STOPPED, iosSkin.glide.getStatus(), "iOS");
            assertEquals(Animation.Status.RUNNING, iosSkin.offset.getStatus(), "iOS");
            iosSkin.offset.stop();
        });
    }

    @FxTest
    public void androidSlopForAFingerInStepsOfTwoPixels() {
        FxTestToolkit.runAndWait(() -> {
            // The finger held on the S20 moved 2 dp at a time. The move to 8 dp does not exceed the touch slop, so the
            // wheel follows from 10 dp. With single pixels it would follow from 9 dp.
            var picker = wheel(MobileOs.ANDROID, 200, 20);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            for (int finger : new int[]{2, 4, 6, 8, 10, 12, 16, 24, 40}) {
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - finger));
                assertEquals(20 + Math.max(0, finger - 10) / 32.0, skin.offset.getValue(), 1E-9, "finger at " + finger + " px");
            }
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 40));
            skin.glide.interpolate(1);
            assertEquals(21, picker.getSelectedIndex());
        });
    }

    @FxTest
    public void slowDragFollowsTheFinger() throws Exception {
        var picker = FxTestToolkit.runAndWait(() -> new WheelPicker<>(IntStream.range(0, 60).boxed().toList()));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.IOS));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 400);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            for (int i = 1; i <= 75; i++) {
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - i));
                assertEquals(i / 32.0, skin.offset.getValue(), 1E-9, "a pixel for a pixel");
            }
            // rests at 2.34 rows, so that it lifts without a speed
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 75));
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling");
            assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "springs onto the row");
            assertEquals(0, picker.getSelectedIndex(), "still turning");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> picker.getSelectedIndex() == 2));
    }

    @FxTest
    public void flickRestsInThePulses() throws Exception {
        var picker = FxTestToolkit.runAndWait(() -> new WheelPicker<>(IntStream.range(0, 60).boxed().toList()));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(new StackPane(picker), 393, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            scene.getPreferences().setReducedMotion(false);
            return scene;
        }, 393, 400);
        FxTestToolkit.waitForEvents();
        int expected = expectedRow(MobileOs.ANDROID, 0, 1000, 30);
        FxTestToolkit.runAndWait(() -> {
            flick(picker, 1000, 30, 1, 0);
            assertEquals(0, picker.getSelectedIndex(), "still spinning");
        });
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> picker.getSelectedIndex() == expected));
        FxTestToolkit.runAndWait(() -> {
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus());
            assertEquals(expected, skin.offset.getValue(), 0);
        });
    }

    @FxTest
    public void stopsAtTheEndAndUnderAFinger() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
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
                assertEquals(6, skin.offset.getValue(), 0, platform.name());
                if (platform.isIos()) {
                    // goes past the end and back before it selects, see flingIntoAnEndBouncesOnIos
                    assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "bounces");
                    skin.offset.stop();
                } else {
                    assertEquals(Animation.Status.STOPPED, skin.offset.getStatus(), "stops dead");
                    assertEquals(6, picker.getSelectedIndex(), platform.name());
                }

                // A press stops a spinning wheel. It then moves to the nearest row, not to the row under the finger.
                var spinning = wheel(platform, 200, 0);
                var spinningSkin = (WheelPickerSkin<?>) spinning.getSkin();
                flick(spinning, 1000, 30, 1, 0);
                spinningSkin.spin.interpolate(0.2);
                double caught = spinningSkin.offset.getValue();
                double middle = spinning.getHeight() / 2;
                spinning.fireEvent(mouse(spinning, MouseEvent.MOUSE_PRESSED, middle + 64));
                assertEquals(Animation.Status.STOPPED, spinningSkin.spin.getStatus(), platform.name());
                assertEquals(caught, spinningSkin.offset.getValue(), 0, platform.name());
                spinning.fireEvent(mouse(spinning, MouseEvent.MOUSE_RELEASED, middle + 64));
                SpringTransitions.interpolate(spinningSkin.offset, 1);
                assertEquals(Math.round(caught), spinningSkin.offset.getValue(), 0, platform.name());
                assertEquals(0, spinning.getSelectedIndex(), platform + " until the spring is there");
                spinningSkin.offset.stop();
            });
        }
    }

    // e.g. a swipe between tabs or the edge swipe, which starts on the wheel and then takes over the finger
    @FxTest
    public void snapsToARowWhenAnotherGestureTakesTheFinger() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = wheel(platform, 60, 20);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                long[] nanos = clock(picker);
                double middle = picker.getHeight() / 2;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
                for (int i = 1; i <= 40; i++) {
                    nanos[0] += FRAME_NANOS;
                    picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - i));
                }
                double held = skin.offset.getValue();
                assertTrue(held > 20.5 && held < 21.5, platform + " between two rows: " + held);
                nanos[0] += STILL_NANOS;
                Event.fireEvent(picker.lookup(".item"), new Event(Gestures.CANCELED));
                // as after a lift at rest
                if (platform.isIos()) {
                    assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), platform + " snaps");
                    SpringTransitions.interpolate(skin.offset, 1);
                    assertEquals(21, skin.offset.getValue(), 0, platform + " on the nearest row");
                    skin.offset.stop();
                } else {
                    assertEquals(Animation.Status.RUNNING, skin.glide.getStatus(), platform + " adjusts");
                    skin.glide.interpolate(1);
                    assertEquals(21, skin.offset.getValue(), 0, platform + " on the nearest row");
                    assertEquals(21, picker.getSelectedIndex(), platform.name());
                }

                // the wheel ignores the rest of that gesture
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle - 200));
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle - 200));
                assertFalse(running(skin), platform.name());
                assertEquals(21, skin.offset.getValue(), 0, platform + " stays");
            });
        }
    }

    @FxTest
    public void dragPastAnEndRubberBandsOnIos() {
        FxTestToolkit.runAndWait(() -> {
            // UIPickerView moves 42.3 pt for 90 pt of finger. After the lift at 42 pt it is at 19, 8, and 3 pt after
            // 0.1, 0.2, and 0.3 s.
            var picker = wheel(MobileOs.IOS, 60, 0);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            long[] nanos = clock(picker);
            double middle = picker.getHeight() / 2;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            double previous = 0;
            for (int i = 1; i <= 90; i++) {
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle + i));
                double past = -skin.offset.getValue() * 32;
                assertTrue(past > previous && past - previous < 1, "follows slower than the finger: " + past);
                previous = past;
            }
            assertEquals(42.3, previous, 1, "past the first row");
            nanos[0] += STILL_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 90));
            assertEquals(Animation.Status.STOPPED, skin.spin.getStatus(), "no fling");
            assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "goes back");
            double seconds = skin.offset.getCycleDuration().toSeconds();
            double[] measured = {19, 8, 3};
            for (int i = 0; i < measured.length; i++) {
                SpringTransitions.interpolate(skin.offset, 0.1 * (i + 1) / seconds);
                assertEquals(measured[i], -skin.offset.getValue() * 32, 1.5, "after " + (i + 1) + "00 ms");
            }
            assertEquals(0, picker.getSelectedIndex());

            // a press on the way back catches the wheel where it is, and the wheel follows the finger from that point
            SpringTransitions.interpolate(skin.offset, 0.1 / seconds);
            double caught = skin.offset.getValue();
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
            assertEquals(Animation.Status.STOPPED, skin.offset.getStatus());
            nanos[0] += FRAME_NANOS;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle));
            assertEquals(caught, skin.offset.getValue(), 1E-9, "no jump under the finger");
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle));
            assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "back to the end, not to the row under the finger");
            SpringTransitions.interpolate(skin.offset, 1);
            assertEquals(0, skin.offset.getValue(), 0);
            skin.offset.stop();

            // NumberPicker does not move past its end
            var android = wheel(MobileOs.ANDROID, 60, 0);
            var androidSkin = (WheelPickerSkin<?>) android.getSkin();
            clock(android);
            android.fireEvent(mouse(android, MouseEvent.MOUSE_PRESSED, middle));
            android.fireEvent(mouse(android, MouseEvent.MOUSE_DRAGGED, middle + 90));
            assertEquals(0, androidSkin.offset.getValue(), 0, "Android");
        });
    }

    @FxTest
    public void flingIntoAnEndBouncesOnIos() {
        FxTestToolkit.runAndWait(() -> {
            // UIPickerView at 3113 pt/s, 928 to 960 pt from the end: it reaches the end after about 0.5 s and goes 35
            // to 49 pt past it. It is back within 3 pt 1.0 s after the release and at rest after 1.1 to 1.2 s.
            var picker = wheel(MobileOs.IOS, 60, 26);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            flick(picker, 3113, 8, 1, 0);
            assertEquals(956, (59 - skin.offset.getValue()) * 32, 1, "to the end");
            double spin = skin.spin.getCycleDuration().toSeconds();
            int hitMillis = 0;
            while (skin.spin.getStatus() == Animation.Status.RUNNING) {
                skin.spin.interpolate(++hitMillis / 1000.0 / spin);
                assertTrue(skin.offset.getValue() <= 59, "at the end when the fling is");
            }
            assertEquals(470, hitMillis, 10, "ms to the end");
            assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), "goes on past the end");
            assertEquals(26, picker.getSelectedIndex(), "until it rests");

            double bounce = skin.offset.getCycleDuration().toSeconds();
            double peak = 0;
            for (int millis = 1; millis < 1000 * bounce; millis++) {
                SpringTransitions.interpolate(skin.offset, millis / 1000.0 / bounce);
                double past = (skin.offset.getValue() - 59) * 32;
                assertTrue(past > 0, "does not swing back through the end: " + past);
                peak = Math.max(peak, past);
            }
            assertTrue(peak >= 35 && peak <= 49, "past the end: " + peak);
            SpringTransitions.interpolate(skin.offset, (1.0 - hitMillis / 1000.0) / bounce);
            assertTrue((skin.offset.getValue() - 59) * 32 < 3, "1.0 s after the release");
            SpringTransitions.interpolate(skin.offset, (1.2 - hitMillis / 1000.0) / bounce);
            assertTrue((skin.offset.getValue() - 59) * 32 < 0.5, "1.2 s after the release");
            SpringTransitions.interpolate(skin.offset, 1);
            assertEquals(59, skin.offset.getValue(), 0);
            skin.offset.stop();
        });
    }

    @FxTest
    public void nothingRunsOnceItRests() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            // a fling cut by the last row, a free one and a slow release, each played by the pulses
            int[] rows = {7, 60, 60};
            double[] speeds = {1000, 1000, 200};
            for (int i = 0; i < rows.length; i++) {
                int count = rows[i];
                double speed = speeds[i];
                var picker = FxTestToolkit.runAndWait(() -> new WheelPicker<>(IntStream.range(0, count).boxed().toList()));
                FxTestToolkit.showScene(() -> {
                    var scene = new Scene(new StackPane(picker), 393, 400);
                    scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                    scene.getPreferences().setReducedMotion(false);
                    return scene;
                }, 393, 400);
                FxTestToolkit.waitForEvents();
                var skin = FxTestToolkit.runAndWait(() -> (WheelPickerSkin<?>) picker.getSkin());
                FxTestToolkit.runAndWait(() -> flick(picker, speed, 30, 1, 0));
                String gesture = platform + " at " + speed + " px/s on " + count + " rows";
                assertTrue(FxTestToolkit.runAndWait(() -> running(skin)), gesture + " moves by itself");
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> picker.getSelectedIndex() != 0));
                FxTestToolkit.runAndWait(() -> {
                    assertFalse(running(skin), gesture + " at rest");
                    assertEquals(picker.getSelectedIndex(), skin.offset.getValue(), 0, gesture + " on its row");
                    if (count == 7) {
                        assertEquals(6, picker.getSelectedIndex(), gesture);
                    }
                });
            }
        }
    }

    @FxTest
    public void tapTakesAsLongForAnyDistanceOnIos() {
        FxTestToolkit.runAndWait(() -> {
            // UIPickerView takes 300 ms to a row one or two away. The values are the measured parts of the way after 25
            // to 250 ms.
            int[] millis = {25, 50, 100, 150, 200, 250};
            double[] measured = {0.05, 0.11, 0.33, 0.58, 0.82, 0.97};
            for (int rows : new int[]{1, 2, -2}) {
                var picker = wheel(MobileOs.IOS, 60, 10);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                double middle = picker.getHeight() / 2;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + rows * 32));
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + rows * 32));
                assertEquals(Animation.Status.RUNNING, skin.glide.getStatus(), rows + " rows");
                assertEquals(Animation.Status.STOPPED, skin.offset.getStatus(), "no spring");
                assertEquals(300, skin.glide.getCycleDuration().toMillis(), 0, rows + " rows");
                for (int i = 0; i < millis.length; i++) {
                    skin.glide.interpolate(skin.glide.getInterpolator().interpolate(0.0, 1.0, millis[i] / 300.0));
                    assertEquals(measured[i], (skin.offset.getValue() - 10) / rows, 0.03, rows + " rows after " + millis[i] + " ms");
                }
                assertEquals(10, picker.getSelectedIndex(), "still turning");
                skin.glide.interpolate(1);
                assertEquals(Animation.Status.STOPPED, skin.glide.getStatus(), rows + " rows");
                assertEquals(10 + rows, skin.offset.getValue(), 0, rows + " rows");
                assertEquals(10 + rows, picker.getSelectedIndex(), rows + " rows");
            }

            // a second tap on the way goes on from where the wheel is
            var picker = wheel(MobileOs.IOS, 60, 10);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            double middle = picker.getHeight() / 2;
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 64));
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 64));
            skin.glide.interpolate(0.5);
            assertEquals(11, skin.offset.getValue(), 1E-9);
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 64));
            assertEquals(Animation.Status.STOPPED, skin.glide.getStatus(), "stops under the finger");
            picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 64));
            skin.glide.interpolate(1);
            assertEquals(13, picker.getSelectedIndex(), "two rows below where it was");

            // on Android the wheel springs onto the tapped row
            var android = wheel(MobileOs.ANDROID, 60, 10);
            var androidSkin = (WheelPickerSkin<?>) android.getSkin();
            android.fireEvent(mouse(android, MouseEvent.MOUSE_PRESSED, middle + 64));
            android.fireEvent(mouse(android, MouseEvent.MOUSE_RELEASED, middle + 64));
            assertEquals(Animation.Status.STOPPED, androidSkin.glide.getStatus(), "Android");
            assertEquals(Animation.Status.RUNNING, androidSkin.offset.getStatus(), "Android");
            SpringTransitions.interpolate(androidSkin.offset, 1);
            assertEquals(12, androidSkin.offset.getValue(), 0, "Android");
            androidSkin.offset.stop();
        });
    }

    @FxTest
    public void endlessWheelShowsTheFirstRowAfterTheLast() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = endless(platform, 60, 59, false);
                assertEquals(List.of("55", "56", "57", "58", "59", "0", "1", "2", "3"), shown(picker), platform.name());
                assertEquals(60, picker.lookupAll(".item").size(), platform + ", a row for each item");
                picker.setSelectedIndex(0);
                assertEquals(List.of("56", "57", "58", "59", "0", "1", "2", "3", "4"), shown(picker), platform.name());

                // a list shorter than the wheel goes around several times
                var halves = new WheelPicker<>(List.of("00", "30"));
                halves.setWrapAround(true);
                layOut(platform, halves);
                assertEquals(List.of("00", "30", "00", "30", "00", "30", "00", "30", "00"), shown(halves), platform.name());
                halves.setWrapAround(false);
                halves.getParent().applyCss();
                halves.getParent().layout();
                assertEquals(List.of("00", "30"), shown(halves), platform + " with ends");
                assertEquals(2, halves.lookupAll(".item").size(), platform.name());
            });
        }
    }

    @FxTest
    public void endlessWheelTurnsAcrossTheSeam() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var picker = endless(platform, 60, 59, false);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                long[] nanos = clock(picker);
                double middle = picker.getHeight() / 2;
                // a tap on the row below the last one
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle + 32));
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 32));
                assertEquals(0, picker.getSelectedIndex(), platform + " tap");
                assertEquals(60, skin.offset.getValue(), 0, platform + " went on, not back");
                // the keys, both ways
                picker.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP, false, false, false, false));
                assertEquals(59, picker.getSelectedIndex(), platform + " up");
                picker.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                picker.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN, false, false, false, false));
                assertEquals(1, picker.getSelectedIndex(), platform + " down");
                // a screen reader
                picker.executeAccessibleAction(AccessibleAction.DECREMENT);
                picker.executeAccessibleAction(AccessibleAction.DECREMENT);
                assertEquals(59, picker.getSelectedIndex(), platform + " decrement");
                assertEquals("59", picker.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING), platform.name());
                picker.executeAccessibleAction(AccessibleAction.INCREMENT);
                assertEquals(0, picker.getSelectedIndex(), platform + " increment");
                assertEquals("0", picker.queryAccessibleAttribute(AccessibleAttribute.VALUE_STRING), platform.name());
                // a drag from the first row back by 500 px, where a wheel with ends stops
                double from = skin.offset.getValue();
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_PRESSED, middle));
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle + 20));
                nanos[0] += FRAME_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_DRAGGED, middle + 500));
                double dragged = from - skin.offset.getValue();
                assertEquals(500 / 32.0, dragged, 0.65, platform + " goes on under the finger");
                nanos[0] += STILL_NANOS;
                picker.fireEvent(mouse(picker, MouseEvent.MOUSE_RELEASED, middle + 500));
                assertEquals(Math.floorMod(-Math.round(dragged), 60), picker.getSelectedIndex(), platform + " drag");
            });

            FxTestToolkit.runAndWait(() -> {
                // a flick from 55 passes 59 and comes to rest in the next turn
                var picker = endless(platform, 60, 55, true);
                var skin = (WheelPickerSkin<?>) picker.getSkin();
                flick(picker, 1000, 30, 1, 0);
                int expected = expectedRow(platform, 55, 1000, 30);
                assertTrue(expected > 59, platform + " past the seam: " + expected);
                finish(skin);
                assertEquals(expected, skin.offset.getValue(), 0, platform + " flick");
                assertEquals(expected - 60, picker.getSelectedIndex(), platform + " flick");

                // a selection by the app turns to the nearest row with that value, which here is in the next round
                picker.setSelectedIndex(1);
                assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), platform.name());
                SpringTransitions.interpolate(skin.offset, 1);
                assertEquals(61, skin.offset.getValue(), 0, platform + " select");
                skin.offset.stop();

                // no rubber band, there is no end to pull it past
                var first = endless(platform, 60, 0, true);
                var firstSkin = (WheelPickerSkin<?>) first.getSkin();
                clock(first);
                double middle = first.getHeight() / 2;
                first.fireEvent(mouse(first, MouseEvent.MOUSE_PRESSED, middle));
                first.fireEvent(mouse(first, MouseEvent.MOUSE_DRAGGED, middle + 20));
                first.fireEvent(mouse(first, MouseEvent.MOUSE_DRAGGED, middle + 90));
                assertEquals(90 / 32.0, -firstSkin.offset.getValue(), 0.65, platform + " a pixel for a pixel");
                assertTrue(shown(first).containsAll(List.of("58", "59")), platform + " before the first row: " + shown(first));
            });
        }
    }

    @FxTest
    public void fingersScrollEventsAreNoMouseWheel() {
        FxTestToolkit.runAndWait(() -> {
            var picker = wheel(MobileOs.IOS, 60, 10);
            var skin = (WheelPickerSkin<?>) picker.getSkin();
            // the scroll events of a drag and the inertia of the system after it must not stop a fling
            flick(picker, 1000, 30, 1, 0);
            picker.fireEvent(scroll(picker, -40, true));
            assertEquals(Animation.Status.RUNNING, skin.spin.getStatus(), "still flung");
            assertEquals(Animation.Status.STOPPED, skin.offset.getStatus());
            assertEquals(expectedRow(MobileOs.IOS, 10, 1000, 30), playFlingToEnd(picker));
            int row = picker.getSelectedIndex();
            picker.fireEvent(scroll(picker, -40, false));
            SpringTransitions.interpolate(skin.offset, 1);
            assertEquals(row + 1, skin.offset.getValue(), 0, "a row for a notch of the mouse wheel");
            skin.offset.stop();
        });
    }

    @FxTest
    public void reducedMotionJumps() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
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

    @FxTest
    public void wheelsOfTimeAndDateFlingAlike() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var time = new TimePicker(LocalTime.of(9, 10));
                time.setStyle(WHEELS);
                time.setUse24Hour(true);
                layOut(platform, time, true);
                var minutes = TimePickerTest.wheels(time).get(1);
                assertEquals(10, minutes.getSelectedIndex());
                flick(minutes, 1000, 30, 1, 0);
                ((WheelPickerSkin<?>) minutes.getSkin()).spin.interpolate(0.5);
                assertEquals(LocalTime.of(9, 10), time.getValue(), platform + " while it spins");
                int minute = expectedRow(platform, 10, 1000, 30);
                assertEquals(minute, playFlingToEnd(minutes), platform.name());
                assertEquals(LocalTime.of(9, minute), time.getValue(), platform.name());

                var date = new WheelDatePicker(LocalDate.of(2026, 10, 12));
                layOut(platform, date, true);
                var years = TimePickerTest.wheels(date).get(2);
                int row = years.getSelectedIndex();
                flick(years, 1000, 30, 1, 0);
                ((WheelPickerSkin<?>) years.getSkin()).spin.interpolate(0.5);
                assertEquals(LocalDate.of(2026, 10, 12), date.getValue(), platform + " while it spins");
                int flung = expectedRow(platform, row, 1000, 30) - row;
                assertEquals(row + flung, playFlingToEnd(years), platform.name());
                assertEquals(LocalDate.of(2026 + flung, 10, 12), date.getValue(), platform.name());
            });
        }
    }

    // from memory of UIDatePicker and the hour spinner of TimePickerSpinnerDelegate, not measured
    @FxTest
    public void hourWheelFlungPastTwelveChangesThePeriodEachTime() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var time = new TimePicker(LocalTime.of(10, 30));
                time.setStyle(WHEELS);
                time.setUse24Hour(false);
                layOut(platform, time, true);
                var hours = TimePickerTest.wheels(time).get(0);
                var period = TimePickerTest.wheels(time).get(2);
                var skin = (WheelPickerSkin<?>) hours.getSkin();
                int[] changes = {0};
                period.selectedIndexProperty().addListener(obs -> changes[0]++);
                flick(hours, 2500, 40, 1, 0);
                int underTheFinger = changes[0];
                assertEquals(1, underTheFinger, platform + " past 11 in the drag");
                assertEquals(LocalTime.of(10, 30), time.getValue(), platform + " while it spins, not 10 PM");
                for (int i = 1; i <= 200 && skin.spin.getStatus() == Animation.Status.RUNNING; i++) {
                    skin.spin.interpolate(i / 200.0);
                }
                if (skin.glide.getStatus() == Animation.Status.RUNNING) {
                    skin.glide.interpolate(1);
                }
                int row = (int) skin.offset.getValue();
                int passes = row / 12;
                assertTrue(passes > underTheFinger, platform + " past 12 in the fling, on row " + row);
                assertEquals(passes, changes[0], platform + " once for each pass");
                assertEquals(LocalTime.of(row % 12 + (passes % 2 == 0 ? 0 : 12), 30), time.getValue(), platform.name());

                // the wheel also turns past 12 for a time set by the app, but this must not change AM/PM again
                time.setValue(LocalTime.of(11, 30));
                SpringTransitions.interpolate(skin.offset, 1);
                time.setValue(LocalTime.of(12, 30));
                assertEquals(Animation.Status.RUNNING, skin.offset.getStatus(), platform.name());
                SpringTransitions.interpolate(skin.offset, 1);
                skin.offset.stop();
                assertEquals(0, hours.getSelectedIndex(), platform.name());
                assertEquals(LocalTime.of(12, 30), time.getValue(), platform + " set by the app");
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

    // an endless one, at rest on the selected row
    private static WheelPicker<Integer> endless(MobileOs platform, int rows, int selected, boolean animated) {
        var picker = new WheelPicker<>(IntStream.range(0, rows).boxed().toList());
        picker.setWrapAround(true);
        picker.setSelectedIndex(selected);
        layOut(platform, picker, animated);
        return picker;
    }

    private static double textOpacity(Node row) {
        return ((Parent) row).getChildrenUnmodifiable().get(0).getOpacity();
    }

    // the copy of the row that the band shows, or null
    private static Node selectedRow(WheelPicker<?> picker, String text) {
        return picker.lookupAll(".selected-item").stream()
                .filter(row -> row.isVisible() && text.equals(((Label) row).getText())).findFirst().orElse(null);
    }

    // the texts of the rows that show, from the top
    private static List<String> shown(WheelPicker<?> picker) {
        return picker.lookupAll(".item").stream().filter(Node::isVisible)
                .sorted(Comparator.comparingDouble(Node::getTranslateY))
                .map(row -> ((Label) row).getText()).toList();
    }

    // plays a fling to its end, on Android with the motion onto the row after it
    private static void finish(WheelPickerSkin<?> skin) {
        assertEquals(Animation.Status.RUNNING, skin.spin.getStatus(), "flung");
        skin.spin.interpolate(1);
        if (skin.glide.getStatus() == Animation.Status.RUNNING) {
            skin.glide.interpolate(1);
        }
    }

    // the clock of the skin, which stands still unless the test moves it
    private static long[] clock(WheelPicker<?> picker) {
        long[] nanos = {0};
        ((WheelPickerSkin<?>) picker.getSkin()).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Presses the middle and drags up at a steady speed, which the screen reports every 4 ms, then
     * lifts with the last drag
     *
     * @param batch    number of drags that the skin handles together, at the time of the last one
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
     * The touch samples of the system for the finger of {@link #flick}, in the scene and with a separate clock
     *
     * @param restNanos between the last move and the lift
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

    // when the skin handles the drag that happened at index * 4 ms
    private static long handledNanos(int index, int drags, int batch, long gapNanos) {
        int last = Math.min(drags, (index + batch - 1) / batch * batch);
        return last * TOUCH_NANOS - (last - index) * gapNanos;
    }

    // whether any motion of the skin is playing
    private static boolean running(WheelPickerSkin<?> skin) {
        return skin.spin.getStatus() == Animation.Status.RUNNING || skin.offset.getStatus() == Animation.Status.RUNNING
                || skin.glide.getStatus() == Animation.Status.RUNNING;
    }

    private static ScrollEvent scroll(Node node, double deltaY, boolean direct) {
        var scene = node.localToScene(node.getLayoutBounds().getWidth() / 2, node.getLayoutBounds().getHeight() / 2);
        return new ScrollEvent(ScrollEvent.SCROLL, scene.getX(), scene.getY(), scene.getX(), scene.getY(), false, false, false, false,
                direct, false, 0, deltaY, 0, deltaY, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    // plays the fling to its end
    private static int playFlingToEnd(WheelPicker<?> picker) {
        var skin = (WheelPickerSkin<?>) picker.getSkin();
        finish(skin);
        assertEquals(picker.getSelectedIndex(), skin.offset.getValue(), 0, "on a whole row");
        return picker.getSelectedIndex();
    }

    /**
     * The row nearest to the end of the fling of the platform. UIScrollView decays over (v - 10 px/s) * 0.4995 s.
     * Android uses the spline of Scroller from the end of the touch slop, at no more than the 1000 px/s of
     * NumberPicker.
     *
     * @param drags of 4 ms under the finger before it lifts
     */
    private static int expectedRow(MobileOs platform, int row, double pixelsPerSecond, int drags) {
        double dragged = pixelsPerSecond * drags * TOUCH_NANOS * 1E-9 - (platform.isAndroid() ? slop(pixelsPerSecond) : 0);
        double flung;
        if (pixelsPerSecond == 0) {
            flung = 0;
        } else if (platform.isIos()) {
            flung = (pixelsPerSecond - 10) * 0.4995;
        } else {
            double deceleration = 0.015 * 9.80665 * 39.37 * 160 * 0.84;
            double rate = Math.log(0.78) / Math.log(0.9);
            flung = deceleration * Math.pow(0.35 * Math.min(pixelsPerSecond, 1000) / deceleration, rate / (rate - 1));
        }
        return (int) Math.round(row + (dragged + flung) / 32);
    }

    // [px] of a flick that NumberPicker ignores: up to the first drag past the touch slop of 8 px
    private static double slop(double pixelsPerSecond) {
        double step = pixelsPerSecond * TOUCH_NANOS * 1E-9;
        return step * (Math.floor(8 / step + 1E-9) + 1);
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

    // Two comments: '// between two drags' above TOUCH_NANOS and FRAME_NANOS, and '// longer than a finger may rest
    // before its lift still counts as a flick' above STILL_NANOS
    private static final long TOUCH_NANOS = 4_000_000;
    private static final long FRAME_NANOS = 8_000_000;
    private static final long STILL_NANOS = 150_000_000;
    // the time on the touch clock of the system at a press, which is not the clock of the skin
    private static final long UPTIME_NANOS = 123_456_789_000_000L;
    // drags of 0.8 px at 200 px/s that lift 0.31, 0.47, 0.54, 0.71, 1.11, 1.46 and 1.53 rows from the start
    private static final int[] SLOW_DRAGS = {13, 20, 23, 30, 47, 62, 65};
    // a TimePicker on wheels in both themes, since the default skin of the Android theme opens the dial
    private static final String WHEELS = "-fx-skin: \"us.hebi.mobilefx.controls.WheelTimePickerSkin\";";

}

package us.hebi.mobilefx.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.collections.FXCollections;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.util.StringConverter;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Both spinner buttons are at the end, disabled at a bound, and have the minimum touch target. iOS shows a stepper, and
 * Android keeps the outlined field. A finger steps like UIStepper on iOS and like SpinnerSkin on Android, without
 * taking the focus. The spinner asks for the keyboard that fits its values. The spinner keeps its preferred width on
 * iOS and fills the width on Android. The value is as wide as its longest bound.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class StepperSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void bothPlatforms() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 10, 3);
                layOut(spinner, platform);
                assertInstanceOf(StepperSkin.class, spinner.getSkin(), platform.name());
            }
        });
    }

    @FxTest
    public void androidButtonsInsideTheField() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.ANDROID);
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            var increment = (Region) spinner.lookup(".increment-arrow-button");
            assertEquals(56, spinner.getHeight(), "the outlined field's height");
            assertEquals(48, decrement.getWidth());
            assertEquals(decrement.getLayoutX() + 48, increment.getLayoutX(), "side by side");
            assertEquals(spinner.getWidth() - spinner.snappedRightInset(), increment.getLayoutX() + 48, "at the end");
            assertEquals(decrement.getLayoutY(), increment.getLayoutY());
            assertEquals(spinner.getHeight() / 2, increment.getLayoutY() + increment.getHeight() / 2, "in the middle of the field");
            spinner.getValueFactory().setValue(10);
            assertTrue(increment.isDisabled(), "at the bound");
        });
    }

    // the buttons are smaller than the target for a finger, which reaches over their top and bottom edges
    @FxTest
    public void buttonsAreTakenByTheMinimumTarget() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double min = platform.isIos() ? 44 : 48;
            FxTestToolkit.runAndWait(() -> {
                var spinner = new Spinner<Integer>(0, 10, 3);
                var scene = layOut(spinner, platform);
                for (String name : List.of(".decrement-arrow-button", ".increment-arrow-button")) {
                    var button = (Region) spinner.lookup(name);
                    var target = button.localToScene(button.getBoundsInLocal());
                    assertTrue(target.getWidth() >= min, platform + name + " is " + target.getWidth() + " wide");
                    assertEquals(min, target.getHeight(), platform + name + " target");
                    assertTrue(button.getHeight() < min, platform + name + " itself is " + button.getHeight() + " tall");
                    var field = Nodes.getSceneBounds(spinner);
                    assertTrue(target.getMinY() >= field.getMinY() && target.getMaxY() <= field.getMaxY(), platform + name + " inside the spinner");
                }
                // a press on the padding above the plus
                var increment = (Region) spinner.lookup(".increment-arrow-button");
                var target = increment.localToScene(increment.getBoundsInLocal());
                double x = target.getCenterX(), y = target.getMinY() + 0.5;
                FakeTouch.tap(scene, x, y);
                assertEquals(4, spinner.getValue(), platform + " incremented by a press on the target's edge");
            });
        }
    }

    @FxTest
    public void buttonsSideBySideAtTheEnd() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            spinner.setPrefWidth(250);
            layOut(spinner, MobileOs.IOS);
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            var increment = (Region) spinner.lookup(".increment-arrow-button");
            assertEquals(47, decrement.getWidth());
            assertEquals(32, decrement.getHeight());
            assertEquals(decrement.getLayoutX() + 47, increment.getLayoutX());
            assertEquals(spinner.getWidth() - spinner.snappedRightInset(), increment.getLayoutX() + 47);
            assertEquals(decrement.getLayoutY(), increment.getLayoutY());
            assertTrue(spinner.getEditor().getLayoutX() + spinner.getEditor().getWidth() < decrement.getLayoutX());
            spinner.increment();
            assertEquals(4, spinner.getValue());
        });
    }

    // Prism fills uneven corners as a path in every frame, so the gray under both iOS buttons is a single fill
    @FxTest
    public void restingFillsHaveEvenCorners() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 10, 3);
                layOut(spinner, platform);
                for (String name : List.of(".text-field", ".decrement-arrow-button", ".increment-arrow-button", ".arrow-buttons")) {
                    var background = ((Region) spinner.lookup(name)).getBackground();
                    if (background != null) {
                        for (var fill : background.getFills()) {
                            assertTrue(fill.getRadii().isUniform(), platform + name + " " + fill.getRadii());
                        }
                    }
                }
                if (platform.isIos()) {
                    var buttons = (Region) spinner.lookup(".arrow-buttons");
                    assertEquals(94, buttons.getWidth(), "under both buttons");
                    assertTrue(buttons.getBackground().getFills().getFirst().getRadii().isUniform());
                }
            }
        });
    }

    // UIStepper is an accessory beside its value, but the outlined field of a form in Compose fills the width
    @FxTest
    public void prefWidthOnIosFullWidthOnAndroid() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var stepper = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(new VBox(stepper), MobileOs.IOS);
            assertEquals(stepper.prefWidth(-1), stepper.getWidth(), "iOS");
            assertTrue(stepper.getWidth() < scene.getWidth(), "iOS is " + stepper.getWidth() + " wide");
            var field = new Spinner<Integer>(0, 10, 3);
            scene = layOut(new VBox(field), MobileOs.ANDROID);
            assertEquals(scene.getWidth(), field.getWidth(), "Android");
        });
    }

    @FxTest
    public void iosAtTheTrailingEdgeOfARow() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var row = new ListItem();
            row.setTitle("Quantity");
            row.setTrailing(spinner);
            layOut(new VBox(row), MobileOs.IOS);
            assertEquals(spinner.prefWidth(-1), spinner.getWidth());
            double end = row.sceneToLocal(Nodes.getSceneBounds(spinner)).getMaxX();
            assertEquals(row.getWidth() - row.getPadding().getRight(), end, 0.5);
        });
    }

    // measured on the iPhone, Android's buttons are inside the field
    @FxTest
    public void iosGapIs8() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.IOS);
            var editor = spinner.getEditor();
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            assertEquals(8, decrement.getLayoutX() - (editor.getLayoutX() + editor.getWidth()));
        });
    }

    @FxTest
    public void valueAsWideAsItsLongestBound() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var tens = new Spinner<Integer>(0, 10, 3);
                var hundreds = new Spinner<Integer>(0, 100, 3);
                var tenThousands = new Spinner<Integer>(0, 10000, 3);
                layOut(new VBox(tens, hundreds, tenThousands), platform);
                assertTrue(tens.prefWidth(-1) < hundreds.prefWidth(-1), platform + " 0-10 under 0-100");
                assertTrue(hundreds.prefWidth(-1) < tenThousands.prefWidth(-1), platform + " 0-100 under 0-10000");
                ((SpinnerValueFactory.IntegerSpinnerValueFactory) tens.getValueFactory()).setMax(10000);
                assertEquals(tenThousands.prefWidth(-1), tens.prefWidth(-1), platform + " after its maximum grew");
                var whole = new Spinner<Double>(0, 10, 3, 1);
                var halves = new Spinner<Double>(0, 10, 3, 0.5);
                layOut(new VBox(whole, halves), platform);
                assertTrue(whole.prefWidth(-1) < halves.prefWidth(-1), platform + " room for 9.5");
                var millimeters = new Spinner<Integer>(0, 100, 3);
                millimeters.getValueFactory().setConverter(new StringConverter<>() {
                    @Override
                    public String toString(Integer value) {
                        return value + " mm";
                    }

                    @Override
                    public Integer fromString(String text) {
                        return Integer.valueOf(text.replace("mm", "").trim());
                    }
                });
                layOut(new VBox(millimeters), platform);
                var editor = millimeters.getEditor();
                var text = new Text("100 mm");
                text.setFont(editor.getFont());
                assertTrue(hundreds.prefWidth(-1) < millimeters.prefWidth(-1), platform + " 0-100 under 0-100 mm");
                // without the 1 px for the caret on either side
                assertTrue(editor.getWidth() - editor.snappedLeftInset() - 2 - editor.snappedRightInset() >= text.getLayoutBounds().getWidth(),
                        platform + " room for 100 mm");
            }
        });
    }

    @FxTest
    public void iosNarrowMaxKeepsTheValueAndButtonsInside() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            spinner.setMaxWidth(80);
            layOut(spinner, MobileOs.IOS);
            var editor = spinner.getEditor();
            var text = new Text("10");
            text.setFont(editor.getFont());
            assertTrue(editor.getWidth() - editor.snappedLeftInset() - 2 - editor.snappedRightInset() >= text.getLayoutBounds().getWidth(),
                    "room for 10 in " + editor.getWidth());
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            var increment = (Region) spinner.lookup(".increment-arrow-button");
            assertTrue(decrement.getLayoutX() >= editor.getLayoutX() + editor.getWidth());
            assertTrue(increment.getLayoutX() + increment.getWidth() <= spinner.getWidth(),
                    "inside " + spinner.getWidth());
        });
    }

    // minus and plus as in UIStepper, remove and add as in Material
    @FxTest
    public void glyphsAreMinusAndPlus() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 10, 3);
                layOut(spinner, platform);
                var minus = (Region) spinner.lookup(".decrement-arrow");
                var plus = (Region) spinner.lookup(".increment-arrow");
                assertEquals(14, minus.getWidth(), platform.name());
                assertEquals(2, minus.getHeight(), platform.name());
                assertEquals(14, plus.getWidth(), platform.name());
                assertEquals(14, plus.getHeight(), platform.name());
            }
        });
    }

    @FxTest
    public void editablePseudoClass() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.IOS);
            assertFalse(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
            spinner.setEditable(true);
            assertTrue(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
        });
    }

    @FxTest
    public void disabledAtABound() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 10);
            layOut(spinner, MobileOs.IOS);
            var decrement = spinner.lookup(".decrement-arrow-button");
            var increment = spinner.lookup(".increment-arrow-button");
            assertTrue(increment.isDisabled());
            assertFalse(decrement.isDisabled());
            var glyph = (Region) increment.lookup(".increment-arrow");
            // dimmed by its color, opacity would draw it offscreen
            assertEquals(1, glyph.getOpacity());
            assertEquals(0.3, ((Color) glyph.getBackground().getFills().getFirst().getFill()).getOpacity(), 1E-6, "dimmed glyph");
            spinner.decrement();
            assertFalse(increment.isDisabled());
            spinner.getValueFactory().setValue(0);
            assertTrue(decrement.isDisabled());
            // a stepper that wraps around never stops
            var wrapping = new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 10, 0);
            wrapping.setWrapAround(true);
            spinner.setValueFactory(wrapping);
            assertFalse(decrement.isDisabled());
        });
    }

    // UIStepper has no disabled look, a disabled stepper dims only the glyph at its bound
    @FxTest
    public void disabledStepperDimsOnlyTheBound() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 10);
            spinner.setDisable(true);
            layOut(spinner, MobileOs.IOS);
            assertEquals(1, spinner.getOpacity());
            var increment = (Region) spinner.lookup(".increment-arrow");
            var decrement = (Region) spinner.lookup(".decrement-arrow");
            assertEquals(0.3, ((Color) increment.getBackground().getFills().getFirst().getFill()).getOpacity(), 1E-6, "at the bound");
            assertEquals(1, ((Color) decrement.getBackground().getFills().getFirst().getFill()).getOpacity(), 1E-6, "as an enabled one");
        });
    }

    @FxTest
    public void followsTheRange() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 5);
            layOut(spinner, MobileOs.IOS);
            var decrement = spinner.lookup(".decrement-arrow-button");
            var increment = spinner.lookup(".increment-arrow-button");
            var factory = (SpinnerValueFactory.IntegerSpinnerValueFactory) spinner.getValueFactory();
            factory.setMax(5);
            assertTrue(increment.isDisabled(), "a max at the value");
            factory.setWrapAround(true);
            assertFalse(increment.isDisabled(), "wraps around");
            factory.setWrapAround(false);
            factory.setMin(5);
            assertTrue(decrement.isDisabled(), "a min at the value");

            var replaced = new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 10, 5);
            spinner.setValueFactory(replaced);
            assertFalse(increment.isDisabled());
            replaced.setMax(5);
            assertTrue(increment.isDisabled(), "the new factory's max");

            var decimals = new Spinner<Double>(0, 1, 0.5, 0.1);
            layOut(decimals, MobileOs.IOS);
            ((SpinnerValueFactory.DoubleSpinnerValueFactory) decimals.getValueFactory()).setMax(0.5);
            assertTrue(decimals.lookup(".increment-arrow-button").isDisabled(), "a double max at the value");
        });
    }

    @FxTest
    public void listBounds() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<String>(FXCollections.observableArrayList("Low", "Mid", "High"));
            layOut(spinner, MobileOs.IOS);
            assertTrue(spinner.lookup(".decrement-arrow-button").isDisabled());
            spinner.increment(2);
            assertEquals("High", spinner.getValue());
            assertTrue(spinner.lookup(".increment-arrow-button").isDisabled());
            assertFalse(spinner.lookup(".decrement-arrow-button").isDisabled());
        });
    }

    @FxTest
    public void iosTapStepsWhenItLifts() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(spinner, MobileOs.IOS);
            var plus = center(spinner.lookup(".increment-arrow-button"));
            var minus = center(spinner.lookup(".decrement-arrow-button"));
            FakeTouch.press(scene, plus.getX(), plus.getY());
            assertEquals(3, spinner.getValue(), "not at the press");
            FakeTouch.release(scene, plus.getX(), plus.getY());
            assertEquals(4, spinner.getValue());
            FakeTouch.tap(scene, minus.getX(), minus.getY());
            assertEquals(3, spinner.getValue());
            // lifted off the button, over the value
            var value = center(spinner.getEditor());
            FakeTouch.press(scene, plus.getX(), plus.getY());
            FakeTouch.moveTo(scene, value.getX(), value.getY());
            FakeTouch.release(scene, value.getX(), value.getY());
            assertEquals(3, spinner.getValue(), "no step for a lift off the button");
        });
    }

    // UIStepper as measured: 0.654 s to the first step, five more 0.50 s apart, then every 0.10 s, 14 in 4.0 s
    @FxTest
    public void iosHoldStepsLikeUIStepper() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 1000, 0);
            var scene = layOut(spinner, MobileOs.IOS);
            long[] nanos = clock(spinner);
            var plus = center(spinner.lookup(".increment-arrow-button"));
            FakeTouch.press(scene, plus.getX(), plus.getY());
            assertEquals(List.of(654, 1154, 1654, 2154, 2654, 3154, 3254, 3354, 3454, 3554, 3654, 3754, 3854, 3954),
                    hold(spinner, nanos, 4000));
            FakeTouch.release(scene, plus.getX(), plus.getY());
            assertEquals(14, spinner.getValue(), "no step for the lift after a hold");
            assertEquals(List.of(), hold(spinner, nanos, 5000), "stops with the lift");
        });
    }

    // as in SpinnerSkin: a step at the press, the next after the initial delay of the spinner, then one per repeat
    // delay
    @FxTest
    public void androidStepsAtThePressAndRepeats() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 1000, 0);
            var scene = layOut(spinner, MobileOs.ANDROID);
            long[] nanos = clock(spinner);
            int first = (int) spinner.getInitialDelay().toMillis();
            int repeat = (int) spinner.getRepeatDelay().toMillis();
            var plus = center(spinner.lookup(".increment-arrow-button"));
            FakeTouch.press(scene, plus.getX(), plus.getY());
            assertEquals(1, spinner.getValue(), "at the press");
            assertEquals(List.of(first, first + repeat, first + 2 * repeat), hold(spinner, nanos, first + 2 * repeat));
            FakeTouch.release(scene, plus.getX(), plus.getY());
            assertEquals(4, spinner.getValue(), "no step for the lift");
            assertEquals(List.of(), hold(spinner, nanos, first + 4 * repeat), "stops with the lift");
        });
    }

    // the focus would bring up the keyboard of an editable spinner, UIStepper never takes it
    @FxTest
    public void fingerOnAButtonLeavesTheFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var spinner = new Spinner<Integer>(0, 10, 3);
                spinner.setEditable(true);
                var other = new TextField();
                var root = new VBox(other, spinner);
                var scene = new Scene(root, 300, 200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.applyCss();
                root.layout();
                other.requestFocus();
                var plus = center(spinner.lookup(".increment-arrow-button"));
                FakeTouch.press(scene, plus.getX(), plus.getY());
                assertSame(other, scene.getFocusOwner(), platform + " at the press");
                FakeTouch.release(scene, plus.getX(), plus.getY());
                assertEquals(4, spinner.getValue(), platform.name());
                assertSame(other, scene.getFocusOwner(), platform + " after the tap");
                // a mouse click focuses the spinner as in SpinnerSkin, so its keys work
                for (var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                    SceneHelper.processMouseEvent(scene, new MouseEvent(type, plus.getX(), plus.getY(), plus.getX(), plus.getY(),
                            MouseButton.PRIMARY, 1, false, false, false, false, type == MouseEvent.MOUSE_PRESSED, false, false,
                            false, false, false, null));
                }
                assertSame(spinner, scene.getFocusOwner(), platform + " a mouse");
            });
        }
    }

    // a touch leaves :hover on the button it lifted from
    @FxTest
    public void androidButtonLooksPressedOnlyWhilePressed() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(spinner, MobileOs.ANDROID);
            var plus = (Region) spinner.lookup(".increment-arrow-button");
            var rest = plus.getBackground();
            var at = center(plus);
            FakeTouch.press(scene, at.getX(), at.getY());
            plus.applyCss();
            assertNotEquals(rest, plus.getBackground(), "while pressed");
            // Material's 40 dp state layer around the glyph
            var layer = plus.getBackground().getFills().get(0);
            assertEquals(40, plus.getWidth() - layer.getInsets().getLeft() - layer.getInsets().getRight(), "state layer");
            assertEquals(40, plus.getHeight() - layer.getInsets().getTop() - layer.getInsets().getBottom(), "state layer");
            assertTrue(layer.getRadii().getTopLeftHorizontalRadius() >= 20, "a circle");
            FakeTouch.release(scene, at.getX(), at.getY());
            plus.applyCss();
            assertTrue(plus.isHover(), "the finger's mouse stays over it");
            assertEquals(rest, plus.getBackground(), "after the lift");
        });
    }

    @FxTest
    public void asksForTheKeysOfItsValues() throws Exception {
        FxTestToolkit.runAndWait(() -> {
            var integers = new Spinner<Integer>(0, 10, 3);
            layOut(integers, MobileOs.IOS);
            assertEquals(InputTraits.KeyboardType.NUMBER, InputTraits.getKeyboardType(integers));
            ((SpinnerValueFactory.IntegerSpinnerValueFactory) integers.getValueFactory()).setMin(-5);
            assertEquals(InputTraits.KeyboardType.SIGNED_DECIMAL, InputTraits.getKeyboardType(integers), "a minus for a negative min");
            integers.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 5, 1));
            assertEquals(InputTraits.KeyboardType.NUMBER, InputTraits.getKeyboardType(integers), "the new factory's");

            var decimals = new Spinner<Double>(0, 1, 0.5, 0.1);
            layOut(decimals, MobileOs.ANDROID);
            assertEquals(InputTraits.KeyboardType.DECIMAL, InputTraits.getKeyboardType(decimals));
            ((SpinnerValueFactory.DoubleSpinnerValueFactory) decimals.getValueFactory()).setMin(-1);
            assertEquals(InputTraits.KeyboardType.SIGNED_DECIMAL, InputTraits.getKeyboardType(decimals));

            var names = new Spinner<String>(FXCollections.observableArrayList("Low", "Mid", "High"));
            layOut(names, MobileOs.IOS);
            assertNull(InputTraits.getKeyboardType(names), "text for a list's items");
        });
    }

    private static Scene layOut(Node content, MobileOs platform) {
        var root = new StackPane(content);
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.applyCss();
        root.layout();
        return scene;
    }

    // the clock of the skin, which stands still unless the test moves it
    private static long[] clock(Spinner<?> spinner) {
        long[] nanos = {0};
        ((StepperSkin<?>) spinner.getSkin()).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Plays the pulses of a held button by hand, one every 2 ms of the clock
     *
     * @return [ms] since the start of the clock at which the value changed
     */
    private static List<Integer> hold(Spinner<Integer> spinner, long[] nanos, int untilMillis) {
        var steppedAt = new ArrayList<Integer>();
        for (int millis = (int) (nanos[0] / 1_000_000) + 2; millis <= untilMillis; millis += 2) {
            nanos[0] = millis * 1_000_000L;
            int before = spinner.getValue();
            ((StepperSkin<?>) spinner.getSkin()).stepIfDue();
            if (spinner.getValue() != before) {
                steppedAt.add(millis);
            }
        }
        return steppedAt;
    }

    private static Point2D center(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

}

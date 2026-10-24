package us.hebi.mobile.ui.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.event.EventType;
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
import javafx.scene.text.Text;
import javafx.util.StringConverter;
import org.junit.jupiter.api.BeforeAll;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Spinners have both buttons at the end, disabled at a bound and taken by the minimum target: iOS's are
 * steppers, Android's keep the outlined field. A finger steps them like UIStepper on iOS and as SpinnerSkin
 * does on Android, on the skin's clock, which is the test's, and leaves the focus where it is. They ask for
 * the keys of their values. iOS's keep their preferred width, Android's fill the width, and the value is as wide
 * as its longest bound.
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class StepperSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void bothPlatforms() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 10, 3);
                layOut(spinner, platform);
                assertInstanceOf(StepperSkin.class, spinner.getSkin(), platform.name());
            }
        });
    }

    @TestFx
    public void androidButtonsInsideTheField() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    // the buttons are smaller than a finger's target, which reaches over their top and bottom edges
    @TestFx
    public void buttonsAreTakenByTheMinimumTarget() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            double min = platform == MobileOs.IOS ? 44 : 48;
            FxPlatform.runAndWait(() -> {
                var spinner = new Spinner<Integer>(0, 10, 3);
                var scene = layOut(spinner, platform);
                for (String name : List.of(".decrement-arrow-button", ".increment-arrow-button")) {
                    var button = (Region) spinner.lookup(name);
                    var target = button.localToScene(button.getBoundsInLocal());
                    assertTrue(target.getWidth() >= min, platform + name + " is " + target.getWidth() + " wide");
                    assertEquals(min, target.getHeight(), platform + name + " target");
                    assertTrue(button.getHeight() < min, platform + name + " itself is " + button.getHeight() + " tall");
                    var field = spinner.localToScene(spinner.getLayoutBounds());
                    assertTrue(target.getMinY() >= field.getMinY() && target.getMaxY() <= field.getMaxY(), platform + name + " inside the spinner");
                }
                // a press on the padding above the plus
                var increment = (Region) spinner.lookup(".increment-arrow-button");
                var target = increment.localToScene(increment.getBoundsInLocal());
                double x = target.getCenterX(), y = target.getMinY() + 0.5;
                SceneHelper.processMouseEvent(scene, new MouseEvent(MouseEvent.MOUSE_PRESSED, x, y, x, y, MouseButton.PRIMARY, 1,
                        false, false, false, false, true, false, false, true, false, false, null));
                SceneHelper.processMouseEvent(scene, new MouseEvent(MouseEvent.MOUSE_RELEASED, x, y, x, y, MouseButton.PRIMARY, 1,
                        false, false, false, false, false, false, false, true, false, false, null));
                assertEquals(4, spinner.getValue(), platform + " incremented by a press on the target's edge");
            });
        }
    }

    @TestFx
    public void buttonsSideBySideAtTheEnd() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    // a fill with uneven corners is a path that Prism fills every frame, the gray of iOS's buttons is one
    @TestFx
    public void restingFillsHaveEvenCorners() throws Exception {
        FxPlatform.runAndWait(() -> {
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
                if (platform == MobileOs.IOS) {
                    var buttons = (Region) spinner.lookup(".arrow-buttons");
                    assertEquals(94, buttons.getWidth(), "under both buttons");
                    assertTrue(buttons.getBackground().getFills().getFirst().getRadii().isUniform());
                }
            }
        });
    }

    // UIStepper is an accessory beside its value, a Compose form's outlined field fills its width
    @TestFx
    public void prefWidthOnIosFullWidthOnAndroid() throws Exception {
        FxPlatform.runAndWait(() -> {
            var stepper = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(new VBox(stepper), MobileOs.IOS);
            assertEquals(stepper.prefWidth(-1), stepper.getWidth(), "iOS");
            assertTrue(stepper.getWidth() < scene.getWidth(), "iOS is " + stepper.getWidth() + " wide");
            var field = new Spinner<Integer>(0, 10, 3);
            scene = layOut(new VBox(field), MobileOs.ANDROID);
            assertEquals(scene.getWidth(), field.getWidth(), "Android");
        });
    }

    @TestFx
    public void iosAtTheTrailingEdgeOfARow() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var row = new ListItem(false);
            row.setTitle("Quantity");
            row.getTrailing().add(spinner);
            layOut(new VBox(row), MobileOs.IOS);
            assertEquals(spinner.prefWidth(-1), spinner.getWidth());
            double end = row.sceneToLocal(spinner.localToScene(spinner.getLayoutBounds())).getMaxX();
            assertEquals(row.getWidth() - row.getPadding().getRight(), end, 0.5);
        });
    }

    // measured on MotionRef, Android's buttons are inside the field
    @TestFx
    public void iosGapIs8() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.IOS);
            var editor = spinner.getEditor();
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            assertEquals(8, decrement.getLayoutX() - (editor.getLayoutX() + editor.getWidth()));
        });
    }

    @TestFx
    public void valueAsWideAsItsLongestBound() throws Exception {
        FxPlatform.runAndWait(() -> {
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
                // beside the caret's 1 px on either side
                assertTrue(editor.getWidth() - editor.snappedLeftInset() - 2 - editor.snappedRightInset() >= text.getLayoutBounds().getWidth(),
                        platform + " room for 100 mm");
            }
        });
    }

    // UIStepper's minus and plus, Material's remove and add
    @TestFx
    public void glyphsAreMinusAndPlus() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void editablePseudoClass() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.IOS);
            assertFalse(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
            spinner.setEditable(true);
            assertTrue(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
        });
    }

    @TestFx
    public void disabledAtABound() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 10);
            layOut(spinner, MobileOs.IOS);
            var decrement = spinner.lookup(".decrement-arrow-button");
            var increment = spinner.lookup(".increment-arrow-button");
            assertTrue(increment.isDisabled());
            assertFalse(decrement.isDisabled());
            assertEquals(0.3, increment.lookup(".increment-arrow").getOpacity(), 1E-6, "dimmed glyph");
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

    @TestFx
    public void followsTheRange() throws Exception {
        FxPlatform.runAndWait(() -> {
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

    @TestFx
    public void listBounds() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<String>(FXCollections.observableArrayList("Low", "Mid", "High"));
            layOut(spinner, MobileOs.IOS);
            assertTrue(spinner.lookup(".decrement-arrow-button").isDisabled());
            spinner.increment(2);
            assertEquals("High", spinner.getValue());
            assertTrue(spinner.lookup(".increment-arrow-button").isDisabled());
            assertFalse(spinner.lookup(".decrement-arrow-button").isDisabled());
        });
    }

    @TestFx
    public void iosTapStepsWhenItLifts() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(spinner, MobileOs.IOS);
            var plus = center(spinner.lookup(".increment-arrow-button"));
            var minus = center(spinner.lookup(".decrement-arrow-button"));
            finger(scene, MouseEvent.MOUSE_PRESSED, plus);
            assertEquals(3, spinner.getValue(), "not at the press");
            finger(scene, MouseEvent.MOUSE_RELEASED, plus);
            assertEquals(4, spinner.getValue());
            finger(scene, MouseEvent.MOUSE_PRESSED, minus);
            finger(scene, MouseEvent.MOUSE_RELEASED, minus);
            assertEquals(3, spinner.getValue());
            // lifted off the button, over the value
            var value = center(spinner.getEditor());
            finger(scene, MouseEvent.MOUSE_PRESSED, plus);
            finger(scene, MouseEvent.MOUSE_DRAGGED, value);
            finger(scene, MouseEvent.MOUSE_RELEASED, value);
            assertEquals(3, spinner.getValue(), "no step for a lift off the button");
        });
    }

    // UIStepper as measured: 0.654 s to the first step, five more 0.50 s apart, then every 0.10 s, 14 in 4.0 s
    @TestFx
    public void iosHoldStepsLikeUIStepper() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 1000, 0);
            var scene = layOut(spinner, MobileOs.IOS);
            long[] nanos = clock(spinner);
            var plus = center(spinner.lookup(".increment-arrow-button"));
            finger(scene, MouseEvent.MOUSE_PRESSED, plus);
            assertEquals(List.of(654, 1154, 1654, 2154, 2654, 3154, 3254, 3354, 3454, 3554, 3654, 3754, 3854, 3954),
                    hold(spinner, nanos, 4000));
            finger(scene, MouseEvent.MOUSE_RELEASED, plus);
            assertEquals(14, spinner.getValue(), "no step for the lift after a hold");
            assertEquals(List.of(), hold(spinner, nanos, 5000), "stops with the lift");
        });
    }

    // as SpinnerSkin does: a step at the press, then after the spinner's initial delay with its repeat delay
    @TestFx
    public void androidStepsAtThePressAndRepeats() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 1000, 0);
            var scene = layOut(spinner, MobileOs.ANDROID);
            long[] nanos = clock(spinner);
            int first = (int) spinner.getInitialDelay().toMillis();
            int repeat = (int) spinner.getRepeatDelay().toMillis();
            var plus = center(spinner.lookup(".increment-arrow-button"));
            finger(scene, MouseEvent.MOUSE_PRESSED, plus);
            assertEquals(1, spinner.getValue(), "at the press");
            assertEquals(List.of(first, first + repeat, first + 2 * repeat), hold(spinner, nanos, first + 2 * repeat));
            finger(scene, MouseEvent.MOUSE_RELEASED, plus);
            assertEquals(4, spinner.getValue(), "no step for the lift");
            assertEquals(List.of(), hold(spinner, nanos, first + 4 * repeat), "stops with the lift");
        });
    }

    // the focus would bring up the keyboard of an editable spinner, UIStepper never takes it
    @TestFx
    public void fingerOnAButtonLeavesTheFocus() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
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
                finger(scene, MouseEvent.MOUSE_PRESSED, plus);
                assertSame(other, scene.getFocusOwner(), platform + " at the press");
                finger(scene, MouseEvent.MOUSE_RELEASED, plus);
                assertEquals(4, spinner.getValue(), platform.name());
                assertSame(other, scene.getFocusOwner(), platform + " after the tap");
                // a mouse's click focuses the spinner as SpinnerSkin does, for its keys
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
    @TestFx
    public void androidButtonLooksPressedOnlyWhilePressed() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            var scene = layOut(spinner, MobileOs.ANDROID);
            var plus = (Region) spinner.lookup(".increment-arrow-button");
            var rest = plus.getBackground();
            finger(scene, MouseEvent.MOUSE_PRESSED, center(plus));
            plus.applyCss();
            assertNotEquals(rest, plus.getBackground(), "while pressed");
            // Material's 40 dp state layer around the glyph
            var layer = plus.getBackground().getFills().get(0);
            assertEquals(40, plus.getWidth() - layer.getInsets().getLeft() - layer.getInsets().getRight(), "state layer");
            assertEquals(40, plus.getHeight() - layer.getInsets().getTop() - layer.getInsets().getBottom(), "state layer");
            assertTrue(layer.getRadii().getTopLeftHorizontalRadius() >= 20, "a circle");
            finger(scene, MouseEvent.MOUSE_RELEASED, center(plus));
            plus.applyCss();
            assertTrue(plus.isHover(), "the finger's mouse stays over it");
            assertEquals(rest, plus.getBackground(), "after the lift");
        });
    }

    @TestFx
    public void asksForTheKeysOfItsValues() throws Exception {
        FxPlatform.runAndWait(() -> {
            var asked = new HashMap<Node, MobileTheme.Keys>();
            MobileTheme.setSystemKeyboard(asked::put);
            try {
                var integers = new Spinner<Integer>(0, 10, 3);
                layOut(integers, MobileOs.IOS);
                assertEquals(MobileTheme.Keys.NUMBER, asked.get(integers));
                ((SpinnerValueFactory.IntegerSpinnerValueFactory) integers.getValueFactory()).setMin(-5);
                assertEquals(MobileTheme.Keys.SIGNED_DECIMAL, asked.get(integers), "a minus for a negative min");
                integers.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 5, 1));
                assertEquals(MobileTheme.Keys.NUMBER, asked.get(integers), "the new factory's");

                var decimals = new Spinner<Double>(0, 1, 0.5, 0.1);
                layOut(decimals, MobileOs.ANDROID);
                assertEquals(MobileTheme.Keys.DECIMAL, asked.get(decimals));
                ((SpinnerValueFactory.DoubleSpinnerValueFactory) decimals.getValueFactory()).setMin(-1);
                assertEquals(MobileTheme.Keys.SIGNED_DECIMAL, asked.get(decimals));

                var names = new Spinner<String>(FXCollections.observableArrayList("Low", "Mid", "High"));
                layOut(names, MobileOs.IOS);
                assertTrue(asked.containsKey(names));
                assertNull(asked.get(names), "text for a list's items");
            } finally {
                MobileTheme.setSystemKeyboard(null);
            }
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

    // the skin's clock, which stands still unless the test moves it
    private static long[] clock(Spinner<?> spinner) {
        long[] nanos = {0};
        ((StepperSkin<?>) spinner.getSkin()).nanoTime = () -> nanos[0];
        return nanos;
    }

    /**
     * Plays the pulses of a held button by hand, one every 2 ms of the clock
     *
     * @return [ms] since the clock's start at which the value changed
     */
    private static List<Integer> hold(Spinner<Integer> spinner, long[] nanos, int untilMillis) {
        var steppedAt = new ArrayList<Integer>();
        for (int millis = (int) (nanos[0] / 1_000_000) + 2; millis <= untilMillis; millis += 2) {
            nanos[0] = millis * 1_000_000L;
            int before = spinner.getValue();
            ((StepperSkin<?>) spinner.getSkin()).held();
            if (spinner.getValue() != before) {
                steppedAt.add(millis);
            }
        }
        return steppedAt;
    }

    // a finger, whose mouse events JavaFX synthesizes from the touch
    private static void finger(Scene scene, EventType<MouseEvent> type, Point2D at) {
        SceneHelper.processMouseEvent(scene, new MouseEvent(type, at.getX(), at.getY(), at.getX(), at.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, type != MouseEvent.MOUSE_RELEASED, false, false, true, false, false, null));
    }

    private static Point2D center(Node node) {
        var bounds = node.localToScene(node.getBoundsInLocal());
        return new Point2D(bounds.getCenterX(), bounds.getCenterY());
    }

}

package us.hebi.graalvm.mobile.controls;

import com.sun.javafx.scene.SceneHelper;
import javafx.scene.Scene;
import javafx.collections.FXCollections;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Spinners have both buttons at the end, disabled at a bound and taken by the minimum target: iOS's are
 * steppers, Android's keep the outlined field
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class StepperSkinTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void bothPlatforms() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var spinner = new Spinner<Integer>(0, 10, 3);
                layOut(spinner, platform);
                assertInstanceOf(StepperSkin.class, spinner.getSkin(), platform.name());
            }
        });
    }

    @Test
    public void androidButtonsInsideTheField() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.ANDROID);
            var decrement = (Region) spinner.lookup(".decrement-arrow-button");
            var increment = (Region) spinner.lookup(".increment-arrow-button");
            assertEquals(48, spinner.getHeight(), "the field's height as with stacked arrows");
            assertEquals(48, decrement.getWidth());
            assertEquals(decrement.getLayoutX() + 48, increment.getLayoutX(), "side by side");
            assertEquals(spinner.getWidth() - spinner.snappedRightInset(), increment.getLayoutX() + 48, "at the end");
            assertEquals(decrement.getLayoutY(), increment.getLayoutY());
            assertEquals(spinner.getHeight() - spinner.snappedTopInset() - spinner.snappedBottomInset(), increment.getHeight(), "as tall as the field's inside");
            spinner.getValueFactory().setValue(10);
            assertTrue(increment.isDisabled(), "at the bound");
        });
    }

    // the buttons are smaller than a finger's target, which reaches over their top and bottom edges
    @Test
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

    @Test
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

    @Test
    public void editablePseudoClass() throws Exception {
        FxPlatform.runAndWait(() -> {
            var spinner = new Spinner<Integer>(0, 10, 3);
            layOut(spinner, MobileOs.IOS);
            assertFalse(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
            spinner.setEditable(true);
            assertTrue(spinner.getPseudoClassStates().stream().anyMatch(state -> state.getPseudoClassName().equals("editable")));
        });
    }

    @Test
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

    @Test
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

    @Test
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

    private static Scene layOut(Spinner<?> spinner, MobileOs platform) {
        var root = new StackPane(spinner);
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.applyCss();
        root.layout();
        return scene;
    }

}

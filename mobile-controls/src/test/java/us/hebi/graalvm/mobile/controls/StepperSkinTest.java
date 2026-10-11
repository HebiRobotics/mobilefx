package us.hebi.graalvm.mobile.controls;

import javafx.scene.Scene;
import javafx.scene.control.Spinner;
import javafx.scene.control.skin.SpinnerSkin;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * iOS's spinners are steppers with both buttons at the end, Android's keep Spinner's skin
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
    public void onlyIos() throws Exception {
        FxPlatform.runAndWait(() -> {
            var ios = new Spinner<Integer>(0, 10, 3);
            layOut(ios, MobileOs.IOS);
            assertInstanceOf(StepperSkin.class, ios.getSkin());
            var android = new Spinner<Integer>(0, 10, 3);
            layOut(android, MobileOs.ANDROID);
            assertEquals(SpinnerSkin.class, android.getSkin().getClass());
        });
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

    private static void layOut(Spinner<?> spinner, MobileOs platform) {
        var root = new StackPane(spinner);
        var scene = new Scene(root, 300, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.applyCss();
        root.layout();
    }

}

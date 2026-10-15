package us.hebi.graalvm.mobile.controls;

import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContentDisplay;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The touch target of the platform around the chip, the check only on a selected Android chip, the
 * close of an input chip as a target of its own, an assist chip without a selection
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class ChipTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void targetAndCheck() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var chip = new FilterChip("Arms");
                var root = new StackPane(chip);
                var scene = new Scene(root, 393, 200);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                assertEquals(platform == MobileOs.IOS ? 44 : 48, chip.getHeight(), platform.name());
                assertEquals(ContentDisplay.TEXT_ONLY, chip.getContentDisplay(), platform.name());
                chip.setSelected(true);
                root.applyCss();
                assertEquals(platform == MobileOs.IOS ? ContentDisplay.TEXT_ONLY : ContentDisplay.LEFT, chip.getContentDisplay(), platform.name());
            });
        }
    }

    @Test
    public void inputChipClosesOnItsOwn() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var closes = new AtomicInteger();
                var actions = new AtomicInteger();
                var chip = new InputChip("Arm", closes::incrementAndGet);
                chip.setOnAction(event -> actions.incrementAndGet());
                layOut(chip, platform);
                double target = platform == MobileOs.IOS ? 44 : 48;
                assertEquals(target, chip.getHeight(), platform.name());
                var close = (Region) chip.lookup(".close");
                assertEquals(34, close.getWidth(), platform.name());
                assertEquals(target, close.getHeight(), platform.name());
                assertEquals(chip.getWidth(), close.getBoundsInParent().getMaxX(), 1, "at the chip's end");

                tap(close, close.getWidth() / 2);
                assertEquals(1, closes.get(), platform.name());
                assertEquals(0, actions.get(), "not the chip's action");
                assertFalse(chip.isArmed());
                tap(chip, 8);
                assertEquals(1, actions.get(), platform.name());
                assertEquals(1, closes.get());

                assertEquals(AccessibleRole.BUTTON, close.queryAccessibleAttribute(AccessibleAttribute.ROLE));
                assertEquals("Remove Arm", close.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                close.executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(2, closes.get());
                assertEquals(1, actions.get(), "not the chip's action");
            });
        }
    }

    @Test
    public void assistChipHasNoSelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var actions = new AtomicInteger();
                var chip = new AssistChip(Icons.ADD, "Add module", actions::incrementAndGet);
                layOut(chip, platform);
                assertEquals(platform == MobileOs.IOS ? 44 : 48, chip.getHeight(), platform.name());
                assertEquals(ContentDisplay.LEFT, chip.getContentDisplay(), "the icon before the text");
                tap(chip, chip.getWidth() / 2);
                tap(chip, chip.getWidth() / 2);
                assertEquals(2, actions.get(), platform.name());
                assertFalse(chip.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")), "a tap does not select it");
            });
        }
    }

    private static void layOut(Node chip, MobileOs platform) {
        var root = new StackPane(chip);
        var scene = new Scene(root, 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    private static void tap(Node node, double x) {
        node.fireEvent(mouse(node, MouseEvent.MOUSE_PRESSED, x));
        node.fireEvent(mouse(node, MouseEvent.MOUSE_RELEASED, x));
    }

    // at x in the node, vertically in its middle, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type, double x) {
        var scene = node.localToScene(x, node.getLayoutBounds().getHeight() / 2);
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ContentDisplay;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The touch target of the platform around the chip, the check only on a selected Android chip, the
 * close of an input chip as a target of its own, an assist chip without a selection
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class FilterChipTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void targetAndCheck() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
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

    @FxTest
    public void inputChipClosesOnItsOwn() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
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
                assertEquals(0, inChip(close, chip).getMinY(), platform.name());
                assertEquals(chip.getWidth(), inChip(close, chip).getMaxX(), 1, "at the chip's end");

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

    // the close has no height of its own, so an input chip grows with its text like the others
    @FxTest
    public void inputChipGrowsLikeTheOthers() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var input = new InputChip("Arm", () -> {
                });
                var filter = new FilterChip("Arm");
                var root = new StackPane(new VBox(input, filter));
                var scene = new Scene(root, 393, 400);
                scene.setUserAgentStylesheet(FontScaleSheet.of(platform, 2));
                root.applyCss();
                root.layout();
                double target = platform == MobileOs.IOS ? 44 : 48;
                assertTrue(filter.getHeight() > target, platform + " filter " + filter.getHeight());
                assertEquals(filter.getHeight(), input.getHeight(), platform.name());
                var close = (Region) input.lookup(".close");
                assertEquals(0, inChip(close, input).getMinY(), platform.name());
                assertEquals(input.getHeight(), close.getHeight(), platform.name());
                double x = input.getWidth() - close.getWidth() / 2;
                for (double y : new double[]{1, input.getHeight() - 1}) {
                    var point = input.localToScene(x, y);
                    assertTrue(close.contains(close.sceneToLocal(point)), platform + " a tap at y " + y + " is on the close");
                }

                FxTester.layoutPulse(scene);
                assertFalse(input.isNeedsLayout(), platform + " after a pulse");
            });
        }
    }

    @FxTest
    public void assistChipHasNoSelection() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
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

    @FxTest
    public void elevatedOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                var filter = new FilterChip("Arms");
                var assist = new AssistChip(Icons.ADD, "Add", () -> {
                });
                for (Node chip : new Node[]{filter, assist}) {
                    chip.getStyleClass().add("elevated");
                    layOut(chip, platform);
                    if (platform == MobileOs.ANDROID) {
                        assertInstanceOf(DropShadow.class, chip.getEffect(), chip.getClass().getSimpleName());
                        assertTrue(chip.isCache(), chip.getClass().getSimpleName());
                    } else {
                        assertNull(chip.getEffect(), "iOS ignores it");
                    }
                }
                filter.setSelected(true);
                filter.getParent().applyCss();
                assertEquals(platform == MobileOs.ANDROID, filter.getEffect() != null, "selected " + platform);
                filter.getStyleClass().remove("elevated");
                filter.getParent().applyCss();
                assertNull(filter.getEffect(), platform.name());
                assertFalse(filter.isCache(), platform.name());

                var cached = new FilterChip("Cached");
                cached.setCache(true);
                cached.getStyleClass().add("elevated");
                layOut(cached, platform);
                cached.getStyleClass().remove("elevated");
                cached.getParent().applyCss();
                assertTrue(cached.isCache(), "cached by the app " + platform);
            });
        }
    }

    @FxTest
    public void inputChipIgnoresElevated() throws Exception {
        FxTester.runAndWait(() -> {
            var plain = new InputChip("Arm", () -> {
            });
            var elevated = new InputChip("Arm", () -> {
            });
            elevated.getStyleClass().add("elevated");
            layOut(plain, MobileOs.ANDROID);
            layOut(elevated, MobileOs.ANDROID);
            assertNull(elevated.getEffect());
            assertEquals(plain.getBackground(), elevated.getBackground(), "outlined as without it");
            assertEquals(plain.getBorder(), elevated.getBorder(), "outlined as without it");
        });
    }

    // Compose's FilterChip(selected, onClick): bound to the model, a tap is a request
    @FxTest
    public void boundTapFiresOnly() throws Exception {
        FxTester.runAndWait(() -> {
            var chip = new FilterChip("Arms");
            layOut(chip, MobileOs.ANDROID);
            var model = new SimpleBooleanProperty(false);
            chip.selectedProperty().bind(model);
            var actions = new AtomicInteger();
            chip.setOnAction(event -> actions.incrementAndGet());
            tap(chip, 10);
            assertEquals(1, actions.get());
            assertFalse(chip.isSelected());
            chip.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(2, actions.get(), "the reader's tap too");
            assertFalse(chip.isSelected());
        });
    }

    private static void layOut(Node chip, MobileOs platform) {
        var root = new StackPane(chip);
        var scene = new Scene(root, 393, 200);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        root.applyCss();
        root.layout();
    }

    private static Bounds inChip(Node close, Node chip) {
        return chip.sceneToLocal(close.localToScene(close.getLayoutBounds()));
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

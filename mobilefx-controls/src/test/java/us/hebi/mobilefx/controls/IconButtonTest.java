package us.hebi.mobilefx.controls;

import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.NodeOrientation;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * IconButton: a badge at the top trailing corner of the icon like BadgedBox in Compose, either a dot for "" or a count
 * in a capsule, also from right to left and for screen readers. Also the toggle state and the variants with a
 * container.
 *
 * @author Florian Enner
 * @since 15 Oct 2026
 */
public class IconButtonTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void badge() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform.isIos();
                var button = new IconButton(Icons.REFRESH, () -> {
                });
                var root = new StackPane(button);
                new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                layOut(root);
                assertNull(button.lookup(".badge-count"), platform.toString());
                String name = Icons.REFRESH.getText();
                assertEquals(name, button.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                button.setBadge("3");
                layOut(root);
                var count = (Label) button.lookup(".badge-count");
                assertEquals("3", count.getText());
                assertNull(button.lookup(".badge-dot"));
                var icon = Nodes.getSceneBounds(button.lookup(".icon"));
                var bounds = Nodes.getSceneBounds(count);
                double height = ios ? 18.33 : 16;
                // the minimum height, because the System font on the desktop has taller lines than SF at 12 px
                assertEquals(height, count.getMinHeight(), platform + " capsule");
                assertEquals(height, bounds.getWidth(), 0.01, platform + " a circle for one digit");
                assertEquals(icon.getMaxX() - (ios ? 9 : 12), bounds.getMinX(), 0.01, platform.toString());
                assertEquals(icon.getMinY() + (ios ? 9 : 14), bounds.getMaxY(), 0.01, platform.toString());
                assertEquals(name + ", 3", button.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                button.setIcon(Icons.SEARCH);
                layOut(root);
                assertSame(count, button.lookup(".badge-count"), "kept with a new icon");
                assertEquals(1, button.getChildren().stream().filter(node -> node.getStyleClass().contains("icon")).count());

                button.setBadge("");
                layOut(root);
                assertNull(button.lookup(".badge-count"));
                var dot = Nodes.getSceneBounds(button.lookup(".badge-dot"));
                icon = Nodes.getSceneBounds(button.lookup(".icon"));
                double size = ios ? 18.33 : 6;
                assertEquals(size, dot.getWidth(), 0.01, platform + " dot");
                assertEquals(size, dot.getHeight(), 0.01);
                assertEquals(icon.getMaxX() - (ios ? 9 : 6), dot.getMinX(), 0.01, platform.toString());
                assertEquals(icon.getMinY() + (ios ? 9 : 6), dot.getMaxY(), 0.01, platform.toString());
                String dotWords = MobileTheme.getPlatform().isIos() ? "new items" : "New notification";
                assertEquals(Icons.SEARCH.getText() + ", " + dotWords, button.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                button.setAccessibleText("Updates");
                assertEquals("Updates, " + dotWords, button.queryAccessibleAttribute(AccessibleAttribute.TEXT));

                button.setBadge(null);
                layOut(root);
                assertNull(button.lookup(".badge-dot"));
                assertEquals("Updates", button.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            }
        });
    }

    // Android puts the leading edge of the badge 12 dp from the trailing side of the icon, which is the left side here
    @FxTest
    public void badgeMirrorsUnderRtl() {
        FxTestToolkit.runAndWait(() -> {
            var button = new IconButton(Icons.REFRESH, () -> {
            });
            button.setBadge("3");
            var root = new StackPane(button);
            new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            layOut(root);
            var icon = Nodes.getSceneBounds(button.lookup(".icon"));
            var count = Nodes.getSceneBounds(button.lookup(".badge-count"));
            assertEquals(icon.getMinX() + 12, count.getMaxX(), 0.01);
            assertEquals(icon.getMinY() + 14, count.getMaxY(), 0.01);
        });
    }

    // at once rather than at the first tap
    @FxTest
    public void nullActionThrows() {
        FxTestToolkit.runAndWait(() -> {
            assertThrows(NullPointerException.class, () -> new IconButton(Icons.CHECK, (Runnable) null));
            assertThrows(NullPointerException.class, () -> new IconButton(Icons.CHECK, (Consumer<IconButton>) null));
        });
    }

    // the button for an action that needs its source, e.g. to show a sheet from it
    @FxTest
    public void actionGetsTheButton() {
        FxTestToolkit.runAndWait(() -> {
            var sources = new ArrayList<IconButton>();
            var button = new IconButton(Icons.MORE, sources::add);
            var root = new StackPane(button);
            new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            layOut(root);
            FakeTouch.tap(button);
            button.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(List.of(button, button), sources);
        });
    }

    // Compose's IconToggleButton: a tap flips selected before the action, a plain icon button stays as it is
    @FxTest
    public void toggle() {
        FxTestToolkit.runAndWait(() -> {
            var actions = new AtomicInteger();
            var toggle = new IconButton(Icons.CHECK, actions::incrementAndGet);
            toggle.setToggleable(true);
            var plain = new IconButton(Icons.CHECK, actions::incrementAndGet);
            var root = new StackPane(new HBox(toggle, plain));
            new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            layOut(root);
            assertEquals(false, toggle.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            assertEquals(AccessibleRole.BUTTON, toggle.queryAccessibleAttribute(AccessibleAttribute.ROLE));

            var seen = new ArrayList<Boolean>();
            toggle.setOnAction(event -> seen.add(toggle.isSelected()));
            FakeTouch.tap(toggle);
            assertTrue(toggle.isSelected());
            assertEquals(List.of(true), seen, "selected before the action");
            assertTrue(toggle.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));
            assertEquals(true, toggle.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
            toggle.executeAccessibleAction(AccessibleAction.FIRE);
            assertFalse(toggle.isSelected(), "the reader's tap too");
            assertFalse(toggle.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")));

            FakeTouch.tap(plain);
            assertEquals(1, actions.get());
            assertFalse(plain.isSelected());
            assertNull(plain.queryAccessibleAttribute(AccessibleAttribute.SELECTED), "no state of its own");
        });
    }

    // Compose's IconToggleButton(checked, onCheckedChange): bound to the model, a tap is a request
    @FxTest
    public void boundToggleFiresOnly() {
        FxTestToolkit.runAndWait(() -> {
            var actions = new AtomicInteger();
            var toggle = new IconButton(Icons.CHECK, actions::incrementAndGet);
            toggle.setToggleable(true);
            var root = new StackPane(toggle);
            new Scene(root, 200, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
            layOut(root);
            var model = new SimpleBooleanProperty(false);
            toggle.selectedProperty().bind(model);
            FakeTouch.tap(toggle);
            assertEquals(1, actions.get());
            assertFalse(toggle.isSelected());
            toggle.executeAccessibleAction(AccessibleAction.FIRE);
            assertEquals(2, actions.get(), "the reader's tap too");
            assertFalse(toggle.isSelected());
            model.set(true);
            assertEquals(true, toggle.queryAccessibleAttribute(AccessibleAttribute.SELECTED));
        });
    }

    // as ButtonBase.fire: a toggle flips, then the action runs
    @FxTest
    public void fireAsATap() {
        FxTestToolkit.runAndWait(() -> {
            var runs = new AtomicInteger();
            var button = new IconButton(Icons.CHECK, runs::incrementAndGet);
            button.setToggleable(true);
            button.fire();
            assertTrue(button.isSelected());
            assertEquals(1, runs.get());
        });
    }

    // a selected button and the variants have a round container inside the touch target, 40 dp on Android and 34 pt on
    // iOS
    @FxTest
    public void containers() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                double inset = platform.isIos() ? 5 : 4;
                var selected = new IconButton(Icons.CHECK, () -> {
                });
                selected.setSelected(true);
                var buttons = new ArrayList<IconButton>(List.of(selected));
                for (String variant : new String[]{"filled", "tonal", "outlined"}) {
                    var button = new IconButton(Icons.CHECK, () -> {
                    });
                    button.setToggleable(true);
                    button.getStyleClass().add(variant);
                    buttons.add(button);
                }
                var root = new StackPane(new HBox(buttons.toArray(Node[]::new)));
                new Scene(root, 300, 200).setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                for (boolean on : new boolean[]{false, true}) {
                    buttons.subList(1, buttons.size()).forEach(button -> button.setSelected(on));
                    layOut(root);
                    for (IconButton button : buttons) {
                        String what = platform + " " + button.getStyleClass() + " " + on;
                        assertEquals(inset, button.getBackground().getFills().getFirst().getInsets().getTop(), what);
                        assertEquals(24, button.lookup(".icon").getLayoutBounds().getWidth(), what);
                    }
                    var outlined = buttons.getLast();
                    if (on) {
                        assertEquals(Color.TRANSPARENT, outlined.getBorder().getStrokes().getFirst().getTopStroke(),
                                platform + " selected without the outline");
                    } else {
                        var stroke = outlined.getBorder().getStrokes().getFirst();
                        assertEquals(1, stroke.getWidths().getTop(), platform.toString());
                        assertEquals(inset, stroke.getInsets().getTop(), platform.toString());
                    }
                }
            }
        });
    }


    static void layOut(StackPane root) {
        root.applyCss();
        root.layout();
    }

}

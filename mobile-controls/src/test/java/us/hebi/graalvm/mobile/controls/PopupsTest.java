package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.stage.PopupWindow;
import javafx.stage.Screen;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The stock popups as an installed theme shows them: a ChoiceBox's menu below the box or above it,
 * no CSS warnings inside the popups, no keyboard for a DatePicker's calendar, and the open motion
 * only while the scene wants motion
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class PopupsTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF);
        });
    }

    @AfterEach
    public void hidePopups() {
        FxPlatform.runAndWait(() -> List.copyOf(Window.getWindows()).stream()
                .filter(window -> window instanceof PopupWindow)
                .forEach(Window::hide));
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.appearanceProperty().set(MobileTheme.Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void choiceBoxDropsBelowTheBox() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var choice = choiceBox();
            FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
            FxPlatform.showScene(() -> new Scene(new VBox(choice)), 393, 600);
            FxPlatform.waitForEvents();
            assertInstanceOf(DropDownChoiceBoxSkin.class, FxPlatform.runAndWait(choice::getSkin), platform.name());
            FxPlatform.runAndWait(choice::show);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var box = choice.localToScreen(choice.getLayoutBounds());
                var menu = menuBounds(choice);
                assertEquals(box.getMaxY(), menu.getMinY(), 1, platform.name() + " below the box");
                assertEquals(box.getMinX(), menu.getMinX(), 1, platform.name() + " at its left edge");
            });
            hidePopups();
        }
    }

    @Test
    public void choiceBoxOpensAboveWithoutRoomBelow() throws Exception {
        var choice = choiceBox();
        var spacer = FxPlatform.runAndWait(Region::new);
        FxPlatform.runAndWait(() -> spacer.setMinHeight(500));
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(spacer, choice)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var window = scene.getWindow();
            window.setY(Screen.getPrimary().getVisualBounds().getMaxY() - window.getHeight());
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(choice::show);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var box = choice.localToScreen(choice.getLayoutBounds());
            assertEquals(box.getMinY(), menuBounds(choice).getMaxY(), 1);
        });
        hidePopups();
    }

    @Test
    public void noCssWarningsInsidePopups() throws Exception {
        var warnings = new ArrayList<String>();
        var handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        var logger = Logger.getLogger("javafx.css");
        logger.addHandler(handler);
        try {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var appearance : new MobileTheme.Appearance[]{MobileTheme.Appearance.LIGHT, MobileTheme.Appearance.DARK}) {
                    FxPlatform.runAndWait(() -> {
                        MobileTheme.setPlatform(platform);
                        MobileTheme.appearanceProperty().set(appearance);
                    });
                    var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
                    var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
                    var choice = choiceBox();
                    var menuButton = FxPlatform.runAndWait(() -> new MenuButton("Menu", null, new MenuItem("One")));
                    FxPlatform.runAndWait(() -> combo.getItems().addAll("One", "Two"));
                    FxPlatform.showScene(() -> new Scene(new VBox(combo, date, choice, menuButton)), 393, 600);
                    FxPlatform.waitForEvents();
                    for (Runnable show : new Runnable[]{combo::show, date::show, choice::show, menuButton::show}) {
                        FxPlatform.runAndWait(show);
                        FxPlatform.waitForEvents();
                        hidePopups();
                    }
                }
            }
        } finally {
            logger.removeHandler(handler);
        }
        assertEquals(List.of(), warnings);
    }

    @Test
    public void datePickerOpensWithoutTheKeyboard() throws Exception {
        var date = FxPlatform.runAndWait(() -> new DatePicker(LocalDate.of(2026, 10, 12)));
        var other = FxPlatform.runAndWait(() -> new Button("Other"));
        var scene = FxPlatform.showScene(() -> new Scene(new VBox(other, date)), 393, 600);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            other.requestFocus();
            var arrow = date.lookup(".arrow-button");
            arrow.fireEvent(tap(MouseEvent.MOUSE_PRESSED, arrow));
            arrow.fireEvent(tap(MouseEvent.MOUSE_RELEASED, arrow));
        });
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            assertTrue(date.isShowing());
            assertFalse(date.getEditor().isFocused(), "the editor, which would raise the keyboard");
            assertSame(other, scene.getFocusOwner());
        });
        hidePopups();
    }

    @Test
    public void opensWithMotionUnlessReduced() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var combo = FxPlatform.runAndWait(() -> new ComboBox<String>());
            var target = FxPlatform.runAndWait(Region::new);
            var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One")));
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                combo.getItems().addAll("One", "Two");
            });
            FxPlatform.showScene(() -> new Scene(new VBox(combo, target)), 393, 600);
            FxPlatform.waitForEvents();
            // UIMenu grows from 0.6, Material's menu expands from half its height
            double fromX = platform == MobileOs.IOS ? 0.6 : 1;
            double fromY = platform == MobileOs.IOS ? 0.6 : 0.5;
            assertOpensWithMotion(platform + " ComboBox", combo::show, combo::hide, fromX, fromY);
            assertOpensWithMotion(platform + " ContextMenu", () -> menu.show(target, 0, 0), menu::hide, fromX, fromY);

            FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                combo.show();
                var popupRoot = showingPopup().getScene().getRoot();
                assertNull(scale(popupRoot), platform + " reduced motion");
                assertEquals(1, popupRoot.getOpacity(), 1E-6, platform + " reduced motion");
                combo.hide();
            });
        }
    }

    @Test
    public void growsFromOneEdgeOfATallControl() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var target = FxPlatform.runAndWait(Region::new);
            var menu = FxPlatform.runAndWait(() -> new ContextMenu(new MenuItem("One"), new MenuItem("Two"), new MenuItem("Three")));
            FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(MobileTheme.Animations.ON);
                target.setMinHeight(400);
            });
            FxPlatform.showScene(() -> new Scene(new VBox(target)), 393, 600);
            FxPlatform.waitForEvents();
            // the control's middle a little below the middle of the menu, where the scale of the old placement flipped the edge
            double height = FxPlatform.runAndWait(() -> {
                menu.show(target, 0, 0);
                double measured = menu.getScene().getRoot().getLayoutBounds().getHeight();
                menu.hide();
                return measured;
            });
            var pivots = new ArrayList<Double>();
            var root = FxPlatform.runAndWait(() -> {
                var middle = target.localToScreen(target.getLayoutBounds().getCenterX(), target.getLayoutBounds().getCenterY());
                menu.show(target, middle.getX(), middle.getY() - 0.6 * height);
                var popupRoot = menu.getScene().getRoot();
                var scale = scale(popupRoot);
                assertNotNull(scale, platform.name());
                pivots.add(scale.getPivotY());
                scale.pivotYProperty().addListener((obs, old, value) -> pivots.add(value.doubleValue()));
                return popupRoot;
            });
            FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
            assertEquals(List.of(height), pivots, platform.name() + " from the bottom edge in every pulse");
            hidePopups();
        }
        FxPlatform.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    // the root of the popup starts scaled and transparent and ends without the scale
    private static void assertOpensWithMotion(String what, Runnable show, Runnable hide, double scaleX, double scaleY) throws Exception {
        var root = FxPlatform.runAndWait(() -> {
            show.run();
            var popupRoot = showingPopup().getScene().getRoot();
            var scale = scale(popupRoot);
            assertNotNull(scale, what);
            assertEquals(scaleX, scale.getX(), 1E-6, what);
            assertEquals(scaleY, scale.getY(), 1E-6, what);
            assertEquals(0, popupRoot.getOpacity(), 1E-6, what);
            return popupRoot;
        });
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> scale(root) == null));
        FxPlatform.runAndWait(() -> {
            assertEquals(1, root.getOpacity(), 1E-6, what);
            hide.run();
        });
    }

    private static ChoiceBox<String> choiceBox() {
        return FxPlatform.runAndWait(() -> {
            var choice = new ChoiceBox<String>();
            choice.getItems().addAll("One", "Two", "Three", "Four");
            choice.getSelectionModel().select(1);
            return choice;
        });
    }

    // the menu itself on the screen, without the shadow around it
    private static Bounds menuBounds(ChoiceBox<?> choice) {
        for (Window window : Window.getWindows()) {
            if (window instanceof ContextMenu menu && menu.getOwnerNode() == choice) {
                Node content = menu.getSkin().getNode();
                return content.localToScreen(content.getLayoutBounds());
            }
        }
        throw new AssertionError("no menu showing");
    }

    private static PopupWindow showingPopup() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof PopupWindow && window.isShowing())
                .map(window -> (PopupWindow) window)
                .findFirst()
                .orElseThrow();
    }

    private static Scale scale(Node root) {
        return root.getTransforms().stream()
                .filter(transform -> transform instanceof Scale)
                .map(transform -> (Scale) transform)
                .findFirst()
                .orElse(null);
    }

    private static MouseEvent tap(EventType<MouseEvent> type, Node node) {
        var scene = node.localToScene(node.getLayoutBounds().getCenterX(), node.getLayoutBounds().getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

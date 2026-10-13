package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A long press shows a node's tooltip on Android, centred above it in Material 3's small text, the
 * button under the finger does not fire, and the tooltip goes 1.5 s after the release, on the next
 * press, on Escape or back, which then keep the page. A tap fires as before, iOS shows no tooltip on a press.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class TooltipPressTest {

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
            MobileTheme.animationsProperty().set(MobileTheme.Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void longPressShowsItOnAndroid() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        show(MobileOs.ANDROID, button);
        long pressed = System.nanoTime();
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> button.getTooltip().isShowing()));
        assertTrue(System.nanoTime() - pressed >= TimeUnit.MILLISECONDS.toNanos(400), "after the long press");
        FxPlatform.runAndWait(() -> {
            var tooltip = button.getTooltip();
            var bounds = button.localToScreen(button.getLayoutBounds());
            assertEquals(bounds.getCenterX(), tooltip.getX() + tooltip.getWidth() / 2, 1, "centred");
            assertEquals(bounds.getMinY() - 4, tooltip.getY() + tooltip.getHeight(), 1, "above");
            assertEquals(12, tooltip.getFont().getSize(), "Body Small");
            assertFalse(button.isArmed());
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
            assertEquals(0, fired.get(), "the long press does not fire");
            assertTrue(tooltip.isShowing(), "until a while after the release");
        });
        long released = System.nanoTime();
        FxPlatform.waitFor(3, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !button.getTooltip().isShowing()));
        // 1.5 s, loosely, a busy machine runs late
        double millis = (System.nanoTime() - released) / 1e6;
        assertTrue(millis > 1200 && millis < 2500, millis + " ms");
    }

    @Test
    public void nextPressOrEscapeHides() throws Exception {
        var button = button(new AtomicInteger());
        var other = FxPlatform.runAndWait(() -> new Label("elsewhere"));
        show(MobileOs.ANDROID, button, other);
        longPress(button);
        FxPlatform.runAndWait(() -> {
            other.fireEvent(mouse(other, MouseEvent.MOUSE_PRESSED));
            assertFalse(button.getTooltip().isShowing(), "a press elsewhere");
            other.fireEvent(mouse(other, MouseEvent.MOUSE_RELEASED));
        });
        longPress(button);
        FxPlatform.runAndWait(() -> {
            button.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            button.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertFalse(button.getTooltip().isShowing(), "Escape");
        });
    }

    @Test
    public void backHidesItBeforeThePage() throws Exception {
        var button = button(new AtomicInteger());
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var shell = FxPlatform.runAndWait(Shell::new);
        var detail = FxPlatform.runAndWait(() -> page(new VBox(button)));
        FxPlatform.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            return new Scene(new MobileRoot(shell));
        }, 393, 700);
        FxPlatform.runAndWait(() -> shell.push(detail));
        FxPlatform.waitForEvents();
        for (boolean escape : new boolean[]{false, true}) {
            String what = escape ? "Escape" : "back";
            longPress(button);
            FxPlatform.runAndWait(() -> {
                if (escape) {
                    var scene = shell.getScene();
                    Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
                } else {
                    assertTrue(shell.back());
                }
                assertFalse(button.getTooltip().isShowing(), what);
                assertSame(detail, shell.getCurrentPage(), what + " keeps the page");
            });
        }
        // the sampler's back without a shell
        longPress(button);
        FxPlatform.runAndWait(() -> {
            var window = shell.getScene().getWindow();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(button.getTooltip().isShowing());
            assertFalse(MobileTheme.hidePopup(window), "nothing left");
            assertTrue(shell.back());
            assertNotSame(detail, shell.getCurrentPage(), "then pops");
        });
    }

    @Test
    public void tapFires() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        show(MobileOs.ANDROID, button);
        FxPlatform.runAndWait(() -> {
            button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED));
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
        });
        Thread.sleep(700);
        FxPlatform.runAndWait(() -> {
            assertEquals(1, fired.get());
            assertFalse(button.getTooltip().isShowing());
        });
    }

    @Test
    public void noneOnIos() throws Exception {
        var button = button(new AtomicInteger());
        show(MobileOs.IOS, button);
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        Thread.sleep(700);
        FxPlatform.runAndWait(() -> {
            assertFalse(button.getTooltip().isShowing());
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
        });
    }

    // shown and released, so it stays for 1.5 s
    private static void longPress(Button button) throws Exception {
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> button.getTooltip().isShowing()));
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED)));
    }

    private static Button button(AtomicInteger fired) {
        return FxPlatform.runAndWait(() -> {
            var button = new Button("Help");
            button.setTooltip(new Tooltip("A tooltip"));
            button.setOnAction(event -> fired.incrementAndGet());
            return button;
        });
    }

    private static void show(MobileOs platform, Node... nodes) throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
        var root = FxPlatform.runAndWait(() -> {
            var box = new VBox(nodes);
            box.setStyle("-fx-padding: 100 0 0 0;");
            return box;
        });
        FxPlatform.showScene(() -> new Scene(root), 393, 300);
        FxPlatform.waitForEvents();
    }

    private static Page page(Node content) {
        return new Page("Page") {
            @Override
            public Node getContent() {
                return content;
            }
        };
    }

    // in the middle of the node, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

}

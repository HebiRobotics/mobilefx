package us.hebi.graalvm.mobile.controls;

import javafx.application.Application;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.PopupWindow;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.MobileRoot.Layer;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A long press shows a node's tooltip on Android, centred above it in Material 3's small text, the
 * button under the finger does not fire, and the tooltip goes 1.5 s after the release, on the next
 * press, on Escape or back, which then keep the page. A tap fires as before, iOS shows no tooltip on a press.
 * Under a {@link MobileRoot} it is a label on the root's tooltip layer with the window's size and place and
 * no window, which lays out and restyles nothing of the page.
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

    // plan B.57 section 2 for the tooltip: a layer entry under a root, the stock window without one
    @Test
    public void rootShowsItOnItsTooltipLayer() throws Exception {
        var plain = button(new AtomicInteger());
        show(MobileOs.ANDROID, plain);
        FxPlatform.runAndWait(() -> plain.fireEvent(mouse(plain, MouseEvent.MOUSE_PRESSED)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> isShown(plain)));
        var window = FxPlatform.runAndWait(() -> {
            var tooltip = plain.getTooltip();
            assertTrue(tooltip.isShowing(), "the stock window without a root");
            var corner = plain.localToScreen(0, 0);
            var bounds = new BoundingBox(tooltip.getX() - corner.getX(), tooltip.getY() - corner.getY(),
                    tooltip.getWidth(), tooltip.getHeight());
            plain.fireEvent(mouse(plain, MouseEvent.MOUSE_RELEASED));
            tooltip.hide();
            return bounds;
        });

        var fired = new AtomicInteger();
        var button = button(fired);
        var other = FxPlatform.runAndWait(() -> new Label("elsewhere"));
        var events = new ArrayList<String>();
        var page = page(MobileOs.ANDROID, 100, button, other);
        int layoutsBefore = page.content.layouts;
        int styledBefore = page.counted.styled;
        FxPlatform.runAndWait(() -> {
            var tooltip = button.getTooltip();
            tooltip.setOnShowing(event -> events.add("showing"));
            tooltip.setOnShown(event -> events.add("shown"));
            tooltip.setOnHiding(event -> events.add("hiding"));
            tooltip.setOnHidden(event -> events.add("hidden"));
            // a positive control: both count
            page.content.requestLayout();
            page.counted.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true);
        });
        FxPlatform.waitForEvents();
        assertTrue(page.content.layouts > layoutsBefore && page.counted.styled > styledBefore, "the counters count");
        int layouts = page.content.layouts;
        int styled = page.counted.styled;
        int rootLayouts = page.root.layouts;

        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> isShown(button)));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var tooltip = button.getTooltip();
            assertFalse(tooltip.isShowing(), "no window under a root");
            assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), "no window under a root");
            assertEquals(List.of("showing", "shown"), events);
            var shown = inScene(button);
            assertTrue(shown.isShowing());
            assertSame(page.root.getLayer(Layer.TOOLTIP), shown.getParent());
            assertTrue(page.root.getLayer(Layer.TOOLTIP).isMouseTransparent(), "takes no touch");
            var label = shown.getLabel();
            assertEquals("A tooltip", label.getText());
            assertEquals(List.of("tooltip"), label.getStyleClass());
            assertEquals(AccessibleRole.TOOLTIP, label.getAccessibleRole());
            assertEquals(12, label.getFont().getSize(), "Body Small");
            var bounds = fromButton(button);
            assertEquals(window.getWidth(), bounds.getWidth(), 0.1, "as wide as its window");
            assertEquals(window.getHeight(), bounds.getHeight(), 0.1, "as high as its window");
            assertEquals(window.getMinX(), bounds.getMinX(), 1, "centred as its window");
            assertEquals(window.getMinY(), bounds.getMinY(), 1, "above as its window");
            assertEquals(button.getWidth() / 2, bounds.getCenterX(), 1, "centred");
            assertEquals(-4, bounds.getMaxY(), 1, "above");
            assertFalse(button.isArmed());
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
            assertEquals(0, fired.get(), "the long press does not fire");
            assertNotNull(inScene(button), "until a while after the release");
        });
        long released = System.nanoTime();
        FxPlatform.waitFor(3, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> !isShown(button)));
        // 1.5 s, loosely, a busy machine runs late
        double millis = (System.nanoTime() - released) / 1e6;
        assertTrue(millis > 1200 && millis < 2500, millis + " ms");
        FxPlatform.waitForEvents();
        assertEquals(List.of("showing", "shown", "hiding", "hidden"), events);
        assertEquals(layouts, page.content.layouts, "the page was not laid out");
        assertEquals(styled, page.counted.styled, "the page was not restyled");
        assertEquals(rootLayouts, page.root.layouts, "the root was not laid out");

        // a press elsewhere, Escape and the root's back
        longPress(button);
        FxPlatform.runAndWait(() -> {
            other.fireEvent(mouse(other, MouseEvent.MOUSE_PRESSED));
            assertNull(inScene(button), "a press elsewhere");
            other.fireEvent(mouse(other, MouseEvent.MOUSE_RELEASED));
        });
        longPress(button);
        FxPlatform.runAndWait(() -> {
            var scene = button.getScene();
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(inScene(button), "Escape");
        });
        longPress(button);
        FxPlatform.runAndWait(() -> {
            assertTrue(page.root.back(), "back");
            assertNull(inScene(button), "back");
            assertFalse(page.root.back(), "nothing left");
            assertFalse(button.getTooltip().isShowing());
        });
        // the Tooltip's text while it shows
        FxPlatform.runAndWait(events::clear);
        longPress(button);
        FxPlatform.runAndWait(() -> {
            var label = inScene(button).getLabel();
            button.getTooltip().setText("Another");
            assertEquals("Another", label.getText());
            assertTrue(page.root.back());
            button.getTooltip().setText("A tooltip");
            assertEquals("Another", label.getText(), "let go at the hide");
            assertEquals(List.of("showing", "shown", "hiding", "hidden"), events);
        });
    }

    @Test
    public void staysInsideItsRoot() throws Exception {
        var button = button(new AtomicInteger());
        FxPlatform.runAndWait(() -> button.getTooltip().setText("A tooltip that is much wider than its button"));
        var page = page(MobileOs.ANDROID, 0, button);
        longPress(button);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var bounds = fromButton(button);
            assertTrue(bounds.getWidth() > button.getWidth(), "wider than the button");
            assertEquals(0, bounds.getMinX(), 0.1, "at the root's edge, not centred over the button");
            assertEquals(button.getHeight() + 4, bounds.getMinY(), 1, "below without room above");
            var root = page.root.localToScene(page.root.getLayoutBounds());
            assertEquals(20, root.getMinX(), "the root is not the scene's");
            assertEquals(30, root.getMinY());
            assertTrue(page.root.back());
        });
        // no wider than the root
        FxPlatform.runAndWait(() -> button.getTooltip().setText("A tooltip that is wider than its root. ".repeat(10)));
        longPress(button);
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            var bounds = fromButton(button);
            assertEquals(page.root.getWidth(), bounds.getWidth(), 0.1);
            assertEquals(0, bounds.getMinX(), 0.1);
            assertTrue(page.root.back());
        });
    }

    @Test
    public void noneOnIosUnderARoot() throws Exception {
        var button = button(new AtomicInteger());
        page(MobileOs.IOS, 100, button);
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        Thread.sleep(700);
        FxPlatform.runAndWait(() -> {
            assertFalse(isShown(button));
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
        });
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
            FxPlatform.runAndWait(() -> assertNotNull(inScene(button), what + ": on the root's layer"));
            FxPlatform.runAndWait(() -> {
                if (escape) {
                    var scene = shell.getScene();
                    Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
                } else {
                    assertTrue(shell.back());
                }
                assertFalse(isShown(button), what);
                assertSame(detail, shell.getCurrentPage(), what + " keeps the page");
            });
        }
        // the sampler's back without a shell
        longPress(button);
        FxPlatform.runAndWait(() -> {
            var window = shell.getScene().getWindow();
            assertTrue(MobileTheme.hidePopup(window));
            assertFalse(isShown(button));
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
        FxPlatform.waitFor(2, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> isShown(button)));
        FxPlatform.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED)));
    }

    // in its window or on the layer of the root above the button
    private static boolean isShown(Button button) {
        return button.getTooltip().isShowing() || inScene(button) != null;
    }

    private static SceneTooltip inScene(Button button) {
        var root = MobileRoot.of(button);
        var shown = root == null ? List.<Node>of() : root.getLayer(Layer.TOOLTIP).children();
        assertTrue(shown.size() <= 1, "one at a time");
        return shown.isEmpty() ? null : (SceneTooltip) shown.get(0);
    }

    // the tooltip's label from the button's top left corner
    private static Bounds fromButton(Button button) {
        var corner = button.localToScene(0, 0);
        var label = inScene(button).getLabel();
        var bounds = label.localToScene(label.getLayoutBounds());
        return new BoundingBox(bounds.getMinX() - corner.getX(), bounds.getMinY() - corner.getY(),
                bounds.getWidth(), bounds.getHeight());
    }

    // A root at (20, 30) in a larger scene, as a frame of the sampler, with the nodes in a column that starts
    // at the given height
    private static RootPage page(MobileOs platform, double top, Node... nodes) throws Exception {
        FxPlatform.runAndWait(() -> MobileTheme.setPlatform(platform));
        var page = FxPlatform.runAndWait(() -> new RootPage(top, nodes));
        FxPlatform.showScene(() -> {
            var frame = new StackPane(page.root);
            frame.setStyle("-fx-padding: 30 40 50 20;");
            var scene = new Scene(frame);
            scene.getStylesheets().add(COUNTED);
            return scene;
        }, 393, 400);
        FxPlatform.waitForEvents();
        return page;
    }

    private static final class RootPage {

        RootPage(double top, Node... nodes) {
            content = new CountingBox();
            content.getChildren().add(counted);
            content.getChildren().addAll(nodes);
            content.setStyle("-fx-padding: " + top + " 0 0 0;");
            root = new CountingRoot(content);
        }

        final CountingBox content;
        final CountingRegion counted = new CountingRegion();
        final CountingRoot root;

    }

    private static final class CountingBox extends VBox {

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        int layouts;

    }

    private static final class CountingRoot extends MobileRoot {

        CountingRoot(Node content) {
            super(content);
        }

        @Override
        protected void layoutChildren() {
            layouts++;
            super.layoutChildren();
        }

        int layouts;

    }

    // CssStyleHelper asks for the meta data once per pass over a node that has styles
    private static final class CountingRegion extends Region {

        CountingRegion() {
            getStyleClass().add("counted");
        }

        @Override
        public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
            styled++;
            return super.getCssMetaData();
        }

        int styled;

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

    private static final String COUNTED = "data:text/css,.counted { -fx-opacity: 1; } .counted:test { -fx-opacity: 0.5; }";

}

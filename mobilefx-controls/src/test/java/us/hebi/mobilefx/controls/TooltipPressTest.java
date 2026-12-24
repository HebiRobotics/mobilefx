package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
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
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Under a {@link MobileRoot}, a long press shows the tooltip of a node in the small text of the platform, centered
 * above the node. It is a label on the tooltip layer of the root, so the page is not laid out or restyled. The button
 * under the finger does not fire. The tooltip hides 1.5 s after the release, or earlier on the next press, Escape, or
 * back, which then do not leave the page. There is no tooltip if the root has -mobile-tooltips set to false, if the
 * long press already does something else, if another gesture took over the touch, or without a root. The scene keeps no
 * reference to the pressed node after the release.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Tag("theme-install")
public class TooltipPressTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    // with a root the tooltip is on its tooltip layer, without one the button works as in plain JavaFX
    @FxTest
    public void rootShowsItOnItsTooltipLayer() throws Exception {
        var plainFired = new AtomicInteger();
        var plain = button(plainFired);
        show(MobileOs.ANDROID, plain);
        FxTestToolkit.runAndWait(() -> FakeTouch.press(plain));
        FxTestToolkit.waitFor(Gestures.LONG_PRESS);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(plain.getTooltip().isShowing(), "no tooltip without a root");
            assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), "no window without a root");
            FakeTouch.release(plain.getScene(), center(plain).getX(), center(plain).getY());
            assertEquals(1, plainFired.get(), "the button fires as in plain JavaFX");
        });

        var fired = new AtomicInteger();
        var button = button(fired);
        var other = FxTestToolkit.runAndWait(() -> new Label("elsewhere"));
        var events = new ArrayList<String>();
        var page = page(MobileOs.ANDROID, 100, button, other);
        int layoutsBefore = page.content.layouts;
        int styledBefore = page.counted.styled;
        FxTestToolkit.runAndWait(() -> {
            var tooltip = button.getTooltip();
            tooltip.setOnShowing(event -> events.add("showing"));
            tooltip.setOnShown(event -> events.add("shown"));
            tooltip.setOnHiding(event -> events.add("hiding"));
            tooltip.setOnHidden(event -> events.add("hidden"));
            // a positive control: both count
            page.content.requestLayout();
            page.counted.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true);
        });
        FxTestToolkit.waitForEvents();
        assertTrue(page.content.layouts > layoutsBefore && page.counted.styled > styledBefore, "the counters count");
        int layouts = page.content.layouts;
        int styled = page.counted.styled;
        int rootLayouts = page.root.layouts;

        FxTestToolkit.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
        FxTestToolkit.waitForEvents();
        var shownAtEnd = new CompletableFuture<Boolean>();
        FxTestToolkit.runAndWait(() -> {
            var tooltip = button.getTooltip();
            assertFalse(tooltip.isShowing(), "no window under a root");
            assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), "no window under a root");
            assertEquals(List.of("showing", "shown"), events);
            var shown = inScene(button);
            assertTrue(shown.isShowing());
            assertSame(page.root.getLayer(Layer.TOOLTIP), shown.getParent());
            assertTrue(shown.isMouseTransparent(), "takes no touch");
            var label = shown.getLabel();
            assertEquals("A tooltip", label.getText());
            assertEquals(List.of("tooltip", "type-footnote"), label.getStyleClass());
            assertEquals(AccessibleRole.TOOLTIP, label.getAccessibleRole());
            assertEquals(12, label.getFont().getSize(), "Body Small");
            var bounds = fromButton(button);
            assertEquals(button.getWidth() / 2, bounds.getCenterX(), 1, "centered");
            assertEquals(-4, bounds.getMaxY(), 1, "above");
            assertFalse(button.isArmed());
            completeWithShownAtEnd(button, shownAtEnd);
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
            assertEquals(0, fired.get(), "the long press does not fire");
            assertNotNull(inScene(button), "until a while after the release");
        });
        FxTestToolkit.waitFor(shownAtEnd::isDone);
        assertTrue(shownAtEnd.get(), "for 1.5 s after the release");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !isShown(button)));
        FxTestToolkit.waitForEvents();
        assertEquals(List.of("showing", "shown", "hiding", "hidden"), events);
        assertEquals(layouts, page.content.layouts, "the page was not laid out");
        assertEquals(styled, page.counted.styled, "the page was not restyled");
        assertEquals(rootLayouts, page.root.layouts, "the root was not laid out");

        // a press elsewhere, Escape, and back on the root
        longPress(button);
        FxTestToolkit.runAndWait(() -> {
            FakeTouch.press(other);
            assertNull(inScene(button), "a press elsewhere");
            FakeTouch.release(other.getScene(), center(other).getX(), center(other).getY());
        });
        longPress(button);
        FxTestToolkit.runAndWait(() -> {
            var scene = button.getScene();
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(inScene(button), "Escape");
        });
        longPress(button);
        FxTestToolkit.runAndWait(() -> {
            assertTrue(page.root.back(), "back");
            assertNull(inScene(button), "back");
            assertFalse(page.root.back(), "nothing left");
            assertFalse(button.getTooltip().isShowing());
        });
        // a change of the text of the Tooltip while it shows
        FxTestToolkit.runAndWait(events::clear);
        longPress(button);
        FxTestToolkit.runAndWait(() -> {
            var label = inScene(button).getLabel();
            button.getTooltip().setText("Another");
            assertEquals("Another", label.getText());
            assertTrue(page.root.back());
            button.getTooltip().setText("A tooltip");
            assertEquals("Another", label.getText(), "let go at the hide");
            assertEquals(List.of("showing", "shown", "hiding", "hidden"), events);
        });
    }

    @FxTest
    public void belowWithoutRoomUnderTheStatusBar() throws Exception {
        // the label fits above the button only if it covers the status bar, so it goes below
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var button = button(new AtomicInteger());
        var content = FxTestToolkit.runAndWait(() -> new VBox(button));
        var root = FxTestToolkit.runAndWait(() -> new MobileRoot(content));
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        try {
            FxTestToolkit.runAndWait(() -> {
                host.setSafeArea(new Insets(24, 0, 48, 0));
                content.setStyle("-fx-padding: 150 0 0 0;");
            });
            FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
            longPress(button);
            FxTestToolkit.waitForEvents();
            double height = FxTestToolkit.runAndWait(() -> {
                var bounds = fromButton(button);
                assertEquals(-4, bounds.getMaxY(), 1, "above with room");
                assertTrue(root.back());
                return bounds.getHeight();
            });
            FxTestToolkit.runAndWait(() -> content.setStyle("-fx-padding: " + (height + 4 + 12) + " 0 0 0;"));
            FxTestToolkit.waitForEvents();
            longPress(button);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertEquals(button.getHeight() + 4, fromButton(button).getMinY(), 1, "below the button");
                assertTrue(root.back());
            });
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    @FxTest
    public void staysInsideItsRoot() throws Exception {
        var button = button(new AtomicInteger());
        FxTestToolkit.runAndWait(() -> button.getTooltip().setText("A tooltip that is much wider than its button"));
        var page = page(MobileOs.ANDROID, 0, button);
        longPress(button);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bounds = fromButton(button);
            assertTrue(bounds.getWidth() > button.getWidth(), "wider than the button");
            assertEquals(0, bounds.getMinX(), 0.1, "at the root's edge, not centered over the button");
            assertEquals(button.getHeight() + 4, bounds.getMinY(), 1, "below without room above");
            var root = Nodes.getSceneBounds(page.root);
            assertEquals(20, root.getMinX(), "the root is not the scene's");
            assertEquals(30, root.getMinY());
            assertTrue(page.root.back());
        });
        // no wider than the root
        FxTestToolkit.runAndWait(() -> button.getTooltip().setText("A tooltip that is wider than its root. ".repeat(10)));
        longPress(button);
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            var bounds = fromButton(button);
            assertEquals(page.root.getWidth(), bounds.getWidth(), 0.1);
            assertEquals(0, bounds.getMinX(), 0.1);
            assertTrue(page.root.back());
        });
    }

    // UIKit has no tooltip on a long press, so iOS uses the same one as Android. The finger acts like on an iPhone,
    // where glass reports the long press as a right press and the lift has no release.
    @FxTest
    public void iosShowsItOnALongPress() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        var page = page(MobileOs.IOS, 100, button);
        var finger = FxTestToolkit.runAndWait(() -> new LongPressRepairTest.Finger(button.getScene()));
        FxTestToolkit.runAndWait(() -> finger.down(center(button)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
        FxTestToolkit.waitForEvents();
        var shownAtEnd = new CompletableFuture<Boolean>();
        FxTestToolkit.runAndWait(() -> {
            var shown = inScene(button);
            assertSame(page.root.getLayer(Layer.TOOLTIP), shown.getParent());
            assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), "no window under a root");
            var label = shown.getLabel();
            assertEquals("A tooltip", label.getText());
            assertEquals(13, label.getFont().getSize(), "Footnote");
            var bounds = fromButton(button);
            assertEquals(Math.max(button.getWidth(), bounds.getWidth()) / 2, bounds.getCenterX(), 1, "centered, inside the root");
            assertEquals(-4, bounds.getMaxY(), 1, "above");
            finger.longPress();
            assertTrue(isShown(button), "through glass's long press");
            completeWithShownAtEnd(button, shownAtEnd);
            finger.lift();
            assertEquals(0, fired.get(), "the long press does not fire");
            assertFalse(button.isArmed());
            assertTrue(isShown(button), "until a while after the release");
        });
        FxTestToolkit.waitFor(shownAtEnd::isDone);
        assertTrue(shownAtEnd.get(), "for 1.5 s after the release");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !isShown(button)));

        // back hides it, and a tap still fires
        FxTestToolkit.runAndWait(() -> finger.down(center(button)));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
        FxTestToolkit.runAndWait(() -> {
            finger.lift();
            assertTrue(page.root.back(), "back");
            assertFalse(isShown(button), "back");
            finger.down(center(button));
            finger.lift();
            assertEquals(1, fired.get(), "a tap fires");
        });
    }

    // On Android, the long click of a View plays LONG_PRESS as it shows the tooltip (S20 and Android 16 phone). On iOS
    // the tooltip has no haptics.
    @FxTest
    public void longPressTicksOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var haptics = new ArrayList<MobileTheme.Haptic>();
            var button = button(new AtomicInteger());
            page(platform, 100, button);
            var finger = FxTestToolkit.runAndWait(() -> new LongPressRepairTest.Finger(button.getScene()));
            FxTestToolkit.runAndWait(() -> {
                SystemServices.setOnPlayHaptic(haptics::add);
                finger.down(center(button));
            });
            try {
                FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
                FxTestToolkit.runAndWait(() -> {
                    finger.lift();
                    assertTrue(MobileRoot.of(button).back());
                    assertEquals(platform.isAndroid() ? List.of(MobileTheme.Haptic.LONG_PRESS) : List.of(), haptics, platform.name());
                });
            } finally {
                FxTestToolkit.runAndWait(() -> SystemServices.setOnPlayHaptic(null));
            }
        }
    }

    // -mobile-tooltips: false on the root, from a stylesheet
    @FxTest
    public void noneWithTooltipsOff() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var fired = new AtomicInteger();
            var button = button(fired);
            page(platform, 100, button);
            var finger = FxTestToolkit.runAndWait(() -> {
                button.getScene().getStylesheets().add(TOOLTIPS_OFF);
                return new LongPressRepairTest.Finger(button.getScene());
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> finger.down(center(button)));
            FxTestToolkit.waitFor(Gestures.LONG_PRESS);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertFalse(isShown(button), platform + " no tooltip");
                assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), platform + " no window");
                finger.lift();
                assertEquals(1, fired.get(), platform + " the button fires");
            });
            // a positive control: the same press with the property at its default
            FxTestToolkit.runAndWait(() -> button.getScene().getStylesheets().remove(TOOLTIPS_OFF));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> finger.down(center(button)));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
            FxTestToolkit.runAndWait(() -> {
                finger.lift();
                assertEquals(1, fired.get(), platform + " the long press does not fire");
                assertTrue(MobileRoot.of(button).back());
            });
        }
    }

    // Like the tooltip of a View, which only shows if nothing else handled the long click. Here the long press opens a
    // ContextMenu, edits a text control, or runs a long press of Gestures.
    @FxTest
    public void noneWhereTheLongPressIsAnothers() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var longPresses = new AtomicInteger();
            var withMenu = button(new AtomicInteger());
            var field = FxTestToolkit.runAndWait(() -> {
                var created = new TextField("Ada Lovelace");
                created.setTooltip(new Tooltip("A tooltip"));
                return created;
            });
            var held = FxTestToolkit.runAndWait(() -> {
                var label = Gestures.createButtonLabel("Held");
                Gestures.install(label).onLongPress(at -> longPresses.incrementAndGet());
                Tooltip.install(label, new Tooltip("A tooltip"));
                return label;
            });
            var plain = button(new AtomicInteger());
            var page = page(platform, 100, withMenu, field, held, plain);
            var tooltips = FxTestToolkit.runAndWait(() -> {
                withMenu.setContextMenu(new ContextMenu(new MenuItem("Item")));
                return page.root.getLayer(Layer.TOOLTIP).getNodes();
            });
            var finger = FxTestToolkit.runAndWait(() -> new LongPressRepairTest.Finger(plain.getScene()));

            FxTestToolkit.runAndWait(() -> finger.down(center(withMenu)));
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !page.root.getLayer(Layer.MENU).getNodes().isEmpty()));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(tooltips.isEmpty(), platform + " the menu, no tooltip");
                finger.lift();
                assertTrue(page.root.back());
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> page.root.getLayer(Layer.MENU).getNodes().isEmpty()));

            FxTestToolkit.runAndWait(() -> finger.down(center(held)));
            FxTestToolkit.waitFor(() -> longPresses.get() > 0);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(tooltips.isEmpty(), platform + " the Gestures' long press, no tooltip");
                finger.lift();
            });

            FxTestToolkit.runAndWait(() -> finger.down(center(field)));
            FxTestToolkit.waitFor(Gestures.LONG_PRESS);
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                assertTrue(field.isFocused(), platform + " the field's long press");
                assertTrue(tooltips.isEmpty(), platform + " the text field, no tooltip");
                finger.lift();
            });
            FxTestToolkit.waitForEvents();
            // a positive control: a button without another long press, after the edit menu of the field went
            FxTestToolkit.runAndWait(() -> {
                while (page.root.back()) {
                }
                finger.down(center(plain));
            });
            FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(plain)));
            FxTestToolkit.runAndWait(() -> {
                finger.lift();
                assertTrue(page.root.back());
            });
        }
    }

    @FxTest
    public void backHidesItBeforeThePage() throws Exception {
        var button = button(new AtomicInteger());
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var shell = FxTestToolkit.runAndWait(() -> new Shell());
        var detail = FxTestToolkit.runAndWait(() -> page(new VBox(button)));
        FxTestToolkit.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            return new Scene(new MobileRoot(shell));
        }, 393, 700);
        FxTestToolkit.runAndWait(() -> shell.push(detail));
        FxTestToolkit.waitForEvents();
        for (boolean escape : new boolean[]{false, true}) {
            String what = escape ? "Escape" : "back";
            longPress(button);
            FxTestToolkit.runAndWait(() -> assertNotNull(inScene(button), what + ": on the root's layer"));
            FxTestToolkit.runAndWait(() -> {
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
        // back closes it without a shell, like in the sampler
        longPress(button);
        FxTestToolkit.runAndWait(() -> {
            var root = MobileRoot.of(shell);
            assertFalse(MobileTheme.hidePopup(shell.getScene().getWindow()), "no window");
            assertTrue(root.back());
            assertFalse(isShown(button));
            assertFalse(root.back(), "nothing left");
            assertTrue(shell.back());
            assertNotSame(detail, shell.getCurrentPage(), "then pops");
        });
    }

    // the 1.5 s after the release must not pulse in every frame like a PauseTransition
    @FxTest
    public void requestsNoPulsesWhileItStays() throws Exception {
        var button = button(new AtomicInteger());
        var page = page(MobileOs.ANDROID, 100, button);
        Pulses.waitUntilNoPulses(page.root.getScene());
        longPress(button);
        FxTestToolkit.waitForEvents();
        int pulses = Pulses.countPulses(page.root.getScene(), Duration.millis(300));
        assertTrue(FxTestToolkit.runAndWait(() -> isShown(button)), "still shown");
        assertTrue(pulses <= 1, pulses + " pulses while it stays");
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> !isShown(button)));
    }

    // the scene must not keep a button that left the page until the next press on a node with a tooltip
    @FxTest
    public void keepsNoNodeAfterTheRelease() throws Exception {
        var page = page(MobileOs.ANDROID, 100);
        var button = FxTestToolkit.runAndWait(() -> {
            var left = new Button("Leave");
            left.setTooltip(new Tooltip("A tooltip"));
            page.content.getChildren().add(left);
            return new WeakReference<>(left);
        });
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            button.get().fireEvent(mouse(button.get(), MouseEvent.MOUSE_PRESSED));
            button.get().fireEvent(mouse(button.get(), MouseEvent.MOUSE_RELEASED));
            page.content.getChildren().remove(button.get());
        });
        // the pulse that lets go of the removed node
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            for (int i = 0; i < 20 && button.get() != null; i++) {
                System.gc();
            }
            assertNull(button.get(), "the scene keeps no button");
        });
    }

    @FxTest
    public void noneAfterACancel() throws Exception {
        var button = button(new AtomicInteger());
        page(MobileOs.ANDROID, 100, button);
        FxTestToolkit.runAndWait(() -> {
            button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED));
            button.fireEvent(new Event(Gestures.CANCELED));
        });
        FxTestToolkit.waitFor(Gestures.LONG_PRESS);
        FxTestToolkit.runAndWait(() -> {
            assertFalse(isShown(button), "another gesture has the touch");
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
        });
    }

    // shown and released, so it stays for 1.5 s
    private static void longPress(Button button) throws Exception {
        FxTestToolkit.runAndWait(() -> FakeTouch.press(button));
        FxTestToolkit.waitFor(() -> FxTestToolkit.runAndWait(() -> isShown(button)));
        FxTestToolkit.runAndWait(() -> FakeTouch.release(button.getScene(), center(button).getX(), center(button).getY()));
    }

    // Completes with whether the tooltip still shows at the end of its time. The delay is as long as the one of the
    // tooltip and starts before it, so it always runs first, even if the timer is late.
    private static void completeWithShownAtEnd(Button button, CompletableFuture<Boolean> shownAtEnd) {
        new Delay(() -> shownAtEnd.complete(isShown(button))).start(SHOWN_AFTER_RELEASE);
    }

    // on the layer of the root above the button
    private static boolean isShown(Button button) {
        return inScene(button) != null;
    }

    private static SceneTooltip inScene(Button button) {
        var root = MobileRoot.of(button);
        var shown = root == null ? List.<Node>of() : root.getLayer(Layer.TOOLTIP).getNodes();
        assertTrue(shown.size() <= 1, "one at a time");
        return shown.isEmpty() ? null : (SceneTooltip) shown.get(0);
    }

    // the bounds of the tooltip label from the top left corner of the button
    private static Bounds fromButton(Button button) {
        var corner = button.localToScene(0, 0);
        var label = inScene(button).getLabel();
        var bounds = Nodes.getSceneBounds(label);
        return new BoundingBox(bounds.getMinX() - corner.getX(), bounds.getMinY() - corner.getY(),
                bounds.getWidth(), bounds.getHeight());
    }

    // A root at (20, 30) in a larger scene, like a frame in the sampler. The nodes are in a column that starts at the
    // given height.
    private static RootPage page(MobileOs platform, double top, Node... nodes) throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        var page = FxTestToolkit.runAndWait(() -> new RootPage(top, nodes));
        FxTestToolkit.showScene(() -> {
            var frame = new StackPane(page.root);
            frame.setStyle("-fx-padding: 30 40 50 20;");
            var scene = new Scene(frame);
            scene.getStylesheets().add(COUNTED);
            return scene;
        }, 393, 400);
        FxTestToolkit.waitForEvents();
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
        return FxTestToolkit.runAndWait(() -> {
            var button = new Button("Help");
            button.setTooltip(new Tooltip("A tooltip"));
            button.setOnAction(event -> fired.incrementAndGet());
            return button;
        });
    }

    private static void show(MobileOs platform, Node... nodes) throws Exception {
        FxTestToolkit.runAndWait(() -> MobileTheme.setPlatform(platform));
        var root = FxTestToolkit.runAndWait(() -> {
            var box = new VBox(nodes);
            box.setStyle("-fx-padding: 100 0 0 0;");
            return box;
        });
        FxTestToolkit.showScene(() -> new Scene(root), 393, 300);
        FxTestToolkit.waitForEvents();
    }

    private static Page page(Node content) {
        return new Page("Page", content);
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

    // in the middle of the node, as the event carries scene coordinates
    private static MouseEvent mouse(Node node, EventType<MouseEvent> type) {
        var bounds = node.getLayoutBounds();
        var scene = node.localToScene(bounds.getCenterX(), bounds.getCenterY());
        return new MouseEvent(type, scene.getX(), scene.getY(), scene.getX(), scene.getY(), MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static final String COUNTED = "data:text/css,.counted { -fx-opacity: 1; } .counted:test { -fx-opacity: 0.5; }";
    private static final String TOOLTIPS_OFF = "data:text/css,.mobile-root { -mobile-tooltips: false; }";
    private static final Duration SHOWN_AFTER_RELEASE = Duration.millis(1500);

}

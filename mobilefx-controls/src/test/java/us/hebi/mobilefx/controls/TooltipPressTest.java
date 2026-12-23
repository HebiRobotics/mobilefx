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
import us.hebi.mobilefx.testing.FxTester;
import us.hebi.mobilefx.testing.Touch;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Under a {@link MobileRoot} a long press shows a node's tooltip, centered above it in the platform's small
 * text as a label on the root's tooltip layer, which lays out and restyles nothing of the page. The
 * button under the finger does not fire, and the tooltip goes 1.5 s after the release, on the next press, on
 * Escape or back, which then keep the page. None shows with -mobile-tooltips false on the root, where the long
 * press is another's, and without a root, where the button fires. A touch that another gesture took over shows
 * none, and after the release the scene keeps no node of the press.
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
@Tag("theme-install")
public class TooltipPressTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.resetTheme();
    }

    // the tooltip as a layer entry under a root, plain JavaFX without one
    @FxTest
    public void rootShowsItOnItsTooltipLayer() throws Exception {
        var plainFired = new AtomicInteger();
        var plain = button(plainFired);
        show(MobileOs.ANDROID, plain);
        FxTester.runAndWait(() -> Touch.press(plain));
        FxTester.waitOut(Gestures.LONG_PRESS);
        FxTester.runAndWait(() -> {
            assertFalse(plain.getTooltip().isShowing(), "no tooltip without a root");
            assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), "no window without a root");
            Touch.release(plain.getScene(), center(plain).getX(), center(plain).getY());
            assertEquals(1, plainFired.get(), "the button fires as in plain JavaFX");
        });

        var fired = new AtomicInteger();
        var button = button(fired);
        var other = FxTester.runAndWait(() -> new Label("elsewhere"));
        var events = new ArrayList<String>();
        var page = page(MobileOs.ANDROID, 100, button, other);
        int layoutsBefore = page.content.layouts;
        int styledBefore = page.counted.styled;
        FxTester.runAndWait(() -> {
            var tooltip = button.getTooltip();
            tooltip.setOnShowing(event -> events.add("showing"));
            tooltip.setOnShown(event -> events.add("shown"));
            tooltip.setOnHiding(event -> events.add("hiding"));
            tooltip.setOnHidden(event -> events.add("hidden"));
            // a positive control: both count
            page.content.requestLayout();
            page.counted.pseudoClassStateChanged(PseudoClass.getPseudoClass("test"), true);
        });
        FxTester.waitForEvents();
        assertTrue(page.content.layouts > layoutsBefore && page.counted.styled > styledBefore, "the counters count");
        int layouts = page.content.layouts;
        int styled = page.counted.styled;
        int rootLayouts = page.root.layouts;

        FxTester.runAndWait(() -> button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED)));
        FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
        FxTester.waitForEvents();
        var shownAtEnd = new CompletableFuture<Boolean>();
        FxTester.runAndWait(() -> {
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
            playStay(button, shownAtEnd);
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
            assertEquals(0, fired.get(), "the long press does not fire");
            assertNotNull(inScene(button), "until a while after the release");
        });
        FxTester.waitFor(shownAtEnd::isDone);
        assertTrue(shownAtEnd.get(), "for 1.5 s after the release");
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !isShown(button)));
        FxTester.waitForEvents();
        assertEquals(List.of("showing", "shown", "hiding", "hidden"), events);
        assertEquals(layouts, page.content.layouts, "the page was not laid out");
        assertEquals(styled, page.counted.styled, "the page was not restyled");
        assertEquals(rootLayouts, page.root.layouts, "the root was not laid out");

        // a press elsewhere, Escape and the root's back
        longPress(button);
        FxTester.runAndWait(() -> {
            Touch.press(other);
            assertNull(inScene(button), "a press elsewhere");
            Touch.release(other.getScene(), center(other).getX(), center(other).getY());
        });
        longPress(button);
        FxTester.runAndWait(() -> {
            var scene = button.getScene();
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertNull(inScene(button), "Escape");
        });
        longPress(button);
        FxTester.runAndWait(() -> {
            assertTrue(page.root.back(), "back");
            assertNull(inScene(button), "back");
            assertFalse(page.root.back(), "nothing left");
            assertFalse(button.getTooltip().isShowing());
        });
        // the Tooltip's text while it shows
        FxTester.runAndWait(events::clear);
        longPress(button);
        FxTester.runAndWait(() -> {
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
        // the label's height above the button, then the button where it fits above only over the status bar
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var button = button(new AtomicInteger());
        var content = FxTester.runAndWait(() -> new VBox(button));
        var root = FxTester.runAndWait(() -> new MobileRoot(content));
        var host = FxTester.runAndWait(FakeHost::install);
        try {
            FxTester.runAndWait(() -> {
                host.setSafeArea(new Insets(24, 0, 48, 0));
                content.setStyle("-fx-padding: 150 0 0 0;");
            });
            FxTester.showScene(() -> new Scene(root), 360, 800);
            longPress(button);
            FxTester.waitForEvents();
            double height = FxTester.runAndWait(() -> {
                var bounds = fromButton(button);
                assertEquals(-4, bounds.getMaxY(), 1, "above with room");
                assertTrue(root.back());
                return bounds.getHeight();
            });
            FxTester.runAndWait(() -> content.setStyle("-fx-padding: " + (height + 4 + 12) + " 0 0 0;"));
            FxTester.waitForEvents();
            longPress(button);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertEquals(button.getHeight() + 4, fromButton(button).getMinY(), 1, "below the button");
                assertTrue(root.back());
            });
        } finally {
            FxTester.runAndWait(host::close);
        }
    }

    @FxTest
    public void staysInsideItsRoot() throws Exception {
        var button = button(new AtomicInteger());
        FxTester.runAndWait(() -> button.getTooltip().setText("A tooltip that is much wider than its button"));
        var page = page(MobileOs.ANDROID, 0, button);
        longPress(button);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var bounds = fromButton(button);
            assertTrue(bounds.getWidth() > button.getWidth(), "wider than the button");
            assertEquals(0, bounds.getMinX(), 0.1, "at the root's edge, not centered over the button");
            assertEquals(button.getHeight() + 4, bounds.getMinY(), 1, "below without room above");
            var root = Nodes.sceneBounds(page.root);
            assertEquals(20, root.getMinX(), "the root is not the scene's");
            assertEquals(30, root.getMinY());
            assertTrue(page.root.back());
        });
        // no wider than the root
        FxTester.runAndWait(() -> button.getTooltip().setText("A tooltip that is wider than its root. ".repeat(10)));
        longPress(button);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            var bounds = fromButton(button);
            assertEquals(page.root.getWidth(), bounds.getWidth(), 0.1);
            assertEquals(0, bounds.getMinX(), 0.1);
            assertTrue(page.root.back());
        });
    }

    // The library's choice: iOS gets Android's long-press tooltip, which UIKit does not have. By
    // an iPhone's finger, whose long press glass reports as a right press and whose lift then has no release.
    @FxTest
    public void iosShowsItOnALongPress() throws Exception {
        var fired = new AtomicInteger();
        var button = button(fired);
        var page = page(MobileOs.IOS, 100, button);
        var finger = FxTester.runAndWait(() -> new TouchHoldTest.Finger(button.getScene()));
        FxTester.runAndWait(() -> finger.down(center(button)));
        FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
        FxTester.waitForEvents();
        var shownAtEnd = new CompletableFuture<Boolean>();
        FxTester.runAndWait(() -> {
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
            playStay(button, shownAtEnd);
            finger.lift();
            assertEquals(0, fired.get(), "the long press does not fire");
            assertFalse(button.isArmed());
            assertTrue(isShown(button), "until a while after the release");
        });
        FxTester.waitFor(shownAtEnd::isDone);
        assertTrue(shownAtEnd.get(), "for 1.5 s after the release");
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !isShown(button)));

        // back hides it, and a tap still fires
        FxTester.runAndWait(() -> finger.down(center(button)));
        FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
        FxTester.runAndWait(() -> {
            finger.lift();
            assertTrue(page.root.back(), "back");
            assertFalse(isShown(button), "back");
            finger.down(center(button));
            finger.lift();
            assertEquals(1, fired.get(), "a tap fires");
        });
    }

    // A View's long click plays LONG_PRESS as it shows the tooltip (the S20 and the Android 16 phone),
    // iOS shows tooltips without one
    @FxTest
    public void longPressTicksOnAndroid() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var haptics = new ArrayList<MobileTheme.Haptic>();
            var button = button(new AtomicInteger());
            page(platform, 100, button);
            var finger = FxTester.runAndWait(() -> new TouchHoldTest.Finger(button.getScene()));
            FxTester.runAndWait(() -> {
                MobileTheme.Host.setSystemHaptics(haptics::add);
                finger.down(center(button));
            });
            try {
                FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
                FxTester.runAndWait(() -> {
                    finger.lift();
                    assertTrue(MobileRoot.of(button).back());
                    assertEquals(platform == MobileOs.ANDROID ? List.of(MobileTheme.Haptic.LONG_PRESS) : List.of(), haptics, platform.name());
                });
            } finally {
                FxTester.runAndWait(() -> MobileTheme.Host.setSystemHaptics(null));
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
            var finger = FxTester.runAndWait(() -> {
                button.getScene().getStylesheets().add(TOOLTIPS_OFF);
                return new TouchHoldTest.Finger(button.getScene());
            });
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> finger.down(center(button)));
            FxTester.waitOut(Gestures.LONG_PRESS);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertFalse(isShown(button), platform + " no tooltip");
                assertTrue(Window.getWindows().stream().noneMatch(popup -> popup instanceof PopupWindow), platform + " no window");
                finger.lift();
                assertEquals(1, fired.get(), platform + " the button fires");
            });
            // a positive control: the same press with the property at its default
            FxTester.runAndWait(() -> button.getScene().getStylesheets().remove(TOOLTIPS_OFF));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> finger.down(center(button)));
            FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
            FxTester.runAndWait(() -> {
                finger.lift();
                assertEquals(1, fired.get(), platform + " the long press does not fire");
                assertTrue(MobileRoot.of(button).back());
            });
        }
    }

    // As a View's tooltip, which shows on a long click that nothing else handled: none where the long press
    // opens a ContextMenu, edits a text control or runs a Gestures' long press
    @FxTest
    public void noneWhereTheLongPressIsAnothers() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var longPresses = new AtomicInteger();
            var withMenu = button(new AtomicInteger());
            var field = FxTester.runAndWait(() -> {
                var created = new TextField("Ada Lovelace");
                created.setTooltip(new Tooltip("A tooltip"));
                return created;
            });
            var held = FxTester.runAndWait(() -> {
                var label = Gestures.buttonLabel("Held");
                Gestures.target(label).onLongPress(at -> longPresses.incrementAndGet());
                Tooltip.install(label, new Tooltip("A tooltip"));
                return label;
            });
            var plain = button(new AtomicInteger());
            var page = page(platform, 100, withMenu, field, held, plain);
            var tooltips = FxTester.runAndWait(() -> {
                withMenu.setContextMenu(new ContextMenu(new MenuItem("Item")));
                return page.root.getLayer(Layer.TOOLTIP).children();
            });
            var finger = FxTester.runAndWait(() -> new TouchHoldTest.Finger(plain.getScene()));

            FxTester.runAndWait(() -> finger.down(center(withMenu)));
            FxTester.waitFor(() -> FxTester.runAndWait(() -> !page.root.getLayer(Layer.MENU).children().isEmpty()));
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(tooltips.isEmpty(), platform + " the menu, no tooltip");
                finger.lift();
                assertTrue(page.root.back());
            });
            FxTester.waitFor(() -> FxTester.runAndWait(() -> page.root.getLayer(Layer.MENU).children().isEmpty()));

            FxTester.runAndWait(() -> finger.down(center(held)));
            FxTester.waitFor(() -> longPresses.get() > 0);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(tooltips.isEmpty(), platform + " the Gestures' long press, no tooltip");
                finger.lift();
            });

            FxTester.runAndWait(() -> finger.down(center(field)));
            FxTester.waitOut(Gestures.LONG_PRESS);
            FxTester.waitForEvents();
            FxTester.runAndWait(() -> {
                assertTrue(field.isFocused(), platform + " the field's long press");
                assertTrue(tooltips.isEmpty(), platform + " the text field, no tooltip");
                finger.lift();
            });
            FxTester.waitForEvents();
            // a positive control: a button without another long press, after the edit menu of the field went
            FxTester.runAndWait(() -> {
                while (page.root.back()) {
                }
                finger.down(center(plain));
            });
            FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(plain)));
            FxTester.runAndWait(() -> {
                finger.lift();
                assertTrue(page.root.back());
            });
        }
    }

    @FxTest
    public void backHidesItBeforeThePage() throws Exception {
        var button = button(new AtomicInteger());
        FxTester.runAndWait(() -> MobileTheme.setPlatform(MobileOs.ANDROID));
        var shell = FxTester.runAndWait(() -> new Shell());
        var detail = FxTester.runAndWait(() -> page(new VBox(button)));
        FxTester.showScene(() -> {
            shell.addTab("Root", Icons.CHECK, page(new StackPane()));
            return new Scene(new MobileRoot(shell));
        }, 393, 700);
        FxTester.runAndWait(() -> shell.push(detail));
        FxTester.waitForEvents();
        for (boolean escape : new boolean[]{false, true}) {
            String what = escape ? "Escape" : "back";
            longPress(button);
            FxTester.runAndWait(() -> assertNotNull(inScene(button), what + ": on the root's layer"));
            FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
            var root = MobileRoot.of(shell);
            assertFalse(MobileTheme.hidePopup(shell.getScene().getWindow()), "no window");
            assertTrue(root.back());
            assertFalse(isShown(button));
            assertFalse(root.back(), "nothing left");
            assertTrue(shell.back());
            assertNotSame(detail, shell.getCurrentPage(), "then pops");
        });
    }

    // The 1.5 s after the release were a PauseTransition, which pulsed in every frame while the tooltip stood still
    @FxTest
    public void restsWhileItStays() throws Exception {
        var button = button(new AtomicInteger());
        var page = page(MobileOs.ANDROID, 100, button);
        Pulses.waitForRest(page.root.getScene());
        longPress(button);
        FxTester.waitForEvents();
        int pulses = Pulses.countPulses(page.root.getScene(), Duration.millis(300));
        assertTrue(FxTester.runAndWait(() -> isShown(button)), "still shown");
        assertTrue(pulses <= 1, pulses + " pulses while it stays");
        FxTester.waitFor(() -> FxTester.runAndWait(() -> !isShown(button)));
    }

    // a page that a button left, which the scene kept until the next press on a node with a tooltip
    @FxTest
    public void keepsNoNodeAfterTheRelease() throws Exception {
        var page = page(MobileOs.ANDROID, 100);
        var button = FxTester.runAndWait(() -> {
            var left = new Button("Leave");
            left.setTooltip(new Tooltip("A tooltip"));
            page.content.getChildren().add(left);
            return new WeakReference<>(left);
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            button.get().fireEvent(mouse(button.get(), MouseEvent.MOUSE_PRESSED));
            button.get().fireEvent(mouse(button.get(), MouseEvent.MOUSE_RELEASED));
            page.content.getChildren().remove(button.get());
        });
        // the pulse that lets go of the removed node
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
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
        FxTester.runAndWait(() -> {
            button.fireEvent(mouse(button, MouseEvent.MOUSE_PRESSED));
            button.fireEvent(new Event(Gestures.CANCELED));
        });
        FxTester.waitOut(Gestures.LONG_PRESS);
        FxTester.runAndWait(() -> {
            assertFalse(isShown(button), "another gesture has the touch");
            button.fireEvent(mouse(button, MouseEvent.MOUSE_RELEASED));
        });
    }

    // shown and released, so it stays for 1.5 s
    private static void longPress(Button button) throws Exception {
        FxTester.runAndWait(() -> Touch.press(button));
        FxTester.waitFor(() -> FxTester.runAndWait(() -> isShown(button)));
        FxTester.runAndWait(() -> Touch.release(button.getScene(), center(button).getX(), center(button).getY()));
    }

    // A delay as long as the tooltip stays, started before the release starts the tooltip's: the one timer runs it
    // first, however late it comes, and it completes with whether the tooltip still showed
    private static void playStay(Button button, CompletableFuture<Boolean> shownAtEnd) {
        new Delay(() -> shownAtEnd.complete(isShown(button))).start(SHOWN_AFTER_RELEASE);
    }

    // on the layer of the root above the button
    private static boolean isShown(Button button) {
        return inScene(button) != null;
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
        var bounds = Nodes.sceneBounds(label);
        return new BoundingBox(bounds.getMinX() - corner.getX(), bounds.getMinY() - corner.getY(),
                bounds.getWidth(), bounds.getHeight());
    }

    // A root at (20, 30) in a larger scene, as a frame of the sampler, with the nodes in a column that starts
    // at the given height
    private static RootPage page(MobileOs platform, double top, Node... nodes) throws Exception {
        FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
        var page = FxTester.runAndWait(() -> new RootPage(top, nodes));
        FxTester.showScene(() -> {
            var frame = new StackPane(page.root);
            frame.setStyle("-fx-padding: 30 40 50 20;");
            var scene = new Scene(frame);
            scene.getStylesheets().add(COUNTED);
            return scene;
        }, 393, 400);
        FxTester.waitForEvents();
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
        return FxTester.runAndWait(() -> {
            var button = new Button("Help");
            button.setTooltip(new Tooltip("A tooltip"));
            button.setOnAction(event -> fired.incrementAndGet());
            return button;
        });
    }

    private static void show(MobileOs platform, Node... nodes) throws Exception {
        FxTester.runAndWait(() -> MobileTheme.setPlatform(platform));
        var root = FxTester.runAndWait(() -> {
            var box = new VBox(nodes);
            box.setStyle("-fx-padding: 100 0 0 0;");
            return box;
        });
        FxTester.showScene(() -> new Scene(root), 393, 300);
        FxTester.waitForEvents();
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

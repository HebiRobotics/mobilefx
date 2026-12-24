package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.event.Event;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A rich tooltip opens with the same long press as a plain one, as a card on the tooltip layer of the root. It stays
 * after the release until the action, Escape, or a tap outside or on its node. Back does not close it. A tap outside
 * also reaches the page on Android, but not on iOS. The Compose card is above or below its node, and the TipKit card is
 * as wide as the root without its margins.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@Tag("theme-install")
public class RichTooltipTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @FxTest
    public void staysAfterTheRelease() throws Exception {
        var button = button();
        var root = page(MobileOs.ANDROID, 100, button);
        var tooltip = (RichTooltip) button.getTooltip();
        tooltip.setActionText("Learn more");
        longPress(button);
        FxTestToolkit.waitFor(Duration.millis(1600));
        var shown = inScene(root);
        assertNotNull(shown, "persistent, unlike the plain one's 1.5 s");
        assertSame(root.getLayer(Layer.TOOLTIP), shown.getParent());
        assertFalse(root.isOverlayShowing(), "above the menus, not covering the app");
        var card = shown.getCard();
        assertEquals(List.of("rich-tooltip"), card.getStyleClass());
        assertEquals(AccessibleRole.TOOLTIP, card.getAccessibleRole());
        assertEquals(List.of("title", "text", "action", "caret"), card.getChildren().stream().map(node -> node.getStyleClass().get(node.getStyleClass().size() - 1)).toList());
        assertTrue(card.getChildren().get(2).isVisible(), "the action with its text");
        assertFalse(card.getChildren().get(3).isVisible(), "no caret by default");

        assertFalse(root.back(), "back goes past it, as on Android");
        assertNotNull(inScene(root));
        var scene = button.getScene();
        Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
        assertNull(inScene(root), "Escape");

        // opened and closed by the app, then closed by a tap on the node
        tooltip.showInScene(button);
        FxTestToolkit.waitForEvents();
        assertNotNull(inScene(root));
        tooltip.hideInScene();
        assertNull(inScene(root));
        tooltip.showInScene(button);
        tooltip.hide();
        assertNull(inScene(root), "hide() also hides the card");
        tooltip.showInScene(button);
        FakeTouch.tap(scene, center(button).getX(), center(button).getY());
        assertNull(inScene(root), "a tap on its node");
    }

    @FxTest
    public void longPressReplacesACardShownDuringIt() throws Exception {
        var button = button();
        var other = new Button("Other");
        var root = page(MobileOs.ANDROID, 100, button, other);
        var during = new RichTooltip("Shown by the app", "During the press");
        FakeTouch.press(button);
        during.showInScene(other);
        FxTestToolkit.waitFor(() -> ((RichTooltip) button.getTooltip()).inScene != null);
        assertNull(during.inScene, "hidden, not left on the layer");
        assertNotNull(inScene(root));
        FakeTouch.release(button.getScene(), center(button).getX(), center(button).getY());
    }

    @FxTest
    public void outsideTapReachesThePageOnAndroidOnly() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var fired = new AtomicInteger();
            var other = new Button("Below");
            other.setOnAction(event -> fired.incrementAndGet());
            var button = button();
            var root = page(platform, 100, button, other);
            ((RichTooltip) button.getTooltip()).showInScene(button);
            FxTestToolkit.waitForEvents();
            FakeTouch.tap(other);
            assertNull(inScene(root), platform + " dismisses");
            assertEquals(platform.isAndroid() ? 1 : 0, fired.get(), platform.name());
            FakeTouch.tap(other);
            assertEquals(platform.isAndroid() ? 2 : 1, fired.get(), platform + " the next tap");
        }
    }

    @FxTest
    public void actionHidesThenFires() throws Exception {
        var actions = new AtomicInteger();
        var button = button();
        var root = page(MobileOs.IOS, 100, button);
        var tooltip = (RichTooltip) button.getTooltip();
        tooltip.setActionText("Learn more");
        tooltip.setOnAction(event -> {
            assertNull(inScene(root), "hidden first, as a snackbar");
            actions.incrementAndGet();
        });
        tooltip.showInScene(button);
        FxTestToolkit.waitForEvents();
        var action = (Button) inScene(root).getCard().getChildren().get(2);
        var fill = action.getBackground().getFills().get(0).getInsets();
        assertEquals(action.getHeight(), action.getHeight() - fill.getTop() - fill.getBottom(), "TipKit's capsule is the action's full height");
        FakeTouch.tap(inScene(root).getCard().getChildren().get(0));
        assertNotNull(inScene(root), "a tap on the card keeps it");
        var text = inScene(root).getCard().getChildren().get(1);
        var gap = text.localToScene(text.getLayoutBounds().getCenterX(), text.getLayoutBounds().getMaxY() + 12);
        FakeTouch.tap(button.getScene(), gap.getX(), gap.getY());
        assertNotNull(inScene(root), "a tap in the gap above the action keeps it");
        assertEquals(0, actions.get(), "the gap is the card's");
        FakeTouch.tap(action);
        assertEquals(1, actions.get());
        assertNull(inScene(root));
    }

    @FxTest
    public void escapeHidesTheCardBeforeASheet() throws Exception {
        var button = button();
        var root = page(MobileOs.ANDROID, 100, button);
        var sheet = new Sheet(root);
        root.show(Layer.SHEET, sheet);
        ((RichTooltip) button.getTooltip()).showInScene(button);
        FxTestToolkit.waitForEvents();
        var scene = button.getScene();
        Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
        assertNull(inScene(root));
        assertTrue(sheet.isShowing(), "only the card");
        Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ESCAPE, false, false, false, false));
        assertFalse(sheet.isShowing(), "then the sheet");
    }

    @FxTest
    public void hidesWhenItsNodeLeaves() throws Exception {
        var button = button();
        var root = page(MobileOs.ANDROID, 100, button);
        ((RichTooltip) button.getTooltip()).showInScene(button);
        FxTestToolkit.waitForEvents();
        ((VBox) button.getParent()).getChildren().remove(button);
        assertNull(inScene(root));
    }

    @FxTest
    public void throwsWithoutAThemedScene() {
        var button = button();
        new Scene(new MobileRoot(new VBox(button)));
        var thrown = assertThrows(IllegalStateException.class, () -> ((RichTooltip) button.getTooltip()).showInScene(button));
        assertTrue(thrown.getMessage().contains("MobileTheme.install"), thrown.getMessage());
    }

    @FxTest
    public void throwsWithoutARootInTheScene() {
        var button = button();
        new Scene(new VBox(button));
        var thrown = assertThrows(IllegalStateException.class, () -> ((RichTooltip) button.getTooltip()).showInScene(button));
        assertTrue(thrown.getMessage().contains("No MobileRoot"), thrown.getMessage());
    }

    @FxTest
    public void plainTooltipTakesNoTap() throws Exception {
        var presses = new AtomicInteger();
        var button = button();
        var root = page(MobileOs.ANDROID, 100, button);
        root.getContent().addEventHandler(MouseEvent.MOUSE_PRESSED, event -> presses.incrementAndGet());
        var plain = new SceneTooltip(new Tooltip("Tip"), button, () -> {
        });
        plain.show(root);
        FxTestToolkit.waitForEvents();
        assertSame(root.getLayer(Layer.TOOLTIP), plain.getParent());
        var label = center(plain.getLabel());
        FakeTouch.tap(button.getScene(), label.getX(), label.getY());
        assertEquals(1, presses.get(), "the page below takes it");
        plain.close();
    }

    @FxTest
    public void placement() throws Exception {
        // Compose: centered above the node with a gap that holds the caret, or below without room
        var button = button();
        var root = page(MobileOs.ANDROID, 150, button);
        var tooltip = (RichTooltip) button.getTooltip();
        tooltip.setCaretVisible(true);
        tooltip.showInScene(button);
        FxTestToolkit.waitForEvents();
        var card = fromButton(button, inScene(root).getCard());
        assertEquals(button.getWidth() / 2, card.getCenterX(), 1, "centered");
        assertEquals(-8, card.getMaxY(), 1, "above");
        var caret = fromButton(button, (Region) inScene(root).getCard().getChildren().get(3));
        assertEquals(button.getWidth() / 2, caret.getCenterX(), 1, "at the node");
        assertEquals(new BoundingBox(Math.round(caret.getMinX()), -8, 16, 8).toString(), round(caret).toString(), "in the gap");
        tooltip.hideInScene();
        var top = button();
        root = page(MobileOs.ANDROID, 0, top);
        ((RichTooltip) top.getTooltip()).showInScene(top);
        FxTestToolkit.waitForEvents();
        assertEquals(top.getHeight() + 8, fromButton(top, inScene(root).getCard()).getMinY(), 1, "below without room above");
        assertEquals(-1, inScene(root).getCard().getChildren().get(3).getScaleY(), "the caret turned over, at once");
        ((RichTooltip) top.getTooltip()).hideInScene();

        // TipKit: 10 px less than the root on each side, 14 px above the node, with the arrow pointing at the node
        button = button();
        root = page(MobileOs.IOS, 150, button);
        ((RichTooltip) button.getTooltip()).showInScene(button);
        FxTestToolkit.waitForEvents();
        var shown = inScene(root).getCard();
        var bounds = Nodes.getSceneBounds(shown);
        var rootBounds = Nodes.getSceneBounds(root);
        assertEquals(rootBounds.getMinX() + 10, bounds.getMinX(), 0.1);
        assertEquals(rootBounds.getWidth() - 20, bounds.getWidth(), 0.1);
        assertEquals(-14, fromButton(button, shown).getMaxY(), 1, "above");
        var arrow = fromButton(button, (Region) shown.getChildren().get(3));
        assertTrue(shown.getChildren().get(3).isVisible(), "iOS always has its arrow");
        assertEquals(button.getWidth() / 2, arrow.getCenterX(), 1, "at the node");
        assertEquals(new BoundingBox(Math.round(arrow.getMinX()), -14, 28, 12).toString(), round(arrow).toString());
    }

    @FxTest
    public void belowWithoutRoomUnderTheStatusBar() throws Exception {
        // the card fits above the button only if it covers the status bar, so it goes below
        MobileTheme.setPlatform(MobileOs.ANDROID);
        var button = button();
        var content = new VBox(button);
        content.setAlignment(Pos.TOP_CENTER);
        var root = new MobileRoot(content);
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        try {
            FxTestToolkit.runAndWait(() -> host.setSafeArea(new Insets(24, 0, 48, 0)));
            FxTestToolkit.showScene(() -> new Scene(root), 360, 800);
            var tooltip = (RichTooltip) button.getTooltip();
            tooltip.showInScene(button);
            FxTestToolkit.waitForEvents();
            double height = inScene(root).getCard().getHeight();
            tooltip.hideInScene();
            FxTestToolkit.runAndWait(() -> content.setStyle("-fx-padding: " + (height + 8 + 12) + " 0 0 0;"));
            FxTestToolkit.waitForEvents();
            tooltip.showInScene(button);
            FxTestToolkit.waitForEvents();
            assertEquals(button.getHeight() + 8, fromButton(button, inScene(root).getCard()).getMinY(), 1, "below the button");
            tooltip.hideInScene();
        } finally {
            FxTestToolkit.runAndWait(host::close);
        }
    }

    @FxTest
    public void followsItsNode() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var button = button();
            var root = page(platform, 150, button);
            var tooltip = (RichTooltip) button.getTooltip();
            tooltip.showInScene(button);
            FxTestToolkit.waitForEvents();
            var card = inScene(root).getCard();
            var placed = fromButton(button, card);
            button.getParent().setTranslateY(40);
            FxTestToolkit.waitForEvents();
            assertEquals(placed.toString(), fromButton(button, card).toString(), platform + " moved");
            button.setPrefWidth(200);
            FxTestToolkit.waitForEvents();
            var caret = fromButton(button, (Region) card.getChildren().get(3));
            assertEquals(button.getWidth() / 2, caret.getCenterX(), 1, platform + " resized");
            tooltip.hideInScene();
        }
    }

    // The Compose card grows from 0.8 around the tip of the caret. The TipKit card grows out of the tip of the arrow.
    @FxTest
    public void growsIn() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var button = button();
            var root = page(platform, 100, button);
            MotionScenes.setAnimations(button.getScene(), MobileTheme.Animations.FULL);
            ((RichTooltip) button.getTooltip()).showInScene(button);
            var card = inScene(root).getCard();
            assertTrue(scale(card) < 1, platform + " starts smaller");
            assertTrue(card.getOpacity() < 1, platform + " fades in");
            FxTestToolkit.waitForIdle();
            assertEquals(1, scale(card), 1e-9, platform.name());
            assertEquals(1, card.getOpacity(), platform.name());
        }
    }

    // The card uses the motion scheme of the theme once it is styled. The expressive spring overshoots the scale of 1.0
    // by about 2 %, the standard one not visibly.
    @FxTest
    public void growsOnTheSchemeOfItsTheme() throws Exception {
        for (var scheme : new MobileTheme.AndroidMotion[]{MobileTheme.AndroidMotion.STANDARD, MobileTheme.AndroidMotion.EXPRESSIVE}) {
            var button = button();
            var root = page(MobileOs.ANDROID, 100, button);
            MotionScenes.setAnimations(button.getScene(), MobileTheme.Animations.FULL);
            MotionScenes.setAndroidMotion(button.getScene(), scheme);
            ((RichTooltip) button.getTooltip()).showInScene(button);
            var card = inScene(root).getCard();
            double largest = 0;
            for (int frame = 0; frame < 60; frame++) {
                FxTestToolkit.advance(Duration.millis(1000 / 60.0));
                largest = Math.max(largest, scale(card));
            }
            assertEquals(scheme == MobileTheme.AndroidMotion.EXPRESSIVE, largest > 1.01, scheme + " " + largest);
            ((RichTooltip) button.getTooltip()).hideInScene();
            FxTestToolkit.waitForIdle();
        }
    }

    @FxTest
    public void staysInTheLayerWhileItLeaves() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.ANDROID, MobileOs.IOS}) {
            var button = button();
            var root = page(platform, 100, button);
            MotionScenes.setAnimations(button.getScene(), MobileTheme.Animations.FULL);
            var tooltip = (RichTooltip) button.getTooltip();
            var events = new ArrayList<String>();
            tooltip.addEventHandler(WindowEvent.WINDOW_HIDING, event -> events.add("hiding"));
            tooltip.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> events.add("hidden"));
            tooltip.showInScene(button);
            FxTestToolkit.waitForIdle();
            tooltip.hideInScene();
            var leaving = inScene(root);
            assertNotNull(leaving, platform + " shrinks and fades in the layer");
            assertTrue(leaving.isMouseTransparent(), platform + " takes no taps");
            assertEquals(List.of("hiding"), events, platform.name());
            FxTestToolkit.waitForIdle();
            assertNull(inScene(root), platform + " gone");
            assertEquals(List.of("hiding", "hidden"), events, platform.name());
        }
    }

    @FxTest
    public void showsAgainWhileItLeaves() throws Exception {
        var button = button();
        var root = page(MobileOs.IOS, 100, button);
        MotionScenes.setAnimations(button.getScene(), MobileTheme.Animations.FULL);
        var tooltip = (RichTooltip) button.getTooltip();
        tooltip.showInScene(button);
        FxTestToolkit.waitForIdle();
        tooltip.hideInScene();
        tooltip.showInScene(button);
        var shown = inScene(root);
        assertFalse(shown.isMouseTransparent(), "the new one");
        FxTestToolkit.waitForIdle();
        assertSame(shown, inScene(root));
        assertEquals(1, scale(shown.getCard()), 1e-9);
    }

    private static class Sheet extends Region implements BackClosable {

        Sheet(MobileRoot root) {
            this.root = root;
        }

        @Override
        public boolean isShowing() {
            return getParent() != null;
        }

        @Override
        public void hide() {
            root.hide(Layer.SHEET, this);
        }

        private final MobileRoot root;

    }

    // shown and released
    private static void longPress(Button button) throws Exception {
        FakeTouch.press(button);
        FxTestToolkit.waitFor(() -> inScene(MobileRoot.of(button)) != null);
        FakeTouch.release(button.getScene(), center(button).getX(), center(button).getY());
    }

    private static SceneRichTooltip inScene(MobileRoot root) {
        var shown = root.getLayer(Layer.TOOLTIP).getNodes();
        assertTrue(shown.size() <= 1, "one at a time");
        return shown.isEmpty() ? null : (SceneRichTooltip) shown.get(0);
    }

    // the bounds of the node relative to the top left corner of the button
    private static Bounds fromButton(Button button, Region node) {
        var corner = button.localToScene(0, 0);
        var bounds = Nodes.getSceneBounds(node);
        return new BoundingBox(bounds.getMinX() - corner.getX(), bounds.getMinY() - corner.getY(),
                bounds.getWidth(), bounds.getHeight());
    }

    private static Bounds round(Bounds bounds) {
        return new BoundingBox(Math.round(bounds.getMinX()), Math.round(bounds.getMinY()),
                Math.round(bounds.getWidth()), Math.round(bounds.getHeight()));
    }

    // a root at (20, 30) in a larger scene, with the nodes centered in a column that starts at the given height
    private static MobileRoot page(MobileOs platform, double top, Node... nodes) throws Exception {
        MobileTheme.setPlatform(platform);
        var content = new VBox(nodes);
        content.setAlignment(Pos.TOP_CENTER);
        content.setStyle("-fx-padding: " + top + " 0 0 0;");
        var root = new MobileRoot(content);
        FxTestToolkit.showScene(() -> {
            var frame = new StackPane(root);
            frame.setStyle("-fx-padding: 30 40 50 20;");
            return new Scene(frame);
        }, 393, 400);
        FxTestToolkit.waitForEvents();
        return root;
    }

    private static Button button() {
        var button = new Button("Help");
        button.setTooltip(new RichTooltip("Module", "A rich tooltip"));
        return button;
    }

    private static double scale(Node node) {
        return node.getLocalToParentTransform().getMxx();
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

}

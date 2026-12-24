package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import us.hebi.mobilefx.controls.MobileRoot.Layer;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A tip shows while it is eligible and counts each display. The action invalidates it. After a restart, a store
 * restores the count and the invalidation for the tip with the same id.
 *
 * @author Florian Enner
 * @since 18 Nov 2026
 */
@Tag("theme-install")
public class TipTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(MobileTheme.Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @AfterEach
    public void noStore() {
        Tip.setStore(null, null);
    }

    @FxTest
    public void countStopsAtTheMax() throws Exception {
        var button = new Button("Help");
        var root = page(button);
        var tip = tip();
        tip.setMaxDisplayCount(3);
        tip.show(new Button("Not in a scene"));
        assertFalse(tip.isShowing());
        assertEquals(0, tip.getDisplayCount(), "a node in no scene shows nothing and counts nothing");
        for (int i = 1; i <= 3; i++) {
            tip.show(button);
            FxTestToolkit.waitForEvents();
            assertNotNull(inScene(root), "show " + i);
            assertTrue(tip.isShowing());
            tip.show(button);
            assertEquals(i, tip.getDisplayCount(), "one display while it shows");
            tip.hide();
            assertNull(inScene(root));
            assertFalse(tip.isShowing());
        }
        assertFalse(tip.isEligible());
        tip.show(button);
        FxTestToolkit.waitForEvents();
        assertNull(inScene(root), "no card at the 4th show");
        assertEquals(3, tip.getDisplayCount());
    }

    @FxTest
    public void actionInvalidatesThenFires() throws Exception {
        var actions = new AtomicInteger();
        var button = new Button("Help");
        var root = page(button);
        var tip = tip();
        tip.setOnAction(event -> {
            assertTrue(tip.isInvalidated(), "invalidated first");
            assertNull(inScene(root), "and hidden");
            actions.incrementAndGet();
        });
        tip.show(button);
        FxTestToolkit.waitForEvents();
        FakeTouch.tap(inScene(root).getCard().getChildren().get(2));
        assertEquals(1, actions.get());
        assertFalse(tip.isEligible());
        tip.show(button);
        FxTestToolkit.waitForEvents();
        assertNull(inScene(root), "never again");
        assertEquals(1, tip.getDisplayCount());
    }

    @FxTest
    public void showingFollowsTheCard() throws Exception {
        var shown = new AtomicInteger();
        var hidden = new AtomicInteger();
        var button = new Button("Help");
        var root = page(button);
        MotionScenes.setAnimations(button.getScene(), MobileTheme.Animations.FULL);
        var tip = tip();
        tip.setOnShown(shown::incrementAndGet);
        tip.setOnHidden(hidden::incrementAndGet);
        tip.show(button);
        assertTrue(tip.showingProperty().get());
        assertEquals(1, shown.get(), "before its entrance motion ends");
        FxTestToolkit.waitForIdle();
        tip.show(button);
        assertEquals(1, shown.get(), "once");
        tip.hide();
        assertFalse(tip.showingProperty().get(), "false while it leaves");
        assertNotNull(inScene(root));
        assertEquals(0, hidden.get(), "not before its exit motion");
        FxTestToolkit.waitForIdle();
        assertNull(inScene(root));
        assertEquals(1, hidden.get());
    }

    @FxTest
    public void displayDisabledShowsNothing() throws Exception {
        var button = new Button("Help");
        var root = page(button);
        var tip = tip();
        tip.setDisplayEnabled(false);
        tip.show(button);
        FxTestToolkit.waitForEvents();
        assertNull(inScene(root));
        assertEquals(0, tip.getDisplayCount());
        tip.setDisplayEnabled(true);
        tip.show(button);
        FxTestToolkit.waitForEvents();
        assertNotNull(inScene(root));
        tip.hide();
    }

    @FxTest
    public void rootInNoSceneShowsNothing() {
        var button = new Button("Left its shell");
        var root = new MobileRoot(new VBox(button));
        var tip = tip();
        tip.show(button);
        assertNull(inScene(root));
        assertFalse(tip.isShowing());
        assertEquals(0, tip.getDisplayCount());
    }

    @FxTest
    public void storeRestoresCountAndInvalidation() throws Exception {
        var button = new Button("Help");
        page(button);
        Map<String, String> saved = new HashMap<>();
        saved.put("mobilefx.tip.gains", "2");
        var early = tip();
        Tip.setStore(saved::getOrDefault, saved::put);
        early.show(button);
        early.hide();
        assertEquals(1, early.getDisplayCount(), "a tip made before the store keeps its state in the instance");
        assertEquals("2", saved.get("mobilefx.tip.gains"));

        var tip = tip();
        assertEquals(2, tip.getDisplayCount());
        tip.show(button);
        tip.hide();
        assertEquals("3", saved.get("mobilefx.tip.gains"));
        tip.invalidate();
        assertEquals("3,invalidated", saved.get("mobilefx.tip.gains"));

        Map<String, String> nextStart = new HashMap<>(saved);
        Tip.setStore(nextStart::getOrDefault, nextStart::put);
        var next = tip();
        assertEquals(3, next.getDisplayCount());
        assertTrue(next.isInvalidated());
        assertFalse(next.isEligible());
    }

    private static SceneRichTooltip inScene(MobileRoot root) {
        var shown = root.getLayer(Layer.TOOLTIP).getNodes();
        assertTrue(shown.size() <= 1, "one at a time");
        return shown.isEmpty() ? null : (SceneRichTooltip) shown.get(0);
    }

    // a root at (20, 30) in a larger scene, with the nodes centered in a column 100 from its top
    private static MobileRoot page(Node... nodes) throws Exception {
        MobileTheme.setPlatform(MobileOs.IOS);
        var content = new VBox(nodes);
        content.setAlignment(Pos.TOP_CENTER);
        content.setStyle("-fx-padding: 100 0 0 0;");
        var root = new MobileRoot(content);
        FxTestToolkit.showScene(() -> {
            var frame = new StackPane(root);
            frame.setStyle("-fx-padding: 30 40 50 20;");
            return new Scene(frame);
        }, 393, 400);
        FxTestToolkit.waitForEvents();
        return root;
    }

    private static Tip tip() {
        var tip = new Tip("gains");
        tip.setTitle("Keep your gains");
        tip.setText("A tip");
        tip.setActionText("Got it");
        return tip;
    }

}

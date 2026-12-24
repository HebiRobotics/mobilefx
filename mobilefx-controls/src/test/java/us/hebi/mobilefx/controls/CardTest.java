package us.hebi.mobilefx.controls;

import javafx.geometry.Point2D;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Card: the medium radius of the platform, its padding, a border when outlined and a shadow when elevated,
 * cached while it has the shadow, a button while it has an onAction
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void computedStyles() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var filled = new Card();
                var outlined = new Card(Card.Kind.OUTLINED);
                var elevated = new Card(Card.Kind.ELEVATED);
                TimePickerTest.layOut(platform, new VBox(filled, outlined, elevated));
                double radius = platform.isIos() ? 10 : 12;
                for (Region card : new Region[]{filled, outlined, elevated}) {
                    var fill = card.getBackground().getFills().get(0);
                    assertEquals(radius, fill.getRadii().getTopLeftHorizontalRadius(), platform.name());
                    assertNotEquals(0, ((Color) fill.getFill()).getOpacity(), platform.name());
                    assertEquals(16, card.getPadding().getLeft(), platform.name());
                    assertEquals(8, ((VBox) card).getSpacing(), platform.name());
                }
                assertNull(filled.getBorder(), platform.name());
                assertNull(filled.getEffect(), platform.name());
                assertEquals(1, outlined.getBorder().getStrokes().get(0).getWidths().getTop(), platform.name());
                assertEquals(radius, outlined.getBorder().getStrokes().get(0).getRadii().getTopLeftHorizontalRadius(), platform.name());
                assertInstanceOf(DropShadow.class, elevated.getEffect(), platform.name());
            });
        }
    }

    @FxTest
    public void kindIsOneStyleClass() {
        var card = new Card(Card.Kind.OUTLINED);
        assertEquals(List.of("card", "outlined"), card.getStyleClass());
        card.setKind(Card.Kind.ELEVATED);
        assertEquals(List.of("card", "elevated"), card.getStyleClass());
        card.setKind(Card.Kind.FILLED);
        assertEquals(List.of("card"), card.getStyleClass(), "filled has no class of its own");
    }

    @FxTest
    public void cachedWhileItHasTheShadow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var filled = new Card();
                var outlined = new Card(Card.Kind.OUTLINED);
                var elevated = new Card(Card.Kind.ELEVATED);
                TimePickerTest.layOut(platform, new VBox(filled, outlined, elevated));
                assertTrue(elevated.isCache(), platform + " elevated");
                assertFalse(filled.isCache(), platform + " filled");
                assertFalse(outlined.isCache(), platform + " outlined");
                assertEquals(CacheHint.DEFAULT, elevated.getCacheHint(), platform.name());

                elevated.setKind(Card.Kind.FILLED);
                outlined.getStyleClass().add("elevated");
                FxTestToolkit.runLayoutPulse(elevated.getScene());
                assertNull(elevated.getEffect(), platform.name());
                assertFalse(elevated.isCache(), platform + " no longer elevated");
                assertTrue(outlined.isCache(), platform + " elevated by its style class");

                var cached = new Card(Card.Kind.ELEVATED);
                cached.setCache(true);
                TimePickerTest.layOut(platform, cached);
                cached.setKind(Card.Kind.FILLED);
                FxTestToolkit.runLayoutPulse(cached.getScene());
                assertTrue(cached.isCache(), "cached by the app " + platform);
            });
        }
    }

    // A card held above the hole of a native view turns off the cache for its shadow. A cache set by the app stays on.
    @FxTest
    public void uncachedWhileHeld() {
        FxTestToolkit.runAndWait(() -> {
            var view = new Region();
            var elevated = new Card(Card.Kind.ELEVATED, view);
            var appView = new Region();
            var cached = new Card(Card.Kind.ELEVATED, appView);
            cached.setCache(true);
            TimePickerTest.layOut(MobileOs.ANDROID, new VBox(elevated, cached));
            assertTrue(elevated.isCache());

            var held = CacheSuspension.suspendCaches(view);
            assertEquals(List.of(elevated), held);
            var appHeld = CacheSuspension.suspendCaches(appView);
            assertFalse(elevated.isCache(), "held");
            assertTrue(cached.isCache(), "cached by the app");
            CacheSuspension.resumeCaches(held);
            CacheSuspension.resumeCaches(appHeld);
            assertTrue(elevated.isCache(), "released");
            assertTrue(cached.isCache());
        });
    }

    @FxTest
    public void buttonWhileItHasAnAction() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var fired = new ArrayList<String>();
                var card = new Card(new Label("Spin"));
                TimePickerTest.layOut(platform, card);
                assertEquals(AccessibleRole.PARENT, card.getAccessibleRole(), platform.name());

                card.setOnAction(event -> fired.add("action"));
                assertEquals(AccessibleRole.BUTTON, card.getAccessibleRole(), platform.name());
                FakeTouch.press(card);
                FxTestToolkit.runLayoutPulse(card.getScene());
                assertEquals(2, card.getBackground().getFills().size(), platform + " pressed");
                FakeTouch.release(card.getScene(), center(card).getX(), center(card).getY());
                FxTestToolkit.runLayoutPulse(card.getScene());
                assertEquals(1, card.getBackground().getFills().size(), platform + " released");
                card.executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(List.of("action", "action"), fired, platform + " tap and a screen reader's FIRE");

                card.setOnAction(null);
                assertEquals(AccessibleRole.PARENT, card.getAccessibleRole(), platform.name());
                assertFalse(card.getProperties().containsKey(Gestures.class), platform + " gestures taken back");
                assertFalse(card.getStyleClass().contains(Gestures.TAPPABLE), platform.name());
                FakeTouch.press(card);
                FxTestToolkit.runLayoutPulse(card.getScene());
                assertEquals(1, card.getBackground().getFills().size(), platform + " no feedback without one");
                FakeTouch.release(card.getScene(), center(card).getX(), center(card).getY());
                card.executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(2, fired.size(), platform.name());

                card.setOnAction(event -> fired.add("again"));
                card.executeAccessibleAction(AccessibleAction.FIRE);
                assertEquals(List.of("action", "action", "again"), fired, platform + " a handler set again");
            });
        }
    }

    private static Point2D center(Node node) {
        var bounds = node.getLayoutBounds();
        return node.localToScene(bounds.getCenterX(), bounds.getCenterY());
    }

}

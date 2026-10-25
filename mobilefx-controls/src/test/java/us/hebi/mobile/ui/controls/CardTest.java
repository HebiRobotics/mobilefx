package us.hebi.mobile.ui.controls;

import javafx.scene.CacheHint;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Card: the medium radius of the platform, its padding, a border when outlined and a shadow when elevated,
 * cached while it has the shadow
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @TestFx
    public void computedStyles() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var filled = new Card();
                var outlined = new Card(Card.Kind.OUTLINED);
                var elevated = new Card(Card.Kind.ELEVATED);
                TimePickerTest.layOut(platform, new VBox(filled, outlined, elevated));
                double radius = platform == MobileOs.IOS ? 10 : 12;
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

    @TestFx
    public void kindIsOneStyleClass() {
        var card = new Card(Card.Kind.OUTLINED);
        assertEquals(List.of("card", "outlined"), card.getStyleClass());
        card.setKind(Card.Kind.ELEVATED);
        assertEquals(List.of("card", "elevated"), card.getStyleClass());
        card.setKind(Card.Kind.FILLED);
        assertEquals(List.of("card"), card.getStyleClass(), "filled has no class of its own");
    }

    @TestFx
    public void cachedWhileItHasTheShadow() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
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
                FxPlatform.layoutPulse(elevated.getScene());
                assertNull(elevated.getEffect(), platform.name());
                assertFalse(elevated.isCache(), platform + " no longer elevated");
                assertTrue(outlined.isCache(), platform + " elevated by its style class");

                var cached = new Card(Card.Kind.ELEVATED);
                cached.setCache(true);
                TimePickerTest.layOut(platform, cached);
                cached.setKind(Card.Kind.FILLED);
                FxPlatform.layoutPulse(cached.getScene());
                assertTrue(cached.isCache(), "cached by the app " + platform);
            });
        }
    }

}

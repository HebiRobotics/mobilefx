package us.hebi.graalvm.mobile.controls;

import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The card style class on a VBox: the medium radius of the platform, its padding, a border when
 * outlined and a shadow when elevated
 *
 * @author Florian Enner
 * @since 12 Oct 2026
 */
public class CardTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void computedStyles() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxPlatform.runAndWait(() -> {
                var filled = card();
                var outlined = card("outlined");
                var elevated = card("elevated");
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

    private static VBox card(String... variants) {
        var card = new VBox();
        card.getStyleClass().add("card");
        card.getStyleClass().addAll(variants);
        return card;
    }

}

package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The style classes small and large of buttons and toggle buttons as UIButton.Configuration's small and large sizes on
 * iOS and Compose's ExtraSmall and Medium buttons on Android, the small capsule inside the same touch target
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class ButtonSizesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @FxTest
    public void smallAndLargeCapsules() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTester.runAndWait(() -> {
                boolean ios = platform == MobileOs.IOS;
                var regular = new Button("Regular");
                var small = new Button("Small");
                small.getStyleClass().add("small");
                var large = new Button("Large");
                large.getStyleClass().add("large");
                var toggle = new ToggleButton("Toggle");
                toggle.getStyleClass().add("small");
                toggle.setSelected(true);
                var root = new VBox(regular, small, large, toggle);
                var scene = new Scene(root, 393, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.applyCss();
                root.layout();
                String name = platform.name();
                double target = ios ? 44 : 48;
                assertCapsule(regular, ios ? 34 : 40, target, name);
                assertCapsule(small, ios ? 28 : 32, target, name);
                assertCapsule(toggle, ios ? 28 : 32, target, name);
                assertCapsule(large, ios ? 50 : 56, ios ? 50 : 56, name);
                assertEquals(ios ? 15 : 14, small.getFont().getSize(), name);
                assertEquals(ios ? 17 : 16, large.getFont().getSize(), name);
                assertEquals(regular.getFont().getSize() + (ios ? 0 : 2), large.getFont().getSize(), name);
            });
        }
    }

    // UIButton.Configuration's title wraps at the word when the button gets less than its one-line width, AX5 here
    @FxTest
    public void titleWrapsInANarrowColumn() {
        FxTester.runAndWait(() -> {
            var button = new Button("Press and hold for a preview");
            var root = new VBox(button);
            var scene = new Scene(root, 200, 600);
            scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, 3.12));
            root.applyCss();
            root.applyCss();
            root.layout();
            var text = (Text) button.lookup(".text");
            assertTrue(button.getWidth() <= 200, "width " + button.getWidth());
            assertTrue(text.getLayoutBounds().getHeight() > 2 * button.getFont().getSize(), "height " + text.getLayoutBounds().getHeight());
            assertEquals(button.getText(), text.getText());
        });
    }

    // the drawn capsule, round at its ends, in the middle of the target
    private static void assertCapsule(ButtonBase button, double height, double target, String platform) {
        String name = platform + " " + button.getText();
        var capsule = Skins.drawn(button);
        assertEquals(height, capsule.getHeight(), 0.5, name);
        assertEquals(target, button.getHeight(), 0.5, name);
        assertEquals((target - height) / 2, capsule.getMinY(), 0.5, name);
        assertTrue(button.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius() >= height / 2, name);
    }

}

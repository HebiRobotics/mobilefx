package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.util.List;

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

    // the bar's text buttons keep their one line beside a long title on a 320 px screen, as the sampler's selection bar,
    // at the default text size and the largest: the bar gives them their width and squeezes the title
    @FxTest
    public void barTextButtonsStayOnOneLine() {
        FxTester.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double scale : new double[]{1, platform == MobileOs.IOS ? 3.12 : 2}) {
                    var bar = new TopAppBar("A long title for the selected items");
                    var cancel = new Button("Cancel");
                    cancel.getStyleClass().add(Styles.FLAT);
                    var delete = new Button("Delete");
                    delete.getStyleClass().add(Styles.FLAT);
                    bar.setNavigation(cancel);
                    bar.getActions().add(delete);
                    var root = new VBox(bar);
                    var scene = new Scene(root, 320, 700);
                    scene.setUserAgentStylesheet(FontScaleSheet.of(platform, scale));
                    root.applyCss();
                    root.applyCss();
                    root.layout();
                    for (Button button : new Button[]{cancel, delete}) {
                        String name = platform + " " + scale + " " + button.getText();
                        var text = (Text) button.lookup(".text");
                        var bounds = bar.sceneToLocal(button.localToScene(button.getLayoutBounds()));
                        assertTrue(button.isVisible(), name);
                        assertTrue(text.getLayoutBounds().getHeight() < 2 * button.getFont().getSize(), name + " height " + text.getLayoutBounds().getHeight());
                        assertEquals(button.prefHeight(-1), button.prefHeight(button.getWidth()), 0.5, name);
                        assertTrue(bounds.getMinY() >= -0.5 && bounds.getMaxY() <= bar.getHeight() + 0.5, name + " bounds " + bounds);
                    }
                }
            }
        });
    }

    // UIButton.Configuration.filled disabled is gray, an accent button takes the plain button's disabled fill and label
    @FxTest
    public void disabledAccentGoesGrayOnIos() {
        FxTester.runAndWait(() -> {
            var plain = new Button("Plain");
            var accent = new Button("Accent");
            accent.getStyleClass().add(Styles.ACCENT);
            var enabled = new Button("Enabled");
            enabled.getStyleClass().add(Styles.ACCENT);
            plain.setDisable(true);
            accent.setDisable(true);
            var root = new VBox(plain, accent, enabled);
            var scene = new Scene(root, 393, 400);
            scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, 1));
            root.applyCss();
            root.layout();
            assertEquals(fills(plain), fills(accent));
            assertNotEquals(fills(enabled), fills(accent));
            assertEquals(plain.getTextFill(), accent.getTextFill());
            assertEquals(1, accent.getOpacity());
        });
    }

    // the other styles take the plain button's gray too, each beats its own colors
    @FxTest
    public void disabledStylesGoGrayOnIos() {
        FxTester.runAndWait(() -> {
            var plain = disabled(null);
            var styled = List.of(disabled(Styles.TONAL), disabled(Styles.SUCCESS), disabled(Styles.DESTRUCTIVE),
                    disabled("button-outlined"), disabled(Styles.ELEVATED));
            var root = new VBox(plain);
            root.getChildren().addAll(styled);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.IOS, 1));
            root.applyCss();
            root.layout();
            for (Button button : styled) {
                assertEquals(fills(plain), fills(button), button.getText());
                assertEquals(plain.getTextFill(), button.getTextFill(), button.getText());
                assertEquals(1, button.getOpacity(), button.getText());
            }
        });
    }

    // Compose's disabled buttons: one color pair for the filled styles, another for the tonal ones, no faded button
    @FxTest
    public void disabledButtonsTakeComposeColorsOnAndroid() {
        FxTester.runAndWait(() -> {
            var plain = disabled(null);
            var tonal = disabled(Styles.TONAL);
            var accent = disabled(Styles.ACCENT);
            var success = disabled(Styles.SUCCESS);
            var destructive = disabled(Styles.DESTRUCTIVE);
            var elevated = disabled(Styles.ELEVATED);
            var enabled = new Button("Enabled");
            enabled.getStyleClass().add(Styles.ACCENT);
            var root = new VBox(plain, tonal, accent, success, destructive, elevated, enabled);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(FontScaleSheet.of(MobileOs.ANDROID, 1));
            root.applyCss();
            root.layout();
            assertEquals(fills(plain), fills(tonal));
            assertEquals(plain.getTextFill(), tonal.getTextFill());
            for (Button filled : List.of(success, destructive, elevated)) {
                assertEquals(fills(accent), fills(filled), filled.getText());
                assertEquals(accent.getTextFill(), filled.getTextFill(), filled.getText());
            }
            assertNotEquals(fills(plain), fills(accent));
            assertNotEquals(fills(enabled), fills(accent));
            for (Button button : List.of(plain, tonal, accent, success, destructive, elevated)) {
                assertEquals(1, button.getOpacity(), button.getText());
            }
        });
    }

    private static Button disabled(String style) {
        var button = new Button(style == null ? "Plain" : style);
        if (style != null) {
            button.getStyleClass().add(style);
        }
        button.setDisable(true);
        return button;
    }

    private static List<Paint> fills(Button button) {
        return button.getBackground().getFills().stream().map(BackgroundFill::getFill).toList();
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

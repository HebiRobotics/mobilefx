package us.hebi.mobilefx.controls;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuButton;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The style classes small and large of buttons and toggle buttons. On iOS they match the small and large sizes of
 * UIButton.Configuration, and on Android the ExtraSmall and Medium buttons in Compose. The small capsule sits inside
 * the same touch target.
 *
 * @author Florian Enner
 * @since 25 Oct 2026
 */
public class ButtonSizesTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @FxTest
    public void smallAndLargeCapsules() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                boolean ios = platform.isIos();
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

    // The title of a UIButton.Configuration wraps at the word when the button gets less than its one-line width. The
    // text size here is AX5.
    @FxTest
    public void titleWrapsInANarrowColumn() {
        FxTestToolkit.runAndWait(() -> {
            var button = new Button("Press and hold for a preview");
            var root = new VBox(button);
            var scene = new Scene(root, 200, 600);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 3.12));
            root.applyCss();
            root.applyCss();
            root.layout();
            var text = (Text) button.lookup(".text");
            assertTrue(button.getWidth() <= 200, "width " + button.getWidth());
            assertTrue(text.getLayoutBounds().getHeight() > 2 * button.getFont().getSize(), "height " + text.getLayoutBounds().getHeight());
            assertEquals(button.getText(), text.getText());
        });
    }

    // Text buttons in a bar stay on one line next to a long title, at the default and the largest text size. The bar
    // gives them their full width and squeezes the title. 320 px is a narrow screen.
    @FxTest
    public void barTextButtonsStayOnOneLine() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (double scale : new double[]{1, platform.isIos() ? 3.12 : 2}) {
                    var bar = new TopAppBar("A long title for the selected items");
                    var cancel = new Button("Cancel");
                    cancel.getStyleClass().add(Styles.FLAT);
                    var delete = new Button("Delete");
                    delete.getStyleClass().add(Styles.FLAT);
                    bar.setNavigationIcon(cancel);
                    bar.getActions().add(delete);
                    var root = new VBox(bar);
                    var scene = new Scene(root, 320, 700);
                    scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, scale));
                    root.applyCss();
                    root.applyCss();
                    root.layout();
                    for (Button button : new Button[]{cancel, delete}) {
                        String name = platform + " " + scale + " " + button.getText();
                        var text = (Text) button.lookup(".text");
                        var bounds = bar.sceneToLocal(Nodes.getSceneBounds(button));
                        assertTrue(button.isVisible(), name);
                        assertTrue(text.getLayoutBounds().getHeight() < 2 * button.getFont().getSize(), name + " height " + text.getLayoutBounds().getHeight());
                        assertEquals(button.prefHeight(-1), button.prefHeight(button.getWidth()), 0.5, name);
                        assertTrue(bounds.getMinY() >= -0.5 && bounds.getMaxY() <= bar.getHeight() + 0.5, name + " bounds " + bounds);
                    }
                }
            }
        });
    }

    // a disabled UIButton.Configuration.filled is gray, so a disabled accent button has the fill and label of a
    // disabled plain button
    @FxTest
    public void disabledAccentGoesGrayOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var plain = new Button("Plain");
            var accent = new Button("Accent");
            accent.getStyleClass().add(Styles.ACCENT);
            var enabled = new Button("Enabled");
            enabled.getStyleClass().add(Styles.ACCENT);
            plain.setDisable(true);
            accent.setDisable(true);
            var root = new VBox(plain, accent, enabled);
            var scene = new Scene(root, 393, 400);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 1));
            root.applyCss();
            root.layout();
            assertEquals(fills(plain), fills(accent));
            assertNotEquals(fills(enabled), fills(accent));
            assertEquals(plain.getTextFill(), accent.getTextFill());
            assertEquals(1, accent.getOpacity());
        });
    }

    // the gray of a disabled plain button also overrides the colors of the other styles
    @FxTest
    public void disabledStylesGoGrayOnIos() {
        FxTestToolkit.runAndWait(() -> {
            var plain = disabled(null);
            var styled = List.of(disabled(Styles.TONAL), disabled(Styles.SUCCESS), disabled(Styles.DESTRUCTIVE),
                    disabled("outlined"), disabled(Styles.ELEVATED), disabled("accent outlined"),
                    disabled("success outlined"), disabled("destructive outlined"));
            var root = new VBox(plain);
            root.getChildren().addAll(styled);
            var scene = new Scene(root, 393, 600);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.IOS, 1));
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
        FxTestToolkit.runAndWait(() -> {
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
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 1));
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

    // combinations such as "accent outlined" look like a disabled outlined or flat button
    @FxTest
    public void disabledCombinationsTakeTheirLook() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var outlined = disabled("outlined");
                var flat = disabled(Styles.FLAT);
                var outlinedCombos = List.of(disabled("accent outlined"), disabled("success outlined"),
                        disabled("destructive outlined"));
                var flatCombos = List.of(disabled("accent flat"), disabled("success flat"), disabled("destructive flat"));
                var root = new VBox(outlined, flat);
                root.getChildren().addAll(outlinedCombos);
                root.getChildren().addAll(flatCombos);
                var scene = new Scene(root, 393, 800);
                scene.setUserAgentStylesheet(FontScaleStylesheet.of(platform, 1));
                root.applyCss();
                root.layout();
                for (Button button : outlinedCombos) {
                    String name = platform + " " + button.getText();
                    assertEquals(fills(outlined), fills(button), name);
                    assertEquals(outlined.getTextFill(), button.getTextFill(), name);
                }
                for (Button button : flatCombos) {
                    String name = platform + " " + button.getText();
                    assertEquals(fills(flat), fills(button), name);
                    assertEquals(flat.getTextFill(), button.getTextFill(), name);
                }
            }
        });
    }

    // Compose's disabled outlined button keeps a 1 dp outline in outlineVariant at 0.1 around its capsule, at the size
    // of the same filled button
    @FxTest
    public void disabledOutlinedKeepsItsOutlineOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var outlined = List.of(disabled("outlined"), disabled("accent outlined"),
                    disabled("outlined small"), disabled("outlined large"));
            var filled = List.of(disabled(null), disabled(Styles.ACCENT), disabled(Styles.SMALL), disabled(Styles.LARGE));
            var root = new VBox();
            root.getChildren().addAll(outlined);
            root.getChildren().addAll(filled);
            var scene = new Scene(root, 393, 800);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 1));
            root.applyCss();
            root.layout();
            for (int i = 0; i < outlined.size(); i++) {
                var button = outlined.get(i);
                String name = button.getText();
                assertNotNull(button.getBorder(), name);
                assertEquals(1, button.getBorder().getStrokes().size(), name);
                var stroke = button.getBorder().getStrokes().get(0);
                assertEquals(Color.rgb(202, 196, 208, 0.1), stroke.getTopStroke(), name);
                assertEquals(1, stroke.getWidths().getTop(), name);
                assertEquals(button.getBackground().getFills().get(0).getInsets(), stroke.getInsets(), name);
                assertEquals(filled.get(i).getInsets(), button.getInsets(), name);
                assertEquals(filled.get(i).getHeight(), button.getHeight(), name);
            }
        });
    }

    // Compose's outlined button draws a 1 dp outline in outlineVariant around its capsule, at the size of the plain button
    @FxTest
    public void outlinedHasItsOutlineOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var outlined = List.of(button("outlined"), button("accent outlined"),
                    button("outlined small"), button("outlined large"));
            var plain = List.of(button(null), button(Styles.ACCENT), button(Styles.SMALL), button(Styles.LARGE));
            var root = new VBox();
            root.getChildren().addAll(outlined);
            root.getChildren().addAll(plain);
            var scene = new Scene(root, 393, 800);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 1));
            root.applyCss();
            root.layout();
            for (int i = 0; i < outlined.size(); i++) {
                var button = outlined.get(i);
                String name = button.getText();
                assertNotNull(button.getBorder(), name);
                assertEquals(1, button.getBorder().getStrokes().size(), name);
                var stroke = button.getBorder().getStrokes().get(0);
                assertEquals(Color.rgb(202, 196, 208), stroke.getTopStroke(), name);
                assertEquals(1, stroke.getWidths().getTop(), name);
                assertEquals(button.getBackground().getFills().get(0).getInsets(), stroke.getInsets(), name);
                assertEquals(plain.get(i).getInsets(), button.getInsets(), name);
                assertEquals(plain.get(i).getHeight(), button.getHeight(), name);
            }
        });
    }

    // the menu buttons' outline, at the size of the plain menu button with the same text
    @FxTest
    public void outlinedMenuButtonsHaveTheOutlineOnAndroid() {
        FxTestToolkit.runAndWait(() -> {
            var outlined = List.<ButtonBase>of(new MenuButton("Menu"), new SplitMenuButton());
            var plain = List.<ButtonBase>of(new MenuButton("Menu"), new SplitMenuButton());
            for (var button : outlined) {
                button.getStyleClass().add("outlined");
            }
            ((SplitMenuButton) outlined.get(1)).setText("Split");
            ((SplitMenuButton) plain.get(1)).setText("Split");
            var root = new VBox();
            root.getChildren().addAll(outlined);
            root.getChildren().addAll(plain);
            var scene = new Scene(root, 393, 800);
            scene.setUserAgentStylesheet(FontScaleStylesheet.of(MobileOs.ANDROID, 1));
            root.applyCss();
            root.layout();
            for (int i = 0; i < outlined.size(); i++) {
                var button = outlined.get(i);
                String name = button.getClass().getSimpleName();
                assertNotNull(button.getBorder(), name);
                assertEquals(1, button.getBorder().getStrokes().size(), name);
                var stroke = button.getBorder().getStrokes().get(0);
                assertEquals(Color.rgb(202, 196, 208), stroke.getTopStroke(), name);
                assertEquals(1, stroke.getWidths().getTop(), name);
                assertEquals(button.getBackground().getFills().get(0).getInsets(), stroke.getInsets(), name);
                assertEquals(plain.get(i).getInsets(), button.getInsets(), name);
                assertEquals(plain.get(i).getHeight(), button.getHeight(), name);
                assertEquals(plain.get(i).getWidth(), button.getWidth(), name);
            }
        });
    }

    private static Button button(String style) {
        var button = new Button(style == null ? "Plain" : style);
        if (style != null) {
            button.getStyleClass().addAll(style.split(" "));
        }
        return button;
    }

    // On iOS, outlined, elevated, and plain buttons have a gray fill like the bordered and gray styles of
    // UIButton.Configuration. On Android the fill stays the surface color.
    @FxTest
    public void outlinedIsBorderedOnIos() {
        FxTestToolkit.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                boolean ios = platform.isIos();
                var outlined = new Button("Outlined");
                outlined.getStyleClass().add("outlined");
                var elevated = new Button("Elevated");
                elevated.getStyleClass().add(Styles.ELEVATED);
                var plain = new Button("Plain");
                var toggle = new ToggleButton("Toggle");
                var menu = new MenuButton("Menu");
                var split = new SplitMenuButton();
                var fill = new Region();
                fill.setStyle("-fx-background-color: " + (ios ? "-color-button-gray-fill" : "-color-surface"));
                var label = new Region();
                label.setStyle("-fx-background-color: " + (ios ? "-color-on-surface" : "-color-on-surface-variant"));
                var root = new VBox(outlined, elevated, plain, toggle, menu, split, fill, label);
                var scene = new Scene(root, 393, 400);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                root.applyCss();
                root.layout();
                var fills = fills(outlined);
                assertEquals(fills(fill).get(0), fills.get(fills.size() - 1), platform.name());
                assertEquals(fills(label).get(0), outlined.getTextFill(), platform.name());
                assertNotEquals(Color.TRANSPARENT, fills.get(fills.size() - 1), platform.name());
                if (ios) {
                    assertEquals(fills(fill).get(0), fills(elevated).get(fills(elevated).size() - 1));
                    assertEquals(fills(label).get(0), elevated.getTextFill());
                    for (var gray : List.<Region>of(plain, toggle, menu, split)) {
                        assertEquals(fills(fill).get(0), fills(gray).get(fills(gray).size() - 1), gray.getClass().getSimpleName());
                    }
                    for (var gray : List.of(plain, toggle, menu)) {
                        assertEquals(fills(label).get(0), ((Labeled) gray).getTextFill(), gray.getClass().getSimpleName());
                    }
                }
            }
        });
    }

    private static Button disabled(String style) {
        var button = new Button(style == null ? "Plain" : style);
        if (style != null) {
            button.getStyleClass().addAll(style.split(" "));
        }
        button.setDisable(true);
        return button;
    }

    private static List<Paint> fills(Region button) {
        return button.getBackground().getFills().stream().map(BackgroundFill::getFill).toList();
    }

    // the drawn capsule, round at its ends, in the middle of the target
    private static void assertCapsule(ButtonBase button, double height, double target, String platform) {
        String name = platform + " " + button.getText();
        var capsule = Skins.getDrawnBounds(button);
        assertEquals(height, capsule.getHeight(), 0.5, name);
        assertEquals(target, button.getHeight(), 0.5, name);
        assertEquals((target - height) / 2, capsule.getMinY(), 0.5, name);
        assertTrue(button.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius() >= height / 2, name);
    }

}

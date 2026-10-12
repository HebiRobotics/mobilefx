package us.hebi.graalvm.mobile.controls;

import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The caret in the tint on both platforms, Android's floating label from the prompt text, and the
 * phones' dot for a password
 *
 * @author Florian Enner
 * @since 11 Oct 2026
 */
public class TextSkinsTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void caretInTheTint() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var field = new TextField("text");
                var password = new PasswordField();
                var area = new TextArea("text");
                layOut(platform, field, password, area);
                Color accent = Color.web(platform == MobileOs.IOS ? "#007aff" : "#6750a4");
                for (TextInputControl control : new TextInputControl[]{field, password, area}) {
                    var caret = (Path) control.lookup(".caret");
                    assertNotNull(caret, platform + " " + control);
                    assertEquals(accent, caret.getFill(), platform + " " + control);
                    assertEquals(accent, caret.getStroke(), platform + " " + control);
                }
            }
        });
    }

    @Test
    public void labelFloatsOnFocusAndText() throws Exception {
        FxPlatform.runAndWait(() -> {
            var field = new TextField();
            field.setPromptText("Name");
            layOut(MobileOs.ANDROID, field);
            assertInstanceOf(MaterialTextFieldSkin.class, field.getSkin());
            var label = (Label) field.lookup(".floating-label");
            assertEquals("Name", label.getText());
            assertEquals(1, label.getScaleX());
            assertEquals(0, label.getTranslateY());
            field.setText("Ada");
            assertEquals(0.75, label.getScaleX());
            assertEquals(0, label.getBoundsInParent().getCenterY(), 0.5, "on the outline");
            assertEquals(field.snappedLeftInset() - label.snappedLeftInset(), label.getBoundsInParent().getMinX(), 0.5,
                    "from the left edge");
            field.setText("");
            assertEquals(1, label.getScaleX());
        });
    }

    @Test
    public void iosKeepsThePrompt() throws Exception {
        FxPlatform.runAndWait(() -> {
            var field = new TextField();
            field.setPromptText("Name");
            layOut(MobileOs.IOS, field);
            assertInstanceOf(CaretTextFieldSkin.class, field.getSkin());
            assertFalse(field.getSkin() instanceof MaterialTextFieldSkin);
            assertNull(field.lookup(".floating-label"));
        });
    }

    @Test
    public void passwordMaskedWithThePhonesDot() throws Exception {
        FxPlatform.runAndWait(() -> {
            for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                var password = new PasswordField();
                password.setText("abc");
                var field = new TextField("a\u25cfb");
                layOut(platform, password, field);
                assertEquals("\u2022\u2022\u2022", ((Text) password.lookup(".text")).getText(), platform.name());
                assertEquals("a\u25cfb", ((Text) field.lookup(".text")).getText(), platform + " a text field shows its text");
            }
        });
    }

    private static void layOut(MobileOs platform, TextInputControl... controls) {
        var root = new VBox(controls);
        var scene = new Scene(root, 300, 400);
        scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
        scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
        // the label jumps
        scene.getPreferences().setReducedMotion(true);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
    }

}

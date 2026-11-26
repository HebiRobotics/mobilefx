package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Android's Show passwords as Compose's TextObfuscationMode.System: the last typed character for 1.5 s, restarted by
 * the next, hidden by any other edit and on focus loss
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class PasswordRevealTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTester.startOrAttach();
    }

    @BeforeEach
    public void setUp() {
        host = FxTester.runAndWait(FakeHost::install);
        FxTester.runAndWait(() -> ControlClock.step(true));
    }

    @AfterEach
    public void tearDown() {
        FxTester.runAndWait(() -> {
            ControlClock.step(false);
            host.close();
        });
    }

    @Test
    public void showsTheLastTypedCharacterFor1500Ms() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("a");
            assertEquals("a", shown(password));
            ControlClock.advance(1_000_000_000L);
            password.replaceSelection("b");
            assertEquals("•b", shown(password));
            ControlClock.advance(1_000_000_000L);
            assertEquals("•b", shown(password), "restarted by the second");
            ControlClock.advance(500_000_000L);
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void masksAtOnceWithoutTheSetting() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(false);
            password.replaceSelection("a");
            password.replaceSelection("b");
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void masksAtOnceWithoutASource() throws Exception {
        // the desktop and kiosk: no host sets Show passwords
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            password.replaceSelection("a");
            assertEquals("•", shown(password));
        });
    }

    @Test
    public void masksAtOnceOnIos() throws Exception {
        var password = show(MobileOs.IOS, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("a");
            assertEquals("•", shown(password));
        });
    }

    @Test
    public void appTurnsItOff() throws Exception {
        var password = show(MobileOs.ANDROID, ".password-field { -mobile-reveal-last-typed: false; }");
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("a");
            password.replaceSelection("b");
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void severalCharactersAtOnceHide() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("ab");
            assertEquals("••", shown(password), "a paste");
            password.replaceSelection("c");
            assertEquals("••c", shown(password));
            password.selectRange(0, 1);
            password.replaceSelection("d");
            assertEquals("d••", shown(password), "a selection replaced by one");
            password.replaceSelection("😀");
            assertEquals("•😀••", shown(password), "one grapheme of two units");
            password.deletePreviousChar();
            assertEquals("•".repeat(password.getLength()), shown(password), "a delete");
        });
    }

    @Test
    public void showsOneGrapheme() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("🇩🇪");
            assertEquals("🇩🇪", shown(password), "a flag of two code points");
            password.replaceSelection("é");
            assertEquals("••••é", shown(password), "a letter with its mark");
            password.replaceSelection("a");
            password.replaceSelection("́");
            assertEquals("•".repeat(password.getLength()), shown(password), "a mark onto the letter before");
        });
    }

    @Test
    public void focusLossHides() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTester.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("a");
            assertEquals("a", shown(password));
            password.getScene().getRoot().getChildrenUnmodifiable().get(1).requestFocus();
            assertEquals("•", shown(password));
        });
    }

    private static String shown(PasswordField password) {
        return ((Text) password.lookup(".text")).getText();
    }

    // focused, beside a button that can take the focus
    private static PasswordField show(MobileOs platform, String css) throws Exception {
        var password = FxTester.runAndWait(PasswordField::new);
        FxTester.showScene(() -> {
            var scene = new Scene(new VBox(password, new Button("Other")), 300, 400);
            scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
            if (css != null) {
                scene.getStylesheets().add("data:text/css;base64,"
                        + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8)));
            }
            scene.getPreferences().setColorScheme(ColorScheme.LIGHT);
            scene.getPreferences().setReducedMotion(true);
            return scene;
        }, 300, 400);
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> {
            password.requestFocus();
            password.applyCss();
            assertTrue(password.isFocused());
        });
        return password;
    }

    private FakeHost host;

}

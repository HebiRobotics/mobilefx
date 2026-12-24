package us.hebi.mobilefx.controls;

import javafx.application.ColorScheme;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * With the Android setting Show passwords, the last typed character shows for 1.5 s, like TextObfuscationMode.System in
 * Compose. The next character restarts the time. Any other edit and losing the focus hide it. iOS does the same, except
 * for a character typed over a selection.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class PasswordRevealTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxTestToolkit.ensureStarted();
    }

    @BeforeEach
    public void setUp() {
        host = FxTestToolkit.runAndWait(FakeHost::install);
        FxTestToolkit.runAndWait(() -> ControlClock.setMode(ControlClock.Mode.MANUAL));
    }

    @AfterEach
    public void tearDown() {
        FxTestToolkit.runAndWait(() -> {
            ControlClock.setMode(ControlClock.Mode.SYSTEM);
            host.close();
        });
    }

    @Test
    public void showsTheLastTypedCharacterFor1500Ms() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "a");
            assertEquals("a", shown(password));
            ControlClock.advance(1_000_000_000L);
            type(password, "b");
            assertEquals("•b", shown(password));
            ControlClock.advance(1_000_000_000L);
            assertEquals("•b", shown(password), "restarted by the second");
            ControlClock.advance(500_000_000L);
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void retypingAtTheSameIndexKeepsTheTimer() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "a");
            ControlClock.advance(1_000_000_000L);
            password.selectRange(0, 1);
            type(password, "b");
            assertEquals("b", shown(password));
            ControlClock.advance(500_000_000L);
            assertEquals("•", shown(password), "hidden 1.5 s after the a");
            password.selectRange(0, 1);
            type(password, "c");
            assertEquals("c", shown(password), "restarted after the hide");
            ControlClock.advance(1_499_000_000L);
            assertEquals("c", shown(password));
            ControlClock.advance(1_000_000L);
            assertEquals("•", shown(password));
        });
    }

    @Test
    public void masksAtOnceWithoutTheSetting() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(false);
            type(password, "a");
            type(password, "b");
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void masksAtOnceWithoutASource() throws Exception {
        // without mobilefx-host no one sets Show passwords
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            type(password, "a");
            assertEquals("•", shown(password));
        });
    }

    @Test
    public void iosShowsTheLastTypedButNotOverASelection() throws Exception {
        var password = show(MobileOs.IOS, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "a");
            assertEquals("a", shown(password));
            ControlClock.advance(1_499_000_000L);
            assertEquals("a", shown(password));
            ControlClock.advance(1_000_000L);
            assertEquals("•", shown(password));
            type(password, "b");
            password.selectAll();
            type(password, "x");
            assertEquals("•", shown(password), "typed over a selection");
        });
    }

    @Test
    public void appTurnsItOff() throws Exception {
        var password = show(MobileOs.ANDROID, ".password-field { -mobile-reveal-last-typed: false; }");
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "a");
            type(password, "b");
            assertEquals("••", shown(password));
        });
    }

    @Test
    public void severalCharactersAtOnceHide() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "ab");
            assertEquals("••", shown(password), "two at once");
            type(password, "c");
            assertEquals("••c", shown(password));
            password.selectRange(0, 1);
            type(password, "d");
            assertEquals("d••", shown(password), "a selection replaced by one");
            type(password, "😀");
            assertEquals("•😀••", shown(password), "one grapheme of two units");
            password.deletePreviousChar();
            assertEquals("•".repeat(password.getLength()), shown(password), "a delete");
        });
    }

    @Test
    public void showsOneGrapheme() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "🇩🇪");
            assertEquals("🇩🇪", shown(password), "a flag of two code points");
            type(password, "é");
            assertEquals("••••é", shown(password), "a letter with its mark");
            int before = password.getLength();
            type(password, "👩🏽‍💻");
            assertEquals("•".repeat(before) + "👩🏽‍💻", shown(password), "a ZWJ sequence with a skin tone");
            type(password, "a");
            type(password, "́");
            assertEquals("•".repeat(password.getLength()), shown(password), "a mark onto the letter before");
        });
    }

    @Test
    public void focusLossHides() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            type(password, "a");
            assertEquals("a", shown(password));
            password.getScene().getRoot().getChildrenUnmodifiable().get(1).requestFocus();
            assertEquals("•", shown(password));
        });
    }

    @Test
    public void onlyTypedInputShows() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            password.replaceSelection("a");
            assertEquals("•", shown(password), "replaceSelection");
            password.setText("b");
            assertEquals("•", shown(password), "setText");
            password.end();
            type(password, "c");
            password.deletePreviousChar();
            password.undo();
            assertEquals("••", shown(password), "undo");
            password.end();
            Event.fireEvent(password, new KeyEvent(KeyEvent.KEY_TYPED, "d", "", KeyCode.UNDEFINED, false, false, false, false));
            assertEquals("••d", shown(password), "a key");
        });
    }

    @Test
    public void aNewSkinStillShows() throws Exception {
        var password = show(MobileOs.ANDROID, null);
        FxTestToolkit.runAndWait(() -> {
            host.setShowPasswords(true);
            password.setSkin(new CaretTextFieldSkin(password));
            password.applyCss();
            type(password, "a");
            assertEquals("a", shown(password));
        });
    }

    // same as ControlText in mobilefx-host, which commits the text typed on the keyboard
    private static void type(PasswordField password, String committed) {
        Event.fireEvent(password, new InputMethodEvent(password, password, InputMethodEvent.INPUT_METHOD_TEXT_CHANGED,
                List.of(), committed, -1));
    }

    private static String shown(PasswordField password) {
        return ((Text) password.lookup(".text")).getText();
    }

    // focused, beside a button that can take the focus
    private static PasswordField show(MobileOs platform, String css) throws Exception {
        var password = FxTestToolkit.runAndWait(PasswordField::new);
        FxTestToolkit.showScene(() -> {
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
        FxTestToolkit.waitForEvents();
        FxTestToolkit.runAndWait(() -> {
            password.requestFocus();
            password.applyCss();
            assertTrue(password.isFocused());
        });
        return password;
    }

    private FakeHost host;

}

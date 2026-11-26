package us.hebi.mobilefx.sampler.apps.signin;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTester;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Sign in demo: Continue waits for a plausible email, 000000 signs in and any other code shows the error, the resend countdown
 * ends in a button and leaves the scene at rest, and Start over returns to an empty first step
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
public class SignInAppTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        FxTester.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTester.runAndWait(() -> {
            MobileTheme.setAppearance(Appearance.SYSTEM);
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    // back to the first page, so that no code page's countdown runs on into the next test class
    @AfterEach
    public void leave() {
        FxTester.runAndWait(() -> {
            for (Shell shell : shown) {
                while (shell.back()) {
                }
            }
            shown.clear();
        });
    }

    @Test
    public void continueNamesAnImplausibleEmail() throws Exception {
        var shell = show();
        FxTester.runAndWait(() -> {
            var page = (EmailPage) shell.getCurrentPage();
            assertEquals(EmailPage.DEMO_EMAIL, page.getEmail().getText());
            assertFalse(page.getProceed().isDisabled(), "the demo's email continues");
            page.getEmail().setText("");
            assertTrue(page.getProceed().isDisabled(), "disabled while empty");
            page.getEmail().setText("  ");
            assertTrue(page.getProceed().isDisabled(), "disabled while blank");
            for (String text : new String[]{"anna", "anna@", "anna@hebi", "anna@hebi.u", "an na@hebi.us"}) {
                page.getEmail().setText(text);
                assertFalse(page.getProceed().isDisabled(), text);
                page.getProceed().fire();
                assertSame(page, shell.getCurrentPage(), text);
                assertNotNull(page.getEmail().getProblem(), text);
            }
            page.getEmail().setText(" anna@hebirobotics.com ");
            assertNull(page.getEmail().getProblem(), "cleared on an edit");
            page.getProceed().fire();
            assertInstanceOf(CodePage.class, shell.getCurrentPage());
        });
    }

    @Test
    public void theDemoCodeSignsInAndStartOverRestoresTheDemoEmail() throws Exception {
        var shell = show();
        var code = FxTester.runAndWait(() -> toCode(shell));
        FxTester.runAndWait(() -> {
            assertTrue(code.getCode().getField().isFocused(), "the keyboard up");
            assertTrue(code.getVerify().isDisabled());
            code.getCode().getField().setText("000000");
            var done = assertInstanceOf(DonePage.class, shell.getCurrentPage());
            done.getStartOver().fire();
            var email = assertInstanceOf(EmailPage.class, shell.getCurrentPage());
            assertEquals(EmailPage.DEMO_EMAIL, email.getEmail().getText());
            assertFalse(email.getProceed().isDisabled());
        });
    }

    // the used code is no step to go back to
    @Test
    public void backFromTheWelcomeIsTheFirstStep() throws Exception {
        var shell = show();
        var code = FxTester.runAndWait(() -> toCode(shell));
        FxTester.runAndWait(() -> {
            code.getCode().getField().setText("000000");
            assertInstanceOf(DonePage.class, shell.getCurrentPage());
            assertTrue(shell.back());
            assertInstanceOf(EmailPage.class, shell.getCurrentPage());
        });
    }

    @Test
    public void aWrongCodeShowsTheErrorAndStays() throws Exception {
        var shell = show();
        var code = FxTester.runAndWait(() -> toCode(shell));
        FxTester.runAndWait(() -> {
            assertFalse(code.getProblem().isVisible());
            code.getCode().getField().setText("481516");
            assertSame(code, shell.getCurrentPage());
            assertTrue(code.getCode().isInvalid());
            assertTrue(code.getProblem().isVisible(), "the message under the boxes");
            code.getCode().getField().setText("48151");
            assertFalse(code.getProblem().isVisible(), "gone on the next edit");
            assertTrue(shell.back());
            assertInstanceOf(EmailPage.class, shell.getCurrentPage());
        });
    }

    @FxTest
    public void theCountdownEndsInSendAgain() throws Exception {
        var shell = show();
        var code = toCode(shell);
        assertEquals("Send again in 0:30", code.getCountdown().getText());
        assertFalse(code.getResend().isVisible());
        FxTester.advance(Duration.seconds(1.1));
        assertEquals("Send again in 0:29", code.getCountdown().getText());
        FxTester.advance(Duration.seconds(29));
        assertFalse(code.getCountdown().isVisible());
        assertTrue(code.getResend().isVisible());
        FxTester.settle(shell.getScene());
        code.getResend().fire();
        assertEquals("Send again in 0:30", code.getCountdown().getText());
        assertTrue(code.getCountdown().isVisible());
    }

    @Test
    public void snapshotTheCodeStep() throws Exception {
        try (var frozen = FxTester.freezeMotion(); var snapshots = SnapshotWriter.toDirectory(DIRECTORY)) {
            snapshots.setScale(1);
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTester.useTheme(platform, scheme);
                    var shell = show();
                    FxTester.runAndWait(() -> toCode(shell).getCode().getField().setText("4815"));
                    FxTester.waitForEvents();
                    String name = "signin-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTester.runAndWait(() -> snapshots.write(name, shell.getScene().getRoot()));
                }
            }
        } finally {
            FxTester.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static Shell show() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new EmailPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        shown.add(shell);
        return shell;
    }

    private static CodePage toCode(Shell shell) {
        var email = (EmailPage) shell.getCurrentPage();
        email.getEmail().setText("anna@hebirobotics.com");
        email.getProceed().fire();
        return (CodePage) shell.getCurrentPage();
    }

    private static final Path DIRECTORY = Path.of("target", "snapshots", "apps");
    private static final List<Shell> shown = new ArrayList<>();

}

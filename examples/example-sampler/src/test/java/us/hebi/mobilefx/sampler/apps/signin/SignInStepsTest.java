package us.hebi.mobilefx.sampler.apps.signin;

import javafx.application.ColorScheme;
import javafx.util.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.SnapshotWriter;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTest;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Sign in demo. Continue needs a plausible email. The code 000000 signs in, and any other code shows the error. The
 * resend countdown ends in a button and leaves the scene at rest. Start over returns to the first step with the demo
 * email.
 *
 * @author Florian Enner
 * @since 17 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class SignInStepsTest {

    // back to the first page, so the countdown of a code page does not run on into the next test class
    @AfterEach
    public void hideWaitingSnackbars() {
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            var page = (EmailPage) shell.getCurrentPage();
            assertEquals(EmailPage.DEMO_EMAIL, page.getEmail().getText());
            assertFalse(page.getProceed().isDisabled(), "the demo's email continues");
            page.getEmail().setText("");
            assertTrue(page.getProceed().isDisabled(), "disabled while empty");
            page.getEmail().setText("  ");
            assertTrue(page.getProceed().isDisabled(), "disabled while blank");
            for (String text : new String[]{"anna", "anna@", "anna@example", "anna@example.c", "an na@example.com"}) {
                page.getEmail().setText(text);
                assertFalse(page.getProceed().isDisabled(), text);
                page.getProceed().fire();
                assertSame(page, shell.getCurrentPage(), text);
                assertNotNull(page.getEmail().getProblem(), text);
            }
            page.getEmail().setText(" anna@example.com ");
            assertNull(page.getEmail().getProblem(), "cleared on an edit");
            page.getProceed().fire();
            assertInstanceOf(CodePage.class, shell.getCurrentPage());
        });
    }

    @Test
    public void theDemoCodeSignsInAndStartOverRestoresTheDemoEmail() throws Exception {
        var shell = show();
        var code = FxTestToolkit.runAndWait(() -> toCode(shell));
        FxTestToolkit.runAndWait(() -> {
            assertTrue(code.getCode().getEditor().isFocused(), "the keyboard up");
            assertTrue(code.getVerify().isDisabled());
            code.getCode().getEditor().setText("000000");
            var done = assertInstanceOf(DonePage.class, shell.getCurrentPage());
            done.getStartOver().fire();
            var email = assertInstanceOf(EmailPage.class, shell.getCurrentPage());
            assertEquals(EmailPage.DEMO_EMAIL, email.getEmail().getText());
            assertFalse(email.getProceed().isDisabled());
        });
    }

    // back skips the page with the used code
    @Test
    public void backFromTheWelcomeIsTheFirstStep() throws Exception {
        var shell = show();
        var code = FxTestToolkit.runAndWait(() -> toCode(shell));
        FxTestToolkit.runAndWait(() -> {
            code.getCode().getEditor().setText("000000");
            assertInstanceOf(DonePage.class, shell.getCurrentPage());
            assertTrue(shell.back());
            assertInstanceOf(EmailPage.class, shell.getCurrentPage());
        });
    }

    @Test
    public void aWrongCodeShowsTheErrorAndStays() throws Exception {
        var shell = show();
        var code = FxTestToolkit.runAndWait(() -> toCode(shell));
        FxTestToolkit.runAndWait(() -> {
            assertFalse(code.getProblem().isVisible());
            code.getCode().getEditor().setText("481516");
            assertSame(code, shell.getCurrentPage());
            assertTrue(code.getCode().isInvalid());
            assertTrue(code.getProblem().isVisible(), "the message under the boxes");
            code.getCode().getEditor().setText("48151");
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
        FxTestToolkit.advance(Duration.seconds(1.1));
        assertEquals("Send again in 0:29", code.getCountdown().getText());
        FxTestToolkit.advance(Duration.seconds(29));
        assertFalse(code.getCountdown().isVisible());
        assertTrue(code.getResend().isVisible());
        FxTestToolkit.waitForIdle(shell.getScene());
        code.getResend().fire();
        assertEquals("Send again in 0:30", code.getCountdown().getText());
        assertTrue(code.getCountdown().isVisible());
    }

    @Test
    public void snapshotTheCodeStep() throws Exception {
        try (var frozen = FxTestToolkit.freezeMotion(); var snapshots = SnapshotWriter.toDirectory(DIRECTORY)) {
            snapshots.setScale(1);
            for (var platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
                for (var scheme : new ColorScheme[]{ColorScheme.LIGHT, ColorScheme.DARK}) {
                    FxTestToolkit.useTheme(platform, scheme);
                    var shell = show();
                    FxTestToolkit.runAndWait(() -> toCode(shell).getCode().getEditor().setText("4815"));
                    FxTestToolkit.waitForEvents();
                    String name = "signin-" + platform.name().toLowerCase() + "-" + scheme.name().toLowerCase();
                    FxTestToolkit.runAndWait(() -> snapshots.write(name, shell.getScene().getRoot()));
                }
            }
        } finally {
            FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        }
    }

    private static Shell show() throws Exception {
        var shell = SamplerTests.show(() -> new Shell(new EmailPage()), 393, 852);
        shown.add(shell);
        return shell;
    }

    private static CodePage toCode(Shell shell) {
        var email = (EmailPage) shell.getCurrentPage();
        email.getEmail().setText("anna@example.com");
        email.getProceed().fire();
        return (CodePage) shell.getCurrentPage();
    }

    private static final Path DIRECTORY = Path.of("target", "snapshots", "apps");
    private static final List<Shell> shown = new ArrayList<>();

}

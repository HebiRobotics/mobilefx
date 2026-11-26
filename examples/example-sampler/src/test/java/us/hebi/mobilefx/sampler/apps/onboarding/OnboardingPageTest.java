package us.hebi.mobilefx.sampler.apps.onboarding;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Onboarding pattern: multi-slide Pager + PageIndicator synchronization, Continue -> Get Started
 * transition, Skip visibility on the last slide, and completion snackbar.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class OnboardingPageTest {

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

    @Test
    public void continueAdvancesThroughAllSlidesToGetStarted() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTester.runAndWait(() -> {
            assertEquals(4, page.getPager().getPageCount());
            assertEquals(0, page.getPager().getSelectedIndex());
            assertEquals(0, page.getIndicator().getSelectedIndex());
            assertEquals("Continue", page.getCtaButton().getText());
            assertTrue(page.getSkipButton().isVisible());

            page.getCtaButton().fire();
            assertEquals(1, page.getPager().getSelectedIndex());
            assertEquals(1, page.getIndicator().getSelectedIndex());
            assertEquals("Continue", page.getCtaButton().getText());

            page.getCtaButton().fire();
            page.getCtaButton().fire();
            assertEquals(3, page.getPager().getSelectedIndex());
            assertEquals("Get Started", page.getCtaButton().getText());
            assertFalse(page.getSkipButton().isVisible(), "Skip hides on the final slide");

            page.getCtaButton().fire();
            assertTrue(page.isCompleted());
        });
    }

    @Test
    public void skipCompletesOnboarding() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTester.runAndWait(() -> {
            assertFalse(page.isCompleted());
            page.getSkipButton().fire();
            assertTrue(page.isCompleted());
        });
    }

    private static Shell show() throws Exception {
        var shell = FxTester.runAndWait(() -> new Shell(new OnboardingPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return shell;
    }

    private static OnboardingPage page(Shell shell) {
        return FxTester.runAndWait(() -> (OnboardingPage) shell.getCurrentPage());
    }

}

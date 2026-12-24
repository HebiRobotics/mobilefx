package us.hebi.mobilefx.sampler.apps.onboarding;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Onboarding pattern. The PageIndicator follows the Pager. On the last slide Continue turns into Get Started, and
 * Skip is hidden. Get Started and Skip both complete the onboarding.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class OnboardingPageTest {

    @Test
    public void continueAdvancesThroughAllSlidesToGetStarted() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            assertFalse(page.isCompleted());
            page.getSkipButton().fire();
            assertTrue(page.isCompleted());
        });
    }

    private static Shell show() throws Exception {
        return SamplerTests.show(() -> new Shell(new OnboardingPage()), 393, 852);
    }

    private static OnboardingPage page(Shell shell) {
        return FxTestToolkit.runAndWait(() -> (OnboardingPage) shell.getCurrentPage());
    }

}

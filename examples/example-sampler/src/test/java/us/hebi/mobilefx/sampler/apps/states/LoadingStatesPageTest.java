package us.hebi.mobilefx.sampler.apps.states;

import javafx.application.ColorScheme;
import javafx.scene.control.Button;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.sampler.apps.states.LoadingStatesPage.State;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Loading, Error &amp; Offline States pattern: SegmentedControl switching between Loaded, Loading (Skeleton),
 * Offline (banner + cached rows), and Error (EmptyState + Retry recovery), plus PullToRefresh.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class LoadingStatesPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.ANDROID, ColorScheme.DARK);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    @Test
    public void switcherTogglesLoadedLoadingOfflineAndError() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            // Initial Loaded state
            assertEquals(State.LOADED, page.getState());
            assertFalse(page.getSkeleton().isLoading());
            assertTrue(page.getSkeleton().isVisible());
            assertFalse(page.getOfflineBanner().isVisible());
            assertFalse(page.getErrorState().isVisible());
            assertEquals(5, page.getFleetGroup().getRows().size());

            // Loading state
            page.setState(State.LOADING);
            assertTrue(page.getSkeleton().isLoading());
            assertTrue(page.getSkeleton().isVisible());
            assertFalse(page.getOfflineBanner().isVisible());
            assertFalse(page.getErrorState().isVisible());

            // Offline state
            page.setState(State.OFFLINE);
            assertFalse(page.getSkeleton().isLoading());
            assertTrue(page.getSkeleton().isVisible());
            assertTrue(page.getOfflineBanner().isVisible());
            assertFalse(page.getErrorState().isVisible());

            // Error state
            page.setState(State.ERROR);
            assertFalse(page.getSkeleton().isVisible());
            assertFalse(page.getOfflineBanner().isVisible());
            assertTrue(page.getErrorState().isVisible());
        });
    }

    @Test
    public void retryRecoversFromErrorToLoaded() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            page.setState(State.ERROR);
            assertTrue(page.getErrorState().isVisible());
            var retryButton = assertInstanceOf(Button.class, page.getErrorState().getAction());
            retryButton.fire();
            assertEquals(State.LOADED, page.getState());
            assertFalse(page.getErrorState().isVisible());
            assertEquals(1, page.getRefreshCount());
        });
    }

    @Test
    public void pullToRefreshUpdatesCounter() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(0, page.getRefreshCount());
            assertTrue(page.refresh());
            assertEquals(1, page.getRefreshCount());
        });
    }

    private static Shell show() throws Exception {
        return SamplerTests.show(() -> new Shell(new LoadingStatesPage()), 393, 852);
    }

    private static LoadingStatesPage page(Shell shell) {
        return FxTestToolkit.runAndWait(() -> (LoadingStatesPage) shell.getCurrentPage());
    }

}

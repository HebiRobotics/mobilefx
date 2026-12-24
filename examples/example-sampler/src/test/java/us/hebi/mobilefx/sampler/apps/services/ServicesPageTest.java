package us.hebi.mobilefx.sampler.apps.services;

import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Platform Services pattern: grouped file, browser, network, and haptics controls with graceful desktop
 * fallbacks.
 *
 * @author Florian Enner
 * @since 26 Nov 2026
 */
public class ServicesPageTest {

    @BeforeAll
    public static void install() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.DARK);
        FxTestToolkit.runAndWait(() -> MobileTheme.animationsProperty().set(Animations.OFF));
    }

    @AfterAll
    public static void reset() {
        FxTestToolkit.resetTheme();
    }

    // the snackbars still waiting go with the shell, their timers had shown them in a later class's theme
    @AfterEach
    public void hideWaitingSnackbars() {
        FxTestToolkit.runAndWait(() -> {
            var root = MobileRoot.of(shell);
            root.setContent(null);
            root.lookupAll(".snackbar").forEach(snackbar -> ((Snackbar) snackbar).hide());
        });
    }

    @Test
    public void hapticPadTriggersWithoutKeepingASelection() throws Exception {
        var page = page(show());
        FxTestToolkit.runAndWait(() -> {
            assertEquals(4, page.getHapticButtons().size());
            assertNull(page.getLastHaptic());

            page.getHapticButtons().get(0).fire();
            assertEquals(Haptic.TAP, page.getLastHaptic());
            assertFalse(page.getHapticButtons().get(0).getStyleClass().contains(Styles.ACCENT));

            page.getHapticButtons().get(2).fire();
            assertEquals(Haptic.SUCCESS, page.getLastHaptic());
            assertTrue(page.getHapticButtons().get(2).getStyleClass().contains(Styles.TONAL));

            page.getHapticButtons().get(3).fire();
            assertEquals(Haptic.ERROR, page.getLastHaptic());
        });
    }

    @Test
    public void nativeRowsHandleDesktopGracefully() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTestToolkit.runAndWait(() -> {
            assertNotNull(page.getNetworkTag().getText());
            assertTrue(page.getNetworkTag().getText().equals("Online") || page.getNetworkTag().getText().equals("Offline"));

            // Firing native service rows on desktop shows fallback snackbars without throwing
            page.getPickPhotosRow().getOnAction().handle(new ActionEvent());
            page.getOpenDocumentRow().getOnAction().handle(new ActionEvent());
            page.getShareFileRow().getOnAction().handle(new ActionEvent());
            page.getBrowserRow().getOnAction().handle(new ActionEvent());
            page.getNetworkRow().getOnAction().handle(new ActionEvent());
        });
    }

    private static Shell show() throws Exception {
        return shell = SamplerTests.show(() -> new Shell(new ServicesPage()), 393, 852);
    }

    private static ServicesPage page(Shell shell) {
        return FxTestToolkit.runAndWait(() -> (ServicesPage) shell.getCurrentPage());
    }

    private static Shell shell;

}

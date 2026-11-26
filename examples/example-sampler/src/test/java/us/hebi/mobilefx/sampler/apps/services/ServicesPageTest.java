package us.hebi.mobilefx.sampler.apps.services;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.event.ActionEvent;
import javafx.scene.Scene;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.platform.MobilePlatform.Haptic;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.testing.FxTester;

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
        FxTester.useTheme(MobileOs.IOS, ColorScheme.DARK);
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
    public void hapticPadTriggersAndHighlightsActiveButton() throws Exception {
        var page = page(show());
        FxTester.runAndWait(() -> {
            assertEquals(4, page.getHapticButtons().size());
            assertNull(page.getLastHaptic());

            page.getHapticButtons().get(0).fire();
            assertEquals(Haptic.TAP, page.getLastHaptic());
            assertTrue(page.getHapticButtons().get(0).getStyleClass().contains(Styles.ACCENT));

            page.getHapticButtons().get(2).fire();
            assertEquals(Haptic.SUCCESS, page.getLastHaptic());
            assertFalse(page.getHapticButtons().get(0).getStyleClass().contains(Styles.ACCENT));
            assertTrue(page.getHapticButtons().get(2).getStyleClass().contains(Styles.ACCENT));

            page.getHapticButtons().get(3).fire();
            assertEquals(Haptic.ERROR, page.getLastHaptic());
        });
    }

    @Test
    public void nativeRowsHandleDesktopGracefully() throws Exception {
        var shell = show();
        var page = page(shell);
        FxTester.runAndWait(() -> {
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
        var shell = FxTester.runAndWait(() -> new Shell(new ServicesPage()));
        FxTester.showScene(() -> new Scene(new MobileRoot(shell)), 393, 852);
        FxTester.waitForEvents();
        return shell;
    }

    private static ServicesPage page(Shell shell) {
        return FxTester.runAndWait(() -> (ServicesPage) shell.getCurrentPage());
    }

}

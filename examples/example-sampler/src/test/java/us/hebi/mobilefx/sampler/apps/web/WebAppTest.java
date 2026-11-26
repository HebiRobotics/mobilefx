package us.hebi.mobilefx.sampler.apps.web;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Hybrid Web View demo and the Web browse check on the desktop, which has no web view: the page says it runs on the
 * phone and has no Ask, the site's load fails into the empty state with nothing in progress and no history, and
 * leaving closes the site's view
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
public class WebAppTest {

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
    public void theDesktopSaysThePageRunsOnThePhone() throws Exception {
        var page = (HybridPage) FxTester.runAndWait(show(() -> new Shell(new HybridPage()))::getCurrentPage);
        FxTester.runAndWait(() -> {
            var empty = assertInstanceOf(EmptyState.class, page.getContent());
            assertEquals("Runs on the phone", empty.getTitle());
            assertEquals("Hybrid Web View", page.getTopAppBar().getTitle());
            assertTrue(page.getTopAppBar().getActions().isEmpty(), "no Ask");
        });
    }

    @Test
    public void aFailedLoadShowsTheEmptyState() throws Exception {
        var page = browse();
        FxTester.runAndWait(() -> {
            assertTrue(page.getFailed().isVisible());
            assertEquals("Loading failed", page.getFailed().getTitle());
            assertEquals("no web view on the desktop", page.getFailed().getText());
            assertFalse(page.getWebView().isVisible(), "the empty state instead");
            assertFalse(page.getProgress().isVisible(), "nothing running");
            assertFalse(page.getProgress().isManaged());
            assertTrue(page.getBack().isDisabled());
            assertTrue(page.getForward().isDisabled());
            assertEquals("Browse", page.getTopAppBar().getTitle(), "without a page's title");
        });
    }

    @Test
    public void leavingClosesTheSitesView() throws Exception {
        var browse = browse();
        FxTester.runAndWait(() -> {
            assertFalse(browse.getWebView().isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(browse.getWebView().isClosed(), "the site's view closed");
        });
    }

    // at a phone's size
    private static Shell show(Supplier<Shell> app) throws Exception {
        var shell = FxTester.runAndWait(app::get);
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTester.waitForEvents();
        return shell;
    }

    private static BrowsePage browse() throws Exception {
        return (BrowsePage) FxTester.runAndWait(show(WebApp::browse)::getCurrentPage);
    }

    private static MobileRoot root;

}

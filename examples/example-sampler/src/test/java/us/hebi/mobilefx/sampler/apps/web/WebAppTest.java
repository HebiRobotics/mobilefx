package us.hebi.mobilefx.sampler.apps.web;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.scene.AccessibleAction;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Animations;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Snackbar;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.testing.FxTester;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Native Web View demo on the desktop, which has no web view: the page's Ask says why it got no answer, the site's
 * load fails into the empty state with nothing in progress and no history, and leaving closes the views of both tabs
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
    public void askSaysWhyThePageDidNotAnswer() throws Exception {
        var page = (HybridPage) FxTester.runAndWait(show()::getCurrentPage);
        FxTester.runAndWait(() -> {
            assertSame(page.getWebView(), page.getContent());
            assertTrue(page.getTopAppBar().getActions().contains(page.getAsk()));
            page.getAsk().fire();
        });
        FxTester.waitForEvents();
        FxTester.runAndWait(() -> assertEquals("The page did not answer: no web view on the desktop",
                ((Snackbar) root.getScene().getRoot().lookup(".snackbar")).getMessage()));
    }

    @Test
    public void aFailedLoadShowsTheEmptyState() throws Exception {
        var page = browse(show());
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
    public void leavingClosesTheViewsOfBothTabs() throws Exception {
        var shell = show();
        var hybrid = (HybridPage) FxTester.runAndWait(shell::getCurrentPage);
        var browse = browse(shell);
        FxTester.runAndWait(() -> {
            assertFalse(hybrid.getWebView().getChildrenUnmodifiable().isEmpty());
            assertFalse(browse.getWebView().getChildrenUnmodifiable().isEmpty());
            root.getScene().setRoot(new Region());
            assertTrue(hybrid.getWebView().getChildrenUnmodifiable().isEmpty(), "the page's view closed");
            assertTrue(browse.getWebView().getChildrenUnmodifiable().isEmpty(), "the site's view closed");
        });
    }

    // on a phone, the page tab showing
    private static Shell show() throws Exception {
        var shell = FxTester.runAndWait(WebApp::create);
        root = FxTester.runAndWait(() -> new MobileRoot(shell));
        FxTester.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTester.waitForEvents();
        return shell;
    }

    private static BrowsePage browse(Shell shell) throws Exception {
        FxTester.runAndWait(() -> {
            shell.lookupAll(".tab-bar .tab").stream().filter(tab -> "Browse".equals(((Label) tab.lookup(".label")).getText()))
                    .findFirst().orElseThrow().executeAccessibleAction(AccessibleAction.FIRE);
            FxTester.finishTransitions();
        });
        FxTester.waitForEvents();
        return (BrowsePage) FxTester.runAndWait(shell::getCurrentPage);
    }

    private static MobileRoot root;

}

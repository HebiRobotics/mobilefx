package us.hebi.mobilefx.sampler.apps.web;

import javafx.scene.Scene;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.sampler.SamplerFonts;
import us.hebi.mobilefx.sampler.SamplerTests;
import us.hebi.mobilefx.testing.FxTestToolkit;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Hybrid Web View demo and the Web browse check on the desktop, which has no web view. The demo says that it runs
 * on the phone and has no Ask. The check shows the empty state after the failed load, without progress or history, and
 * leaving closes the view of the site.
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@ExtendWith(SamplerTests.IosLightNoAnimations.class)
public class BrowsePageTest {

    @Test
    public void theDesktopSaysThePageRunsOnThePhone() throws Exception {
        var page = (HybridPage) FxTestToolkit.runAndWait(show(() -> new Shell(new HybridPage()))::getCurrentPage);
        FxTestToolkit.runAndWait(() -> {
            var empty = assertInstanceOf(EmptyState.class, page.getContent());
            assertEquals("Runs on the phone", empty.getTitle());
            assertEquals("Web View", page.getTopAppBar().getTitle());
            assertTrue(page.getTopAppBar().getActions().isEmpty(), "no Ask");
        });
    }

    @Test
    public void aFailedLoadShowsTheEmptyState() throws Exception {
        var page = browse();
        FxTestToolkit.runAndWait(() -> {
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
        FxTestToolkit.runAndWait(() -> {
            assertFalse(browse.getWebView().isClosed());
            root.getScene().setRoot(new Region());
            assertTrue(browse.getWebView().isClosed(), "the site's view closed");
        });
    }

    // at the size of a phone
    private static Shell show(Supplier<Shell> app) throws Exception {
        var shell = FxTestToolkit.runAndWait(app::get);
        root = FxTestToolkit.runAndWait(() -> new MobileRoot(shell));
        FxTestToolkit.showScene(() -> {
            var scene = new Scene(root);
            SamplerFonts.install(scene);
            return scene;
        }, 393, 852);
        FxTestToolkit.waitForEvents();
        return shell;
    }

    private static BrowsePage browse() throws Exception {
        return (BrowsePage) FxTestToolkit.runAndWait(show(BrowsePage::create)::getCurrentPage);
    }

    private static MobileRoot root;

}

package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.MobileRoot;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop sampler's page list: what a page opened goes away with it, the overlays with the page's
 * own root and the window of its stock dialog when the page leaves the scene
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SamplerPageSwitchTest {

    @BeforeAll
    public static void start() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            stage = new Stage();
            new Sampler().start(stage);
        });
        FxPlatform.waitForEvents();
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            stage.hide();
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void noPageShowsOnTheSamplersRoot() {
        var pages = pages();
        var frame = FxPlatform.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (int i = 0; i <= pages.getItems().size(); i++) {
            int index = i % pages.getItems().size();
            FxPlatform.runAndWait(() -> pages.getSelectionModel().select(index));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var page = pages.getItems().get(index);
                assertSame(frame, stage.getScene().lookup(".mobile-root"), page + " in the sampler's frame");
                // the frame's layers above its content
                for (var layer : frame.getChildrenUnmodifiable().subList(1, frame.getChildrenUnmodifiable().size())) {
                    assertEquals(List.of(), ((Parent) layer).getChildrenUnmodifiable(), page + " and the page before it");
                }
            });
        }
    }

    @Test
    public void theNextPageClosesAStockDialog() {
        var pages = pages();
        FxPlatform.runAndWait(() -> pages.getSelectionModel().select(pages.getItems().stream()
                .filter(page -> page.getName().equals("Overlays")).findFirst().orElseThrow()));
        FxPlatform.waitForEvents();
        FxPlatform.runAndWait(() -> {
            stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                    .filter(button -> "Open a dialog".equals(button.getText())).findFirst().orElseThrow().fire();
            assertEquals(1, dialogs(), "open");
            assertNotNull(stage.getScene().lookup(".scene-dialog"), "the sample's dialog in the scene");
            pages.getSelectionModel().select(0);
            assertEquals(0, dialogs(), "closed with its page");
            assertNull(stage.getScene().lookup(".scene-dialog"), "gone with its page");
        });
    }

    @SuppressWarnings("unchecked")
    private static ListView<SamplerPages.SamplerPage> pages() {
        return FxPlatform.runAndWait(() -> (ListView<SamplerPages.SamplerPage>) stage.getScene().lookup(".list-view"));
    }

    // the windows that the sampler's own owns
    private static long dialogs() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage owned && owned.getOwner() == stage && owned.isShowing()).count();
    }

    private static Stage stage;

}

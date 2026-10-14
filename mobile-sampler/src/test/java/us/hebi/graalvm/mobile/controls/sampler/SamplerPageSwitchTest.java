package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.scene.Node;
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
import us.hebi.graalvm.mobile.controls.SearchField;
import us.hebi.graalvm.mobile.controls.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The desktop sampler's page list: what a page opened goes away with it, the overlays with the page's
 * own root and a dialog on the sampler's root when the page leaves the scene, and the search above it
 * lists the pages with the text in their name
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
            // not a group's name
            if (!(pages.getItems().get(index) instanceof SamplerPage)) {
                continue;
            }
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
    public void theNextPageClosesADialogOnTheSamplersRoot() throws Exception {
        var pages = pages();
        var frame = FxPlatform.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (String button : new String[]{"Open a dialog", "Open an alert"}) {
            FxPlatform.runAndWait(() -> pages.getSelectionModel().select(page(pages, "Overlays")));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                        .filter(onPage -> button.equals(onPage.getText())).findFirst().orElseThrow().fire();
                assertEquals(0, dialogs(), button + " without a window");
                assertEquals(1, overlays(frame).size(), button + " over the page");
                pages.getSelectionModel().select(page(pages, "Buttons"));
            });
            // which it leaves by its motion
            FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> overlays(frame).isEmpty()));
        }
    }

    @Test
    public void searchFiltersThePages() {
        var pages = pages();
        FxPlatform.runAndWait(() -> {
            var search = (SearchField) stage.getScene().lookup(".search-field");
            var frame = (MobileRoot) stage.getScene().lookup(".mobile-root");
            int all = pages.getItems().size();
            pages.getSelectionModel().select(page(pages, "Buttons"));
            var buttons = frame.getContent();

            search.setText(" SHEET");
            assertEquals(List.of("Overlays", "Sheets", "Side sheet"), names(pages), "the group's name over its pages");
            assertSame(buttons, frame.getContent(), "the page that shows stays");
            pages.getSelectionModel().select(page(pages, "Side sheet"));
            assertNotSame(buttons, frame.getContent());
            var sheet = frame.getContent();

            search.setText("menu");
            assertEquals(List.of("Menus", "Menus", "Checks", "Open menu button", "Menus at the bottom", "Long menus"), names(pages));
            search.setText("no such page");
            assertEquals(List.of(), names(pages));

            search.setText("");
            assertEquals(all, pages.getItems().size());
            assertEquals("Side sheet", String.valueOf(pages.getSelectionModel().getSelectedItem()), "selected again in the whole list");
            assertSame(sheet, frame.getContent(), "and not created again");
            pages.getSelectionModel().select(page(pages, "Buttons"));
        });
    }

    @SuppressWarnings("unchecked")
    private static ListView<Object> pages() {
        return FxPlatform.runAndWait(() -> (ListView<Object>) stage.getScene().lookup(".list-view"));
    }

    private static SamplerPage page(ListView<Object> pages, String name) {
        return pages.getItems().stream().filter(SamplerPage.class::isInstance).map(SamplerPage.class::cast)
                .filter(page -> page.getName().equals(name)).findFirst().orElseThrow();
    }

    // the groups' names and the pages' as the list has them
    private static List<String> names(ListView<Object> pages) {
        return pages.getItems().stream().map(Object::toString).toList();
    }

    // what shows on the layers above the frame's content
    private static List<Node> overlays(MobileRoot frame) {
        return frame.getChildrenUnmodifiable().stream().skip(1)
                .flatMap(layer -> ((Parent) layer).getChildrenUnmodifiable().stream()).toList();
    }

    // the windows that the sampler's own owns
    private static long dialogs() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Stage owned && owned.getOwner() == stage && owned.isShowing()).count();
    }

    private static Stage stage;

}

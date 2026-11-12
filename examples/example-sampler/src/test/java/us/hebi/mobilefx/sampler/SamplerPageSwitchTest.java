package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.scene.AccessibleAction;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.ListDetailPage;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.MobileTheme.Appearance;
import us.hebi.mobilefx.controls.Shell;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's catalog: what a page opened goes away with it, the overlays with the page's
 * own root and a dialog on the sampler's root when the next page takes its place, and the page bar's light and dark
 * switch that shows the mode a tap goes to
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class SamplerPageSwitchTest {

    @BeforeAll
    public static void start() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
            // as HostApplication starts it on the desktop
            var root = new MobileRoot();
            stage = new Stage();
            stage.setScene(new Scene(root, 420, 900));
            new Sampler().start(root);
            stage.show();
            // the tab's root, the catalog beside or below the page
            split = (ListDetailPage) ((Shell) root.getContent()).getCurrentPage();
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
        var pages = SamplerPages.all().stream().filter(page -> !page.isDemo()).toList();
        var frame = FxPlatform.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (int i = 0; i <= pages.size(); i++) {
            var page = pages.get(i % pages.size()).getName();
            open(page);
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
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
        var frame = FxPlatform.runAndWait(() -> (MobileRoot) stage.getScene().lookup(".mobile-root"));
        for (String button : new String[]{"Update firmware", "Reconnect"}) {
            open("Dialogs and snackbars");
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                stage.getScene().getRoot().lookupAll(".button").stream().map(Button.class::cast)
                        .filter(onPage -> button.equals(onPage.getText())).findFirst().orElseThrow().fire();
                assertEquals(0, dialogs(), button + " without a window");
                assertEquals(1, overlays(frame).size(), button + " over the page");
                open("Buttons");
            });
            // which it leaves by its motion
            FxPlatform.waitFor(5, TimeUnit.SECONDS, () -> FxPlatform.runAndWait(() -> overlays(frame).isEmpty()));
        }
    }

    @Test
    public void theAppearanceSwitchShowsTheModeATapGoesTo() {
        FxPlatform.runAndWait(() -> {
            var bar = Sampler.detail(SamplerPages.all().get(0)).getTopAppBar();
            var button = bar.getActions().stream().filter(IconButton.class::isInstance).map(IconButton.class::cast)
                    .filter(action -> action.getIcon().getText().startsWith("Switch to")).findFirst().orElseThrow();
            try {
                MobileTheme.appearanceProperty().set(Appearance.LIGHT);
                assertEquals("Switch to dark", button.getIcon().getText());
                MobileTheme.appearanceProperty().set(Appearance.DARK);
                assertEquals("Switch to light", button.getIcon().getText());
            } finally {
                MobileTheme.appearanceProperty().set(Appearance.SYSTEM);
            }
        });
    }

    // light and dark to the left of the platform's switch
    @Test
    public void theAppearanceSwitchComesBeforeThePlatformSwitch() {
        FxPlatform.runAndWait(() -> {
            var actions = Sampler.detail(SamplerPages.all().get(0)).getTopAppBar().getActions();
            assertTrue(((IconButton) actions.get(0)).getIcon().getText().startsWith("Switch to"), actions.toString());
            assertInstanceOf(Button.class, actions.get(1), actions.toString());
        });
    }

    // the platform's switch was two phones without a word, it names the platform that shows and goes to the other
    @Test
    public void thePlatformButtonNamesThePlatform() {
        FxPlatform.runAndWait(() -> {
            var button = (Button) Sampler.detail(SamplerPages.all().get(0)).getTopAppBar().getActions().get(1);
            try {
                MobileTheme.setPlatform(MobileOs.IOS);
                assertEquals("iOS", button.getText());
                button.fire();
                assertEquals(MobileOs.ANDROID, MobileTheme.getPlatform());
                assertEquals("Android", button.getText());
                button.fire();
                assertEquals(MobileOs.IOS, MobileTheme.getPlatform());
            } finally {
                MobileTheme.setPlatform(MobileOs.IOS);
            }
        });
    }

    // a check under Settings, a component on its tab
    private static void open(String name) {
        var root = (MobileRoot) stage.getScene().getRoot();
        if (SamplerPages.all().stream().anyMatch(page -> page.getName().equals(name) && page.getGroup().equals(SamplerPages.CHECKS))) {
            CatalogTest.openCheck(root, name);
            return;
        }
        FxPlatform.runAndWait(() -> {
            if (!((Shell) root.getContent()).getSelectedTab().getName().equals("Components")) {
                root.lookup("#tab-components").executeAccessibleAction(AccessibleAction.FIRE);
            }
        });
        CatalogTest.open(split, name);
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
    private static ListDetailPage split;

}

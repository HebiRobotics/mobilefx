package us.hebi.mobile.ui.sampler;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobile.ui.controls.FxPlatform;
import us.hebi.mobile.ui.controls.MobileOs;
import us.hebi.mobile.ui.controls.MobileRoot;
import us.hebi.mobile.ui.controls.MobileTheme;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Overlays page as the phone scrolls it: its buttons show their dialogs over the page on the sampler's root,
 * and a dialog that closes leaves the page where it is. And the overlays that demos open with them on the window's
 * root, at the demo's width.
 *
 * @author Florian Enner
 * @since 13 Oct 2026
 */
public class OverlaysPageTest {

    @BeforeAll
    public static void startFx() throws Exception {
        FxPlatform.startOrAttach();
    }

    @Test
    public void dialogsShowOverThePageWhichStaysWhereItIsScrolled() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var content = FxPlatform.runAndWait(() -> SamplerPages.all().stream()
                    .filter(page -> page.getName().equals("Overlays")).findFirst().orElseThrow().create());
            var scroll = FxPlatform.runAndWait(() -> {
                var page = new StackPane(content);
                page.setAlignment(Pos.TOP_CENTER);
                var created = new ScrollPane(page);
                created.setFitToWidth(true);
                return created;
            });
            // the sampler's root around its scrolling page
            var root = FxPlatform.runAndWait(() -> new MobileRoot(scroll));
            FxPlatform.showScene(() -> {
                var scene = new Scene(root);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // after the show, a theme that another test class installed sets the scene's preference when it shows
            FxPlatform.runAndWait(() -> scroll.getScene().getPreferences().setReducedMotion(true));
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> scroll.setVvalue(1));
            FxPlatform.waitForEvents();
            var host = FxPlatform.runAndWait(() -> (Region) content.lookup(".scene-dialog").getParent());
            double hostY = FxPlatform.runAndWait(() -> sceneY(host));

            // the samples' own dialogs, then the page's two buttons, which show over the page and not in a sample's host
            FxPlatform.runAndWait(() -> content.lookupAll(".scene-dialog").forEach(dialog -> dismissing(dialog).fire()));
            for (String button : new String[]{"Open an alert", "Open a dialog", "Open an alert"}) {
                String at = platform + " " + button;
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNull(root.lookup(".scene-dialog"), at + ", the dialog before it closed");
                    assertEquals(1, scroll.getVvalue(), at + ", the page stays at its end");
                    assertEquals(hostY, sceneY(host), at + ", the host stays");
                    assertEquals(300, host.getHeight(), at + ", the host keeps its height");
                    open(content, button).fire();
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNull(content.lookup(".scene-dialog"), at + " not in the page");
                    var dialog = (Region) root.lookup(".scene-dialog");
                    assertEquals(root.getLayoutBounds(), dialog.localToScene(dialog.getLayoutBounds()), at + " with its scrim over the root");
                    var card = (Region) dialog.lookup(".dialog-pane");
                    assertTrue(sceneY(card) >= 0 && sceneY(card) + card.getHeight() <= scroll.getScene().getHeight(), at + " whole on the screen");
                    dismissing(root).fire();
                });
            }
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                assertNull(root.lookup(".scene-dialog"), platform + " the last one closed");
                assertEquals(1, scroll.getVvalue(), platform + " after the last alert");
            });
        }
    }

    // the demos that open with an overlay show it on the window's root above the demo, not in its shell
    @Test
    public void demosShowTheirOverlaysOnTheRoot() {
        String[][] pages = {{"Navigation drawer", ".navigation-drawer"}, {"Side sheet", ".side-sheet"},
                {"Popover", ".scene-popover"}, {"Popover compact", ".overlay .popover-sheet"}, {"Sheet detents", ".overlay .bottom-sheet"}};
        for (String[] page : pages) {
            FxPlatform.runAndWait(() -> {
                var sample = SamplerPages.all().stream().filter(each -> each.getName().equals(page[0])).findFirst().orElseThrow();
                var root = new MobileRoot(new StackPane());
                var scene = new Scene(root, sample.getWidth(), 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                scene.getPreferences().setReducedMotion(true);
                root.resize(sample.getWidth(), 700);
                var shell = sample.openDemo(root.getContent());
                // a sheet's content has its parent once the scroll pane has its skin
                root.applyCss();
                assertNotNull(root.lookup(page[1]), page[0] + " on the root");
                assertNull(shell.lookup(page[1]), page[0] + " not in the shell");
            });
        }
    }

    private static Button open(Node content, String text) {
        return content.lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    // Cancel of the dialog that shows, whatever the JVM's language calls it
    private static Button dismissing(Node content) {
        return content.lookup(".scene-dialog").lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> ButtonBar.getButtonData(button) == ButtonBar.ButtonData.CANCEL_CLOSE).findFirst().orElseThrow();
    }

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinY();
    }

}

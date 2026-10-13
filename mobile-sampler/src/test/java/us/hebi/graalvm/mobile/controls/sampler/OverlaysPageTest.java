package us.hebi.graalvm.mobile.controls.sampler;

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
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Overlays page as the phone scrolls it: a dialog that closes in the sample's host leaves the page where
 * it is, so the next alert shows whole in the same place. And the shell pages' overlays on their root.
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
    public void staysWhereItIsScrolledWhenADialogCloses() throws Exception {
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
            FxPlatform.showScene(() -> {
                var scene = new Scene(new StackPane(scroll));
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

            // the sample's own button, then two alerts
            FxPlatform.runAndWait(() -> dismissing(content).fire());
            for (int round = 1; round <= 2; round++) {
                String at = platform + " alert " + round;
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNull(content.lookup(".scene-dialog"), at + ", the dialog before it closed");
                    assertEquals(1, scroll.getVvalue(), at + ", the page stays at its end");
                    assertEquals(hostY, sceneY(host), at + ", the host stays");
                    assertEquals(300, host.getHeight(), at + ", the host keeps its height");
                    open(content).fire();
                });
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    var card = (Region) content.lookup(".scene-dialog > .dialog-pane");
                    assertTrue(sceneY(card) >= hostY && sceneY(card) + card.getHeight() <= hostY + 300, at + " whole in the host");
                    assertTrue(sceneY(card) + card.getHeight() <= scroll.getScene().getHeight(), at + " whole on the screen");
                    dismissing(content).fire();
                });
            }
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> assertEquals(1, scroll.getVvalue(), platform + " after the last alert"));
        }
    }

    // the pages that open with an overlay are an app's root with its shell, and the overlay is on the root
    @Test
    public void shellPagesShowTheirOverlaysOnTheirRoot() {
        String[][] pages = {{"Navigation drawer", ".navigation-drawer"}, {"Side sheet", ".side-sheet"},
                {"Popover", ".scene-popover"}, {"Popover compact", ".overlay .popover-sheet"}};
        for (String[] page : pages) {
            FxPlatform.runAndWait(() -> {
                var content = SamplerPages.all().stream().filter(sample -> sample.getName().equals(page[0])).findFirst().orElseThrow().create();
                assertInstanceOf(MobileRoot.class, content, page[0]);
                var shell = content.lookup(".shell");
                // a sheet's content has its parent once the scroll pane has its skin
                new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                content.applyCss();
                assertNotNull(content.lookup(page[1]), page[0] + " on the root");
                assertNull(shell.lookup(page[1]), page[0] + " not in the shell");
            });
        }
    }

    private static Button open(Node content) {
        return content.lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> "Open an alert".equals(button.getText())).findFirst().orElseThrow();
    }

    // Cancel of the dialog in the host, whatever the JVM's language calls it
    private static Button dismissing(Node content) {
        return content.lookup(".scene-dialog").lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> ButtonBar.getButtonData(button) == ButtonBar.ButtonData.CANCEL_CLOSE).findFirst().orElseThrow();
    }

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinY();
    }

}

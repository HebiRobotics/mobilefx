package us.hebi.mobilefx.sampler;

import javafx.application.Application;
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
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.FxPlatform;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Shell;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Dialogs and snackbars page as the phone scrolls it: its buttons show their dialogs over the page on the sampler's root,
 * and a dialog that closes leaves the page where it is. And the overlays that demos open with them on the window's
 * root, at the demo's width, and the page's sheet with content of its own.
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
                    .filter(page -> page.getName().equals("Dialogs and snackbars")).findFirst().orElseThrow().create());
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
            // the page's own sample of a dialog, which stays where it is
            var sample = FxPlatform.runAndWait(() -> (Region) content.lookup(".dialog-pane"));
            double sampleY = FxPlatform.runAndWait(() -> sceneY(sample));
            double sampleHeight = FxPlatform.runAndWait(sample::getHeight);

            // the page's two buttons, which show over the page and not in it
            for (String button : new String[]{"Open an alert", "Open a dialog", "Open an alert"}) {
                String at = platform + " " + button;
                FxPlatform.waitForEvents();
                FxPlatform.runAndWait(() -> {
                    assertNull(root.lookup(".scene-dialog"), at + ", the dialog before it closed");
                    assertEquals(1, scroll.getVvalue(), at + ", the page stays at its end");
                    assertEquals(sampleY, sceneY(sample), at + ", the sample stays");
                    assertEquals(sampleHeight, sample.getHeight(), at + ", the sample keeps its height");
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

    // a sheet with the app's own content, chips to filter by, opened from the page in the sampler
    @Test
    public void aSheetShowsItsOwnContent() throws Exception {
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
        try {
            var root = CatalogTest.startSampler(393, 852);
            CatalogTest.open(CatalogTest.split(root), "Dialogs and snackbars");
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> open(((Shell) root.getContent()).getCurrentPage().getContent(), "Chips in a sheet").fire());
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var sheet = root.lookupAll(".bottom-sheet").stream()
                        .filter(each -> each instanceof BottomSheet bottom && bottom.isShowing())
                        .map(BottomSheet.class::cast).findFirst().orElseThrow();
                assertNotNull(sheet.lookup(".chip"), "the chips in the sheet");
                sheet.hide();
                root.getScene().getWindow().hide();
            });
        } finally {
            FxPlatform.runAndWait(() -> Application.setUserAgentStylesheet(null));
        }
    }

    // the demos' overlays, as they open with the demo or from a button, show on the window's root above the demo, not in
    // its shell
    @Test
    public void demosShowTheirOverlaysOnTheRoot() {
        String[][] pages = {{"Drawer and rail", ".navigation-drawer", null}, {"Sheets and popovers", ".scene-popover", "Filters"},
                {"Popover compact", ".overlay .popover-sheet", null}};
        for (String[] page : pages) {
            FxPlatform.runAndWait(() -> {
                var sample = SamplerPages.all().stream().filter(each -> each.getName().equals(page[0])).findFirst().orElseThrow();
                var root = new MobileRoot(new StackPane());
                var scene = new Scene(root, sample.getWidth(), 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                scene.getPreferences().setReducedMotion(true);
                root.resize(sample.getWidth(), 700);
                var shell = sample.openDemo(root.getContent());
                if (page[2] != null) {
                    root.applyCss();
                    open(shell, page[2]).fire();
                }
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

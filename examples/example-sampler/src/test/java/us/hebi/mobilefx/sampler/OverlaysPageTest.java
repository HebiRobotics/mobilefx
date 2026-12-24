package us.hebi.mobilefx.sampler;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.mobilefx.controls.BottomSheet;
import us.hebi.mobilefx.controls.MobileOs;
import us.hebi.mobilefx.controls.MobileRoot;
import us.hebi.mobilefx.controls.MobileTheme;
import us.hebi.mobilefx.controls.Nodes;
import us.hebi.mobilefx.controls.Scrolling;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.testing.FakeHost;
import us.hebi.mobilefx.testing.Find;
import us.hebi.mobilefx.testing.FxTestToolkit;
import us.hebi.mobilefx.testing.FakeTouch;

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
        FxTestToolkit.ensureStarted();
    }

    @Test
    public void dialogsShowOverThePageWhichStaysWhereItIsScrolled() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var content = FxTestToolkit.runAndWait(() -> Samples.getAll().stream()
                    .filter(page -> page.getName().equals("Dialogs and snackbars")).findFirst().orElseThrow().createContent());
            var scroll = FxTestToolkit.runAndWait(() -> {
                var page = new StackPane(content);
                page.setAlignment(Pos.TOP_CENTER);
                var created = new ScrollPane(page);
                created.setFitToWidth(true);
                return created;
            });
            // the sampler's root around its scrolling page
            var root = FxTestToolkit.runAndWait(() -> new MobileRoot(scroll));
            FxTestToolkit.showScene(() -> {
                var scene = new Scene(root);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                return scene;
            }, 393, 600);
            // after the show, a theme that another test class installed sets the scene's preference when it shows
            FxTestToolkit.runAndWait(() -> scroll.getScene().getPreferences().setReducedMotion(true));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> scroll.setVvalue(1));
            FxTestToolkit.waitForEvents();
            // the page's own sample of a dialog, which stays where it is
            var sample = FxTestToolkit.runAndWait(() -> (Region) content.lookup(".dialog-pane"));
            double sampleHeight = FxTestToolkit.runAndWait(sample::getHeight);

            // the page's two buttons, scrolled up to from the end, which show over the page and not in it
            for (String button : new String[]{"Open an alert", "Open a dialog", "Open an alert"}) {
                String at = platform + " " + button;
                FxTestToolkit.runAndWait(() -> Scrolling.reveal(scroll, Find.byText(content, button)));
                FxTestToolkit.waitForEvents();
                double scrolled = FxTestToolkit.runAndWait(scroll::getVvalue);
                double sampleY = FxTestToolkit.runAndWait(() -> sceneY(sample));
                FxTestToolkit.runAndWait(() -> FakeTouch.tap(Find.byText(content, button)));
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertNull(content.lookup(".scene-dialog"), at + " not in the page");
                    var dialog = (Region) root.lookup(".scene-dialog");
                    assertEquals(root.getLayoutBounds(), Nodes.getSceneBounds(dialog), at + " with its scrim over the root");
                    var card = (Region) dialog.lookup(".dialog-pane");
                    assertTrue(sceneY(card) >= 0 && sceneY(card) + card.getHeight() <= scroll.getScene().getHeight(), at + " whole on the screen");
                    FakeTouch.tap(dismissing(root));
                });
                FxTestToolkit.waitForEvents();
                FxTestToolkit.runAndWait(() -> {
                    assertNull(root.lookup(".scene-dialog"), at + ", the dialog closed");
                    assertEquals(scrolled, scroll.getVvalue(), at + ", the page stays where it is scrolled");
                    assertEquals(sampleY, sceneY(sample), at + ", the sample stays");
                    assertEquals(sampleHeight, sample.getHeight(), at + ", the sample keeps its height");
                });
            }
        }
    }

    // the page's sample of a dialog at the largest text size takes the height that the page gives it, which on iOS grew
    // over the buttons below it
    @Test
    public void sampleDialogKeepsItsHeightAtTheLargestTextSize() throws Exception {
        var host = FxTestToolkit.runAndWait(FakeHost::install);
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        try {
            FxTestToolkit.runAndWait(() -> host.setFontScale(2));
            var page = Samples.getAll().stream()
                    .filter(each -> each.getName().equals("Dialogs and snackbars")).findFirst().orElseThrow();
            var content = FxTestToolkit.runAndWait(page::createContent);
            var root = SamplerFontScaleTest.show(page, content);
            FxTestToolkit.runAndWait(() -> {
                var pane = (DialogPane) content.lookup(".dialog-pane");
                assertEquals(393, root.getWidth(), "the phone's width");
                assertEquals(pane.prefHeight(pane.getWidth()), pane.getHeight(), 0.5, "its height for its width");
                for (Node child : pane.getChildrenUnmodifiable()) {
                    if (child.isVisible() && child.isManaged()) {
                        assertTrue(pane.getLayoutBounds().contains(child.getBoundsInParent()), child.getStyleClass() + " inside");
                    }
                }
                var below = Find.byText(content, "Open a dialog", Button.class);
                assertTrue(sceneY(below) >= sceneY(pane) + pane.getHeight(), "above the buttons below");
                root.getScene().getWindow().hide();
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                host.setFontScale(1);
                host.close();
                MobileTheme.setAppearance(MobileTheme.Appearance.SYSTEM);
                Application.setUserAgentStylesheet(null);
            });
        }
    }

    // a sheet with the app's own content, chips to filter by, opened from the page in the sampler
    @Test
    public void aSheetShowsItsOwnContent() throws Exception {
        FxTestToolkit.useTheme(MobileOs.IOS, ColorScheme.LIGHT);
        try {
            var root = CatalogPageTest.startSampler(393, 852);
            CatalogPageTest.open(CatalogPageTest.components(root), "Dialogs and snackbars");
            FxTestToolkit.waitForEvents();
            // the tab bar slides away with the push
            FxTestToolkit.runAndWait(() -> FxTestToolkit.waitForIdle());
            FxTestToolkit.runAndWait(() -> {
                var chips = Find.byText(((Shell) root.getContent()).getCurrentPage().getContent(), "Chips in a sheet");
                Scrolling.reveal(scrollPane(chips), chips);
            });
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> FakeTouch.tap(Find.byText(((Shell) root.getContent()).getCurrentPage().getContent(), "Chips in a sheet")));
            FxTestToolkit.waitForEvents();
            FxTestToolkit.runAndWait(() -> {
                var sheet = root.lookupAll(".bottom-sheet").stream()
                        .filter(each -> each instanceof BottomSheet bottom && bottom.isShowing())
                        .map(BottomSheet.class::cast).findFirst().orElseThrow();
                assertNotNull(sheet.lookup(".chip"), "the chips in the sheet");
                sheet.hide();
                root.getScene().getWindow().hide();
            });
        } finally {
            FxTestToolkit.runAndWait(() -> {
                MobileTheme.setAppearance(MobileTheme.Appearance.SYSTEM);
                Application.setUserAgentStylesheet(null);
            });
        }
    }

    // the demos' overlays, as they open with the demo or from a button, show on the window's root above the demo, not in
    // its shell
    @Test
    public void demosShowTheirOverlaysOnTheRoot() {
        String[][] pages = {{"Stacked overlays", ".side-sheet", "Side sheet"}, {"Popover compact", ".overlay .popover-sheet", null}};
        for (String[] page : pages) {
            FxTestToolkit.runAndWait(() -> {
                var sample = Samples.getAll().stream().filter(each -> each.getName().equals(page[0])).findFirst().orElseThrow();
                var root = new MobileRoot(new StackPane());
                var scene = new Scene(root, sample.getWidth(), 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                scene.getPreferences().setReducedMotion(true);
                root.resize(sample.getWidth(), 700);
                var shell = sample.openDemo(root.getContent());
                if (page[2] != null) {
                    root.applyCss();
                    root.layout();
                    FakeTouch.tap(Find.byText(shell, page[2]));
                }
                // a sheet's content has its parent once the scroll pane has its skin
                root.applyCss();
                assertNotNull(root.lookup(page[1]), page[0] + " on the root");
                assertNull(shell.lookup(page[1]), page[0] + " not in the shell");
            });
        }
    }

    // the dialogs page's popover at a tablet's width, a bubble on the root over the page on both platforms
    @Test
    public void dialogsPagePopoverIsABubbleOnATablet() {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            FxTestToolkit.runAndWait(() -> {
                var content = Samples.getAll().stream().filter(each -> each.getName().equals("Dialogs and snackbars"))
                        .findFirst().orElseThrow().createContent();
                var root = new MobileRoot(content);
                var scene = new Scene(root, Samples.TABLET_WIDTH, 700);
                scene.setUserAgentStylesheet(MobileTheme.getStylesheet(platform));
                scene.getPreferences().setReducedMotion(true);
                root.resize(Samples.TABLET_WIDTH, 700);
                root.applyCss();
                root.layout();
                Find.byText(content, "Popover", Button.class).fire();
                root.applyCss();
                assertNotNull(root.lookup(".scene-popover"), platform + " on the root");
                assertNull(content.lookup(".scene-popover"), platform + " not in the page");
                assertNull(root.lookup(".popover-sheet"), platform + " not a sheet");
            });
        }
    }

    private static ScrollPane scrollPane(Node node) {
        for (var at = node.getParent(); at != null; at = at.getParent()) {
            if (at instanceof ScrollPane scroll) {
                return scroll;
            }
        }
        throw new IllegalStateException(node + " scrolls in no ScrollPane");
    }

    // Cancel of the dialog that shows, whatever the JVM's language calls it
    private static Button dismissing(Node content) {
        return content.lookup(".scene-dialog").lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> ButtonBar.getButtonData(button) == ButtonBar.ButtonData.CANCEL_CLOSE).findFirst().orElseThrow();
    }

    private static double sceneY(Node node) {
        return Nodes.getSceneBounds(node).getMinY();
    }

}

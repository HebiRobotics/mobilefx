package us.hebi.graalvm.mobile.controls.sampler;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import us.hebi.graalvm.mobile.controls.FxPlatform;
import us.hebi.graalvm.mobile.controls.MobileOs;
import us.hebi.graalvm.mobile.controls.MobileRoot;
import us.hebi.graalvm.mobile.controls.MobileTheme;
import us.hebi.graalvm.mobile.controls.MobileTheme.Animations;
import us.hebi.graalvm.mobile.controls.sampler.SamplerPages.SamplerPage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The sampler's pages in their groups: every page of the flat list before them is still a page or shows under
 * its name on the page that took it in, and the phone sampler's picker has the groups' names over their pages
 *
 * @author Florian Enner
 * @since 14 Oct 2026
 */
public class SamplerPagesTest {

    @BeforeAll
    public static void install() throws Exception {
        FxPlatform.startOrAttach();
        FxPlatform.runAndWait(() -> {
            MobileTheme.install();
            // again after a test class before this one reset it, install runs once per JVM
            Application.setUserAgentStylesheet(MobileTheme.getStylesheet(MobileTheme.getPlatform()));
        });
    }

    @AfterAll
    public static void reset() {
        FxPlatform.runAndWait(() -> {
            MobileTheme.animationsProperty().set(Animations.SYSTEM);
            MobileTheme.setPlatform(MobileOs.IOS);
            Application.setUserAgentStylesheet(null);
        });
    }

    @Test
    public void groupsInOrderWithTheChecksLast() {
        var groups = new LinkedHashSet<String>();
        String last = null;
        for (SamplerPage page : SamplerPages.all()) {
            assertTrue(page.getGroup().equals(last) || groups.add(page.getGroup()), page + " apart from its group " + page.getGroup());
            last = page.getGroup();
        }
        assertEquals(List.of("Controls", "Menus", "Lists and content", "Navigation", "Overlays", "Checks"), List.copyOf(groups));
        assertEquals(SamplerPages.all().size(), SamplerPages.all().stream().map(SamplerPage::getName).distinct().count(), "a name once");
    }

    @Test
    public void noFormerPageIsLost() {
        FxPlatform.runAndWait(() -> {
            var known = new LinkedHashSet<String>();
            for (String[] former : FORMER_PAGES) {
                String at = former[0] + " on " + former[1];
                var page = SamplerPages.all().stream().filter(sample -> sample.getName().equals(former[1])).findFirst()
                        .orElseThrow(() -> new AssertionError("no page for " + at));
                known.add(page.getName());
                if (former[2] != null) {
                    var content = page.create();
                    // in a scene, a shell has its tabs' labels once it is styled
                    new Scene(new StackPane(content)).setUserAgentStylesheet(MobileTheme.getStylesheet(MobileOs.ANDROID));
                    content.applyCss();
                    content.layout();
                    assertTrue(texts(content).contains(former[2]), at + " under " + former[2] + " in " + texts(content));
                }
            }
            assertEquals(SamplerPages.all().stream().map(SamplerPage::getName).toList(), SamplerPages.all().stream()
                    .map(SamplerPage::getName).filter(known::contains).toList(), "a page that the table does not have");
        });
    }

    @Test
    public void phonePickerShowsTheGroups() throws Exception {
        for (MobileOs platform : new MobileOs[]{MobileOs.IOS, MobileOs.ANDROID}) {
            var picker = FxPlatform.runAndWait(() -> {
                MobileTheme.setPlatform(platform);
                MobileTheme.animationsProperty().set(Animations.OFF);
                return PagePicker.create();
            });
            // MobileSampler's bar in its root, which is the scene's, at an iPhone's size
            FxPlatform.showScene(() -> {
                var bar = new HBox(8, picker);
                bar.setAlignment(Pos.CENTER_LEFT);
                bar.setStyle("-fx-padding: 8 12 8 12");
                var frame = new BorderPane();
                frame.setTop(bar);
                return new Scene(new MobileRoot(frame));
            }, 393, 852);
            FxPlatform.waitForEvents();
            var shown = new ArrayList<Object>();
            FxPlatform.runAndWait(() -> {
                picker.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> shown.add(selected));
                picker.getSelectionModel().select(PagePicker.page(picker, 0));
                assertEquals("Buttons", String.valueOf(picker.getValue()), platform.name());
                picker.show();
            });
            FxPlatform.waitForEvents();
            FxPlatform.runAndWait(() -> {
                var root = MobileRoot.of(picker);
                var titles = root.lookupAll(".scene-menu .label.title").stream().map(title -> ((Label) title).getText()).toList();
                assertEquals(List.of("Controls", "Menus", "Lists and content", "Navigation", "Overlays", "Checks"), titles, platform + " titles");
                // a menu's group line between the groups, none above the first
                assertEquals(titles.size() - 1, root.lookupAll(".scene-menu .separator").size(), platform + " lines");
                assertTrue(sceneY(root.lookup(".scene-menu .separator")) > sceneY(root.lookup(".scene-menu .label.title")), platform + " first line");
                var rows = root.lookupAll(".scene-menu .radio-menu-item").stream().map(row -> ((Label) row.lookup(".label")).getText()).toList();
                assertEquals(SamplerPages.all().stream().map(SamplerPage::getName).toList(), rows, platform + " pages");
                // each title above the first page of its group
                var first = sceneY(root.lookupAll(".scene-menu .radio-menu-item").iterator().next());
                var title = (Label) root.lookup(".scene-menu .label.title");
                assertTrue(sceneY(title) < first && title.getLayoutBounds().getHeight() > 0, platform + " Controls above Buttons");
                // its text where the pages' names start, as a menu's own section title
                var page = (Label) root.lookup(".scene-menu .radio-menu-item").lookup(".label");
                assertEquals(textX(page), textX(title), 0.5, platform + " Controls over Buttons");
                picker.hide();
                picker.getSelectionModel().select(PagePicker.page(picker, 1));
                assertEquals("Text input", String.valueOf(picker.getValue()), platform.name());
                assertEquals(2, shown.size(), platform + " only pages were selected " + shown);
            });
            FxPlatform.waitForEvents();
        }
    }

    private static List<String> texts(Node content) {
        return content.lookupAll(".label").stream().map(label -> ((Label) label).getText()).toList();
    }

    private static double sceneY(Node node) {
        return node.localToScene(node.getLayoutBounds()).getMinY();
    }

    private static double textX(Label label) {
        return label.localToScene(label.getLayoutBounds()).getMinX() + label.snappedLeftInset();
    }

    // The flat list before the groups: the page then, the page now, and the heading or the tab that it shows under
    // where another page took it in. A page under its own or a new name has none.
    private static final String[][] FORMER_PAGES = {
            {"Buttons", "Buttons", null},
            {"Text input", "Text input", null},
            {"Selection", "Selection", null},
            {"Values", "Selection", "Values"},
            {"Pickers", "Pickers", null},
            {"Date and time", "Pickers", "Date and time"},
            {"Calendar", "Calendar", null},
            {"Cards", "Cards", null},
            {"Carousel", "Cards", "Carousel"},
            {"Open choice box", "Open choice box", null},
            {"Open menu button", "Open menu button", null},
            {"Open combo box", "Open combo box", null},
            {"Menus at the bottom", "Menus at the bottom", null},
            {"Long menus", "Long menus", null},
            {"Context menu", "Menus", "Context menu"},
            {"Lists", "Lists", null},
            {"Long list", "Long list", null},
            {"Navigation", "Navigation", null},
            {"Overlays", "Overlays", null},
            {"Stacked overlays", "Stacked overlays", null},
            {"Library rows", "Lists", "Library rows"},
            {"List rows", "Lists", "List rows"},
            // its sheets and its snackbar are the Sheets page
            {"Library forms", "Forms", null},
            {"Library forms", "Sheets", null},
            {"Shell", "Shell", null},
            {"Navigation drawer", "Navigation drawer", null},
            {"Side sheet", "Side sheet", null},
            {"Bottom app bar", "Bars", "Bottom app bar"},
            {"Large title", "Bars", "Large title"},
            {"Medium title scrolled", "Medium title scrolled", null},
            {"Tab bar list", "Tab bar list", null},
            {"Text", "Text", null},
            {"Keyboard pan", "Keyboard pan", null},
            {"Popover", "Popover", null},
            {"Popover compact", "Popover compact", null},
            {"Wide shell", "Wide shell", null}};

}

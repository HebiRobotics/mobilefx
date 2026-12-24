package us.hebi.mobilefx.sampler;

import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The first tab of the sampler. It starts with the segments that switch the platform and with cards for the most
 * important demos. The other demos are rows below the cards, in the sections App Screens and Platform &amp; Navigation.
 * A demo opens full screen. A pattern opens beside the list, or is pushed on top.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
final class ShowcasePage extends Page {

    ShowcasePage(List<SamplerPage> demos) {
        super("MobileFX");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var apps = new DemoCards(demos, this::open);
        var screens = new ListGroup();
        var platform = new ListGroup();
        for (SamplerPage page : demos) {
            if (!apps.getPages().contains(page)) {
                var row = ListItem.disclosure(page.getName(), page.getDescription(), () -> open(page));
                row.setLeading(CatalogIcons.createTile(page));
                if (PLATFORM.contains(page.getName())) {
                    platform.getRows().add(row);
                } else {
                    screens.getRows().add(row);
                }
            }
        }
        platform.setFooter(Sampler.ABOUT);
        top.getChildren().addAll(
                DemoCards.createPlatformHeader(),
                apps,
                DemoCards.createSectionTitle("App Screens"),
                screens,
                DemoCards.createSectionTitle("Platform & Navigation"),
                platform);
        top.getStyleClass().add("showcase");
        top.getStylesheets().add(DemoCards.STYLESHEET);
        setContent(Page.createGroupedScrollPane(top));
    }

    // opens a demo full screen, or a pattern beside the list or pushed on top
    private void open(SamplerPage page) {
        if (page.isDemo()) {
            page.openDemo(getContent());
        } else {
            onOpen.accept(page);
        }
    }

    // the whole page for the export, because the scroll pane would cut it to the visible part
    VBox getTop() {
        return top;
    }

    /**
     * Sets the action for a tap on a pattern. The list-detail page that opens the patterns contains the Showcase, so
     * the action can only be set after both have been created.
     */
    void setOnOpen(Consumer<SamplerPage> onOpen) {
        this.onOpen = onOpen;
    }

    private static final Set<String> PLATFORM = Set.of("Platform Services", "Hybrid Web View", "Adaptive Navigation");

    private final VBox top = new VBox();
    private Consumer<SamplerPage> onOpen = page -> {
    };

}

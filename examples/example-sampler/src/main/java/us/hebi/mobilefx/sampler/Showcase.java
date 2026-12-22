package us.hebi.mobilefx.sampler;

import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The sampler's first tab. It has the platform's segments, the highlight demos as cards, and the rows of the app
 * screens and of platform &amp; navigation below. A demo opens full screen, and a pattern beside the list or pushed
 * above it.
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
final class Showcase extends Page {

    Showcase(List<SamplerPage> demos) {
        super("MobileFX");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        var apps = new CatalogApps(demos, this::open);
        var screens = new ListGroup();
        var platform = new ListGroup();
        for (SamplerPage page : demos) {
            if (!apps.getPages().contains(page)) {
                var row = ListItem.disclosure(page.getName(), page.getDescription(), () -> open(page));
                row.setLeading(CatalogIcons.tile(page));
                if (PLATFORM.contains(page.getName())) {
                    platform.getRows().add(row);
                } else {
                    screens.getRows().add(row);
                }
            }
        }
        platform.setFooter(Sampler.ABOUT);
        top.getChildren().addAll(
                CatalogApps.platforms(),
                apps,
                CatalogApps.title("App Screens"),
                screens,
                CatalogApps.title("Platform & Navigation"),
                platform);
        top.getStyleClass().add("showcase");
        top.getStylesheets().add(CatalogApps.STYLESHEET);
        setContent(Page.groupedScrollPane(top));
    }

    // a card's or a row's demo full screen, its pattern beside the list or pushed
    private void open(SamplerPage page) {
        if (page.isDemo()) {
            page.openDemo(getContent());
        } else {
            onOpen.accept(page);
        }
    }

    // the whole page for the export, which the scroll would cut to what shows
    VBox getTop() {
        return top;
    }

    /**
     * What a tap on a pattern's row does. Set after the list-detail page that holds the Showcase is created.
     */
    void setOnOpen(Consumer<SamplerPage> onOpen) {
        this.onOpen = onOpen;
    }

    private static final Set<String> PLATFORM = Set.of("Platform Services", "Hybrid Web View", "Adaptive Navigation");

    private final VBox top = new VBox();
    private Consumer<SamplerPage> onOpen = page -> {
    };

}

package us.hebi.mobilefx.sampler;

import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;

/**
 * The sampler's first tab: the platform's segments, the highlight demos as cards and the other demos as patterns below
 *
 * @author Florian Enner
 * @since 25 Nov 2026
 */
final class Showcase extends Page {

    Showcase(List<SamplerPage> demos) {
        super("MobileFX");
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        getTopAppBar().getActions().add(LookMenu.create());
        var apps = new CatalogApps(demos, page -> page.openDemo(getContent()));
        var patterns = new ListGroup();
        for (SamplerPage page : demos) {
            if (!apps.getPages().contains(page)) {
                var row = ListItem.disclosure(page.getName(), page.getDescription(), () -> page.openDemo(getContent()));
                row.setLeading(CatalogIcons.tile(page));
                patterns.getRows().add(row);
            }
        }
        patterns.setFooter(Sampler.ABOUT);
        top.getChildren().addAll(CatalogApps.platforms(), apps, CatalogApps.title("Patterns"), patterns);
        setContent(Page.groupedScrollPane(top));
    }

    // the whole page for the export, which the scroll would cut to what shows
    VBox getTop() {
        return top;
    }

    private final VBox top = new VBox();

}

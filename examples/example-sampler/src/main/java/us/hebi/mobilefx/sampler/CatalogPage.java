package us.hebi.mobilefx.sampler;

import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.Samples.SamplerPage;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Lists the pages of the sampler, similar to how the Material Catalog of Compose lists the components. Each group is a
 * list group, and each page is a row with a short description. The Components tab and the test pages in the Settings
 * use it.
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class CatalogPage extends Page {

    CatalogPage(String title, List<SamplerPage> pages) {
        super(title);
        this.pages = pages;
        var results = Page.createGroupedScrollPane(matches);
        search.setPromptText("Search " + title.toLowerCase(Locale.ROOT));
        search.setResults(results);
        search.textProperty().addListener(obs -> showMatches());
        showMatches();
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        getTopAppBar().setSearch(search);
        setContent(Page.createGroupedScrollPane(rows));
    }

    // Matches the name and the description without spaces, so a class name like TabPane finds "tab pane". The title of
    // a group is hidden if no page of the group matches. The results of the search and the list of the page both show
    // the matches, so the list stays filtered when back collapses the search, like the SearchBar in Compose.
    private void showMatches() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT).replace(" ", "");
        var found = pages.stream().filter(page -> (page.getName() + " " + page.getDescription())
                .toLowerCase(Locale.ROOT).replace(" ", "").contains(query)).toList();
        for (VBox list : List.of(matches, rows)) {
            list.getChildren().clear();
            if (found.isEmpty()) {
                list.getChildren().add(new EmptyState(Icons.SEARCH, "No matches", "No page shows \"" + search.getText().strip() + "\""));
            } else {
                add(list, found);
            }
        }
    }

    private void add(VBox rows, List<SamplerPage> pages) {
        ListGroup group = null;
        for (SamplerPage page : pages) {
            if (group == null || !page.getGroup().equals(group.getHeader())) {
                group = new ListGroup(page.getGroup());
                rows.getChildren().add(group);
            }
            group.getRows().add(createRow(page));
        }
    }

    private ListItem createRow(SamplerPage page) {
        var row = ListItem.disclosure(page.getName(), page.getDescription(), () -> {
            search.setExpanded(false);
            if (page.isDemo()) {
                page.openDemo(getContent());
            } else {
                onOpen.accept(page);
            }
        });
        row.setLeading(CatalogIcons.createTile(page));
        return row;
    }

    // the whole list for the export, because the scroll pane would cut it to the visible part
    VBox getRows() {
        return rows;
    }

    /**
     * Sets the action for a tap on a page that is not a demo. The list-detail page that opens the pages contains the
     * catalog, so the action can only be set after both have been created.
     */
    void setOnOpen(Consumer<SamplerPage> onOpen) {
        this.onOpen = onOpen;
    }

    final SearchBar search = new SearchBar();
    private final VBox matches = new VBox();
    private final VBox rows = new VBox();
    private final List<SamplerPage> pages;
    private Consumer<SamplerPage> onOpen = page -> {
    };

}

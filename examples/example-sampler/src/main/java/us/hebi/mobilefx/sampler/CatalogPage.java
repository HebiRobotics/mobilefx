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
 * The sampler's pages, listed as Compose's Material Catalog lists its components. Each group gets a list group, and
 * each page a row that says what it shows. A search covers both. Used for the Components tab and for the test pages
 * under Settings.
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

    // Matches the name and the description, ignoring spaces, so a class name like TabPane finds "tab pane". A group's
    // title shows only above a match. Both the results and the page's list show the matches, so the list keeps the
    // query once back collapses the search, as Compose's SearchBar does.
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

    // the whole list for the export, which the scroll would cut to what shows
    VBox getRows() {
        return rows;
    }

    /**
     * What a tap on the row of a page that is not a demo does. Set after the list-detail page that holds the catalog is
     * created.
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

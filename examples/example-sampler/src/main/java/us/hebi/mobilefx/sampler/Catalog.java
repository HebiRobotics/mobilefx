package us.hebi.mobilefx.sampler;

import javafx.scene.Node;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The sampler's pages as Compose's Material Catalog lists its components: a list group per group, a row per page that
 * names what it shows, and a search over both, where it has demos the highlights as cards and the rest in sections
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class Catalog extends Page {

    Catalog(String title, List<SamplerPage> pages) {
        super(title);
        this.pages = pages;
        var results = Page.groupedScrollPane(matches);
        search.setPromptText("Search " + title.toLowerCase(Locale.ROOT));
        search.setResults(results);
        search.textProperty().addListener(obs -> match());
        match();
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        getTopAppBar().setSearch(search);
        setContent(Page.groupedScrollPane(top));
    }

    // by name and by what the page shows, spaces aside, so a class name like TabPane finds "tab pane", a group's title
    // only above a match, in the results and in the page's list, which keeps the query once back collapses the search
    // as Compose's SearchBar does
    private void match() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT).replace(" ", "");
        var found = pages.stream().filter(page -> (page.getName() + " " + page.getDescription())
                .toLowerCase(Locale.ROOT).replace(" ", "").contains(query)).toList();
        boolean cards = apps != null && query.isEmpty();
        if (apps != null) {
            apps.setVisible(cards);
            apps.setManaged(cards);
        }
        for (VBox list : List.of(matches, rows)) {
            list.getChildren().clear();
            if (found.isEmpty()) {
                list.getChildren().add(new EmptyState(Icons.SEARCH, "No matches", "No page shows \"" + search.getText().strip() + "\""));
            } else if (list == rows && cards) {
                sections(found.stream().filter(page -> !apps.getPages().contains(page)).toList());
            } else {
                add(list, found);
            }
        }
        if (footer != null && query.isEmpty() && rows.getChildren().getLast() instanceof ListGroup last) {
            last.setFooter(footer);
        }
    }

    // below the cards, each under its title: the other demos as patterns, the components by group and the styles
    private void sections(List<SamplerPage> pages) {
        Predicate<SamplerPage> pattern = page -> page.getGroup().equals(SamplerPages.DEMOS);
        Predicate<SamplerPage> style = page -> page.getGroup().equals(SamplerPages.STYLES);
        rows.getChildren().addAll(CatalogApps.title("Patterns"), group(pages.stream().filter(pattern).toList()),
                CatalogApps.title("Components"));
        add(rows, pages.stream().filter(pattern.or(style).negate()).toList());
        rows.getChildren().addAll(CatalogApps.title("Styles"), group(pages.stream().filter(style).toList()));
    }

    private ListGroup group(List<SamplerPage> pages) {
        var group = new ListGroup();
        pages.forEach(page -> group.getRows().add(row(page)));
        return group;
    }

    private void add(VBox rows, List<SamplerPage> pages) {
        ListGroup group = null;
        for (SamplerPage page : pages) {
            if (group == null || !page.getGroup().equals(group.getHeader())) {
                group = new ListGroup(page.getGroup());
                rows.getChildren().add(group);
            }
            group.getRows().add(row(page));
        }
    }

    private ListItem row(SamplerPage page) {
        var row = ListItem.disclosure(page.getName(), page.getDescription(), () -> {
            search.setExpanded(false);
            if (page.isDemo()) {
                page.openDemo(getContent());
            } else {
                onOpen.accept(page);
            }
        });
        row.setLeading(CatalogIcons.tile(page));
        return row;
    }

    /**
     * A node above the page's list, not in the search's results
     */
    void setHeader(Node header) {
        top.getChildren().addFirst(header);
    }

    /**
     * The highlight demos as cards above the page's list, which leaves them out and shows the rest in sections while no
     * search filters it
     */
    void setApps(List<SamplerPage> demos) {
        apps = new CatalogApps(demos, page -> page.openDemo(getContent()));
        top.getChildren().add(top.getChildren().indexOf(rows), apps);
        match();
    }

    /**
     * A line below the last group of the page's list, not in the search's results
     */
    void setFooter(String text) {
        footer = text;
        match();
    }

    // the whole list for the export, which the scroll would cut to what shows
    VBox getTop() {
        return top;
    }

    /**
     * What a tap on the row of a page that is no demo does, set after the list-detail page that takes the catalog
     */
    void setOnOpen(Consumer<SamplerPage> onOpen) {
        this.onOpen = onOpen;
    }

    final SearchBar search = new SearchBar();
    private final VBox matches = new VBox();
    private final VBox rows = new VBox();
    private final VBox top = new VBox(rows);
    private final List<SamplerPage> pages;
    private Consumer<SamplerPage> onOpen = page -> {
    };
    private String footer;
    private CatalogApps apps;

}

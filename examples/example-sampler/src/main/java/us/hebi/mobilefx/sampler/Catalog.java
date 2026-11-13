package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.EmptyState;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListGroup;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.TextRole;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SamplerPages.SamplerPage;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The sampler's pages as Compose's Material Catalog lists its components: a list group per group, a row per page that
 * names what it shows, and a search over both
 *
 * @author Florian Enner
 * @since 23 Oct 2026
 */
final class Catalog extends Page {

    Catalog(String title, List<SamplerPage> pages) {
        super(title);
        this.pages = pages;
        var results = new ScrollPane(matches);
        results.setFitToWidth(true);
        results.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        results.getStyleClass().add("grouped");
        search.setPromptText("Search " + title.toLowerCase(Locale.ROOT));
        search.setResults(results);
        search.textProperty().addListener(obs -> match());
        match();
        getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
        getTopAppBar().setSearch(search);
        scroll = new ScrollPane(top);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("grouped");
    }

    // by name and by what the page shows, spaces aside, so a class name like TabPane finds "tab pane", a group's title
    // only above a match, in the results and in the page's list, which keeps the query once back collapses the search
    // as Compose's SearchBar does
    private void match() {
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
            var row = new ListItem();
            row.setLeading(CatalogIcons.tile(page));
            row.setTitle(page.getName());
            row.setSubtitle(page.getDescription());
            row.setAccessory(ListItem.Accessory.DISCLOSURE);
            row.setOnAction(event -> {
                search.setExpanded(false);
                if (page.isDemo()) {
                    page.openDemo(row);
                } else {
                    onOpen.accept(page);
                }
            });
            group.getRows().add(row);
        }
        if (rows == this.rows && footer != null) {
            footer(group, footer);
        }
    }

    /**
     * A node above the page's list, not in the search's results
     */
    void setHeader(Node header) {
        top.getChildren().addFirst(header);
    }

    /**
     * A line below the last group of the page's list, not in the search's results
     */
    void setFooter(String text) {
        footer = text;
        match();
    }

    /**
     * Adds a line below the group's rows, as the footer of a settings screen's group
     */
    static void footer(ListGroup group, String text) {
        var footer = new Label(text);
        footer.getStyleClass().addAll(TextRole.SMALL.getStyleClass(), Styles.TEXT_MUTED);
        footer.setWrapText(true);
        footer.setPadding(new Insets(6, 16, 0, 16));
        group.getChildren().add(footer);
    }

    /**
     * What a tap on the row of a page that is no demo does, set after the list-detail page that takes the catalog
     */
    void setOnOpen(Consumer<SamplerPage> onOpen) {
        this.onOpen = onOpen;
    }

    @Override
    public Node getContent() {
        return scroll;
    }

    final SearchBar search = new SearchBar();
    private final VBox matches = new VBox();
    private final VBox rows = new VBox();
    private final VBox top = new VBox(rows);
    private final ScrollPane scroll;
    private final List<SamplerPage> pages;
    private Consumer<SamplerPage> onOpen = page -> {
    };
    private String footer;

}

package us.hebi.mobilefx.sampler;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import us.hebi.mobilefx.controls.ActionSheet;
import us.hebi.mobilefx.controls.ActionStyle;
import us.hebi.mobilefx.controls.BottomAppBar;
import us.hebi.mobilefx.controls.FloatingActionButton;
import us.hebi.mobilefx.controls.IconButton;
import us.hebi.mobilefx.controls.Icons;
import us.hebi.mobilefx.controls.ListItem;
import us.hebi.mobilefx.controls.ListSection;
import us.hebi.mobilefx.controls.Page;
import us.hebi.mobilefx.controls.SearchBar;
import us.hebi.mobilefx.controls.Shell;
import us.hebi.mobilefx.controls.Styles;
import us.hebi.mobilefx.controls.Switch;
import us.hebi.mobilefx.controls.TopAppBar;
import us.hebi.mobilefx.sampler.SampleLayouts.RowsPage;

import java.util.List;
import java.util.Locale;

import static us.hebi.mobilefx.sampler.SampleLayouts.createShell;
import static us.hebi.mobilefx.sampler.SampleLayouts.createUndoSnackbar;

/**
 * A shell's pushed pages, action sheets, tabs, bars and search, and the checks of its bars
 *
 * @author Florian Enner
 * @since 19 Nov 2026
 */
final class ShellNavigationPage {

    // A shell with three tabs. On iOS the first page's FAB is the last action of the top bar. The page's first row
    // opens an action sheet without a source, and the Actions button in its bar opens one from the button. The second
    // row pushes a page, and on iOS a swipe from the left edge goes back from it. As in an app, the overlays show on
    // the root of the window.
    static Shell create() {
        var shell = createSampleShell(true, createSectionedPage("Second"));
        var first = (RowsPage) shell.getCurrentPage();
        var centered = new ListItem("Action sheet without a source");
        centered.setOnAction(event -> {
            var sheet = createActionSheet();
            sheet.setCentered(true);
            sheet.show(shell);
        });
        var push = ListItem.disclosure("Push a page", () -> shell.push(new RowsPage("Pushed")));
        var minimize = ListItem.toggle("Minimize the tab bar on scroll", shell.tabBarMinimizesOnScrollProperty());
        var selectedOnly = new Switch();
        selectedOnly.setSelected(!shell.isAlwaysShowTabLabels());
        selectedOnly.selectedProperty().addListener((observable, was, is) -> shell.setAlwaysShowTabLabels(!is));
        var label = ListItem.control("Show only the selected tab's label", selectedOnly);
        first.content.getChildren().addAll(centered, push, minimize, label);
        var actions = new Button("Actions");
        actions.getStyleClass().add(Styles.FLAT);
        actions.setOnAction(event -> createActionSheet().show(actions));
        first.getTopAppBar().getActions().setAll(actions);
        addBarsTab(shell);
        return shell;
    }

    private static ActionSheet createActionSheet() {
        return new ActionSheet("ActionSheet", "Arm, 3 modules")
                .addAction("Share", () -> {
                })
                .addAction("Delete", () -> {
                }, ActionStyle.DESTRUCTIVE);
    }

    // badges: a dot on the first tab and a count on the second
    private static Shell createSampleShell(boolean badges, Page second) {
        var first = new RowsPage("First");
        var shell = new Shell();
        first.setFab(new FloatingActionButton(Icons.ADD, () -> createUndoSnackbar("Module added").show(shell)));
        var firstTab = shell.addTab("First", Icons.CHECK, first);
        var secondTab = shell.addTab("Second", Icons.REFRESH, second);
        if (badges) {
            firstTab.setBadge("");
            secondTab.setBadge("3");
        }
        return shell;
    }

    // A plain list in sections. The headers stay at the top while the rows scroll below them, like the plain style of
    // UITableView and stickyHeader in Compose.
    private static RowsPage createSectionedPage(String title) {
        var page = new RowsPage(title, 0);
        for (String section : new String[]{"Actuators", "I/O boards", "Grippers", "Cameras"}) {
            var header = new ListSection(section);
            header.setSticky(true);
            page.content.getChildren().add(header);
            for (int i = 1; i <= 6; i++) {
                var row = new ListItem();
                row.setTitle(section + " " + i);
                row.setSubtitle("A row under a pinned header");
                page.content.getChildren().add(row);
            }
        }
        return page;
    }

    // The bars of a shell on a tab over its tab bar: UINavigationBar's large title on iOS and Material 3's large top
    // app bar on Android. Its rows push
    // - the bottom app bar's page, a toolbar on iOS with the FAB's action as its last button,
    // - a page whose bar scrolls away on Android (enterAlways), as the bottom app bar does (exitAlways),
    // - and the search's page.
    // The tab has the extended FAB. On Android it sits over the tab bar and collapses to its icon as the rows scroll.
    // On iOS it shows as its icon alone in the top bar after the overflow menu, with the text as its accessible text.
    private static void addBarsTab(Shell shell) {
        // enough rows to scroll under the bar
        var toolbar = new RowsPage("Bottom app bar", 30);
        var bottomBar = new BottomAppBar(new IconButton(Icons.SEARCH, () -> {
        }), new IconButton(Icons.REFRESH, () -> {
        }), new IconButton(Icons.CHECK, () -> {
        }));
        bottomBar.setScrollBehavior(BottomAppBar.ScrollBehavior.EXIT_ALWAYS);
        toolbar.setBottomAppBar(bottomBar);
        toolbar.setFab(new FloatingActionButton(Icons.ADD, () -> {
        }));
        var modules = new ScrollPage("Modules", TopAppBar.TitleSize.LARGE);
        var record = new FloatingActionButton(Icons.ADD, "Record", () -> {
        });
        record.setCollapsesOnScroll(true);
        modules.setFab(record);
        modules.getTopAppBar().getOverflowItems().addAll(new CheckMenuItem("Camera"), new CheckMenuItem("Microphone"),
                new MenuItem("Export all"));
        var entering = new ScrollPage("Enter always", TopAppBar.TitleSize.SMALL);
        entering.getTopAppBar().setScrollBehavior(TopAppBar.ScrollBehavior.ENTER_ALWAYS);
        var push = ListItem.disclosure("With a bottom app bar", () -> shell.push(toolbar));
        var pushEntering = ListItem.disclosure("With a bar that enters always", () -> shell.push(entering));
        var search = new SearchPage();
        var pushSearch = ListItem.disclosure("With a search bar", () -> shell.push(search));
        modules.rows.getChildren().addAll(0, List.of(push, pushEntering, pushSearch));
        var updates = new IconButton(Icons.REFRESH, () -> {
        });
        updates.setBadge("12");
        modules.getTopAppBar().getActions().setAll(updates);
        shell.addTab("Large title", Icons.CALENDAR, modules);
    }

    // scrolled past the title, so the title shows in the bar
    static Shell createScrolledMediumTitle() {
        var page = new ScrollPage("Modules", TopAppBar.TitleSize.MEDIUM);
        page.scroll.setVvalue(0.25);
        return createShell(page);
    }

    // A page with a ListView. The rows continue under the capsule of the UITabBar, like in the ScrollPane of the page
    // with the large title.
    static Shell createTabBarList() {
        var list = new ListView<String>();
        for (int i = 1; i <= 100; i++) {
            list.getItems().add("Row " + i);
        }
        return createShell(new Page("Rows", list));
    }

    // the search active with a query, which the snapshots show
    static Shell openSearchView() {
        var page = new SearchPage();
        page.search.setText("Module 1");
        page.search.setExpanded(true);
        return createShell(page);
    }

    private static class ScrollPage extends Page {

        ScrollPage(String title, TopAppBar.TitleSize size) {
            super(title);
            getTopAppBar().setTitleSize(size);
            rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                var row = new ListItem();
                row.setTitle("Module " + i);
                row.setSubtitle("A row that scrolls under the title");
                rows.getChildren().add(row);
            }
            // under the keyboard until the shell lifts the page
            var note = new TextField();
            note.setPromptText("Note");
            VBox.setMargin(note, new Insets(16));
            rows.getChildren().add(note);
            scroll = Page.createScrollPane(rows);
            setContent(scroll);
        }

        final VBox rows;
        final ScrollPane scroll;

    }

    // A page of modules with a search bar in its app bar, whose results are the modules that match. On Android the
    // search is Compose's AppBarWithSearch and full screen search view. On iOS the search is UISearchController,
    // stacked below the large title and over the lifted page once there is text
    private static class SearchPage extends Page {

        SearchPage() {
            super("Modules");
            var rows = new VBox();
            for (int i = 1; i <= 20; i++) {
                rows.getChildren().add(new ListItem("Module " + i, "A row of the page"));
            }
            var matches = new VBox();
            var results = Page.createScrollPane(matches);
            search.setPromptText("Search modules");
            search.getScopes().setAll("All", "Connected", "Offline");
            search.setResults(results);
            search.textProperty().addListener(obs -> showMatches(matches));
            showMatches(matches);
            getTopAppBar().setTitleSize(TopAppBar.TitleSize.LARGE);
            getTopAppBar().setSearch(search);
            setContent(Page.createScrollPane(rows));
        }

        private void showMatches(VBox matches) {
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            matches.getChildren().clear();
            for (int i = 1; i <= 20; i++) {
                if (("module " + i).contains(query)) {
                    var row = new ListItem("Module " + i, "Connected");
                    row.setAccessory(ListItem.Accessory.DISCLOSURE);
                    matches.getChildren().add(row);
                }
            }
        }

        final SearchBar search = new SearchBar();

    }

    private ShellNavigationPage() {
    }

}
